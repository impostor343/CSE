#!/usr/bin/env python3
"""Adds the offline Bytewise -> Luma Android synchronization bridge, private SQLite mirror/outbox,
read-only ContentProvider, and signature-verified IPC manifest entries to the generated Capacitor Android project.

Run from the repo root AFTER `npx cap add android` and `python3 android-build/add_widgets.py`.
Uses only the Python standard library. Idempotent (safe to run multiple times)."""

import json
import os
import re
import sys

LUMA_PKG = "io.github.impostor343.luma"

cfg = json.load(open("capacitor.config.json", encoding="utf-8"))
PKG = cfg["appId"]
app = os.path.join("android", "app", "src", "main")
java_dir = os.path.join(app, "java", *PKG.split("."))
manifest_path = os.path.join(app, "AndroidManifest.xml")

if not os.path.isdir(java_dir):
    sys.exit("add_luma_sync: Android project not found at " + java_dir)
if not os.path.isfile(manifest_path):
    sys.exit("add_luma_sync: AndroidManifest.xml not found at " + manifest_path)


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)
    print("wrote", path)


JAVA = {}

JAVA["LumaSyncContract.java"] = r'''package PKG;

import android.net.Uri;

/**
 * Shared offline IPC contract between Bytewise (source of truth) and Luma (read-only consumer).
 */
public final class LumaSyncContract {
    private LumaSyncContract() {}

    public static final int SCHEMA_VERSION = 1;
    public static final int SCHEMA_VERSION_V2 = 2;
    public static final int PLANS_SCHEMA_VERSION = 1;

    public static final String BYTEWISE_PACKAGE = "PKG";
    public static final String LUMA_PACKAGE = "LUMA_PKG";

    public static final String BYTEWISE_AUTHORITY = BYTEWISE_PACKAGE + ".lumasync";
    public static final String LUMA_INGEST_AUTHORITY = LUMA_PACKAGE + ".bytewiseingest";
    public static final Uri LUMA_INGEST_URI = Uri.parse("content://" + LUMA_INGEST_AUTHORITY);
    public static final Uri LUMA_OUTBOUND_URI = Uri.parse("content://" + LUMA_INGEST_AUTHORITY + "/outbound");

    public static final String PERM_BYTEWISE_READ = BYTEWISE_PACKAGE + ".permission.BYTEWISE_SYNC_READ";
    public static final String PERM_LUMA_INGEST = LUMA_PACKAGE + ".permission.LUMA_SYNC_INGEST";

    // Read-only ContentProvider paths served by BytewiseSyncProvider
    public static final String PATH_META = "meta";
    public static final String PATH_EVENTS = "events";
    public static final String PATH_SNAPSHOT = "snapshot";
    public static final String PATH_PLANS = "plans";

    // Binder call methods
    public static final String METHOD_INGEST_EVENT = "ingestEvent";
    public static final String METHOD_INGEST_LUMA_EVENT = "ingestLumaEvent";
    public static final String METHOD_ACK_OUTBOUND = "ackOutbound";

    public static final String KEY_SCHEMA_VERSION = "schemaVersion";
    public static final String KEY_SOURCE_APP = "sourceApp";
    public static final String KEY_SOURCE_EPOCH = "sourceEpoch";
    public static final String KEY_EVENT_ID = "eventId";
    public static final String KEY_EVENT_IDS = "eventIds";
    public static final String KEY_SEQ = "seq";
    public static final String KEY_EVENT_TYPE = "eventType";
    public static final String KEY_CREATED_AT = "createdAt";
    public static final String KEY_PAYLOAD_JSON = "payloadJson";

    public static final String KEY_STATUS = "status";
    public static final String KEY_APPLIED_SEQ = "appliedSeq";
    public static final String KEY_REASON = "reason";

    // Outbound event types (Bytewise -> Luma)
    public static final String EVENT_SESSION_COMPLETED = "SESSION_COMPLETED";
    public static final String EVENT_SESSION_REOPENED = "SESSION_REOPENED";
    public static final String EVENT_SNAPSHOT_RESET = "SNAPSHOT_RESET";
    public static final String EVENT_SNAPSHOT_READY = "SNAPSHOT_READY";
    public static final String EVENT_PLANS_UPDATED = "PLANS_UPDATED";
    public static final String EVENT_SESSION_REVIEW_UPDATED = "SESSION_REVIEW_UPDATED";
    public static final String EVENT_SESSION_NOTE_UPDATED = "SESSION_NOTE_UPDATED";

    // Inbound event types (Luma -> Bytewise)
    public static final String LUMA_EVENT_SESSION_COMPLETED = "LUMA_SESSION_COMPLETED";
    public static final String LUMA_EVENT_SESSION_REOPENED = "LUMA_SESSION_REOPENED";
    public static final String LUMA_EVENT_SESSION_SCHEDULED = "LUMA_SESSION_SCHEDULED";
    public static final String LUMA_EVENT_SESSION_REVIEW_SAVED = "LUMA_SESSION_REVIEW_SAVED";
    public static final String LUMA_EVENT_SESSION_MISSED = "LUMA_SESSION_MISSED";

    // Acknowledgement statuses
    public static final String ACK_OK = "ACK";
    public static final String ACK_DUPLICATE = "ACK_DUPLICATE";
    public static final String ACK_NEED_FULL_SYNC = "NEED_FULL_SYNC";
    public static final String ACK_REJECTED = "REJECTED";

    public static boolean isV2OutboundEvent(String eventType) {
        return EVENT_SESSION_REVIEW_UPDATED.equals(eventType)
                || EVENT_SESSION_NOTE_UPDATED.equals(eventType);
    }

    public static boolean isSupportedLumaInboundEvent(String eventType) {
        return LUMA_EVENT_SESSION_COMPLETED.equals(eventType)
                || LUMA_EVENT_SESSION_REOPENED.equals(eventType)
                || LUMA_EVENT_SESSION_SCHEDULED.equals(eventType)
                || LUMA_EVENT_SESSION_REVIEW_SAVED.equals(eventType)
                || LUMA_EVENT_SESSION_MISSED.equals(eventType);
    }
}
'''

JAVA["LumaSyncAuth.java"] = r'''package PKG;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Process;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Offline mutual authentication for Bytewise <-> Luma IPC.
 * Enforces both Android signature matching and runtime SHA-256 signing certificate equality.
 */
public final class LumaSyncAuth {
    private LumaSyncAuth() {}

    public static void enforceTrustedCaller(Context context) {
        if (context == null) {
            throw new SecurityException("Missing context for caller authentication");
        }
        int callingUid = Binder.getCallingUid();
        if (callingUid == Process.myUid()) {
            return;
        }
        PackageManager pm = context.getPackageManager();
        String[] packages = pm.getPackagesForUid(callingUid);
        if (packages == null || packages.length == 0) {
            throw new SecurityException("Unable to resolve calling package");
        }
        boolean matchesLuma = false;
        for (String pkg : packages) {
            if (LumaSyncContract.LUMA_PACKAGE.equals(pkg)) {
                matchesLuma = true;
                break;
            }
        }
        if (!matchesLuma) {
            throw new SecurityException("Caller package is not authorized");
        }
        if (!isTrustedLumaSignature(context)) {
            throw new SecurityException("Caller signing certificate does not match Bytewise");
        }
    }

    public static boolean isTrustedPeerInstalled(Context context) {
        if (context == null) {
            return false;
        }
        try {
            PackageManager pm = context.getPackageManager();
            ProviderInfo provider = pm.resolveContentProvider(LumaSyncContract.LUMA_INGEST_AUTHORITY, 0);
            if (provider == null || !LumaSyncContract.LUMA_PACKAGE.equals(provider.packageName)) {
                return false;
            }
            return isTrustedLumaSignature(context);
        } catch (Exception ex) {
            return false;
        }
    }

    public static boolean isTrustedLumaSignature(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            if (pm.checkSignatures(context.getPackageName(), LumaSyncContract.LUMA_PACKAGE)
                    != PackageManager.SIGNATURE_MATCH) {
                return false;
            }
            Set<String> selfCerts = getCertSha256Set(pm, context.getPackageName());
            Set<String> peerCerts = getCertSha256Set(pm, LumaSyncContract.LUMA_PACKAGE);
            if (selfCerts.isEmpty() || peerCerts.isEmpty()) {
                return false;
            }
            for (String digest : selfCerts) {
                if (peerCerts.contains(digest)) {
                    return true;
                }
            }
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static Set<String> getCertSha256Set(PackageManager pm, String packageName) {
        Set<String> out = new HashSet<>();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageInfo info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES);
                if (info == null || info.signingInfo == null) {
                    return out;
                }
                SigningInfo si = info.signingInfo;
                Signature[] sigs = si.hasMultipleSigners()
                        ? si.getApkContentsSigners()
                        : si.getSigningCertificateHistory();
                if (sigs != null) {
                    for (Signature s : sigs) {
                        String d = sha256Hex(s.toByteArray());
                        if (d != null) {
                            out.add(d);
                        }
                    }
                }
            } else {
                PackageInfo info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
                if (info != null && info.signatures != null) {
                    for (Signature s : info.signatures) {
                        String d = sha256Hex(s.toByteArray());
                        if (d != null) {
                            out.add(d);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // Package not installed or inaccessible
        }
        return out;
    }

    public static String sha256Hex(byte[] data) {
        if (data == null) {
            return null;
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception ex) {
            return null;
        }
    }
}
'''

