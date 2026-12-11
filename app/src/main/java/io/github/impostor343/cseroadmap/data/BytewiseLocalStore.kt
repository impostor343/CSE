package io.github.impostor343.cseroadmap.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.impostor343.cseroadmap.ui.theme.AccentPreset
import io.github.impostor343.cseroadmap.ui.theme.AppearanceSettings
import io.github.impostor343.cseroadmap.ui.theme.FontPreset
import io.github.impostor343.cseroadmap.ui.theme.FontScalePreset
import io.github.impostor343.cseroadmap.ui.theme.ThemeMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Private durable SQLite database ("bytewise_app_state.db") for all user learning state:
 * completions, session notes/reviews/hold/skip, module & topic statuses, project dev logs,
 * practice statuses, date-wise plans, Luma metadata, library bookmarks & offline PDFs,
 * appearance settings, reminders, and full cse-roadmap-backup JSON export/import.
 */
class BytewiseLocalStore private constructor(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE kv_meta (
              k TEXT PRIMARY KEY,
              v TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE completions (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              day INTEGER NOT NULL,
              completed_at TEXT NOT NULL,
              local_date TEXT NOT NULL,
              local_time TEXT NOT NULL,
              reopened_at TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_comp_day ON completions(day)")

        db.execSQL(
            """
            CREATE TABLE session_states (
              day INTEGER PRIMARY KEY,
              status TEXT NOT NULL,
              hold_reason TEXT NOT NULL DEFAULT '',
              notes TEXT NOT NULL DEFAULT '',
              summary TEXT NOT NULL DEFAULT '',
              what_clicked TEXT NOT NULL DEFAULT '',
              confusion TEXT NOT NULL DEFAULT '',
              next_action TEXT NOT NULL DEFAULT '',
              difficulty INTEGER NOT NULL DEFAULT 0,
              confidence INTEGER NOT NULL DEFAULT 0,
              focus_minutes INTEGER NOT NULL DEFAULT 0,
              checked_exit_json TEXT NOT NULL DEFAULT '[]',
              pinned INTEGER NOT NULL DEFAULT 0,
              updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE module_states (
              module_id TEXT PRIMARY KEY,
              status TEXT NOT NULL,
              hold_reason TEXT NOT NULL DEFAULT '',
              notes TEXT NOT NULL DEFAULT '',
              custom_color TEXT NOT NULL DEFAULT '',
              updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE topic_states (
              topic_id TEXT PRIMARY KEY,
              status TEXT NOT NULL,
              hold_reason TEXT NOT NULL DEFAULT '',
              notes TEXT NOT NULL DEFAULT '',
              checked_skills_json TEXT NOT NULL DEFAULT '[]',
              self_check_touched INTEGER NOT NULL DEFAULT 0,
              revision_dismissed INTEGER NOT NULL DEFAULT 0,
              last_reviewed_at TEXT NOT NULL DEFAULT '',
              updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE project_states (
              project_id TEXT PRIMARY KEY,
              status TEXT NOT NULL,
              repo_url TEXT NOT NULL DEFAULT '',
              notes TEXT NOT NULL DEFAULT '',
              dev_log_json TEXT NOT NULL DEFAULT '[]',
              updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE milestone_states (
              milestone_key TEXT PRIMARY KEY,
              completed INTEGER NOT NULL DEFAULT 0,
              notes TEXT NOT NULL DEFAULT '',
              updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE practice_states (
              question_id TEXT PRIMARY KEY,
              status TEXT NOT NULL,
              notes TEXT NOT NULL DEFAULT '',
              updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE module_plans (
              module_id TEXT PRIMARY KEY,
              module_name TEXT NOT NULL,
              start_date TEXT NOT NULL,
              end_date TEXT NOT NULL,
              pace_summary TEXT NOT NULL DEFAULT '',
              reason TEXT NOT NULL DEFAULT '',
              source TEXT NOT NULL DEFAULT 'manual',
              entries_json TEXT NOT NULL DEFAULT '[]',
              updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE luma_session_meta (
              day INTEGER PRIMARY KEY,
              scheduled_date TEXT NOT NULL DEFAULT '',
              start_time TEXT NOT NULL DEFAULT '',
              end_time TEXT NOT NULL DEFAULT '',
              is_missed INTEGER NOT NULL DEFAULT 0,
              last_origin TEXT NOT NULL DEFAULT '',
              updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE resource_states (
              resource_id TEXT PRIMARY KEY,
              completed INTEGER NOT NULL DEFAULT 0,
              current_page INTEGER NOT NULL DEFAULT 0,
              total_pages INTEGER NOT NULL DEFAULT 0,
              local_pdf_path TEXT NOT NULL DEFAULT '',
              local_pdf_name TEXT NOT NULL DEFAULT '',
              notes TEXT NOT NULL DEFAULT '',
              updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            try {
                db.execSQL("ALTER TABLE session_states ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
            } catch (_: Exception) {
            }
        }
        if (oldVersion < 3) {
            val alters = listOf(
                "ALTER TABLE module_states ADD COLUMN custom_color TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE topic_states ADD COLUMN checked_skills_json TEXT NOT NULL DEFAULT '[]'",
                "ALTER TABLE topic_states ADD COLUMN self_check_touched INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE topic_states ADD COLUMN revision_dismissed INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE topic_states ADD COLUMN last_reviewed_at TEXT NOT NULL DEFAULT ''"
            )
            alters.forEach { sql ->
                try {
                    db.execSQL(sql)
                } catch (_: Exception) {
                }
            }
        }
    }

    // --- KV Meta ---
    fun getMeta(key: String, fallback: String = ""): String {
        readableDatabase.query("kv_meta", arrayOf("v"), "k = ?", arrayOf(key), null, null, null).use { c ->
            return if (c.moveToFirst()) c.getString(0) else fallback
        }
    }

    fun putMeta(key: String, value: String) {
        val cv = ContentValues().apply {
            put("k", key)
            put("v", value)
        }
        writableDatabase.insertWithOnConflict("kv_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getOrCreateSourceEpoch(): String {
        val existing = getMeta("luma_source_epoch")
        if (existing.isNotEmpty()) return existing
        val created = "ep-${UUID.randomUUID()}"
        putMeta("luma_source_epoch", created)
        return created
    }

    fun rotateSourceEpoch(): String {
        val next = "ep-${UUID.randomUUID()}"
        putMeta("luma_source_epoch", next)
        return next
    }

    // --- Appearance & Reminders ---
    fun loadAppearance(): AppearanceSettings {
        val raw = getMeta("appearance_json")
        if (raw.isEmpty()) return AppearanceSettings()
        return try {
            val obj = JSONObject(raw)
            AppearanceSettings(
                themeMode = ThemeMode.entries.firstOrNull { it.name == obj.optString("themeMode") } ?: ThemeMode.SYSTEM,
                accentPreset = AccentPreset.fromId(obj.optString("accentPreset")),
                fontPreset = FontPreset.fromId(obj.optString("fontPreset")),
                fontScale = FontScalePreset.fromId(obj.optString("fontScale")),
                multiColorAccents = obj.optBoolean("multiColorAccents", true),
                blendedAccents = obj.optBoolean("blendedAccents", true),
                compactDensity = obj.optBoolean("compactDensity", false),
                reducedMotion = obj.optBoolean("reducedMotion", false)
            )
        } catch (_: Exception) {
            AppearanceSettings()
        }
    }

    fun saveAppearance(settings: AppearanceSettings) {
        val obj = JSONObject().apply {
            put("themeMode", settings.themeMode.name)
            put("accentPreset", settings.accentPreset.id)
            put("fontPreset", settings.fontPreset.id)
            put("fontScale", settings.fontScale.id)
            put("multiColorAccents", settings.multiColorAccents)
            put("blendedAccents", settings.blendedAccents)
            put("compactDensity", settings.compactDensity)
            put("reducedMotion", settings.reducedMotion)
        }
        putMeta("appearance_json", obj.toString())
    }

    fun loadReminders(): ReminderSettings {
        val raw = getMeta("reminders_json")
        if (raw.isEmpty()) return ReminderSettings()
        return try {
            val obj = JSONObject(raw)
            ReminderSettings(
                enabled = obj.optBoolean("enabled", false),
                hour = obj.optInt("hour", 20).coerceIn(0, 23),
                minute = obj.optInt("minute", 0).coerceIn(0, 59)
            )
        } catch (_: Exception) {
            ReminderSettings()
        }
    }

    fun saveReminders(settings: ReminderSettings) {
        val obj = JSONObject().apply {
            put("enabled", settings.enabled)
            put("hour", settings.hour)
            put("minute", settings.minute)
        }
        putMeta("reminders_json", obj.toString())
    }

    // --- Completions ---
    fun loadCompletions(): List<CompletionRecord> {
        val out = mutableListOf<CompletionRecord>()
        readableDatabase.query(
            "completions",
            arrayOf("id", "day", "completed_at", "local_date", "local_time", "reopened_at"),
            null, null, null, null, "id ASC"
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    CompletionRecord(
                        id = c.getLong(0),
                        day = c.getInt(1),
                        completedAt = c.getString(2),
                        localDate = c.getString(3),
                        localTime = c.getString(4),
                        reopenedAt = if (c.isNull(5)) null else c.getString(5)
                    )
                )
            }
        }
        return out
    }

    fun insertCompletion(day: Int, completedAt: String, localDate: String, localTime: String): CompletionRecord {
        val cv = ContentValues().apply {
            put("day", day)
            put("completed_at", completedAt)
            put("local_date", localDate)
            put("local_time", localTime)
            putNull("reopened_at")
        }
        val id = writableDatabase.insert("completions", null, cv)
        return CompletionRecord(id, day, completedAt, localDate, localTime, null)
    }

    fun reopenActiveCompletionsForDay(day: Int, reopenedAt: String): List<CompletionRecord> {
        val active = mutableListOf<CompletionRecord>()
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.query(
                "completions",
                arrayOf("id", "day", "completed_at", "local_date", "local_time"),
                "day = ? AND (reopened_at IS NULL OR reopened_at = '')",
                arrayOf(day.toString()), null, null, "id ASC"
            ).use { c ->
                while (c.moveToNext()) {
                    active.add(
                        CompletionRecord(
                            id = c.getLong(0),
                            day = c.getInt(1),
                            completedAt = c.getString(2),
                            localDate = c.getString(3),
                            localTime = c.getString(4),
                            reopenedAt = reopenedAt
                        )
                    )
                }
            }
            if (active.isNotEmpty()) {
                val cv = ContentValues().apply { put("reopened_at", reopenedAt) }
                db.update(
                    "completions",
                    cv,
                    "day = ? AND (reopened_at IS NULL OR reopened_at = '')",
                    arrayOf(day.toString())
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return active
    }

    // --- Session States ---
    fun loadSessionStates(): Map<Int, SessionStateRecord> {
        val out = linkedMapOf<Int, SessionStateRecord>()
        readableDatabase.query("session_states", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val day = c.getInt(c.getColumnIndexOrThrow("day"))
                val exitSet = parseIntSet(c.getString(c.getColumnIndexOrThrow("checked_exit_json")))
                out[day] = SessionStateRecord(
                    day = day,
                    status = SessionStatus.fromCode(c.getString(c.getColumnIndexOrThrow("status"))),
                    holdReason = c.getString(c.getColumnIndexOrThrow("hold_reason")),
                    notes = c.getString(c.getColumnIndexOrThrow("notes")),
                    summary = c.getString(c.getColumnIndexOrThrow("summary")),
                    whatClicked = c.getString(c.getColumnIndexOrThrow("what_clicked")),
                    confusion = c.getString(c.getColumnIndexOrThrow("confusion")),
                    nextAction = c.getString(c.getColumnIndexOrThrow("next_action")),
                    difficulty = c.getInt(c.getColumnIndexOrThrow("difficulty")),
                    confidence = c.getInt(c.getColumnIndexOrThrow("confidence")),
                    focusMinutes = c.getInt(c.getColumnIndexOrThrow("focus_minutes")),
                    checkedExitItems = exitSet,
                    pinned = run {
                        val idx = c.getColumnIndex("pinned")
                        idx >= 0 && c.getInt(idx) == 1
                    },
                    updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at"))
                )
            }
        }
        return out
    }

    fun saveSessionState(rec: SessionStateRecord) {
        val arr = JSONArray()
        rec.checkedExitItems.sorted().forEach { arr.put(it) }
        val cv = ContentValues().apply {
            put("day", rec.day)
            put("status", rec.status.code)
            put("hold_reason", rec.holdReason)
            put("notes", rec.notes)
            put("summary", rec.summary)
            put("what_clicked", rec.whatClicked)
            put("confusion", rec.confusion)
            put("next_action", rec.nextAction)
            put("difficulty", rec.difficulty)
            put("confidence", rec.confidence)
            put("focus_minutes", rec.focusMinutes)
            put("checked_exit_json", arr.toString())
            put("pinned", if (rec.pinned) 1 else 0)
            put("updated_at", rec.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }
        writableDatabase.insertWithOnConflict("session_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Module States ---
    fun loadModuleStates(): Map<String, ModuleStateRecord> {
        val out = linkedMapOf<String, ModuleStateRecord>()
        readableDatabase.query("module_states", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(c.getColumnIndexOrThrow("module_id"))
                val colorIdx = c.getColumnIndex("custom_color")
                out[id] = ModuleStateRecord(
                    moduleId = id,
                    status = ModuleTopicStatus.fromCode(c.getString(c.getColumnIndexOrThrow("status"))),
                    holdReason = c.getString(c.getColumnIndexOrThrow("hold_reason")),
                    notes = c.getString(c.getColumnIndexOrThrow("notes")),
                    customColor = if (colorIdx >= 0) c.getString(colorIdx) else "",
                    updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at"))
                )
            }
        }
        return out
    }

    fun saveModuleState(rec: ModuleStateRecord) {
        val cv = ContentValues().apply {
            put("module_id", rec.moduleId)
            put("status", rec.status.code)
            put("hold_reason", rec.holdReason)
            put("notes", rec.notes)
            put("custom_color", rec.customColor)
            put("updated_at", rec.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }
        writableDatabase.insertWithOnConflict("module_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Topic States ---
    fun loadTopicStates(): Map<String, TopicStateRecord> {
        val out = linkedMapOf<String, TopicStateRecord>()
        readableDatabase.query("topic_states", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(c.getColumnIndexOrThrow("topic_id"))
                val skillsIdx = c.getColumnIndex("checked_skills_json")
                val touchedIdx = c.getColumnIndex("self_check_touched")
                val dismissedIdx = c.getColumnIndex("revision_dismissed")
                val reviewedIdx = c.getColumnIndex("last_reviewed_at")
                out[id] = TopicStateRecord(
                    topicId = id,
                    status = ModuleTopicStatus.fromCode(c.getString(c.getColumnIndexOrThrow("status"))),
                    holdReason = c.getString(c.getColumnIndexOrThrow("hold_reason")),
                    notes = c.getString(c.getColumnIndexOrThrow("notes")),
                    checkedSkillIds = if (skillsIdx >= 0) parseStringSet(c.getString(skillsIdx)) else emptySet(),
                    selfCheckTouched = touchedIdx >= 0 && c.getInt(touchedIdx) == 1,
                    revisionDismissed = dismissedIdx >= 0 && c.getInt(dismissedIdx) == 1,
                    lastReviewedAt = if (reviewedIdx >= 0) c.getString(reviewedIdx) else "",
                    updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at"))
                )
            }
        }
        return out
    }

    fun saveTopicState(rec: TopicStateRecord) {
        val skillsArr = JSONArray()
        rec.checkedSkillIds.sorted().forEach { skillsArr.put(it) }
        val cv = ContentValues().apply {
            put("topic_id", rec.topicId)
            put("status", rec.status.code)
            put("hold_reason", rec.holdReason)
            put("notes", rec.notes)
            put("checked_skills_json", skillsArr.toString())
            put("self_check_touched", if (rec.selfCheckTouched) 1 else 0)
            put("revision_dismissed", if (rec.revisionDismissed) 1 else 0)
            put("last_reviewed_at", rec.lastReviewedAt)
            put("updated_at", rec.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }
        writableDatabase.insertWithOnConflict("topic_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Project & Milestone States ---
    fun loadProjectStates(): Map<String, ProjectStateRecord> {
        val out = linkedMapOf<String, ProjectStateRecord>()
        readableDatabase.query("project_states", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val logList = parseProjectLogs(c.getString(4))
                out[id] = ProjectStateRecord(
                    projectId = id,
                    status = ProjectStatus.fromCode(c.getString(1)),
                    repoUrl = c.getString(2),
                    notes = c.getString(3),
                    devLog = logList,
                    updatedAt = c.getString(5)
                )
            }
        }
        return out
    }

    fun saveProjectState(rec: ProjectStateRecord) {
        val arr = JSONArray()
        rec.devLog.forEach { entry ->
            arr.put(JSONObject().apply {
                put("id", entry.id)
                put("date", entry.date)
                put("text", entry.text)
            })
        }
        val cv = ContentValues().apply {
            put("project_id", rec.projectId)
            put("status", rec.status.code)
            put("repo_url", rec.repoUrl)
            put("notes", rec.notes)
            put("dev_log_json", arr.toString())
            put("updated_at", rec.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }
        writableDatabase.insertWithOnConflict("project_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadMilestoneStates(): Map<String, MilestoneStateRecord> {
        val out = linkedMapOf<String, MilestoneStateRecord>()
        readableDatabase.query("milestone_states", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val key = c.getString(0)
                out[key] = MilestoneStateRecord(
                    key = key,
                    completed = c.getInt(1) == 1,
                    notes = c.getString(2),
                    updatedAt = c.getString(3)
                )
            }
        }
        return out
    }

    fun saveMilestoneState(rec: MilestoneStateRecord) {
        val cv = ContentValues().apply {
            put("milestone_key", rec.key)
            put("completed", if (rec.completed) 1 else 0)
            put("notes", rec.notes)
            put("updated_at", rec.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }
        writableDatabase.insertWithOnConflict("milestone_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Practice States ---
    fun loadPracticeStates(): Map<String, PracticeStateRecord> {
        val out = linkedMapOf<String, PracticeStateRecord>()
        readableDatabase.query("practice_states", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                out[id] = PracticeStateRecord(
                    questionId = id,
                    status = PracticeStatus.fromCode(c.getString(1)),
                    notes = c.getString(2),
                    updatedAt = c.getString(3)
                )
            }
        }
        return out
    }

    fun savePracticeState(rec: PracticeStateRecord) {
        val cv = ContentValues().apply {
            put("question_id", rec.questionId)
            put("status", rec.status.code)
            put("notes", rec.notes)
            put("updated_at", rec.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }
        writableDatabase.insertWithOnConflict("practice_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Module Plans ---
    fun loadModulePlans(): Map<String, ModulePlanRecord> {
        val out = linkedMapOf<String, ModulePlanRecord>()
        readableDatabase.query("module_plans", null, null, null, null, null, "start_date ASC").use { c ->
            while (c.moveToNext()) {
                val modId = c.getString(0)
                out[modId] = ModulePlanRecord(
                    moduleId = modId,
                    moduleName = c.getString(1),
                    startDate = c.getString(2),
                    endDate = c.getString(3),
                    paceSummary = c.getString(4),
                    reason = c.getString(5),
                    source = c.getString(6),
                    entries = parsePlanEntries(c.getString(7)),
                    updatedAt = c.getString(8)
                )
            }
        }
        return out
    }

    fun saveModulePlan(plan: ModulePlanRecord) {
        val arr = JSONArray()
        plan.entries.sortedBy { it.date }.forEach { entry ->
            if (entry.days.isEmpty()) return@forEach
            val dArr = JSONArray()
            entry.days.distinct().forEach { dArr.put(it) }
            arr.put(JSONObject().apply {
                put("date", entry.date)
                put("days", dArr)
                put("focus", entry.focus)
            })
        }
        val cv = ContentValues().apply {
            put("module_id", plan.moduleId)
            put("module_name", plan.moduleName)
            put("start_date", plan.startDate)
            put("end_date", plan.endDate)
            put("pace_summary", plan.paceSummary)
            put("reason", plan.reason)
            put("source", plan.source)
            put("entries_json", arr.toString())
            put("updated_at", plan.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }
        writableDatabase.insertWithOnConflict("module_plans", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteModulePlan(moduleId: String) {
        writableDatabase.delete("module_plans", "module_id = ?", arrayOf(moduleId))
    }

    // --- Luma Session Meta ---
    fun loadLumaSessionMeta(): Map<Int, LumaSessionMeta> {
        val out = linkedMapOf<Int, LumaSessionMeta>()
        readableDatabase.query("luma_session_meta", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val day = c.getInt(0)
                out[day] = LumaSessionMeta(
                    day = day,
                    scheduledDate = c.getString(1),
                    startTime = c.getString(2),
                    endTime = c.getString(3),
                    isMissed = c.getInt(4) == 1,
                    lastOrigin = c.getString(5),
                    updatedAt = c.getString(6)
                )
            }
        }
        return out
    }

    fun saveLumaSessionMeta(meta: LumaSessionMeta) {
        val cv = ContentValues().apply {
            put("day", meta.day)
            put("scheduled_date", meta.scheduledDate)
            put("start_time", meta.startTime)
            put("end_time", meta.endTime)
            put("is_missed", if (meta.isMissed) 1 else 0)
            put("last_origin", meta.lastOrigin)
            put("updated_at", meta.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }
        writableDatabase.insertWithOnConflict("luma_session_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Resource States (Bookmarks & Offline PDFs) ---
    fun loadResourceStates(): Map<String, ResourceStateRecord> {
        val out = linkedMapOf<String, ResourceStateRecord>()
        readableDatabase.query("resource_states", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                out[id] = ResourceStateRecord(
                    resourceId = id,
                    completed = c.getInt(1) == 1,
                    currentPage = c.getInt(2),
                    totalPages = c.getInt(3),
                    localPdfPath = c.getString(4),
                    localPdfName = c.getString(5),
                    notes = c.getString(6),
                    updatedAt = c.getString(7)
                )
            }
        }
        return out
    }

    fun saveResourceState(rec: ResourceStateRecord) {
        val cv = ContentValues().apply {
            put("resource_id", rec.resourceId)
            put("completed", if (rec.completed) 1 else 0)
            put("current_page", rec.currentPage)
            put("total_pages", rec.totalPages)
            put("local_pdf_path", rec.localPdfPath)
            put("local_pdf_name", rec.localPdfName)
            put("notes", rec.notes)
            put("updated_at", rec.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }
        writableDatabase.insertWithOnConflict("resource_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Backup & Restore (cse-roadmap-backup compatible) ---
    fun exportBackupJson(): String {
        val root = JSONObject().apply {
            put("format", "cse-roadmap-backup")
            put("version", 2)
            put("exportedAt", DateUtils.nowIsoUtc())
        }

        val compArr = JSONArray()
        loadCompletions().forEach { c ->
            compArr.put(JSONObject().apply {
                put("id", c.id)
                put("day", c.day)
                put("completedAt", c.completedAt)
                put("localDate", c.localDate)
                put("localTime", c.localTime)
                if (c.reopenedAt != null) put("reopenedAt", c.reopenedAt)
            })
        }
        root.put("completions", compArr)

        val sessArr = JSONArray()
        loadSessionStates().values.forEach { s ->
            sessArr.put(JSONObject().apply {
                put("day", s.day)
                put("status", s.status.code)
                put("holdReason", s.holdReason)
                put("notes", s.notes)
                put("summary", s.summary)
                put("whatClicked", s.whatClicked)
                put("confusion", s.confusion)
                put("nextAction", s.nextAction)
                put("difficulty", s.difficulty)
                put("confidence", s.confidence)
                put("focusMinutes", s.focusMinutes)
                put("checkedExitItems", JSONArray(s.checkedExitItems.sorted()))
                put("pinned", s.pinned)
                put("updatedAt", s.updatedAt)
            })
        }
        root.put("sessionStates", sessArr)

        val modArr = JSONArray()
        loadModuleStates().values.forEach { m ->
            modArr.put(JSONObject().apply {
                put("moduleId", m.moduleId)
                put("status", m.status.code)
                put("holdReason", m.holdReason)
                put("notes", m.notes)
                put("customColor", m.customColor)
                put("updatedAt", m.updatedAt)
            })
        }
        root.put("moduleStates", modArr)

        val topArr = JSONArray()
        loadTopicStates().values.forEach { t ->
            topArr.put(JSONObject().apply {
                put("topicId", t.topicId)
                put("status", t.status.code)
                put("holdReason", t.holdReason)
                put("notes", t.notes)
                put("checkedSkillIds", JSONArray(t.checkedSkillIds.sorted()))
                put("selfCheckTouched", t.selfCheckTouched)
                put("revisionDismissed", t.revisionDismissed)
                put("lastReviewedAt", t.lastReviewedAt)
                put("updatedAt", t.updatedAt)
            })
        }
        root.put("topicStates", topArr)

        val projArr = JSONArray()
        loadProjectStates().values.forEach { p ->
            val logs = JSONArray()
            p.devLog.forEach { l ->
                logs.put(JSONObject().apply {
                    put("id", l.id); put("date", l.date); put("text", l.text)
                })
            }
            projArr.put(JSONObject().apply {
                put("projectId", p.projectId)
                put("status", p.status.code)
                put("repoUrl", p.repoUrl)
                put("notes", p.notes)
                put("devLog", logs)
                put("updatedAt", p.updatedAt)
            })
        }
        root.put("projectStates", projArr)

        val msArr = JSONArray()
        loadMilestoneStates().values.forEach { m ->
            msArr.put(JSONObject().apply {
                put("key", m.key)
                put("completed", m.completed)
                put("notes", m.notes)
                put("updatedAt", m.updatedAt)
            })
        }
        root.put("milestoneStates", msArr)

        val pracArr = JSONArray()
        loadPracticeStates().values.forEach { p ->
            pracArr.put(JSONObject().apply {
                put("questionId", p.questionId)
                put("status", p.status.code)
                put("notes", p.notes)
                put("updatedAt", p.updatedAt)
            })
        }
        root.put("practiceStates", pracArr)

        val plansArr = JSONArray()
        loadModulePlans().values.forEach { p ->
            val entries = JSONArray()
            p.entries.forEach { e ->
                entries.put(JSONObject().apply {
                    put("date", e.date)
                    put("days", JSONArray(e.days))
                    put("focus", e.focus)
                })
            }
            plansArr.put(JSONObject().apply {
                put("moduleId", p.moduleId)
                put("moduleName", p.moduleName)
                put("startDate", p.startDate)
                put("endDate", p.endDate)
                put("paceSummary", p.paceSummary)
                put("reason", p.reason)
                put("source", p.source)
                put("entries", entries)
                put("updatedAt", p.updatedAt)
            })
        }
        root.put("modulePlans", plansArr)

        val resArr = JSONArray()
        loadResourceStates().values.forEach { r ->
            resArr.put(JSONObject().apply {
                put("resourceId", r.resourceId)
                put("completed", r.completed)
                put("currentPage", r.currentPage)
                put("totalPages", r.totalPages)
                put("notes", r.notes)
                put("updatedAt", r.updatedAt)
            })
        }
        root.put("resourceStates", resArr)
        return root.toString(2)
    }

    fun restoreBackupJson(rawJson: String): Int {
        val root = JSONObject(rawJson)
        val db = writableDatabase
        var restoredCompletions = 0

        db.beginTransaction()
        try {
            db.delete("completions", null, null)
            db.delete("session_states", null, null)
            db.delete("module_states", null, null)
            db.delete("topic_states", null, null)
            db.delete("project_states", null, null)
            db.delete("milestone_states", null, null)
            db.delete("practice_states", null, null)
            db.delete("module_plans", null, null)

            // Support both native v2 schema and legacy IndexedDB cse-roadmap-backup schema
            val stores = root.optJSONObject("stores")
            val compArr = root.optJSONArray("completions") ?: stores?.optJSONArray("completions")
            if (compArr != null) {
                for (i in 0 until compArr.length()) {
                    val o = compArr.optJSONObject(i) ?: continue
                    val day = o.optInt("day", 0)
                    if (day <= 0) continue
                    val cv = ContentValues().apply {
                        val idVal = o.optLong("id", 0L)
                        if (idVal > 0L) put("id", idVal)
                        put("day", day)
                        put("completed_at", o.optString("completedAt", DateUtils.nowIsoUtc()))
                        put("local_date", o.optString("localDate", DateUtils.todayIso()))
                        put("local_time", o.optString("localTime", "12:00"))
                        val reopened = o.optString("reopenedAt", "")
                        if (reopened.isEmpty()) putNull("reopened_at") else put("reopened_at", reopened)
                    }
                    db.insertWithOnConflict("completions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    restoredCompletions++
                }
            }

            val sessArr = root.optJSONArray("sessionStates") ?: stores?.optJSONArray("sessionState")
            if (sessArr != null) {
                for (i in 0 until sessArr.length()) {
                    val o = sessArr.optJSONObject(i) ?: continue
                    val day = o.optInt("day", 0)
                    if (day <= 0) continue
                    val cv = ContentValues().apply {
                        put("day", day)
                        put("status", o.optString("status", SessionStatus.NOT_STARTED.code))
                        put("hold_reason", o.optString("holdReason", ""))
                        put("notes", o.optString("notes", ""))
                        put("summary", o.optString("summary", ""))
                        put("what_clicked", o.optString("whatClicked", ""))
                        put("confusion", o.optString("confusion", ""))
                        put("next_action", o.optString("nextAction", ""))
                        put("difficulty", o.optInt("difficulty", 0))
                        put("confidence", o.optInt("confidence", 0))
                        put("focus_minutes", o.optInt("focusMinutes", 0))
                        put("checked_exit_json", o.optJSONArray("checkedExitItems")?.toString() ?: "[]")
                        put("pinned", if (o.optBoolean("pinned", false)) 1 else 0)
                        put("updated_at", o.optString("updatedAt", DateUtils.nowIsoUtc()))
                    }
                    db.insertWithOnConflict("session_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }

            val modArr = root.optJSONArray("moduleStates")
            if (modArr != null) {
                for (i in 0 until modArr.length()) {
                    val o = modArr.optJSONObject(i) ?: continue
                    val id = o.optString("moduleId", "")
                    if (id.isEmpty()) continue
                    val cv = ContentValues().apply {
                        put("module_id", id)
                        put("status", o.optString("status", ModuleTopicStatus.NOT_STARTED.code))
                        put("hold_reason", o.optString("holdReason", ""))
                        put("notes", o.optString("notes", ""))
                        put("custom_color", o.optString("customColor", ""))
                        put("updated_at", o.optString("updatedAt", DateUtils.nowIsoUtc()))
                    }
                    db.insertWithOnConflict("module_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }

            val topArr = root.optJSONArray("topicStates") ?: stores?.optJSONArray("topicState")
            if (topArr != null) {
                for (i in 0 until topArr.length()) {
                    val o = topArr.optJSONObject(i) ?: continue
                    val id = o.optString("topicId", o.optString("id", ""))
                    if (id.isEmpty()) continue
                    val cv = ContentValues().apply {
                        put("topic_id", id)
                        put("status", o.optString("status", ModuleTopicStatus.NOT_STARTED.code))
                        put("hold_reason", o.optString("holdReason", ""))
                        put("notes", o.optString("notes", ""))
                        put("checked_skills_json", o.optJSONArray("checkedSkillIds")?.toString() ?: "[]")
                        put("self_check_touched", if (o.optBoolean("selfCheckTouched", false)) 1 else 0)
                        put("revision_dismissed", if (o.optBoolean("revisionDismissed", false)) 1 else 0)
                        put("last_reviewed_at", o.optString("lastReviewedAt", ""))
                        put("updated_at", o.optString("updatedAt", DateUtils.nowIsoUtc()))
                    }
                    db.insertWithOnConflict("topic_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }

            val projArr = root.optJSONArray("projectStates") ?: stores?.optJSONArray("projectState")
            if (projArr != null) {
                for (i in 0 until projArr.length()) {
                    val o = projArr.optJSONObject(i) ?: continue
                    val id = o.optString("projectId", o.optString("id", ""))
                    if (id.isEmpty()) continue
                    val cv = ContentValues().apply {
                        put("project_id", id)
                        put("status", o.optString("status", ProjectStatus.NOT_STARTED.code))
                        put("repo_url", o.optString("repoUrl", ""))
                        put("notes", o.optString("notes", ""))
                        put("dev_log_json", o.optJSONArray("devLog")?.toString() ?: "[]")
                        put("updated_at", o.optString("updatedAt", DateUtils.nowIsoUtc()))
                    }
                    db.insertWithOnConflict("project_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }

            val msArr = root.optJSONArray("milestoneStates") ?: stores?.optJSONArray("milestoneState")
            if (msArr != null) {
                for (i in 0 until msArr.length()) {
                    val o = msArr.optJSONObject(i) ?: continue
                    val key = o.optString("key", o.optString("id", ""))
                    if (key.isEmpty()) continue
                    val cv = ContentValues().apply {
                        put("milestone_key", key)
                        put("completed", if (o.optBoolean("completed", false)) 1 else 0)
                        put("notes", o.optString("notes", ""))
                        put("updated_at", o.optString("updatedAt", DateUtils.nowIsoUtc()))
                    }
                    db.insertWithOnConflict("milestone_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }

            val pracArr = root.optJSONArray("practiceStates") ?: stores?.optJSONArray("practiceState")
            if (pracArr != null) {
                for (i in 0 until pracArr.length()) {
                    val o = pracArr.optJSONObject(i) ?: continue
                    val id = o.optString("questionId", o.optString("id", ""))
                    if (id.isEmpty()) continue
                    val cv = ContentValues().apply {
                        put("question_id", id)
                        put("status", o.optString("status", PracticeStatus.NOT_STARTED.code))
                        put("notes", o.optString("notes", ""))
                        put("updated_at", o.optString("updatedAt", DateUtils.nowIsoUtc()))
                    }
                    db.insertWithOnConflict("practice_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }

            val plansArr = root.optJSONArray("modulePlans")
            if (plansArr != null) {
                for (i in 0 until plansArr.length()) {
                    val o = plansArr.optJSONObject(i) ?: continue
                    val modId = o.optString("moduleId", "")
                    if (modId.isEmpty()) continue
                    val cv = ContentValues().apply {
                        put("module_id", modId)
                        put("module_name", o.optString("moduleName", modId))
                        put("start_date", o.optString("startDate", DateUtils.todayIso()))
                        put("end_date", o.optString("endDate", DateUtils.todayIso()))
                        put("pace_summary", o.optString("paceSummary", ""))
                        put("reason", o.optString("reason", ""))
                        put("source", o.optString("source", "backup"))
                        put("entries_json", o.optJSONArray("entries")?.toString() ?: "[]")
                        put("updated_at", o.optString("updatedAt", DateUtils.nowIsoUtc()))
                    }
                    db.insertWithOnConflict("module_plans", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }

            val resArr = root.optJSONArray("resourceStates")
            if (resArr != null) {
                for (i in 0 until resArr.length()) {
                    val o = resArr.optJSONObject(i) ?: continue
                    val id = o.optString("resourceId", "")
                    if (id.isEmpty()) continue
                    val cv = ContentValues().apply {
                        put("resource_id", id)
                        put("completed", if (o.optBoolean("completed", false)) 1 else 0)
                        put("current_page", o.optInt("currentPage", 0))
                        put("total_pages", o.optInt("totalPages", 0))
                        put("local_pdf_path", "")
                        put("local_pdf_name", "")
                        put("notes", o.optString("notes", ""))
                        put("updated_at", o.optString("updatedAt", DateUtils.nowIsoUtc()))
                    }
                    db.insertWithOnConflict("resource_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return restoredCompletions
    }

    private fun parseIntSet(json: String): Set<Int> {
        return try {
            val arr = JSONArray(json)
            val set = linkedSetOf<Int>()
            for (i in 0 until arr.length()) set.add(arr.optInt(i))
            set
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun parseStringSet(json: String): Set<String> {
        return try {
            val arr = JSONArray(json)
            val set = linkedSetOf<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "").trim()
                if (s.isNotEmpty()) set.add(s)
            }
            set
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun parseProjectLogs(json: String): List<ProjectLogEntry> {
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<ProjectLogEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    ProjectLogEntry(
                        id = o.optString("id", "log_$i"),
                        date = o.optString("date", ""),
                        text = o.optString("text", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parsePlanEntries(json: String): List<PlanDateEntry> {
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<PlanDateEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val date = o.optString("date", "")
                if (!DateUtils.isIsoDate(date)) continue
                val dArr = o.optJSONArray("days")
                val days = mutableListOf<Int>()
                if (dArr != null) {
                    for (j in 0 until dArr.length()) {
                        val d = dArr.optInt(j, 0)
                        if (d > 0) days.add(d)
                    }
                }
                if (days.isNotEmpty()) {
                    list.add(PlanDateEntry(date = date, days = days.distinct(), focus = o.optString("focus", "")))
                }
            }
            list.sortedBy { it.date }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val DB_NAME = "bytewise_app_state.db"
        private const val DB_VERSION = 3

        @Volatile
        private var instance: BytewiseLocalStore? = null

        fun getInstance(context: Context): BytewiseLocalStore =
            instance ?: synchronized(this) {
                instance ?: BytewiseLocalStore(context.applicationContext).also { instance = it }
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
    }
}
