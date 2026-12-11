package io.github.impostor343.cseroadmap.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.ReminderSettings
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalDivider
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.PrimaryButton
import io.github.impostor343.cseroadmap.ui.components.RecessedSegmentedControl
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.SectionHeader
import io.github.impostor343.cseroadmap.ui.components.ThinProgressBar
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.theme.AccentPreset
import io.github.impostor343.cseroadmap.ui.theme.AppearanceSettings
import io.github.impostor343.cseroadmap.ui.theme.FontPreset
import io.github.impostor343.cseroadmap.ui.theme.FontScalePreset
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents
import io.github.impostor343.cseroadmap.ui.theme.ThemeMode
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun SettingsScreen(
    uiState: BytewiseUiState,
    onBack: () -> Unit,
    onUpdateAppearance: ((AppearanceSettings) -> AppearanceSettings) -> Unit,
    onSetDailyGoal: (Int) -> Unit,
    onUpdateReminders: (ReminderSettings) -> Unit,
    onSendTestReminder: () -> Unit,
    onSyncLumaNow: () -> Unit,
    onExportBackupFile: suspend () -> File,
    onRestoreBackupFromUri: (Uri) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = uiState.appearance
    val reminders = uiState.reminders
    val luma = uiState.lumaStatus
    val mono = LocalMonoFontFamily.current

    var backupMsg by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onUpdateReminders(reminders.copy(enabled = true))
        } else {
            backupMsg = "Notification permission denied — enable it in system settings for daily reminders."
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onRestoreBackupFromUri(uri)
        }
    }

    fun requestOrEnableReminders(enable: Boolean) {
        if (!enable) {
            onUpdateReminders(reminders.copy(enabled = false))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        onUpdateReminders(reminders.copy(enabled = true))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompactIconPillButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_btn")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "PREFERENCES",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("Settings & Sync", style = MaterialTheme.typography.headlineMedium)
                }
            }
        }

        // Live Appearance Preview Card
        item {
            ArchitecturalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("LIVE PREVIEW", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                    PillBadge(text = appearance.accentPreset.label, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Architectural Minimalist", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "${appearance.fontPreset.label} · ${appearance.themeMode.label} · ${appearance.fontScale.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                ThinProgressBar(progress = 0.68f, color = MaterialTheme.colorScheme.primary)
            }
        }

        // Theme Mode & Accent Presets (All 8)
        item {
            ArchitecturalCard {
                SectionHeader(title = "Theme & Accent")
                Spacer(modifier = Modifier.height(10.dp))
                RecessedSegmentedControl(
                    options = ThemeMode.entries.map { it.label },
                    selectedIndex = ThemeMode.entries.indexOf(appearance.themeMode),
                    onSelect = { idx ->
                        onUpdateAppearance { it.copy(themeMode = ThemeMode.entries[idx]) }
                    },
                    modifier = Modifier.testTag("theme_mode_segment")
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text("Accent Palette (${AccentPreset.entries.size} Presets · Solid & Blended)", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))

                AccentPreset.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { preset ->
                            val selected = preset == appearance.accentPreset
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onUpdateAppearance { it.copy(accentPreset = preset) } }
                                    .testTag("accent_${preset.id}"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    if (selected) 1.3.dp else 0.8.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(preset.lightPrimary))
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(preset.lightSecondary))
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(preset.lightTertiary))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = preset.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }

                ArchitecturalDivider(verticalPadding = 10.dp)
                SettingSwitchRow(
                    title = "Multi-Color Module Accents",
                    subtitle = "Distinct domain colours per module (custom per-module colours always apply)",
                    checked = appearance.multiColorAccents,
                    onCheckedChange = { v -> onUpdateAppearance { it.copy(multiColorAccents = v) } }
                )
                SettingSwitchRow(
                    title = "Blended Accent Tints",
                    subtitle = "Subtly harmonize card surfaces & borders with your secondary accent",
                    checked = appearance.blendedAccents,
                    onCheckedChange = { v -> onUpdateAppearance { it.copy(blendedAccents = v) } }
                )
            }
        }

        // Typography (All 10 Readable Font Presets + Font Scale + Motion)
        item {
            ArchitecturalCard {
                SectionHeader(title = "Typography (${FontPreset.entries.size} Fonts) & Motion")
                Spacer(modifier = Modifier.height(10.dp))

                FontPreset.entries.forEach { font ->
                    val selected = font == appearance.fontPreset
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onUpdateAppearance { it.copy(fontPreset = font) } }
                            .testTag("font_${font.id}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            0.8.dp,
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(font.label, style = MaterialTheme.typography.titleSmall)
                                Text(font.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (selected) {
                                PillBadge(text = "Active", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Font Scale", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                RecessedSegmentedControl(
                    options = FontScalePreset.entries.map { it.label },
                    selectedIndex = FontScalePreset.entries.indexOf(appearance.fontScale),
                    onSelect = { idx ->
                        onUpdateAppearance { it.copy(fontScale = FontScalePreset.entries[idx]) }
                    }
                )

                ArchitecturalDivider(verticalPadding = 10.dp)
                SettingSwitchRow(
                    title = "Compact Density",
                    subtitle = "Tighter vertical padding for dense lists",
                    checked = appearance.compactDensity,
                    onCheckedChange = { v -> onUpdateAppearance { it.copy(compactDensity = v) } }
                )
                SettingSwitchRow(
                    title = "Reduce Motion",
                    subtitle = "Disable crossfades and spring bounce animations",
                    checked = appearance.reducedMotion,
                    onCheckedChange = { v -> onUpdateAppearance { it.copy(reducedMotion = v) } }
                )
            }
        }

        // Luma Two-Way Offline Sync (v2)
        item {
            ArchitecturalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Luma Two-Way Sync", style = MaterialTheme.typography.titleMedium)
                    }
                    PillBadge(
                        text = if (luma.peerTrusted) "Connected" else "Waiting for Luma",
                        color = if (luma.peerTrusted) PrecisionAccents.Emerald else PrecisionAccents.WarmOrange
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Offline on-device binder IPC with io.github.impostor343.luma (v1 + v2). Completions, date-wise plans, notes, and reviews sync automatically without cloud servers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStatBox("Completed", "${luma.activeCount}", Modifier.weight(1f))
                    MiniStatBox("Planned", "${luma.plannedCount}", Modifier.weight(1f))
                    MiniStatBox("Pending", "${luma.pendingCount}", Modifier.weight(1f))
                    MiniStatBox("From Luma", "${luma.appliedInboundCount}", Modifier.weight(1f))
                }
                if (luma.lastError.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Last status note: ${luma.lastError}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                TonalButton(
                    text = "Sync with Luma Now",
                    icon = Icons.Default.Refresh,
                    onClick = onSyncLumaNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_luma_now_btn")
                )
            }
        }

        // Daily Goal Target & Reminders
        item {
            val goalOptions = listOf(1, 2, 3, 5)
            val goalIdx = goalOptions.indexOf(uiState.dailyGoalTarget).coerceAtLeast(0)
            ArchitecturalCard {
                SectionHeader(title = "Daily Study Goal")
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Target sessions per day tracked on your Home workspace capsule.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                RecessedSegmentedControl(
                    options = goalOptions.map { "$it / day" },
                    selectedIndex = goalIdx,
                    onSelect = { idx -> onSetDailyGoal(goalOptions[idx]) },
                    modifier = Modifier.testTag("settings_daily_goal_segment")
                )
                ArchitecturalDivider(verticalPadding = 12.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Daily Study Reminder", style = MaterialTheme.typography.titleMedium)
                    }
                    Switch(
                        checked = reminders.enabled,
                        onCheckedChange = { requestOrEnableReminders(it) }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format(Locale.US, "Scheduled time: %02d:%02d", reminders.hour, reminders.minute),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SecondaryOutlinedButton(
                            text = "-1h",
                            onClick = {
                                val nextH = (reminders.hour + 23) % 24
                                onUpdateReminders(reminders.copy(hour = nextH))
                            }
                        )
                        SecondaryOutlinedButton(
                            text = "+1h",
                            onClick = {
                                val nextH = (reminders.hour + 1) % 24
                                onUpdateReminders(reminders.copy(hour = nextH))
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                SecondaryOutlinedButton(
                    text = "Send Test Notification",
                    onClick = onSendTestReminder,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Backup & Restore
        item {
            ArchitecturalCard {
                SectionHeader(title = "Backup & Restore")
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Export a portable cse-roadmap-backup JSON archive or restore from a previous backup (automatically rotates Luma sync epoch).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (backupMsg != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(backupMsg!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        text = "Export JSON",
                        icon = Icons.Default.FileDownload,
                        onClick = {
                            scope.launch {
                                try {
                                    val file = onExportBackupFile()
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
                                    context.startActivity(Intent.createChooser(share, "Export Bytewise Backup"))
                                    backupMsg = "Exported ${file.name}"
                                } catch (ex: Exception) {
                                    backupMsg = "Export failed: ${ex.message}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryOutlinedButton(
                        text = "Restore JSON",
                        icon = Icons.Default.FileUpload,
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MiniStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    val mono = LocalMonoFontFamily.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = mono, fontWeight = FontWeight.Bold))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
