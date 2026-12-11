package io.github.impostor343.cseroadmap.data

import io.github.impostor343.cseroadmap.sync.LumaSyncDbHelper
import io.github.impostor343.cseroadmap.ui.theme.AppearanceSettings

sealed class CurriculumLoadState {
    data object Loading : CurriculumLoadState()
    data object Ready : CurriculumLoadState()
    data class Error(val message: String) : CurriculumLoadState()
}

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
    val customColor: String = "",
    val updatedAt: String = ""
)

data class TopicStateRecord(
    val topicId: String,
    val status: ModuleTopicStatus = ModuleTopicStatus.NOT_STARTED,
    val holdReason: String = "",
    val notes: String = "",
    val checkedSkillIds: Set<String> = emptySet(),
    val selfCheckTouched: Boolean = false,
    val revisionDismissed: Boolean = false,
    val lastReviewedAt: String = "",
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

data class TopicRevisionItem(
    val topic: TopicItem,
    val moduleName: String,
    val reasons: List<String>,
    val uncheckedSkills: List<TopicSelfCheckSkill>,
    val totalSkills: Int,
    val isExplicitlyFlagged: Boolean,
    val isKeptForLater: Boolean,
    val priority: Int
)

data class ProgressOverviewStats(
    val completedModules: Int = 0,
    val inProgressModules: Int = 0,
    val heldModules: Int = 0,
    val skippedModules: Int = 0,
    val notStartedModules: Int = 0,
    val totalModules: Int = 0,
    val completedTopics: Int = 0,
    val inProgressTopics: Int = 0,
    val totalTopics: Int = 0,
    val completedSessions: Int = 0,
    val totalSessions: Int = 0,
    val revisionTopicsCount: Int = 0,
    val revisionSessionsCount: Int = 0,
    val uncheckedSkillsCount: Int = 0
)

data class ImprovementInsight(
    val id: String,
    val title: String,
    val detail: String,
    val actionLabel: String,
    val targetTopicId: String? = null,
    val targetModuleId: String? = null,
    val targetDay: Int? = null,
    val kind: String = "next_step" // weak_skills | revision | held_module | next_step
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
    val loadState: CurriculumLoadState = CurriculumLoadState.Loading,
    val curriculum: CurriculumData = CurriculumData(),
    val library: LibraryCatalog = LibraryCatalog(),
    val questions: List<QuestionItem> = emptyList(),
    val questionsLoaded: Boolean = false,
    val topicProjects: List<TopicProjectItem> = emptyList(),
    val topicProjectsLoaded: Boolean = false,
    /** Genuine persisted current learning session (never modified by accidental scrolling). */
    val currentSessionDay: Int = 1,
    /** Temporary UI browse/scroll position in the session deck (never persisted across restart). */
    val browsingDay: Int = 1,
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
    val topicRevisionList: List<TopicRevisionItem> = emptyList(),
    val progressOverview: ProgressOverviewStats = ProgressOverviewStats(),
    val insights: List<ImprovementInsight> = emptyList(),
    val velocity: StudyVelocityStats = StudyVelocityStats(),
    val snackbarMessage: String? = null
) {
    val isLoaded: Boolean get() = loadState is CurriculumLoadState.Ready

    /** Alias kept for compatibility with widgets and recommendations — always reflects genuine currentSessionDay. */
    val activeDay: Int get() = currentSessionDay

    val activeCompletedDays: Set<Int> by lazy {
        completions.asSequence().filter { it.isActive }.map { it.day }.toSet()
    }

    val moduleColors: Map<String, String> by lazy {
        moduleStates.mapNotNull { (id, rec) ->
            rec.customColor.takeIf { it.isNotBlank() }?.let { id to it }
        }.toMap()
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

    /**
     * Canonical module state: On Hold / Skipped preserve saved progress without resetting completed sessions.
     * Otherwise reflects Completed (all sessions done), Needs Revision, In Progress (any session done/in progress),
     * or Not Started.
     */
    fun effectiveModuleStatus(moduleId: String): ModuleTopicStatus {
        val stored = moduleStates[moduleId]?.status
        if (stored == ModuleTopicStatus.ON_HOLD) return ModuleTopicStatus.ON_HOLD
        if (stored == ModuleTopicStatus.SKIPPED) return ModuleTopicStatus.SKIPPED

        val modSessions = curriculum.sessionsByModule[moduleId].orEmpty()
        val doneCount = modSessions.count { isDayCompleted(it.day) }
        if (modSessions.isNotEmpty() && doneCount == modSessions.size) {
            return ModuleTopicStatus.COMPLETED
        }
        if (stored == ModuleTopicStatus.NEEDS_REVISION) return ModuleTopicStatus.NEEDS_REVISION
        val anyStarted = doneCount > 0 ||
            modSessions.any { sessionStates[it.day]?.status == SessionStatus.IN_PROGRESS } ||
            stored == ModuleTopicStatus.IN_PROGRESS
        return if (anyStarted) ModuleTopicStatus.IN_PROGRESS else ModuleTopicStatus.NOT_STARTED
    }

    /**
     * Canonical topic state:
     * - Explicit On Hold / Skipped / Completed (user explicitly marked understood) / Needs Revision take priority.
     * - Checking self-check skills or opening questions NEVER auto-marks a topic Completed; it only puts it In Progress.
     */
    fun effectiveTopicStatus(topicId: String): ModuleTopicStatus {
        val rec = topicStates[topicId]
        val stored = rec?.status
        if (stored == ModuleTopicStatus.ON_HOLD) return ModuleTopicStatus.ON_HOLD
        if (stored == ModuleTopicStatus.SKIPPED) return ModuleTopicStatus.SKIPPED
        if (stored == ModuleTopicStatus.COMPLETED) return ModuleTopicStatus.COMPLETED
        if (stored == ModuleTopicStatus.NEEDS_REVISION) return ModuleTopicStatus.NEEDS_REVISION

        val topic = curriculum.topic(topicId)
        val anyDoneOrStarted = topic?.sessionDays?.any { d ->
            isDayCompleted(d) || sessionStates[d]?.status == SessionStatus.IN_PROGRESS
        } == true || (rec != null && (rec.checkedSkillIds.isNotEmpty() || rec.selfCheckTouched)) ||
            stored == ModuleTopicStatus.IN_PROGRESS

        return if (anyDoneOrStarted) ModuleTopicStatus.IN_PROGRESS else ModuleTopicStatus.NOT_STARTED
    }

    fun isModuleHeldOrSkipped(moduleId: String): Boolean {
        val st = effectiveModuleStatus(moduleId)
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

    fun isDayEligibleCurrent(day: Int): Boolean {
        val total = curriculum.sessions.size
        if (total == 0 || day !in 1..total) return false
        return !isDayCompleted(day) && !isDayHeldOrSkipped(day)
    }

    /**
     * Resolves the genuine current incomplete session day, strictly skipping held/skipped modules,
     * topics, and sessions. Only falls back to held/completed if NO eligible incomplete session exists anywhere.
     */
    fun nextIncompleteDay(fromDay: Int = 1): Int {
        val total = curriculum.sessions.size.coerceAtLeast(1)
        val start = fromDay.coerceIn(1, total)
        for (d in start..total) {
            if (!isDayCompleted(d) && !isDayHeldOrSkipped(d)) return d
        }
        for (d in 1 until start) {
            if (!isDayCompleted(d) && !isDayHeldOrSkipped(d)) return d
        }
        // Fallback only if every incomplete session is on hold/skipped
        for (d in 1..total) {
            if (!isDayCompleted(d)) return d
        }
        return total
    }

    fun resolveCurrentSessionDay(preferredDay: Int? = null): Int {
        if (preferredDay != null && isDayEligibleCurrent(preferredDay)) {
            return preferredDay
        }
        return nextIncompleteDay(1)
    }

    /**
     * Current eligible active module synced with currentSessionDay.
     * Strictly skips modules placed On Hold, Skipped, or already Completed.
     */
    fun currentActiveModule(): ModuleItem? {
        val curSess = curriculum.session(currentSessionDay)
        if (curSess != null) {
            val m = curriculum.module(curSess.moduleId)
            if (m != null) {
                val st = effectiveModuleStatus(m.id)
                if (st != ModuleTopicStatus.ON_HOLD && st != ModuleTopicStatus.SKIPPED && st != ModuleTopicStatus.COMPLETED) {
                    return m
                }
            }
        }
        return curriculum.modules.firstOrNull { m ->
            val st = effectiveModuleStatus(m.id)
            st != ModuleTopicStatus.ON_HOLD && st != ModuleTopicStatus.SKIPPED && st != ModuleTopicStatus.COMPLETED
        }
    }

    /**
     * Next eligible module after the current active module, skipping On Hold, Skipped, and Completed modules.
     */
    fun nextEligibleModule(): ModuleItem? {
        val current = currentActiveModule()
        val eligible = curriculum.modules.filter { m ->
            val st = effectiveModuleStatus(m.id)
            st != ModuleTopicStatus.ON_HOLD && st != ModuleTopicStatus.SKIPPED && st != ModuleTopicStatus.COMPLETED
        }
        if (eligible.isEmpty()) return null
        if (current == null) return eligible.first()
        val curIdx = eligible.indexOfFirst { it.id == current.id }
        return if (curIdx >= 0 && curIdx + 1 < eligible.size) {
            eligible[curIdx + 1]
        } else {
            eligible.firstOrNull { it.id != current.id }
        }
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
