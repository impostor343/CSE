package io.github.impostor343.cseroadmap.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.impostor343.cseroadmap.sync.LumaSyncContract
import io.github.impostor343.cseroadmap.sync.LumaSyncDbHelper
import io.github.impostor343.cseroadmap.sync.LumaSyncDispatcher
import io.github.impostor343.cseroadmap.ui.theme.AppearanceSettings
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
 * Revision Radar, Study Velocity forecast, Focus Study Timer, and widget updates.
 */
class BytewiseRepository(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val localStore = BytewiseLocalStore.getInstance(appContext)
    private val syncDb = LumaSyncDbHelper.getInstance(appContext)

    private val _state = MutableStateFlow(BytewiseUiState())
    val state: StateFlow<BytewiseUiState> = _state.asStateFlow()

    @Volatile
    var onWidgetsNeedRefresh: ((Context) -> Unit)? = null

    private var timerJob: Job? = null
    private var questionsLoadStarted = false
    private var topicProjectsLoadStarted = false

    init {
        LumaSyncDispatcher.onInboundEventsAvailable = {
            scope.launch { drainInboundLumaEventsInternal() }
        }
        scope.launch { initialize() }
    }

    private suspend fun initialize() {
        val curriculum = CurriculumAssetLoader.loadCoreCurriculum(appContext)
        val library = CurriculumAssetLoader.loadLibraryCatalog(appContext)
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

        val initialState = BytewiseUiState(
            isLoaded = true,
            curriculum = curriculum,
            library = library,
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
            lumaStatus = syncDb.getStatus(appContext)
        )

        val savedDay = localStore.getMeta("active_day").toIntOrNull()
        val savedGoal = localStore.getMeta("daily_goal_target").toIntOrNull()?.coerceIn(1, 10) ?: 2
        val startDay = if (savedDay != null && savedDay in 1..curriculum.sessions.size.coerceAtLeast(1)) {
            savedDay
        } else {
            initialState.nextIncompleteDay(1)
        }

        val withAnalytics = initialState.copy(
            activeDay = startDay,
            dailyGoalTarget = savedGoal,
            revisionDue = computeRevisionDue(curriculum, completions, sessionStates, topicStates),
            velocity = computeVelocity(curriculum, completions, sessionStates)
        )
        _state.value = withAnalytics

        // Sync snapshot & plans mirror to Luma SQLite provider on startup
        syncFullMirrorToLuma(reason = "app-startup", forceReset = false)
        // Drain any inbound Luma events and kick off catch-up pull + outbound flush
        drainInboundLumaEventsInternal()
        LumaSyncDispatcher.pullFromLumaAsync(appContext)
        LumaSyncDispatcher.flushAsync(appContext, forceImmediate = false)
        notifyWidgets()
    }

    fun ensureQuestionsLoaded() {
        if (questionsLoadStarted || _state.value.questionsLoaded) return
        questionsLoadStarted = true
        scope.launch {
            val loaded = CurriculumAssetLoader.loadQuestions(appContext)
            _state.update { it.copy(questions = loaded, questionsLoaded = true) }
        }
    }

    fun ensureTopicProjectsLoaded() {
        if (topicProjectsLoadStarted || _state.value.topicProjectsLoaded) return
        topicProjectsLoadStarted = true
        scope.launch {
            val loaded = CurriculumAssetLoader.loadTopicProjects(appContext)
            _state.update { it.copy(topicProjects = loaded, topicProjectsLoaded = true) }
        }
    }

    fun onAppResumed() {
        scope.launch {
            LumaSyncDispatcher.pullFromLumaBlocking(appContext)
            drainInboundLumaEventsInternal()
            LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
            refreshLumaStatus()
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

    fun setActiveDay(day: Int) {
        val total = _state.value.curriculum.sessions.size.coerceAtLeast(1)
        val clamped = day.coerceIn(1, total)
        _state.update { it.copy(activeDay = clamped) }
        scope.launch { localStore.putMeta("active_day", clamped.toString()) }
    }

    fun jumpToNextIncomplete() {
        val cur = _state.value
        val next = cur.nextIncompleteDay(1)
        setActiveDay(next)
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
            val epoch = localStore.getOrCreateSourceEpoch()
            val syncPayload = buildCompletionSyncJson(rec, sess)
            syncDb.recordCompletion(epoch, syncPayload, silent = silentLuma)
            if (!silentLuma) {
                LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
            }

            reloadStateAndAnalytics(
                snackbar = if (origin == "luma") null else "Day $day marked complete",
                advanceIfActiveDay = if (origin == "luma") null else day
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

            val epoch = localStore.getOrCreateSourceEpoch()
            val arr = JSONArray()
            reopened.forEach { arr.put(buildCompletionSyncJson(it, sess)) }
            syncDb.recordReopen(epoch, nowIso, arr, silent = silentLuma)
            if (!silentLuma) {
                LumaSyncDispatcher.flushAsync(appContext, forceImmediate = true)
            }

            reloadStateAndAnalytics(
                snackbar = if (origin == "luma") null else "Day $day reopened"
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
                SessionStatus.ON_HOLD -> "Day $day put on hold"
                SessionStatus.SKIPPED -> "Day $day skipped"
                SessionStatus.IN_PROGRESS -> "Day $day marked in progress"
                else -> "Day $day resumed"
            }
            reloadStateAndAnalytics(snackbar = label)
        }
    }

    fun toggleSessionPinned(day: Int) {
        scope.launch {
            val prev = _state.value.sessionStates[day] ?: SessionStateRecord(day = day)
            val nextPinned = !prev.pinned
            localStore.saveSessionState(prev.copy(pinned = nextPinned, updatedAt = DateUtils.nowIsoUtc()))
            reloadStateAndAnalytics(snackbar = if (nextPinned) "Pinned Day $day" else "Unpinned Day $day")
        }
    }

    fun setDailyGoalTarget(target: Int) {
        val clamped = target.coerceIn(1, 10)
        _state.update { it.copy(dailyGoalTarget = clamped) }
        scope.launch {
            localStore.putMeta("daily_goal_target", clamped.toString())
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
                // Clear missed flags on Luma meta for moved items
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

    fun setModuleStatus(moduleId: String, status: ModuleTopicStatus, holdReason: String = "", notes: String? = null) {
        scope.launch {
            val prev = _state.value.moduleStates[moduleId] ?: ModuleStateRecord(moduleId = moduleId)
            val modName = _state.value.curriculum.module(moduleId)?.name ?: moduleId
            localStore.saveModuleState(
                prev.copy(
                    status = status,
                    holdReason = if (status == ModuleTopicStatus.ON_HOLD) holdReason.trim() else "",
                    notes = notes ?: prev.notes,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            val label = when (status) {
                ModuleTopicStatus.ON_HOLD -> "$modName placed on hold"
                ModuleTopicStatus.SKIPPED -> "$modName skipped"
                ModuleTopicStatus.NEEDS_REVISION -> "$modName flagged for revision"
                else -> "$modName status updated"
            }
            reloadStateAndAnalytics(snackbar = label)
        }
    }

    fun setTopicStatus(topicId: String, status: ModuleTopicStatus, holdReason: String = "", notes: String? = null) {
        scope.launch {
            val prev = _state.value.topicStates[topicId] ?: TopicStateRecord(topicId = topicId)
            localStore.saveTopicState(
                prev.copy(
                    status = status,
                    holdReason = if (status == ModuleTopicStatus.ON_HOLD) holdReason.trim() else "",
                    notes = notes ?: prev.notes,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
            reloadStateAndAnalytics(snackbar = "Topic status updated")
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

            // Clear missed flag on reschedule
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
                snackbar = if (silentLuma) null else "Day $day planned for ${DateUtils.formatHumanDate(targetDate)}"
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
                reloadStateAndAnalytics(snackbar = "Removed Day $day from schedule")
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
    suspend fun exportBackupToCacheFile(): File = withContext(Dispatchers.IO) {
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
                // Rotate Luma epoch & emit SNAPSHOT_RESET so Luma cleanly resyncs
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
                                completedBanner = "Logged ${loggedMin}m focus on Day $targetDay"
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
        val activeSession = st.curriculum.session(st.activeDay)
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
                            // Silent mirror update prevents echo-loop back to Luma!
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
        advanceIfActiveDay: Int? = null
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
        val syncStatus = syncDb.getStatus(appContext)

        _state.update { cur ->
            val updated = cur.copy(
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
                revisionDue = computeRevisionDue(cur.curriculum, completions, sessionStates, topicStates),
                velocity = computeVelocity(cur.curriculum, completions, sessionStates),
                snackbarMessage = snackbar ?: cur.snackbarMessage
            )
            if (advanceIfActiveDay != null && cur.activeDay == advanceIfActiveDay) {
                val next = updated.nextIncompleteDay(advanceIfActiveDay + 1)
                localStore.putMeta("active_day", next.toString())
                updated.copy(activeDay = next)
            } else {
                updated
            }
        }
        notifyWidgets()
    }

    private fun notifyWidgets() {
        try {
            onWidgetsNeedRefresh?.invoke(appContext)
        } catch (_: Exception) {
        }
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

        // Last 7 days counts (oldest -> today)
        val last7 = (6 downTo 0).map { back ->
            val d = DateUtils.addDays(today, -back)
            d to (byDate[d]?.size ?: 0)
        }

        // Current streak
        var streak = 0
        var cursor = today
        if (!byDate.containsKey(cursor)) {
            cursor = DateUtils.addDays(today, -1)
        }
        while (byDate.containsKey(cursor)) {
            streak++
            cursor = DateUtils.addDays(cursor, -1)
        }

        // Best streak
        val sortedDates = byDate.keys.filter { DateUtils.isIsoDate(it) }.sorted()
        var bestStreak = 0
        var run = 0
        var prevDate: String? = null
        for (d in sortedDates) {
            run = if (prevDate != null && DateUtils.daysBetween(prevDate, d) == 1) run + 1 else 1
            if (run > bestStreak) bestStreak = run
            prevDate = d
        }

        // 28-day rolling pace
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
