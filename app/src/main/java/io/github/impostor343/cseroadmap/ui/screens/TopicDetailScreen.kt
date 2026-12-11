package io.github.impostor343.cseroadmap.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.ModuleTopicStatus
import io.github.impostor343.cseroadmap.data.PracticeStatus
import io.github.impostor343.cseroadmap.data.QuestionItem
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalDivider
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.EmptyStateCard
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.PrimaryButton
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.SectionHeader
import io.github.impostor343.cseroadmap.ui.components.ThinProgressBar
import io.github.impostor343.cseroadmap.ui.components.TintedArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.components.rememberTopicVisual
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents

/**
 * Dedicated Topic Details screen featuring:
 * - Explicit topic status controls (Mark Understood / Completed, Flag Revision, Hold/Resume)
 * - Horizontal session strip for the topic's sessions
 * - Practical "Can I do this?" self-check statements persisted independently (never auto-completing the topic)
 * - Topic-specific Questions with a full accessible reader dialog + practice tracking
 * - Topic project ladder when available
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopicDetailScreen(
    topicId: String,
    uiState: BytewiseUiState,
    onEnsureQuestionsLoaded: () -> Unit,
    onEnsureTopicProjectsLoaded: () -> Unit,
    onBack: () -> Unit,
    onOpenModuleDetail: (String) -> Unit,
    onOpenSessionDetail: (Int) -> Unit,
    onMarkSessionDone: (Int) -> Unit,
    onToggleSelfCheckSkill: (String, String) -> Unit,
    onMarkTopicCompleted: (String, Boolean) -> Unit,
    onSetTopicStatus: (String, ModuleTopicStatus, String) -> Unit,
    onUpdatePracticeState: (String, PracticeStatus, String?) -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(topicId) {
        onEnsureQuestionsLoaded()
        onEnsureTopicProjectsLoaded()
    }

    val topic = uiState.curriculum.topic(topicId)
    if (topic == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        ) {
            CompactIconPillButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text("Topic not found.", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    val module = uiState.curriculum.module(topic.moduleId)
    val topicVisual = rememberTopicVisual(topic.id, topic.moduleId, uiState.curriculum)
    val mono = LocalMonoFontFamily.current

    val topicSessions = remember(topic.id, uiState.curriculum) {
        topic.sessionDays.mapNotNull { uiState.curriculum.session(it) }
    }
    val topicQuestions = remember(topic.id, uiState.questions, uiState.curriculum) {
        uiState.curriculum.questionsForTopic(topic.id, uiState.questions)
    }
    val selfCheckSkills = remember(topic.id, topicQuestions, uiState.curriculum) {
        uiState.curriculum.selfCheckSkillsForTopic(topic.id, topicQuestions)
    }
    val topicProjects = remember(topic.id, uiState.topicProjects) {
        uiState.topicProjects.filter { it.topicId == topic.id }
    }

    val topicState = uiState.topicStates[topic.id]
    val effectiveStatus = uiState.effectiveTopicStatus(topic.id)
    val checkedSkillIds = topicState?.checkedSkillIds.orEmpty()
    val checkedCount = selfCheckSkills.count { it.id in checkedSkillIds }
    val uncheckedCount = (selfCheckSkills.size - checkedCount).coerceAtLeast(0)

    val doneSessions = topic.sessionDays.count { uiState.isDayCompleted(it) }
    val totalSessions = topic.sessionDays.size.coerceAtLeast(1)
    val sessionProgress = doneSessions.toFloat() / totalSessions.toFloat()

    var selectedQuestion by remember { mutableStateOf<QuestionItem?>(null) }
    var questionFilter by remember(topic.id) { mutableStateOf("All") }

    val filteredQuestions = remember(topicQuestions, uiState.practiceStates, questionFilter) {
        when (questionFilter) {
            "Unattempted" -> topicQuestions.filter {
                (uiState.practiceStates[it.id]?.status ?: PracticeStatus.NOT_STARTED) == PracticeStatus.NOT_STARTED
            }
            "Revise" -> topicQuestions.filter {
                uiState.practiceStates[it.id]?.status == PracticeStatus.NEEDS_REVISION
            }
            "Solved" -> topicQuestions.filter {
                uiState.practiceStates[it.id]?.status == PracticeStatus.SOLVED
            }
            else -> topicQuestions
        }
    }

    val isCompleted = effectiveStatus == ModuleTopicStatus.COMPLETED
    val isFlaggedRevision = effectiveStatus == ModuleTopicStatus.NEEDS_REVISION
    val isOnHold = effectiveStatus == ModuleTopicStatus.ON_HOLD

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("topic_detail_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Bar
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
                        modifier = Modifier.testTag("topic_detail_back_btn")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    CategoryIconBadge(
                        icon = topicVisual.icon,
                        accent = topicVisual.accent,
                        contentDescription = "${topic.name} icon",
                        size = 38.dp,
                        iconSize = 19.dp,
                        cornerRadius = 11.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (module != null) {
                            Text(
                                text = module.name,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = topicVisual.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onOpenModuleDetail(module.id) }
                            )
                        }
                        Text(
                            text = topic.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                PillBadge(
                    text = effectiveStatus.label,
                    color = when (effectiveStatus) {
                        ModuleTopicStatus.COMPLETED -> PrecisionAccents.Emerald
                        ModuleTopicStatus.NEEDS_REVISION -> PrecisionAccents.WarmOrange
                        ModuleTopicStatus.ON_HOLD -> PrecisionAccents.Coral
                        ModuleTopicStatus.SKIPPED -> PrecisionAccents.NeutralGrey
                        else -> topicVisual.accent
                    }
                )
            }
        }

        // Topic Overview & Explicit Completion Controls
        item {
            TintedArchitecturalCard(visual = topicVisual) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$doneSessions of $totalSessions sessions completed",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${(sessionProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = mono,
                            fontWeight = FontWeight.Bold
                        ),
                        color = topicVisual.accent
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                ThinProgressBar(progress = sessionProgress, color = topicVisual.accent)

                val firstOutcome = topicSessions.firstOrNull { it.outcome.isNotBlank() }?.outcome
                if (!firstOutcome.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = firstOutcome,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                ArchitecturalDivider(verticalPadding = 12.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isCompleted) {
                        TonalButton(
                            text = "Understood ✓",
                            icon = Icons.Default.CheckCircle,
                            accentColor = PrecisionAccents.Emerald,
                            onClick = { onMarkTopicCompleted(topic.id, false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("topic_mark_understood_btn")
                        )
                    } else {
                        PrimaryButton(
                            text = "Mark Understood",
                            icon = Icons.Default.TaskAlt,
                            onClick = { onMarkTopicCompleted(topic.id, true) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("topic_mark_understood_btn")
                        )
                    }
                    SecondaryOutlinedButton(
                        text = if (isFlaggedRevision) "Clear Revise" else "Revise",
                        icon = Icons.Default.Flag,
                        onClick = {
                            val next = if (isFlaggedRevision) ModuleTopicStatus.IN_PROGRESS else ModuleTopicStatus.NEEDS_REVISION
                            onSetTopicStatus(topic.id, next, "")
                        },
                        modifier = Modifier.testTag("topic_flag_revision_btn")
                    )
                    SecondaryOutlinedButton(
                        text = if (isOnHold) "Resume" else "Hold",
                        icon = if (isOnHold) Icons.Default.PlayArrow else Icons.Default.PauseCircle,
                        onClick = {
                            val next = if (isOnHold) ModuleTopicStatus.IN_PROGRESS else ModuleTopicStatus.ON_HOLD
                            onSetTopicStatus(topic.id, next, "")
                        },
                        modifier = Modifier.testTag("topic_hold_btn")
                    )
                }
            }
        }

        // Sessions Strip
        if (topicSessions.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "Sessions in This Topic (${topicSessions.size})")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(topicSessions, key = { "td_sess_${it.day}" }) { s ->
                            HorizontalSessionMiniCard(
                                session = s,
                                uiState = uiState,
                                visual = topicVisual,
                                onOpen = { onOpenSessionDetail(s.day) },
                                onQuickDone = { onMarkSessionDone(s.day) }
                            )
                        }
                    }
                }
            }
        }

        // Practical Self-Check ("Can I do this?")
        item {
            ArchitecturalCard(
                borderColor = topicVisual.cardBorder,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.testTag("topic_self_check_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Self-Check · Can I do this?",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Tick skills you can do independently. Unchecked items feed your Revision List and never auto-complete the topic.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    PillBadge(
                        text = "$checkedCount/${selfCheckSkills.size}",
                        color = if (uncheckedCount == 0 && selfCheckSkills.isNotEmpty()) {
                            PrecisionAccents.Emerald
                        } else {
                            topicVisual.accent
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                ThinProgressBar(
                    progress = if (selfCheckSkills.isEmpty()) 0f else checkedCount.toFloat() / selfCheckSkills.size.toFloat(),
                    color = if (uncheckedCount == 0) PrecisionAccents.Emerald else topicVisual.accent
                )
                Spacer(modifier = Modifier.height(8.dp))

                selfCheckSkills.forEach { skill ->
                    val checked = skill.id in checkedSkillIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleSelfCheckSkill(topic.id, skill.id) }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("self_check_${skill.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleSelfCheckSkill(topic.id, skill.id) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = PrecisionAccents.Emerald,
                                uncheckedColor = MaterialTheme.colorScheme.outline
                            )
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = skill.statement,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (checked) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (uncheckedCount > 0 && (topicState?.selfCheckTouched == true || doneSessions > 0)) {
                    Spacer(modifier = Modifier.height(6.dp))
                    PillBadge(
                        text = "$uncheckedCount unchecked skill${if (uncheckedCount == 1) "" else "s"} tracked in Revision List",
                        color = PrecisionAccents.WarmOrange
                    )
                }
            }
        }

        // Topic-Specific Practice Questions
        item {
            SectionHeader(title = "Topic Questions (${topicQuestions.size})")
        }

        if (!uiState.questionsLoaded) {
            item {
                ArchitecturalCard(contentPadding = PaddingValues(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Loading questions for ${topic.name}…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else if (topicQuestions.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Quiz,
                    title = "No questions linked to this topic",
                    subtitle = "Use the self-check items above and your session exit checklist to verify mastery."
                )
            }
        } else {
            if (topicQuestions.size > 3) {
                item {
                    val filters = listOf("All", "Unattempted", "Revise", "Solved")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filters, key = { "qf_$it" }) { f ->
                            val active = questionFilter == f
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) topicVisual.accent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                border = BorderStroke(
                                    0.75.dp,
                                    if (active) topicVisual.accent else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { questionFilter = f }
                            ) {
                                Text(
                                    text = f,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            items(filteredQuestions, key = { "tq_${it.id}" }) { q ->
                val pState = uiState.practiceStates[q.id]?.status ?: PracticeStatus.NOT_STARTED
                ArchitecturalCard(
                    onClick = { selectedQuestion = q },
                    borderColor = when (pState) {
                        PracticeStatus.SOLVED -> PrecisionAccents.Emerald.copy(alpha = 0.4f)
                        PracticeStatus.NEEDS_REVISION -> PrecisionAccents.WarmOrange.copy(alpha = 0.4f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    },
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier.testTag("topic_question_card_${q.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (q.difficulty.isNotBlank()) {
                                PillBadge(
                                    text = q.difficulty,
                                    color = difficultyColorFor(q.difficulty)
                                )
                            }
                            if (q.type.isNotBlank()) {
                                PillBadge(text = q.type, color = topicVisual.accent)
                            }
                            if (q.estimatedMinutes > 0) {
                                PillBadge(
                                    text = "${q.estimatedMinutes}m",
                                    color = PrecisionAccents.SkyBlue,
                                    icon = Icons.Default.Schedule
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        PillBadge(
                            text = pState.label,
                            color = practiceStatusColor(pState)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    if (q.title.isNotBlank() && q.title != q.prompt) {
                        Text(
                            text = q.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                    }
                    Text(
                        text = q.prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Topic Project Ladder
        if (topicProjects.isNotEmpty()) {
            item { SectionHeader(title = "Topic Project Ladder (${topicProjects.size})") }
            items(topicProjects, key = { "tp_${it.id}" }) { tp ->
                ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                    PillBadge(text = tp.tier, color = PrecisionAccents.Violet)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(tp.title, style = MaterialTheme.typography.titleSmall)
                    if (tp.summary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tp.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    selectedQuestion?.let { q ->
        val pRecord = uiState.practiceStates[q.id]
        TopicQuestionReaderDialog(
            question = q,
            currentStatus = pRecord?.status ?: PracticeStatus.NOT_STARTED,
            initialNotes = pRecord?.notes.orEmpty(),
            accent = topicVisual.accent,
            onUpdatePractice = { st, notes -> onUpdatePracticeState(q.id, st, notes) },
            onDismiss = { selectedQuestion = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicQuestionReaderDialog(
    question: QuestionItem,
    currentStatus: PracticeStatus,
    initialNotes: String,
    accent: Color,
    onUpdatePractice: (PracticeStatus, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showHint by remember(question.id) { mutableStateOf(false) }
    var showApproach by remember(question.id) { mutableStateOf(false) }
    var notes by remember(question.id, initialNotes) { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = question.title.ifBlank { "Topic Question" },
                    style = MaterialTheme.typography.titleLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (question.difficulty.isNotBlank()) {
                        PillBadge(text = question.difficulty, color = difficultyColorFor(question.difficulty))
                    }
                    if (question.type.isNotBlank()) {
                        PillBadge(text = question.type, color = accent)
                    }
                    if (question.platform.isNotBlank()) {
                        PillBadge(text = question.platform, color = PrecisionAccents.Teal)
                    }
                    if (question.estimatedMinutes > 0) {
                        PillBadge(text = "${question.estimatedMinutes} min", color = PrecisionAccents.SkyBlue)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = question.prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (question.acceptanceCriteria.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.08f),
                        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.28f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "ACCEPTANCE CRITERIA",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent
                            )
                            Text(
                                text = question.acceptanceCriteria,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (question.hint.isNotBlank()) {
                    SecondaryOutlinedButton(
                        text = if (showHint) "Hide Hint" else "Show Hint",
                        icon = Icons.Default.Lightbulb,
                        onClick = { showHint = !showHint },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (showHint) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = question.hint,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                val approachText = listOf(question.how, question.answer)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString("\n\n")
                if (approachText.isNotBlank()) {
                    SecondaryOutlinedButton(
                        text = if (showApproach) "Hide Approach / Answer" else "Show Approach / Answer",
                        icon = if (showApproach) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        onClick = { showApproach = !showApproach },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (showApproach) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = PrecisionAccents.Emerald.copy(alpha = 0.09f),
                            border = BorderStroke(0.75.dp, PrecisionAccents.Emerald.copy(alpha = 0.30f))
                        ) {
                            Text(
                                text = approachText,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                if (question.url.isNotBlank()) {
                    TonalButton(
                        text = "Open External Problem",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        accentColor = PrecisionAccents.RoyalBlue,
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(question.url)))
                            } catch (_: Exception) {
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ArchitecturalDivider(verticalPadding = 4.dp)

                Text(
                    text = "PRACTICE STATUS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PracticeStatus.entries.forEach { st ->
                        val active = st == currentStatus
                        val col = practiceStatusColor(st)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) col else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(0.75.dp, if (active) col else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onUpdatePractice(st, notes) }
                        ) {
                            Text(
                                text = st.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Your approach or takeaway note") },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onUpdatePractice(currentStatus, notes)
                onDismiss()
            }) {
                Text("Save & Close")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

private fun difficultyColorFor(diff: String): Color = when (diff.lowercase().trim()) {
    "easy", "beginner" -> PrecisionAccents.Emerald
    "medium", "intermediate" -> PrecisionAccents.WarmOrange
    "hard", "advanced" -> PrecisionAccents.Coral
    else -> PrecisionAccents.RoyalBlue
}

private fun practiceStatusColor(status: PracticeStatus): Color = when (status) {
    PracticeStatus.SOLVED -> PrecisionAccents.Emerald
    PracticeStatus.ATTEMPTED -> PrecisionAccents.RoyalBlue
    PracticeStatus.NEEDS_REVISION -> PrecisionAccents.WarmOrange
    PracticeStatus.NOT_STARTED -> PrecisionAccents.NeutralGrey
}
