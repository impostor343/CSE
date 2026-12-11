package io.github.impostor343.cseroadmap.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.impostor343.cseroadmap.sync.LumaSyncContract
import io.github.impostor343.cseroadmap.sync.LumaSyncDbHelper
import io.github.impostor343.cseroadmap.sync.LumaSyncDispatcher
import io.github.impostor343.cseroadmap.ui.theme.AppearanceSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.ceil

/**
 * Central application repository owning curriculum state, durable SQLite user state,
 * 100% offline two-way Luma IPC sync (v1 + v2 with echo-loop prevention),
 * Revision List & Spaced-Repetition Radar, Study Velocity forecast, Focus Study Timer,
 * module colour overrides, and widget updates.
 */
class BytewiseRepository(
    private val appContext: Context,
    autoInitialize: Boolean = true,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val curriculumLoader: suspend (Context) -> CurriculumData = {
        CurriculumAssetLoader.loadCoreCurriculum(it)
    }
) {

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val localStore = BytewiseLocalStore.getInstance(appContext)
    private val syncDb = LumaSyncDbHelper.getInstance(appContext)

    private val _state = MutableStateFlow(BytewiseUiState())
    val state: StateFlow<BytewiseUiState> = _state.asStateFlow()

    @Volatile
    var onWidgetsNeedRefresh: ((Context) -> Unit)? = null

    private var timerJob: Job? = null
    private var questionsLoadStarted = false
    private var topicProjectsLoadStarted = false

    companion object {
        private const val META_CURRENT_SESSION_DAY = "current_session_day"
        private const val META_LEGACY_ACTIVE_DAY = "active_day"
        private const val META_DAILY_GOAL = "daily_goal_target"
    }

    init {
        LumaSyncDispatcher.onInboundEventsAvailable = {
            scope.launch { drainInboundLumaEventsInternal() }
        }
        if (autoInitialize) {
            scope.launch { initializeAndAwait() }
        }
    }

    suspend fun initializeAndAwait() {
        if (_state.value.loadState !is CurriculumLoadState.Ready) {
            _state.update { it.copy(loadState = CurriculumLoadState.Loading) }
        }
        try {
            val curriculum = curriculumLoader(appContext)
            if (curriculum.sessions.isEmpty()) {
                throw IllegalStateException("Curriculum data is empty.")
            }
            val library = try {
                CurriculumAssetLoader.loadLibraryCatalog(appContext)
            } catch (_: Exception) {
                LibraryCatalog()
            }
            val cachedQuestions = CurriculumAssetLoader.peekCachedQuestions()
            val completions = localStore.loadCompletions()
            val sessionStates = localStore.loadSessionStates()
            val moduleStates = localStore.loadModuleStates()
            val topicStates = localStore.loadTopicStates()
            val projectStates = localStore.loadProjectStates()
            val milestoneStates = localStore.loadMilestoneStates()
            val practiceStates = localStore.loadPracticeStates()
            val modulePlans = localStore.loadModulePlans()
            val lumaMeta = localStore.loadLumaSessionMeta()
            val resourceStates = localStore.loadResourceStates()
            val appearance = localStore.loadAppearance()
            val reminders = localStore.loadReminders()
            val syncStatus = try {
                syncDb.getStatus(appContext)
            } catch (_: Exception) {
                LumaSyncDbHelper.SyncStatus()
            }

            val baseState = BytewiseUiState(
                loadState = CurriculumLoadState.Ready,
                curriculum = curriculum,
                library = library,
                questions = cachedQuestions ?: emptyList(),
                questionsLoaded = cachedQuestions != null,
                completions = completions,
                sessionStates = sessionStates,
                moduleStates = moduleStates,
                topicStates = topicStates,
                projectStates = projectStates,
                milestoneStates = milestoneStates,
                practiceStates = practiceStates,
                modulePlans = modulePlans,
                lumaMeta = lumaMeta,
                resourceStates = resourceStates,
                appearance = appearance,
                reminders = reminders,
                lumaStatus = syncStatus
            )

            // Restore genuine current session (separate from ephemeral scroll position).
            // Always validate eligibility so completed or held/skipped modules/sessions are skipped.
            val savedCurrentDay = localStore.getMeta(META_CURRENT_SESSION_DAY).toIntOrNull()
                ?: localStore.getMeta(META_LEGACY_ACTIVE_DAY).toIntOrNull()
            val resolvedCurrentDay = baseState.resolveCurrentSessionDay(savedCurrentDay)
            if (savedCurrentDay != resolvedCurrentDay) {
                localStore.putMeta(META_CURRENT_SESSION_DAY, resolvedCurrentDay.toString())
            }
            val savedGoal = localStore.getMeta(META_DAILY_GOAL).toIntOrNull()?.coerceIn(1, 10) ?: 2

            val stateWithDay = baseState.copy(
                currentSessionDay = resolvedCurrentDay,
                browsingDay = resolvedCurrentDay,
                dailyGoalTarget = savedGoal
            )
            val readyState = enrichWithAnalytics(stateWithDay)
            _state.value = readyState

            // Never block startup on Luma IPC or widgets — run safely in background.
            scope.launch {
                try {
                    syncFullMirrorToLuma(reason = "app-startup", forceReset = false)
                    drainInboundLumaEventsInternal()
                    LumaSyncDispatcher.pullFromLumaAsync(appContext)
                    LumaSyncDispatcher.flushAsync(appContext, forceImmediate = false)
                } catch (_: Exception) {
                }
                notifyWidgets()
            }
        } catch (ex: Throwable) {
            _state.update {
                it.copy(
                    loadState = CurriculumLoadState.Error(
                        ex.message?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Could not load curriculum data from device storage."
                    )
                )
            }
        }
    }

    fun retryLoadCurriculum() {
        scope.launch { initializeAndAwait() }
    }

    fun ensureQuestionsLoaded() {
        if (questionsLoadStarted || _state.value.questionsLoaded) return
        questionsLoadStarted = true
        scope.launch {
            try {
                val loaded = CurriculumAssetLoader.loadQuestions(appContext)
                _state.update { cur ->
                    enrichWithAnalytics(cur.copy(questions = loaded, questionsLoaded = true))
                }
            } catch (_: Exception) {
                questionsLoadStarted = false
            }
        }
    }

    suspend fun ensureQuestionsLoadedAndAwait() {
        if (_state.value.questionsLoaded) return
        questionsLoadStarted = true
        val loaded = CurriculumAssetLoader.loadQuestions(appContext)
        _state.update { cur ->
            enrichWithAnalytics(cur.copy(questions = loaded, questionsLoaded = true))
        }
    }

    fun ensureTopicProjectsLoaded() {
        if (topicProjectsLoadStarted || _state.value.topicProjectsLoaded) return
        topicProjectsLoadStarted = true
        scope.launch {
            try {
                val loaded = CurriculumAssetLoader.loadTopicProjects(appContext)
                _state.update { it.copy(topicProjects = loaded, topicProjectsLoaded = true) }
            } catch (_: Exception) {
                topicProjectsLoadStarted = false
            }
        }
    }

    fun onAppResumed() {
        if (_state.value.loadState is CurriculumLoadState.Error) {
            retryLoadCurriculum()
            return
        }
        scope.launch {
            try {
                LumaSyncDispatcher.pullFromLumaBlocking(appContext)
                drainInboundLumaEventsInternal()
                LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
                refreshLumaStatus()
            } catch (_: Exception) {
            }
        }
    }

    fun triggerManualLumaSync() {
        scope.launch {
            val pulled = LumaSyncDispatcher.pullFromLumaBlocking(appContext)
            val applied = drainInboundLumaEventsInternal()
            syncFullMirrorToLuma(reason = "manual-sync", forceReset = false)
            LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
            delay(250)
            refreshLumaStatus()
            val status = _state.value.lumaStatus
            val msg = when {
                !status.peerTrusted -> "Luma app not detected or signature mismatch — mirror updated locally."
                pulled > 0 || applied > 0 -> "Synced with Luma ($applied update${if (applied == 1) "" else "s"} applied)."
                else -> "Luma sync up to date (${status.activeCount} completed, ${status.plannedCount} planned)."
            }
            postSnackbar(msg)
        }
    }

    /**
     * Ephemeral scroll/browse position in the session deck.
     * NEVER persists to SQLite, NEVER marks a session started/completed, NEVER overwrites currentSessionDay.
     */
    fun setBrowsingDay(day: Int) {
        val total = _state.value.curriculum.sessions.size.coerceAtLeast(1)
        val clamped = day.coerceIn(1, total)
        if (_state.value.browsingDay == clamped) return
        _state.update { it.copy(browsingDay = clamped) }
    }

    /**
     * Explicit user action to set the genuine current session (persisted across restarts).
     */
    fun setCurrentSessionDay(day: Int, showSnackbar: Boolean = false) {
        val st = _state.value
        val total = st.curriculum.sessions.size.coerceAtLeast(1)
        val clamped = day.coerceIn(1, total)
        val sess = st.curriculum.session(clamped)
        _state.update { cur ->
            enrichWithAnalytics(
                cur.copy(
                    currentSessionDay = clamped,
                    browsingDay = clamped,
                    snackbarMessage = if (showSnackbar && sess != null) {
                        "Current session set to ${sess.title}"
                    } else {
                        cur.snackbarMessage
                    }
                )
            )
        }
        scope.launch {
            localStore.putMeta(META_CURRENT_SESSION_DAY, clamped.toString())
            notifyWidgets()
        }
    }

    /**
     * Returns the visible deck back to the persisted genuine current session.
     */
    fun returnToCurrentSession() {
        val current = _state.value.currentSessionDay
        _state.update { it.copy(browsingDay = current) }
    }

    /**
     * Backwards-compatible alias for browsing/previewing a session without mutating persisted currentSessionDay.
     */
    fun setActiveDay(day: Int) = setBrowsingDay(day)

    fun jumpToNextIncomplete() {
        val cur = _state.value
        val next = cur.nextIncompleteDay(1)
        setCurrentSessionDay(next, showSnackbar = false)
    }

    fun clearSnackbar() {
        _state.update { it.copy(snackbarMessage = null) }
    }

    private fun postSnackbar(message: String) {
        _state.update { it.copy(snackbarMessage = message) }
    }

    // --- Session Completion / Reopen (with Luma v1 + v2 sync & echo prevention) ---
    fun markSessionDone(day: Int, origin: String = "bytewise", silentLuma: Boolean = false) {
        scope.launch {
            val st = _state.value
            val sess = st.curriculum.session(day) ?: return@launch
            if (st.isDayCompleted(day)) return@launch

            val nowIso = DateUtils.nowIsoUtc()
            val localDate = DateUtils.todayIso()
            val localTime = DateUtils.nowLocalTime()
            val rec = localStore.insertCompletion(day, nowIso, localDate, localTime)

            val prevState = st.sessionStates[day] ?: SessionStateRecord(day = day)
            val updatedState = prevState.copy(
                status = SessionStatus.COMPLETED,
                holdReason = "",
                updatedAt = nowIso
            )
            localStore.saveSessionState(updatedState)

            // Clear missed badge if previously marked missed by Luma
            val prevMeta = st.lumaMeta[day]
            if (prevMeta != null && prevMeta.isMissed) {
                localStore.saveLumaSessionMeta(prevMeta.copy(isMissed = false, lastOrigin = origin, updatedAt = nowIso))
            }

            // Mirror to Luma SQLite & enqueue outbound event unless silentLuma (origin == "luma")
            try {
                val epoch = localStore.getOrCreateSourceEpoch()
                val syncPayload = buildCompletionSyncJson(rec, sess)
                syncDb.recordCompletion(epoch, syncPayload, silent = silentLuma)
                if (!silentLuma) {
                    LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
                }
            } catch (_: Exception) {
            }

            reloadStateAndAnalytics(
                snackbar = if (origin == "luma") null else "Session marked complete",
                advanceFromCompletedDay = if (origin == "luma") null else day
            )
        }
    }

    fun reopenSession(day: Int, origin: String = "bytewise", silentLuma: Boolean = false) {
        scope.launch {
            val st = _state.value
            val sess = st.curriculum.session(day) ?: return@launch
            val nowIso = DateUtils.nowIsoUtc()
            val reopened = localStore.reopenActiveCompletionsForDay(day, nowIso)
            if (reopened.isEmpty()) return@launch

            val prevState = st.sessionStates[day] ?: SessionStateRecord(day = day)
            val updatedState = prevState.copy(
                status = SessionStatus.IN_PROGRESS,
                updatedAt = nowIso
            )
            localStore.saveSessionState(updatedState)

            try {
                val epoch = localStore.getOrCreateSourceEpoch()
                val arr = JSONArray()
                reopened.forEach { arr.put(buildCompletionSyncJson(it, sess)) }
                syncDb.recordReopen(epoch, nowIso, arr, silent = silentLuma)
                if (!silentLuma) {
                    LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
                }
            } catch (_: Exception) {
            }

            reloadStateAndAnalytics(
                snackbar = if (origin == "luma") null else "Session reopened"
            )
        }
    }

    // --- Learning Liberty: Hold / Skip / Resume for Sessions, Modules, Topics ---
    fun setSessionStatus(day: Int, status: SessionStatus, holdReason: String = "") {
        scope.launch {
            if (status == SessionStatus.COMPLETED) {
                markSessionDone(day)
                return@launch
            }
            val st = _state.value
            if (st.isDayCompleted(day)) {
                reopenSession(day)
            }
            val nowIso = DateUtils.nowIsoUtc()
            val prev = localStore.loadSessionStates()[day] ?: SessionStateRecord(day = day)
            localStore.saveSessionState(
                prev.copy(
                    status = status,
                    holdReason = if (status == SessionStatus.ON_HOLD) holdReason.trim() else "",
                    updatedAt = nowIso
                )
            )
            val label = when (status) {
                SessionStatus.ON_HOLD -> "Session placed on hold"
                SessionStatus.SKIPPED -> "Session skipped"
                SessionStatus.IN_PROGRESS -> "Session marked in progress"
                else -> "Session resumed"
            }
            reloadStateAndAnalytics(
                snackbar = label,
                syncBrowsingIfHeld = status == SessionStatus.ON_HOLD || status == SessionStatus.SKIPPED
            )
        }
    }

    fun toggleSessionPinned(day: Int) {
        scope.launch {
            val prev = _state.value.sessionStates[day] ?: SessionStateRecord(day = day)
            val nextPinned = !prev.pinned
            localStore.saveSessionState(prev.copy(pinned = nextPinned, updatedAt = DateUtils.nowIsoUtc()))
            reloadStateAndAnalytics(snackbar = if (nextPinned) "Session pinned" else "Session unpinned")
        }
    }

    fun setDailyGoalTarget(target: Int) {
        val clamped = target.coerceIn(1, 10)
        _state.update { it.copy(dailyGoalTarget = clamped) }
        scope.launch {
            localStore.putMeta(META_DAILY_GOAL, clamped.toString())
            postSnackbar("Daily goal set to $clamped session${if (clamped == 1) "" else "s"}/day")
        }
    }

    fun rebalanceMissedPlans() {
        scope.launch {
            val st = _state.value
            val today = DateUtils.todayIso()
            val doneDays = st.activeCompletedDays
            var movedTotal = 0
            st.modulePlans.values.forEach { plan ->
                val (rebalanced, moved) = PlannerLogic.rebalancePlanFromToday(
                    plan = plan,
                    completedDays = doneDays,
                    todayIso = today,
                    maxPerDay = st.dailyGoalTarget.coerceIn(1, 4)
                )
                if (moved > 0) {
                    localStore.saveModulePlan(rebalanced)
                    movedTotal += moved
                }
            }
            if (movedTotal > 0) {
                st.lumaMeta.values.filter { it.isMissed }.forEach { meta ->
                    localStore.saveLumaSessionMeta(meta.copy(isMissed = false, updatedAt = DateUtils.nowIsoUtc()))
                }
                syncPlansMirrorToLuma(reason = "auto-rebalance", silent = false)
                LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
                reloadStateAndAnalytics(snackbar = "Rebalanced $movedTotal overdue session${if (movedTotal == 1) "" else "s"} from today")
            } else {
                postSnackbar("All scheduled sessions are already up to date")
            }
        }
    }

    /**
     * Updates module status while preserving completed sessions and custom colour.
     * Placing the current active module On Hold or Skipped immediately syncs Home/currentSessionDay
     * to the next eligible module without losing any completed work.
     */
    fun setModuleStatus(moduleId: String, status: ModuleTopicStatus, holdReason: String = "", notes: String? = null) {
        scope.launch {
            val st = _state.value
            val prev = st.moduleStates[moduleId] ?: ModuleStateRecord(moduleId = moduleId)
            val modName = st.curriculum.module(moduleId)?.name ?: moduleId
            val wasHeld = prev.status == ModuleTopicStatus.ON_HOLD || prev.status == ModuleTopicStatus.SKIPPED
            val nowHeld = status == ModuleTopicStatus.ON_HOLD || status == ModuleTopicStatus.SKIPPED

            localStore.saveModuleState(
                prev.copy(
                    status = status,
                    holdReason = if (status == ModuleTopicStatus.ON_HOLD) holdReason.trim() else "",
                    notes = notes ?: prev.notes,
                    customColor = prev.customColor,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            val label = when (status) {
                ModuleTopicStatus.ON_HOLD -> "$modName placed on hold — moved to next active module"
                ModuleTopicStatus.SKIPPED -> "$modName skipped — moved to next active module"
                ModuleTopicStatus.NEEDS_REVISION -> "$modName flagged for revision"
                ModuleTopicStatus.IN_PROGRESS -> if (wasHeld) "$modName resumed with saved progress" else "$modName active"
                else -> "$modName status updated"
            }
            reloadStateAndAnalytics(
                snackbar = label,
                syncBrowsingIfHeld = nowHeld,
                heldModuleId = if (nowHeld) moduleId else null
            )
        }
    }

    /**
     * Persists a per-module custom colour swatch ID (empty string resets to Auto Domain Colour).
     */
    fun setModuleColor(moduleId: String, colorId: String) {
        scope.launch {
            val st = _state.value
            val prev = st.moduleStates[moduleId] ?: ModuleStateRecord(moduleId = moduleId)
            val modName = st.curriculum.module(moduleId)?.name ?: moduleId
            localStore.saveModuleState(
                prev.copy(
                    customColor = colorId.trim(),
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            val msg = if (colorId.isBlank()) {
                "$modName reset to default colour"
            } else {
                "$modName colour updated"
            }
            reloadStateAndAnalytics(snackbar = msg)
        }
    }

    fun setTopicStatus(topicId: String, status: ModuleTopicStatus, holdReason: String = "", notes: String? = null) {
        scope.launch {
            val prev = _state.value.topicStates[topicId] ?: TopicStateRecord(topicId = topicId)
            val nowIso = DateUtils.nowIsoUtc()
            val dismissRevision = when (status) {
                ModuleTopicStatus.NEEDS_REVISION -> false
                ModuleTopicStatus.COMPLETED -> true
                else -> prev.revisionDismissed
            }
            localStore.saveTopicState(
                prev.copy(
                    status = status,
                    holdReason = if (status == ModuleTopicStatus.ON_HOLD) holdReason.trim() else "",
                    notes = notes ?: prev.notes,
                    revisionDismissed = dismissRevision,
                    lastReviewedAt = if (status == ModuleTopicStatus.COMPLETED) DateUtils.todayIso() else prev.lastReviewedAt,
                    updatedAt = nowIso
                )
            )
            val label = when (status) {
                ModuleTopicStatus.COMPLETED -> "Topic marked understood"
                ModuleTopicStatus.NEEDS_REVISION -> "Topic added to Revision List"
                ModuleTopicStatus.ON_HOLD -> "Topic placed on hold"
                ModuleTopicStatus.SKIPPED -> "Topic skipped"
                else -> "Topic status updated"
            }
            reloadStateAndAnalytics(
                snackbar = label,
                syncBrowsingIfHeld = status == ModuleTopicStatus.ON_HOLD || status == ModuleTopicStatus.SKIPPED
            )
        }
    }

    /**
     * Toggles a single practical "Can I do this?" self-check skill on a topic.
     * Persisted independently across restarts; NEVER auto-marks the topic Completed.
     */
    fun toggleTopicSelfCheckSkill(topicId: String, skillId: String) {
        scope.launch {
            val prev = _state.value.topicStates[topicId] ?: TopicStateRecord(topicId = topicId)
            val wasChecked = skillId in prev.checkedSkillIds
            val nextChecked = if (wasChecked) prev.checkedSkillIds - skillId else prev.checkedSkillIds + skillId
            // Never auto-complete the topic; move NOT_STARTED -> IN_PROGRESS so progress is visible.
            val nextStatus = if (prev.status == ModuleTopicStatus.NOT_STARTED) {
                ModuleTopicStatus.IN_PROGRESS
            } else {
                prev.status
            }
            val nextDismissed = if (wasChecked) false else prev.revisionDismissed
            localStore.saveTopicState(
                prev.copy(
                    status = nextStatus,
                    checkedSkillIds = nextChecked,
                    selfCheckTouched = true,
                    revisionDismissed = nextDismissed,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            reloadStateAndAnalytics()
        }
    }

    /**
     * Explicit user action to mark a topic Understood / Completed or move it back to In Progress.
     */
    fun markTopicCompleted(topicId: String, completed: Boolean) {
        setTopicStatus(
            topicId = topicId,
            status = if (completed) ModuleTopicStatus.COMPLETED else ModuleTopicStatus.IN_PROGRESS
        )
    }

    /**
     * Revision List action: marks topic reviewed today and clears it from the active Revision List.
     */
    fun markTopicReviewed(topicId: String) {
        scope.launch {
            val prev = _state.value.topicStates[topicId] ?: TopicStateRecord(topicId = topicId)
            val nextStatus = if (prev.status == ModuleTopicStatus.NEEDS_REVISION) {
                ModuleTopicStatus.IN_PROGRESS
            } else {
                prev.status
            }
            localStore.saveTopicState(
                prev.copy(
                    status = nextStatus,
                    revisionDismissed = true,
                    lastReviewedAt = DateUtils.todayIso(),
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            reloadStateAndAnalytics(snackbar = "Topic marked reviewed")
        }
    }

    /**
     * Revision List action: keeps topic actively tracked in the Revision List for later review.
     */
    fun keepTopicForLater(topicId: String) {
        scope.launch {
            val prev = _state.value.topicStates[topicId] ?: TopicStateRecord(topicId = topicId)
            localStore.saveTopicState(
                prev.copy(
                    status = ModuleTopicStatus.NEEDS_REVISION,
                    revisionDismissed = false,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            reloadStateAndAnalytics(snackbar = "Kept in Revision List for later")
        }
    }

    /**
     * Revision List action: removes topic from the Revision List without altering completed sessions.
     */
    fun dismissTopicFromRevision(topicId: String) {
        scope.launch {
            val prev = _state.value.topicStates[topicId] ?: TopicStateRecord(topicId = topicId)
            val nextStatus = if (prev.status == ModuleTopicStatus.NEEDS_REVISION) {
                ModuleTopicStatus.IN_PROGRESS
            } else {
                prev.status
            }
            localStore.saveTopicState(
                prev.copy(
                    status = nextStatus,
                    revisionDismissed = true,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            reloadStateAndAnalytics(snackbar = "Removed from Revision List")
        }
    }

    // --- Session Notes, Structured Review & Exit Checklist (v2 Luma sync) ---
    fun saveSessionNoteAndReview(
        day: Int,
        notes: String,
        summary: String,
        whatClicked: String,
        confusion: String,
        nextAction: String,
        difficulty: Int,
        confidence: Int,
        origin: String = "bytewise",
        silentLuma: Boolean = false
    ) {
        scope.launch {
            val sess = _state.value.curriculum.session(day) ?: return@launch
            val nowIso = DateUtils.nowIsoUtc()
            val prev = _state.value.sessionStates[day] ?: SessionStateRecord(day = day)
            val updated = prev.copy(
                notes = notes,
                summary = summary,
                whatClicked = whatClicked,
                confusion = confusion,
                nextAction = nextAction,
                difficulty = difficulty.coerceIn(0, 5),
                confidence = confidence.coerceIn(0, 5),
                updatedAt = nowIso
            )
            localStore.saveSessionState(updated)

            if (!silentLuma) {
                try {
                    val epoch = localStore.getOrCreateSourceEpoch()
                    val hasReview = summary.isNotBlank() || whatClicked.isNotBlank() || confusion.isNotBlank() ||
                        nextAction.isNotBlank() || difficulty > 0 || confidence > 0
                    val eventType = if (hasReview) {
                        LumaSyncContract.EVENT_SESSION_REVIEW_UPDATED
                    } else {
                        LumaSyncContract.EVENT_SESSION_NOTE_UPDATED
                    }
                    val payload = JSONObject().apply {
                        put("day", day)
                        put("sessionId", sess.id)
                        put("moduleId", sess.moduleId)
                        put("moduleName", sess.moduleName)
                        put("topicId", sess.topicId)
                        put("topicName", sess.topicName)
                        put("title", sess.title)
                        put("notes", notes)
                        put("summary", summary)
                        put("whatClicked", whatClicked)
                        put("confusion", confusion)
                        put("nextAction", nextAction)
                        put("difficulty", difficulty)
                        put("confidence", confidence)
                        put("updatedAt", nowIso)
                    }
                    syncDb.recordSessionReviewOrNote(epoch, eventType, day, payload)
                    LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
                } catch (_: Exception) {
                }
            }

            reloadStateAndAnalytics(
                snackbar = if (origin == "luma") null else "Session notes saved"
            )
        }
    }

    fun toggleExitCheckItem(day: Int, index: Int) {
        scope.launch {
            val prev = _state.value.sessionStates[day] ?: SessionStateRecord(day = day)
            val nextSet = if (index in prev.checkedExitItems) {
                prev.checkedExitItems - index
            } else {
                prev.checkedExitItems + index
            }
            localStore.saveSessionState(prev.copy(checkedExitItems = nextSet, updatedAt = DateUtils.nowIsoUtc()))
            reloadStateAndAnalytics()
        }
    }

    // --- Date-Wise Plans (Manual + AI + Quick Assign + Reschedule) ---
    fun saveModulePlan(plan: ModulePlanRecord, reason: String = "plan-updated", silentLuma: Boolean = false) {
        scope.launch {
            localStore.saveModulePlan(plan.copy(updatedAt = DateUtils.nowIsoUtc()))
            syncPlansMirrorToLuma(reason = reason, silent = silentLuma)
            if (!silentLuma) {
                LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
            }
            reloadStateAndAnalytics(snackbar = if (silentLuma) null else "Plan saved for ${plan.moduleName}")
        }
    }

    fun deleteModulePlan(moduleId: String) {
        scope.launch {
            localStore.deleteModulePlan(moduleId)
            syncPlansMirrorToLuma(reason = "plan-deleted", silent = false)
            LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
            reloadStateAndAnalytics(snackbar = "Module plan deleted")
        }
    }

    fun quickScheduleDay(day: Int, targetDate: String, focus: String = "", silentLuma: Boolean = false) {
        scope.launch {
            val st = _state.value
            val sess = st.curriculum.session(day) ?: return@launch
            val mod = st.curriculum.module(sess.moduleId) ?: ModuleItem(
                id = sess.moduleId, name = sess.moduleName, phase = sess.phase,
                startDay = day, endDay = day, sessionCount = 1, topicIds = listOf(sess.topicId)
            )
            val existing = st.modulePlans[mod.id]
            val updated = PlannerLogic.assignDayToDate(existing, mod, day, targetDate, focus)
            localStore.saveModulePlan(updated)

            val prevMeta = st.lumaMeta[day]
            if (prevMeta != null) {
                localStore.saveLumaSessionMeta(
                    prevMeta.copy(
                        scheduledDate = targetDate,
                        isMissed = false,
                        updatedAt = DateUtils.nowIsoUtc()
                    )
                )
            }

            syncPlansMirrorToLuma(reason = "session-rescheduled", silent = silentLuma)
            if (!silentLuma) {
                LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
            }
            reloadStateAndAnalytics(
                snackbar = if (silentLuma) null else "Planned for ${DateUtils.formatHumanDate(targetDate)}"
            )
        }
    }

    fun removeDayFromPlans(day: Int) {
        scope.launch {
            val st = _state.value
            var changed = false
            st.modulePlans.values.forEach { plan ->
                if (plan.entries.any { day in it.days }) {
                    val next = PlannerLogic.removeDayFromPlan(plan, day)
                    if (next == null) localStore.deleteModulePlan(plan.moduleId)
                    else localStore.saveModulePlan(next)
                    changed = true
                }
            }
            if (changed) {
                syncPlansMirrorToLuma(reason = "session-unplanned", silent = false)
                LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
                reloadStateAndAnalytics(snackbar = "Removed session from schedule")
            }
        }
    }

    // --- Projects & Milestones ---
    fun updateProjectState(projectId: String, status: ProjectStatus, repoUrl: String, notes: String) {
        scope.launch {
            val prev = _state.value.projectStates[projectId] ?: ProjectStateRecord(projectId = projectId)
            localStore.saveProjectState(
                prev.copy(
                    status = status,
                    repoUrl = repoUrl.trim(),
                    notes = notes,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            reloadStateAndAnalytics(snackbar = "Project updated")
        }
    }

    fun addProjectDevLog(projectId: String, text: String) {
        if (text.isBlank()) return
        scope.launch {
            val prev = _state.value.projectStates[projectId] ?: ProjectStateRecord(projectId = projectId)
            val entry = ProjectLogEntry(
                id = UUID.randomUUID().toString(),
                date = DateUtils.todayIso(),
                text = text.trim()
            )
            localStore.saveProjectState(
                prev.copy(
                    devLog = listOf(entry) + prev.devLog,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            reloadStateAndAnalytics(snackbar = "Dev log added")
        }
    }

    fun toggleProjectMilestone(projectId: String, versionId: String) {
        scope.launch {
            val key = "$projectId::$versionId"
            val prev = _state.value.milestoneStates[key] ?: MilestoneStateRecord(key = key)
            localStore.saveMilestoneState(
                prev.copy(completed = !prev.completed, updatedAt = DateUtils.nowIsoUtc())
            )
            reloadStateAndAnalytics()
        }
    }

    // --- Practice Questions ---
    fun updatePracticeState(questionId: String, status: PracticeStatus, notes: String? = null) {
        scope.launch {
            val prev = _state.value.practiceStates[questionId] ?: PracticeStateRecord(questionId = questionId)
            localStore.savePracticeState(
                prev.copy(
                    status = status,
                    notes = notes ?: prev.notes,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            reloadStateAndAnalytics()
        }
    }

    // --- Library Bookmarks & Offline PDFs ---
    fun updateResourceState(
        resourceId: String,
        completed: Boolean? = null,
        currentPage: Int? = null,
        totalPages: Int? = null,
        notes: String? = null
    ) {
        scope.launch {
            val prev = _state.value.resourceStates[resourceId] ?: ResourceStateRecord(resourceId = resourceId)
            localStore.saveResourceState(
                prev.copy(
                    completed = completed ?: prev.completed,
                    currentPage = (currentPage ?: prev.currentPage).coerceAtLeast(0),
                    totalPages = (totalPages ?: prev.totalPages).coerceAtLeast(0),
                    notes = notes ?: prev.notes,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            reloadStateAndAnalytics()
        }
    }

    fun attachOfflinePdf(resourceId: String, uri: Uri) {
        scope.launch {
            try {
                val pdfDir = File(appContext.filesDir, "pdfs").apply { mkdirs() }
                val displayName = resolveDisplayName(uri) ?: "$resourceId.pdf"
                val safeName = resourceId.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".pdf"
                val targetFile = File(pdfDir, safeName)
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    targetFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Cannot read selected PDF")

                val prev = _state.value.resourceStates[resourceId] ?: ResourceStateRecord(resourceId = resourceId)
                localStore.saveResourceState(
                    prev.copy(
                        localPdfPath = targetFile.absolutePath,
                        localPdfName = displayName,
                        updatedAt = DateUtils.nowIsoUtc()
                    )
                )
                reloadStateAndAnalytics(snackbar = "Offline PDF attached: $displayName")
            } catch (ex: Exception) {
                postSnackbar("Could not attach PDF: ${ex.message}")
            }
        }
    }

    fun detachOfflinePdf(resourceId: String) {
        scope.launch {
            val prev = _state.value.resourceStates[resourceId] ?: return@launch
            if (prev.localPdfPath.isNotEmpty()) {
                try { File(prev.localPdfPath).delete() } catch (_: Exception) {}
            }
            localStore.saveResourceState(
                prev.copy(localPdfPath = "", localPdfName = "", updatedAt = DateUtils.nowIsoUtc())
            )
            reloadStateAndAnalytics(snackbar = "Offline PDF removed")
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    // --- Appearance & Reminders ---
    fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        val next = transform(_state.value.appearance)
        _state.update { it.copy(appearance = next) }
        scope.launch { localStore.saveAppearance(next) }
    }

    fun updateReminders(settings: ReminderSettings) {
        _state.update { it.copy(reminders = settings) }
        scope.launch { localStore.saveReminders(settings) }
    }

    // --- Backup & Restore ---
    suspend fun exportBackupToCacheFile(): File = withContext(ioDispatcher) {
        val json = localStore.exportBackupJson()
        val outDir = File(appContext.cacheDir, "backups").apply { mkdirs() }
        val file = File(outDir, "bytewise-backup-${DateUtils.todayIso()}.json")
        file.writeText(json, Charsets.UTF_8)
        file
    }

    fun restoreBackupFromUri(uri: Uri) {
        scope.launch {
            try {
                val raw = appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                } ?: throw IllegalStateException("Cannot read backup file")
                val count = localStore.restoreBackupJson(raw)
                localStore.rotateSourceEpoch()
                syncFullMirrorToLuma(reason = "backup-restore", forceReset = true)
                LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
                reloadStateAndAnalytics(snackbar = "Backup restored ($count completions)")
            } catch (ex: Exception) {
                postSnackbar("Restore failed: ${ex.message}")
            }
        }
    }

    // --- Event-Driven Focus Study Timer ---
    fun selectFocusTimerDuration(minutes: Int, day: Int) {
        timerJob?.cancel()
        val clamped = minutes.coerceIn(5, 120)
        _state.update {
            it.copy(
                focusTimer = FocusTimerState(
                    day = day,
                    durationMinutes = clamped,
                    remainingSeconds = clamped * 60,
                    isRunning = false,
                    completedBanner = null
                )
            )
        }
    }

    fun toggleFocusTimer(day: Int) {
        val cur = _state.value.focusTimer
        if (cur.isRunning) {
            timerJob?.cancel()
            _state.update { it.copy(focusTimer = cur.copy(isRunning = false)) }
            return
        }
        val targetDay = cur.day ?: day
        val startSecs = if (cur.remainingSeconds <= 0) cur.durationMinutes * 60 else cur.remainingSeconds
        _state.update {
            it.copy(
                focusTimer = cur.copy(
                    day = targetDay,
                    remainingSeconds = startSecs,
                    isRunning = true,
                    completedBanner = null
                )
            )
        }
        timerJob?.cancel()
        timerJob = scope.launch {
            while (true) {
                delay(1_000L)
                val nowTimer = _state.value.focusTimer
                if (!nowTimer.isRunning) break
                val nextSec = (nowTimer.remainingSeconds - 1).coerceAtLeast(0)
                if (nextSec == 0) {
                    val loggedMin = nowTimer.durationMinutes
                    logFocusMinutes(targetDay, loggedMin)
                    _state.update {
                        it.copy(
                            focusTimer = nowTimer.copy(
                                remainingSeconds = 0,
                                isRunning = false,
                                completedBanner = "Logged ${loggedMin}m focus"
                            )
                        )
                    }
                    break
                } else {
                    _state.update { it.copy(focusTimer = nowTimer.copy(remainingSeconds = nextSec)) }
                }
            }
        }
    }

    fun resetFocusTimer(day: Int) {
        timerJob?.cancel()
        val dur = _state.value.focusTimer.durationMinutes
        _state.update {
            it.copy(
                focusTimer = FocusTimerState(
                    day = day,
                    durationMinutes = dur,
                    remainingSeconds = dur * 60,
                    isRunning = false,
                    completedBanner = null
                )
            )
        }
    }

    private suspend fun logFocusMinutes(day: Int, minutes: Int) {
        val prev = _state.value.sessionStates[day] ?: SessionStateRecord(day = day)
        localStore.saveSessionState(
            prev.copy(
                focusMinutes = prev.focusMinutes + minutes,
                status = if (prev.status == SessionStatus.NOT_STARTED) SessionStatus.IN_PROGRESS else prev.status,
                updatedAt = DateUtils.nowIsoUtc()
            )
        )
        reloadStateAndAnalytics()
    }

    // --- Surprise Me Quick Drill Picker ---
    fun pickQuickDrillQuestion(): QuestionItem? {
        val st = _state.value
        if (st.questions.isEmpty()) return null
        val activeSession = st.curriculum.session(st.currentSessionDay)
        val unattempted = st.questions.filter { q ->
            val ps = st.practiceStates[q.id]?.status ?: PracticeStatus.NOT_STARTED
            ps == PracticeStatus.NOT_STARTED || ps == PracticeStatus.NEEDS_REVISION
        }
        val pool = unattempted.ifEmpty { st.questions }
        if (activeSession != null) {
            val topicMatches = pool.filter { it.topicId == activeSession.topicId }
            if (topicMatches.isNotEmpty()) return topicMatches.random()
            val modMatches = pool.filter { it.moduleId == activeSession.moduleId }
            if (modMatches.isNotEmpty()) return modMatches.random()
        }
        return pool.random()
    }

    // --- Luma Mirroring & Inbound v2 Drain ---
    private fun buildCompletionSyncJson(rec: CompletionRecord, sess: SessionItem): JSONObject {
        return JSONObject().apply {
            put("completionId", rec.id)
            put("day", rec.day)
            put("sessionId", sess.id)
            put("moduleId", sess.moduleId)
            put("moduleName", sess.moduleName)
            put("topicId", sess.topicId)
            put("topicName", sess.topicName)
            put("title", sess.title)
            put("phase", sess.phase)
            put("completedAt", rec.completedAt)
            put("localDate", rec.localDate)
            put("localTime", rec.localTime)
            if (rec.reopenedAt != null) put("reopenedAt", rec.reopenedAt)
            put("isActive", rec.isActive)
        }
    }

    private fun syncFullMirrorToLuma(reason: String, forceReset: Boolean) {
        val curriculum = _state.value.curriculum
        val epoch = localStore.getOrCreateSourceEpoch()
        val completions = localStore.loadCompletions()
        val arr = JSONArray()
        completions.forEach { rec ->
            val sess = curriculum.session(rec.day) ?: return@forEach
            arr.put(buildCompletionSyncJson(rec, sess))
        }
        syncDb.syncSnapshot(epoch, reason, forceReset, arr)
        syncPlansMirrorToLuma(reason = reason, silent = false)
    }

    private fun syncPlansMirrorToLuma(reason: String, silent: Boolean) {
        val curriculum = _state.value.curriculum
        val epoch = localStore.getOrCreateSourceEpoch()
        val plans = localStore.loadModulePlans().values
        val items = JSONArray()
        for (plan in plans) {
            for (entry in plan.entries) {
                val count = entry.days.size
                entry.days.forEachIndexed { idx, day ->
                    val sess = curriculum.session(day) ?: return@forEachIndexed
                    items.put(
                        JSONObject().apply {
                            put("planItemId", "${plan.moduleId}:${entry.date}:$day")
                            put("moduleId", plan.moduleId)
                            put("moduleName", plan.moduleName)
                            put("scheduledDate", entry.date)
                            put("day", day)
                            put("sessionId", sess.id)
                            put("topicId", sess.topicId)
                            put("topicName", sess.topicName)
                            put("title", sess.title)
                            put("phase", sess.phase)
                            put("estimatedTime", sess.estimatedTime)
                            put("dayFocus", entry.focus)
                            put("orderInDay", idx)
                            put("sessionsInDay", count)
                            put("planReason", plan.reason)
                            put("planUpdatedAt", plan.updatedAt)
                        }
                    )
                }
            }
        }
        syncDb.syncPlans(epoch, reason, items, silent = silent)
    }

    private suspend fun drainInboundLumaEventsInternal(): Int {
        val pending = syncDb.fetchPendingInboundLumaEvents(200)
        if (pending.isEmpty()) return 0

        val appliedIds = mutableListOf<String>()
        val curriculum = _state.value.curriculum
        var plansTouched = false

        for (ev in pending) {
            try {
                val payload = JSONObject(ev.payloadJson)
                val day = if (ev.day > 0) ev.day else payload.optInt("day", 0)
                if (day <= 0) {
                    appliedIds.add(ev.eventId)
                    continue
                }
                val sess = curriculum.session(day)
                val nowIso = DateUtils.nowIsoUtc()

                when (ev.eventType) {
                    LumaSyncContract.LUMA_EVENT_SESSION_COMPLETED -> {
                        if (sess != null && !_state.value.isDayCompleted(day)) {
                            val localDate = payload.optString("localDate", DateUtils.todayIso())
                            val localTime = payload.optString("localTime", DateUtils.nowLocalTime())
                            val completedAt = payload.optString("completedAt", nowIso)
                            val rec = localStore.insertCompletion(day, completedAt, localDate, localTime)
                            val prev = localStore.loadSessionStates()[day] ?: SessionStateRecord(day = day)
                            localStore.saveSessionState(prev.copy(status = SessionStatus.COMPLETED, holdReason = "", updatedAt = nowIso))
                            val epoch = localStore.getOrCreateSourceEpoch()
                            syncDb.recordCompletion(epoch, buildCompletionSyncJson(rec, sess), silent = true)
                        }
                        val prevMeta = localStore.loadLumaSessionMeta()[day] ?: LumaSessionMeta(day = day)
                        localStore.saveLumaSessionMeta(prevMeta.copy(isMissed = false, lastOrigin = "luma", updatedAt = nowIso))
                    }
                    LumaSyncContract.LUMA_EVENT_SESSION_REOPENED -> {
                        if (sess != null) {
                            val reopened = localStore.reopenActiveCompletionsForDay(day, nowIso)
                            if (reopened.isNotEmpty()) {
                                val prev = localStore.loadSessionStates()[day] ?: SessionStateRecord(day = day)
                                localStore.saveSessionState(prev.copy(status = SessionStatus.IN_PROGRESS, updatedAt = nowIso))
                                val arr = JSONArray()
                                reopened.forEach { arr.put(buildCompletionSyncJson(it, sess)) }
                                syncDb.recordReopen(localStore.getOrCreateSourceEpoch(), nowIso, arr, silent = true)
                            }
                        }
                    }
                    LumaSyncContract.LUMA_EVENT_SESSION_SCHEDULED -> {
                        val targetDate = payload.optString("scheduledDate", payload.optString("date", ""))
                        val startTime = payload.optString("startTime", "")
                        val endTime = payload.optString("endTime", "")
                        if (DateUtils.isIsoDate(targetDate) && sess != null) {
                            val mod = curriculum.module(sess.moduleId)
                            if (mod != null) {
                                val existing = localStore.loadModulePlans()[mod.id]
                                val updated = PlannerLogic.assignDayToDate(existing, mod, day, targetDate)
                                localStore.saveModulePlan(updated)
                                plansTouched = true
                            }
                        }
                        val prevMeta = localStore.loadLumaSessionMeta()[day] ?: LumaSessionMeta(day = day)
                        localStore.saveLumaSessionMeta(
                            prevMeta.copy(
                                scheduledDate = targetDate.ifEmpty { prevMeta.scheduledDate },
                                startTime = startTime.ifEmpty { prevMeta.startTime },
                                endTime = endTime.ifEmpty { prevMeta.endTime },
                                isMissed = false,
                                lastOrigin = "luma",
                                updatedAt = nowIso
                            )
                        )
                    }
                    LumaSyncContract.LUMA_EVENT_SESSION_MISSED -> {
                        val prevMeta = localStore.loadLumaSessionMeta()[day] ?: LumaSessionMeta(day = day)
                        localStore.saveLumaSessionMeta(
                            prevMeta.copy(
                                scheduledDate = payload.optString("scheduledDate", prevMeta.scheduledDate),
                                isMissed = true,
                                lastOrigin = "luma",
                                updatedAt = nowIso
                            )
                        )
                    }
                    LumaSyncContract.LUMA_EVENT_SESSION_REVIEW_SAVED -> {
                        val prev = localStore.loadSessionStates()[day] ?: SessionStateRecord(day = day)
                        localStore.saveSessionState(
                            prev.copy(
                                notes = payload.optString("notes", prev.notes),
                                summary = payload.optString("summary", prev.summary),
                                whatClicked = payload.optString("whatClicked", prev.whatClicked),
                                confusion = payload.optString("confusion", prev.confusion),
                                nextAction = payload.optString("nextAction", prev.nextAction),
                                difficulty = payload.optInt("difficulty", prev.difficulty),
                                confidence = payload.optInt("confidence", prev.confidence),
                                updatedAt = nowIso
                            )
                        )
                    }
                }
                appliedIds.add(ev.eventId)
            } catch (_: Exception) {
                appliedIds.add(ev.eventId)
            }
        }

        if (appliedIds.isNotEmpty()) {
            syncDb.markInboundLumaEventsApplied(appliedIds)
            if (plansTouched) {
                syncPlansMirrorToLuma(reason = "luma-inbound-mirror", silent = true)
            }
            reloadStateAndAnalytics()
        }
        return appliedIds.size
    }

    private fun refreshLumaStatus() {
        _state.update { it.copy(lumaStatus = syncDb.getStatus(appContext)) }
    }

    private fun reloadStateAndAnalytics(
        snackbar: String? = null,
        advanceFromCompletedDay: Int? = null,
        syncBrowsingIfHeld: Boolean = false,
        heldModuleId: String? = null
    ) {
        val completions = localStore.loadCompletions()
        val sessionStates = localStore.loadSessionStates()
        val moduleStates = localStore.loadModuleStates()
        val topicStates = localStore.loadTopicStates()
        val projectStates = localStore.loadProjectStates()
        val milestoneStates = localStore.loadMilestoneStates()
        val practiceStates = localStore.loadPracticeStates()
        val modulePlans = localStore.loadModulePlans()
        val lumaMeta = localStore.loadLumaSessionMeta()
        val resourceStates = localStore.loadResourceStates()
        val syncStatus = try {
            syncDb.getStatus(appContext)
        } catch (_: Exception) {
            _state.value.lumaStatus
        }

        _state.update { cur ->
            val updatedBase = cur.copy(
                completions = completions,
                sessionStates = sessionStates,
                moduleStates = moduleStates,
                topicStates = topicStates,
                projectStates = projectStates,
                milestoneStates = milestoneStates,
                practiceStates = practiceStates,
                modulePlans = modulePlans,
                lumaMeta = lumaMeta,
                resourceStates = resourceStates,
                lumaStatus = syncStatus,
                snackbarMessage = snackbar ?: cur.snackbarMessage
            )

            // Re-sync genuine currentSessionDay when completed or when its module/topic/session was placed On Hold / Skipped.
            val prevCurrent = cur.currentSessionDay
            val nextCurrent = when {
                advanceFromCompletedDay != null && prevCurrent == advanceFromCompletedDay -> {
                    updatedBase.nextIncompleteDay(advanceFromCompletedDay + 1)
                }
                !updatedBase.isDayEligibleCurrent(prevCurrent) -> {
                    updatedBase.nextIncompleteDay(1)
                }
                else -> prevCurrent
            }

            if (nextCurrent != prevCurrent) {
                localStore.putMeta(META_CURRENT_SESSION_DAY, nextCurrent.toString())
            }

            val browsingSession = updatedBase.curriculum.session(cur.browsingDay)
            val browsingBelongsToHeldModule = heldModuleId != null && browsingSession?.moduleId == heldModuleId
            val nextBrowsing = when {
                advanceFromCompletedDay != null && cur.browsingDay == advanceFromCompletedDay -> nextCurrent
                syncBrowsingIfHeld && (cur.browsingDay == prevCurrent || browsingBelongsToHeldModule || updatedBase.isDayHeldOrSkipped(cur.browsingDay)) -> nextCurrent
                else -> cur.browsingDay
            }

            enrichWithAnalytics(
                updatedBase.copy(
                    currentSessionDay = nextCurrent,
                    browsingDay = nextBrowsing
                )
            )
        }
        notifyWidgets()
    }

    private fun enrichWithAnalytics(state: BytewiseUiState): BytewiseUiState {
        val revisionDue = computeRevisionDue(
            curriculum = state.curriculum,
            completions = state.completions,
            sessionStates = state.sessionStates,
            topicStates = state.topicStates
        )
        val topicRevisions = computeTopicRevisionList(state)
        val velocity = computeVelocity(state.curriculum, state.completions, state.sessionStates)
        val overview = computeProgressOverview(state, revisionDue, topicRevisions)
        val insights = computeInsights(state, overview, topicRevisions, revisionDue)
        return state.copy(
            revisionDue = revisionDue,
            topicRevisionList = topicRevisions,
            progressOverview = overview,
            insights = insights,
            velocity = velocity
        )
    }

    private fun notifyWidgets() {
        try {
            onWidgetsNeedRefresh?.invoke(appContext)
        } catch (_: Exception) {
        }
    }

    // --- Topic Revision List (Flagged Topics + Unchecked Practical Self-Check Skills) ---
    private fun computeTopicRevisionList(state: BytewiseUiState): List<TopicRevisionItem> {
        val curriculum = state.curriculum
        val activeCompleted = state.activeCompletedDays
        val questionsByTopic = state.questions.groupBy { it.topicId }
        val out = mutableListOf<TopicRevisionItem>()

        for (topic in curriculum.topics) {
            val rec = state.topicStates[topic.id]
            val effStatus = state.effectiveTopicStatus(topic.id)
            if (effStatus == ModuleTopicStatus.ON_HOLD || effStatus == ModuleTopicStatus.SKIPPED) continue

            val topicQuestions = questionsByTopic[topic.id].orEmpty()
            val skills = curriculum.selfCheckSkillsForTopic(topic.id, topicQuestions)
            val checkedIds = rec?.checkedSkillIds.orEmpty()
            val uncheckedSkills = skills.filter { it.id !in checkedIds }

            val isExplicitlyFlagged = rec?.status == ModuleTopicStatus.NEEDS_REVISION
            val anySessionDone = topic.sessionDays.any { it in activeCompleted }
            val hasUncheckedTrigger = rec?.revisionDismissed != true &&
                uncheckedSkills.isNotEmpty() &&
                (rec?.selfCheckTouched == true || (anySessionDone && rec?.status != ModuleTopicStatus.COMPLETED))

            if (!isExplicitlyFlagged && !hasUncheckedTrigger) continue

            val reasons = mutableListOf<String>()
            if (isExplicitlyFlagged) {
                reasons.add("Flagged for revision")
            }
            if (uncheckedSkills.isNotEmpty() && (rec?.selfCheckTouched == true || anySessionDone || isExplicitlyFlagged)) {
                reasons.add("${uncheckedSkills.size} of ${skills.size} self-check skills unchecked")
            }
            if (reasons.isEmpty()) {
                reasons.add("Needs review")
            }

            val priority = (if (isExplicitlyFlagged) 40 else 0) +
                (if (rec?.selfCheckTouched == true && uncheckedSkills.isNotEmpty()) 25 else 0) +
                (uncheckedSkills.size * 4)

            val modName = curriculum.module(topic.moduleId)?.name ?: topic.moduleId
            out.add(
                TopicRevisionItem(
                    topic = topic,
                    moduleName = modName,
                    reasons = reasons,
                    uncheckedSkills = uncheckedSkills,
                    totalSkills = skills.size,
                    isExplicitlyFlagged = isExplicitlyFlagged,
                    isKeptForLater = isExplicitlyFlagged,
                    priority = priority
                )
            )
        }
        return out.sortedWith(
            compareByDescending<TopicRevisionItem> { it.priority }
                .thenBy { it.topic.sessionDays.firstOrNull() ?: Int.MAX_VALUE }
        )
    }

    // --- Progress Overview (Consistent Real Curriculum Counts) ---
    private fun computeProgressOverview(
        state: BytewiseUiState,
        revisionDue: List<RevisionDueItem>,
        topicRevisions: List<TopicRevisionItem>
    ): ProgressOverviewStats {
        var completedMods = 0
        var inProgressMods = 0
        var heldMods = 0
        var skippedMods = 0
        var notStartedMods = 0

        state.curriculum.modules.forEach { mod ->
            when (state.effectiveModuleStatus(mod.id)) {
                ModuleTopicStatus.COMPLETED -> completedMods++
                ModuleTopicStatus.ON_HOLD -> heldMods++
                ModuleTopicStatus.SKIPPED -> skippedMods++
                ModuleTopicStatus.IN_PROGRESS, ModuleTopicStatus.NEEDS_REVISION -> inProgressMods++
                ModuleTopicStatus.NOT_STARTED -> notStartedMods++
            }
        }

        var completedTopics = 0
        var inProgressTopics = 0
        state.curriculum.topics.forEach { topic ->
            when (state.effectiveTopicStatus(topic.id)) {
                ModuleTopicStatus.COMPLETED -> completedTopics++
                ModuleTopicStatus.IN_PROGRESS, ModuleTopicStatus.NEEDS_REVISION -> inProgressTopics++
                else -> Unit
            }
        }

        val uncheckedSkillsCount = topicRevisions.sumOf { it.uncheckedSkills.size }

        return ProgressOverviewStats(
            completedModules = completedMods,
            inProgressModules = inProgressMods,
            heldModules = heldMods,
            skippedModules = skippedMods,
            notStartedModules = notStartedMods,
            totalModules = state.curriculum.modules.size,
            completedTopics = completedTopics,
            inProgressTopics = inProgressTopics,
            totalTopics = state.curriculum.topics.size,
            completedSessions = state.activeCompletedDays.size,
            totalSessions = state.curriculum.sessions.size,
            revisionTopicsCount = topicRevisions.size,
            revisionSessionsCount = revisionDue.size,
            uncheckedSkillsCount = uncheckedSkillsCount
        )
    }

    // --- Evidence-Based Actionable Improvement Insights (No Invented Scores) ---
    private fun computeInsights(
        state: BytewiseUiState,
        overview: ProgressOverviewStats,
        topicRevisions: List<TopicRevisionItem>,
        revisionDue: List<RevisionDueItem>
    ): List<ImprovementInsight> {
        val out = mutableListOf<ImprovementInsight>()

        val topWeakSkillsTopic = topicRevisions.firstOrNull { it.uncheckedSkills.isNotEmpty() }
        if (topWeakSkillsTopic != null) {
            val firstSkill = topWeakSkillsTopic.uncheckedSkills.first().statement
            out.add(
                ImprovementInsight(
                    id = "weak_skills_${topWeakSkillsTopic.topic.id}",
                    title = "Unchecked self-check skills in ${topWeakSkillsTopic.topic.name}",
                    detail = "${topWeakSkillsTopic.uncheckedSkills.size} of ${topWeakSkillsTopic.totalSkills} skills still unchecked — start with: \"$firstSkill\"",
                    actionLabel = "Open Topic",
                    targetTopicId = topWeakSkillsTopic.topic.id,
                    kind = "weak_skills"
                )
            )
        }

        val flaggedCount = topicRevisions.count { it.isExplicitlyFlagged }
        if (flaggedCount > 0 || revisionDue.isNotEmpty()) {
            val topFlagged = topicRevisions.firstOrNull { it.isExplicitlyFlagged }
            val topDue = revisionDue.firstOrNull()
            val detailParts = mutableListOf<String>()
            if (flaggedCount > 0) detailParts.add("$flaggedCount flagged topic${if (flaggedCount == 1) "" else "s"}")
            if (revisionDue.isNotEmpty()) detailParts.add("${revisionDue.size} spaced review session${if (revisionDue.size == 1) "" else "s"}")
            out.add(
                ImprovementInsight(
                    id = "revision_workload",
                    title = "Revision workload ready for review",
                    detail = "${detailParts.joinToString(" and ")} waiting in your queue.",
                    actionLabel = if (topFlagged != null) "Review Topic" else "Open Session",
                    targetTopicId = topFlagged?.topic?.id,
                    targetDay = if (topFlagged == null) topDue?.day else null,
                    kind = "revision"
                )
            )
        }

        val heldModule = state.curriculum.modules.firstOrNull {
            state.effectiveModuleStatus(it.id) == ModuleTopicStatus.ON_HOLD
        }
        if (heldModule != null) {
            val (done, total, _) = state.moduleProgress(heldModule.id)
            out.add(
                ImprovementInsight(
                    id = "held_module_${heldModule.id}",
                    title = "${heldModule.name} is on hold",
                    detail = "$done of $total sessions preserved. Resume whenever you're ready without losing progress.",
                    actionLabel = "View Module",
                    targetModuleId = heldModule.id,
                    kind = "held_module"
                )
            )
        }

        val activeMod = state.currentActiveModule()
        val currentSess = state.curriculum.session(state.currentSessionDay)
        if (activeMod != null && currentSess != null) {
            val (done, total, _) = state.moduleProgress(activeMod.id)
            out.add(
                ImprovementInsight(
                    id = "next_step_${currentSess.day}",
                    title = "Next step: ${activeMod.name}",
                    detail = "Current session: ${currentSess.title} ($done/$total module sessions done).",
                    actionLabel = "Continue",
                    targetDay = currentSess.day,
                    kind = "next_step"
                )
            )
        }

        return out.take(4)
    }

    // --- Spaced-Repetition Revision Radar (+3, +7, +21, +45 days + low confidence / confusion / topic flags) ---
    private fun computeRevisionDue(
        curriculum: CurriculumData,
        completions: List<CompletionRecord>,
        sessionStates: Map<Int, SessionStateRecord>,
        topicStates: Map<String, TopicStateRecord>
    ): List<RevisionDueItem> {
        val today = DateUtils.todayIso()
        val offsets = curriculum.meta.revisionOffsets.ifEmpty { listOf(3, 7, 21, 45) }
        val activeByDay = completions
            .filter { it.isActive }
            .groupBy { it.day }
            .mapValues { (_, list) -> list.maxBy { it.id } }

        val out = mutableListOf<RevisionDueItem>()
        for ((day, rec) in activeByDay) {
            val sess = curriculum.session(day) ?: continue
            val delta = DateUtils.daysBetween(rec.localDate, today)
            val ss = sessionStates[day]
            val topicFlagged = topicStates[sess.topicId]?.status == ModuleTopicStatus.NEEDS_REVISION
            val lowConf = (ss?.confidence ?: 0) in 1..2
            val hasConfusion = !ss?.confusion.isNullOrBlank()

            val matchedOffset = offsets.firstOrNull { offset -> delta in offset..(offset + 2) }
            val reason = when {
                topicFlagged -> "Topic flagged for revision"
                lowConf -> "Low confidence (${ss?.confidence}/5)"
                hasConfusion -> "Open confusion note"
                matchedOffset != null -> "+${matchedOffset}d spaced review"
                else -> null
            }
            if (reason != null) {
                val priority = (if (topicFlagged) 30 else 0) +
                    (if (lowConf) 25 else 0) +
                    (if (hasConfusion) 15 else 0) +
                    (if (matchedOffset != null) 20 else 0)
                out.add(
                    RevisionDueItem(
                        day = day,
                        session = sess,
                        reason = reason,
                        daysSinceCompletion = delta.coerceAtLeast(0),
                        priority = priority
                    )
                )
            }
        }
        return out.sortedWith(compareByDescending<RevisionDueItem> { it.priority }.thenByDescending { it.daysSinceCompletion }).take(15)
    }

    // --- Velocity, 7-Day Chart & Completion Forecast ---
    private fun computeVelocity(
        curriculum: CurriculumData,
        completions: List<CompletionRecord>,
        sessionStates: Map<Int, SessionStateRecord>
    ): StudyVelocityStats {
        val today = DateUtils.todayIso()
        val active = completions.filter { it.isActive }
        val byDate = active.groupBy { it.localDate }

        val last7 = (6 downTo 0).map { back ->
            val d = DateUtils.addDays(today, -back)
            d to (byDate[d]?.size ?: 0)
        }

        var streak = 0
        var cursor = today
        if (!byDate.containsKey(cursor)) {
            cursor = DateUtils.addDays(today, -1)
        }
        while (byDate.containsKey(cursor)) {
            streak++
            cursor = DateUtils.addDays(cursor, -1)
        }

        val sortedDates = byDate.keys.filter { DateUtils.isIsoDate(it) }.sorted()
        var bestStreak = 0
        var run = 0
        var prevDate: String? = null
        for (d in sortedDates) {
            run = if (prevDate != null && DateUtils.daysBetween(prevDate, d) == 1) run + 1 else 1
            if (run > bestStreak) bestStreak = run
            prevDate = d
        }

        val cutoff28 = DateUtils.addDays(today, -27)
        val last28Count = active.count { it.localDate >= cutoff28 }
        val sessionsPerWeek = (last28Count / 4.0f)

        val remaining = (curriculum.sessions.size - active.map { it.day }.distinct().size).coerceAtLeast(0)
        val forecast = if (sessionsPerWeek >= 0.5f && remaining > 0) {
            val weeksNeeded = remaining / sessionsPerWeek
            val daysNeeded = ceil(weeksNeeded * 7.0).toInt().coerceAtMost(3650)
            DateUtils.addDays(today, daysNeeded)
        } else null

        val totalFocusMinutes = sessionStates.values.sumOf { it.focusMinutes }

        return StudyVelocityStats(
            streakDays = streak,
            bestStreakDays = bestStreak,
            last7DaysCounts = last7,
            sessionsPerWeek = sessionsPerWeek,
            totalFocusMinutes = totalFocusMinutes,
            estimatedCompletionDate = forecast
        )
    }
}
