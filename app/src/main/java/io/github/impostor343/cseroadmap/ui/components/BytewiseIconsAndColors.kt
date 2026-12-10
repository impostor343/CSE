package io.github.impostor343.cseroadmap.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.impostor343.cseroadmap.data.CurriculumData
import io.github.impostor343.cseroadmap.data.ProjectItem
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.ui.theme.LocalMultiColorAccents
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
        fallbackPrimary: Color
    ): Color {
        if (!multiColor) return fallbackPrimary
        val byIcon = when (iconKey.lowercase()) {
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
        return byIcon
    }

    /**
     * Unique semantic icon + signature color for every project in the 25-project catalogue,
     * preserving DESIGN_SPEC.md project color conventions (Guessing Game blue, Banking emerald,
     * Smart Library violet, Inventory orange, Task REST API teal, Semester Planner Android pink, etc.).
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
    val surface = MaterialTheme.colorScheme.surface
    val isDark = surface.luminance() < 0.25f
    val iconKey = curriculum.moduleIconKey(moduleId)
    val accent = BytewiseIconsAndColors.accentForModule(
        moduleId = moduleId,
        iconKey = iconKey,
        multiColor = multiColor,
        fallbackPrimary = MaterialTheme.colorScheme.primary
    )
    val tintAlpha = if (isDark) 0.085f else 0.045f
    val cardSurface = accent.copy(alpha = tintAlpha).compositeOver(surface)
    val cardBorder = accent.copy(alpha = if (isDark) 0.34f else 0.26f)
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
    val surface = MaterialTheme.colorScheme.surface
    val isDark = surface.luminance() < 0.25f
    val iconKey = curriculum.topicIconKey(topicId, moduleId)
    val accent = BytewiseIconsAndColors.accentForModule(
        moduleId = moduleId,
        iconKey = iconKey,
        multiColor = multiColor,
        fallbackPrimary = MaterialTheme.colorScheme.secondary
    )
    val tintAlpha = if (isDark) 0.08f else 0.04f
    return CategoryVisual(
        icon = BytewiseIconsAndColors.iconForKey(iconKey),
        accent = accent,
        cardSurface = accent.copy(alpha = tintAlpha).compositeOver(surface),
        cardBorder = accent.copy(alpha = if (isDark) 0.30f else 0.24f),
        badgeBg = accent.copy(alpha = if (isDark) 0.17f else 0.11f)
    )
}

@Composable
fun rememberProjectVisual(
    project: ProjectItem,
    index: Int
): CategoryVisual {
    val multiColor = LocalMultiColorAccents.current
    val surface = MaterialTheme.colorScheme.surface
    val isDark = surface.luminance() < 0.25f
    val (icon, accent) = BytewiseIconsAndColors.projectIconAndAccent(
        project = project,
        index = index,
        multiColor = multiColor,
        fallbackPrimary = MaterialTheme.colorScheme.primary
    )
    val tintAlpha = if (isDark) 0.09f else 0.05f
    return CategoryVisual(
        icon = icon,
        accent = accent,
        cardSurface = accent.copy(alpha = tintAlpha).compositeOver(surface),
        cardBorder = accent.copy(alpha = if (isDark) 0.35f else 0.27f),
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
