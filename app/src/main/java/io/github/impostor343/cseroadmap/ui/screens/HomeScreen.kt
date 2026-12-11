package io.github.impostor343.cseroadmap.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.DateUtils
import io.github.impostor343.cseroadmap.data.ModuleTopicStatus
import io.github.impostor343.cseroadmap.data.ProjectStatus
import io.github.impostor343.cseroadmap.data.QuestionItem
import io.github.impostor343.cseroadmap.data.SessionItem
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.data.TitleShortener
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalDivider
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.EditorialHeader
import io.github.impostor343.cseroadmap.ui.components.InteractiveHeroEmblem
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.PrimaryButton
import io.github.impostor343.cseroadmap.ui.components.RecessedSegmentedControl
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.SectionHeader
import io.github.impostor343.cseroadmap.ui.components.ThinProgressBar
import io.github.impostor343.cseroadmap.ui.components.TintedArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.components.rememberModuleVisual
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.LocalReducedMotion
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents
import kotlin.math.abs

@Composable
fun HomeScreen(
    uiState: BytewiseUiState,
    initialSubTab: Int = 0,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFlashcards: () -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onOpenModuleDetail: (String) -> Unit,
    onOpenTopicDetail: (String) -> Unit,
    onOpenModulePlanner: (String) -> Unit,
    onBrowseDay: (Int) -> Unit,
    onSetCurrentSessionDay: (Int) -> Unit,
    onReturnToCurrentSession: () -> Unit,
    onJumpNextIncomplete: () -> Unit,
    onMarkDone: (Int) -> Unit,
    onReopen: (Int) -> Unit,
    onTogglePin: (Int) -> Unit,
    onSetDailyGoal: (Int) -> Unit,
    onSetSessionStatus: (Int, SessionStatus, String) -> Unit,
    onSetModuleStatus: (String, ModuleTopicStatus, String) -> Unit,
    onSetModuleColor: (String, String) -> Unit,
    onQuickScheduleDay: (Int, String, String) -> Unit,
    onUnscheduleDay: (Int) -> Unit,
    onSelectTimerDuration: (Int, Int) -> Unit,
    onToggleTimer: (Int) -> Unit,
    onResetTimer: (Int) -> Unit,
    onUpdateProject: (String, ProjectStatus, String, String) -> Unit,
    onAddProjectLog: (String, String) -> Unit,
    onToggleProjectMilestone: (String, String) -> Unit,
    onPickQuickDrill: () -> QuestionItem?,
    onEnsureQuestionsLoaded: () -> Unit
) {
    var selectedTab by rememberSaveable(initialSubTab) { mutableIntStateOf(initialSubTab) }
    val todayIso = remember { DateUtils.todayIso() }
    val totalSessions = uiState.curriculum.sessions.size.coerceAtLeast(1)
    val doneCount = uiState.completedCount()

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            EditorialHeader(
                eyebrow = "BYTEWISE",
                title = "Study Workspace",
                subtitle = "$doneCount of $totalSessions sessions · ${uiState.velocity.streakDays}d streak",
                actions = {
                    CompactIconPillButton(
                        icon = Icons.Default.Style,
                        contentDescription = "Open flashcards",
                        onClick = onOpenFlashcards,
                        tint = PrecisionAccents.Violet,
                        modifier = Modifier.testTag("home_flashcards_btn")
                    )
                    CompactIconPillButton(
                        icon = Icons.Default.Search,
                        contentDescription = "Search curriculum",
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("home_search_btn")
                    )
                    CompactIconPillButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Open settings",
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_btn")
                    )
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            RecessedSegmentedControl(
                options = listOf("Roadmap", "Modules", "Projects"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.testTag("home_segment_control")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (selectedTab) {
            0 -> RoadmapHomeTab(
                uiState = uiState,
                todayIso = todayIso,
                onBrowseDay = onBrowseDay,
                onSetCurrentSessionDay = onSetCurrentSessionDay,
                onReturnToCurrentSession = onReturnToCurrentSession,
                onJumpNextIncomplete = onJumpNextIncomplete,
                onOpenSessionDetail = onOpenSessionDetail,
                onOpenModuleDetail = onOpenModuleDetail,
                onOpenTopicDetail = onOpenTopicDetail,
                onOpenFlashcards = onOpenFlashcards,
                onMarkDone = onMarkDone,
                onReopen = onReopen,
                onTogglePin = onTogglePin,
                onSetDailyGoal = onSetDailyGoal,
                onSetSessionStatus = onSetSessionStatus,
                onQuickScheduleDay = onQuickScheduleDay,
                onUnscheduleDay = onUnscheduleDay,
                onSelectTimerDuration = onSelectTimerDuration,
                onToggleTimer = onToggleTimer,
                onResetTimer = onResetTimer,
                onPickQuickDrill = onPickQuickDrill,
                onEnsureQuestionsLoaded = onEnsureQuestionsLoaded
            )
            1 -> ModulesHomeTab(
                uiState = uiState,
                onOpenModuleDetail = onOpenModuleDetail,
                onOpenModulePlanner = onOpenModulePlanner,
                onOpenSessionDetail = onOpenSessionDetail,
                onBrowseDay = onBrowseDay,
                onMarkDone = onMarkDone,
                onSetModuleStatus = onSetModuleStatus,
                onSetModuleColor = onSetModuleColor
            )
            2 -> ProjectsHomeTab(
                uiState = uiState,
                onUpdateProject = onUpdateProject,
                onAddProjectLog = onAddProjectLog,
                onToggleProjectMilestone = onToggleProjectMilestone
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoadmapHomeTab(
    uiState: BytewiseUiState,
    todayIso: String,
    onBrowseDay: (Int) -> Unit,
    onSetCurrentSessionDay: (Int) -> Unit,
    onReturnToCurrentSession: () -> Unit,
    onJumpNextIncomplete: () -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onOpenModuleDetail: (String) -> Unit,
    onOpenTopicDetail: (String) -> Unit,
    onOpenFlashcards: () -> Unit,
    onMarkDone: (Int) -> Unit,
    onReopen: (Int) -> Unit,
    onTogglePin: (Int) -> Unit,
    onSetDailyGoal: (Int) -> Unit,
    onSetSessionStatus: (Int, SessionStatus, String) -> Unit,
    onQuickScheduleDay: (Int, String, String) -> Unit,
    onUnscheduleDay: (Int) -> Unit,
    onSelectTimerDuration: (Int, Int) -> Unit,
    onToggleTimer: (Int) -> Unit,
    onResetTimer: (Int) -> Unit,
    onPickQuickDrill: () -> QuestionItem?,
    onEnsureQuestionsLoaded: () -> Unit
) {
    val sessions = uiState.curriculum.sessions
    val totalDays = sessions.size.coerceAtLeast(1)
    val browsingDay = uiState.browsingDay.coerceIn(1, totalDays)
    val currentSessionDay = uiState.currentSessionDay.coerceIn(1, totalDays)
    val isBrowsingElsewhere = browsingDay != currentSessionDay
    val reducedMotion = LocalReducedMotion.current

    val currentActiveMod = remember(
        uiState.curriculum,
        uiState.currentSessionDay,
        uiState.moduleStates,
        uiState.completions
    ) { uiState.currentActiveModule() }
    val nextEligibleMod = remember(
        uiState.curriculum,
        uiState.currentSessionDay,
        uiState.moduleStates,
        uiState.completions
    ) { uiState.nextEligibleModule() }

    var showTimer by rememberSaveable { mutableStateOf(false) }
    var holdDialogDay by remember { mutableStateOf<Int?>(null) }
    var planDialogDay by remember { mutableStateOf<Int?>(null) }
    var drillQuestion by remember { mutableStateOf<QuestionItem?>(null) }
    var revealDrillAnswer by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(
        initialPage = (browsingDay - 1).coerceIn(0, (sessions.size - 1).coerceAtLeast(0)),
        pageCount = { sessions.size }
    )

    // Sync user swipe -> ephemeral browsingDay ONLY (never persists or mutates progress!)
    LaunchedEffect(pagerState.settledPage) {
        val swipedDay = pagerState.settledPage + 1
        if (sessions.isNotEmpty() && swipedDay != uiState.browsingDay) {
            onBrowseDay(swipedDay)
        }
    }

    // Sync programmatic jump -> Pager
    LaunchedEffect(browsingDay, sessions.size) {
        if (sessions.isEmpty()) return@LaunchedEffect
        val target = (browsingDay - 1).coerceIn(0, sessions.lastIndex)
        if (pagerState.currentPage != target) {
            if (reducedMotion || abs(pagerState.currentPage - target) > 6) {
                pagerState.scrollToPage(target)
            } else {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    val todayPlanned = remember(uiState.modulePlans, uiState.completions, uiState.lumaMeta, todayIso) {
        uiState.plannedForDate(todayIso)
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Daily Study Goal Capsule + Flashcards Launcher
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                DailyGoalCapsuleCard(
                    todayDone = uiState.todayCompletedCount,
                    goalTarget = uiState.dailyGoalTarget,
                    streakDays = uiState.velocity.streakDays,
                    onCycleGoal = {
                        val choices = listOf(1, 2, 3, 5)
                        val idx = choices.indexOf(uiState.dailyGoalTarget)
                        val next = choices[(idx + 1) % choices.size]
                        onSetDailyGoal(next)
                    },
                    onOpenFlashcards = onOpenFlashcards
                )
            }
        }

        // 2. Synced Current Active Module Strip (always skips held/skipped/completed modules)
        if (currentActiveMod != null) {
            item {
                val (mDone, mTotal, mProg) = uiState.moduleProgress(currentActiveMod.id)
                val modVisual = rememberModuleVisual(currentActiveMod.id, uiState.curriculum)
                val mono = LocalMonoFontFamily.current
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    TintedArchitecturalCard(
                        visual = modVisual,
                        onClick = { onOpenModuleDetail(currentActiveMod.id) },
                        contentPadding = PaddingValues(13.dp),
                        modifier = Modifier.testTag("home_current_module_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                CategoryIconBadge(
                                    icon = modVisual.icon,
                                    accent = modVisual.accent,
                                    contentDescription = "${currentActiveMod.name} icon",
                                    size = 34.dp,
                                    iconSize = 17.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "CURRENT MODULE",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = modVisual.accent
                                    )
                                    Text(
                                        text = currentActiveMod.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (nextEligibleMod != null) {
                                        Text(
                                            text = "Next up: ${nextEligibleMod.name}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$mDone/$mTotal",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = mono,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = modVisual.accent
                            )
                        }
                        Spacer(modifier = Modifier.height(7.dp))
                        ThinProgressBar(progress = mProg, color = modVisual.accent, height = 4.dp)

                        if (isBrowsingElsewhere) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TonalButton(
                                    text = "Back to Current",
                                    icon = Icons.Default.MyLocation,
                                    accentColor = modVisual.accent,
                                    onClick = onReturnToCurrentSession,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_back_to_current_btn")
                                )
                                SecondaryOutlinedButton(
                                    text = "Set Viewed Current",
                                    onClick = { onSetCurrentSessionDay(browsingDay) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_set_current_btn")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Pinned Sessions Horizontal Shelf
        if (uiState.pinnedDays.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        SectionHeader(title = "Pinned Sessions (${uiState.pinnedDays.size})")
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(uiState.pinnedDays, key = { "pin_$it" }) { pinnedDay ->
                            val s = uiState.curriculum.session(pinnedDay) ?: return@items
                            val visual = rememberModuleVisual(s.moduleId, uiState.curriculum)
                            val done = uiState.isDayCompleted(pinnedDay)
                            Surface(
                                modifier = Modifier
                                    .width(188.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onBrowseDay(pinnedDay) }
                                    .testTag("pinned_card_$pinnedDay"),
                                shape = RoundedCornerShape(16.dp),
                                color = visual.cardSurface,
                                border = BorderStroke(
                                    if (pinnedDay == browsingDay) 1.3.dp else 0.85.dp,
                                    if (pinnedDay == browsingDay) visual.accent else visual.cardBorder
                                )
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            CategoryIconBadge(
                                                icon = visual.icon,
                                                accent = visual.accent,
                                                size = 24.dp,
                                                iconSize = 13.dp,
                                                cornerRadius = 7.dp
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = s.moduleName,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = visual.accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.Bookmark,
                                            contentDescription = "Unpin session",
                                            tint = visual.accent,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onTogglePin(pinnedDay) }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = TitleShortener.shorten(s.title, 44),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (done) "Completed" else s.topicName.ifBlank { s.phase },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (done) PrecisionAccents.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Swipeable Session Card Deck (HorizontalPager — browsing only, never auto-mutates progress)
        if (sessions.isNotEmpty()) {
            item {
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    pageSpacing = 10.dp,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_session_pager")
                ) { page ->
                    val session = sessions[page]
                    val pageOffset = abs(pagerState.getOffsetDistanceInPages(page)).coerceIn(0f, 1f)
                    val cardModifier = if (reducedMotion) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val s = lerp(1f, 0.955f, pageOffset)
                                scaleX = s
                                scaleY = s
                                alpha = lerp(1f, 0.78f, pageOffset)
                            }
                    }

                    SwipeableSessionHeroCard(
                        session = session,
                        totalSessions = totalDays,
                        uiState = uiState,
                        isCurrentPage = page == pagerState.currentPage,
                        isGenuineCurrentSession = session.day == currentSessionDay,
                        showTimer = showTimer && session.day == browsingDay,
                        modifier = cardModifier,
                        onToggleTimerVisibility = { showTimer = !showTimer },
                        onOpenDetail = { onOpenSessionDetail(session.day) },
                        onOpenModule = { onOpenModuleDetail(session.moduleId) },
                        onOpenTopic = { onOpenTopicDetail(session.topicId) },
                        onMarkDone = { onMarkDone(session.day) },
                        onReopen = { onReopen(session.day) },
                        onTogglePin = { onTogglePin(session.day) },
                        onHoldClick = { holdDialogDay = session.day },
                        onResumeClick = { onSetSessionStatus(session.day, SessionStatus.IN_PROGRESS, "") },
                        onSkipToggle = {
                            val st = uiState.effectiveSessionStatus(session.day)
                            if (st == SessionStatus.SKIPPED) {
                                onSetSessionStatus(session.day, SessionStatus.NOT_STARTED, "")
                            } else {
                                onSetSessionStatus(session.day, SessionStatus.SKIPPED, "")
                            }
                        },
                        onPlanClick = { planDialogDay = session.day },
                        onSelectTimerDuration = { min -> onSelectTimerDuration(min, session.day) },
                        onToggleTimer = { onToggleTimer(session.day) },
                        onResetTimer = { onResetTimer(session.day) },
                        onPrev = { if (session.day > 1) onBrowseDay(session.day - 1) },
                        onNextUp = onJumpNextIncomplete,
                        onNext = { if (session.day < totalDays) onBrowseDay(session.day + 1) }
                    )
                }
            }
        }

        // 5. Today's Scheduled Banner
        if (todayPlanned.isNotEmpty()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                        SectionHeader(
                            title = "Planned for Today (${todayPlanned.count { it.isCompleted }}/${todayPlanned.size})"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        todayPlanned.forEach { item ->
                            val modVisual = rememberModuleVisual(item.moduleId, uiState.curriculum)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onBrowseDay(item.day) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryIconBadge(
                                        icon = modVisual.icon,
                                        accent = if (item.isCompleted) PrecisionAccents.Emerald else modVisual.accent,
                                        size = 34.dp,
                                        iconSize = 17.dp,
                                        cornerRadius = 10.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = TitleShortener.shorten(item.session?.title ?: "Session", 48),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = buildString {
                                            if (!item.lumaSlot.isNullOrBlank()) append("Luma ${item.lumaSlot} · ")
                                            append(item.moduleName)
                                        }
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (!item.isCompleted) {
                                    TonalButton(
                                        text = "Done",
                                        onClick = { onMarkDone(item.day) },
                                        accentColor = PrecisionAccents.Emerald
                                    )
                                } else {
                                    PillBadge(text = "Done", color = PrecisionAccents.Emerald)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Spaced-Repetition Revision Radar
        if (uiState.revisionDue.isNotEmpty()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    ArchitecturalCard(
                        borderColor = PrecisionAccents.WarmOrange.copy(alpha = 0.40f),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        SectionHeader(title = "Revision Radar (${uiState.revisionDue.size})")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Spaced intervals (+3, +7, +21, +45d) and low-confidence sessions due for a quick refresh.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        uiState.revisionDue.take(3).forEach { rev ->
                            val modVisual = rememberModuleVisual(rev.session.moduleId, uiState.curriculum)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenSessionDetail(rev.day) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryIconBadge(
                                        icon = modVisual.icon,
                                        accent = modVisual.accent,
                                        size = 32.dp,
                                        iconSize = 16.dp,
                                        cornerRadius = 9.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = TitleShortener.shorten(rev.session.title, 48),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${rev.session.moduleName} · ${rev.reason}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrecisionAccents.WarmOrange,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                PillBadge(text = "Review", color = PrecisionAccents.WarmOrange)
                            }
                        }
                    }
                }
            }
        }

        // 7. Surprise Me Quick Recall Drill Card
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ArchitecturalCard(
                    borderColor = PrecisionAccents.Violet.copy(alpha = 0.35f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CategoryIconBadge(
                                icon = Icons.Default.AutoAwesome,
                                accent = PrecisionAccents.Violet,
                                size = 34.dp,
                                iconSize = 17.dp,
                                cornerRadius = 10.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Quick Recall Drill", style = MaterialTheme.typography.titleMedium)
                        }
                        TonalButton(
                            text = if (drillQuestion == null) "Surprise Me" else "Another",
                            onClick = {
                                onEnsureQuestionsLoaded()
                                revealDrillAnswer = false
                                drillQuestion = onPickQuickDrill()
                            },
                            accentColor = PrecisionAccents.Violet
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (drillQuestion == null) {
                        Text(
                            text = "Pull a targeted 1-minute practice question from your current topic or launch the 3D Flashcards deck.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val q = drillQuestion!!
                        PillBadge(text = "${q.topicName.ifBlank { q.moduleName }} · ${q.difficulty}", color = PrecisionAccents.Violet)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = q.prompt,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (revealDrillAnswer) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = q.answer.ifBlank { q.hint.ifBlank { "Explain out loud in 3 bullet points and verify in notes." } },
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else {
                            SecondaryOutlinedButton(
                                text = "Reveal Answer",
                                onClick = { revealDrillAnswer = true }
                            )
                        }
                    }
                }
            }
        }
    }

    holdDialogDay?.let { targetDay ->
        val sTitle = uiState.curriculum.session(targetDay)?.title ?: "Session"
        HoldReasonDialog(
            title = "Put On Hold · ${TitleShortener.shorten(sTitle, 28)}",
            initialReason = uiState.sessionStates[targetDay]?.holdReason.orEmpty(),
            onDismiss = { holdDialogDay = null },
            onConfirm = { reason ->
                holdDialogDay = null
                onSetSessionStatus(targetDay, SessionStatus.ON_HOLD, reason)
            }
        )
    }

    planDialogDay?.let { targetDay ->
        val plannedDate = uiState.plannedDateForDay(targetDay)
        QuickScheduleDateDialog(
            day = targetDay,
            currentDate = plannedDate,
            onDismiss = { planDialogDay = null },
            onConfirm = { date, focus ->
                planDialogDay = null
                onQuickScheduleDay(targetDay, date, focus)
            },
            onClear = if (plannedDate != null) {
                {
                    planDialogDay = null
                    onUnscheduleDay(targetDay)
                }
            } else null
        )
    }
}

@Composable
private fun DailyGoalCapsuleCard(
    todayDone: Int,
    goalTarget: Int,
    streakDays: Int,
    onCycleGoal: () -> Unit,
    onOpenFlashcards: () -> Unit
) {
    val mono = LocalMonoFontFamily.current
    val met = todayDone >= goalTarget
    val accent = if (met) PrecisionAccents.Emerald else MaterialTheme.colorScheme.primary
    val prog = (todayDone.toFloat() / goalTarget.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    ArchitecturalCard(
        borderColor = accent.copy(alpha = if (met) 0.45f else 0.25f),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.testTag("daily_goal_capsule")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onCycleGoal)
                    .padding(vertical = 2.dp)
            ) {
                CategoryIconBadge(
                    icon = Icons.Default.LocalFireDepartment,
                    accent = if (met) PrecisionAccents.Emerald else PrecisionAccents.WarmOrange,
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Today $todayDone / $goalTarget",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = mono,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (met) {
                            PillBadge(text = "Goal Met", color = PrecisionAccents.Emerald)
                        }
                    }
                    Text(
                        text = "${streakDays}d streak · Tap to adjust goal",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            TonalButton(
                text = "Flashcards",
                icon = Icons.Default.Style,
                onClick = onOpenFlashcards,
                accentColor = PrecisionAccents.Violet,
                modifier = Modifier.testTag("capsule_flashcards_btn")
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        ThinProgressBar(progress = prog, color = accent, height = 4.dp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeableSessionHeroCard(
    session: SessionItem,
    totalSessions: Int,
    uiState: BytewiseUiState,
    isCurrentPage: Boolean,
    isGenuineCurrentSession: Boolean,
    showTimer: Boolean,
    modifier: Modifier = Modifier,
    onToggleTimerVisibility: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenModule: () -> Unit,
    onOpenTopic: () -> Unit,
    onMarkDone: () -> Unit,
    onReopen: () -> Unit,
    onTogglePin: () -> Unit,
    onHoldClick: () -> Unit,
    onResumeClick: () -> Unit,
    onSkipToggle: () -> Unit,
    onPlanClick: () -> Unit,
    onSelectTimerDuration: (Int) -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onPrev: () -> Unit,
    onNextUp: () -> Unit,
    onNext: () -> Unit
) {
    val status = uiState.effectiveSessionStatus(session.day)
    val stateRec = uiState.sessionStates[session.day]
    val pinned = uiState.isDayPinned(session.day)
    val plannedDate = uiState.plannedDateForDay(session.day)
    val lumaMeta = uiState.lumaMeta[session.day]
    val (modDone, modTotal, modProg) = uiState.moduleProgress(session.moduleId)
    val visual = rememberModuleVisual(session.moduleId, uiState.curriculum)
    val mono = LocalMonoFontFamily.current

    var expandTitle by remember(session.day) { mutableStateOf(false) }

    TintedArchitecturalCard(
        visual = visual,
        modifier = modifier.then(if (isCurrentPage) Modifier.testTag("hero_session_card") else Modifier)
    ) {
        // Module Icon Emblem + Module & Topic + Pin + Status Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                InteractiveHeroEmblem(
                    icon = visual.icon,
                    contentDescription = "${session.moduleName} icon",
                    accentColor = visual.accent,
                    onTap = onOpenModule
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.moduleName,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = visual.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onOpenModule)
                    )
                    Text(
                        text = session.topicName.ifBlank { session.phase },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onOpenTopic)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onTogglePin)
                        .testTag("hero_pin_btn_${session.day}"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (pinned) visual.accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    border = BorderStroke(
                        0.75.dp,
                        if (pinned) visual.accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (pinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = if (pinned) "Unpin session" else "Pin session",
                            tint = if (pinned) visual.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                StatusBadgeForSession(status)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Session Title (tap to expand / compact)
        val displayTitle = if (expandTitle) session.title else TitleShortener.shorten(session.title, 72)
        Text(
            text = displayTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expandTitle = !expandTitle }
                .padding(vertical = 2.dp)
        )
        if (TitleShortener.isTruncated(session.title, 72)) {
            Text(
                text = if (expandTitle) "Tap title to compact" else "Tap title to read full",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Semantic Category Pills
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isGenuineCurrentSession) {
                PillBadge(text = "Current", color = PrecisionAccents.Emerald)
            }
            if (session.phase.isNotBlank()) {
                PillBadge(text = session.phase, color = visual.accent)
            }
            if (session.estimatedTime.isNotBlank()) {
                PillBadge(text = session.estimatedTime, color = PrecisionAccents.SkyBlue, icon = Icons.Default.Schedule)
            }
            if (plannedDate != null) {
                PillBadge(
                    text = DateUtils.formatHumanDate(plannedDate),
                    color = PrecisionAccents.Violet,
                    icon = Icons.Default.CalendarMonth
                )
            }
            if (lumaMeta?.isMissed == true && status != SessionStatus.COMPLETED) {
                PillBadge(text = "Missed · Reschedule", color = PrecisionAccents.Coral)
            }
        }

        if (session.task.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = session.task,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (status == SessionStatus.ON_HOLD && !stateRec?.holdReason.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            PillBadge(
                text = "On Hold: ${stateRec?.holdReason}",
                color = PrecisionAccents.WarmOrange
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Module progress",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$modDone / $modTotal",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                color = visual.accent
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        ThinProgressBar(progress = modProg, color = visual.accent)

        ArchitecturalDivider(verticalPadding = 12.dp)

        // Primary Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (status == SessionStatus.COMPLETED) {
                SecondaryOutlinedButton(
                    text = "Undo Done",
                    icon = Icons.Default.Refresh,
                    onClick = onReopen,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_undo_btn")
                )
            } else {
                PrimaryButton(
                    text = "Mark Done",
                    icon = Icons.Default.Check,
                    onClick = onMarkDone,
                    containerColor = visual.accent,
                    contentColor = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_done_btn")
                )
            }
            TonalButton(
                text = "Details",
                icon = Icons.Default.Info,
                onClick = onOpenDetail,
                accentColor = visual.accent,
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_details_btn")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Quick Utility Strip: Hold / Skip / Plan Date / Focus Timer
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MiniActionChip(
                label = if (status == SessionStatus.ON_HOLD) "Resume" else "Hold",
                icon = if (status == SessionStatus.ON_HOLD) Icons.Default.PlayArrow else Icons.Default.PauseCircle,
                onClick = { if (status == SessionStatus.ON_HOLD) onResumeClick() else onHoldClick() },
                testTag = "home_hold_chip"
            )
            MiniActionChip(
                label = if (status == SessionStatus.SKIPPED) "Unskip" else "Skip",
                icon = Icons.Default.FastForward,
                onClick = onSkipToggle,
                testTag = "home_skip_chip"
            )
            MiniActionChip(
                label = if (plannedDate != null) "Reschedule" else "Plan Date",
                icon = Icons.Default.CalendarMonth,
                onClick = onPlanClick,
                testTag = "home_plan_chip"
            )
            MiniActionChip(
                label = if (uiState.focusTimer.isRunning) DateUtils.formatTimerSeconds(uiState.focusTimer.remainingSeconds) else "Focus Timer",
                icon = Icons.Default.Schedule,
                active = showTimer || uiState.focusTimer.isRunning,
                onClick = onToggleTimerVisibility,
                testTag = "home_timer_chip"
            )
        }

        AnimatedVisibility(visible = showTimer) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                FocusTimerCard(
                    day = session.day,
                    uiState = uiState,
                    onSelectDuration = onSelectTimerDuration,
                    onToggle = onToggleTimer,
                    onReset = onResetTimer
                )
            }
        }

        ArchitecturalDivider(verticalPadding = 12.dp)

        // Stepper Controls + Swipe hint
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SecondaryOutlinedButton(
                text = "Prev",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                enabled = session.day > 1,
                onClick = onPrev
            )
            TonalButton(
                text = "Next Up",
                icon = Icons.Default.SkipNext,
                onClick = onNextUp,
                accentColor = MaterialTheme.colorScheme.secondary
            )
            SecondaryOutlinedButton(
                text = "Next",
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                enabled = session.day < totalSessions,
                onClick = onNext
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Swipe,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "Swipe to browse · ${session.day} / $totalSessions",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
internal fun MiniActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    active: Boolean = false,
    testTag: String? = null
) {
    val shape = RoundedCornerShape(11.dp)
    Surface(
        modifier = Modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        border = BorderStroke(
            0.75.dp,
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
