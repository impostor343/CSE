package io.github.impostor343.cseroadmap.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.impostor343.cseroadmap.data.CurriculumLoadState
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.DockDestination
import io.github.impostor343.cseroadmap.ui.components.FloatingBottomDock
import io.github.impostor343.cseroadmap.ui.components.PrimaryButton
import io.github.impostor343.cseroadmap.ui.screens.FlashcardsScreen
import io.github.impostor343.cseroadmap.ui.screens.GlobalSearchScreen
import io.github.impostor343.cseroadmap.ui.screens.HomeScreen
import io.github.impostor343.cseroadmap.ui.screens.LibraryScreen
import io.github.impostor343.cseroadmap.ui.screens.ModuleDetailScreen
import io.github.impostor343.cseroadmap.ui.screens.ModulePlannerScreen
import io.github.impostor343.cseroadmap.ui.screens.PlanHubScreen
import io.github.impostor343.cseroadmap.ui.screens.PracticeScreen
import io.github.impostor343.cseroadmap.ui.screens.ProgressScreen
import io.github.impostor343.cseroadmap.ui.screens.SessionDetailScreen
import io.github.impostor343.cseroadmap.ui.screens.SettingsScreen
import io.github.impostor343.cseroadmap.ui.screens.StatusFilteredSessionsScreen
import io.github.impostor343.cseroadmap.ui.screens.TopicDetailScreen
import io.github.impostor343.cseroadmap.ui.screens.WorkbookGuidesScreen
import io.github.impostor343.cseroadmap.ui.theme.BytewiseTheme
import io.github.impostor343.cseroadmap.ui.theme.LocalReducedMotion

sealed class OverlayDestination {
    data object Search : OverlayDestination()
    data object Settings : OverlayDestination()
    data class SessionDetail(val day: Int) : OverlayDestination()
    data class ModuleDetail(val moduleId: String) : OverlayDestination()
    data class TopicDetail(val topicId: String) : OverlayDestination()
    data class ModulePlanner(val moduleId: String) : OverlayDestination()
    data class StatusList(val status: SessionStatus) : OverlayDestination()
    data object Guides : OverlayDestination()
    data object Flashcards : OverlayDestination()
}

