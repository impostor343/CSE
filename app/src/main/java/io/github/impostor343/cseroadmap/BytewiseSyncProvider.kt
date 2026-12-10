package io.github.impostor343.cseroadmap

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import io.github.impostor343.cseroadmap.sync.LumaSyncAuth
import io.github.impostor343.cseroadmap.sync.LumaSyncContract
import io.github.impostor343.cseroadmap.sync.LumaSyncDbHelper
import io.github.impostor343.cseroadmap.sync.LumaSyncDispatcher
import org.json.JSONObject

/**
 * Offline IPC ContentProvider between Bytewise and Luma (v1 + two-way v2 compatible).
 * Authority: io.github.impostor343.cseroadmap.lumasync
 * Protected by signature-level BYTEWISE_SYNC_READ permission and runtime SHA-256 certificate equality.
 */
class BytewiseSyncProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        LumaSyncAuth.enforceTrustedCaller(context)
        val resp = Bundle()
        if (method != LumaSyncContract.METHOD_INGEST_LUMA_EVENT) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED)
            resp.putString(LumaSyncContract.KEY_REASON, "unsupported_method")
            return resp
        }
        if (extras == null) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED)
            resp.putString(LumaSyncContract.KEY_REASON, "missing_extras")
            return resp
        }

        val schemaVersion = extras.getInt(LumaSyncContract.KEY_SCHEMA_VERSION, 0)
        val sourceApp = extras.getString(LumaSyncContract.KEY_SOURCE_APP, "")
        val eventId = extras.getString(LumaSyncContract.KEY_EVENT_ID, "")
        val eventType = extras.getString(LumaSyncContract.KEY_EVENT_TYPE, "")
        val createdAtMs = extras.getLong(LumaSyncContract.KEY_CREATED_AT, 0L)
        val payloadJson = extras.getString(LumaSyncContract.KEY_PAYLOAD_JSON, "")

        if (schemaVersion < LumaSyncContract.SCHEMA_VERSION_V2) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED)
            resp.putString(LumaSyncContract.KEY_REASON, "unsupported_schema_version")
            return resp
        }
        if (sourceApp != LumaSyncContract.LUMA_PACKAGE) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED)
            resp.putString(LumaSyncContract.KEY_REASON, "invalid_source_app")
            return resp
        }
        if (eventId.isNullOrBlank()) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED)
            resp.putString(LumaSyncContract.KEY_REASON, "missing_event_id")
            return resp
        }
        if (!LumaSyncContract.isSupportedLumaInboundEvent(eventType)) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED)
            resp.putString(LumaSyncContract.KEY_REASON, "unsupported_event_type")
            return resp
        }
        if (payloadJson.isNullOrBlank()) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED)
            resp.putString(LumaSyncContract.KEY_REASON, "missing_payload")
            return resp
        }

        val parsed = try {
            JSONObject(payloadJson)
        } catch (_: Exception) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED)
            resp.putString(LumaSyncContract.KEY_REASON, "invalid_payload_json")
            return resp
        }

        var day = parsed.optInt("day", 0)
        val sessionId = parsed.optString("sessionId", "")
        val planItemId = parsed.optString("planItemId", "")
        if (day <= 0 && sessionId.length > 1 && (sessionId[0] == 'D' || sessionId[0] == 'd')) {
            day = sessionId.substring(1).toIntOrNull() ?: 0
        }

        val db = LumaSyncDbHelper.getInstance(requireContext())
        val ackStatus = db.recordInboundLumaEvent(
            eventId = eventId.trim(),
            eventType = eventType,
            sourceApp = sourceApp,
            schemaVersion = schemaVersion,
            day = day,
            sessionId = sessionId,
            planItemId = planItemId,
            payloadJson = payloadJson,
            createdAtMs = createdAtMs
        )
        if (ackStatus == LumaSyncContract.ACK_OK) {
            LumaSyncDispatcher.notifyInboundAvailable(1)
        }
        resp.putString(LumaSyncContract.KEY_STATUS, ackStatus)
        return resp
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        LumaSyncAuth.enforceTrustedCaller(context)
        val db = LumaSyncDbHelper.getInstance(requireContext())
        return when (MATCHER.match(uri)) {
            CODE_META -> db.queryMetaCursor()
            CODE_EVENTS -> {
                val sinceSeq = uri.getQueryParameter("sinceSeq")?.trim()?.toLongOrNull() ?: 0L
                val limit = (uri.getQueryParameter("limit")?.trim()?.toLongOrNull() ?: 500L).toInt()
                val epoch = uri.getQueryParameter("epoch")
                db.queryEventsCursor(epoch, sinceSeq, limit)
            }
            CODE_SNAPSHOT -> db.querySnapshotCursor()
            CODE_PLANS -> {
                val date = uri.getQueryParameter("date")
                val fromDate = uri.getQueryParameter("fromDate")
                val toDate = uri.getQueryParameter("toDate")
                val moduleId = uri.getQueryParameter("moduleId")
                db.queryPlansCursor(date, fromDate, toDate, moduleId)
            }
            else -> throw IllegalArgumentException("Unsupported URI: $uri")
        }
    }

    override fun getType(uri: Uri): String {
        LumaSyncAuth.enforceTrustedCaller(context)
        return when (MATCHER.match(uri)) {
            CODE_META -> "vnd.android.cursor.item/vnd.${LumaSyncContract.BYTEWISE_AUTHORITY}.meta"
            CODE_EVENTS -> "vnd.android.cursor.dir/vnd.${LumaSyncContract.BYTEWISE_AUTHORITY}.events"
            CODE_SNAPSHOT -> "vnd.android.cursor.dir/vnd.${LumaSyncContract.BYTEWISE_AUTHORITY}.snapshot"
            CODE_PLANS -> "vnd.android.cursor.dir/vnd.${LumaSyncContract.BYTEWISE_AUTHORITY}.plans"
            else -> throw IllegalArgumentException("Unsupported URI: $uri")
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        LumaSyncAuth.enforceTrustedCaller(context)
        throw UnsupportedOperationException("BytewiseSyncProvider is read-only for table mutations")
    }

    override fun bulkInsert(uri: Uri, values: Array<out ContentValues>): Int {
        LumaSyncAuth.enforceTrustedCaller(context)
        throw UnsupportedOperationException("BytewiseSyncProvider is read-only for table mutations")
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        LumaSyncAuth.enforceTrustedCaller(context)
        throw UnsupportedOperationException("BytewiseSyncProvider is read-only for table mutations")
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        LumaSyncAuth.enforceTrustedCaller(context)
        throw UnsupportedOperationException("BytewiseSyncProvider is read-only for table mutations")
    }

    companion object {
        private const val CODE_META = 1
        private const val CODE_EVENTS = 2
        private const val CODE_SNAPSHOT = 3
        private const val CODE_PLANS = 4

        private val MATCHER = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(LumaSyncContract.BYTEWISE_AUTHORITY, LumaSyncContract.PATH_META, CODE_META)
            addURI(LumaSyncContract.BYTEWISE_AUTHORITY, LumaSyncContract.PATH_EVENTS, CODE_EVENTS)
            addURI(LumaSyncContract.BYTEWISE_AUTHORITY, LumaSyncContract.PATH_SNAPSHOT, CODE_SNAPSHOT)
            addURI(LumaSyncContract.BYTEWISE_AUTHORITY, LumaSyncContract.PATH_PLANS, CODE_PLANS)
        }
    }
}
