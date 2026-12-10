package io.github.impostor343.cseroadmap.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.TitleShortener
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.CategoryIconBadge
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.EmptyStateCard
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.SectionHeader
import io.github.impostor343.cseroadmap.ui.components.TintedArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.rememberModuleVisual
import io.github.impostor343.cseroadmap.ui.components.rememberProjectVisual
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents

@Composable
fun GlobalSearchScreen(
    uiState: BytewiseUiState,
    onEnsureQuestionsLoaded: () -> Unit,
    onBack: () -> Unit,
    onOpenSession: (Int) -> Unit,
    onOpenModule: (String) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenPractice: () -> Unit
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { onEnsureQuestionsLoaded() }

    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    val mono = LocalMonoFontFamily.current

    val matchedSessions = remember(q, uiState.curriculum.sessions) {
        if (q.length < 2) emptyList()
        else uiState.curriculum.sessions.filter { s ->
            s.title.lowercase().contains(q) ||
                s.moduleName.lowercase().contains(q) ||
                s.topicName.lowercase().contains(q) ||
                "day ${s.day}".contains(q) ||
                s.day.toString() == q
        }.take(25)
    }

    val matchedModules = remember(q, uiState.curriculum.modules) {
        if (q.length < 2) emptyList()
        else uiState.curriculum.modules.filter { m ->
            m.name.lowercase().contains(q) || m.phase.lowercase().contains(q) || m.id.lowercase().contains(q)
        }.take(12)
    }

    val matchedProjects = remember(q, uiState.curriculum.projects) {
        if (q.length < 2) emptyList()
        else uiState.curriculum.projects.filter { p ->
            p.name.lowercase().contains(q) || p.summary.lowercase().contains(q) || p.stack.lowercase().contains(q)
        }.take(10)
    }

    val matchedQuestions = remember(q, uiState.questions) {
        if (q.length < 2) emptyList()
        else uiState.questions.filter { item ->
            item.prompt.lowercase().contains(q) || item.topicName.lowercase().contains(q)
        }.take(15)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactIconPillButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Close search",
                onClick = onBack
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search sessions, modules, projects, questions...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("global_search_input")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (q.length < 2) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.pinnedDays.isNotEmpty()) {
                    item { SectionHeader(title = "Pinned Sessions (${uiState.pinnedDays.size})") }
                    items(uiState.pinnedDays, key = { "search_pin_$it" }) { d ->
                        val s = uiState.curriculum.session(d) ?: return@items
                        val visual = rememberModuleVisual(s.moduleId, uiState.curriculum)
                        TintedArchitecturalCard(
                            visual = visual,
                            onClick = { onOpenSession(d) },
                            contentPadding = PaddingValues(13.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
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
                                            text = TitleShortener.shorten(s.title, 52),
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
                                Icon(Icons.Default.Bookmark, contentDescription = "Pinned", tint = visual.accent)
                            }
                        }
                    }
                }
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Search,
                        title = "Search Bytewise",
                        subtitle = "Type at least 2 characters to search 1,179 sessions, 42 modules, 25 projects, and 2,547 practice questions."
                    )
                }
            }
        } else if (matchedSessions.isEmpty() && matchedModules.isEmpty() && matchedProjects.isEmpty() && matchedQuestions.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.Search,
                title = "No matches found",
                subtitle = "Try a module name, topic keyword, or session title."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (matchedModules.isNotEmpty()) {
                    item { SectionHeader(title = "Modules (${matchedModules.size})") }
                    items(matchedModules, key = { "mod_${it.id}" }) { mod ->
                        val (done, total, _) = uiState.moduleProgress(mod.id)
                        val visual = rememberModuleVisual(mod.id, uiState.curriculum)
                        TintedArchitecturalCard(
                            visual = visual,
                            onClick = { onOpenModule(mod.id) },
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    CategoryIconBadge(
                                        icon = visual.icon,
                                        accent = visual.accent,
                                        size = 34.dp,
                                        iconSize = 17.dp,
                                        cornerRadius = 10.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(mod.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${mod.phase} · $total sessions",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                PillBadge(text = "$done/$total", color = visual.accent)
                            }
                        }
                    }
                }

                if (matchedSessions.isNotEmpty()) {
                    item { SectionHeader(title = "Sessions (${matchedSessions.size})") }
                    items(matchedSessions, key = { "sess_${it.day}" }) { s ->
                        val st = uiState.effectiveSessionStatus(s.day)
                        val visual = rememberModuleVisual(s.moduleId, uiState.curriculum)
                        TintedArchitecturalCard(
                            visual = visual,
                            onClick = { onOpenSession(s.day) },
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CategoryIconBadge(
                                        icon = visual.icon,
                                        accent = visual.accent,
                                        size = 24.dp,
                                        iconSize = 13.dp,
                                        cornerRadius = 7.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = s.topicName.ifBlank { s.moduleName },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = visual.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StatusBadgeForSession(st)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = TitleShortener.shorten(s.title, 76),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${s.moduleName} · ${s.topicName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (matchedProjects.isNotEmpty()) {
                    item { SectionHeader(title = "Projects (${matchedProjects.size})") }
                    items(matchedProjects, key = { "proj_${it.id}" }) { p ->
                        val pIdx = uiState.curriculum.projects.indexOfFirst { it.id == p.id }.coerceAtLeast(0)
                        val visual = rememberProjectVisual(p, pIdx)
                        TintedArchitecturalCard(
                            visual = visual,
                            onClick = onOpenProjects,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    CategoryIconBadge(
                                        icon = visual.icon,
                                        accent = visual.accent,
                                        size = 32.dp,
                                        iconSize = 16.dp,
                                        cornerRadius = 9.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(p.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                }
                                PillBadge(text = p.tier, color = visual.accent)
                            }
                            if (p.summary.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = p.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (matchedQuestions.isNotEmpty()) {
                    item { SectionHeader(title = "Practice Questions (${matchedQuestions.size})") }
                    items(matchedQuestions, key = { "q_${it.id}" }) { item ->
                        ArchitecturalCard(
                            onClick = onOpenPractice,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Text(
                                text = item.prompt,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${item.moduleName} · ${item.difficulty}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
