package io.github.impostor343.cseroadmap.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.impostor343.cseroadmap.data.CurriculumData
import io.github.impostor343.cseroadmap.data.ProjectItem
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.ui.theme.LocalAccentPreset
import io.github.impostor343.cseroadmap.ui.theme.LocalBlendedAccents
import io.github.impostor343.cseroadmap.ui.theme.LocalModuleCustomColors
import io.github.impostor343.cseroadmap.ui.theme.LocalMultiColorAccents
import io.github.impostor343.cseroadmap.ui.theme.ModuleColorSwatch
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents

/**
 * Semantic color & icon bundle for any Module, Topic, Category, or Project card.
 * Keeps Architectural Minimalist discipline (crisp tinted surface + hairline accent border)
 * while giving every domain and project its unmistakable identity.
 */
data class CategoryVisual(
    val icon: ImageVector,
    val accent: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val badgeBg: Color
)

object BytewiseIconsAndColors {

    fun iconForKey(key: String?): ImageVector = when (key?.lowercase()?.trim()) {
        "branch", "git" -> Icons.Default.AccountTree
        "code", "java", "compiler" -> Icons.Default.Code
        "box", "oop" -> Icons.Default.ViewInAr
        "layers", "collections" -> Icons.Default.Layers
        "shield", "security" -> Icons.Default.Security
        "check", "testing" -> Icons.Default.CheckCircle
        "network", "dsa", "graph" -> Icons.Default.Hub
        "database", "sql", "dbms" -> Icons.Default.Storage
        "globe", "web", "http" -> Icons.Default.Public
        "server", "backend", "spring" -> Icons.Default.Dns
        "monitor", "frontend", "react" -> Icons.Default.DesktopWindows
        "briefcase", "career", "portfolio" -> Icons.Default.Work
        "target", "algo", "problem" -> Icons.Default.TrackChanges
        "cpu", "os", "systems", "jvm" -> Icons.Default.Memory
        "gear", "python", "automation" -> Icons.Default.Settings
        "sitemap", "architecture", "system-design" -> Icons.Default.Architecture
        "cloud", "docker", "devops" -> Icons.Default.Cloud
        "chart", "data", "ml", "ai" -> Icons.AutoMirrored.Filled.ShowChart
        "users", "oss", "team" -> Icons.Default.Groups
        "flag", "capstone", "milestone" -> Icons.Default.Flag
        "palette", "design", "cms" -> Icons.Default.Palette
        "list", "array" -> Icons.AutoMirrored.Filled.FormatListBulleted
        "file", "io", "docs" -> Icons.Default.Description
        "search", "debug" -> Icons.Default.Search
        "book", "study" -> Icons.AutoMirrored.Filled.MenuBook
        else -> Icons.AutoMirrored.Filled.MenuBook
    }

    /**
     * Distinct, consistent accent per module icon domain (and index fallback) so modules & topics
     * carry clear semantic color across Home, Modules, Plan, Practice, Progress, and Search.
     */
    fun accentForModule(
        moduleId: String,
        iconKey: String,
        multiColor: Boolean,
        fallbackPrimary: Color,
        customColorId: String? = null,
        isDark: Boolean = false
    ): Color {
        val custom = ModuleColorSwatch.fromId(customColorId)
        if (custom != null) return custom.resolve(isDark)
        if (!multiColor) return fallbackPrimary
        return when (iconKey.lowercase()) {
            "branch" -> PrecisionAccents.Coral
            "code" -> PrecisionAccents.RoyalBlue
            "box" -> PrecisionAccents.Violet
            "layers" -> PrecisionAccents.SkyBlue
            "shield" -> PrecisionAccents.Danger
            "check" -> PrecisionAccents.Emerald
            "network" -> PrecisionAccents.Violet
            "database" -> PrecisionAccents.Teal
            "globe" -> PrecisionAccents.SkyBlue
            "server" -> PrecisionAccents.RoyalBlue
            "monitor" -> PrecisionAccents.SoftPink
            "briefcase" -> PrecisionAccents.WarmOrange
            "target" -> PrecisionAccents.Coral
            "cpu" -> PrecisionAccents.Amber
            "gear" -> PrecisionAccents.Emerald
            "sitemap" -> PrecisionAccents.Violet
            "cloud" -> PrecisionAccents.SkyBlue
            "chart" -> PrecisionAccents.Teal
            "users" -> PrecisionAccents.SoftPink
            "flag" -> PrecisionAccents.WarmOrange
            "palette" -> PrecisionAccents.SoftPink
            else -> {
                val num = Regex("\\d+").find(moduleId)?.value?.toIntOrNull() ?: moduleId.hashCode()
                PrecisionAccents.forIndex(num, true, fallbackPrimary)
            }
        }
    }