JAVA["LumaSyncDbHelper.java"] = r'''package PKG;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Private SQLite storage owned exclusively by Bytewise for offline Luma synchronization.
 * Stores:
 *   1) session_records:  canonical read-only mirror of Bytewise completions (active + reopened)
 *   2) planned_sessions: canonical read-only mirror of Bytewise date-wise planned lectures
 *   3) outbox_events:    durable append-only delivery queue with deduplication and retry state
 *   4) sync_meta:        sync lineage (source_epoch), snapshot/plans hashes, and watermark state
 */
public final class LumaSyncDbHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "bytewise_luma_sync.db";
    private static final int DB_VERSION = 3;
    private static final int ACKED_RETENTION_LIMIT = 500;
    private static final int MAX_INLINE_PLAN_ITEMS = 250;

    private static volatile LumaSyncDbHelper instance;

    public static LumaSyncDbHelper getInstance(Context context) {
        if (instance == null) {
            synchronized (LumaSyncDbHelper.class) {
                if (instance == null) {
                    instance = new LumaSyncDbHelper(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    public static final class OutboxEvent {
        public final long seq;
        public final String eventId;
        public final String sourceEpoch;
        public final String eventType;
        public final long completionId;
        public final int day;
        public final String payloadJson;
        public final String createdAt;
        public final int attempts;
        public final long nextRetryAt;

        public OutboxEvent(long seq, String eventId, String sourceEpoch, String eventType,
                           long completionId, int day, String payloadJson, String createdAt,
                           int attempts, long nextRetryAt) {
            this.seq = seq;
            this.eventId = eventId;
            this.sourceEpoch = sourceEpoch;
            this.eventType = eventType;
            this.completionId = completionId;
            this.day = day;
            this.payloadJson = payloadJson;
            this.createdAt = createdAt;
            this.attempts = attempts;
            this.nextRetryAt = nextRetryAt;
        }
    }

    public static final class EnqueueResult {
        public final boolean enqueued;
        public final long seq;
        public final String eventId;
        public final String snapshotHash;

        public EnqueueResult(boolean enqueued, long seq, String eventId, String snapshotHash) {
            this.enqueued = enqueued;
            this.seq = seq;
            this.eventId = eventId;
            this.snapshotHash = snapshotHash;
        }
    }

    public static final class SnapshotResult {
        public final boolean changed;
        public final boolean epochChanged;
        public final int recordCount;
        public final int activeCount;
        public final String snapshotHash;

        public SnapshotResult(boolean changed, boolean epochChanged, int recordCount,
                              int activeCount, String snapshotHash) {
            this.changed = changed;
            this.epochChanged = epochChanged;
            this.recordCount = recordCount;
            this.activeCount = activeCount;
            this.snapshotHash = snapshotHash;
        }
    }

    public static final class PlansSyncResult {
        public final boolean changed;
        public final int plannedCount;
        public final int moduleCount;
        public final String plansHash;

        public PlansSyncResult(boolean changed, int plannedCount, int moduleCount, String plansHash) {
            this.changed = changed;
            this.plannedCount = plannedCount;
            this.moduleCount = moduleCount;
            this.plansHash = plansHash;
        }
    }

    private LumaSyncDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        setWriteAheadLoggingEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
            "CREATE TABLE session_records (" +
            "  completion_id INTEGER PRIMARY KEY," +
            "  day INTEGER NOT NULL," +
            "  session_id TEXT NOT NULL," +
            "  module_id TEXT NOT NULL," +
            "  module_name TEXT NOT NULL," +
            "  topic_id TEXT NOT NULL," +
            "  topic_name TEXT NOT NULL," +
            "  title TEXT NOT NULL," +
            "  phase TEXT NOT NULL," +
            "  completed_at TEXT NOT NULL," +
            "  local_date TEXT NOT NULL," +
            "  local_time TEXT NOT NULL," +
            "  reopened_at TEXT," +
            "  is_active INTEGER NOT NULL," +
            "  source_epoch TEXT NOT NULL," +
            "  updated_at TEXT NOT NULL" +
            ")"
        );
        db.execSQL("CREATE INDEX idx_session_records_day ON session_records(day)");
        db.execSQL("CREATE INDEX idx_session_records_active ON session_records(is_active)");

        db.execSQL(
            "CREATE TABLE outbox_events (" +
            "  seq INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  event_id TEXT NOT NULL UNIQUE," +
            "  dedupe_key TEXT NOT NULL UNIQUE," +
            "  source_epoch TEXT NOT NULL," +
            "  event_type TEXT NOT NULL," +
            "  completion_id INTEGER NOT NULL," +
            "  day INTEGER NOT NULL," +
            "  payload_json TEXT NOT NULL," +
            "  created_at TEXT NOT NULL," +
            "  state TEXT NOT NULL," +
            "  attempts INTEGER NOT NULL DEFAULT 0," +
            "  next_retry_at INTEGER NOT NULL DEFAULT 0," +
            "  acked_at TEXT," +
            "  last_error TEXT" +
            ")"
        );
        db.execSQL("CREATE INDEX idx_outbox_state_seq ON outbox_events(state, seq)");
        db.execSQL("CREATE INDEX idx_outbox_epoch_seq ON outbox_events(source_epoch, seq)");

        db.execSQL(
            "CREATE TABLE sync_meta (" +
            "  k TEXT PRIMARY KEY," +
            "  v TEXT NOT NULL" +
            ")"
        );

        createPlannedSessionsTable(db);
        createInboundLumaEventsTable(db);
    }

    private void createPlannedSessionsTable(SQLiteDatabase db) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS planned_sessions (" +
            "  plan_item_id TEXT PRIMARY KEY," +
            "  module_id TEXT NOT NULL," +
            "  module_name TEXT NOT NULL," +
            "  scheduled_date TEXT NOT NULL," +
            "  day INTEGER NOT NULL," +
            "  session_id TEXT NOT NULL," +
            "  topic_id TEXT NOT NULL," +
            "  topic_name TEXT NOT NULL," +
            "  title TEXT NOT NULL," +
            "  phase TEXT NOT NULL," +
            "  estimated_time TEXT NOT NULL," +
            "  day_focus TEXT NOT NULL," +
            "  order_in_day INTEGER NOT NULL," +
            "  sessions_in_day INTEGER NOT NULL," +
            "  plan_reason TEXT NOT NULL," +
            "  plan_updated_at TEXT NOT NULL," +
            "  source_epoch TEXT NOT NULL," +
            "  updated_at TEXT NOT NULL" +
            ")"
        );
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_planned_sessions_date ON planned_sessions(scheduled_date, order_in_day)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_planned_sessions_module ON planned_sessions(module_id)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_planned_sessions_day ON planned_sessions(day)");
    }

    private void createInboundLumaEventsTable(SQLiteDatabase db) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS inbound_luma_events (" +
            "  event_id TEXT PRIMARY KEY," +
            "  event_type TEXT NOT NULL," +
            "  source_app TEXT NOT NULL," +
            "  schema_version INTEGER NOT NULL," +
            "  day INTEGER NOT NULL DEFAULT 0," +
            "  session_id TEXT NOT NULL DEFAULT ''," +
            "  plan_item_id TEXT NOT NULL DEFAULT ''," +
            "  payload_json TEXT NOT NULL," +
            "  created_at_ms INTEGER NOT NULL DEFAULT 0," +
            "  received_at TEXT NOT NULL," +
            "  applied_in_web INTEGER NOT NULL DEFAULT 0," +
            "  applied_at TEXT" +
            ")"
        );
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_inbound_luma_pending ON inbound_luma_events(applied_in_web, created_at_ms)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createPlannedSessionsTable(db);
        }
        if (oldVersion < 3) {
            createInboundLumaEventsTable(db);
        }
    }

    public static String nowIso() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        return fmt.format(new Date());
    }

    private static String safeStr(JSONObject obj, String key) {
        if (obj == null || obj.isNull(key)) {
            return "";
        }
        return obj.optString(key, "");
    }

    private static String nullableStr(JSONObject obj, String key) {
        if (obj == null || obj.isNull(key)) {
            return null;
        }
        String v = obj.optString(key, "");
        return v.isEmpty() ? null : v;
    }

    private void putMeta(SQLiteDatabase db, String key, String value) {
        ContentValues cv = new ContentValues();
        cv.put("k", key);
        cv.put("v", value == null ? "" : value);
        db.insertWithOnConflict("sync_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private String getMeta(SQLiteDatabase db, String key, String fallback) {
        Cursor c = db.query("sync_meta", new String[]{"v"}, "k = ?", new String[]{key}, null, null, null);
        try {
            if (c.moveToFirst()) {
                return c.getString(0);
            }
            return fallback;
        } finally {
            c.close();
        }
    }

    private ContentValues recordToValues(JSONObject rec, String epoch, String updatedAt) {
        long completionId = rec.optLong("completionId", -1L);
        int day = rec.optInt("day", 0);
        String reopenedAt = nullableStr(rec, "reopenedAt");
        int isActive = (reopenedAt == null && rec.optBoolean("isActive", true)) ? 1 : 0;
        ContentValues cv = new ContentValues();
        cv.put("completion_id", completionId);
        cv.put("day", day);
        cv.put("session_id", safeStr(rec, "sessionId"));
        cv.put("module_id", safeStr(rec, "moduleId"));
        cv.put("module_name", safeStr(rec, "moduleName"));
        cv.put("topic_id", safeStr(rec, "topicId"));
        cv.put("topic_name", safeStr(rec, "topicName"));
        cv.put("title", safeStr(rec, "title"));
        cv.put("phase", safeStr(rec, "phase"));
        cv.put("completed_at", safeStr(rec, "completedAt"));
        cv.put("local_date", safeStr(rec, "localDate"));
        cv.put("local_time", safeStr(rec, "localTime"));
        if (reopenedAt == null) {
            cv.putNull("reopened_at");
        } else {
            cv.put("reopened_at", reopenedAt);
        }
        cv.put("is_active", isActive);
        cv.put("source_epoch", epoch);
        cv.put("updated_at", updatedAt);
        return cv;
    }

    private String recomputeSnapshotHash(SQLiteDatabase db) {
        StringBuilder sb = new StringBuilder();
        Cursor c = db.query(
            "session_records",
            new String[]{"completion_id", "day", "session_id", "completed_at", "reopened_at", "is_active"},
            null, null, null, null, "completion_id ASC"
        );
        try {
            while (c.moveToNext()) {
                sb.append(c.getLong(0)).append('|')
                  .append(c.getInt(1)).append('|')
                  .append(c.getString(2)).append('|')
                  .append(c.getString(3)).append('|')
                  .append(c.isNull(4) ? "" : c.getString(4)).append('|')
                  .append(c.getInt(5)).append('\n');
            }
        } finally {
            c.close();
        }
        String hash = LumaSyncAuth.sha256Hex(sb.toString().getBytes(StandardCharsets.UTF_8));
        return hash == null ? "" : hash;
    }

    private ContentValues plannedToValues(JSONObject item, String epoch, String updatedAt) {
        ContentValues cv = new ContentValues();
        cv.put("plan_item_id", safeStr(item, "planItemId"));
        cv.put("module_id", safeStr(item, "moduleId"));
        cv.put("module_name", safeStr(item, "moduleName"));
        cv.put("scheduled_date", safeStr(item, "scheduledDate"));
        cv.put("day", item.optInt("day", 0));
        cv.put("session_id", safeStr(item, "sessionId"));
        cv.put("topic_id", safeStr(item, "topicId"));
        cv.put("topic_name", safeStr(item, "topicName"));
        cv.put("title", safeStr(item, "title"));
        cv.put("phase", safeStr(item, "phase"));
        cv.put("estimated_time", safeStr(item, "estimatedTime"));
        cv.put("day_focus", safeStr(item, "dayFocus"));
        cv.put("order_in_day", item.optInt("orderInDay", 0));
        cv.put("sessions_in_day", item.optInt("sessionsInDay", 1));
        cv.put("plan_reason", safeStr(item, "planReason"));
        cv.put("plan_updated_at", safeStr(item, "planUpdatedAt"));
        cv.put("source_epoch", epoch);
        cv.put("updated_at", updatedAt);
        return cv;
    }

    private String recomputePlansHash(SQLiteDatabase db) {
        StringBuilder sb = new StringBuilder();
        Cursor c = db.query(
            "planned_sessions",
            new String[]{"plan_item_id", "module_id", "scheduled_date", "day", "order_in_day", "sessions_in_day", "day_focus"},
            null, null, null, null, "scheduled_date ASC, module_id ASC, order_in_day ASC, day ASC"
        );
        try {
            while (c.moveToNext()) {
                sb.append(c.getString(0)).append('|')
                  .append(c.getString(1)).append('|')
                  .append(c.getString(2)).append('|')
                  .append(c.getInt(3)).append('|')
                  .append(c.getInt(4)).append('|')
                  .append(c.getInt(5)).append('|')
                  .append(c.getString(6)).append('\n');
            }
        } finally {
            c.close();
        }
        String hash = LumaSyncAuth.sha256Hex(sb.toString().getBytes(StandardCharsets.UTF_8));
        return hash == null ? "" : hash;
    }

    private long enqueueEventInternal(SQLiteDatabase db, String dedupeKey, String epoch,
                                      String eventType, long completionId, int day,
                                      String payloadJson, String createdAt, String eventId) {
        ContentValues ev = new ContentValues();
        ev.put("event_id", eventId);
        ev.put("dedupe_key", dedupeKey);
        ev.put("source_epoch", epoch);
        ev.put("event_type", eventType);
        ev.put("completion_id", completionId);
        ev.put("day", day);
        ev.put("payload_json", payloadJson);
        ev.put("created_at", createdAt);
        ev.put("state", "PENDING");
        ev.put("attempts", 0);
        ev.put("next_retry_at", 0L);
        return db.insertWithOnConflict("outbox_events", null, ev, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public EnqueueResult recordCompletion(String epoch, JSONObject rec) throws Exception {
        return recordCompletion(epoch, rec, false);
    }

    public EnqueueResult recordCompletion(String epoch, JSONObject rec, boolean silent) throws Exception {
        long completionId = rec.optLong("completionId", -1L);
        int day = rec.optInt("day", 0);
        if (completionId <= 0 || day <= 0) {
            throw new IllegalArgumentException("Invalid completion record");
        }
        String now = nowIso();
        String eventId = UUID.randomUUID().toString();
        String dedupeKey = "COMP:" + epoch + ":" + completionId;

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.insertWithOnConflict("session_records", null, recordToValues(rec, epoch, now),
                    SQLiteDatabase.CONFLICT_REPLACE);
            long seq = -1L;
            if (!silent) {
                seq = enqueueEventInternal(db, dedupeKey, epoch,
                        LumaSyncContract.EVENT_SESSION_COMPLETED, completionId, day,
                        rec.toString(), now, eventId);
            }
            String hash = recomputeSnapshotHash(db);
            putMeta(db, "source_epoch", epoch);
            putMeta(db, "snapshot_hash", hash);
            putMeta(db, "mirror_ready", "1");
            putMeta(db, "updated_at", now);
            db.setTransactionSuccessful();
            return new EnqueueResult(seq > 0, seq, eventId, hash);
        } finally {
            db.endTransaction();
        }
    }

    public int recordReopen(String epoch, String reopenedAt, JSONArray records) throws Exception {
        return recordReopen(epoch, reopenedAt, records, false);
    }

    public int recordReopen(String epoch, String reopenedAt, JSONArray records, boolean silent) throws Exception {
        if (records == null || records.length() == 0) {
            return 0;
        }
        String now = nowIso();
        String effectiveReopenedAt = (reopenedAt == null || reopenedAt.isEmpty()) ? now : reopenedAt;
        int enqueuedCount = 0;

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (int i = 0; i < records.length(); i++) {
                JSONObject rec = records.optJSONObject(i);
                if (rec == null) {
                    continue;
                }
                long completionId = rec.optLong("completionId", -1L);
                int day = rec.optInt("day", 0);
                if (completionId <= 0 || day <= 0) {
                    continue;
                }
                rec.put("reopenedAt", effectiveReopenedAt);
                rec.put("isActive", false);
                db.insertWithOnConflict("session_records", null, recordToValues(rec, epoch, now),
                        SQLiteDatabase.CONFLICT_REPLACE);
                if (!silent) {
                    String eventId = UUID.randomUUID().toString();
                    String dedupeKey = "REOPEN:" + epoch + ":" + completionId + ":" + effectiveReopenedAt;
                    long seq = enqueueEventInternal(db, dedupeKey, epoch,
                            LumaSyncContract.EVENT_SESSION_REOPENED, completionId, day,
                            rec.toString(), now, eventId);
                    if (seq > 0) {
                        enqueuedCount++;
                    }
                }
            }
            String hash = recomputeSnapshotHash(db);
            putMeta(db, "source_epoch", epoch);
            putMeta(db, "snapshot_hash", hash);
            putMeta(db, "mirror_ready", "1");
            putMeta(db, "updated_at", now);
            db.setTransactionSuccessful();
            return enqueuedCount;
        } finally {
            db.endTransaction();
        }
    }

    public EnqueueResult recordSessionReviewOrNote(String epoch, String eventType, int day, JSONObject payload)
            throws Exception {
        if (!LumaSyncContract.isV2OutboundEvent(eventType) || day <= 0 || payload == null) {
            throw new IllegalArgumentException("Invalid review or note event");
        }
        String now = nowIso();
        String eventId = UUID.randomUUID().toString();
        String dedupeKey = eventType + ":" + epoch + ":" + day + ":" + now + ":" + eventId;

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            // Supersede earlier pending review/note updates for the same day & type to coalesce rapid edits.
            ContentValues sup = new ContentValues();
            sup.put("state", "SUPERSEDED");
            sup.put("last_error", "superseded_by_newer_edit");
            db.update("outbox_events", sup, "state = ? AND event_type = ? AND day = ?",
                    new String[]{"PENDING", eventType, String.valueOf(day)});

            long seq = enqueueEventInternal(db, dedupeKey, epoch, eventType, 0L, day,
                    payload.toString(), now, eventId);
            putMeta(db, "source_epoch", epoch);
            putMeta(db, "updated_at", now);
            db.setTransactionSuccessful();
            return new EnqueueResult(seq > 0, seq, eventId, getMeta(db, "snapshot_hash", ""));
        } finally {
            db.endTransaction();
        }
    }

    public SnapshotResult syncSnapshot(String epoch, String reason, boolean forceReset, JSONArray records)
            throws Exception {
        String now = nowIso();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            String prevEpoch = getMeta(db, "source_epoch", "");
            String prevHash = getMeta(db, "snapshot_hash", "");
            boolean wasReady = "1".equals(getMeta(db, "mirror_ready", "0"));
            boolean epochChanged = forceReset || (!prevEpoch.isEmpty() && !prevEpoch.equals(epoch));

            // Rebuild session_records inside the transaction, then compare deterministic hashes.
            db.delete("session_records", null, null);
            int total = 0;
            int active = 0;
            if (records != null) {
                for (int i = 0; i < records.length(); i++) {
                    JSONObject rec = records.optJSONObject(i);
                    if (rec == null) {
                        continue;
                    }
                    long completionId = rec.optLong("completionId", -1L);
                    int day = rec.optInt("day", 0);
                    if (completionId <= 0 || day <= 0) {
                        continue;
                    }
                    ContentValues cv = recordToValues(rec, epoch, now);
                    db.insertWithOnConflict("session_records", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                    total++;
                    if (cv.getAsInteger("is_active") == 1) {
                        active++;
                    }
                }
            }

            String newHash = recomputeSnapshotHash(db);
            boolean hashChanged = !newHash.equals(prevHash);
            boolean changed = !wasReady || epochChanged || hashChanged;

            if (epochChanged) {
                // Supersede any pending delta events from prior epochs so Luma cleanly recovers via /snapshot.
                ContentValues sup = new ContentValues();
                sup.put("state", "SUPERSEDED");
                sup.put("last_error", "superseded_by_epoch_reset");
                db.update("outbox_events", sup, "state = ? AND source_epoch != ?",
                        new String[]{"PENDING", epoch});

                JSONObject payload = new JSONObject();
                payload.put("reason", reason == null ? "backup-restore" : reason);
                payload.put("recordCount", total);
                payload.put("activeCount", active);
                payload.put("snapshotHash", newHash);
                enqueueEventInternal(db, "RESET:" + epoch, epoch,
                        LumaSyncContract.EVENT_SNAPSHOT_RESET, 0L, 0,
                        payload.toString(), now, UUID.randomUUID().toString());
            } else if (!wasReady || hashChanged) {
                JSONObject payload = new JSONObject();
                payload.put("reason", reason == null ? "initial-migration" : reason);
                payload.put("recordCount", total);
                payload.put("activeCount", active);
                payload.put("snapshotHash", newHash);
                enqueueEventInternal(db, "READY:" + epoch + ":" + newHash, epoch,
                        LumaSyncContract.EVENT_SNAPSHOT_READY, 0L, 0,
                        payload.toString(), now, UUID.randomUUID().toString());
            }

            putMeta(db, "source_epoch", epoch);
            putMeta(db, "snapshot_hash", newHash);
            putMeta(db, "mirror_ready", "1");
            putMeta(db, "updated_at", now);
            db.setTransactionSuccessful();
            return new SnapshotResult(changed, epochChanged, total, active, newHash);
        } finally {
            db.endTransaction();
        }
    }

    public PlansSyncResult syncPlans(String epoch, String reason, JSONArray items) throws Exception {
        return syncPlans(epoch, reason, items, false);
    }

    public PlansSyncResult syncPlans(String epoch, String reason, JSONArray items, boolean silent) throws Exception {
        String now = nowIso();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            String prevHash = getMeta(db, "plans_hash", "");
            boolean wasReady = "1".equals(getMeta(db, "plans_ready", "0"));

            db.delete("planned_sessions", null, null);
            int total = 0;
            Set<String> modules = new HashSet<>();
            JSONArray inlineItems = new JSONArray();
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item == null) {
                        continue;
                    }
                    String planItemId = safeStr(item, "planItemId");
                    String moduleId = safeStr(item, "moduleId");
                    String scheduledDate = safeStr(item, "scheduledDate");
                    int day = item.optInt("day", 0);
                    if (planItemId.isEmpty() || moduleId.isEmpty() || scheduledDate.isEmpty() || day <= 0) {
                        continue;
                    }
                    ContentValues cv = plannedToValues(item, epoch, now);
                    db.insertWithOnConflict("planned_sessions", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                    total++;
                    modules.add(moduleId);
                    if (inlineItems.length() < MAX_INLINE_PLAN_ITEMS) {
                        inlineItems.put(item);
                    }
                }
            }

            String newHash = recomputePlansHash(db);
            boolean changed = !wasReady || !newHash.equals(prevHash);

            if (changed && !silent) {
                // Supersede older pending PLANS_UPDATED events so Luma always gets the latest full schedule.
                ContentValues sup = new ContentValues();
                sup.put("state", "SUPERSEDED");
                sup.put("last_error", "superseded_by_newer_plans");
                db.update("outbox_events", sup, "state = ? AND event_type = ?",
                        new String[]{"PENDING", LumaSyncContract.EVENT_PLANS_UPDATED});

                JSONObject payload = new JSONObject();
                payload.put("plansSchemaVersion", LumaSyncContract.PLANS_SCHEMA_VERSION);
                payload.put("reason", reason == null ? "plan-updated" : reason);
                payload.put("plannedCount", total);
                payload.put("moduleCount", modules.size());
                payload.put("plansHash", newHash);
                payload.put("updatedAt", now);
                payload.put("truncated", total > MAX_INLINE_PLAN_ITEMS);
                payload.put("items", total <= MAX_INLINE_PLAN_ITEMS ? inlineItems : new JSONArray());
                enqueueEventInternal(db, "PLANS:" + epoch + ":" + newHash + ":" + now, epoch,
                        LumaSyncContract.EVENT_PLANS_UPDATED, 0L, 0,
                        payload.toString(), now, UUID.randomUUID().toString());
            }

            putMeta(db, "plans_hash", newHash);
            putMeta(db, "plans_ready", "1");
            putMeta(db, "plans_updated_at", now);
            db.setTransactionSuccessful();
            return new PlansSyncResult(changed, total, modules.size(), newHash);
        } finally {
            db.endTransaction();
        }
    }

    public String recordInboundLumaEvent(String eventId, String eventType, String sourceApp,
                                         int schemaVersion, int day, String sessionId,
                                         String planItemId, String payloadJson, long createdAtMs) {
        if (eventId == null || eventId.trim().isEmpty()) {
            return LumaSyncContract.ACK_REJECTED;
        }
        String now = nowIso();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("event_id", eventId.trim());
            cv.put("event_type", eventType);
            cv.put("source_app", sourceApp == null ? LumaSyncContract.LUMA_PACKAGE : sourceApp);
            cv.put("schema_version", schemaVersion);
            cv.put("day", day);
            cv.put("session_id", sessionId == null ? "" : sessionId);
            cv.put("plan_item_id", planItemId == null ? "" : planItemId);
            cv.put("payload_json", payloadJson);
            cv.put("created_at_ms", createdAtMs > 0 ? createdAtMs : System.currentTimeMillis());
            cv.put("received_at", now);
            cv.put("applied_in_web", 0);
            long rowId = db.insertWithOnConflict("inbound_luma_events", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            putMeta(db, "last_inbound_at", now);
            db.setTransactionSuccessful();
            return rowId == -1L ? LumaSyncContract.ACK_DUPLICATE : LumaSyncContract.ACK_OK;
        } finally {
            db.endTransaction();
        }
    }

    public JSONArray fetchPendingInboundLumaEvents(int limit) {
        JSONArray out = new JSONArray();
        SQLiteDatabase db = getReadableDatabase();
        int clamped = Math.max(1, Math.min(limit, 500));
        Cursor c = db.query(
            "inbound_luma_events",
            new String[]{"event_id", "event_type", "source_app", "schema_version",
                    "day", "session_id", "plan_item_id", "payload_json", "created_at_ms", "received_at"},
            "applied_in_web = 0",
            null, null, null,
            "created_at_ms ASC, rowid ASC",
            String.valueOf(clamped)
        );
        try {
            while (c.moveToNext()) {
                JSONObject row = new JSONObject();
                row.put("eventId", c.getString(0));
                row.put("eventType", c.getString(1));
                row.put("sourceApp", c.getString(2));
                row.put("schemaVersion", c.getInt(3));
                row.put("day", c.getInt(4));
                row.put("sessionId", c.getString(5));
                row.put("planItemId", c.getString(6));
                row.put("payloadJson", c.getString(7));
                row.put("createdAt", c.getLong(8));
                row.put("receivedAt", c.getString(9));
                out.put(row);
            }
        } catch (Exception ignored) {
        } finally {
            c.close();
        }
        return out;
    }

    public int markInboundLumaEventsApplied(List<String> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return 0;
        }
        String now = nowIso();
        int updated = 0;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("applied_in_web", 1);
            cv.put("applied_at", now);
            for (String id : eventIds) {
                if (id == null || id.trim().isEmpty()) {
                    continue;
                }
                updated += db.update("inbound_luma_events", cv, "event_id = ?", new String[]{id.trim()});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return updated;
    }

    public List<OutboxEvent> fetchPendingEvents(int limit) {
        List<OutboxEvent> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(
            "outbox_events",
            new String[]{"seq", "event_id", "source_epoch", "event_type", "completion_id",
                    "day", "payload_json", "created_at", "attempts", "next_retry_at"},
            "state = ?",
            new String[]{"PENDING"},
            null, null, "seq ASC",
            String.valueOf(Math.max(1, Math.min(limit, 200)))
        );
        try {
            while (c.moveToNext()) {
                out.add(new OutboxEvent(
                    c.getLong(0), c.getString(1), c.getString(2), c.getString(3),
                    c.getLong(4), c.getInt(5), c.getString(6), c.getString(7),
                    c.getInt(8), c.getLong(9)
                ));
            }
        } finally {
            c.close();
        }
        return out;
    }

    public void markEventAcked(long seq, String ackedAt) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("state", "ACKED");
            cv.put("acked_at", ackedAt);
            cv.putNull("last_error");
            db.update("outbox_events", cv, "seq = ?", new String[]{String.valueOf(seq)});

            long prevAcked = 0L;
            try {
                prevAcked = Long.parseLong(getMeta(db, "last_acked_seq", "0"));
            } catch (NumberFormatException ignored) {}
            if (seq > prevAcked) {
                putMeta(db, "last_acked_seq", String.valueOf(seq));
            }
            putMeta(db, "last_sync_at", ackedAt);
            putMeta(db, "last_error", "");

            // Compact old ACKed rows beyond the retention window while preserving recent delta history.
            db.execSQL(
                "DELETE FROM outbox_events WHERE state IN ('ACKED', 'SUPERSEDED') AND seq NOT IN (" +
                "  SELECT seq FROM outbox_events WHERE state IN ('ACKED', 'SUPERSEDED') ORDER BY seq DESC LIMIT ?" +
                ")",
                new Object[]{ACKED_RETENTION_LIMIT}
            );
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void markEventRetry(long seq, int attempts, long nextRetryAtMs, String error) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("attempts", attempts);
            cv.put("next_retry_at", nextRetryAtMs);
            cv.put("last_error", error == null ? "" : error);
            db.update("outbox_events", cv, "seq = ?", new String[]{String.valueOf(seq)});
            putMeta(db, "last_error", error == null ? "" : error);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void markEventDeferred(long seq, String error) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("state", "DEFERRED");
            cv.put("last_error", error == null ? "" : error);
            db.update("outbox_events", cv, "seq = ?", new String[]{String.valueOf(seq)});
            putMeta(db, "last_error", error == null ? "" : error);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void enqueueSnapshotReadySignal(String reason) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            String epoch = getMeta(db, "source_epoch", "");
            String hash = getMeta(db, "snapshot_hash", "");
            if (epoch.isEmpty()) {
                return;
            }
            String now = nowIso();
            JSONObject payload = new JSONObject();
            payload.put("reason", reason == null ? "full-sync-requested" : reason);
            payload.put("snapshotHash", hash);
            enqueueEventInternal(db, "SIGNAL:" + epoch + ":" + now, epoch,
                    LumaSyncContract.EVENT_SNAPSHOT_READY, 0L, 0,
                    payload.toString(), now, UUID.randomUUID().toString());
            db.setTransactionSuccessful();
        } catch (Exception ignored) {
            // Never disrupt normal operations
        } finally {
            db.endTransaction();
        }
    }

    public void recordLastError(String error) {
        SQLiteDatabase db = getWritableDatabase();
        putMeta(db, "last_error", error == null ? "" : error);
    }

    private long scalarLong(SQLiteDatabase db, String sql, String[] args) {
        Cursor c = db.rawQuery(sql, args);
        try {
            return c.moveToFirst() ? c.getLong(0) : 0L;
        } finally {
            c.close();
        }
    }

    public Cursor queryMetaCursor() {
        SQLiteDatabase db = getReadableDatabase();
        MatrixCursor mc = new MatrixCursor(new String[]{
            "schema_version", "source_app", "ready", "source_epoch",
            "latest_seq", "active_count", "total_records",
            "pending_outbox_count", "snapshot_hash", "updated_at",
            "plans_schema_version", "planned_count", "plans_hash", "plans_updated_at"
        });
        int ready = "1".equals(getMeta(db, "mirror_ready", "0")) ? 1 : 0;
        String epoch = getMeta(db, "source_epoch", "");
        String hash = getMeta(db, "snapshot_hash", "");
        String updatedAt = getMeta(db, "updated_at", "");
        String plansHash = getMeta(db, "plans_hash", "");
        String plansUpdatedAt = getMeta(db, "plans_updated_at", "");
        long latestSeq = scalarLong(db, "SELECT COALESCE(MAX(seq), 0) FROM outbox_events", null);
        long activeCount = scalarLong(db, "SELECT COUNT(*) FROM session_records WHERE is_active = 1", null);
        long totalRecords = scalarLong(db, "SELECT COUNT(*) FROM session_records", null);
        long pendingCount = scalarLong(db, "SELECT COUNT(*) FROM outbox_events WHERE state = ?", new String[]{"PENDING"});
        long plannedCount = scalarLong(db, "SELECT COUNT(*) FROM planned_sessions", null);
        mc.addRow(new Object[]{
            LumaSyncContract.SCHEMA_VERSION,
            LumaSyncContract.BYTEWISE_PACKAGE,
            ready,
            epoch,
            latestSeq,
            activeCount,
            totalRecords,
            pendingCount,
            hash,
            updatedAt,
            LumaSyncContract.PLANS_SCHEMA_VERSION,
            plannedCount,
            plansHash,
            plansUpdatedAt
        });
        return mc;
    }

    public Cursor queryEventsCursor(String epochFilter, long sinceSeq, int limit) {
        SQLiteDatabase db = getReadableDatabase();
        String currentEpoch = getMeta(db, "source_epoch", "");
        int clampedLimit = Math.max(1, Math.min(limit, 2000));
        long safeSince = Math.max(0L, sinceSeq);
        if (epochFilter != null && !epochFilter.isEmpty() && !epochFilter.equals(currentEpoch)) {
            return new MatrixCursor(new String[]{
                "seq", "event_id", "source_epoch", "event_type",
                "completion_id", "day", "payload_json", "created_at"
            });
        }
        return db.query(
            "outbox_events",
            new String[]{"seq", "event_id", "source_epoch", "event_type",
                    "completion_id", "day", "payload_json", "created_at"},
            "source_epoch = ? AND seq > ? AND state != ?",
            new String[]{currentEpoch, String.valueOf(safeSince), "SUPERSEDED"},
            null, null, "seq ASC",
            String.valueOf(clampedLimit)
        );
    }

    public Cursor querySnapshotCursor() {
        SQLiteDatabase db = getReadableDatabase();
        return db.query(
            "session_records",
            new String[]{
                "completion_id", "day", "session_id", "module_id", "module_name",
                "topic_id", "topic_name", "title", "phase",
                "completed_at", "local_date", "local_time",
                "reopened_at", "is_active", "source_epoch", "updated_at"
            },
            null, null, null, null, "completion_id ASC"
        );
    }

    public Cursor queryPlansCursor(String exactDate, String fromDate, String toDate, String moduleId) {
        SQLiteDatabase db = getReadableDatabase();
        StringBuilder where = new StringBuilder();
        List<String> args = new ArrayList<>();
        if (exactDate != null && !exactDate.isEmpty()) {
            where.append("scheduled_date = ?");
            args.add(exactDate);
        } else {
            if (fromDate != null && !fromDate.isEmpty()) {
                where.append("scheduled_date >= ?");
                args.add(fromDate);
            }
            if (toDate != null && !toDate.isEmpty()) {
                if (where.length() > 0) { where.append(" AND "); }
                where.append("scheduled_date <= ?");
                args.add(toDate);
            }
        }
        if (moduleId != null && !moduleId.isEmpty()) {
            if (where.length() > 0) { where.append(" AND "); }
            where.append("module_id = ?");
            args.add(moduleId);
        }
        String selection = where.length() > 0 ? where.toString() : null;
        String[] selectionArgs = args.isEmpty() ? null : args.toArray(new String[0]);
        return db.query(
            "planned_sessions",
            new String[]{
                "plan_item_id", "module_id", "module_name", "scheduled_date",
                "day", "session_id", "topic_id", "topic_name", "title", "phase",
                "estimated_time", "day_focus", "order_in_day", "sessions_in_day",
                "plan_reason", "plan_updated_at", "source_epoch", "updated_at"
            },
            selection, selectionArgs, null, null,
            "scheduled_date ASC, module_id ASC, order_in_day ASC, day ASC"
        );
    }

    public JSONObject getStatusJson() {
        JSONObject out = new JSONObject();
        SQLiteDatabase db = getReadableDatabase();
        try {
            out.put("ready", "1".equals(getMeta(db, "mirror_ready", "0")));
            out.put("sourceEpoch", getMeta(db, "source_epoch", ""));
            out.put("snapshotHash", getMeta(db, "snapshot_hash", ""));
            out.put("plansHash", getMeta(db, "plans_hash", ""));
            out.put("plansUpdatedAt", getMeta(db, "plans_updated_at", ""));
            out.put("lastAckedSeq", Long.parseLong(getMeta(db, "last_acked_seq", "0")));
            out.put("lastSyncAt", getMeta(db, "last_sync_at", ""));
            out.put("lastInboundAt", getMeta(db, "last_inbound_at", ""));
            out.put("lastError", getMeta(db, "last_error", ""));
            out.put("activeCount", scalarLong(db, "SELECT COUNT(*) FROM session_records WHERE is_active = 1", null));
            out.put("totalRecords", scalarLong(db, "SELECT COUNT(*) FROM session_records", null));
            out.put("plannedCount", scalarLong(db, "SELECT COUNT(*) FROM planned_sessions", null));
            out.put("pendingCount", scalarLong(db, "SELECT COUNT(*) FROM outbox_events WHERE state = ?", new String[]{"PENDING"}));
            out.put("pendingInboundCount", scalarLong(db, "SELECT COUNT(*) FROM inbound_luma_events WHERE applied_in_web = 0", null));
            out.put("appliedInboundCount", scalarLong(db, "SELECT COUNT(*) FROM inbound_luma_events WHERE applied_in_web = 1", null));
        } catch (Exception ignored) {}
        return out;
    }
}
'''

