package io.github.impostor343.cseroadmap.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.DateUtils
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.data.TitleShortener
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.EditorialHeader
import io.github.impostor343.cseroadmap.ui.components.EmptyStateCard
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.PrimaryButton
import io.github.impostor343.cseroadmap.ui.components.RecessedSegmentedControl
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.SectionHeader
import io.github.impostor343.cseroadmap.ui.components.StatusDot
import io.github.impostor343.cseroadmap.ui.components.TintedArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.components.rememberModuleVisual
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents
import java.util.Calendar
import java.util.Locale

@Composable
fun PlanHubScreen(
    uiState: BytewiseUiState,
    initialSubTab: Int = 0,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenModulePlanner: (String) -> Unit,
    onDeleteModulePlan: (String) -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onSelectDay: (Int) -> Unit,
    onMarkDone: (Int) -> Unit,
    onQuickScheduleDay: (Int, String, String) -> Unit,
    onRebalanceMissed: () -> Unit
) {
    var subTab by rememberSaveable(initialSubTab) { mutableIntStateOf(initialSubTab) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        EditorialHeader(
            eyebrow = "PLANNING",
            title = "Schedule & Map",
            subtitle = "${uiState.modulePlans.size} module plans · Luma two-way synced",
            actions = {
                CompactIconPillButton(
                    icon = Icons.Default.Search,
                    contentDescription = "Search",
                    onClick = onOpenSearch
                )
                CompactIconPillButton(
                    icon = Icons.Default.Settings,
                    contentDescription = "Settings",
                    onClick = onOpenSettings
                )
            }
        )

        Spacer(modifier = Modifier.height(6.dp))

        RecessedSegmentedControl(
            options = listOf("Plans", "Curriculum", "History"),
            selectedIndex = subTab,
            onSelect = { subTab = it },
            modifier = Modifier.testTag("plan_hub_segment")
        )

        Spacer(modifier = Modifier.height(12.dp))

        when (subTab) {
            0 -> PlansTabView(
                uiState = uiState,
                onOpenModulePlanner = onOpenModulePlanner,
                onDeleteModulePlan = onDeleteModulePlan,
                onOpenSessionDetail = onOpenSessionDetail,
                onMarkDone = onMarkDone,
                onQuickScheduleDay = onQuickScheduleDay,
                onRebalanceMissed = onRebalanceMissed
            )
            1 -> CurriculumNavigatorTabView(
                uiState = uiState,
                onSelectDay = onSelectDay,
                onOpenSessionDetail = onOpenSessionDetail,
                onMarkDone = onMarkDone,
                onQuickScheduleDay = onQuickScheduleDay
            )
            2 -> CompletionHistoryTabView(
                uiState = uiState,
                onOpenSessionDetail = onOpenSessionDetail
            )
        }
    }
}

