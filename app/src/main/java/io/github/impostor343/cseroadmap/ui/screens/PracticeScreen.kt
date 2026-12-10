package io.github.impostor343.cseroadmap.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.PracticeStatus
import io.github.impostor343.cseroadmap.data.QuestionItem
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.EditorialHeader
import io.github.impostor343.cseroadmap.ui.components.EmptyStateCard
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.RecessedSegmentedControl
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
fun PracticeScreen(
    uiState: BytewiseUiState,
    onEnsureQuestionsLoaded: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFlashcards: () -> Unit,
    onUpdatePracticeState: (String, PracticeStatus, String?) -> Unit,
    onPickQuickDrill: () -> QuestionItem?
) {
    LaunchedEffect(Unit) { onEnsureQuestionsLoaded() }

    val mono = LocalMonoFontFamily.current
    var search by rememberSaveable { mutableStateOf("") }
    var filterTab by rememberSaveable { mutableIntStateOf(0) } // 0 Today, 1 All, 2 Revise, 3 Solved
    var expandedId by remember { mutableStateOf<String?>(null) }
    var drillItem by remember { mutableStateOf<QuestionItem?>(null) }
    var drillReveal by remember { mutableStateOf(false) }

    val totalQ = uiState.questions.size
    val solvedCount = remember(uiState.practiceStates) {
        uiState.practiceStates.values.count { it.status == PracticeStatus.SOLVED }
    }
    val reviseCount = remember(uiState.practiceStates) {
        uiState.practiceStates.values.count { it.status == PracticeStatus.NEEDS_REVISION }
    }

    val activeSession = uiState.curriculum.session(uiState.activeDay)
    val todayQuestions = remember(uiState.questions, activeSession) {
        if (activeSession == null || uiState.questions.isEmpty()) emptyList()
        else {
            val byTopic = uiState.questions.filter { it.topicId == activeSession.topicId }
            val byMod = if (byTopic.size >= 3) byTopic else uiState.questions.filter { it.moduleId == activeSession.moduleId }
            byMod.take(5)
        }
    }

    val filteredQuestions = remember(uiState.questions, uiState.practiceStates, filterTab, search, todayQuestions) {
        val q = search.trim().lowercase()
        val base = when (filterTab) {
            0 -> if (q.isEmpty()) todayQuestions else uiState.questions
            1 -> uiState.questions
            2 -> uiState.questions.filter { uiState.practiceStates[it.id]?.status == PracticeStatus.NEEDS_REVISION }
            else -> uiState.questions.filter { uiState.practiceStates[it.id]?.status == PracticeStatus.SOLVED }
        }
        val searched = if (q.isEmpty()) base else base.filter { item ->
            item.prompt.lowercase().contains(q) ||
                item.topicName.lowercase().contains(q) ||
                item.moduleName.lowercase().contains(q) ||
                item.difficulty.lowercase().contains(q)
        }
        searched.take(60)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        EditorialHeader(
            eyebrow = "PRACTICE BANK",
            title = "Active Recall",
            subtitle = if (uiState.questionsLoaded) "$solvedCount solved · $reviseCount to revise · $totalQ total" else "Loading question bank…",
            actions = {
                CompactIconPillButton(icon = Icons.Default.Search, contentDescription = "Search", onClick = onOpenSearch)
                CompactIconPillButton(icon = Icons.Default.Settings, contentDescription = "Settings", onClick = onOpenSettings)
            }
        )

        Spacer(modifier = Modifier.height(6.dp))

        if (!uiState.questionsLoaded) {
            ArchitecturalCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Loading 2,547 practice questions…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            return
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Progress Overview Card
            item {
                ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mastery Progress", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "$solvedCount / $totalQ",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                            color = PrecisionAccents.Emerald
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    ThinProgressBar(
                        progress = if (totalQ > 0) solvedCount.toFloat() / totalQ.toFloat() else 0f,
                        color = PrecisionAccents.Emerald
                    )
                }
            }

            // 3D Swipeable Flashcards Deck Launcher
            item {
                ArchitecturalCard(
                    onClick = onOpenFlashcards,
                    borderColor = PrecisionAccents.Violet.copy(alpha = 0.35f),
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier.testTag("practice_flashcards_card")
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
                                icon = Icons.Default.Style,
                                accent = PrecisionAccents.Violet,
                                size = 40.dp,
                                iconSize = 20.dp,
                                cornerRadius = 12.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("3D Concept Flashcards", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Swipe & flip practice cards and your session notes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        PillBadge(text = "Launch", color = PrecisionAccents.Violet)
                    }
                }
            }

            // Surprise Me Quick Drill
            item {
                ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PrecisionAccents.Violet, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Surprise Me Drill", style = MaterialTheme.typography.titleSmall)
                        }
                        TonalButton(
                            text = if (drillItem == null) "Draw Card" else "Next Card",
                            onClick = {
                                drillReveal = false
                                drillItem = onPickQuickDrill()
                            },
                            accentColor = PrecisionAccents.Violet
                        )
                    }
                    if (drillItem != null) {
                        val d = drillItem!!
                        Spacer(modifier = Modifier.height(8.dp))
                        PillBadge(text = "${d.moduleName} · ${d.difficulty}", color = PrecisionAccents.Violet)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(d.prompt, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                        Spacer(modifier = Modifier.height(8.dp))
                        if (drillReveal) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = d.answer.ifBlank { d.hint.ifBlank { "Summarize the core concept and edge cases." } },
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TonalButton(
                                    text = "Solved",
                                    onClick = {
                                        onUpdatePracticeState(d.id, PracticeStatus.SOLVED, null)
                                        drillReveal = false
                                        drillItem = onPickQuickDrill()
                                    },
                                    accentColor = PrecisionAccents.Emerald,
                                    modifier = Modifier.weight(1f)
                                )
                                SecondaryOutlinedButton(
                                    text = "Revise Later",
                                    onClick = {
                                        onUpdatePracticeState(d.id, PracticeStatus.NEEDS_REVISION, null)
                                        drillReveal = false
                                        drillItem = onPickQuickDrill()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            SecondaryOutlinedButton(text = "Show Hint / Answer", onClick = { drillReveal = true })
                        }
                    }
                }
            }

            // Filter & Search
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecessedSegmentedControl(
                        options = listOf("Today", "All", "Revise", "Solved"),
                        selectedIndex = filterTab,
                        onSelect = { filterTab = it },
                        modifier = Modifier.testTag("practice_filter_segment")
                    )
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Filter by topic, module, keyword…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (filteredQuestions.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Quiz,
                        title = "No questions match",
                        subtitle = "Switch tabs or clear your search filter to explore all $totalQ practice questions."
                    )
                }
            } else {
                item {
                    SectionHeader(
                        title = if (filterTab == 0 && search.isEmpty()) {
                            "Recommended for Day ${uiState.activeDay}"
                        } else {
                            "Showing ${filteredQuestions.size} questions"
                        }
                    )
                }
                items(filteredQuestions, key = { it.id }) { q ->
                    val rec = uiState.practiceStates[q.id]
                    val status = rec?.status ?: PracticeStatus.NOT_STARTED
                    val expanded = expandedId == q.id
                    val visual = rememberModuleVisual(q.moduleId, uiState.curriculum)
                    var noteDraft by remember(q.id, rec?.notes) { mutableStateOf(rec?.notes.orEmpty()) }

                    TintedArchitecturalCard(
                        visual = visual,
                        onClick = { expandedId = if (expanded) null else q.id },
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(
                                    icon = visual.icon,
                                    accent = visual.accent,
                                    size = 26.dp,
                                    iconSize = 14.dp,
                                    cornerRadius = 8.dp
                                )
                                PillBadge(text = q.difficulty, color = visual.accent)
                                Text(
                                    text = q.topicName.ifBlank { q.moduleName },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PillBadge(
                                    text = status.label,
                                    color = when (status) {
                                        PracticeStatus.SOLVED -> PrecisionAccents.Emerald
                                        PracticeStatus.NEEDS_REVISION -> PrecisionAccents.WarmOrange
                                        PracticeStatus.ATTEMPTED -> PrecisionAccents.RoyalBlue
                                        PracticeStatus.NOT_STARTED -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Icon(
                                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Expand question",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = q.prompt,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (expanded) 12 else 3,
                            overflow = TextOverflow.Ellipsis
                        )

                        AnimatedVisibility(visible = expanded) {
                            Column(modifier = Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (q.hint.isNotBlank()) {
                                    Text(
                                        text = "Hint: ${q.hint}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (q.answer.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                    ) {
                                        Text(
                                            text = q.answer,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PracticeStatus.entries.forEach { st ->
                                        val active = st == status
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onUpdatePracticeState(q.id, st, noteDraft) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = st.label,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = noteDraft,
                                    onValueChange = { noteDraft = it },
                                    label = { Text("Your approach / notes") },
                                    minLines = 2,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                SecondaryOutlinedButton(
                                    text = "Save Note",
                                    onClick = { onUpdatePracticeState(q.id, status, noteDraft) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
