package io.github.impostor343.cseroadmap.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import io.github.impostor343.cseroadmap.data.ModuleItem
import io.github.impostor343.cseroadmap.data.ModuleTopicStatus
import io.github.impostor343.cseroadmap.data.ProjectItem
import io.github.impostor343.cseroadmap.data.ProjectStatus
import io.github.impostor343.cseroadmap.data.SessionItem
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.data.TitleShortener
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalDivider
import io.github.impostor343.cseroadmap.ui.components.BytewiseIconsAndColors
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CategoryVisual
import io.github.impostor343.cseroadmap.ui.components.EmptyStateCard
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.RecessedSegmentedControl
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.SectionHeader
import io.github.impostor343.cseroadmap.ui.components.StatusDot
import io.github.impostor343.cseroadmap.ui.components.ThinProgressBar
import io.github.impostor343.cseroadmap.ui.components.TintedArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.components.rememberModuleVisual
import io.github.impostor343.cseroadmap.ui.components.rememberProjectVisual
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.LocalReducedMotion
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun ModulesHomeTab(
    uiState: BytewiseUiState,
    onOpenModuleDetail: (String) -> Unit,
    onOpenModulePlanner: (String) -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onSelectDay: (Int) -> Unit,
    onMarkDone: (Int) -> Unit,
    onSetModuleStatus: (String, ModuleTopicStatus, String) -> Unit
) {
    var filterIdx by rememberSaveable { mutableIntStateOf(0) } // 0 Active, 1 On Hold, 2 Skipped, 3 All
    var deckMode by rememberSaveable { mutableStateOf(true) } // Swipeable Deck vs List
    var expandedId by remember { mutableStateOf<String?>(null) }
    var holdDialogModule by remember { mutableStateOf<ModuleItem?>(null) }
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()

    val filtered = remember(uiState.curriculum.modules, uiState.moduleStates, filterIdx) {
        uiState.curriculum.modules.filter { mod ->
            val st = uiState.moduleStates[mod.id]?.status ?: ModuleTopicStatus.NOT_STARTED
            when (filterIdx) {
                0 -> st != ModuleTopicStatus.ON_HOLD && st != ModuleTopicStatus.SKIPPED
                1 -> st == ModuleTopicStatus.ON_HOLD
                2 -> st == ModuleTopicStatus.SKIPPED
                else -> true
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Filter + Deck/List Mode Toggle
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecessedSegmentedControl(
                    options = listOf("Active", "On Hold", "Skipped", "All"),
                    selectedIndex = filterIdx,
                    onSelect = { filterIdx = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${filtered.size} modules · Swipe cards or scroll sessions",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DeckListModeToggle(
                        isDeck = deckMode,
                        onToggle = { deckMode = it },
                        testTag = "modules_view_mode_toggle"
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Default.ViewCarousel,
                        title = "No modules in this filter",
                        subtitle = "Switch filters above to explore all ${uiState.curriculum.modules.size} curriculum modules."
                    )
                }
            }
        } else if (deckMode) {
            // Swipeable Horizontal Module Card Deck
            item(key = "modules_deck_$filterIdx") {
                val pagerState = rememberPagerState(initialPage = 0, pageCount = { filtered.size })

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Quick horizontal jump strip of module badges
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(filtered, key = { _, m -> "mchip_${m.id}" }) { index, mod ->
                            val selected = index == pagerState.currentPage
                            val visual = rememberModuleVisual(mod.id, uiState.curriculum)
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(11.dp))
                                    .clickable {
                                        scope.launch {
                                            if (reducedMotion) pagerState.scrollToPage(index)
                                            else pagerState.animateScrollToPage(index)
                                        }
                                    },
                                shape = RoundedCornerShape(11.dp),
                                color = if (selected) visual.accent else visual.cardSurface,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (selected) visual.accent else visual.cardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = visual.icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else visual.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = mod.id,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        pageSpacing = 10.dp,
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("modules_deck_pager")
                    ) { page ->
                        val mod = filtered[page]
                        val offset = abs(pagerState.getOffsetDistanceInPages(page)).coerceIn(0f, 1f)
                        val cardModifier = if (reducedMotion) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val s = lerp(1f, 0.955f, offset)
                                    scaleX = s
                                    scaleY = s
                                    alpha = lerp(1f, 0.80f, offset)
                                }
                        }
                        ModuleRichCard(
                            mod = mod,
                            uiState = uiState,
                            expanded = true,
                            isDeckCard = true,
                            deckIndexText = "${page + 1} / ${filtered.size}",
                            modifier = cardModifier,
                            onToggleExpand = {},
                            onOpenModuleDetail = { onOpenModuleDetail(mod.id) },
                            onOpenModulePlanner = { onOpenModulePlanner(mod.id) },
                            onOpenSessionDetail = onOpenSessionDetail,
                            onSelectDay = onSelectDay,
                            onMarkDone = onMarkDone,
                            onHoldModule = { holdDialogModule = mod },
                            onSetModuleStatus = { st, r -> onSetModuleStatus(mod.id, st, r) }
                        )
                    }
                }
            }
        } else {
            // Vertical List Mode (still with horizontally scrollable rich session cards inside every module!)
            items(filtered, key = { it.id }) { mod ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    ModuleRichCard(
                        mod = mod,
                        uiState = uiState,
                        expanded = expandedId == mod.id,
                        isDeckCard = false,
                        deckIndexText = null,
                        onToggleExpand = { expandedId = if (expandedId == mod.id) null else mod.id },
                        onOpenModuleDetail = { onOpenModuleDetail(mod.id) },
                        onOpenModulePlanner = { onOpenModulePlanner(mod.id) },
                        onOpenSessionDetail = onOpenSessionDetail,
                        onSelectDay = onSelectDay,
                        onMarkDone = onMarkDone,
                        onHoldModule = { holdDialogModule = mod },
                        onSetModuleStatus = { st, r -> onSetModuleStatus(mod.id, st, r) }
                    )
                }
            }
        }
    }

    holdDialogModule?.let { mod ->
        HoldReasonDialog(
            title = "Put ${mod.name} On Hold",
            initialReason = uiState.moduleStates[mod.id]?.holdReason.orEmpty(),
            onDismiss = { holdDialogModule = null },
            onConfirm = { reason ->
                holdDialogModule = null
                onSetModuleStatus(mod.id, ModuleTopicStatus.ON_HOLD, reason)
            }
        )
    }
}

