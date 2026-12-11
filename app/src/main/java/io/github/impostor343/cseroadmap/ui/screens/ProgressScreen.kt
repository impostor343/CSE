package io.github.impostor343.cseroadmap.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import io.github.impostor343.cseroadmap.data.ModuleTopicStatus
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.data.TitleShortener
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalDivider
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.EditorialHeader
import io.github.impostor343.cseroadmap.ui.components.EmptyStateCard
import io.github.impostor343.cseroadmap.ui.components.ModuleColorPickerDialog
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.SectionHeader
import io.github.impostor343.cseroadmap.ui.components.SweepGradientProgressRing
import io.github.impostor343.cseroadmap.ui.components.ThinProgressBar
import io.github.impostor343.cseroadmap.ui.components.TintedArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.components.rememberModuleVisual
import io.github.impostor343.cseroadmap.ui.components.rememberTopicVisual
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressScreen(
    uiState: BytewiseUiState,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onOpenModuleDetail: (String) -> Unit,
    onOpenTopicDetail: (String) -> Unit,
    onOpenStatusList: (SessionStatus) -> Unit,
    onOpenGuides: () -> Unit,
    onMarkTopicReviewed: (String) -> Unit,
    onKeepTopicForLater: (String) -> Unit,
    onDismissTopicFromRevision: (String) -> Unit
) {
    val overview = uiState.progressOverview
    val total = overview.totalSessions.coerceAtLeast(1)
    val done = overview.completedSessions
    val progress = done.toFloat() / total.toFloat()
    val pct = String.format(Locale.US, "%.1f%%", progress * 100f)
    val mono = LocalMonoFontFamily.current

    val currentActiveMod = remember(
        uiState.curriculum,
        uiState.currentSessionDay,
        uiState.moduleStates,
        uiState.completions
    ) { uiState.currentActiveModule() }
    val currentSession = uiState.curriculum.session(uiState.currentSessionDay)

    val statusCounts = remember(uiState.curriculum.sessions, uiState.completions, uiState.sessionStates) {
        var inProg = 0
        var onHold = 0
        var skipped = 0
        var pending = 0
        uiState.curriculum.sessions.forEach { s ->
            when (uiState.effectiveSessionStatus(s.day)) {
                SessionStatus.IN_PROGRESS -> inProg++
                SessionStatus.ON_HOLD -> onHold++
                SessionStatus.SKIPPED -> skipped++
                SessionStatus.NOT_STARTED -> pending++
                SessionStatus.COMPLETED -> Unit
            }
        }
        mapOf(
            SessionStatus.COMPLETED to done,
            SessionStatus.IN_PROGRESS to inProg,
            SessionStatus.ON_HOLD to onHold,
            SessionStatus.SKIPPED to skipped,
            SessionStatus.NOT_STARTED to pending
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        EditorialHeader(
            eyebrow = "ANALYTICS & REVISION",
            title = "Progress & Revision",
            subtitle = "Streak ${uiState.velocity.streakDays}d · Best ${uiState.velocity.bestStreakDays}d",
            actions = {
                CompactIconPillButton(icon = Icons.Default.Search, contentDescription = "Search", onClick = onOpenSearch)
                CompactIconPillButton(icon = Icons.Default.Settings, contentDescription = "Settings", onClick = onOpenSettings)
            }
        )

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Progress Overview (Real Curriculum Totals + Current Learning Position)
            item {
                ArchitecturalCard(modifier = Modifier.testTag("progress_overview_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SweepGradientProgressRing(
                            progress = progress,
                            valueText = pct,
                            caption = "$done/$total"
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Progress Overview", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = String.format(Locale.US, "%.1f sessions / week", uiState.velocity.sessionsPerWeek),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (uiState.velocity.estimatedCompletionDate != null) {
                                    "Forecast: ${DateUtils.formatShortDate(uiState.velocity.estimatedCompletionDate)}"
                                } else {
                                    "Complete a few sessions to estimate pace"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (uiState.velocity.totalFocusMinutes > 0) {
                                PillBadge(
                                    text = "Focus logged: ${DateUtils.formatMinutes(uiState.velocity.totalFocusMinutes)}",
                                    color = PrecisionAccents.Teal
                                )
                            }
                        }
                    }

                    ArchitecturalDivider(verticalPadding = 12.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OverviewCountTile(
                            label = "Modules",
                            value = "${overview.completedModules}/${overview.totalModules}",
                            sub = if (overview.heldModules > 0) "${overview.heldModules} held" else "${overview.inProgressModules} active",
                            accent = PrecisionAccents.RoyalBlue,
                            modifier = Modifier.weight(1f)
                        )
                        OverviewCountTile(
                            label = "Topics",
                            value = "${overview.completedTopics}/${overview.totalTopics}",
                            sub = "${overview.inProgressTopics} active",
                            accent = PrecisionAccents.Teal,
                            modifier = Modifier.weight(1f)
                        )
                        OverviewCountTile(
                            label = "Revision",
                            value = "${overview.revisionTopicsCount}",
                            sub = "${overview.revisionSessionsCount} due",
                            accent = PrecisionAccents.WarmOrange,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (currentActiveMod != null && currentSession != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val modVisual = rememberModuleVisual(currentActiveMod.id, uiState.curriculum)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = modVisual.cardSurface,
                            border = BorderStroke(0.8.dp, modVisual.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenSessionDetail(currentSession.day) }
                                .testTag("progress_current_position")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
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
                                            text = "CURRENT POSITION · ${currentActiveMod.name}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = modVisual.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = TitleShortener.shorten(currentSession.title, 48),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                PillBadge(text = "Open", color = modVisual.accent)
                            }
                        }
                    }
                }
            }

            // 2. Actionable Improvement Insights (Strictly Evidence-Based)
            if (uiState.insights.isNotEmpty()) {
                item {
                    ArchitecturalCard(
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.testTag("progress_insights_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("Actionable Insights", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            uiState.insights.forEach { insight ->
                                val kindColor = when (insight.kind) {
                                    "weak_skills" -> PrecisionAccents.Coral
                                    "revision" -> PrecisionAccents.WarmOrange
                                    "held_module" -> PrecisionAccents.Violet
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = kindColor.copy(alpha = 0.08f),
                                    border = BorderStroke(0.75.dp, kindColor.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            when {
                                                insight.targetTopicId != null -> onOpenTopicDetail(insight.targetTopicId)
                                                insight.targetModuleId != null -> onOpenModuleDetail(insight.targetModuleId)
                                                insight.targetDay != null -> onOpenSessionDetail(insight.targetDay)
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(11.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = insight.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = insight.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        PillBadge(text = insight.actionLabel, color = kindColor)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Topic Revision List (With Reasons + Mark Reviewed / Keep Later / Remove Actions)
            item {
                SectionHeader(title = "Revision List (${uiState.topicRevisionList.size})")
            }
            if (uiState.topicRevisionList.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.CheckCircle,
                        title = "Revision List is clear",
                        subtitle = "Topics flagged for revision or with unchecked self-check skills will appear here with exact reasons."
                    )
                }
            } else {
                items(uiState.topicRevisionList, key = { "rev_topic_${it.topic.id}" }) { item ->
                    val topicVisual = rememberTopicVisual(item.topic.id, item.topic.moduleId, uiState.curriculum)
                    TintedArchitecturalCard(
                        visual = topicVisual,
                        onClick = { onOpenTopicDetail(item.topic.id) },
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.testTag("revision_topic_card_${item.topic.id}")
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
                                    icon = topicVisual.icon,
                                    accent = topicVisual.accent,
                                    size = 34.dp,
                                    iconSize = 17.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.topic.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.moduleName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item.reasons.forEach { reason ->
                                PillBadge(text = reason, color = PrecisionAccents.WarmOrange)
                            }
                        }

                        if (item.uncheckedSkills.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Unchecked: ${item.uncheckedSkills.first().statement}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TonalButton(
                                text = "Reviewed",
                                icon = Icons.Default.Check,
                                accentColor = PrecisionAccents.Emerald,
                                onClick = { onMarkTopicReviewed(item.topic.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("rev_mark_reviewed_${item.topic.id}")
                            )
                            SecondaryOutlinedButton(
                                text = "Keep Later",
                                icon = Icons.Default.Flag,
                                onClick = { onKeepTopicForLater(item.topic.id) },
                                modifier = Modifier.testTag("rev_keep_later_${item.topic.id}")
                            )
                            SecondaryOutlinedButton(
                                text = "Remove",
                                icon = Icons.Default.Close,
                                onClick = { onDismissTopicFromRevision(item.topic.id) },
                                modifier = Modifier.testTag("rev_remove_${item.topic.id}")
                            )
                        }
                    }
                }
            }

            // 4. 7-Day Completion Bar Chart
            item {
                val maxBar = (uiState.velocity.last7DaysCounts.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                    SectionHeader(title = "Last 7 Days")
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(88.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        uiState.velocity.last7DaysCounts.forEach { (date, count) ->
                            val frac = (count.toFloat() / maxBar.toFloat()).coerceIn(0.08f, 1f)
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Text(
                                    text = if (count > 0) "$count" else "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.7f)
                                        .height((50 * frac).dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (count > 0) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = date.takeLast(2),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 5. Interactive Status Tiles
            item {
                ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                    SectionHeader(title = "Session Breakdown")
                    Spacer(modifier = Modifier.height(10.dp))
                    val tiles = listOf(
                        Triple(SessionStatus.COMPLETED, "Completed", PrecisionAccents.Emerald),
                        Triple(SessionStatus.IN_PROGRESS, "In Progress", PrecisionAccents.RoyalBlue),
                        Triple(SessionStatus.ON_HOLD, "On Hold", PrecisionAccents.WarmOrange),
                        Triple(SessionStatus.SKIPPED, "Skipped", PrecisionAccents.NeutralGrey),
                        Triple(SessionStatus.NOT_STARTED, "Pending", MaterialTheme.colorScheme.primary)
                    )
                    tiles.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { (st, lbl, col) ->
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpenStatusList(st) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = col.copy(alpha = 0.09f),
                                    border = BorderStroke(0.8.dp, col.copy(alpha = 0.25f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "${statusCounts[st] ?: 0}",
                                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                            color = col
                                        )
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // 6. Workbook Guides Shortcut
            if (uiState.curriculum.extras.sections.isNotEmpty()) {
                item {
                    ArchitecturalCard(onClick = onOpenGuides, contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Book, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Workbook Reference Guides", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${uiState.curriculum.extras.sections.size} study & engineering guides",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            PillBadge(text = "Open", color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }

            // 7. Pinned Sessions Quick Jump
            if (uiState.pinnedDays.isNotEmpty()) {
                item { SectionHeader(title = "Pinned Sessions (${uiState.pinnedDays.size})") }
                items(uiState.pinnedDays.take(5), key = { "prog_pin_$it" }) { d ->
                    val s = uiState.curriculum.session(d) ?: return@items
                    val visual = rememberModuleVisual(s.moduleId, uiState.curriculum)
                    TintedArchitecturalCard(
                        visual = visual,
                        onClick = { onOpenSessionDetail(d) },
                        contentPadding = PaddingValues(13.dp)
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
                                    size = 34.dp,
                                    iconSize = 17.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = TitleShortener.shorten(s.title, 48),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = s.moduleName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = "Pinned",
                                tint = visual.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // 8. Spaced-Repetition Session Radar
            if (uiState.revisionDue.isNotEmpty()) {
                item { SectionHeader(title = "Spaced Review Sessions (${uiState.revisionDue.size})") }
                items(uiState.revisionDue.take(5), key = { "rev_${it.day}" }) { rev ->
                    val visual = rememberModuleVisual(rev.session.moduleId, uiState.curriculum)
                    TintedArchitecturalCard(
                        visual = visual,
                        onClick = { onOpenSessionDetail(rev.day) },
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
                                    size = 34.dp,
                                    iconSize = 17.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = TitleShortener.shorten(rev.session.title, 48),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${rev.session.moduleName} · ${rev.reason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PrecisionAccents.WarmOrange
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 9. Modules Overview
            item { SectionHeader(title = "All Modules (${uiState.curriculum.modules.size})") }
            items(uiState.curriculum.modules, key = { "prog_mod_${it.id}" }) { mod ->
                val (mDone, mTotal, mProg) = uiState.moduleProgress(mod.id)
                val mStatus = uiState.effectiveModuleStatus(mod.id)
                val visual = rememberModuleVisual(mod.id, uiState.curriculum)
                TintedArchitecturalCard(
                    visual = visual,
                    onClick = { onOpenModuleDetail(mod.id) },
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
                                Text(mod.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${mod.phase} · $mDone/$mTotal done",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        when (mStatus) {
                            ModuleTopicStatus.ON_HOLD -> PillBadge(text = "On Hold", color = PrecisionAccents.WarmOrange)
                            ModuleTopicStatus.SKIPPED -> PillBadge(text = "Skipped", color = PrecisionAccents.NeutralGrey)
                            ModuleTopicStatus.COMPLETED -> PillBadge(text = "Completed", color = PrecisionAccents.Emerald)
                            else -> Text(
                                text = "${(mProg * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                color = visual.accent
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    ThinProgressBar(progress = mProg, color = visual.accent)
                }
            }
        }
    }
}

@Composable
private fun OverviewCountTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val mono = LocalMonoFontFamily.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ModuleDetailScreen(
    moduleId: String,
    uiState: BytewiseUiState,
    onEnsureTopicProjectsLoaded: () -> Unit,
    onEnsureQuestionsLoaded: () -> Unit,
    onBack: () -> Unit,
    onOpenTopicDetail: (String) -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onMarkDone: (Int) -> Unit,
    onOpenModulePlanner: (String) -> Unit,
    onSetTopicStatus: (String, ModuleTopicStatus, String) -> Unit,
    onSetModuleColor: (String, String) -> Unit
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) {
        onEnsureTopicProjectsLoaded()
        onEnsureQuestionsLoaded()
    }

    val mod = uiState.curriculum.module(moduleId)
    val topics = remember(moduleId, uiState.curriculum) {
        uiState.curriculum.topicsByModule[moduleId].orEmpty()
    }
    val topicProjectsByTopic = remember(uiState.topicProjects, moduleId) {
        uiState.topicProjects.filter { it.moduleId == moduleId }.groupBy { it.topicId }
    }

    var showColorPicker by remember { mutableStateOf(false) }

    if (mod == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            CompactIconPillButton(icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", onClick = onBack)
            Text("Module not found.")
        }
        return
    }

    val (done, total, prog) = uiState.moduleProgress(moduleId)
    val modStatus = uiState.effectiveModuleStatus(moduleId)
    val modVisual = rememberModuleVisual(moduleId, uiState.curriculum)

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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    CompactIconPillButton(icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", onClick = onBack)
                    Spacer(modifier = Modifier.width(6.dp))
                    CategoryIconBadge(
                        icon = modVisual.icon,
                        accent = modVisual.accent,
                        size = 38.dp,
                        iconSize = 19.dp,
                        cornerRadius = 11.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(mod.phase, style = MaterialTheme.typography.labelSmall, color = modVisual.accent)
                        Text(mod.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactIconPillButton(
                        icon = Icons.Default.Palette,
                        contentDescription = "Choose module colour",
                        tint = modVisual.accent,
                        onClick = { showColorPicker = true },
                        modifier = Modifier.testTag("module_detail_color_btn")
                    )
                    TonalButton(
                        text = "Plan",
                        icon = Icons.Default.CalendarMonth,
                        accentColor = modVisual.accent,
                        onClick = { onOpenModulePlanner(moduleId) }
                    )
                }
            }
        }

        item {
            TintedArchitecturalCard(visual = modVisual) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$done of $total sessions completed", style = MaterialTheme.typography.titleSmall)
                    PillBadge(
                        text = modStatus.label,
                        color = when (modStatus) {
                            ModuleTopicStatus.COMPLETED -> PrecisionAccents.Emerald
                            ModuleTopicStatus.ON_HOLD -> PrecisionAccents.WarmOrange
                            ModuleTopicStatus.SKIPPED -> PrecisionAccents.NeutralGrey
                            else -> modVisual.accent
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                ThinProgressBar(progress = prog, color = modVisual.accent)
                if (mod.overview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(mod.overview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item { SectionHeader(title = "Topics (${topics.size})") }
        items(topics, key = { it.id }) { topic ->
            val tDone = topic.sessionDays.count { uiState.isDayCompleted(it) }
            val tTotal = topic.sessionDays.size.coerceAtLeast(1)
            val tState = uiState.effectiveTopicStatus(topic.id)
            val ladder = topicProjectsByTopic[topic.id].orEmpty()
            val topicVisual = rememberTopicVisual(topic.id, moduleId, uiState.curriculum)
            val topicQuestions = remember(topic.id, uiState.questions, uiState.curriculum) {
                uiState.curriculum.questionsForTopic(topic.id, uiState.questions)
            }
            val skills = remember(topic.id, topicQuestions, uiState.curriculum) {
                uiState.curriculum.selfCheckSkillsForTopic(topic.id, topicQuestions)
            }
            val checkedSkills = uiState.topicStates[topic.id]?.checkedSkillIds.orEmpty().count { id ->
                skills.any { it.id == id }
            }

            TintedArchitecturalCard(
                visual = topicVisual,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.testTag("module_topic_card_${topic.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenTopicDetail(topic.id) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        CategoryIconBadge(
                            icon = topicVisual.icon,
                            accent = topicVisual.accent,
                            size = 34.dp,
                            iconSize = 17.dp,
                            cornerRadius = 10.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(topic.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "$tDone/$tTotal sessions · $checkedSkills/${skills.size} self-check" +
                                    if (uiState.questionsLoaded) " · ${topicQuestions.size} Qs" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    PillBadge(
                        text = tState.label,
                        color = when (tState) {
                            ModuleTopicStatus.NEEDS_REVISION -> PrecisionAccents.WarmOrange
                            ModuleTopicStatus.ON_HOLD -> PrecisionAccents.Coral
                            ModuleTopicStatus.SKIPPED -> PrecisionAccents.NeutralGrey
                            ModuleTopicStatus.COMPLETED -> PrecisionAccents.Emerald
                            else -> topicVisual.accent
                        }
                    )
                }

                val topicSessions = remember(topic.id, uiState.curriculum) {
                    topic.sessionDays.mapNotNull { uiState.curriculum.session(it) }
                }
                if (topicSessions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SESSIONS (${topicSessions.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = topicVisual.accent
                        )
                        Text(
                            text = "Swipe →",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(topicSessions, key = { "topic_${topic.id}_s_${it.day}" }) { s ->
                            HorizontalSessionMiniCard(
                                session = s,
                                uiState = uiState,
                                visual = topicVisual,
                                onOpen = { onOpenSessionDetail(s.day) },
                                onQuickDone = { onMarkDone(s.day) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TonalButton(
                        text = "Questions & Self-Check",
                        icon = Icons.Default.Quiz,
                        accentColor = topicVisual.accent,
                        onClick = { onOpenTopicDetail(topic.id) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_topic_detail_${topic.id}")
                    )
                    SecondaryOutlinedButton(
                        text = if (tState == ModuleTopicStatus.NEEDS_REVISION) "Clear" else "Revise",
                        onClick = {
                            val next = if (tState == ModuleTopicStatus.NEEDS_REVISION) ModuleTopicStatus.IN_PROGRESS else ModuleTopicStatus.NEEDS_REVISION
                            onSetTopicStatus(topic.id, next, "")
                        }
                    )
                    SecondaryOutlinedButton(
                        text = if (tState == ModuleTopicStatus.ON_HOLD) "Resume" else "Hold",
                        onClick = {
                            val next = if (tState == ModuleTopicStatus.ON_HOLD) ModuleTopicStatus.IN_PROGRESS else ModuleTopicStatus.ON_HOLD
                            onSetTopicStatus(topic.id, next, "")
                        }
                    )
                }

                if (ladder.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "TOPIC PROJECT LADDER (${ladder.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = PrecisionAccents.Violet
                    )
                    ladder.forEach { tp ->
                        Text(
                            text = "• [${tp.tier}] ${tp.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
            }
        }
    }

    if (showColorPicker) {
        ModuleColorPickerDialog(
            moduleName = mod.name,
            selectedColorId = uiState.moduleStates[moduleId]?.customColor.orEmpty(),
            onSelectColor = { colorId -> onSetModuleColor(moduleId, colorId) },
            onDismiss = { showColorPicker = false }
        )
    }
}

@Composable
fun StatusFilteredSessionsScreen(
    status: SessionStatus,
    uiState: BytewiseUiState,
    onBack: () -> Unit,
    onOpenSessionDetail: (Int) -> Unit
) {
    BackHandler(onBack = onBack)
    val matching = remember(status, uiState.curriculum.sessions, uiState.completions, uiState.sessionStates) {
        uiState.curriculum.sessions.filter { uiState.effectiveSessionStatus(it.day) == status }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CompactIconPillButton(icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", onClick = onBack)
            Spacer(modifier = Modifier.width(8.dp))
            Text("${status.label} Sessions (${matching.size})", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(matching.take(150), key = { it.day }) { s ->
                ArchitecturalCard(
                    onClick = { onOpenSessionDetail(s.day) },
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Text(
                        text = TitleShortener.shorten(s.title, 68),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${s.moduleName} · ${s.topicName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun WorkbookGuidesScreen(
    uiState: BytewiseUiState,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val sections = uiState.curriculum.extras.sections.entries.toList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CompactIconPillButton(icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", onClick = onBack)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Workbook Guides", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            sections.forEach { (key, entries) ->
                item(key = "hdr_$key") {
                    SectionHeader(title = key.replaceFirstChar { it.uppercase() } + " (${entries.size})")
                }
                items(entries.take(20)) { entry ->
                    ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall)
                        if (entry.subtitle.isNotBlank()) {
                            Text(entry.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        if (entry.body.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(entry.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
