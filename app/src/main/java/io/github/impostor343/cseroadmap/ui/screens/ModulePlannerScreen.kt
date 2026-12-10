package io.github.impostor343.cseroadmap.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.DateUtils
import io.github.impostor343.cseroadmap.data.ModulePlanRecord
import io.github.impostor343.cseroadmap.data.PlanDateEntry
import io.github.impostor343.cseroadmap.data.PlannerLogic
import io.github.impostor343.cseroadmap.data.TitleShortener
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.PrimaryButton
import io.github.impostor343.cseroadmap.ui.components.RecessedSegmentedControl
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.SectionHeader
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModulePlannerScreen(
    moduleId: String,
    uiState: BytewiseUiState,
    onBack: () -> Unit,
    onSavePlan: (ModulePlanRecord) -> Unit,
    onDeletePlan: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val module = uiState.curriculum.module(moduleId)
    if (module == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            CompactIconPillButton(icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", onClick = onBack)
            Spacer(modifier = Modifier.height(12.dp))
            Text("Module not found.", style = MaterialTheme.typography.titleMedium)
        }
        return
    }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val mono = LocalMonoFontFamily.current
    val moduleSessions = remember(moduleId, uiState.curriculum) {
        uiState.curriculum.sessionsByModule[moduleId].orEmpty().sortedBy { it.day }
    }
    val savedPlan = uiState.modulePlans[moduleId]

    var modeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Manual Builder, 1 = AI & JSON

    // Manual builder settings & working draft
    var startDate by remember(moduleId) { mutableStateOf(savedPlan?.startDate ?: DateUtils.todayIso()) }
    var sessionsPerDay by remember(moduleId) { mutableIntStateOf(1) }
    var skipWeekends by remember(moduleId) { mutableStateOf(false) }
    var includeCompleted by remember(moduleId) { mutableStateOf(false) }
    var includeHeld by remember(moduleId) { mutableStateOf(false) }

    var draftPlan by remember(moduleId, savedPlan?.updatedAt) {
        mutableStateOf(
            savedPlan ?: PlannerLogic.buildManualPlan(
                module = module,
                sessions = moduleSessions,
                uiState = uiState,
                config = PlannerLogic.ManualPlanConfig(startDate = DateUtils.todayIso(), sessionsPerDay = 1)
            )
        )
    }

    var addAssignmentDay by remember { mutableStateOf<Int?>(null) }
    var editFocusEntry by remember { mutableStateOf<PlanDateEntry?>(null) }

    // AI / JSON state
    var aiPace by remember { mutableStateOf("1–2 sessions/day, lighter on weekends") }
    var aiConstraints by remember { mutableStateOf("") }
    var pastedJson by remember { mutableStateOf("") }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (!text.isNullOrBlank()) {
                    val parsed = PlannerLogic.parseAiOrJsonPlan(text, module, uiState.curriculum)
                    parsed.onSuccess { plan ->
                        draftPlan = plan
                        onSavePlan(plan)
                        feedbackMsg = "Imported ${plan.entries.sumOf { it.days.size }} scheduled sessions."
                    }.onFailure { err ->
                        feedbackMsg = err.message
                    }
                }
            } catch (ex: Exception) {
                feedbackMsg = "Import failed: ${ex.message}"
            }
        }
    }

    val scheduledDaysSet = remember(draftPlan) {
        draftPlan.entries.flatMap { it.days }.toSet()
    }
    val unscheduledSessions = remember(moduleSessions, scheduledDaysSet) {
        moduleSessions.filter { it.day !in scheduledDaysSet }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                CompactIconPillButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DATE-WISE PLANNER",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = module.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (savedPlan != null) {
                CompactIconPillButton(
                    icon = Icons.Default.Delete,
                    contentDescription = "Delete plan",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = {
                        onDeletePlan(moduleId)
                        onBack()
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        RecessedSegmentedControl(
            options = listOf("Manual Builder", "AI Prompt & JSON"),
            selectedIndex = modeTab,
            onSelect = { modeTab = it },
            modifier = Modifier.testTag("planner_mode_segment")
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (feedbackMsg != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Text(
                    text = feedbackMsg!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        if (modeTab == 0) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Auto-Distribution Controls Card
                item {
                    ArchitecturalCard {
                        SectionHeader(title = "Manual Schedule Generator")
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text("Start date (YYYY-MM-DD)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sessions per day", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                (1..4).forEach { count ->
                                    val selected = sessionsPerDay == count
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { sessionsPerDay = count },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = "$count",
                                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = mono),
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        ToggleRow("Skip weekends (Sat/Sun)", skipWeekends) { skipWeekends = it }
                        ToggleRow("Include completed sessions", includeCompleted) { includeCompleted = it }
                        ToggleRow("Include on-hold / skipped", includeHeld) { includeHeld = it }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TonalButton(
                                text = "Build Draft",
                                icon = Icons.Default.AutoFixHigh,
                                onClick = {
                                    draftPlan = PlannerLogic.buildManualPlan(
                                        module = module,
                                        sessions = moduleSessions,
                                        uiState = uiState,
                                        config = PlannerLogic.ManualPlanConfig(
                                            startDate = startDate,
                                            sessionsPerDay = sessionsPerDay,
                                            skipWeekends = skipWeekends,
                                            includeCompleted = includeCompleted,
                                            includeHeldOrSkipped = includeHeld
                                        )
                                    )
                                    feedbackMsg = "Generated ${draftPlan.entries.size} date blocks (${draftPlan.entries.sumOf { it.days.size }} sessions)."
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("manual_build_draft_btn")
                            )
                            PrimaryButton(
                                text = "Save Plan",
                                icon = Icons.Default.Save,
                                onClick = {
                                    onSavePlan(draftPlan)
                                    feedbackMsg = "Plan saved and synced to Luma."
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("manual_save_plan_btn")
                            )
                        }

                        if (draftPlan.entries.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Shift all dates:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                listOf(-1 to "-1d", 1 to "+1d", 7 to "+7d").forEach { (delta, lbl) ->
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9.dp))
                                            .clickable { draftPlan = PlannerLogic.shiftPlan(draftPlan, delta) },
                                        shape = RoundedCornerShape(9.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Unscheduled Sessions Pool (2-tap assign to any date)
                if (unscheduledSessions.isNotEmpty()) {
                    item {
                        ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                            SectionHeader(title = "Unscheduled Sessions (${unscheduledSessions.size})")
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tap any session chip below to assign it to a specific calendar date.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                unscheduledSessions.take(24).forEach { s ->
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { addAssignmentDay = s.day },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = TitleShortener.shorten(s.title, 26),
                                                style = MaterialTheme.typography.labelMedium,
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

                // Date-by-Date Schedule Preview & Editor
                item {
                    SectionHeader(
                        title = "Schedule (${draftPlan.entries.size} dates · ${draftPlan.entries.sumOf { it.days.size }} sessions)"
                    )
                }

                items(draftPlan.entries, key = { it.date }) { entry ->
                    ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = DateUtils.formatHumanDate(entry.date),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = entry.focus.ifBlank { "Tap focus to add note" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { editFocusEntry = entry }
                                )
                            }
                            PillBadge(text = "${entry.days.size} sess", color = PrecisionAccents.Violet)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        entry.days.forEach { day ->
                            val s = uiState.curriculum.session(day)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = TitleShortener.shorten(s?.title ?: "Session", 52),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row {
                                    TextButton(onClick = { addAssignmentDay = day }) {
                                        Text("Move", style = MaterialTheme.typography.labelSmall)
                                    }
                                    IconButton(
                                        onClick = {
                                            draftPlan = PlannerLogic.removeDayFromPlan(draftPlan, day)
                                                ?: draftPlan.copy(entries = emptyList())
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Remove session",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // AI Prompt & JSON Tab
            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    ArchitecturalCard {
                        SectionHeader(title = "1. Copy Compact AI Prompt")
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = aiPace,
                            onValueChange = { aiPace = it },
                            label = { Text("Preferred pace") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = aiConstraints,
                            onValueChange = { aiConstraints = it },
                            label = { Text("Exam dates / off-days (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        PrimaryButton(
                            text = "Copy Prompt for ChatGPT / Claude",
                            icon = Icons.Default.ContentCopy,
                            onClick = {
                                val prompt = PlannerLogic.buildAiPrompt(
                                    module = module,
                                    sessions = moduleSessions,
                                    uiState = uiState,
                                    startDate = startDate,
                                    targetPace = aiPace,
                                    constraints = aiConstraints
                                )
                                clipboard.setText(AnnotatedString(prompt))
                                feedbackMsg = "Prompt copied (${prompt.length} chars). Paste it into your AI assistant."
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                item {
                    ArchitecturalCard {
                        SectionHeader(title = "2. Paste AI Reply or Import .JSON")
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = pastedJson,
                            onValueChange = { pastedJson = it },
                            label = { Text("Paste AI JSON response here") },
                            minLines = 5,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PrimaryButton(
                                text = "Parse & Save",
                                icon = Icons.Default.Save,
                                onClick = {
                                    PlannerLogic.parseAiOrJsonPlan(pastedJson, module, uiState.curriculum)
                                        .onSuccess { plan ->
                                            draftPlan = plan
                                            onSavePlan(plan)
                                            feedbackMsg = "Saved AI plan (${plan.entries.sumOf { it.days.size }} sessions)."
                                            modeTab = 0
                                        }
                                        .onFailure { err ->
                                            feedbackMsg = err.message
                                        }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SecondaryOutlinedButton(
                                text = "Import .JSON",
                                icon = Icons.Default.FileUpload,
                                onClick = { jsonImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item {
                    ArchitecturalCard {
                        SectionHeader(title = "3. Export Current Plan")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Share or archive this module's date-wise schedule as a portable .json file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TonalButton(
                            text = "Export Plan .JSON",
                            icon = Icons.Default.FileDownload,
                            onClick = {
                                try {
                                    val json = PlannerLogic.exportPlanJson(draftPlan)
                                    val dir = File(context.cacheDir, "plans").apply { mkdirs() }
                                    val file = File(dir, "bytewise-plan-${module.id}.json")
                                    file.writeText(json, Charsets.UTF_8)
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Export Bytewise Plan"))
                                } catch (ex: Exception) {
                                    feedbackMsg = "Export failed: ${ex.message}"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    addAssignmentDay?.let { targetDay ->
        val currentEntryDate = draftPlan.entries.firstOrNull { targetDay in it.days }?.date
        QuickScheduleDateDialog(
            day = targetDay,
            currentDate = currentEntryDate,
            onDismiss = { addAssignmentDay = null },
            onConfirm = { date, focus ->
                draftPlan = PlannerLogic.assignDayToDate(draftPlan, module, targetDay, date, focus)
                addAssignmentDay = null
            }
        )
    }

    editFocusEntry?.let { entry ->
        var text by remember(entry.date) { mutableStateOf(entry.focus) }
        AlertDialog(
            onDismissRequest = { editFocusEntry = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Focus for ${DateUtils.formatShortDate(entry.date)}", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Day focus note") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val updatedEntries = draftPlan.entries.map {
                        if (it.date == entry.date) it.copy(focus = text.trim()) else it
                    }
                    draftPlan = draftPlan.copy(entries = updatedEntries)
                    editFocusEntry = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editFocusEntry = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