@Composable
private fun ModuleRichCard(
    mod: ModuleItem,
    uiState: BytewiseUiState,
    expanded: Boolean,
    isDeckCard: Boolean,
    deckIndexText: String?,
    modifier: Modifier = Modifier,
    onToggleExpand: () -> Unit,
    onOpenModuleDetail: () -> Unit,
    onOpenModulePlanner: () -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onSelectDay: (Int) -> Unit,
    onMarkDone: (Int) -> Unit,
    onHoldModule: () -> Unit,
    onSetModuleStatus: (ModuleTopicStatus, String) -> Unit
) {
    val (done, total, prog) = uiState.moduleProgress(mod.id)
    val mState = uiState.moduleStates[mod.id]
    val mStatus = mState?.status ?: ModuleTopicStatus.NOT_STARTED
    val hasPlan = uiState.modulePlans.containsKey(mod.id)
    val modSessions = uiState.curriculum.sessionsByModule[mod.id].orEmpty()
    val visual = rememberModuleVisual(mod.id, uiState.curriculum)
    val mono = LocalMonoFontFamily.current

    TintedArchitecturalCard(
        visual = visual,
        onClick = if (isDeckCard) null else onToggleExpand,
        contentPadding = PaddingValues(15.dp),
        modifier = modifier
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
                    icon = visual.icon,
                    accent = visual.accent,
                    contentDescription = "${mod.name} icon",
                    size = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 13.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${mod.id} · ${mod.phase}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                        color = visual.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = mod.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (mStatus == ModuleTopicStatus.ON_HOLD) {
                    PillBadge(text = "On Hold", color = PrecisionAccents.WarmOrange)
                } else if (mStatus == ModuleTopicStatus.SKIPPED) {
                    PillBadge(text = "Skipped", color = PrecisionAccents.NeutralGrey)
                } else if (hasPlan) {
                    PillBadge(text = "Planned", color = PrecisionAccents.Violet)
                } else if (deckIndexText != null) {
                    PillBadge(text = deckIndexText, color = visual.accent)
                }
                if (!isDeckCard) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Expand module",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (mod.overview.isNotBlank() && (isDeckCard || expanded)) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = mod.overview,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Days ${mod.startDay}–${mod.endDay} · ${modSessions.size} sessions",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$done / $total done",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                color = visual.accent
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        ThinProgressBar(
            progress = prog,
            color = if (mStatus == ModuleTopicStatus.ON_HOLD) PrecisionAccents.WarmOrange else visual.accent
        )

        if (mStatus == ModuleTopicStatus.ON_HOLD && !mState?.holdReason.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Hold note: ${mState?.holdReason}",
                style = MaterialTheme.typography.labelSmall,
                color = PrecisionAccents.WarmOrange
            )
        }

        // Always show horizontally scrollable session mini-cards inside Deck cards or Expanded list cards
        AnimatedVisibility(visible = isDeckCard || expanded) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                Text(
                    text = "SESSIONS — SCROLL HORIZONTALLY",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = visual.accent
                )
                Spacer(modifier = Modifier.height(7.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("module_sessions_row_${mod.id}")
                ) {
                    items(modSessions, key = { it.day }) { s ->
                        HorizontalSessionMiniCard(
                            session = s,
                            uiState = uiState,
                            visual = visual,
                            onOpen = {
                                onSelectDay(s.day)
                                onOpenSessionDetail(s.day)
                            },
                            onQuickDone = { onMarkDone(s.day) }
                        )
                    }
                }

                ArchitecturalDivider(verticalPadding = 12.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TonalButton(
                        text = if (hasPlan) "Edit Plan" else "Plan Dates",
                        icon = Icons.Default.CalendarMonth,
                        onClick = onOpenModulePlanner,
                        accentColor = visual.accent,
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryOutlinedButton(
                        text = "Topics",
                        onClick = onOpenModuleDetail,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (mStatus == ModuleTopicStatus.ON_HOLD) {
                        SecondaryOutlinedButton(
                            text = "Resume",
                            icon = Icons.Default.PlayArrow,
                            onClick = { onSetModuleStatus(ModuleTopicStatus.IN_PROGRESS, "") },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        SecondaryOutlinedButton(
                            text = "Hold",
                            icon = Icons.Default.PauseCircle,
                            onClick = onHoldModule,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (mStatus == ModuleTopicStatus.SKIPPED) {
                        SecondaryOutlinedButton(
                            text = "Unskip",
                            icon = Icons.Default.Refresh,
                            onClick = { onSetModuleStatus(ModuleTopicStatus.NOT_STARTED, "") },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        SecondaryOutlinedButton(
                            text = "Skip",
                            icon = Icons.Default.FastForward,
                            onClick = { onSetModuleStatus(ModuleTopicStatus.SKIPPED, "") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HorizontalSessionMiniCard(
    session: SessionItem,
    uiState: BytewiseUiState,
    visual: CategoryVisual,
    onOpen: () -> Unit,
    onQuickDone: () -> Unit
) {
    val st = uiState.effectiveSessionStatus(session.day)
    val done = st == SessionStatus.COMPLETED
    val pinned = uiState.isDayPinned(session.day)
    val mono = LocalMonoFontFamily.current
    val statusColor = BytewiseIconsAndColors.statusAccent(st, visual.accent)

    Surface(
        modifier = Modifier
            .width(178.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(14.dp),
        color = if (done) PrecisionAccents.Emerald.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            0.8.dp,
            if (done) PrecisionAccents.Emerald.copy(alpha = 0.35f) else visual.cardBorder
        )
    ) {
        Column(modifier = Modifier.padding(11.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    StatusDot(color = statusColor, size = 7.dp)
                    Text(
                        text = "Day ${session.day}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = mono,
                            fontWeight = FontWeight.Bold
                        ),
                        color = statusColor
                    )
                    if (pinned) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = "Pinned",
                            tint = visual.accent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                if (!done) {
                    Surface(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .clickable(onClick = onQuickDone),
                        shape = RoundedCornerShape(7.dp),
                        color = PrecisionAccents.Emerald.copy(alpha = 0.13f),
                        border = BorderStroke(0.6.dp, PrecisionAccents.Emerald.copy(alpha = 0.35f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Mark Day ${session.day} done",
                                tint = PrecisionAccents.Emerald,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Completed",
                        tint = PrecisionAccents.Emerald,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = TitleShortener.shorten(session.title, 44),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = session.estimatedTime.ifBlank { session.topicName },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ProjectsHomeTab(
    uiState: BytewiseUiState,
    onUpdateProject: (String, ProjectStatus, String, String) -> Unit,
    onAddProjectLog: (String, String) -> Unit,
    onToggleProjectMilestone: (String, String) -> Unit
) {
    val allProjects = uiState.curriculum.projects
    val indexById = remember(allProjects) {
        allProjects.mapIndexed { idx, p -> p.id to idx }.toMap()
    }
    val tierNames = remember(allProjects) {
        listOf("All") + allProjects.map { it.tier.ifBlank { "Core" } }.distinct()
    }

    var selectedTier by rememberSaveable { mutableStateOf("All") }
    var deckMode by rememberSaveable { mutableStateOf(true) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var editingProject by remember { mutableStateOf<ProjectItem?>(null) }
    var logDialogProject by remember { mutableStateOf<ProjectItem?>(null) }
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()

    val filtered = remember(allProjects, selectedTier) {
        if (selectedTier == "All") allProjects
        else allProjects.filter { it.tier.ifBlank { "Core" } == selectedTier }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Tier Filter Strip + Deck/List Mode Toggle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(tierNames, key = { "tier_chip_$it" }) { tier ->
                        val active = tier == selectedTier
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .clickable { selectedTier = tier },
                            shape = RoundedCornerShape(11.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(
                                0.75.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                            )
                        ) {
                            Text(
                                text = tier,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${filtered.size} portfolio projects · Swipe or scroll versions",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DeckListModeToggle(
                        isDeck = deckMode,
                        onToggle = { deckMode = it },
                        testTag = "projects_view_mode_toggle"
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Default.Build,
                        title = "No projects in this tier",
                        subtitle = "Choose All to view all ${allProjects.size} portfolio builds."
                    )
                }
            }
        } else if (deckMode) {
            item(key = "projects_deck_$selectedTier") {
                val pagerState = rememberPagerState(initialPage = 0, pageCount = { filtered.size })

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Horizontal Project Icon Strip
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(filtered, key = { _, p -> "pchip_${p.id}" }) { idx, proj ->
                            val selected = idx == pagerState.currentPage
                            val visual = rememberProjectVisual(proj, indexById[proj.id] ?: idx)
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(11.dp))
                                    .clickable {
                                        scope.launch {
                                            if (reducedMotion) pagerState.scrollToPage(idx)
                                            else pagerState.animateScrollToPage(idx)
                                        }
                                    },
                                shape = RoundedCornerShape(11.dp),
                                color = if (selected) visual.accent else visual.cardSurface,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (selected) visual.accent else visual.cardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = visual.icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else visual.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = TitleShortener.shorten(proj.name, 16),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        pageSpacing = 10.dp,
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("projects_deck_pager")
                    ) { page ->
                        val proj = filtered[page]
                        val offset = abs(pagerState.getOffsetDistanceInPages(page)).coerceIn(0f, 1f)
                        val cardModifier = if (reducedMotion) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val s = lerp(1f, 0.955f, offset)
                                    scaleX = s
                                    scaleY = s
                                    alpha = lerp(1f, 0.80f, offset)
                                }
                        }
                        ProjectRichCard(
                            proj = proj,
                            globalIndex = indexById[proj.id] ?: page,
                            uiState = uiState,
                            expanded = true,
                            isDeckCard = true,
                            deckIndexText = "${page + 1} / ${filtered.size}",
                            modifier = cardModifier,
                            onToggleExpand = {},
                            onToggleMilestone = { vid -> onToggleProjectMilestone(proj.id, vid) },
                            onEditProject = { editingProject = proj },
                            onAddLog = { logDialogProject = proj }
                        )
                    }
                }
            }
        } else {
            val grouped = filtered.groupBy { it.tier.ifBlank { "Core" } }
            grouped.forEach { (tier, tierProjects) ->
                item(key = "tier_hdr_$tier") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        SectionHeader(title = "$tier Projects (${tierProjects.size})")
                    }
                }
                items(tierProjects, key = { it.id }) { proj ->
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        ProjectRichCard(
                            proj = proj,
                            globalIndex = indexById[proj.id] ?: 0,
                            uiState = uiState,
                            expanded = expandedId == proj.id,
                            isDeckCard = false,
                            deckIndexText = null,
                            onToggleExpand = { expandedId = if (expandedId == proj.id) null else proj.id },
                            onToggleMilestone = { vid -> onToggleProjectMilestone(proj.id, vid) },
                            onEditProject = { editingProject = proj },
                            onAddLog = { logDialogProject = proj }
                        )
                    }
                }
            }
        }
    }

    editingProject?.let { proj ->
        val cur = uiState.projectStates[proj.id]
        var status by remember(proj.id) { mutableStateOf(cur?.status ?: ProjectStatus.NOT_STARTED) }
        var repoUrl by remember(proj.id) { mutableStateOf(cur?.repoUrl.orEmpty()) }
        var notes by remember(proj.id) { mutableStateOf(cur?.notes.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingProject = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(proj.name, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProjectStatus.entries.forEach { st ->
                        val active = st == status
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { status = st },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = st.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = repoUrl,
                        onValueChange = { repoUrl = it },
                        label = { Text("GitHub / Repo URL") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Architecture / implementation notes") },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateProject(proj.id, status, repoUrl, notes)
                    editingProject = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingProject = null }) { Text("Cancel") }
            }
        )
    }

    logDialogProject?.let { proj ->
        var logText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { logDialogProject = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Dev Log · ${proj.name}", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = logText,
                    onValueChange = { logText = it },
                    label = { Text("What did you build or learn today?") },
                    minLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = logText.isNotBlank(),
                    onClick = {
                        onAddProjectLog(proj.id, logText)
                        logDialogProject = null
                    }
                ) { Text("Log") }
            },
            dismissButton = {
                TextButton(onClick = { logDialogProject = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProjectRichCard(
    proj: ProjectItem,
    globalIndex: Int,
    uiState: BytewiseUiState,
    expanded: Boolean,
    isDeckCard: Boolean,
    deckIndexText: String?,
    modifier: Modifier = Modifier,
    onToggleExpand: () -> Unit,
    onToggleMilestone: (String) -> Unit,
    onEditProject: () -> Unit,
    onAddLog: () -> Unit
) {
    val pState = uiState.projectStates[proj.id]
    val pStatus = pState?.status ?: ProjectStatus.NOT_STARTED
    val visual = rememberProjectVisual(proj, globalIndex)
    val doneVersions = proj.versions.count { v ->
        uiState.milestoneStates["${proj.id}::${v.id}"]?.completed == true
    }

    TintedArchitecturalCard(
        visual = visual,
        onClick = if (isDeckCard) null else onToggleExpand,
        contentPadding = PaddingValues(15.dp),
        modifier = modifier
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
                    icon = visual.icon,
                    accent = visual.accent,
                    contentDescription = "${proj.name} icon",
                    size = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 13.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = proj.tier.ifBlank { "Core" }.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = visual.accent
                    )
                    Text(
                        text = proj.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (proj.stack.isNotBlank()) {
                        Text(
                            text = proj.stack,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PillBadge(
                    text = pStatus.label,
                    color = when (pStatus) {
                        ProjectStatus.COMPLETED -> PrecisionAccents.Emerald
                        ProjectStatus.IN_PROGRESS -> PrecisionAccents.RoyalBlue
                        ProjectStatus.ON_HOLD -> PrecisionAccents.WarmOrange
                        ProjectStatus.NEEDS_REVISION -> PrecisionAccents.Coral
                        ProjectStatus.NOT_STARTED -> visual.accent
                    }
                )
                if (deckIndexText != null) {
                    Text(
                        text = deckIndexText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (proj.summary.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = proj.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded || isDeckCard) 6 else 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (proj.versions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Milestones",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$doneVersions / ${proj.versions.size}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = visual.accent
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            ThinProgressBar(
                progress = doneVersions.toFloat() / proj.versions.size.toFloat(),
                color = visual.accent
            )
        }

        AnimatedVisibility(visible = isDeckCard || expanded) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                if (proj.versions.isNotEmpty()) {
                    Text(
                        text = "VERSIONS — SCROLL HORIZONTALLY",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = visual.accent
                    )
                    Spacer(modifier = Modifier.height(7.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(proj.versions, key = { "${proj.id}_${it.id}" }) { ver ->
                            val done = uiState.milestoneStates["${proj.id}::${ver.id}"]?.completed == true
                            Surface(
                                modifier = Modifier
                                    .width(196.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onToggleMilestone(ver.id) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (done) PrecisionAccents.Emerald.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (done) PrecisionAccents.Emerald.copy(alpha = 0.40f) else visual.cardBorder
                                )
                            ) {
                                Column(modifier = Modifier.padding(11.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = ver.name,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (done) PrecisionAccents.Emerald else visual.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Toggle milestone",
                                            tint = if (done) PrecisionAccents.Emerald else MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    if (ver.day != null) {
                                        Text(
                                            text = "Target: Day ${ver.day}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (ver.summary.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = ver.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!pState?.devLog.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "RECENT DEV LOG",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    pState!!.devLog.take(3).forEach { entry ->
                        Text(
                            text = "${entry.date} — ${entry.text}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }

                ArchitecturalDivider(verticalPadding = 12.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TonalButton(
                        text = "Status & Notes",
                        icon = Icons.Default.Build,
                        onClick = onEditProject,
                        accentColor = visual.accent,
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryOutlinedButton(
                        text = "Add Dev Log",
                        icon = Icons.Default.History,
                        onClick = onAddLog,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isDeckCard) {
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
                            text = "Swipe left or right for more projects",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckListModeToggle(
    isDeck: Boolean,
    onToggle: (Boolean) -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier.testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    ) {
        Row(modifier = Modifier.padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggle(true) },
                shape = RoundedCornerShape(8.dp),
                color = if (isDeck) MaterialTheme.colorScheme.surface else Color.Transparent
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ViewCarousel,
                        contentDescription = "Swipeable deck view",
                        tint = if (isDeck) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Deck",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isDeck) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggle(false) },
                shape = RoundedCornerShape(8.dp),
                color = if (!isDeck) MaterialTheme.colorScheme.surface else Color.Transparent
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = "List view",
                        tint = if (!isDeck) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "List",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (!isDeck) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