JAVA["LumaSyncDispatcher.java"] = r'''package PKG;

import android.content.Context;
import android.database.Cursor;
import android.os.Bundle;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

/**
 * Serial offline event dispatcher with capped exponential backoff retries, ACK tracking,
 * and v2 outbound catch-up pull from Luma.
 * Never throws uncaught exceptions or blocks Bytewise UI threads.
 */
public final class LumaSyncDispatcher {
    private static final long[] BACKOFF_MS = new long[]{
        5_000L, 30_000L, 120_000L, 600_000L, 1_800_000L
    };

    private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(
        new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "bytewise-luma-sync");
                t.setDaemon(true);
                return t;
            }
        }
    );

    private static final AtomicBoolean FLUSH_RUNNING = new AtomicBoolean(false);
    private static final AtomicBoolean PULL_RUNNING = new AtomicBoolean(false);
    private static volatile ScheduledFuture<?> pendingRetryTask;

    private LumaSyncDispatcher() {}

    public static void execute(Runnable task) {
        EXECUTOR.execute(task);
    }

    public static void flushAsync(final Context context, final boolean forceImmediate) {
        if (context == null) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                flushInternal(appCtx, forceImmediate);
            }
        });
    }

    public static void pullFromLumaAsync(final Context context) {
        if (context == null) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                pullFromLumaInternal(appCtx);
            }
        });
    }

    public static int pullFromLumaBlocking(final Context context) {
        if (context == null) {
            return 0;
        }
        return pullFromLumaInternal(context.getApplicationContext());
    }

    private static int pullFromLumaInternal(Context appCtx) {
        if (!PULL_RUNNING.compareAndSet(false, true)) {
            return 0;
        }
        int newCount = 0;
        try {
            if (!LumaSyncAuth.isTrustedPeerInstalled(appCtx)) {
                return 0;
            }
            LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(appCtx);
            ArrayList<String> ackIds = new ArrayList<>();
            Cursor c = null;
            try {
                c = appCtx.getContentResolver().query(
                    LumaSyncContract.LUMA_OUTBOUND_URI,
                    null, null, null, null
                );
                if (c != null) {
                    int idxEventId = c.getColumnIndex("event_id");
                    int idxEventType = c.getColumnIndex("event_type");
                    int idxDay = c.getColumnIndex("day");
                    int idxSessionId = c.getColumnIndex("session_id");
                    int idxPlanItemId = c.getColumnIndex("plan_item_id");
                    int idxPayload = c.getColumnIndex("payload_json");
                    int idxCreated = c.getColumnIndex("created_at");

                    while (c.moveToNext()) {
                        String eventId = idxEventId >= 0 ? c.getString(idxEventId) : null;
                        String eventType = idxEventType >= 0 ? c.getString(idxEventType) : null;
                        String payloadJson = idxPayload >= 0 ? c.getString(idxPayload) : null;
                        if (eventId == null || eventId.trim().isEmpty()
                                || !LumaSyncContract.isSupportedLumaInboundEvent(eventType)
                                || payloadJson == null || payloadJson.trim().isEmpty()) {
                            continue;
                        }
                        int day = idxDay >= 0 && !c.isNull(idxDay) ? c.getInt(idxDay) : 0;
                        String sessionId = idxSessionId >= 0 && !c.isNull(idxSessionId) ? c.getString(idxSessionId) : "";
                        String planItemId = idxPlanItemId >= 0 && !c.isNull(idxPlanItemId) ? c.getString(idxPlanItemId) : "";
                        long createdAtMs = idxCreated >= 0 && !c.isNull(idxCreated) ? c.getLong(idxCreated) : System.currentTimeMillis();

                        // Validate JSON payload before storing.
                        JSONObject parsed = null;
                        try {
                            parsed = new JSONObject(payloadJson);
                        } catch (Exception badJson) {
                            continue;
                        }
                        if (day <= 0) {
                            day = parsed.optInt("day", 0);
                        }
                        if (sessionId.isEmpty()) {
                            sessionId = parsed.optString("sessionId", "");
                        }
                        if (planItemId.isEmpty()) {
                            planItemId = parsed.optString("planItemId", "");
                        }

                        String status = db.recordInboundLumaEvent(
                            eventId.trim(),
                            eventType,
                            LumaSyncContract.LUMA_PACKAGE,
                            LumaSyncContract.SCHEMA_VERSION_V2,
                            day,
                            sessionId,
                            planItemId,
                            payloadJson,
                            createdAtMs
                        );
                        if (LumaSyncContract.ACK_OK.equals(status)) {
                            newCount++;
                            ackIds.add(eventId.trim());
                        } else if (LumaSyncContract.ACK_DUPLICATE.equals(status)) {
                            ackIds.add(eventId.trim());
                        }
                    }
                }
            } catch (Exception ignored) {
                // Peer may be older Luma v1 without /outbound URI — degrade silently.
            } finally {
                if (c != null) {
                    try { c.close(); } catch (Exception ignored) {}
                }
            }

            if (!ackIds.isEmpty()) {
                try {
                    Bundle ackExtras = new Bundle();
                    ackExtras.putStringArrayList(LumaSyncContract.KEY_EVENT_IDS, ackIds);
                    if (ackIds.size() == 1) {
                        ackExtras.putString(LumaSyncContract.KEY_EVENT_ID, ackIds.get(0));
                    }
                    appCtx.getContentResolver().call(
                        LumaSyncContract.LUMA_INGEST_URI,
                        LumaSyncContract.METHOD_ACK_OUTBOUND,
                        null,
                        ackExtras
                    );
                } catch (Exception ignored) {}
            }

            if (newCount > 0) {
                LumaSyncPlugin.notifyInboundEventsAvailable(newCount);
            }
            return newCount;
        } catch (Exception ignored) {
            return newCount;
        } finally {
            PULL_RUNNING.set(false);
        }
    }

    private static void scheduleDelayedFlush(final Context appCtx, long delayMs) {
        long clamped = Math.max(1_000L, delayMs);
        ScheduledFuture<?> prev = pendingRetryTask;
        if (prev != null && !prev.isDone()) {
            prev.cancel(false);
        }
        pendingRetryTask = EXECUTOR.schedule(new Runnable() {
            @Override
            public void run() {
                flushInternal(appCtx, false);
            }
        }, clamped, TimeUnit.MILLISECONDS);
    }

    private static void flushInternal(Context appCtx, boolean forceImmediate) {
        if (!FLUSH_RUNNING.compareAndSet(false, true)) {
            return;
        }
        try {
            LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(appCtx);
            List<LumaSyncDbHelper.OutboxEvent> pending = db.fetchPendingEvents(50);
            if (pending.isEmpty()) {
                return;
            }
            if (!LumaSyncAuth.isTrustedPeerInstalled(appCtx)) {
                db.recordLastError("luma_not_installed_or_untrusted");
                return;
            }

            long nowMs = System.currentTimeMillis();
            if (!forceImmediate) {
                LumaSyncDbHelper.OutboxEvent head = pending.get(0);
                if (head.nextRetryAt > nowMs) {
                    scheduleDelayedFlush(appCtx, head.nextRetryAt - nowMs);
                    return;
                }
            }

            for (LumaSyncDbHelper.OutboxEvent ev : pending) {
                if (!forceImmediate && ev.nextRetryAt > System.currentTimeMillis()) {
                    scheduleDelayedFlush(appCtx, ev.nextRetryAt - System.currentTimeMillis());
                    break;
                }
                int schemaVer = LumaSyncContract.isV2OutboundEvent(ev.eventType)
                        ? LumaSyncContract.SCHEMA_VERSION_V2
                        : LumaSyncContract.SCHEMA_VERSION;
                Bundle extras = new Bundle();
                extras.putInt(LumaSyncContract.KEY_SCHEMA_VERSION, schemaVer);
                extras.putString(LumaSyncContract.KEY_SOURCE_APP, LumaSyncContract.BYTEWISE_PACKAGE);
                extras.putString(LumaSyncContract.KEY_SOURCE_EPOCH, ev.sourceEpoch);
                extras.putString(LumaSyncContract.KEY_EVENT_ID, ev.eventId);
                extras.putLong(LumaSyncContract.KEY_SEQ, ev.seq);
                extras.putString(LumaSyncContract.KEY_EVENT_TYPE, ev.eventType);
                extras.putString(LumaSyncContract.KEY_CREATED_AT, ev.createdAt);
                extras.putString(LumaSyncContract.KEY_PAYLOAD_JSON, ev.payloadJson);

                try {
                    Bundle resp = appCtx.getContentResolver().call(
                        LumaSyncContract.LUMA_INGEST_URI,
                        LumaSyncContract.METHOD_INGEST_EVENT,
                        null,
                        extras
                    );
                    if (resp == null) {
                        handleFailure(appCtx, db, ev, "null_binder_response");
                        break;
                    }
                    String status = resp.getString(LumaSyncContract.KEY_STATUS, "");
                    if (LumaSyncContract.ACK_OK.equals(status) || LumaSyncContract.ACK_DUPLICATE.equals(status)) {
                        db.markEventAcked(ev.seq, LumaSyncDbHelper.nowIso());
                    } else if (LumaSyncContract.ACK_NEED_FULL_SYNC.equals(status)) {
                        db.markEventAcked(ev.seq, LumaSyncDbHelper.nowIso());
                        if (!LumaSyncContract.EVENT_SNAPSHOT_READY.equals(ev.eventType)
                                && !LumaSyncContract.EVENT_SNAPSHOT_RESET.equals(ev.eventType)) {
                            db.enqueueSnapshotReadySignal("luma-requested-full-sync");
                        }
                        break;
                    } else {
                        String reason = resp.getString(LumaSyncContract.KEY_REASON, status.isEmpty() ? "unknown_status" : status);
                        if (LumaSyncContract.EVENT_PLANS_UPDATED.equals(ev.eventType)
                                || LumaSyncContract.isV2OutboundEvent(ev.eventType)) {
                            // Peer may be an older Luma version that does not yet support v2/plans push.
                            // Never stall SESSION_COMPLETED / SESSION_REOPENED behind it.
                            db.markEventDeferred(ev.seq, "rejected:" + reason);
                            continue;
                        }
                        handleFailure(appCtx, db, ev, "rejected:" + reason);
                        break;
                    }
                } catch (SecurityException sec) {
                    handleFailure(appCtx, db, ev, "auth_rejected");
                    break;
                } catch (IllegalArgumentException arg) {
                    handleFailure(appCtx, db, ev, "provider_unavailable");
                    break;
                } catch (Exception ex) {
                    handleFailure(appCtx, db, ev, ex.getClass().getSimpleName());
                    break;
                }
            }
        } catch (Exception ignored) {
            // Sync must never interrupt Bytewise
        } finally {
            FLUSH_RUNNING.set(false);
        }
    }

    private static void handleFailure(Context appCtx, LumaSyncDbHelper db,
                                      LumaSyncDbHelper.OutboxEvent ev, String error) {
        int nextAttempt = ev.attempts + 1;
        long delay = BACKOFF_MS[Math.min(nextAttempt - 1, BACKOFF_MS.length - 1)];
        long nextRetryAt = System.currentTimeMillis() + delay;
        db.markEventRetry(ev.seq, nextAttempt, nextRetryAt, error);
        scheduleDelayedFlush(appCtx, delay);
    }
}
'''

