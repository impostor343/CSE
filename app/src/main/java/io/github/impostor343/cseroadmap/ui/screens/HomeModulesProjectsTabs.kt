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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import io.github.impostor343.cseroadmap.ui.components.ModuleColorPickerDialog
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
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents

/**
 * Modules Tab: Vertical scroll for modules, with always-ready horizontal scroll for sessions inside each module.
 * Supports canonical module states (Active / On Hold / Skipped / Completed / All) and custom per-module colours.
 */
@Composable
internal fun ModulesHomeTab(
    uiState: BytewiseUiState,
    onOpenModuleDetail: (String) -> Unit,
    onOpenModulePlanner: (String) -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onBrowseDay: (Int) -> Unit,
    onMarkDone: (Int) -> Unit,
    onSetModuleStatus: (String, ModuleTopicStatus, String) -> Unit,
    onSetModuleColor: (String, String) -> Unit
) {
    var filterIdx by rememberSaveable { mutableIntStateOf(0) } // 0 Active, 1 On Hold, 2 Skipped, 3 Done, 4 All
    var expandedId by remember { mutableStateOf<String?>(null) }
    var holdDialogModule by remember { mutableStateOf<ModuleItem?>(null) }
    var colorPickerModule by remember { mutableStateOf<ModuleItem?>(null) }

    val filtered = remember(uiState.curriculum.modules, uiState.moduleStates, uiState.completions, filterIdx) {
        uiState.curriculum.modules.filter { mod ->
            val st = uiState.effectiveModuleStatus(mod.id)
            when (filterIdx) {
                0 -> st != ModuleTopicStatus.ON_HOLD && st != ModuleTopicStatus.SKIPPED && st != ModuleTopicStatus.COMPLETED
                1 -> st == ModuleTopicStatus.ON_HOLD
                2 -> st == ModuleTopicStatus.SKIPPED
                3 -> st == ModuleTopicStatus.COMPLETED
                else -> true
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag("modules_vertical_list")
    ) {
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RecessedSegmentedControl(
                    options = listOf("Active", "Hold", "Skip", "Done", "All"),
                    selectedIndex = filterIdx,
                    onSelect = { filterIdx = it }
                )
                Text(
                    text = "${filtered.size} modules · Scroll vertically for modules, horizontally for sessions",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Default.Layers,
                        title = "No modules in this filter",
                        subtitle = "Switch filters above to explore all ${uiState.curriculum.modules.size} curriculum modules."
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { mod ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    ModuleVerticalRowCard(
                        mod = mod,
                        uiState = uiState,
                        expanded = expandedId == mod.id,
                        onToggleExpand = { expandedId = if (expandedId == mod.id) null else mod.id },
                        onOpenModuleDetail = { onOpenModuleDetail(mod.id) },
                        onOpenModulePlanner = { onOpenModulePlanner(mod.id) },
                        onOpenSessionDetail = onOpenSessionDetail,
                        onBrowseDay = onBrowseDay,
                        onMarkDone = onMarkDone,
                        onHoldModule = { holdDialogModule = mod },
                        onOpenColorPicker = { colorPickerModule = mod },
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

    colorPickerModule?.let { mod ->
        ModuleColorPickerDialog(
            moduleName = mod.name,
            selectedColorId = uiState.moduleStates[mod.id]?.customColor.orEmpty(),
            onSelectColor = { colorId -> onSetModuleColor(mod.id, colorId) },
            onDismiss = { colorPickerModule = null }
        )
    }
}

@Composable
private fun ModuleVerticalRowCard(
    mod: ModuleItem,
    uiState: BytewiseUiState,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenModuleDetail: () -> Unit,
    onOpenModulePlanner: () -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onBrowseDay: (Int) -> Unit,
    onMarkDone: (Int) -> Unit,
    onHoldModule: () -> Unit,
    onOpenColorPicker: () -> Unit,
    onSetModuleStatus: (ModuleTopicStatus, String) -> Unit
) {
    val (done, total, prog) = uiState.moduleProgress(mod.id)
    val mState = uiState.moduleStates[mod.id]
    val mStatus = uiState.effectiveModuleStatus(mod.id)
    val isCurrentActive = uiState.currentActiveModule()?.id == mod.id
    val hasPlan = uiState.modulePlans.containsKey(mod.id)
    val modSessions = uiState.curriculum.sessionsByModule[mod.id].orEmpty()
    val visual = rememberModuleVisual(mod.id, uiState.curriculum)
    val mono = LocalMonoFontFamily.current

    TintedArchitecturalCard(
        visual = visual,
        contentPadding = PaddingValues(14.dp)
    ) {
        // Clickable Header (toggles extra module controls)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleExpand),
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
                    size = 40.dp,
                    iconSize = 20.dp,
                    cornerRadius = 12.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = mod.phase,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = visual.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isCurrentActive) {
                            PillBadge(text = "Current", color = PrecisionAccents.Emerald)
                        }
                    }
                    Text(
                        text = mod.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                when (mStatus) {
                    ModuleTopicStatus.ON_HOLD -> PillBadge(text = "On Hold", color = PrecisionAccents.WarmOrange)
                    ModuleTopicStatus.SKIPPED -> PillBadge(text = "Skipped", color = PrecisionAccents.NeutralGrey)
                    ModuleTopicStatus.COMPLETED -> PillBadge(text = "Completed", color = PrecisionAccents.Emerald)
                    else -> {
                        if (hasPlan) {
                            PillBadge(text = "Planned", color = PrecisionAccents.Violet)
                        } else {
                            Text(
                                text = "$done/$total",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                color = visual.accent
                            )
                        }
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Module options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        ThinProgressBar(
            progress = prog,
            color = if (mStatus == ModuleTopicStatus.ON_HOLD) PrecisionAccents.WarmOrange else visual.accent
        )

        if (mStatus == ModuleTopicStatus.ON_HOLD) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = buildString {
                    append("$done/$total sessions preserved")
                    if (!mState?.holdReason.isNullOrBlank()) {
                        append(" · ${mState?.holdReason}")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = PrecisionAccents.WarmOrange
            )
        }

        // Always visible horizontally scrollable Sessions row inside every Module card
        if (modSessions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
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
                            onBrowseDay(s.day)
                            onOpenSessionDetail(s.day)
                        },
                        onQuickDone = { onMarkDone(s.day) }
                    )
                }
            }
        }

        // Expandable Topics, Plan, Colour, Hold/Resume, Skip controls
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                if (mod.overview.isNotBlank()) {
                    Text(
                        text = mod.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                ArchitecturalDivider(verticalPadding = 8.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TonalButton(
                        text = "Topics",
                        onClick = onOpenModuleDetail,
                        accentColor = visual.accent,
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryOutlinedButton(
                        text = if (hasPlan) "Edit Plan" else "Plan",
                        icon = Icons.Default.CalendarMonth,
                        onClick = onOpenModulePlanner,
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryOutlinedButton(
                        text = "Colour",
                        icon = Icons.Default.Palette,
                        onClick = onOpenColorPicker,
                        modifier = Modifier.testTag("module_colour_btn_${mod.id}")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (mStatus == ModuleTopicStatus.ON_HOLD) {
                        TonalButton(
                            text = "Resume Module",
                            icon = Icons.Default.PlayArrow,
                            accentColor = PrecisionAccents.Emerald,
                            onClick = { onSetModuleStatus(ModuleTopicStatus.IN_PROGRESS, "") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("module_resume_btn_${mod.id}")
                        )
                    } else {
                        SecondaryOutlinedButton(
                            text = "Hold",
                            icon = Icons.Default.PauseCircle,
                            onClick = onHoldModule,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("module_hold_btn_${mod.id}")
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
internal fun HorizontalSessionMiniCard(
    session: SessionItem,
    uiState: BytewiseUiState,
    visual: CategoryVisual,
    onOpen: () -> Unit,
    onQuickDone: () -> Unit
) {
    val st = uiState.effectiveSessionStatus(session.day)
    val done = st == SessionStatus.COMPLETED
    val pinned = uiState.isDayPinned(session.day)
    val statusColor = BytewiseIconsAndColors.statusAccent(st, visual.accent)

    Surface(
        modifier = Modifier
            .width(184.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StatusDot(color = statusColor, size = 7.dp)
                    Text(
                        text = session.topicName.ifBlank { session.moduleName },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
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
                Spacer(modifier = Modifier.width(4.dp))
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
                                contentDescription = "Mark session done",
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
                text = TitleShortener.shorten(session.title, 46),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (session.estimatedTime.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = session.estimatedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Projects Tab: Vertical scroll for projects, with always-ready horizontal scroll for versions inside each project.
 */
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
    var expandedId by remember { mutableStateOf<String?>(null) }
    var editingProject by remember { mutableStateOf<ProjectItem?>(null) }
    var logDialogProject by remember { mutableStateOf<ProjectItem?>(null) }

    val filtered = remember(allProjects, selectedTier) {
        if (selectedTier == "All") allProjects
        else allProjects.filter { it.tier.ifBlank { "Core" } == selectedTier }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag("projects_vertical_list")
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                Text(
                    text = "${filtered.size} projects · Scroll vertically for projects, horizontally for versions",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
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
                        ProjectVerticalRowCard(
                            proj = proj,
                            globalIndex = indexById[proj.id] ?: 0,
                            uiState = uiState,
                            expanded = expandedId == proj.id,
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
private fun ProjectVerticalRowCard(
    proj: ProjectItem,
    globalIndex: Int,
    uiState: BytewiseUiState,
    expanded: Boolean,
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
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleExpand),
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
                    size = 40.dp,
                    iconSize = 20.dp,
                    cornerRadius = 12.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Project options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (proj.summary.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = proj.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) 6 else 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (proj.versions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Versions",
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

            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("project_versions_row_${proj.id}")
            ) {
                items(proj.versions, key = { "${proj.id}_${it.id}" }) { ver ->
                    val done = uiState.milestoneStates["${proj.id}::${ver.id}"]?.completed == true
                    Surface(
                        modifier = Modifier
                            .width(194.dp)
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
                                    contentDescription = "Toggle version",
                                    tint = if (done) PrecisionAccents.Emerald else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(17.dp)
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

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                if (!pState?.devLog.isNullOrEmpty()) {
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
                    Spacer(modifier = Modifier.height(8.dp))
                }

                ArchitecturalDivider(verticalPadding = 8.dp)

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
            }
        }
    }
}
