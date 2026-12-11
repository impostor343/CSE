package io.github.impostor343.cseroadmap.sync

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Private SQLite storage owned by Bytewise for offline Luma synchronization.
 * Preserves exact DB_NAME ("bytewise_luma_sync.db"), DB_VERSION (3), table names,
 * and ContentProvider cursor schemas for 100% Luma compatibility.
 */
class LumaSyncDbHelper private constructor(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    init {
        setWriteAheadLoggingEnabled(true)
    }

    data class OutboxEvent(
        val seq: Long,
        val eventId: String,
        val sourceEpoch: String,
        val eventType: String,
        val completionId: Long,
        val day: Int,
        val payloadJson: String,
        val createdAt: String,
        val attempts: Int,
        val nextRetryAt: Long
    )

    data class EnqueueResult(
        val enqueued: Boolean,
        val seq: Long,
        val eventId: String,
        val snapshotHash: String
    )

    data class SnapshotResult(
        val changed: Boolean,
        val epochChanged: Boolean,
        val recordCount: Int,
        val activeCount: Int,
        val snapshotHash: String
    )

    data class PlansSyncResult(
        val changed: Boolean,
        val plannedCount: Int,
        val moduleCount: Int,
        val plansHash: String
    )

    data class InboundLumaEvent(
        val eventId: String,
        val eventType: String,
        val sourceApp: String,
        val schemaVersion: Int,
        val day: Int,
        val sessionId: String,
        val planItemId: String,
        val payloadJson: String,
        val createdAtMs: Long,
        val receivedAt: String
    )

    data class SyncStatus(
        val ready: Boolean = false,
        val peerTrusted: Boolean = false,
        val sourceEpoch: String = "",
        val snapshotHash: String = "",
        val plansHash: String = "",
        val plansUpdatedAt: String = "",
        val lastAckedSeq: Long = 0L,
        val lastSyncAt: String = "",
        val lastInboundAt: String = "",
        val lastError: String = "",
        val activeCount: Long = 0L,
        val totalRecords: Long = 0L,
        val plannedCount: Long = 0L,
        val pendingCount: Long = 0L,
        val pendingInboundCount: Long = 0L,
        val appliedInboundCount: Long = 0L
    )

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE session_records (
              completion_id INTEGER PRIMARY KEY,
              day INTEGER NOT NULL,
              session_id TEXT NOT NULL,
              module_id TEXT NOT NULL,
              module_name TEXT NOT NULL,
              topic_id TEXT NOT NULL,
              topic_name TEXT NOT NULL,
              title TEXT NOT NULL,
              phase TEXT NOT NULL,
              completed_at TEXT NOT NULL,
              local_date TEXT NOT NULL,
              local_time TEXT NOT NULL,
              reopened_at TEXT,
              is_active INTEGER NOT NULL,
              source_epoch TEXT NOT NULL,
              updated_at TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_session_records_day ON session_records(day)")
        db.execSQL("CREATE INDEX idx_session_records_active ON session_records(is_active)")

        db.execSQL(
            """
            CREATE TABLE outbox_events (
              seq INTEGER PRIMARY KEY AUTOINCREMENT,
              event_id TEXT NOT NULL UNIQUE,
              dedupe_key TEXT NOT NULL UNIQUE,
              source_epoch TEXT NOT NULL,
              event_type TEXT NOT NULL,
              completion_id INTEGER NOT NULL,
              day INTEGER NOT NULL,
              payload_json TEXT NOT NULL,
              created_at TEXT NOT NULL,
              state TEXT NOT NULL,
              attempts INTEGER NOT NULL DEFAULT 0,
              next_retry_at INTEGER NOT NULL DEFAULT 0,
              acked_at TEXT,
              last_error TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_outbox_state_seq ON outbox_events(state, seq)")
        db.execSQL("CREATE INDEX idx_outbox_epoch_seq ON outbox_events(source_epoch, seq)")

        db.execSQL(
            """
            CREATE TABLE sync_meta (
              k TEXT PRIMARY KEY,
              v TEXT NOT NULL
            )
            """.trimIndent()
        )

        createPlannedSessionsTable(db)
        createInboundLumaEventsTable(db)
    }

    private fun createPlannedSessionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS planned_sessions (
              plan_item_id TEXT PRIMARY KEY,
              module_id TEXT NOT NULL,
              module_name TEXT NOT NULL,
              scheduled_date TEXT NOT NULL,
              day INTEGER NOT NULL,
              session_id TEXT NOT NULL,
              topic_id TEXT NOT NULL,
              topic_name TEXT NOT NULL,
              title TEXT NOT NULL,
              phase TEXT NOT NULL,
              estimated_time TEXT NOT NULL,
              day_focus TEXT NOT NULL,
              order_in_day INTEGER NOT NULL,
              sessions_in_day INTEGER NOT NULL,
              plan_reason TEXT NOT NULL,
              plan_updated_at TEXT NOT NULL,
              source_epoch TEXT NOT NULL,
              updated_at TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_planned_sessions_date ON planned_sessions(scheduled_date, order_in_day)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_planned_sessions_module ON planned_sessions(module_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_planned_sessions_day ON planned_sessions(day)")
    }

    private fun createInboundLumaEventsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS inbound_luma_events (
              event_id TEXT PRIMARY KEY,
              event_type TEXT NOT NULL,
              source_app TEXT NOT NULL,
              schema_version INTEGER NOT NULL,
              day INTEGER NOT NULL DEFAULT 0,
              session_id TEXT NOT NULL DEFAULT '',
              plan_item_id TEXT NOT NULL DEFAULT '',
              payload_json TEXT NOT NULL,
              created_at_ms INTEGER NOT NULL DEFAULT 0,
              received_at TEXT NOT NULL,
              applied_in_web INTEGER NOT NULL DEFAULT 0,
              applied_at TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_inbound_luma_pending ON inbound_luma_events(applied_in_web, created_at_ms)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createPlannedSessionsTable(db)
        if (oldVersion < 3) createInboundLumaEventsTable(db)
    }

    private fun putMeta(db: SQLiteDatabase, key: String, value: String?) {
        val cv = ContentValues().apply {
            put("k", key)
            put("v", value ?: "")
        }
        db.insertWithOnConflict("sync_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun getMeta(db: SQLiteDatabase, key: String, fallback: String): String {
        db.query("sync_meta", arrayOf("v"), "k = ?", arrayOf(key), null, null, null).use { c ->
            return if (c.moveToFirst()) c.getString(0) else fallback
        }
    }

    private fun safeStr(obj: JSONObject?, key: String): String =
        if (obj == null || obj.isNull(key)) "" else obj.optString(key, "")

    private fun nullableStr(obj: JSONObject?, key: String): String? {
        if (obj == null || obj.isNull(key)) return null
        val v = obj.optString(key, "")
        return v.ifEmpty { null }
    }

    private fun recordToValues(rec: JSONObject, epoch: String, updatedAt: String): ContentValues {
        val completionId = rec.optLong("completionId", -1L)
        val day = rec.optInt("day", 0)
        val reopenedAt = nullableStr(rec, "reopenedAt")
        val isActive = if (reopenedAt == null && rec.optBoolean("isActive", true)) 1 else 0
        return ContentValues().apply {
            put("completion_id", completionId)
            put("day", day)
            put("session_id", safeStr(rec, "sessionId"))
            put("module_id", safeStr(rec, "moduleId"))
            put("module_name", safeStr(rec, "moduleName"))
            put("topic_id", safeStr(rec, "topicId"))
            put("topic_name", safeStr(rec, "topicName"))
            put("title", safeStr(rec, "title"))
            put("phase", safeStr(rec, "phase"))
            put("completed_at", safeStr(rec, "completedAt"))
            put("local_date", safeStr(rec, "localDate"))
            put("local_time", safeStr(rec, "localTime"))
            if (reopenedAt == null) putNull("reopened_at") else put("reopened_at", reopenedAt)
            put("is_active", isActive)
            put("source_epoch", epoch)
            put("updated_at", updatedAt)
        }
    }

    private fun recomputeSnapshotHash(db: SQLiteDatabase): String {
        val sb = StringBuilder()
        db.query(
            "session_records",
            arrayOf("completion_id", "day", "session_id", "completed_at", "reopened_at", "is_active"),
            null, null, null, null, "completion_id ASC"
        ).use { c ->
            while (c.moveToNext()) {
                sb.append(c.getLong(0)).append('|')
                    .append(c.getInt(1)).append('|')
                    .append(c.getString(2)).append('|')
                    .append(c.getString(3)).append('|')
                    .append(if (c.isNull(4)) "" else c.getString(4)).append('|')
                    .append(c.getInt(5)).append('\n')
            }
        }
        return LumaSyncAuth.sha256Hex(sb.toString().toByteArray(StandardCharsets.UTF_8)) ?: ""
    }

    private fun plannedToValues(item: JSONObject, epoch: String, updatedAt: String): ContentValues {
        return ContentValues().apply {
            put("plan_item_id", safeStr(item, "planItemId"))
            put("module_id", safeStr(item, "moduleId"))
            put("module_name", safeStr(item, "moduleName"))
            put("scheduled_date", safeStr(item, "scheduledDate"))
            put("day", item.optInt("day", 0))
            put("session_id", safeStr(item, "sessionId"))
            put("topic_id", safeStr(item, "topicId"))
            put("topic_name", safeStr(item, "topicName"))
            put("title", safeStr(item, "title"))
            put("phase", safeStr(item, "phase"))
            put("estimated_time", safeStr(item, "estimatedTime"))
            put("day_focus", safeStr(item, "dayFocus"))
            put("order_in_day", item.optInt("orderInDay", 0))
            put("sessions_in_day", item.optInt("sessionsInDay", 1))
            put("plan_reason", safeStr(item, "planReason"))
            put("plan_updated_at", safeStr(item, "planUpdatedAt"))
            put("source_epoch", epoch)
            put("updated_at", updatedAt)
        }
    }

    private fun recomputePlansHash(db: SQLiteDatabase): String {
        val sb = StringBuilder()
        db.query(
            "planned_sessions",
            arrayOf("plan_item_id", "module_id", "scheduled_date", "day", "order_in_day", "sessions_in_day", "day_focus"),
            null, null, null, null, "scheduled_date ASC, module_id ASC, order_in_day ASC, day ASC"
        ).use { c ->
            while (c.moveToNext()) {
                sb.append(c.getString(0)).append('|')
                    .append(c.getString(1)).append('|')
                    .append(c.getString(2)).append('|')
                    .append(c.getInt(3)).append('|')
                    .append(c.getInt(4)).append('|')
                    .append(c.getInt(5)).append('|')
                    .append(c.getString(6)).append('\n')
            }
        }
        return LumaSyncAuth.sha256Hex(sb.toString().toByteArray(StandardCharsets.UTF_8)) ?: ""
    }

    private fun enqueueEventInternal(
        db: SQLiteDatabase,
        dedupeKey: String,
        epoch: String,
        eventType: String,
        completionId: Long,
        day: Int,
        payloadJson: String,
        createdAt: String,
        eventId: String
    ): Long {
        val ev = ContentValues().apply {
            put("event_id", eventId)
            put("dedupe_key", dedupeKey)
            put("source_epoch", epoch)
            put("event_type", eventType)
            put("completion_id", completionId)
            put("day", day)
            put("payload_json", payloadJson)
            put("created_at", createdAt)
            put("state", "PENDING")
            put("attempts", 0)
            put("next_retry_at", 0L)
        }
        return db.insertWithOnConflict("outbox_events", null, ev, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun recordCompletion(epoch: String, rec: JSONObject, silent: Boolean = false): EnqueueResult {
        val completionId = rec.optLong("completionId", -1L)
        val day = rec.optInt("day", 0)
        require(completionId > 0 && day > 0) { "Invalid completion record" }
        val now = nowIso()
        val eventId = UUID.randomUUID().toString()
        val dedupeKey = "COMP:$epoch:$completionId"

        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("session_records", null, recordToValues(rec, epoch, now), SQLiteDatabase.CONFLICT_REPLACE)
            var seq = -1L
            if (!silent) {
                seq = enqueueEventInternal(
                    db, dedupeKey, epoch, LumaSyncContract.EVENT_SESSION_COMPLETED,
                    completionId, day, rec.toString(), now, eventId
                )
            }
            val hash = recomputeSnapshotHash(db)
            putMeta(db, "source_epoch", epoch)
            putMeta(db, "snapshot_hash", hash)
            putMeta(db, "mirror_ready", "1")
            putMeta(db, "updated_at", now)
            db.setTransactionSuccessful()
            return EnqueueResult(seq > 0, seq, eventId, hash)
        } finally {
            db.endTransaction()
        }
    }

    fun recordReopen(epoch: String, reopenedAt: String?, records: JSONArray?, silent: Boolean = false): Int {
        if (records == null || records.length() == 0) return 0
        val now = nowIso()
        val effectiveReopenedAt = if (reopenedAt.isNullOrEmpty()) now else reopenedAt
        var enqueuedCount = 0

        val db = writableDatabase
        db.beginTransaction()
        try {
            for (i in 0 until records.length()) {
                val rec = records.optJSONObject(i) ?: continue
                val completionId = rec.optLong("completionId", -1L)
                val day = rec.optInt("day", 0)
                if (completionId <= 0 || day <= 0) continue
                rec.put("reopenedAt", effectiveReopenedAt)
                rec.put("isActive", false)
                db.insertWithOnConflict("session_records", null, recordToValues(rec, epoch, now), SQLiteDatabase.CONFLICT_REPLACE)
                if (!silent) {
                    val eventId = UUID.randomUUID().toString()
                    val dedupeKey = "REOPEN:$epoch:$completionId:$effectiveReopenedAt"
                    val seq = enqueueEventInternal(
                        db, dedupeKey, epoch, LumaSyncContract.EVENT_SESSION_REOPENED,
                        completionId, day, rec.toString(), now, eventId
                    )
                    if (seq > 0) enqueuedCount++
                }
            }
            val hash = recomputeSnapshotHash(db)
            putMeta(db, "source_epoch", epoch)
            putMeta(db, "snapshot_hash", hash)
            putMeta(db, "mirror_ready", "1")
            putMeta(db, "updated_at", now)
            db.setTransactionSuccessful()
            return enqueuedCount
        } finally {
            db.endTransaction()
        }
    }

    fun recordSessionReviewOrNote(epoch: String, eventType: String, day: Int, payload: JSONObject): EnqueueResult {
        require(LumaSyncContract.isV2OutboundEvent(eventType) && day > 0) { "Invalid review/note event" }
        val now = nowIso()
        val eventId = UUID.randomUUID().toString()
        val dedupeKey = "$eventType:$epoch:$day:$now:$eventId"

        val db = writableDatabase
        db.beginTransaction()
        try {
            val sup = ContentValues().apply {
                put("state", "SUPERSEDED")
                put("last_error", "superseded_by_newer_edit")
            }
            db.update(
                "outbox_events", sup, "state = ? AND event_type = ? AND day = ?",
                arrayOf("PENDING", eventType, day.toString())
            )
            val seq = enqueueEventInternal(
                db, dedupeKey, epoch, eventType, 0L, day, payload.toString(), now, eventId
            )
            putMeta(db, "source_epoch", epoch)
            putMeta(db, "updated_at", now)
            db.setTransactionSuccessful()
            return EnqueueResult(seq > 0, seq, eventId, getMeta(db, "snapshot_hash", ""))
        } finally {
            db.endTransaction()
        }
    }

    fun syncSnapshot(epoch: String, reason: String?, forceReset: Boolean, records: JSONArray?): SnapshotResult {
        val now = nowIso()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val prevEpoch = getMeta(db, "source_epoch", "")
            val prevHash = getMeta(db, "snapshot_hash", "")
            val wasReady = getMeta(db, "mirror_ready", "0") == "1"
            val epochChanged = forceReset || (prevEpoch.isNotEmpty() && prevEpoch != epoch)

            db.delete("session_records", null, null)
            var total = 0
            var active = 0
            if (records != null) {
                for (i in 0 until records.length()) {
                    val rec = records.optJSONObject(i) ?: continue
                    val completionId = rec.optLong("completionId", -1L)
                    val day = rec.optInt("day", 0)
                    if (completionId <= 0 || day <= 0) continue
                    val cv = recordToValues(rec, epoch, now)
                    db.insertWithOnConflict("session_records", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    total++
                    if (cv.getAsInteger("is_active") == 1) active++
                }
            }

            val newHash = recomputeSnapshotHash(db)
            val hashChanged = newHash != prevHash
            val changed = !wasReady || epochChanged || hashChanged

            if (epochChanged) {
                val sup = ContentValues().apply {
                    put("state", "SUPERSEDED")
                    put("last_error", "superseded_by_epoch_reset")
                }
                db.update("outbox_events", sup, "state = ? AND source_epoch != ?", arrayOf("PENDING", epoch))
                val payload = JSONObject().apply {
                    put("reason", reason ?: "backup-restore")
                    put("recordCount", total)
                    put("activeCount", active)
                    put("snapshotHash", newHash)
                }
                enqueueEventInternal(
                    db, "RESET:$epoch", epoch, LumaSyncContract.EVENT_SNAPSHOT_RESET,
                    0L, 0, payload.toString(), now, UUID.randomUUID().toString()
                )
            } else if (!wasReady || hashChanged) {
                val payload = JSONObject().apply {
                    put("reason", reason ?: "initial-migration")
                    put("recordCount", total)
                    put("activeCount", active)
                    put("snapshotHash", newHash)
                }
                enqueueEventInternal(
                    db, "READY:$epoch:$newHash", epoch, LumaSyncContract.EVENT_SNAPSHOT_READY,
                    0L, 0, payload.toString(), now, UUID.randomUUID().toString()
                )
            }

            putMeta(db, "source_epoch", epoch)
            putMeta(db, "snapshot_hash", newHash)
            putMeta(db, "mirror_ready", "1")
            putMeta(db, "updated_at", now)
            db.setTransactionSuccessful()
            return SnapshotResult(changed, epochChanged, total, active, newHash)
        } finally {
            db.endTransaction()
        }
    }

    fun syncPlans(epoch: String, reason: String?, items: JSONArray?, silent: Boolean = false): PlansSyncResult {
        val now = nowIso()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val prevHash = getMeta(db, "plans_hash", "")
            val wasReady = getMeta(db, "plans_ready", "0") == "1"

            db.delete("planned_sessions", null, null)
            var total = 0
            val modules = HashSet<String>()
            val inlineItems = JSONArray()
            if (items != null) {
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val planItemId = safeStr(item, "planItemId")
                    val moduleId = safeStr(item, "moduleId")
                    val scheduledDate = safeStr(item, "scheduledDate")
                    val day = item.optInt("day", 0)
                    if (planItemId.isEmpty() || moduleId.isEmpty() || scheduledDate.isEmpty() || day <= 0) continue
                    db.insertWithOnConflict("planned_sessions", null, plannedToValues(item, epoch, now), SQLiteDatabase.CONFLICT_REPLACE)
                    total++
                    modules.add(moduleId)
                    if (inlineItems.length() < MAX_INLINE_PLAN_ITEMS) {
                        inlineItems.put(item)
                    }
                }
            }

            val newHash = recomputePlansHash(db)
            val changed = !wasReady || newHash != prevHash

            if (changed && !silent) {
                val sup = ContentValues().apply {
                    put("state", "SUPERSEDED")
                    put("last_error", "superseded_by_newer_plans")
                }
                db.update(
                    "outbox_events", sup, "state = ? AND event_type = ?",
                    arrayOf("PENDING", LumaSyncContract.EVENT_PLANS_UPDATED)
                )
                val payload = JSONObject().apply {
                    put("plansSchemaVersion", LumaSyncContract.PLANS_SCHEMA_VERSION)
                    put("reason", reason ?: "plan-updated")
                    put("plannedCount", total)
                    put("moduleCount", modules.size)
                    put("plansHash", newHash)
                    put("updatedAt", now)
                    put("truncated", total > MAX_INLINE_PLAN_ITEMS)
                    put("items", if (total <= MAX_INLINE_PLAN_ITEMS) inlineItems else JSONArray())
                }
                enqueueEventInternal(
                    db, "PLANS:$epoch:$newHash:$now", epoch, LumaSyncContract.EVENT_PLANS_UPDATED,
                    0L, 0, payload.toString(), now, UUID.randomUUID().toString()
                )
            }

            putMeta(db, "plans_hash", newHash)
            putMeta(db, "plans_ready", "1")
            putMeta(db, "plans_updated_at", now)
            db.setTransactionSuccessful()
            return PlansSyncResult(changed, total, modules.size, newHash)
        } finally {
            db.endTransaction()
        }
    }

    fun recordInboundLumaEvent(
        eventId: String?,
        eventType: String,
        sourceApp: String?,
        schemaVersion: Int,
        day: Int,
        sessionId: String?,
        planItemId: String?,
        payloadJson: String,
        createdAtMs: Long
    ): String {
        if (eventId.isNullOrBlank()) return LumaSyncContract.ACK_REJECTED
        val now = nowIso()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("event_id", eventId.trim())
                put("event_type", eventType)
                put("source_app", sourceApp ?: LumaSyncContract.LUMA_PACKAGE)
                put("schema_version", schemaVersion)
                put("day", day)
                put("session_id", sessionId ?: "")
                put("plan_item_id", planItemId ?: "")
                put("payload_json", payloadJson)
                put("created_at_ms", if (createdAtMs > 0) createdAtMs else System.currentTimeMillis())
                put("received_at", now)
                put("applied_in_web", 0)
            }
            val rowId = db.insertWithOnConflict("inbound_luma_events", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            putMeta(db, "last_inbound_at", now)
            db.setTransactionSuccessful()
            return if (rowId == -1L) LumaSyncContract.ACK_DUPLICATE else LumaSyncContract.ACK_OK
        } finally {
            db.endTransaction()
        }
    }

    fun fetchPendingInboundLumaEvents(limit: Int = 200): List<InboundLumaEvent> {
        val out = mutableListOf<InboundLumaEvent>()
        val db = readableDatabase
        val clamped = limit.coerceIn(1, 500)
        db.query(
            "inbound_luma_events",
            arrayOf(
                "event_id", "event_type", "source_app", "schema_version",
                "day", "session_id", "plan_item_id", "payload_json", "created_at_ms", "received_at"
            ),
            "applied_in_web = 0",
            null, null, null,
            "created_at_ms ASC, rowid ASC",
            clamped.toString()
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    InboundLumaEvent(
                        eventId = c.getString(0),
                        eventType = c.getString(1),
                        sourceApp = c.getString(2),
                        schemaVersion = c.getInt(3),
                        day = c.getInt(4),
                        sessionId = c.getString(5),
                        planItemId = c.getString(6),
                        payloadJson = c.getString(7),
                        createdAtMs = c.getLong(8),
                        receivedAt = c.getString(9)
                    )
                )
            }
        }
        return out
    }

    fun markInboundLumaEventsApplied(eventIds: List<String>): Int {
        if (eventIds.isEmpty()) return 0
        val now = nowIso()
        var updated = 0
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("applied_in_web", 1)
                put("applied_at", now)
            }
            for (id in eventIds) {
                if (id.isBlank()) continue
                updated += db.update("inbound_luma_events", cv, "event_id = ?", arrayOf(id.trim()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return updated
    }

    fun fetchPendingEvents(limit: Int = 50): List<OutboxEvent> {
        val out = mutableListOf<OutboxEvent>()
        val db = readableDatabase
        db.query(
            "outbox_events",
            arrayOf(
                "seq", "event_id", "source_epoch", "event_type", "completion_id",
                "day", "payload_json", "created_at", "attempts", "next_retry_at"
            ),
            "state = ?",
            arrayOf("PENDING"),
            null, null, "seq ASC",
            limit.coerceIn(1, 200).toString()
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    OutboxEvent(
                        seq = c.getLong(0),
                        eventId = c.getString(1),
                        sourceEpoch = c.getString(2),
                        eventType = c.getString(3),
                        completionId = c.getLong(4),
                        day = c.getInt(5),
                        payloadJson = c.getString(6),
                        createdAt = c.getString(7),
                        attempts = c.getInt(8),
                        nextRetryAt = c.getLong(9)
                    )
                )
            }
        }
        return out
    }

    fun markEventAcked(seq: Long, ackedAt: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("state", "ACKED")
                put("acked_at", ackedAt)
                putNull("last_error")
            }
            db.update("outbox_events", cv, "seq = ?", arrayOf(seq.toString()))
            val prevAcked = getMeta(db, "last_acked_seq", "0").toLongOrNull() ?: 0L
            if (seq > prevAcked) putMeta(db, "last_acked_seq", seq.toString())
            putMeta(db, "last_sync_at", ackedAt)
            putMeta(db, "last_error", "")
            db.execSQL(
                "DELETE FROM outbox_events WHERE state IN ('ACKED', 'SUPERSEDED') AND seq NOT IN (" +
                    "SELECT seq FROM outbox_events WHERE state IN ('ACKED', 'SUPERSEDED') ORDER BY seq DESC LIMIT ?)",
                arrayOf<Any>(ACKED_RETENTION_LIMIT)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun markEventRetry(seq: Long, attempts: Int, nextRetryAtMs: Long, error: String?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("attempts", attempts)
                put("next_retry_at", nextRetryAtMs)
                put("last_error", error ?: "")
            }
            db.update("outbox_events", cv, "seq = ?", arrayOf(seq.toString()))
            putMeta(db, "last_error", error ?: "")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun markEventDeferred(seq: Long, error: String?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("state", "DEFERRED")
                put("last_error", error ?: "")
            }
            db.update("outbox_events", cv, "seq = ?", arrayOf(seq.toString()))
            putMeta(db, "last_error", error ?: "")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun enqueueSnapshotReadySignal(reason: String?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val epoch = getMeta(db, "source_epoch", "")
            val hash = getMeta(db, "snapshot_hash", "")
            if (epoch.isEmpty()) return
            val now = nowIso()
            val payload = JSONObject().apply {
                put("reason", reason ?: "full-sync-requested")
                put("snapshotHash", hash)
            }
            enqueueEventInternal(
                db, "SIGNAL:$epoch:$now", epoch, LumaSyncContract.EVENT_SNAPSHOT_READY,
                0L, 0, payload.toString(), now, UUID.randomUUID().toString()
            )
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            db.endTransaction()
        }
    }

    fun recordLastError(error: String?) {
        putMeta(writableDatabase, "last_error", error ?: "")
    }

    private fun scalarLong(db: SQLiteDatabase, sql: String, args: Array<String>? = null): Long {
        db.rawQuery(sql, args).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    fun queryMetaCursor(): Cursor {
        val db = readableDatabase
        val mc = MatrixCursor(
            arrayOf(
                "schema_version", "source_app", "ready", "source_epoch",
                "latest_seq", "active_count", "total_records",
                "pending_outbox_count", "snapshot_hash", "updated_at",
                "plans_schema_version", "planned_count", "plans_hash", "plans_updated_at"
            )
        )
        val ready = if (getMeta(db, "mirror_ready", "0") == "1") 1 else 0
        mc.addRow(
            arrayOf<Any>(
                LumaSyncContract.SCHEMA_VERSION,
                LumaSyncContract.BYTEWISE_PACKAGE,
                ready,
                getMeta(db, "source_epoch", ""),
                scalarLong(db, "SELECT COALESCE(MAX(seq), 0) FROM outbox_events"),
                scalarLong(db, "SELECT COUNT(*) FROM session_records WHERE is_active = 1"),
                scalarLong(db, "SELECT COUNT(*) FROM session_records"),
                scalarLong(db, "SELECT COUNT(*) FROM outbox_events WHERE state = ?", arrayOf("PENDING")),
                getMeta(db, "snapshot_hash", ""),
                getMeta(db, "updated_at", ""),
                LumaSyncContract.PLANS_SCHEMA_VERSION,
                scalarLong(db, "SELECT COUNT(*) FROM planned_sessions"),
                getMeta(db, "plans_hash", ""),
                getMeta(db, "plans_updated_at", "")
            )
        )
        return mc
    }

    fun queryEventsCursor(epochFilter: String?, sinceSeq: Long, limit: Int): Cursor {
        val db = readableDatabase
        val currentEpoch = getMeta(db, "source_epoch", "")
        val clampedLimit = limit.coerceIn(1, 2000)
        val safeSince = sinceSeq.coerceAtLeast(0L)
        if (!epochFilter.isNullOrEmpty() && epochFilter != currentEpoch) {
            return MatrixCursor(
                arrayOf("seq", "event_id", "source_epoch", "event_type", "completion_id", "day", "payload_json", "created_at")
            )
        }
        return db.query(
            "outbox_events",
            arrayOf("seq", "event_id", "source_epoch", "event_type", "completion_id", "day", "payload_json", "created_at"),
            "source_epoch = ? AND seq > ? AND state != ?",
            arrayOf(currentEpoch, safeSince.toString(), "SUPERSEDED"),
            null, null, "seq ASC",
            clampedLimit.toString()
        )
    }

    fun querySnapshotCursor(): Cursor {
        return readableDatabase.query(
            "session_records",
            arrayOf(
                "completion_id", "day", "session_id", "module_id", "module_name",
                "topic_id", "topic_name", "title", "phase",
                "completed_at", "local_date", "local_time",
                "reopened_at", "is_active", "source_epoch", "updated_at"
            ),
            null, null, null, null, "completion_id ASC"
        )
    }

    fun queryPlansCursor(exactDate: String?, fromDate: String?, toDate: String?, moduleId: String?): Cursor {
        val where = StringBuilder()
        val args = mutableListOf<String>()
        if (!exactDate.isNullOrEmpty()) {
            where.append("scheduled_date = ?")
            args.add(exactDate)
        } else {
            if (!fromDate.isNullOrEmpty()) {
                where.append("scheduled_date >= ?")
                args.add(fromDate)
            }
            if (!toDate.isNullOrEmpty()) {
                if (where.isNotEmpty()) where.append(" AND ")
                where.append("scheduled_date <= ?")
                args.add(toDate)
            }
        }
        if (!moduleId.isNullOrEmpty()) {
            if (where.isNotEmpty()) where.append(" AND ")
            where.append("module_id = ?")
            args.add(moduleId)
        }
        return readableDatabase.query(
            "planned_sessions",
            arrayOf(
                "plan_item_id", "module_id", "module_name", "scheduled_date",
                "day", "session_id", "topic_id", "topic_name", "title", "phase",
                "estimated_time", "day_focus", "order_in_day", "sessions_in_day",
                "plan_reason", "plan_updated_at", "source_epoch", "updated_at"
            ),
            where.toString().ifEmpty { null },
            if (args.isEmpty()) null else args.toTypedArray(),
            null, null,
            "scheduled_date ASC, module_id ASC, order_in_day ASC, day ASC"
        )
    }

    fun getStatus(context: Context): SyncStatus {
        val db = readableDatabase
        return SyncStatus(
            ready = getMeta(db, "mirror_ready", "0") == "1",
            peerTrusted = LumaSyncAuth.isTrustedPeerInstalled(context),
            sourceEpoch = getMeta(db, "source_epoch", ""),
            snapshotHash = getMeta(db, "snapshot_hash", ""),
            plansHash = getMeta(db, "plans_hash", ""),
            plansUpdatedAt = getMeta(db, "plans_updated_at", ""),
            lastAckedSeq = getMeta(db, "last_acked_seq", "0").toLongOrNull() ?: 0L,
            lastSyncAt = getMeta(db, "last_sync_at", ""),
            lastInboundAt = getMeta(db, "last_inbound_at", ""),
            lastError = getMeta(db, "last_error", ""),
            activeCount = scalarLong(db, "SELECT COUNT(*) FROM session_records WHERE is_active = 1"),
            totalRecords = scalarLong(db, "SELECT COUNT(*) FROM session_records"),
            plannedCount = scalarLong(db, "SELECT COUNT(*) FROM planned_sessions"),
            pendingCount = scalarLong(db, "SELECT COUNT(*) FROM outbox_events WHERE state = ?", arrayOf("PENDING")),
            pendingInboundCount = scalarLong(db, "SELECT COUNT(*) FROM inbound_luma_events WHERE applied_in_web = 0"),
            appliedInboundCount = scalarLong(db, "SELECT COUNT(*) FROM inbound_luma_events WHERE applied_in_web = 1")
        )
    }

    companion object {
        private const val DB_NAME = "bytewise_luma_sync.db"
        private const val DB_VERSION = 3
        private const val ACKED_RETENTION_LIMIT = 500
        private const val MAX_INLINE_PLAN_ITEMS = 250

        @Volatile
        private var instance: LumaSyncDbHelper? = null

        fun getInstance(context: Context): LumaSyncDbHelper =
            instance ?: synchronized(this) {
                instance ?: LumaSyncDbHelper(context.applicationContext).also { instance = it }
            }

        fun resetInstanceForTesting() {
            synchronized(this) {
                try {
                    instance?.close()
                } catch (_: Exception) {
                }
                instance = null
            }
        }

        fun nowIso(): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date())
        }
    }
}