JAVA["LumaSyncPlugin.java"] = r'''package PKG;

import android.content.Context;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Capacitor native bridge plugin registered as "LumaSyncBridge".
 * Supports two-way v2 sync (outbound completions/plans/reviews + inbound Luma events).
 * All methods execute off the main thread and resolve cleanly so Bytewise UI is never interrupted.
 */
@CapacitorPlugin(name = "LumaSyncBridge")
public class LumaSyncPlugin extends Plugin {
    private static volatile LumaSyncPlugin activeInstance;

    @Override
    public void load() {
        super.load();
        activeInstance = this;
    }

    @Override
    protected void handleOnDestroy() {
        if (activeInstance == this) {
            activeInstance = null;
        }
        super.handleOnDestroy();
    }

    public static void notifyInboundEventsAvailable(int count) {
        LumaSyncPlugin inst = activeInstance;
        if (inst == null) {
            return;
        }
        try {
            JSObject data = new JSObject();
            data.put("count", count);
            inst.notifyListeners("lumaInboundEvents", data);
        } catch (Exception ignored) {}
    }

    @PluginMethod
    public void recordCompletion(final PluginCall call) {
        recordCompletionInternal(call, false);
    }

    @PluginMethod
    public void mirrorCompletionSilent(final PluginCall call) {
        recordCompletionInternal(call, true);
    }

    private void recordCompletionInternal(final PluginCall call, final boolean silent) {
        final Context ctx = getContext().getApplicationContext();
        final String epoch = call.getString("epoch", "");
        final JSObject recordObj = call.getObject("record");
        if (epoch == null || epoch.isEmpty() || recordObj == null) {
            JSObject err = new JSObject();
            err.put("ok", false);
            err.put("error", "invalid_args");
            call.resolve(err);
            return;
        }
        final String rawJson = recordObj.toString();
        LumaSyncDispatcher.execute(new Runnable() {
            @Override
            public void run() {
                JSObject out = new JSObject();
                try {
                    LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(ctx);
                    LumaSyncDbHelper.EnqueueResult res = db.recordCompletion(epoch, new JSONObject(rawJson), silent);
                    if (!silent) {
                        LumaSyncDispatcher.flushAsync(ctx, true);
                    }
                    out.put("ok", true);
                    out.put("enqueued", res.enqueued);
                    out.put("seq", res.seq);
                    out.put("eventId", res.eventId);
                    out.put("snapshotHash", res.snapshotHash);
                } catch (Exception ex) {
                    out.put("ok", false);
                    out.put("error", ex.getClass().getSimpleName());
                }
                call.resolve(out);
            }
        });
    }

    @PluginMethod
    public void recordReopen(final PluginCall call) {
        recordReopenInternal(call, false);
    }

    @PluginMethod
    public void mirrorReopenSilent(final PluginCall call) {
        recordReopenInternal(call, true);
    }

    private void recordReopenInternal(final PluginCall call, final boolean silent) {
        final Context ctx = getContext().getApplicationContext();
        final String epoch = call.getString("epoch", "");
        final String reopenedAt = call.getString("reopenedAt", "");
        final JSArray recordsArr = call.getArray("records");
        if (epoch == null || epoch.isEmpty() || recordsArr == null) {
            JSObject err = new JSObject();
            err.put("ok", false);
            err.put("error", "invalid_args");
            call.resolve(err);
            return;
        }
        final String rawJson = recordsArr.toString();
        LumaSyncDispatcher.execute(new Runnable() {
            @Override
            public void run() {
                JSObject out = new JSObject();
                try {
                    LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(ctx);
                    int count = db.recordReopen(epoch, reopenedAt, new JSONArray(rawJson), silent);
                    if (!silent) {
                        LumaSyncDispatcher.flushAsync(ctx, true);
                    }
                    out.put("ok", true);
                    out.put("enqueuedCount", count);
                } catch (Exception ex) {
                    out.put("ok", false);
                    out.put("error", ex.getClass().getSimpleName());
                }
                call.resolve(out);
            }
        });
    }

    @PluginMethod
    public void recordReviewOrNote(final PluginCall call) {
        final Context ctx = getContext().getApplicationContext();
        final String epoch = call.getString("epoch", "");
        final String eventType = call.getString("eventType", LumaSyncContract.EVENT_SESSION_REVIEW_UPDATED);
        final Integer dayVal = call.getInt("day", 0);
        final int day = dayVal == null ? 0 : dayVal;
        final JSObject payloadObj = call.getObject("payload");
        if (epoch == null || epoch.isEmpty() || day <= 0 || payloadObj == null
                || !LumaSyncContract.isV2OutboundEvent(eventType)) {
            JSObject err = new JSObject();
            err.put("ok", false);
            err.put("error", "invalid_args");
            call.resolve(err);
            return;
        }
        final String rawJson = payloadObj.toString();
        LumaSyncDispatcher.execute(new Runnable() {
            @Override
            public void run() {
                JSObject out = new JSObject();
                try {
                    LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(ctx);
                    LumaSyncDbHelper.EnqueueResult res = db.recordSessionReviewOrNote(
                            epoch, eventType, day, new JSONObject(rawJson));
                    LumaSyncDispatcher.flushAsync(ctx, true);
                    out.put("ok", true);
                    out.put("enqueued", res.enqueued);
                    out.put("seq", res.seq);
                    out.put("eventId", res.eventId);
                } catch (Exception ex) {
                    out.put("ok", false);
                    out.put("error", ex.getClass().getSimpleName());
                }
                call.resolve(out);
            }
        });
    }

    @PluginMethod
    public void syncSnapshot(final PluginCall call) {
        final Context ctx = getContext().getApplicationContext();
        final String epoch = call.getString("epoch", "");
        final String reason = call.getString("reason", "boot-reconcile");
        final Boolean resetVal = call.getBoolean("reset", false);
        final boolean reset = resetVal != null && resetVal;
        final JSArray recordsArr = call.getArray("records");
        if (epoch == null || epoch.isEmpty()) {
            JSObject err = new JSObject();
            err.put("ok", false);
            err.put("error", "missing_epoch");
            call.resolve(err);
            return;
        }
        final String rawJson = recordsArr == null ? "[]" : recordsArr.toString();
        LumaSyncDispatcher.execute(new Runnable() {
            @Override
            public void run() {
                JSObject out = new JSObject();
                try {
                    LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(ctx);
                    LumaSyncDbHelper.SnapshotResult res = db.syncSnapshot(epoch, reason, reset, new JSONArray(rawJson));
                    LumaSyncDispatcher.flushAsync(ctx, true);
                    out.put("ok", true);
                    out.put("changed", res.changed);
                    out.put("epochChanged", res.epochChanged);
                    out.put("recordCount", res.recordCount);
                    out.put("activeCount", res.activeCount);
                    out.put("snapshotHash", res.snapshotHash);
                } catch (Exception ex) {
                    out.put("ok", false);
                    out.put("error", ex.getClass().getSimpleName());
                }
                call.resolve(out);
            }
        });
    }

    @PluginMethod
    public void syncPlans(final PluginCall call) {
        final Context ctx = getContext().getApplicationContext();
        final String epoch = call.getString("epoch", "");
        final String reason = call.getString("reason", "plan-updated");
        final Boolean silentVal = call.getBoolean("silent", false);
        final boolean silent = silentVal != null && silentVal;
        final JSArray itemsArr = call.getArray("items");
        if (epoch == null || epoch.isEmpty()) {
            JSObject err = new JSObject();
            err.put("ok", false);
            err.put("error", "missing_epoch");
            call.resolve(err);
            return;
        }
        final String rawJson = itemsArr == null ? "[]" : itemsArr.toString();
        LumaSyncDispatcher.execute(new Runnable() {
            @Override
            public void run() {
                JSObject out = new JSObject();
                try {
                    LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(ctx);
                    LumaSyncDbHelper.PlansSyncResult res = db.syncPlans(epoch, reason, new JSONArray(rawJson), silent);
                    if (!silent) {
                        LumaSyncDispatcher.flushAsync(ctx, true);
                    }
                    out.put("ok", true);
                    out.put("changed", res.changed);
                    out.put("plannedCount", res.plannedCount);
                    out.put("moduleCount", res.moduleCount);
                    out.put("plansHash", res.plansHash);
                } catch (Exception ex) {
                    out.put("ok", false);
                    out.put("error", ex.getClass().getSimpleName());
                }
                call.resolve(out);
            }
        });
    }

    @PluginMethod
    public void pullLumaOutbound(final PluginCall call) {
        final Context ctx = getContext().getApplicationContext();
        LumaSyncDispatcher.execute(new Runnable() {
            @Override
            public void run() {
                JSObject out = new JSObject();
                try {
                    int pulled = LumaSyncDispatcher.pullFromLumaBlocking(ctx);
                    out.put("ok", true);
                    out.put("pulledCount", pulled);
                } catch (Exception ex) {
                    out.put("ok", false);
                    out.put("error", ex.getClass().getSimpleName());
                }
                call.resolve(out);
            }
        });
    }

    @PluginMethod
    public void getPendingInboundEvents(final PluginCall call) {
        final Context ctx = getContext().getApplicationContext();
        final Integer limitVal = call.getInt("limit", 200);
        final int limit = limitVal == null ? 200 : limitVal;
        LumaSyncDispatcher.execute(new Runnable() {
            @Override
            public void run() {
                JSObject out = new JSObject();
                try {
                    LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(ctx);
                    JSONArray arr = db.fetchPendingInboundLumaEvents(limit);
                    out.put("ok", true);
                    out.put("events", new JSArray(arr.toString()));
                } catch (Exception ex) {
                    out.put("ok", false);
                    out.put("error", ex.getClass().getSimpleName());
                }
                call.resolve(out);
            }
        });
    }

    @PluginMethod
    public void markInboundEventsApplied(final PluginCall call) {
        final Context ctx = getContext().getApplicationContext();
        final JSArray idsArr = call.getArray("eventIds");
        final List<String> ids = new ArrayList<>();
        if (idsArr != null) {
            for (int i = 0; i < idsArr.length(); i++) {
                String id = idsArr.optString(i, "");
                if (id != null && !id.isEmpty()) {
                    ids.add(id);
                }
            }
        }
        LumaSyncDispatcher.execute(new Runnable() {
            @Override
            public void run() {
                JSObject out = new JSObject();
                try {
                    LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(ctx);
                    int updated = db.markInboundLumaEventsApplied(ids);
                    out.put("ok", true);
                    out.put("updatedCount", updated);
                } catch (Exception ex) {
                    out.put("ok", false);
                    out.put("error", ex.getClass().getSimpleName());
                }
                call.resolve(out);
            }
        });
    }

    @PluginMethod
    public void flushPending(final PluginCall call) {
        final Context ctx = getContext().getApplicationContext();
        final Boolean forceVal = call.getBoolean("force", true);
        final boolean force = forceVal == null || forceVal;
        LumaSyncDispatcher.flushAsync(ctx, force);
        JSObject out = new JSObject();
        out.put("ok", true);
        call.resolve(out);
    }

    @PluginMethod
    public void getStatus(final PluginCall call) {
        final Context ctx = getContext().getApplicationContext();
        LumaSyncDispatcher.execute(new Runnable() {
            @Override
            public void run() {
                JSObject out = new JSObject();
                try {
                    LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(ctx);
                    JSONObject st = db.getStatusJson();
                    out = JSObject.fromJSONObject(st);
                    out.put("ok", true);
                    out.put("peerTrusted", LumaSyncAuth.isTrustedPeerInstalled(ctx));
                } catch (Exception ex) {
                    out.put("ok", false);
                    out.put("error", ex.getClass().getSimpleName());
                }
                call.resolve(out);
            }
        });
    }
}
'''

