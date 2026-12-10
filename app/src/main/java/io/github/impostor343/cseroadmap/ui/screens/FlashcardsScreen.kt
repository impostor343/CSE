package io.github.impostor343.cseroadmap.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.FlashcardItem
import io.github.impostor343.cseroadmap.data.PracticeStatus
import io.github.impostor343.cseroadmap.data.TitleShortener
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.EmptyStateCard
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.PrimaryButton
import io.github.impostor343.cseroadmap.ui.components.RecessedSegmentedControl
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.ThinProgressBar
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.components.rememberModuleVisual
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.LocalReducedMotion
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents
import kotlinx.coroutines.launch

@Composable
fun FlashcardsScreen(
    uiState: BytewiseUiState,
    onEnsureQuestionsLoaded: () -> Unit,
    onBack: () -> Unit,
    onUpdatePracticeState: (String, PracticeStatus, String?) -> Unit,
    onOpenSessionDetail: (Int) -> Unit
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { onEnsureQuestionsLoaded() }

    var filterTab by rememberSaveable { mutableIntStateOf(0) } // 0 Module, 1 Revision, 2 My Notes, 3 Mix
    var shuffleSeed by rememberSaveable { mutableIntStateOf(0) }
    var reviewedCount by rememberSaveable { mutableIntStateOf(0) }
    val flippedMap = remember { mutableStateMapOf<String, Boolean>() }
    val mono = LocalMonoFontFamily.current
    val scope = rememberCoroutineScope()

    val activeSession = uiState.curriculum.session(uiState.activeDay)

    val deck: List<FlashcardItem> = remember(
        filterTab,
        shuffleSeed,
        uiState.questions,
        uiState.practiceStates,
        uiState.sessionStates,
        uiState.revisionDue,
        activeSession
    ) {
        val list = when (filterTab) {
            0 -> {
                val modId = activeSession?.moduleId.orEmpty()
                val modQs = uiState.questions.filter { it.moduleId == modId }.take(25).map { q ->
                    FlashcardItem(
                        id = "q_${q.id}",
                        sourceType = "question",
                        questionId = q.id,
                        moduleId = q.moduleId,
                        badge = "${q.topicName.ifBlank { q.moduleName }} · ${q.difficulty}",
                        front = q.prompt,
                        back = q.answer.ifBlank { q.hint.ifBlank { "Explain the concept, complexity, and edge cases in your own words." } }
                    )
                }
                val modSessions = uiState.curriculum.sessionsByModule[modId].orEmpty()
                    .filter { it.exitCheck.isNotBlank() || !uiState.sessionStates[it.day]?.summary.isNullOrBlank() }
                    .take(10)
                    .map { s ->
                        val st = uiState.sessionStates[s.day]
                        FlashcardItem(
                            id = "s_${s.day}",
                            sourceType = "session",
                            day = s.day,
                            moduleId = s.moduleId,
                            badge = "${s.moduleName} · Exit Check",
                            front = "Explain: ${TitleShortener.shorten(s.title, 90)}",
                            back = buildString {
                                if (!st?.summary.isNullOrBlank()) appendLine("Your summary: ${st?.summary}")
                                if (!st?.whatClicked.isNullOrBlank()) appendLine("What clicked: ${st?.whatClicked}")
                                if (s.exitCheck.isNotBlank()) appendLine("Exit check:\n${s.exitCheck}")
                            }.trim()
                        )
                    }
                modQs + modSessions
            }
            1 -> {
                val revQs = uiState.questions
                    .filter { uiState.practiceStates[it.id]?.status == PracticeStatus.NEEDS_REVISION }
                    .map { q ->
                        FlashcardItem(
                            id = "q_${q.id}",
                            sourceType = "question",
                            questionId = q.id,
                            moduleId = q.moduleId,
                            badge = "Revise · ${q.moduleName}",
                            front = q.prompt,
                            back = q.answer.ifBlank { q.hint.ifBlank { "Review your notes and re-solve from scratch." } }
                        )
                    }
                val revSessions = uiState.revisionDue.map { rev ->
                    val st = uiState.sessionStates[rev.day]
                    FlashcardItem(
                        id = "s_${rev.day}",
                        sourceType = "session",
                        day = rev.day,
                        moduleId = rev.session.moduleId,
                        badge = "${rev.session.moduleName} · ${rev.reason}",
                        front = rev.session.title,
                        back = buildString {
                            if (!st?.summary.isNullOrBlank()) appendLine(st?.summary)
                            if (!st?.notes.isNullOrBlank()) appendLine(st?.notes)
                            if (rev.session.exitCheck.isNotBlank()) appendLine("Exit check:\n${rev.session.exitCheck}")
                            if (isEmpty()) append(rev.session.task.ifBlank { "Recall key takeaways from this session." })
                        }.trim()
                    )
                }
                revQs + revSessions
            }
            2 -> {
                uiState.sessionStates.values
                    .filter { it.summary.isNotBlank() || it.notes.isNotBlank() || it.whatClicked.isNotBlank() }
                    .sortedByDescending { it.updatedAt }
                    .take(40)
                    .mapNotNull { rec ->
                        val s = uiState.curriculum.session(rec.day) ?: return@mapNotNull null
                        FlashcardItem(
                            id = "note_${rec.day}",
                            sourceType = "session",
                            day = rec.day,
                            moduleId = s.moduleId,
                            badge = "My Notes · ${s.moduleName}",
                            front = s.title,
                            back = buildString {
                                if (rec.summary.isNotBlank()) appendLine("Summary: ${rec.summary}")
                                if (rec.whatClicked.isNotBlank()) appendLine("What clicked: ${rec.whatClicked}")
                                if (rec.confusion.isNotBlank()) appendLine("Watch out: ${rec.confusion}")
                                if (rec.notes.isNotBlank()) appendLine("Notes: ${rec.notes}")
                            }.trim()
                        )
                    }
            }
            else -> {
                val rnd = java.util.Random((shuffleSeed + 17).toLong())
                uiState.questions.shuffled(rnd).take(30).map { q ->
                    FlashcardItem(
                        id = "q_${q.id}",
                        sourceType = "question",
                        questionId = q.id,
                        moduleId = q.moduleId,
                        badge = "${q.moduleName} · ${q.difficulty}",
                        front = q.prompt,
                        back = q.answer.ifBlank { q.hint.ifBlank { "Talk through the answer aloud in 3 crisp points." } }
                    )
                }
            }
        }
        if (shuffleSeed > 0 && filterTab != 3) {
            list.shuffled(java.util.Random(shuffleSeed.toLong()))
        } else {
            list
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 8.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                CompactIconPillButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier.testTag("flashcards_back_btn")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "CONCEPT FLASHCARDS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = PrecisionAccents.Violet
                    )
                    Text(
                        text = "3D Recall Deck",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                PillBadge(text = "$reviewedCount reviewed", color = PrecisionAccents.Emerald)
                CompactIconPillButton(
                    icon = Icons.Default.Shuffle,
                    contentDescription = "Shuffle deck",
                    onClick = {
                        flippedMap.clear()
                        shuffleSeed++
                    },
                    tint = PrecisionAccents.Violet
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            RecessedSegmentedControl(
                options = listOf("Module", "Revision", "My Notes", "Random"),
                selectedIndex = filterTab,
                onSelect = {
                    filterTab = it
                    flippedMap.clear()
                },
                modifier = Modifier.testTag("flashcards_filter_segment")
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (!uiState.questionsLoaded && (filterTab == 0 || filterTab == 3)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                ArchitecturalCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Preparing flashcard deck…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            return
        }

        if (deck.isEmpty()) {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                EmptyStateCard(
                    icon = Icons.Default.Style,
                    title = "No cards in this deck yet",
                    subtitle = when (filterTab) {
                        1 -> "Nothing is marked for revision right now. Great job!"
                        2 -> "Save notes or summaries on any session to automatically turn them into personal flashcards."
                        else -> "Switch to Random Mix to drill across all 2,547 questions."
                    },
                    actionLabel = "Try Random Mix",
                    onActionClick = { filterTab = 3 }
                )
            }
            return
        }

        val pagerState = rememberPagerState(initialPage = 0, pageCount = { deck.size })
        val currentIdx = pagerState.currentPage.coerceIn(0, deck.lastIndex)
        val currentCard = deck[currentIdx]
        val progress = (currentIdx + 1).toFloat() / deck.size.toFloat()

        // Progress bar
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tap card to flip · Swipe for next",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${currentIdx + 1} / ${deck.size}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            ThinProgressBar(progress = progress, color = PrecisionAccents.Violet)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Swipeable 3D Flip Deck
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 18.dp),
            pageSpacing = 12.dp,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("flashcards_pager")
        ) { page ->
            val card = deck[page]
            val flipped = flippedMap[card.id] == true
            FlipFlashcard(
                card = card,
                uiState = uiState,
                flipped = flipped,
                onToggleFlip = { flippedMap[card.id] = !flipped }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Action Bar below card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryOutlinedButton(
                    text = "Needs Review",
                    icon = Icons.Default.Refresh,
                    onClick = {
                        currentCard.questionId?.let { qid ->
                            onUpdatePracticeState(qid, PracticeStatus.NEEDS_REVISION, null)
                        }
                        reviewedCount++
                        scope.launch {
                            if (currentIdx < deck.lastIndex) {
                                pagerState.animateScrollToPage(currentIdx + 1)
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("flashcard_revise_btn")
                )
                PrimaryButton(
                    text = "Got It",
                    icon = Icons.Default.Check,
                    containerColor = PrecisionAccents.Emerald,
                    contentColor = Color.White,
                    onClick = {
                        currentCard.questionId?.let { qid ->
                            onUpdatePracticeState(qid, PracticeStatus.SOLVED, null)
                        }
                        reviewedCount++
                        scope.launch {
                            if (currentIdx < deck.lastIndex) {
                                pagerState.animateScrollToPage(currentIdx + 1)
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("flashcard_got_it_btn")
                )
            }
            if (currentCard.day != null) {
                TonalButton(
                    text = "Open Day ${currentCard.day} Session",
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    onClick = { onOpenSessionDetail(currentCard.day) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun FlipFlashcard(
    card: FlashcardItem,
    uiState: BytewiseUiState,
    flipped: Boolean,
    onToggleFlip: () -> Unit
) {
    val visual = rememberModuleVisual(card.moduleId, uiState.curriculum)
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current.density

    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else 360,
            easing = FastOutSlowInEasing
        ),
        label = "flashcard_flip"
    )
    val showingBack = if (reducedMotion) flipped else rotation > 90f

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .heightIn(min = 280.dp)
            .graphicsLayer {
                if (!reducedMotion) {
                    rotationY = rotation
                    cameraDistance = 12f * density
                }
            }
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onToggleFlip)
            .testTag("flashcard_surface_${card.id}"),
        shape = RoundedCornerShape(24.dp),
        color = visual.cardSurface,
        border = BorderStroke(1.dp, visual.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!reducedMotion && showingBack) {
                        rotationY = 180f
                    }
                }
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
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
                    Text(
                        text = card.badge,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = visual.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PillBadge(
                    text = if (showingBack) "ANSWER" else "PROMPT",
                    color = if (showingBack) PrecisionAccents.Emerald else visual.accent
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                if (!showingBack) {
                    Text(
                        text = card.front,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Text(
                        text = card.back,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.FlipCameraAndroid,
                    contentDescription = null,
                    tint = visual.accent.copy(alpha = 0.8f),
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showingBack) "Tap to flip back to prompt" else "Tap anywhere on card to reveal answer",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