@Composable
fun BytewiseRootApp(
    viewModel: BytewiseViewModel,
    pendingDeepLink: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val destinations = remember {
        listOf(
            DockDestination("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
            DockDestination("plan", "Plan", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
            DockDestination("practice", "Practice", Icons.Filled.Quiz, Icons.Outlined.Quiz),
            DockDestination("progress", "Progress", Icons.Filled.BarChart, Icons.Outlined.BarChart),
            DockDestination("library", "Library", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook)
        )
    }

    var activeTab by rememberSaveable { mutableStateOf("home") }
    var homeSubTab by rememberSaveable { mutableStateOf(0) }
    var planSubTab by rememberSaveable { mutableStateOf(0) }
    val overlayStack = remember { mutableStateListOf<OverlayDestination>() }

    fun pushOverlay(dest: OverlayDestination) {
        overlayStack.add(dest)
    }

    fun popOverlay() {
        if (overlayStack.isNotEmpty()) overlayStack.removeAt(overlayStack.lastIndex)
    }

    // Handle snackbar events
    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Handle widget deep links (#today/<day>, #widget-done/<day>, #widget-info/<day>, #progress, #plans)
    LaunchedEffect(pendingDeepLink, uiState.isLoaded) {
        val route = pendingDeepLink?.trim()
        if (!route.isNullOrEmpty() && uiState.isLoaded) {
            when {
                route.startsWith("#widget-done/") -> {
                    val d = route.removePrefix("#widget-done/").toIntOrNull()
                    if (d != null) {
                        viewModel.markSessionDone(d)
                        activeTab = "home"
                        overlayStack.clear()
                    }
                }
                route.startsWith("#widget-info/") -> {
                    val d = route.removePrefix("#widget-info/").toIntOrNull()
                    if (d != null) {
                        viewModel.setBrowsingDay(d)
                        overlayStack.clear()
                        pushOverlay(OverlayDestination.SessionDetail(d))
                    }
                }
                route.startsWith("#today/") -> {
                    val d = route.removePrefix("#today/").toIntOrNull()
                    if (d != null) viewModel.setBrowsingDay(d)
                    activeTab = "home"
                    homeSubTab = 0
                    overlayStack.clear()
                }
                route == "#progress" -> {
                    activeTab = "progress"
                    overlayStack.clear()
                }
                route == "#plans" -> {
                    activeTab = "plan"
                    planSubTab = 0
                    overlayStack.clear()
                }
            }
            onDeepLinkConsumed()
        }
    }

    BytewiseTheme(
        settings = uiState.appearance,
        moduleColors = uiState.moduleColors
    ) {
        val reducedMotion = LocalReducedMotion.current

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 84.dp)
                )
            }
        ) { innerPadding ->
            when (val loadState = uiState.loadState) {
                is CurriculumLoadState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .testTag("curriculum_loading_view"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Opening Bytewise…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    return@Scaffold
                }
                is CurriculumLoadState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp)
                            .testTag("curriculum_error_view"),
                        contentAlignment = Alignment.Center
                    ) {
                        ArchitecturalCard(modifier = Modifier.widthIn(max = 420.dp)) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = "Curriculum load error",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "Unable to load curriculum",
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = loadState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                PrimaryButton(
                                    text = "Retry",
                                    icon = Icons.Default.Refresh,
                                    onClick = { viewModel.retryLoadCurriculum() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("curriculum_retry_btn")
                                )
                            }
                        }
                    }
                    return@Scaffold
                }
                is CurriculumLoadState.Ready -> Unit
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val isWide = maxWidth >= 600.dp
                val currentOverlay = overlayStack.lastOrNull()

                if (currentOverlay != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = 760.dp)
                                .fillMaxWidth()
                        ) {
                            when (currentOverlay) {
                                is OverlayDestination.Search -> GlobalSearchScreen(
                                    uiState = uiState,
                                    onEnsureQuestionsLoaded = { viewModel.ensureQuestionsLoaded() },
                                    onBack = ::popOverlay,
                                    onOpenSession = { day ->
                                        viewModel.setBrowsingDay(day)
                                        popOverlay()
                                        pushOverlay(OverlayDestination.SessionDetail(day))
                                    },
                                    onOpenModule = { modId ->
                                        popOverlay()
                                        pushOverlay(OverlayDestination.ModuleDetail(modId))
                                    },
                                    onOpenProjects = {
                                        overlayStack.clear()
                                        activeTab = "home"
                                        homeSubTab = 2
                                    },
                                    onOpenPractice = {
                                        overlayStack.clear()
                                        activeTab = "practice"
                                    }
                                )
                                is OverlayDestination.Settings -> SettingsScreen(
                                    uiState = uiState,
                                    onBack = ::popOverlay,
                                    onUpdateAppearance = { viewModel.updateAppearance(it) },
                                    onSetDailyGoal = { viewModel.setDailyGoalTarget(it) },
                                    onUpdateReminders = { viewModel.updateReminders(it) },
                                    onSendTestReminder = { viewModel.sendTestReminder() },
                                    onSyncLumaNow = { viewModel.triggerManualLumaSync() },
                                    onExportBackupFile = { viewModel.exportBackupFile() },
                                    onRestoreBackupFromUri = { viewModel.restoreBackupFromUri(it) }
                                )
                                is OverlayDestination.SessionDetail -> SessionDetailScreen(
                                    day = currentOverlay.day,
                                    uiState = uiState,
                                    onBack = ::popOverlay,
                                    onMarkDone = { viewModel.markSessionDone(it) },
                                    onReopen = { viewModel.reopenSession(it) },
                                    onTogglePin = { viewModel.toggleSessionPinned(it) },
                                    onSetStatus = { d, s, r -> viewModel.setSessionStatus(d, s, r) },
                                    onToggleExitCheck = { d, idx -> viewModel.toggleExitCheckItem(d, idx) },
                                    onSaveReview = { d, n, sum, wc, conf, na, diff, cf ->
                                        viewModel.saveSessionNoteAndReview(d, n, sum, wc, conf, na, diff, cf)
                                    },
                                    onQuickSchedule = { d, date, focus -> viewModel.quickScheduleDay(d, date, focus) },
                                    onUnschedule = { d -> viewModel.removeDayFromPlans(d) },
                                    onSelectTimerDuration = { min, d -> viewModel.selectFocusTimerDuration(min, d) },
                                    onToggleTimer = { d -> viewModel.toggleFocusTimer(d) },
                                    onResetTimer = { d -> viewModel.resetFocusTimer(d) },
                                    onOpenModule = { modId -> pushOverlay(OverlayDestination.ModuleDetail(modId)) },
                                    onOpenTopic = { topicId -> pushOverlay(OverlayDestination.TopicDetail(topicId)) }
                                )
                                is OverlayDestination.ModuleDetail -> ModuleDetailScreen(
                                    moduleId = currentOverlay.moduleId,
                                    uiState = uiState,
                                    onEnsureTopicProjectsLoaded = { viewModel.ensureTopicProjectsLoaded() },
                                    onEnsureQuestionsLoaded = { viewModel.ensureQuestionsLoaded() },
                                    onBack = ::popOverlay,
                                    onOpenTopicDetail = { tid -> pushOverlay(OverlayDestination.TopicDetail(tid)) },
                                    onOpenSessionDetail = { d -> pushOverlay(OverlayDestination.SessionDetail(d)) },
                                    onMarkDone = { d -> viewModel.markSessionDone(d) },
                                    onOpenModulePlanner = { modId -> pushOverlay(OverlayDestination.ModulePlanner(modId)) },
                                    onSetTopicStatus = { tid, st, r -> viewModel.setTopicStatus(tid, st, r) },
                                    onSetModuleColor = { mid, colorId -> viewModel.setModuleColor(mid, colorId) }
                                )
                                is OverlayDestination.TopicDetail -> TopicDetailScreen(
                                    topicId = currentOverlay.topicId,
                                    uiState = uiState,
                                    onEnsureQuestionsLoaded = { viewModel.ensureQuestionsLoaded() },
                                    onEnsureTopicProjectsLoaded = { viewModel.ensureTopicProjectsLoaded() },
                                    onBack = ::popOverlay,
                                    onOpenModuleDetail = { modId -> pushOverlay(OverlayDestination.ModuleDetail(modId)) },
                                    onOpenSessionDetail = { d -> pushOverlay(OverlayDestination.SessionDetail(d)) },
                                    onMarkSessionDone = { d -> viewModel.markSessionDone(d) },
                                    onToggleSelfCheckSkill = { tid, sid -> viewModel.toggleTopicSelfCheckSkill(tid, sid) },
                                    onMarkTopicCompleted = { tid, done -> viewModel.markTopicCompleted(tid, done) },
                                    onSetTopicStatus = { tid, st, r -> viewModel.setTopicStatus(tid, st, r) },
                                    onUpdatePracticeState = { qid, st, notes -> viewModel.updatePracticeState(qid, st, notes) }
                                )
                                is OverlayDestination.ModulePlanner -> ModulePlannerScreen(
                                    moduleId = currentOverlay.moduleId,
                                    uiState = uiState,
                                    onBack = ::popOverlay,
                                    onSavePlan = { plan -> viewModel.saveModulePlan(plan) },
                                    onDeletePlan = { modId -> viewModel.deleteModulePlan(modId) }
                                )
                                is OverlayDestination.StatusList -> StatusFilteredSessionsScreen(
                                    status = currentOverlay.status,
                                    uiState = uiState,
                                    onBack = ::popOverlay,
                                    onOpenSessionDetail = { d -> pushOverlay(OverlayDestination.SessionDetail(d)) }
                                )
                                is OverlayDestination.Guides -> WorkbookGuidesScreen(
                                    uiState = uiState,
                                    onBack = ::popOverlay
                                )
                                is OverlayDestination.Flashcards -> FlashcardsScreen(
                                    uiState = uiState,
                                    onEnsureQuestionsLoaded = { viewModel.ensureQuestionsLoaded() },
                                    onBack = ::popOverlay,
                                    onUpdatePracticeState = { qid, st, notes -> viewModel.updatePracticeState(qid, st, notes) },
                                    onOpenSessionDetail = { d -> pushOverlay(OverlayDestination.SessionDetail(d)) }
                                )
                            }
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (isWide) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                            ) {
                                destinations.forEach { dest ->
                                    val selected = dest.id == activeTab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { activeTab = dest.id },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = { Text(dest.label) }
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .imePadding()
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .then(if (isWide) Modifier.navigationBarsPadding() else Modifier),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                AnimatedContent(
                                    targetState = activeTab,
                                    transitionSpec = {
                                        if (reducedMotion) {
                                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                        } else {
                                            fadeIn(tween(190)) togetherWith fadeOut(tween(152))
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .widthIn(max = 760.dp)
                                        .fillMaxWidth(),
                                    label = "tab_crossfade"
                                ) { tab ->
                                    when (tab) {
                                        "home" -> HomeScreen(
                                            uiState = uiState,
                                            initialSubTab = homeSubTab,
                                            onOpenSearch = { pushOverlay(OverlayDestination.Search) },
                                            onOpenSettings = { pushOverlay(OverlayDestination.Settings) },
                                            onOpenFlashcards = { pushOverlay(OverlayDestination.Flashcards) },
                                            onOpenSessionDetail = { d -> pushOverlay(OverlayDestination.SessionDetail(d)) },
                                            onOpenModuleDetail = { m -> pushOverlay(OverlayDestination.ModuleDetail(m)) },
                                            onOpenTopicDetail = { tid -> pushOverlay(OverlayDestination.TopicDetail(tid)) },
                                            onOpenModulePlanner = { m -> pushOverlay(OverlayDestination.ModulePlanner(m)) },
                                            onBrowseDay = { d -> viewModel.setBrowsingDay(d) },
                                            onSetCurrentSessionDay = { d -> viewModel.setCurrentSessionDay(d, showSnackbar = true) },
                                            onReturnToCurrentSession = { viewModel.returnToCurrentSession() },
                                            onJumpNextIncomplete = { viewModel.jumpToNextIncomplete() },
                                            onMarkDone = { d -> viewModel.markSessionDone(d) },
                                            onReopen = { d -> viewModel.reopenSession(d) },
                                            onTogglePin = { d -> viewModel.toggleSessionPinned(d) },
                                            onSetDailyGoal = { target -> viewModel.setDailyGoalTarget(target) },
                                            onSetSessionStatus = { d, st, r -> viewModel.setSessionStatus(d, st, r) },
                                            onSetModuleStatus = { m, st, r -> viewModel.setModuleStatus(m, st, r) },
                                            onSetModuleColor = { m, colorId -> viewModel.setModuleColor(m, colorId) },
                                            onQuickScheduleDay = { d, date, focus -> viewModel.quickScheduleDay(d, date, focus) },
                                            onUnscheduleDay = { d -> viewModel.removeDayFromPlans(d) },
                                            onSelectTimerDuration = { min, d -> viewModel.selectFocusTimerDuration(min, d) },
                                            onToggleTimer = { d -> viewModel.toggleFocusTimer(d) },
                                            onResetTimer = { d -> viewModel.resetFocusTimer(d) },
                                            onUpdateProject = { id, st, repo, notes -> viewModel.updateProjectState(id, st, repo, notes) },
                                            onAddProjectLog = { id, txt -> viewModel.addProjectDevLog(id, txt) },
                                            onToggleProjectMilestone = { pid, vid -> viewModel.toggleProjectMilestone(pid, vid) },
                                            onPickQuickDrill = { viewModel.pickQuickDrillQuestion() },
                                            onEnsureQuestionsLoaded = { viewModel.ensureQuestionsLoaded() }
                                        )
                                        "plan" -> PlanHubScreen(
                                            uiState = uiState,
                                            initialSubTab = planSubTab,
                                            onOpenSearch = { pushOverlay(OverlayDestination.Search) },
                                            onOpenSettings = { pushOverlay(OverlayDestination.Settings) },
                                            onOpenModulePlanner = { m -> pushOverlay(OverlayDestination.ModulePlanner(m)) },
                                            onDeleteModulePlan = { m -> viewModel.deleteModulePlan(m) },
                                            onOpenSessionDetail = { d -> pushOverlay(OverlayDestination.SessionDetail(d)) },
                                            onSelectDay = { d -> viewModel.setBrowsingDay(d) },
                                            onMarkDone = { d -> viewModel.markSessionDone(d) },
                                            onQuickScheduleDay = { d, date, focus -> viewModel.quickScheduleDay(d, date, focus) },
                                            onRebalanceMissed = { viewModel.rebalanceMissedPlans() }
                                        )
                                        "practice" -> PracticeScreen(
                                            uiState = uiState,
                                            onEnsureQuestionsLoaded = { viewModel.ensureQuestionsLoaded() },
                                            onOpenSearch = { pushOverlay(OverlayDestination.Search) },
                                            onOpenSettings = { pushOverlay(OverlayDestination.Settings) },
                                            onOpenFlashcards = { pushOverlay(OverlayDestination.Flashcards) },
                                            onUpdatePracticeState = { qid, st, notes -> viewModel.updatePracticeState(qid, st, notes) },
                                            onPickQuickDrill = { viewModel.pickQuickDrillQuestion() }
                                        )
                                        "progress" -> ProgressScreen(
                                            uiState = uiState,
                                            onOpenSearch = { pushOverlay(OverlayDestination.Search) },
                                            onOpenSettings = { pushOverlay(OverlayDestination.Settings) },
                                            onOpenSessionDetail = { d -> pushOverlay(OverlayDestination.SessionDetail(d)) },
                                            onOpenModuleDetail = { m -> pushOverlay(OverlayDestination.ModuleDetail(m)) },
                                            onOpenTopicDetail = { tid -> pushOverlay(OverlayDestination.TopicDetail(tid)) },
                                            onOpenStatusList = { st -> pushOverlay(OverlayDestination.StatusList(st)) },
                                            onOpenGuides = { pushOverlay(OverlayDestination.Guides) },
                                            onMarkTopicReviewed = { tid -> viewModel.markTopicReviewed(tid) },
                                            onKeepTopicForLater = { tid -> viewModel.keepTopicForLater(tid) },
                                            onDismissTopicFromRevision = { tid -> viewModel.dismissTopicFromRevision(tid) }
                                        )
                                        else -> LibraryScreen(
                                            uiState = uiState,
                                            onOpenSearch = { pushOverlay(OverlayDestination.Search) },
                                            onOpenSettings = { pushOverlay(OverlayDestination.Settings) },
                                            onUpdateResource = { id, done, p, tot, n -> viewModel.updateResourceState(id, done, p, tot, n) },
                                            onAttachPdf = { id, uri -> viewModel.attachOfflinePdf(id, uri) },
                                            onDetachPdf = { id -> viewModel.detachOfflinePdf(id) }
                                        )
                                    }
                                }
                            }

                            if (!isWide) {
                                FloatingBottomDock(
                                    destinations = destinations,
                                    selectedId = activeTab,
                                    onSelect = { activeTab = it },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