JAVA["BytewiseSyncProvider.java"] = r'''package PKG;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.json.JSONObject;

/**
 * Offline IPC ContentProvider between Bytewise and Luma.
 * - Query paths (/meta, /events, /snapshot, /plans) remain strictly read-only.
 * - Binder call("ingestLumaEvent", ...) accepts signature-verified two-way v2 pushes from Luma.
 * Protected by:
 *   1) Android signature-level permission (BYTEWISE_SYNC_READ)
 *   2) Runtime Binder UID + package name + SHA-256 signing certificate verification
 */
public class BytewiseSyncProvider extends ContentProvider {
    private static final int CODE_META = 1;
    private static final int CODE_EVENTS = 2;
    private static final int CODE_SNAPSHOT = 3;
    private static final int CODE_PLANS = 4;

    private static final UriMatcher MATCHER = new UriMatcher(UriMatcher.NO_MATCH);
    static {
        MATCHER.addURI(LumaSyncContract.BYTEWISE_AUTHORITY, LumaSyncContract.PATH_META, CODE_META);
        MATCHER.addURI(LumaSyncContract.BYTEWISE_AUTHORITY, LumaSyncContract.PATH_EVENTS, CODE_EVENTS);
        MATCHER.addURI(LumaSyncContract.BYTEWISE_AUTHORITY, LumaSyncContract.PATH_SNAPSHOT, CODE_SNAPSHOT);
        MATCHER.addURI(LumaSyncContract.BYTEWISE_AUTHORITY, LumaSyncContract.PATH_PLANS, CODE_PLANS);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Nullable
    @Override
    public Bundle call(@NonNull String method, @Nullable String arg, @Nullable Bundle extras) {
        LumaSyncAuth.enforceTrustedCaller(getContext());
        Bundle resp = new Bundle();
        if (!LumaSyncContract.METHOD_INGEST_LUMA_EVENT.equals(method)) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED);
            resp.putString(LumaSyncContract.KEY_REASON, "unsupported_method");
            return resp;
        }
        if (extras == null) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED);
            resp.putString(LumaSyncContract.KEY_REASON, "missing_extras");
            return resp;
        }
        int schemaVersion = extras.getInt(LumaSyncContract.KEY_SCHEMA_VERSION, 0);
        String sourceApp = extras.getString(LumaSyncContract.KEY_SOURCE_APP, "");
        String eventId = extras.getString(LumaSyncContract.KEY_EVENT_ID, "");
        String eventType = extras.getString(LumaSyncContract.KEY_EVENT_TYPE, "");
        long createdAtMs = extras.getLong(LumaSyncContract.KEY_CREATED_AT, 0L);
        String payloadJson = extras.getString(LumaSyncContract.KEY_PAYLOAD_JSON, "");

        if (schemaVersion < LumaSyncContract.SCHEMA_VERSION_V2) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED);
            resp.putString(LumaSyncContract.KEY_REASON, "unsupported_schema_version");
            return resp;
        }
        if (!LumaSyncContract.LUMA_PACKAGE.equals(sourceApp)) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED);
            resp.putString(LumaSyncContract.KEY_REASON, "invalid_source_app");
            return resp;
        }
        if (eventId == null || eventId.trim().isEmpty()) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED);
            resp.putString(LumaSyncContract.KEY_REASON, "missing_event_id");
            return resp;
        }
        if (!LumaSyncContract.isSupportedLumaInboundEvent(eventType)) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED);
            resp.putString(LumaSyncContract.KEY_REASON, "unsupported_event_type");
            return resp;
        }
        if (payloadJson == null || payloadJson.trim().isEmpty()) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED);
            resp.putString(LumaSyncContract.KEY_REASON, "missing_payload");
            return resp;
        }

        JSONObject parsed;
        try {
            parsed = new JSONObject(payloadJson);
        } catch (Exception ex) {
            resp.putString(LumaSyncContract.KEY_STATUS, LumaSyncContract.ACK_REJECTED);
            resp.putString(LumaSyncContract.KEY_REASON, "invalid_payload_json");
            return resp;
        }

        int day = parsed.optInt("day", 0);
        String sessionId = parsed.optString("sessionId", "");
        String planItemId = parsed.optString("planItemId", "");
        if (day <= 0 && sessionId.length() > 1 && (sessionId.charAt(0) == 'D' || sessionId.charAt(0) == 'd')) {
            try {
                day = Integer.parseInt(sessionId.substring(1));
            } catch (NumberFormatException ignored) {}
        }

        LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(getContext());
        String ackStatus = db.recordInboundLumaEvent(
            eventId.trim(),
            eventType,
            sourceApp,
            schemaVersion,
            day,
            sessionId,
            planItemId,
            payloadJson,
            createdAtMs
        );
        if (LumaSyncContract.ACK_OK.equals(ackStatus)) {
            LumaSyncPlugin.notifyInboundEventsAvailable(1);
        }
        resp.putString(LumaSyncContract.KEY_STATUS, ackStatus);
        return resp;
    }

    @Nullable
    @Override
    public Cursor query(@NonNull Uri uri, @Nullable String[] projection, @Nullable String selection,
                        @Nullable String[] selectionArgs, @Nullable String sortOrder) {
        LumaSyncAuth.enforceTrustedCaller(getContext());
        LumaSyncDbHelper db = LumaSyncDbHelper.getInstance(getContext());
        switch (MATCHER.match(uri)) {
            case CODE_META:
                return db.queryMetaCursor();
            case CODE_EVENTS: {
                long sinceSeq = parseLongParam(uri.getQueryParameter("sinceSeq"), 0L);
                int limit = (int) parseLongParam(uri.getQueryParameter("limit"), 500L);
                String epoch = uri.getQueryParameter("epoch");
                return db.queryEventsCursor(epoch, sinceSeq, limit);
            }
            case CODE_SNAPSHOT:
                return db.querySnapshotCursor();
            case CODE_PLANS: {
                String date = uri.getQueryParameter("date");
                String fromDate = uri.getQueryParameter("fromDate");
                String toDate = uri.getQueryParameter("toDate");
                String moduleId = uri.getQueryParameter("moduleId");
                return db.queryPlansCursor(date, fromDate, toDate, moduleId);
            }
            default:
                throw new IllegalArgumentException("Unsupported URI: " + uri);
        }
    }

    @Nullable
    @Override
    public String getType(@NonNull Uri uri) {
        LumaSyncAuth.enforceTrustedCaller(getContext());
        switch (MATCHER.match(uri)) {
            case CODE_META:
                return "vnd.android.cursor.item/vnd." + LumaSyncContract.BYTEWISE_AUTHORITY + ".meta";
            case CODE_EVENTS:
                return "vnd.android.cursor.dir/vnd." + LumaSyncContract.BYTEWISE_AUTHORITY + ".events";
            case CODE_SNAPSHOT:
                return "vnd.android.cursor.dir/vnd." + LumaSyncContract.BYTEWISE_AUTHORITY + ".snapshot";
            case CODE_PLANS:
                return "vnd.android.cursor.dir/vnd." + LumaSyncContract.BYTEWISE_AUTHORITY + ".plans";
            default:
                throw new IllegalArgumentException("Unsupported URI: " + uri);
        }
    }

    @Nullable
    @Override
    public Uri insert(@NonNull Uri uri, @Nullable ContentValues values) {
        LumaSyncAuth.enforceTrustedCaller(getContext());
        throw new UnsupportedOperationException("BytewiseSyncProvider is read-only for table mutations");
    }

    @Override
    public int bulkInsert(@NonNull Uri uri, @NonNull ContentValues[] values) {
        LumaSyncAuth.enforceTrustedCaller(getContext());
        throw new UnsupportedOperationException("BytewiseSyncProvider is read-only for table mutations");
    }

    @Override
    public int delete(@NonNull Uri uri, @Nullable String selection, @Nullable String[] selectionArgs) {
        LumaSyncAuth.enforceTrustedCaller(getContext());
        throw new UnsupportedOperationException("BytewiseSyncProvider is read-only for table mutations");
    }

    @Override
    public int update(@NonNull Uri uri, @Nullable ContentValues values,
                      @Nullable String selection, @Nullable String[] selectionArgs) {
        LumaSyncAuth.enforceTrustedCaller(getContext());
        throw new UnsupportedOperationException("BytewiseSyncProvider is read-only for table mutations");
    }

    private static long parseLongParam(@Nullable String raw, long fallback) {
        if (raw == null || raw.isEmpty()) {
            return fallback;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
'''