    /**
     * Unique semantic icon + signature color for every project in the 25-project catalogue.
     */
    fun projectIconAndAccent(
        project: ProjectItem,
        index: Int,
        multiColor: Boolean,
        fallbackPrimary: Color
    ): Pair<ImageVector, Color> {
        val n = project.name.lowercase()
        val icon = when {
            "guess" in n || "game" in n -> Icons.Default.SportsEsports
            "bank" in n || "finance" in n || "ledger" in n || "wallet" in n -> Icons.Default.AccountBalance
            "library" in n || "book" in n -> Icons.Default.LocalLibrary
            "inventory" in n || "warehouse" in n || "stock" in n -> Icons.Default.Inventory2
            "task" in n || "todo" in n || "tracker" in n -> Icons.Default.TaskAlt
            "android" in n || "semester" in n || "planner" in n || "mobile" in n -> Icons.Default.Android
            "chat" in n || "messag" in n || "social" in n -> Icons.AutoMirrored.Filled.Chat
            "commerce" in n || "shop" in n || "store" in n || "order" in n -> Icons.Default.ShoppingCart
            "api" in n || "rest" in n || "gateway" in n -> Icons.Default.Api
            "cloud" in n || "deploy" in n || "docker" in n || "ci" in n -> Icons.Default.Cloud
            "security" in n || "auth" in n || "vault" in n || "crypto" in n -> Icons.Default.Lock
            "search" in n || "index" in n || "crawler" in n -> Icons.Default.Search
            "db" in n || "sql" in n || "database" in n || "cache" in n -> Icons.Default.Storage
            "os" in n || "shell" in n || "cli" in n || "terminal" in n -> Icons.Default.Terminal
            "ml" in n || "ai" in n || "predict" in n || "analytics" in n -> Icons.Default.Analytics
            "compiler" in n || "interpreter" in n || "parser" in n -> Icons.Default.Code
            "monitor" in n || "metric" in n || "perf" in n || "load" in n -> Icons.Default.Speed
            "distributed" in n || "queue" in n || "broker" in n -> Icons.Default.Hub
            "portfolio" in n || "cms" in n || "web" in n -> Icons.Default.Public
            "capstone" in n || "saas" in n || "platform" in n -> Icons.Default.RocketLaunch
            "calendar" in n || "booking" in n || "schedul" in n -> Icons.Default.CalendarMonth
            "student" in n || "course" in n || "exam" in n -> Icons.Default.School
            "plugin" in n || "extension" in n -> Icons.Default.Extension
            "auto" in n || "bot" in n || "workflow" in n -> Icons.Default.AutoAwesome
            else -> Icons.Default.Build
        }

        val accent = if (!multiColor) {
            fallbackPrimary
        } else {
            when {
                "guess" in n || "game" in n -> PrecisionAccents.RoyalBlue
                "bank" in n || "finance" in n -> PrecisionAccents.Emerald
                "library" in n || "book" in n -> PrecisionAccents.Violet
                "inventory" in n || "stock" in n -> PrecisionAccents.WarmOrange
                "task" in n || "api" in n -> PrecisionAccents.Teal
                "android" in n || "semester" in n || "planner" in n -> PrecisionAccents.SoftPink
                "security" in n || "auth" in n -> PrecisionAccents.Danger
                "cloud" in n || "docker" in n -> PrecisionAccents.SkyBlue
                "commerce" in n || "shop" in n -> PrecisionAccents.Coral
                "ml" in n || "ai" in n || "analytics" in n -> PrecisionAccents.Lavender
                else -> PrecisionAccents.forIndex(index, true, fallbackPrimary)
            }
        }
        return icon to accent
    }

    fun statusAccent(status: SessionStatus, fallback: Color): Color = when (status) {
        SessionStatus.COMPLETED -> PrecisionAccents.Emerald
        SessionStatus.IN_PROGRESS -> PrecisionAccents.RoyalBlue
        SessionStatus.ON_HOLD -> PrecisionAccents.WarmOrange
        SessionStatus.SKIPPED -> PrecisionAccents.NeutralGrey
        SessionStatus.NOT_STARTED -> fallback
    }
}

@Composable
fun rememberModuleVisual(
    moduleId: String,
    curriculum: CurriculumData
): CategoryVisual {
    val multiColor = LocalMultiColorAccents.current
    val blended = LocalBlendedAccents.current || LocalAccentPreset.current.isBlended
    val customColors = LocalModuleCustomColors.current
    val surface = MaterialTheme.colorScheme.surface
    val secondary = MaterialTheme.colorScheme.secondary
    val isDark = surface.luminance() < 0.25f
    val iconKey = curriculum.moduleIconKey(moduleId)
    val accent = BytewiseIconsAndColors.accentForModule(
        moduleId = moduleId,
        iconKey = iconKey,
        multiColor = multiColor,
        fallbackPrimary = MaterialTheme.colorScheme.primary,
        customColorId = customColors[moduleId],
        isDark = isDark
    )
    val tintSource = if (blended) lerp(accent, secondary, 0.14f) else accent
    val tintAlpha = if (isDark) 0.09f else 0.048f
    val cardSurface = tintSource.copy(alpha = tintAlpha).compositeOver(surface)
    val cardBorder = tintSource.copy(alpha = if (isDark) 0.34f else 0.26f)
    val badgeBg = accent.copy(alpha = if (isDark) 0.18f else 0.12f)
    return CategoryVisual(
        icon = BytewiseIconsAndColors.iconForKey(iconKey),
        accent = accent,
        cardSurface = cardSurface,
        cardBorder = cardBorder,
        badgeBg = badgeBg
    )
}

