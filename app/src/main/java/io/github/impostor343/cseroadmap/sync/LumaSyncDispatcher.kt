package io.github.impostor343.cseroadmap.sync

import android.content.Context
import android.os.Bundle
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Serial offline event dispatcher with capped exponential backoff retries, ACK tracking,
 * and v2 outbound catch-up pull from Luma.
 */
object LumaSyncDispatcher {
    private val BACKOFF_MS = longArrayOf(5_000L, 30_000L, 120_000L, 600_000L, 1_800_000L)

    private val executor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "bytewise-luma-sync").apply { isDaemon = true }
    }

    private val flushRunning = AtomicBoolean(false)
    private val pullRunning = AtomicBoolean(false)

    @Volatile
    private var pendingRetryTask: ScheduledFuture<*>? = null

    @Volatile
    var onInboundEventsAvailable: ((Int) -> Unit)? = null

    fun execute(task: Runnable) {
        executor.execute(task)
    }

    fun flushAsync(context: Context?, forceImmediate: Boolean) {
        val appCtx = context?.applicationContext ?: return
        executor.execute { flushInternal(appCtx, forceImmediate) }
    }

    fun pullFromLumaAsync(context: Context?) {
        val appCtx = context?.applicationContext ?: return
        executor.execute { pullFromLumaInternal(appCtx) }
    }

    fun pullFromLumaBlocking(context: Context?): Int {
        val appCtx = context?.applicationContext ?: return 0
        return pullFromLumaInternal(appCtx)
    }

    fun notifyInboundAvailable(count: Int) {
        try {
            onInboundEventsAvailable?.invoke(count)
        } catch (_: Exception) {
        }
    }

    private fun pullFromLumaInternal(appCtx: Context): Int {
        if (!pullRunning.compareAndSet(false, true)) return 0
        var newCount = 0
        try {
            if (!LumaSyncAuth.isTrustedPeerInstalled(appCtx)) return 0
            val db = LumaSyncDbHelper.getInstance(appCtx)
            val ackIds = ArrayList<String>()

            try {
                appCtx.contentResolver.query(LumaSyncContract.LUMA_OUTBOUND_URI, null, null, null, null)?.use { c ->
                    val idxEventId = c.getColumnIndex("event_id")
                    val idxEventType = c.getColumnIndex("event_type")
                    val idxDay = c.getColumnIndex("day")
                    val idxSessionId = c.getColumnIndex("session_id")
                    val idxPlanItemId = c.getColumnIndex("plan_item_id")
                    val idxPayload = c.getColumnIndex("payload_json")
                    val idxCreated = c.getColumnIndex("created_at")

                    while (c.moveToNext()) {
                        val eventId = if (idxEventId >= 0) c.getString(idxEventId) else null
                        val eventType = if (idxEventType >= 0) c.getString(idxEventType) else null
                        val payloadJson = if (idxPayload >= 0) c.getString(idxPayload) else null
                        if (eventId.isNullOrBlank() ||
                            !LumaSyncContract.isSupportedLumaInboundEvent(eventType) ||
                            payloadJson.isNullOrBlank()
                        ) {
                            continue
                        }
                        var day = if (idxDay >= 0 && !c.isNull(idxDay)) c.getInt(idxDay) else 0
                        var sessionId = if (idxSessionId >= 0 && !c.isNull(idxSessionId)) c.getString(idxSessionId) else ""
                        var planItemId = if (idxPlanItemId >= 0 && !c.isNull(idxPlanItemId)) c.getString(idxPlanItemId) else ""
                        val createdAtMs = if (idxCreated >= 0 && !c.isNull(idxCreated)) c.getLong(idxCreated) else System.currentTimeMillis()

                        val parsed = try {
                            JSONObject(payloadJson)
                        } catch (_: Exception) {
                            continue
                        }
                        if (day <= 0) day = parsed.optInt("day", 0)
                        if (sessionId.isEmpty()) sessionId = parsed.optString("sessionId", "")
                        if (planItemId.isEmpty()) planItemId = parsed.optString("planItemId", "")

                        val status = db.recordInboundLumaEvent(
                            eventId = eventId.trim(),
                            eventType = eventType!!,
                            sourceApp = LumaSyncContract.LUMA_PACKAGE,
                            schemaVersion = LumaSyncContract.SCHEMA_VERSION_V2,
                            day = day,
                            sessionId = sessionId,
                            planItemId = planItemId,
                            payloadJson = payloadJson,
                            createdAtMs = createdAtMs
                        )
                        if (status == LumaSyncContract.ACK_OK) {
                            newCount++
                            ackIds.add(eventId.trim())
                        } else if (status == LumaSyncContract.ACK_DUPLICATE) {
                            ackIds.add(eventId.trim())
                        }
                    }
                }
            } catch (_: Exception) {
                // Peer may be older Luma v1 without /outbound URI — degrade silently
            }

            if (ackIds.isNotEmpty()) {
                try {
                    val ackExtras = Bundle().apply {
                        putStringArrayList(LumaSyncContract.KEY_EVENT_IDS, ackIds)
                        if (ackIds.size == 1) {
                            putString(LumaSyncContract.KEY_EVENT_ID, ackIds[0])
                        }
                    }
                    appCtx.contentResolver.call(
                        LumaSyncContract.LUMA_INGEST_URI,
                        LumaSyncContract.METHOD_ACK_OUTBOUND,
                        null,
                        ackExtras
                    )
                } catch (_: Exception) {
                }
            }

            if (newCount > 0) {
                notifyInboundAvailable(newCount)
            }
            return newCount
        } catch (_: Exception) {
            return newCount
        } finally {
            pullRunning.set(false)
        }
    }

    private fun scheduleDelayedFlush(appCtx: Context, delayMs: Long) {
        val clamped = delayMs.coerceAtLeast(1_000L)
        pendingRetryTask?.let { if (!it.isDone) it.cancel(false) }
        pendingRetryTask = executor.schedule(
            { flushInternal(appCtx, false) },
            clamped,
            TimeUnit.MILLISECONDS
        )
    }

    private fun flushInternal(appCtx: Context, forceImmediate: Boolean) {
        if (!flushRunning.compareAndSet(false, true)) return
        try {
            val db = LumaSyncDbHelper.getInstance(appCtx)
            val pending = db.fetchPendingEvents(50)
            if (pending.isEmpty()) return
            if (!LumaSyncAuth.isTrustedPeerInstalled(appCtx)) {
                db.recordLastError("luma_not_installed_or_untrusted")
                return
            }

            val nowMs = System.currentTimeMillis()
            if (!forceImmediate && pending[0].nextRetryAt > nowMs) {
                scheduleDelayedFlush(appCtx, pending[0].nextRetryAt - nowMs)
                return
            }

            for (ev in pending) {
                if (!forceImmediate && ev.nextRetryAt > System.currentTimeMillis()) {
                    scheduleDelayedFlush(appCtx, ev.nextRetryAt - System.currentTimeMillis())
                    break
                }
                val schemaVer = if (LumaSyncContract.isV2OutboundEvent(ev.eventType)) {
                    LumaSyncContract.SCHEMA_VERSION_V2
                } else {
                    LumaSyncContract.SCHEMA_VERSION
                }
                val extras = Bundle().apply {
                    putInt(LumaSyncContract.KEY_SCHEMA_VERSION, schemaVer)
                    putString(LumaSyncContract.KEY_SOURCE_APP, LumaSyncContract.BYTEWISE_PACKAGE)
                    putString(LumaSyncContract.KEY_SOURCE_EPOCH, ev.sourceEpoch)
                    putString(LumaSyncContract.KEY_EVENT_ID, ev.eventId)
                    putLong(LumaSyncContract.KEY_SEQ, ev.seq)
                    putString(LumaSyncContract.KEY_EVENT_TYPE, ev.eventType)
                    putString(LumaSyncContract.KEY_CREATED_AT, ev.createdAt)
                    putString(LumaSyncContract.KEY_PAYLOAD_JSON, ev.payloadJson)
                }

                try {
                    val resp = appCtx.contentResolver.call(
                        LumaSyncContract.LUMA_INGEST_URI,
                        LumaSyncContract.METHOD_INGEST_EVENT,
                        null,
                        extras
                    )
                    if (resp == null) {
                        handleFailure(appCtx, db, ev, "null_binder_response")
                        break
                    }
                    val status = resp.getString(LumaSyncContract.KEY_STATUS, "")
                    when (status) {
                        LumaSyncContract.ACK_OK, LumaSyncContract.ACK_DUPLICATE -> {
                            db.markEventAcked(ev.seq, LumaSyncDbHelper.nowIso())
                        }
                        LumaSyncContract.ACK_NEED_FULL_SYNC -> {
                            db.markEventAcked(ev.seq, LumaSyncDbHelper.nowIso())
                            if (ev.eventType != LumaSyncContract.EVENT_SNAPSHOT_READY &&
                                ev.eventType != LumaSyncContract.EVENT_SNAPSHOT_RESET
                            ) {
                                db.enqueueSnapshotReadySignal("luma-requested-full-sync")
                            }
                            break
                        }
                        else -> {
                            val reason = resp.getString(
                                LumaSyncContract.KEY_REASON,
                                status.ifEmpty { "unknown_status" }
                            )
                            if (ev.eventType == LumaSyncContract.EVENT_PLANS_UPDATED ||
                                LumaSyncContract.isV2OutboundEvent(ev.eventType)
                            ) {
                                db.markEventDeferred(ev.seq, "rejected:$reason")
                                continue
                            }
                            handleFailure(appCtx, db, ev, "rejected:$reason")
                            break
                        }
                    }
                } catch (_: SecurityException) {
                    handleFailure(appCtx, db, ev, "auth_rejected")
                    break
                } catch (_: IllegalArgumentException) {
                    handleFailure(appCtx, db, ev, "provider_unavailable")
                    break
                } catch (ex: Exception) {
                    handleFailure(appCtx, db, ev, ex.javaClass.simpleName)
                    break
                }
            }
        } catch (_: Exception) {
        } finally {
            flushRunning.set(false)
        }
    }

    private fun handleFailure(
        appCtx: Context,
        db: LumaSyncDbHelper,
        ev: LumaSyncDbHelper.OutboxEvent,
        error: String
    ) {
        val nextAttempt = ev.attempts + 1
        val delay = BACKOFF_MS[(nextAttempt - 1).coerceAtMost(BACKOFF_MS.size - 1)]
        val nextRetryAt = System.currentTimeMillis() + delay
        db.markEventRetry(ev.seq, nextAttempt, nextRetryAt, error)
        scheduleDelayedFlush(appCtx, delay)
    }
}