# 1. Write all Java classes
for name, src in JAVA.items():
    content = src.replace("LUMA_PKG", LUMA_PKG).replace("PKG", PKG)
    write(os.path.join(java_dir, name), content)

# 2. Idempotently patch MainActivity.java to register LumaSyncPlugin and flush outbox onResume
main_activity_path = os.path.join(java_dir, "MainActivity.java")
if not os.path.isfile(main_activity_path):
    sys.exit("add_luma_sync: MainActivity.java not found at " + main_activity_path)

ma_text = open(main_activity_path, encoding="utf-8").read()
ma_changed = False

if "registerPlugin(LumaSyncPlugin.class);" not in ma_text:
    if "registerPlugin(WidgetBridgePlugin.class);" in ma_text:
        ma_text = ma_text.replace(
            "registerPlugin(WidgetBridgePlugin.class);",
            "registerPlugin(WidgetBridgePlugin.class);\n        registerPlugin(LumaSyncPlugin.class);",
            1,
        )
    elif "super.onCreate(savedInstanceState);" in ma_text:
        ma_text = ma_text.replace(
            "super.onCreate(savedInstanceState);",
            "registerPlugin(LumaSyncPlugin.class);\n        super.onCreate(savedInstanceState);",
            1,
        )
    else:
        sys.exit("add_luma_sync: Could not locate plugin registration point in MainActivity.java")
    ma_changed = True