@Composable
private fun PlansTabView(
    uiState: BytewiseUiState,
    onOpenModulePlanner: (String) -> Unit,
    onDeleteModulePlan: (String) -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onMarkDone: (Int) -> Unit,
    onQuickScheduleDay: (Int, String, String) -> Unit,
    onRebalanceMissed: () -> Unit
) {
    val today = remember { DateUtils.todayIso() }
    val tomorrow = remember(today) { DateUtils.addDays(today, 1) }
    val plannedByDate = remember(uiState.modulePlans, uiState.completions, uiState.lumaMeta) {
        uiState.allPlannedDates()
    }
    val missedItems = remember(plannedByDate) {
        plannedByDate.values.flatten().filter { it.isMissed && !it.isCompleted }
    }
    var showModulePicker by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ArchitecturalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Date-Wise Study Plans", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Build manually with custom pacing or import AI JSON. Syncs offline with Luma.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                PrimaryButton(
                    text = "Create / Edit Module Plan",
                    icon = Icons.Default.Add,
                    onClick = { showModulePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_module_plan_btn")
                )
            }
        }

        // Missed Sessions Reschedule Banner
        if (missedItems.isNotEmpty()) {
            item {
                ArchitecturalCard(
                    borderColor = PrecisionAccents.Coral.copy(alpha = 0.55f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    SectionHeader(title = "Missed — Reschedule (${missedItems.size})")
                    Spacer(modifier = Modifier.height(8.dp))
                    TonalButton(
                        text = "Auto-Rebalance All from Today",
                        icon = Icons.Default.AutoFixHigh,
                        onClick = onRebalanceMissed,
                        accentColor = PrecisionAccents.Coral,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auto_rebalance_btn")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    missedItems.take(5).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "D${item.day} · ${TitleShortener.shorten(item.session?.title ?: "", 40)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Was ${DateUtils.formatShortDate(item.scheduledDate)} · ${item.moduleName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrecisionAccents.Coral
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable { onQuickScheduleDay(item.day, today, item.dayFocus) },
                                    shape = RoundedCornerShape(9.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "Today",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable { onQuickScheduleDay(item.day, tomorrow, item.dayFocus) },
                                    shape = RoundedCornerShape(9.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "Tmrw",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Saved Module Plans
        if (uiState.modulePlans.isNotEmpty()) {
            item { SectionHeader(title = "Saved Module Plans (${uiState.modulePlans.size})") }
            items(uiState.modulePlans.values.toList(), key = { it.moduleId }) { plan ->
                val visual = rememberModuleVisual(plan.moduleId, uiState.curriculum)
                TintedArchitecturalCard(
                    visual = visual,
                    onClick = { onOpenModulePlanner(plan.moduleId) },
                    contentPadding = PaddingValues(14.dp)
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
                                size = 36.dp,
                                iconSize = 18.dp,
                                cornerRadius = 11.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plan.moduleName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${DateUtils.formatShortDate(plan.startDate)} → ${DateUtils.formatShortDate(plan.endDate)} · ${plan.paceSummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row {
                            IconButton(onClick = { onOpenModulePlanner(plan.moduleId) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit plan", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteModulePlan(plan.moduleId) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete plan",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Upcoming Timeline
        val upcoming = plannedByDate.entries.filter { it.key >= today }.take(14)
        if (upcoming.isNotEmpty()) {
            item { SectionHeader(title = "Upcoming Schedule") }
            items(upcoming, key = { "date_${it.key}" }) { (date, list) ->
                ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = DateUtils.formatHumanDate(date),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (date == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        PillBadge(
                            text = "${list.count { it.isCompleted }}/${list.size} done",
                            color = if (list.all { it.isCompleted }) PrecisionAccents.Emerald else MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    list.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenSessionDetail(item.day) }
                                .padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                StatusDot(color = if (item.isCompleted) PrecisionAccents.Emerald else MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "D${item.day} · ${TitleShortener.shorten(item.session?.title ?: "", 46)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        if (!item.lumaSlot.isNullOrBlank()) append("Luma ${item.lumaSlot} · ")
                                        if (item.dayFocus.isNotBlank()) append(item.dayFocus) else append(item.moduleName)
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
                                IconButton(onClick = { onMarkDone(item.day) }) {
                                    Icon(Icons.Default.Check, contentDescription = "Mark done", tint = PrecisionAccents.Emerald)
                                }
                            }
                        }
                    }
                }
            }
        } else if (uiState.modulePlans.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.CalendarMonth,
                    title = "No date-wise plans yet",
                    subtitle = "Create a manual schedule for any module in seconds—no AI required—or import a JSON plan.",
                    actionLabel = "Pick a Module",
                    onActionClick = { showModulePicker = true }
                )
            }
        }
    }

    if (showModulePicker) {
        AlertDialog(
            onDismissRequest = { showModulePicker = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Choose Module to Plan", style = MaterialTheme.typography.titleLarge) },
            text = {
                LazyColumn(
                    modifier = Modifier.height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(uiState.curriculum.modules, key = { it.id }) { mod ->
                        val (done, total, _) = uiState.moduleProgress(mod.id)
                        val hasPlan = uiState.modulePlans.containsKey(mod.id)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showModulePicker = false
                                    onOpenModulePlanner(mod.id)
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mod.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                    Text(
                                        text = "${mod.id} · $done/$total done",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (hasPlan) {
                                    PillBadge(text = "Edit", color = PrecisionAccents.Violet)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showModulePicker = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun CurriculumNavigatorTabView(
    uiState: BytewiseUiState,
    onSelectDay: (Int) -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onMarkDone: (Int) -> Unit,
    onQuickScheduleDay: (Int, String, String) -> Unit
) {
    val totalDays = uiState.curriculum.sessions.size.coerceAtLeast(1)
    val selectedDay = uiState.activeDay.coerceIn(1, totalDays)
    val selectedSession = uiState.curriculum.session(selectedDay)
    val mono = LocalMonoFontFamily.current

    var show30DayGrid by rememberSaveable { mutableStateOf(true) }
    var blockIndex by remember(selectedDay) { mutableIntStateOf((selectedDay - 1) / 30) }
    var jumpText by remember { mutableStateOf("") }
    var scheduleDialogDay by remember { mutableStateOf<Int?>(null) }

    val stripStart = (selectedDay - 3).coerceAtLeast(1)
    val stripEnd = (stripStart + 6).coerceAtMost(totalDays)
    val stripDays = (stripStart..stripEnd).toList()

    val blockStart = blockIndex * 30 + 1
    val blockEnd = (blockStart + 29).coerceAtMost(totalDays)
    val maxBlocks = ((totalDays - 1) / 30)

    LazyColumn(
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 7-Day Interactive Strip
        item {
            ArchitecturalCard(contentPadding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("7-DAY WINDOW", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Days $stripStart–$stripEnd",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    stripDays.forEach { d ->
                        val active = d == selectedDay
                        val st = uiState.effectiveSessionStatus(d)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectDay(d) },
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                active -> MaterialTheme.colorScheme.primary
                                st == SessionStatus.COMPLETED -> PrecisionAccents.Emerald.copy(alpha = 0.13f)
                                st == SessionStatus.ON_HOLD -> PrecisionAccents.WarmOrange.copy(alpha = 0.13f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            border = BorderStroke(
                                0.75.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "D$d",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                StatusDot(
                                    size = 6.dp,
                                    color = when {
                                        active -> MaterialTheme.colorScheme.onPrimary
                                        st == SessionStatus.COMPLETED -> PrecisionAccents.Emerald
                                        st == SessionStatus.ON_HOLD -> PrecisionAccents.WarmOrange
                                        st == SessionStatus.SKIPPED -> PrecisionAccents.NeutralGrey
                                        else -> MaterialTheme.colorScheme.outline
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Selected Day Agenda Card
        if (selectedSession != null) {
            item {
                val st = uiState.effectiveSessionStatus(selectedDay)
                val visual = rememberModuleVisual(selectedSession.moduleId, uiState.curriculum)
                TintedArchitecturalCard(visual = visual) {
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
                                size = 32.dp,
                                iconSize = 16.dp,
                                cornerRadius = 9.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "DAY ${selectedSession.day} · ${selectedSession.moduleName}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                color = visual.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        StatusBadgeForSession(st)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(selectedSession.title, style = MaterialTheme.typography.titleMedium)
                    if (selectedSession.task.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = selectedSession.task,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (st != SessionStatus.COMPLETED) {
                            PrimaryButton(
                                text = "Mark Done",
                                icon = Icons.Default.Check,
                                onClick = { onMarkDone(selectedDay) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        TonalButton(
                            text = "Plan Date",
                            icon = Icons.Default.CalendarMonth,
                            onClick = { scheduleDialogDay = selectedDay },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryOutlinedButton(
                            text = "Open",
                            onClick = { onOpenSessionDetail(selectedDay) }
                        )
                    }
                }
            }
        }

        // Collapsible 30-Day Grid + Go-To-Day Jump
        item {
            ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { show30DayGrid = !show30DayGrid },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GridView, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("30-Day Block ($blockStart–$blockEnd)", style = MaterialTheme.typography.titleSmall)
                    }
                    Icon(
                        imageVector = if (show30DayGrid) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Toggle 30-day grid"
                    )
                }

                AnimatedVisibility(visible = show30DayGrid) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SecondaryOutlinedButton(
                                text = "Prev 30",
                                enabled = blockIndex > 0,
                                onClick = { blockIndex = (blockIndex - 1).coerceAtLeast(0) }
                            )
                            Text(
                                text = "Block ${blockIndex + 1} / ${maxBlocks + 1}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono)
                            )
                            SecondaryOutlinedButton(
                                text = "Next 30",
                                enabled = blockIndex < maxBlocks,
                                onClick = { blockIndex = (blockIndex + 1).coerceAtMost(maxBlocks) }
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        val daysInBlock = (blockStart..blockEnd).toList()
                        daysInBlock.chunked(6).forEach { rowDays ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                rowDays.forEach { d ->
                                    val isSel = d == selectedDay
                                    val st = uiState.effectiveSessionStatus(d)
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .clickable { onSelectDay(d) },
                                        shape = RoundedCornerShape(9.dp),
                                        color = when {
                                            isSel -> MaterialTheme.colorScheme.primary
                                            st == SessionStatus.COMPLETED -> PrecisionAccents.Emerald.copy(alpha = 0.16f)
                                            st == SessionStatus.ON_HOLD -> PrecisionAccents.WarmOrange.copy(alpha = 0.16f)
                                            st == SessionStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$d",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                                                color = when {
                                                    isSel -> MaterialTheme.colorScheme.onPrimary
                                                    st == SessionStatus.COMPLETED -> PrecisionAccents.Emerald
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        }
                                    }
                                }
                                repeat(6 - rowDays.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = jumpText,
                                onValueChange = { jumpText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Go to day (1–$totalDays)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            TonalButton(
                                text = "Go",
                                enabled = jumpText.toIntOrNull()?.let { it in 1..totalDays } == true,
                                onClick = {
                                    jumpText.toIntOrNull()?.let { d ->
                                        onSelectDay(d)
                                        blockIndex = (d - 1) / 30
                                        jumpText = ""
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    scheduleDialogDay?.let { d ->
        QuickScheduleDateDialog(
            day = d,
            currentDate = uiState.plannedDateForDay(d),
            onDismiss = { scheduleDialogDay = null },
            onConfirm = { date, focus ->
                onQuickScheduleDay(d, date, focus)
                scheduleDialogDay = null
            }
        )
    }
}

@Composable
private fun CompletionHistoryTabView(
    uiState: BytewiseUiState,
    onOpenSessionDetail: (Int) -> Unit
) {
    val calNow = remember { Calendar.getInstance() }
    var year by rememberSaveable { mutableIntStateOf(calNow.get(Calendar.YEAR)) }
    var month by rememberSaveable { mutableIntStateOf(calNow.get(Calendar.MONTH)) }
    var selectedIso by rememberSaveable { mutableStateOf(DateUtils.todayIso()) }
    val mono = LocalMonoFontFamily.current

    val completionsByDate = remember(uiState.completions) {
        uiState.completions.filter { it.isActive }.groupBy { it.localDate }
    }

    val daysGrid = remember(year, month) {
        val c = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDow = c.get(Calendar.DAY_OF_WEEK) - 1 // 0..6 (Sun..Sat)
        val maxDay = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = mutableListOf<String?>()
        repeat(firstDow) { cells.add(null) }
        for (d in 1..maxDay) {
            cells.add(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, d))
        }
        while (cells.size % 7 != 0) cells.add(null)
        cells
    }

    val selectedRecords = completionsByDate[selectedIso].orEmpty()

    LazyColumn(
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactIconPillButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Previous month",
                        onClick = {
                            if (month == 0) {
                                month = 11; year--
                            } else month--
                        }
                    )
                    Text(
                        text = DateUtils.formatMonthYear(year, month),
                        style = MaterialTheme.typography.titleMedium
                    )
                    CompactIconPillButton(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Next month",
                        onClick = {
                            if (month == 11) {
                                month = 0; year++
                            } else month++
                        }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("S", "M", "T", "W", "T", "F", "S").forEach { dow ->
                        Text(
                            text = dow,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                daysGrid.chunked(7).forEach { week ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        week.forEach { iso ->
                            if (iso == null) {
                                Spacer(modifier = Modifier.weight(1f))
                            } else {
                                val count = completionsByDate[iso]?.size ?: 0
                                val isSel = iso == selectedIso
                                val dayNum = iso.takeLast(2).toIntOrNull() ?: 0
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedIso = iso },
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        isSel -> MaterialTheme.colorScheme.primary
                                        count >= 3 -> PrecisionAccents.Emerald.copy(alpha = 0.28f)
                                        count > 0 -> PrecisionAccents.Emerald.copy(alpha = 0.14f)
                                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = BorderStroke(
                                        0.7.dp,
                                        if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = "$dayNum",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                            color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (count > 0) {
                                            Text(
                                                text = "$count",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (isSel) MaterialTheme.colorScheme.onPrimary else PrecisionAccents.Emerald
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(title = "${DateUtils.formatHumanDate(selectedIso)} (${selectedRecords.size})")
        }

        if (selectedRecords.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.History,
                    title = "No completions logged",
                    subtitle = "Sessions you mark done on this date will appear here with exact timestamps."
                )
            }
        } else {
            items(selectedRecords, key = { it.id }) { rec ->
                val s = uiState.curriculum.session(rec.day)
                ArchitecturalCard(
                    onClick = { onOpenSessionDetail(rec.day) },
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Day ${rec.day} · ${TitleShortener.shorten(s?.title ?: "", 50)}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${s?.moduleName.orEmpty()} · Completed at ${rec.localTime}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PillBadge(text = "Done", color = PrecisionAccents.Emerald)
                    }
                }
            }
        }
    }
}
