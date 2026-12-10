package io.github.impostor343.cseroadmap.data

import io.github.impostor343.cseroadmap.sync.LumaSyncDbHelper
import io.github.impostor343.cseroadmap.ui.theme.AppearanceSettings

enum class SessionStatus(val code: String, val label: String) {
    NOT_STARTED("not-started", "Not Started"),
    IN_PROGRESS("in-progress", "In Progress"),
    ON_HOLD("on-hold", "On Hold"),
    SKIPPED("skipped", "Skipped"),
    COMPLETED("completed", "Completed");

    companion object {
        fun fromCode(code: String?): SessionStatus =
            entries.firstOrNull { it.code == code } ?: NOT_STARTED
    }
}

enum class ModuleTopicStatus(val code: String, val label: String) {
    NOT_STARTED("not-started", "Not Started"),
    IN_PROGRESS("in-progress", "In Progress"),
    ON_HOLD("on-hold", "On Hold"),
    SKIPPED("skipped", "Skipped"),
    COMPLETED("completed", "Completed"),
    NEEDS_REVISION("needs-revision", "Needs Revision");

    companion object {
        fun fromCode(code: String?): ModuleTopicStatus =
            entries.firstOrNull { it.code == code } ?: NOT_STARTED
    }
}

enum class ProjectStatus(val code: String, val label: String) {
    NOT_STARTED("not-started", "Not Started"),
    IN_PROGRESS("in-progress", "Building"),
    ON_HOLD("on-hold", "On Hold"),
    COMPLETED("completed", "Shipped"),
    NEEDS_REVISION("needs-revision", "Polish");

    companion object {
        fun fromCode(code: String?): ProjectStatus =
            entries.firstOrNull { it.code == code } ?: NOT_STARTED
    }
}

enum class PracticeStatus(val code: String, val label: String) {
    NOT_STARTED("not-started", "Unattempted"),
    ATTEMPTED("attempted", "Attempted"),
    NEEDS_REVISION("needs-revision", "Revise"),
    SOLVED("solved", "Solved");

    companion object {
        fun fromCode(code: String?): PracticeStatus =
            entries.firstOrNull { it.code == code } ?: NOT_STARTED
    }
}

data class CompletionRecord(
    val id: Long,
    val day: Int,
    val completedAt: String,
    val localDate: String,
    val localTime: String,
    val reopenedAt: String? = null
) {
    val isActive: Boolean get() = reopenedAt.isNullOrEmpty()
}

data class SessionStateRecord(
    val day: Int,
    val status: SessionStatus = SessionStatus.NOT_STARTED,
    val holdReason: String = "",
    val notes: String = "",
    val summary: String = "",
    val whatClicked: String = "",
    val confusion: String = "",
    val nextAction: String = "",
    val difficulty: Int = 0, // 0 = unset, 1..5
    val confidence: Int = 0, // 0 = unset, 1..5
    val focusMinutes: Int = 0,
    val checkedExitItems: Set<Int> = emptySet(),
    val pinned: Boolean = false,
    val updatedAt: String = ""
)

data class ModuleStateRecord(
    val moduleId: String,
    val status: ModuleTopicStatus = ModuleTopicStatus.NOT_STARTED,
    val holdReason: String = "",
    val notes: String = "",
    val updatedAt: String = ""
)

data class TopicStateRecord(
    val topicId: String,
    val status: ModuleTopicStatus = ModuleTopicStatus.NOT_STARTED,
    val holdReason: String = "",
    val notes: String = "",
    val updatedAt: String = ""
)

data class ProjectStateRecord(
    val projectId: String,
    val status: ProjectStatus = ProjectStatus.NOT_STARTED,
    val repoUrl: String = "",
    val notes: String = "",
    val devLog: List<ProjectLogEntry> = emptyList(),
    val updatedAt: String = ""
)

data class ProjectLogEntry(
    val id: String,
    val date: String,
    val text: String
)

data class MilestoneStateRecord(
    val key: String, // "$projectId::$versionId"
    val completed: Boolean = false,
    val notes: String = "",
    val updatedAt: String = ""
)

data class PracticeStateRecord(
    val questionId: String,
    val status: PracticeStatus = PracticeStatus.NOT_STARTED,
    val notes: String = "",
    val updatedAt: String = ""
)