if "LumaSyncDispatcher.flushAsync(" not in ma_text:
    on_resume_block = (
        "\n    @Override\n"
        "    public void onResume() {\n"
        "        super.onResume();\n"
        "        LumaSyncDispatcher.flushAsync(this, true);\n"
        "        LumaSyncDispatcher.pullFromLumaAsync(this);\n"
        "    }\n"
    )
    last_brace = ma_text.rfind("}")
    if last_brace == -1:
        sys.exit("add_luma_sync: Invalid MainActivity.java structure")
    ma_text = ma_text[:last_brace] + on_resume_block + ma_text[last_brace:]
    ma_changed = True
elif "LumaSyncDispatcher.pullFromLumaAsync(" not in ma_text:
    ma_text = ma_text.replace(
        "LumaSyncDispatcher.flushAsync(this, true);",
        "LumaSyncDispatcher.flushAsync(this, true);\n        LumaSyncDispatcher.pullFromLumaAsync(this);",
        1,
    )
    ma_changed = True

if ma_changed:
    write(main_activity_path, ma_text)
else:
    print("MainActivity.java already patched for LumaSync")

# 3. Idempotently patch AndroidManifest.xml
manifest = open(manifest_path, encoding="utf-8").read()
manifest_changed = False

perm_read = PKG + ".permission.BYTEWISE_SYNC_READ"
perm_ingest = LUMA_PKG + ".permission.LUMA_SYNC_INGEST"
authority = PKG + ".lumasync"
luma_authority = LUMA_PKG + ".bytewiseingest"

