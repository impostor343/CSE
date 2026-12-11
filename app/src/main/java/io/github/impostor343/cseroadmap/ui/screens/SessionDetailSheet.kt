package io.github.impostor343.cseroadmap.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.StarOutline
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.DateUtils
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalDivider
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.PrimaryButton
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.SectionHeader
import io.github.impostor343.cseroadmap.ui.components.ThinProgressBar
import io.github.impostor343.cseroadmap.ui.components.TintedArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.components.rememberModuleVisual
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionDetailScreen(
    day: Int,
    uiState: BytewiseUiState,
    onBack: () -> Unit,
    onMarkDone: (Int) -> Unit,
    onReopen: (Int) -> Unit,
    onTogglePin: (Int) -> Unit,
    onSetStatus: (Int, SessionStatus, String) -> Unit,
    onToggleExitCheck: (Int, Int) -> Unit,
    onSaveReview: (Int, String, String, String, String, String, Int, Int) -> Unit,
    onQuickSchedule: (Int, String, String) -> Unit,
    onUnschedule: (Int) -> Unit,
    onSelectTimerDuration: (Int, Int) -> Unit,
    onToggleTimer: (Int) -> Unit,
    onResetTimer: (Int) -> Unit,
    onOpenModule: (String) -> Unit,
    onOpenTopic: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val session = uiState.curriculum.session(day)
    if (session == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            CompactIconPillButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("Session not found.", style = MaterialTheme.typography.titleMedium)
        }
        return
    }

    val status = uiState.effectiveSessionStatus(day)
    val stateRec = uiState.sessionStates[day]
    val pinned = uiState.isDayPinned(day)
    val plannedDate = uiState.plannedDateForDay(day)
    val lumaMeta = uiState.lumaMeta[day]
    val visual = rememberModuleVisual(session.moduleId, uiState.curriculum)
    val mono = LocalMonoFontFamily.current

    var showHoldDialog by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }

    var notes by remember(day, stateRec?.updatedAt) { mutableStateOf(stateRec?.notes.orEmpty()) }
    var summary by remember(day, stateRec?.updatedAt) { mutableStateOf(stateRec?.summary.orEmpty()) }
    var whatClicked by remember(day, stateRec?.updatedAt) { mutableStateOf(stateRec?.whatClicked.orEmpty()) }
    var confusion by remember(day, stateRec?.updatedAt) { mutableStateOf(stateRec?.confusion.orEmpty()) }
    var nextAction by remember(day, stateRec?.updatedAt) { mutableStateOf(stateRec?.nextAction.orEmpty()) }
    var difficulty by remember(day, stateRec?.updatedAt) { mutableIntStateOf(stateRec?.difficulty ?: 0) }
    var confidence by remember(day, stateRec?.updatedAt) { mutableIntStateOf(stateRec?.confidence ?: 0) }

    val exitItems = remember(session.exitCheck) {
        session.exitCheck
            .split("\n", ";")
            .map { it.trim().trimStart('•', '-', '*') .trim() }
            .filter { it.isNotEmpty() }
    }
    val checkedSet = stateRec?.checkedExitItems.orEmpty()

    val bookIds = uiState.curriculum.moduleBooks[session.moduleId].orEmpty()
    val linkedBooks = remember(bookIds, uiState.library) {
        bookIds.mapNotNull { uiState.library.booksById[it] }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    CompactIconPillButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        modifier = Modifier.testTag("session_detail_back")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    CategoryIconBadge(
                        icon = visual.icon,
                        accent = visual.accent,
                        size = 36.dp,
                        iconSize = 18.dp,
                        cornerRadius = 11.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.phase.ifBlank { session.topicName.ifBlank { session.moduleId } },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = visual.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = session.moduleName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CompactIconPillButton(
                        icon = if (pinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (pinned) "Unpin session" else "Pin session",
                        onClick = { onTogglePin(day) },
                        active = pinned,
                        tint = if (pinned) visual.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("session_detail_pin")
                    )
                    StatusBadgeForSession(status)
                }
            }
        }

        // Hero Detail Card (Tinted by Module Category)
        item {
            TintedArchitecturalCard(visual = visual) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (session.phase.isNotBlank()) {
                        PillBadge(text = session.phase, color = visual.accent)
                    }
                    if (session.topicName.isNotBlank()) {
                        PillBadge(text = session.topicName, color = MaterialTheme.colorScheme.secondary)
                    }
                    if (session.estimatedTime.isNotBlank()) {
                        PillBadge(text = session.estimatedTime, color = PrecisionAccents.SkyBlue, icon = Icons.Default.Schedule)
                    }
                    if (plannedDate != null) {
                        val slot = if (lumaMeta != null && lumaMeta.startTime.isNotEmpty()) " · ${lumaMeta.startTime}" else ""
                        PillBadge(
                            text = "${DateUtils.formatHumanDate(plannedDate)}$slot",
                            color = PrecisionAccents.Violet,
                            icon = Icons.Default.CalendarMonth
                        )
                    }
                    if (lumaMeta?.isMissed == true && status != SessionStatus.COMPLETED) {
                        PillBadge(text = "Missed in Luma", color = PrecisionAccents.Coral)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (status == SessionStatus.ON_HOLD && !stateRec?.holdReason.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PrecisionAccents.WarmOrange.copy(alpha = 0.11f),
                        border = BorderStroke(0.7.dp, PrecisionAccents.WarmOrange.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "On Hold: ${stateRec?.holdReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PrecisionAccents.WarmOrange,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                ArchitecturalDivider(verticalPadding = 12.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (status == SessionStatus.COMPLETED) {
                        SecondaryOutlinedButton(
                            text = "Reopen",
                            icon = Icons.Default.Refresh,
                            onClick = { onReopen(day) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_reopen_btn")
                        )
                    } else {
                        PrimaryButton(
                            text = "Mark Done",
                            icon = Icons.Default.Check,
                            onClick = { onMarkDone(day) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_done_btn")
                        )
                    }
                    TonalButton(
                        text = if (plannedDate != null) "Reschedule" else "Plan Date",
                        icon = Icons.Default.CalendarMonth,
                        onClick = { showScheduleDialog = true },
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_plan_btn")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Learning Liberty row: Hold / Skip / Resume / View Module
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (status == SessionStatus.ON_HOLD) {
                        SecondaryOutlinedButton(
                            text = "Resume",
                            icon = Icons.Default.PlayArrow,
                            onClick = { onSetStatus(day, SessionStatus.IN_PROGRESS, "") },
                            modifier = Modifier.weight(1f)
                        )
                    } else if (status != SessionStatus.COMPLETED) {
                        SecondaryOutlinedButton(
                            text = "Put On Hold",
                            icon = Icons.Default.PauseCircle,
                            onClick = { showHoldDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_hold_btn")
                        )
                    }
                    if (status == SessionStatus.SKIPPED) {
                        SecondaryOutlinedButton(
                            text = "Unskip",
                            icon = Icons.Default.Refresh,
                            onClick = { onSetStatus(day, SessionStatus.NOT_STARTED, "") },
                            modifier = Modifier.weight(1f)
                        )
                    } else if (status != SessionStatus.COMPLETED) {
                        SecondaryOutlinedButton(
                            text = "Skip",
                            icon = Icons.Default.FastForward,
                            onClick = { onSetStatus(day, SessionStatus.SKIPPED, "") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_skip_btn")
                        )
                    }
                }
            }
        }

        // Focus Timer Card
        item {
            FocusTimerCard(
                day = day,
                uiState = uiState,
                onSelectDuration = { min -> onSelectTimerDuration(min, day) },
                onToggle = { onToggleTimer(day) },
                onReset = { onResetTimer(day) }
            )
        }

        // Workbook Details
        item {
            ArchitecturalCard {
                SectionHeader(
                    title = "Session Blueprint",
                    actionLabel = "Open Module",
                    onActionClick = { onOpenModule(session.moduleId) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (session.task.isNotBlank()) {
                    BlueprintBlock(label = "STUDY FOCUS", body = session.task)
                }
                if (session.build.isNotBlank()) {
                    BlueprintBlock(label = "HANDS-ON BUILD", body = session.build)
                }
                if (session.deliverables.isNotBlank()) {
                    BlueprintBlock(label = "DELIVERABLES", body = session.deliverables)
                }
                if (session.milestone.isNotBlank()) {
                    BlueprintBlock(label = "MILESTONE", body = session.milestone)
                }
                if (session.prerequisites.isNotBlank()) {
                    BlueprintBlock(label = "PREREQUISITES", body = session.prerequisites)
                }
                if (session.resourceHint.isNotBlank()) {
                    BlueprintBlock(label = "REFERENCES", body = session.resourceHint)
                }
                if (session.topicId.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TonalButton(
                        text = "Topic Questions & Self-Check",
                        accentColor = visual.accent,
                        onClick = { onOpenTopic(session.topicId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("session_open_topic_detail_btn")
                    )
                }
            }
        }

        // Interactive Exit Check
        if (exitItems.isNotEmpty()) {
            item {
                ArchitecturalCard {
                    val doneCount = exitItems.indices.count { it in checkedSet }
                    SectionHeader(title = "Exit Check ($doneCount/${exitItems.size})")
                    Spacer(modifier = Modifier.height(8.dp))
                    ThinProgressBar(
                        progress = doneCount.toFloat() / exitItems.size.toFloat(),
                        color = PrecisionAccents.Emerald
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    exitItems.forEachIndexed { idx, line ->
                        val checked = idx in checkedSet
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleExitCheck(day, idx) }
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = if (checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                contentDescription = if (checked) "Checked" else "Unchecked",
                                tint = if (checked) PrecisionAccents.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Structured Review & Notes (Two-Way Synced with Luma v2)
        item {
            ArchitecturalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notes & Luma Review", style = MaterialTheme.typography.titleMedium)
                    PillBadge(text = "Syncs with Luma", color = PrecisionAccents.Teal)
                }
                Spacer(modifier = Modifier.height(10.dp))

                RatingSelectorRow(
                    label = "Difficulty",
                    value = difficulty,
                    onChange = { difficulty = it },
                    accent = PrecisionAccents.WarmOrange
                )
                Spacer(modifier = Modifier.height(8.dp))
                RatingSelectorRow(
                    label = "Confidence",
                    value = confidence,
                    onChange = { confidence = it },
                    accent = PrecisionAccents.Emerald
                )

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("1-line summary") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = whatClicked,
                    onValueChange = { whatClicked = it },
                    label = { Text("What clicked") },
                    minLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = confusion,
                    onValueChange = { confusion = it },
                    label = { Text("Open confusion / revisit") },
                    minLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = nextAction,
                    onValueChange = { nextAction = it },
                    label = { Text("Next concrete action") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Detailed session notes") },
                    minLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                PrimaryButton(
                    text = "Save Notes & Sync",
                    icon = Icons.Default.Save,
                    onClick = {
                        onSaveReview(day, notes, summary, whatClicked, confusion, nextAction, difficulty, confidence)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_session_review_btn")
                )
            }
        }

        // Linked Module Books
        if (linkedBooks.isNotEmpty()) {
            item {
                ArchitecturalCard {
                    SectionHeader(title = "Recommended Books")
                    Spacer(modifier = Modifier.height(8.dp))
                    linkedBooks.forEach { book ->
                        val resState = uiState.resourceStates[book.id]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = book.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = buildString {
                                    if (book.author.isNotBlank()) append(book.author)
                                    if (resState != null && resState.currentPage > 0) {
                                        if (isNotEmpty()) append(" · ")
                                        append("p.${resState.currentPage}")
                                    }
                                }
                                if (sub.isNotEmpty()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHoldDialog) {
        HoldReasonDialog(
            title = "Put Session On Hold",
            initialReason = stateRec?.holdReason.orEmpty(),
            onDismiss = { showHoldDialog = false },
            onConfirm = { reason ->
                showHoldDialog = false
                onSetStatus(day, SessionStatus.ON_HOLD, reason)
            }
        )
    }

    if (showScheduleDialog) {
        QuickScheduleDateDialog(
            day = day,
            currentDate = plannedDate,
            onDismiss = { showScheduleDialog = false },
            onConfirm = { date, focus ->
                showScheduleDialog = false
                onQuickSchedule(day, date, focus)
            },
            onClear = if (plannedDate != null) {
                {
                    showScheduleDialog = false
                    onUnschedule(day)
                }
            } else null
        )
    }
}

@Composable
private fun BlueprintBlock(label: String, body: String) {
    Column(modifier = Modifier.padding(bottom = 10.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun RatingSelectorRow(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    accent: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 1..5) {
                val active = i <= value
                Surface(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onChange(if (value == i) 0 else i) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (active) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        0.7.dp,
                        if (active) accent.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (active) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "$label $i",
                            tint = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FocusTimerCard(
    day: Int,
    uiState: BytewiseUiState,
    onSelectDuration: (Int) -> Unit,
    onToggle: () -> Unit,
    onReset: () -> Unit
) {
    val timer = uiState.focusTimer
    val mono = LocalMonoFontFamily.current
    val loggedMin = uiState.sessionStates[day]?.focusMinutes ?: 0
    val progress = if (timer.durationMinutes > 0) {
        1f - (timer.remainingSeconds.toFloat() / (timer.durationMinutes * 60f))
    } else 0f

    ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "FOCUS TIMER",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = DateUtils.formatTimerSeconds(timer.remainingSeconds),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = mono,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(25, 45, 60).forEach { min ->
                    val selected = timer.durationMinutes == min
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { onSelectDuration(min) },
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            0.7.dp,
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                        )
                    ) {
                        Text(
                            text = "${min}m",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        ThinProgressBar(progress = progress, color = MaterialTheme.colorScheme.secondary)
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = timer.completedBanner ?: if (loggedMin > 0) "Logged ${DateUtils.formatMinutes(loggedMin)} on this session" else "Event-driven timer · zero idle drain",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SecondaryOutlinedButton(
                    text = "Reset",
                    onClick = onReset
                )
                PrimaryButton(
                    text = if (timer.isRunning) "Pause" else "Start",
                    icon = if (timer.isRunning) Icons.Default.PauseCircle else Icons.Default.PlayArrow,
                    onClick = onToggle
                )
            }
        }
    }
}

@Composable
fun StatusBadgeForSession(status: SessionStatus) {
    val (label, color) = when (status) {
        SessionStatus.COMPLETED -> "Done" to PrecisionAccents.Emerald
        SessionStatus.IN_PROGRESS -> "In Progress" to PrecisionAccents.RoyalBlue
        SessionStatus.ON_HOLD -> "On Hold" to PrecisionAccents.WarmOrange
        SessionStatus.SKIPPED -> "Skipped" to PrecisionAccents.NeutralGrey
        SessionStatus.NOT_STARTED -> "Upcoming" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    PillBadge(text = label, color = color)
}

@Composable
fun HoldReasonDialog(
    title: String,
    initialReason: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf(initialReason) }
    val presets = listOf("Exam / deadline week", "Need prerequisite first", "Revisiting later", "Focusing on project")
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "On-hold items are skipped by Next Incomplete so you can learn freely at your own pace and resume anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                presets.forEach { preset ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { reason = preset },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = preset,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(reason) }) {
                Text("Put On Hold")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun QuickScheduleDateDialog(
    day: Int,
    currentDate: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
    onClear: (() -> Unit)? = null
) {
    val today = remember { DateUtils.todayIso() }
    var selectedDate by remember { mutableStateOf(currentDate ?: today) }
    var focusNote by remember { mutableStateOf("") }

    val quickOffsets = remember(today) {
        listOf(
            "Today" to today,
            "Tomorrow" to DateUtils.addDays(today, 1),
            "+2 days" to DateUtils.addDays(today, 2),
            "+3 days" to DateUtils.addDays(today, 3),
            "+7 days" to DateUtils.addDays(today, 7)
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Schedule Session", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick a calendar date (syncs automatically with Luma):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                quickOffsets.forEach { (label, iso) ->
                    val active = selectedDate == iso
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedDate = iso },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(
                            0.8.dp,
                            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$label (${DateUtils.formatShortDate(iso)})",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            if (active) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = selectedDate,
                    onValueChange = { selectedDate = it },
                    label = { Text("Custom date (YYYY-MM-DD)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = focusNote,
                    onValueChange = { focusNote = it },
                    label = { Text("Study focus note (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = DateUtils.isIsoDate(selectedDate),
                onClick = { onConfirm(selectedDate.trim(), focusNote.trim()) }
            ) {
                Text("Save Date")
            }
        },
        dismissButton = {
            Row {
                if (onClear != null) {
                    TextButton(onClick = onClear) {
                        Text("Unplan", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