data class PlanDateEntry(
    val date: String, // YYYY-MM-DD
    val days: List<Int>,
    val focus: String = ""
)

data class ModulePlanRecord(
    val moduleId: String,
    val moduleName: String,
    val startDate: String,
    val endDate: String,
    val paceSummary: String = "",
    val reason: String = "",
    val source: String = "manual", // manual | ai | quick
    val entries: List<PlanDateEntry> = emptyList(),
    val updatedAt: String = ""
)

data class PlannedSessionView(
    val planItemId: String,
    val moduleId: String,
    val moduleName: String,
    val scheduledDate: String,
    val day: Int,
    val dayFocus: String,
    val orderInDay: Int,
    val sessionsInDay: Int,
    val session: SessionItem?,
    val isCompleted: Boolean,
    val isMissed: Boolean,
    val lumaSlot: String? = null
)

data class LumaSessionMeta(
    val day: Int,
    val scheduledDate: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val isMissed: Boolean = false,
    val lastOrigin: String = "",
    val updatedAt: String = ""
)

data class ResourceStateRecord(
    val resourceId: String,
    val completed: Boolean = false,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val localPdfPath: String = "",
    val localPdfName: String = "",
    val notes: String = "",
    val updatedAt: String = ""
)

data class ReminderSettings(
    val enabled: Boolean = false,
    val hour: Int = 20,
    val minute: Int = 0
)

data class FocusTimerState(
    val day: Int? = null,
    val durationMinutes: Int = 25,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val completedBanner: String? = null
)

data class RevisionDueItem(
    val day: Int,
    val session: SessionItem,
    val reason: String,
    val daysSinceCompletion: Int,
    val priority: Int // higher = more urgent
)

data class StudyVelocityStats(
    val streakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val last7DaysCounts: List<Pair<String, Int>> = emptyList(),
    val sessionsPerWeek: Float = 0f,
    val totalFocusMinutes: Int = 0,
    val estimatedCompletionDate: String? = null
)

data class FlashcardItem(
    val id: String,
    val sourceType: String, // "question" | "session"
    val questionId: String? = null,
    val day: Int? = null,
    val moduleId: String,
    val badge: String,
    val front: String,
    val back: String
)

