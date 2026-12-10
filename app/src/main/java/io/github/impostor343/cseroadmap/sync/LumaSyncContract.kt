package io.github.impostor343.cseroadmap.sync

import android.net.Uri

/**
 * Shared offline IPC contract between Bytewise (source of truth) and Luma (companion app).
 * 100% v1 + v2 backward-compatible with io.github.impostor343.luma.
 */
object LumaSyncContract {
    const val SCHEMA_VERSION = 1
    const val SCHEMA_VERSION_V2 = 2
    const val PLANS_SCHEMA_VERSION = 1

    const val BYTEWISE_PACKAGE = "io.github.impostor343.cseroadmap"
    const val LUMA_PACKAGE = "io.github.impostor343.luma"

    const val BYTEWISE_AUTHORITY = "$BYTEWISE_PACKAGE.lumasync"
    const val LUMA_INGEST_AUTHORITY = "$LUMA_PACKAGE.bytewiseingest"
    val LUMA_INGEST_URI: Uri = Uri.parse("content://$LUMA_INGEST_AUTHORITY")
    val LUMA_OUTBOUND_URI: Uri = Uri.parse("content://$LUMA_INGEST_AUTHORITY/outbound")

    const val PERM_BYTEWISE_READ = "$BYTEWISE_PACKAGE.permission.BYTEWISE_SYNC_READ"
    const val PERM_LUMA_INGEST = "$LUMA_PACKAGE.permission.LUMA_SYNC_INGEST"

    // Read-only ContentProvider paths served by BytewiseSyncProvider
    const val PATH_META = "meta"
    const val PATH_EVENTS = "events"
    const val PATH_SNAPSHOT = "snapshot"
    const val PATH_PLANS = "plans"

    // Binder call methods
    const val METHOD_INGEST_EVENT = "ingestEvent"
    const val METHOD_INGEST_LUMA_EVENT = "ingestLumaEvent"
    const val METHOD_ACK_OUTBOUND = "ackOutbound"

    const val KEY_SCHEMA_VERSION = "schemaVersion"
    const val KEY_SOURCE_APP = "sourceApp"
    const val KEY_SOURCE_EPOCH = "sourceEpoch"
    const val KEY_EVENT_ID = "eventId"
    const val KEY_EVENT_IDS = "eventIds"
    const val KEY_SEQ = "seq"
    const val KEY_EVENT_TYPE = "eventType"
    const val KEY_CREATED_AT = "createdAt"
    const val KEY_PAYLOAD_JSON = "payloadJson"

    const val KEY_STATUS = "status"
    const val KEY_APPLIED_SEQ = "appliedSeq"
    const val KEY_REASON = "reason"

    // Outbound event types (Bytewise -> Luma)
    const val EVENT_SESSION_COMPLETED = "SESSION_COMPLETED"
    const val EVENT_SESSION_REOPENED = "SESSION_REOPENED"
    const val EVENT_SNAPSHOT_RESET = "SNAPSHOT_RESET"
    const val EVENT_SNAPSHOT_READY = "SNAPSHOT_READY"
    const val EVENT_PLANS_UPDATED = "PLANS_UPDATED"
    const val EVENT_SESSION_REVIEW_UPDATED = "SESSION_REVIEW_UPDATED"
    const val EVENT_SESSION_NOTE_UPDATED = "SESSION_NOTE_UPDATED"

    // Inbound event types (Luma -> Bytewise)
    const val LUMA_EVENT_SESSION_COMPLETED = "LUMA_SESSION_COMPLETED"
    const val LUMA_EVENT_SESSION_REOPENED = "LUMA_SESSION_REOPENED"
    const val LUMA_EVENT_SESSION_SCHEDULED = "LUMA_SESSION_SCHEDULED"
    const val LUMA_EVENT_SESSION_REVIEW_SAVED = "LUMA_SESSION_REVIEW_SAVED"
    const val LUMA_EVENT_SESSION_MISSED = "LUMA_SESSION_MISSED"

    // Acknowledgement statuses
    const val ACK_OK = "ACK"
    const val ACK_DUPLICATE = "ACK_DUPLICATE"
    const val ACK_NEED_FULL_SYNC = "NEED_FULL_SYNC"
    const val ACK_REJECTED = "REJECTED"

    fun isV2OutboundEvent(eventType: String?): Boolean =
        eventType == EVENT_SESSION_REVIEW_UPDATED || eventType == EVENT_SESSION_NOTE_UPDATED

    fun isSupportedLumaInboundEvent(eventType: String?): Boolean =
        eventType == LUMA_EVENT_SESSION_COMPLETED ||
            eventType == LUMA_EVENT_SESSION_REOPENED ||
            eventType == LUMA_EVENT_SESSION_SCHEDULED ||
            eventType == LUMA_EVENT_SESSION_REVIEW_SAVED ||
            eventType == LUMA_EVENT_SESSION_MISSED
}
