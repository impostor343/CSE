package io.github.impostor343.cseroadmap.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.EditorialHeader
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

@Composable
fun ProgressScreen(
    uiState: BytewiseUiState,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onOpenModuleDetail: (String) -> Unit,
    onOpenStatusList: (SessionStatus) -> Unit,
    onOpenGuides: () -> Unit
) {
    val total = uiState.curriculum.sessions.size.coerceAtLeast(1)
    val done = uiState.completedCount()
    val progress = done.toFloat() / total.toFloat()
    val pct = String.format(Locale.US, "%.1f%%", progress * 100f)
    val mono = LocalMonoFontFamily.current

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
            eyebrow = "ANALYTICS",
            title = "Progress & Pace",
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
            // Hero Progress Ring + Velocity Forecast
            item {
                ArchitecturalCard {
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
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Curriculum Mastery", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = String.format(Locale.US, "%.1f sessions / week", uiState.velocity.sessionsPerWeek),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (uiState.velocity.estimatedCompletionDate != null) {
                                    "Forecast: ${DateUtils.formatShortDate(uiState.velocity.estimatedCompletionDate)}"
                                } else {
                                    "Complete a few sessions to estimate completion date"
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
                }
            }

            // 7-Day Completion Bar Chart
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

            // Interactive Status Tiles (Completed, In Progress, On Hold, Skipped, Pending)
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

            // Workbook Guides Shortcut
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

            // Pinned Sessions Quick Jump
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

            // Revision Radar
            if (uiState.revisionDue.isNotEmpty()) {
                item { SectionHeader(title = "Spaced Revision Queue (${uiState.revisionDue.size})") }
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

            // Modules Overview (with real Module Icons & Semantic Color Tints)
            item { SectionHeader(title = "All Modules (${uiState.curriculum.modules.size})") }
            items(uiState.curriculum.modules, key = { "prog_mod_${it.id}" }) { mod ->
                val (mDone, mTotal, mProg) = uiState.moduleProgress(mod.id)
                val mStatus = uiState.moduleStates[mod.id]?.status ?: ModuleTopicStatus.NOT_STARTED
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
                        if (mStatus == ModuleTopicStatus.ON_HOLD) {
                            PillBadge(text = "On Hold", color = PrecisionAccents.WarmOrange)
                        } else if (mStatus == ModuleTopicStatus.SKIPPED) {
                            PillBadge(text = "Skipped", color = PrecisionAccents.NeutralGrey)
                        } else {
                            Text(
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
fun ModuleDetailScreen(
    moduleId: String,
    uiState: BytewiseUiState,
    onEnsureTopicProjectsLoaded: () -> Unit,
    onBack: () -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onMarkDone: (Int) -> Unit,
    onOpenModulePlanner: (String) -> Unit,
    onSetTopicStatus: (String, ModuleTopicStatus, String) -> Unit
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { onEnsureTopicProjectsLoaded() }

    val mod = uiState.curriculum.module(moduleId)
    val topics = remember(moduleId, uiState.curriculum) {
        uiState.curriculum.topicsByModule[moduleId].orEmpty()
    }
    val topicProjectsByTopic = remember(uiState.topicProjects, moduleId) {
        uiState.topicProjects.filter { it.moduleId == moduleId }.groupBy { it.topicId }
    }

    if (mod == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            CompactIconPillButton(icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", onClick = onBack)
            Text("Module not found.")
        }
        return
    }

    val (done, total, prog) = uiState.moduleProgress(moduleId)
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
                TonalButton(
                    text = "Plan",
                    icon = Icons.Default.CalendarMonth,
                    accentColor = modVisual.accent,
                    onClick = { onOpenModulePlanner(moduleId) }
                )
            }
        }

        item {
            TintedArchitecturalCard(visual = modVisual) {
                Text("$done of $total sessions completed", style = MaterialTheme.typography.titleSmall)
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
            val tState = uiState.topicStates[topic.id]?.status ?: ModuleTopicStatus.NOT_STARTED
            val ladder = topicProjectsByTopic[topic.id].orEmpty()
            val topicVisual = rememberTopicVisual(topic.id, moduleId, uiState.curriculum)

            TintedArchitecturalCard(visual = topicVisual, contentPadding = PaddingValues(14.dp)) {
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
                            Text(topic.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "$tDone / $tTotal sessions done",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SecondaryOutlinedButton(
                        text = if (tState == ModuleTopicStatus.NEEDS_REVISION) "Clear Revise" else "Revise",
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
    var selectedKey by remember { mutableStateOf(sections.firstOrNull()?.key.orEmpty()) }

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