@Composable
fun rememberTopicVisual(
    topicId: String,
    moduleId: String,
    curriculum: CurriculumData
): CategoryVisual {
    val multiColor = LocalMultiColorAccents.current
    val blended = LocalBlendedAccents.current || LocalAccentPreset.current.isBlended
    val customColors = LocalModuleCustomColors.current
    val surface = MaterialTheme.colorScheme.surface
    val secondary = MaterialTheme.colorScheme.secondary
    val isDark = surface.luminance() < 0.25f
    val iconKey = curriculum.topicIconKey(topicId, moduleId)
    val accent = BytewiseIconsAndColors.accentForModule(
        moduleId = moduleId,
        iconKey = iconKey,
        multiColor = multiColor,
        fallbackPrimary = MaterialTheme.colorScheme.secondary,
        customColorId = customColors[moduleId],
        isDark = isDark
    )
    val tintSource = if (blended) lerp(accent, secondary, 0.12f) else accent
    val tintAlpha = if (isDark) 0.085f else 0.042f
    return CategoryVisual(
        icon = BytewiseIconsAndColors.iconForKey(iconKey),
        accent = accent,
        cardSurface = tintSource.copy(alpha = tintAlpha).compositeOver(surface),
        cardBorder = tintSource.copy(alpha = if (isDark) 0.30f else 0.24f),
        badgeBg = accent.copy(alpha = if (isDark) 0.17f else 0.11f)
    )
}

@Composable
fun rememberProjectVisual(
    project: ProjectItem,
    index: Int
): CategoryVisual {
    val multiColor = LocalMultiColorAccents.current
    val blended = LocalBlendedAccents.current || LocalAccentPreset.current.isBlended
    val surface = MaterialTheme.colorScheme.surface
    val secondary = MaterialTheme.colorScheme.secondary
    val isDark = surface.luminance() < 0.25f
    val (icon, accent) = BytewiseIconsAndColors.projectIconAndAccent(
        project = project,
        index = index,
        multiColor = multiColor,
        fallbackPrimary = MaterialTheme.colorScheme.primary
    )
    val tintSource = if (blended) lerp(accent, secondary, 0.12f) else accent
    val tintAlpha = if (isDark) 0.09f else 0.05f
    return CategoryVisual(
        icon = icon,
        accent = accent,
        cardSurface = tintSource.copy(alpha = tintAlpha).compositeOver(surface),
        cardBorder = tintSource.copy(alpha = if (isDark) 0.35f else 0.27f),
        badgeBg = accent.copy(alpha = if (isDark) 0.18f else 0.12f)
    )
}

/**
 * Crisp architectural icon emblem for modules, topics, and projects.
 */
@Composable
fun CategoryIconBadge(
    icon: ImageVector,
    accent: Color,
    contentDescription: String? = null,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(cornerRadius),
        color = accent.copy(alpha = 0.13f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.30f)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = accent,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Architectural Card tinted with the item's category/module/project color + hairline accent border.
 */
@Composable
fun TintedArchitecturalCard(
    visual: CategoryVisual,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    ArchitecturalCard(
        modifier = modifier,
        onClick = onClick,
        containerColor = visual.cardSurface,
        borderColor = visual.cardBorder,
        contentPadding = contentPadding,
        content = content
    )
}

/**
 * Reusable architectural colour picker dialog for assigning a custom colour to any module.
 */
@Composable
fun ModuleColorPickerDialog(
    moduleName: String,
    selectedColorId: String,
    onSelectColor: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.25f
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Module Colour",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = moduleName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedColorId.isBlank()) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        width = if (selectedColorId.isBlank()) 1.2.dp else 0.8.dp,
                        color = if (selectedColorId.isBlank()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onSelectColor("")
                            onDismiss()
                        }
                        .testTag("module_color_auto")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = "Default module colour",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Auto Domain Colour",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (selectedColorId.isBlank()) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp)
                ) {
                    items(ModuleColorSwatch.entries, key = { it.id }) { swatch ->
                        val swatchColor = swatch.resolve(isDark)
                        val isSelected = selectedColorId == swatch.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                swatchColor.copy(alpha = if (isDark) 0.22f else 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.3.dp else 0.8.dp,
                                color = if (isSelected) swatchColor else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectColor(swatch.id)
                                    onDismiss()
                                }
                                .testTag("module_color_${swatch.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(0.7.dp, Color.Black.copy(alpha = 0.14f), CircleShape)
                                    )
                                    Text(
                                        text = swatch.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = swatchColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