TOP_LEVEL_BLOCK = f'''
    <!-- Bytewise -> Luma offline local synchronization (signature-level trust) -->
    <permission
        android:name="{perm_read}"
        android:protectionLevel="signature" />
    <uses-permission android:name="{perm_ingest}" />
    <queries>
        <package android:name="{LUMA_PKG}" />
        <provider android:authorities="{luma_authority}" />
    </queries>
'''

PROVIDER_BLOCK = f'''
        <provider
            android:name="{PKG}.BytewiseSyncProvider"
            android:authorities="{authority}"
            android:exported="true"
            android:grantUriPermissions="false"
            android:readPermission="{perm_read}" />
'''

if perm_read not in manifest:
    if "<application" not in manifest:
        sys.exit("add_luma_sync: <application> not found in AndroidManifest.xml")
    manifest = manifest.replace("<application", TOP_LEVEL_BLOCK.lstrip("\n") + "    <application", 1)
    manifest_changed = True

if "BytewiseSyncProvider" not in manifest:
    if "</application>" not in manifest:
        sys.exit("add_luma_sync: </application> not found in AndroidManifest.xml")
    manifest = manifest.replace("</application>", PROVIDER_BLOCK + "    </application>", 1)
    manifest_changed = True

if manifest_changed:
    write(manifest_path, manifest)
else:
    print("AndroidManifest.xml already patched for LumaSync")

print("Luma sync bridge added for Bytewise (" + PKG + ") -> Luma (" + LUMA_PKG + ")")