data class BytewiseUiState(
    val isLoaded: Boolean = false,
    val curriculum: CurriculumData = CurriculumData(),
    val library: LibraryCatalog = LibraryCatalog(),
    val questions: List<QuestionItem> = emptyList(),
    val questionsLoaded: Boolean = false,
    val topicProjects: List<TopicProjectItem> = emptyList(),
    val topicProjectsLoaded: Boolean = false,
    val activeDay: Int = 1,
    val dailyGoalTarget: Int = 2,
    val completions: List<CompletionRecord> = emptyList(),
    val sessionStates: Map<Int, SessionStateRecord> = emptyMap(),
    val moduleStates: Map<String, ModuleStateRecord> = emptyMap(),
    val topicStates: Map<String, TopicStateRecord> = emptyMap(),
    val projectStates: Map<String, ProjectStateRecord> = emptyMap(),
    val milestoneStates: Map<String, MilestoneStateRecord> = emptyMap(),
    val practiceStates: Map<String, PracticeStateRecord> = emptyMap(),
    val modulePlans: Map<String, ModulePlanRecord> = emptyMap(),
    val lumaMeta: Map<Int, LumaSessionMeta> = emptyMap(),
    val resourceStates: Map<String, ResourceStateRecord> = emptyMap(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val reminders: ReminderSettings = ReminderSettings(),
    val lumaStatus: LumaSyncDbHelper.SyncStatus = LumaSyncDbHelper.SyncStatus(),
    val focusTimer: FocusTimerState = FocusTimerState(),
    val revisionDue: List<RevisionDueItem> = emptyList(),
    val velocity: StudyVelocityStats = StudyVelocityStats(),
    val snackbarMessage: String? = null
) {
    val activeCompletedDays: Set<Int> by lazy {
        completions.asSequence().filter { it.isActive }.map { it.day }.toSet()
    }

    val todayCompletedCount: Int by lazy {
        val today = DateUtils.todayIso()
        completions.count { it.isActive && it.localDate == today }
    }

    val pinnedDays: List<Int> by lazy {
        sessionStates.values.asSequence().filter { it.pinned }.map { it.day }.sorted().toList()
    }

    fun isDayPinned(day: Int): Boolean = sessionStates[day]?.pinned == true

    fun isDayCompleted(day: Int): Boolean = activeCompletedDays.contains(day)

    fun effectiveSessionStatus(day: Int): SessionStatus {
        if (isDayCompleted(day)) return SessionStatus.COMPLETED
        val stored = sessionStates[day]?.status
        if (stored != null && stored != SessionStatus.COMPLETED) return stored
        return SessionStatus.NOT_STARTED
    }

    fun isModuleHeldOrSkipped(moduleId: String): Boolean {
        val st = moduleStates[moduleId]?.status
        return st == ModuleTopicStatus.ON_HOLD || st == ModuleTopicStatus.SKIPPED
    }

    fun isDayHeldOrSkipped(day: Int): Boolean {
        val st = effectiveSessionStatus(day)
        if (st == SessionStatus.ON_HOLD || st == SessionStatus.SKIPPED) return true
        val sess = curriculum.session(day) ?: return false
        if (isModuleHeldOrSkipped(sess.moduleId)) return true
        val tSt = topicStates[sess.topicId]?.status
        return tSt == ModuleTopicStatus.ON_HOLD || tSt == ModuleTopicStatus.SKIPPED
    }

    fun nextIncompleteDay(fromDay: Int = 1): Int {
        val total = curriculum.sessions.size.coerceAtLeast(1)
        for (d in fromDay.coerceIn(1, total)..total) {
            if (!isDayCompleted(d) && !isDayHeldOrSkipped(d)) return d
        }
        for (d in 1 until fromDay.coerceIn(1, total)) {
            if (!isDayCompleted(d) && !isDayHeldOrSkipped(d)) return d
        }
        // Fallback: any non-completed day even if on hold
        for (d in 1..total) {
            if (!isDayCompleted(d)) return d
        }
        return total
    }

    fun completedCount(): Int = activeCompletedDays.size

    fun moduleProgress(moduleId: String): Triple<Int, Int, Float> {
        val list = curriculum.sessionsByModule[moduleId].orEmpty()
        if (list.isEmpty()) return Triple(0, 0, 0f)
        val done = list.count { isDayCompleted(it.day) }
        return Triple(done, list.size, done.toFloat() / list.size.toFloat())
    }

    fun plannedForDate(isoDate: String): List<PlannedSessionView> {
        val out = mutableListOf<PlannedSessionView>()
        val today = DateUtils.todayIso()
        for (plan in modulePlans.values) {
            for (entry in plan.entries) {
                if (entry.date != isoDate) continue
                entry.days.forEachIndexed { idx, day ->
                    val s = curriculum.session(day)
                    val done = isDayCompleted(day)
                    val meta = lumaMeta[day]
                    val slot = if (meta != null && meta.startTime.isNotEmpty()) {
                        if (meta.endTime.isNotEmpty()) "${meta.startTime}–${meta.endTime}" else meta.startTime
                    } else null
                    val missed = !done && (meta?.isMissed == true || entry.date < today)
                    out.add(
                        PlannedSessionView(
                            planItemId = "${plan.moduleId}:$isoDate:$day",
                            moduleId = plan.moduleId,
                            moduleName = plan.moduleName,
                            scheduledDate = isoDate,
                            day = day,
                            dayFocus = entry.focus,
                            orderInDay = idx,
                            sessionsInDay = entry.days.size,
                            session = s,
                            isCompleted = done,
                            isMissed = missed,
                            lumaSlot = slot
                        )
                    )
                }
            }
        }
        return out.sortedWith(compareBy({ it.lumaSlot ?: "99:99" }, { it.orderInDay }, { it.day }))
    }

    fun allPlannedDates(): Map<String, List<PlannedSessionView>> {
        val dates = linkedSetOf<String>()
        modulePlans.values.forEach { p -> p.entries.forEach { dates.add(it.date) } }
        return dates.sorted().associateWith { plannedForDate(it) }
    }

    fun plannedDateForDay(day: Int): String? {
        for (plan in modulePlans.values) {
            for (entry in plan.entries) {
                if (day in entry.days) return entry.date
            }
        }
        return null
    }
}
