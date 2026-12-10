package io.github.impostor343.cseroadmap.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.LibraryBook
import io.github.impostor343.cseroadmap.ui.components.ArchitecturalCard
import io.github.impostor343.cseroadmap.ui.components.CompactIconPillButton
import io.github.impostor343.cseroadmap.ui.components.EditorialHeader
import io.github.impostor343.cseroadmap.ui.components.EmptyStateCard
import io.github.impostor343.cseroadmap.ui.components.PillBadge
import io.github.impostor343.cseroadmap.ui.components.RecessedSegmentedControl
import io.github.impostor343.cseroadmap.ui.components.SecondaryOutlinedButton
import io.github.impostor343.cseroadmap.ui.components.ThinProgressBar
import io.github.impostor343.cseroadmap.ui.components.TonalButton
import io.github.impostor343.cseroadmap.ui.theme.LocalMonoFontFamily
import io.github.impostor343.cseroadmap.ui.theme.PrecisionAccents
import java.io.File

@Composable
fun LibraryScreen(
    uiState: BytewiseUiState,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpdateResource: (String, Boolean?, Int?, Int?, String?) -> Unit,
    onAttachPdf: (String, Uri) -> Unit,
    onDetachPdf: (String) -> Unit
) {
    val context = LocalContext.current
    val mono = LocalMonoFontFamily.current

    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 Books, 1 Free Sites
    var query by rememberSaveable { mutableStateOf("") }
    var hideDone by rememberSaveable { mutableStateOf(false) }
    var bookmarkBook by remember { mutableStateOf<LibraryBook?>(null) }
    var pendingAttachResourceId by remember { mutableStateOf<String?>(null) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val resId = pendingAttachResourceId
        pendingAttachResourceId = null
        if (uri != null && resId != null) {
            onAttachPdf(resId, uri)
        }
    }

    val filteredBooks = remember(uiState.library.books, uiState.resourceStates, query, hideDone) {
        val q = query.trim().lowercase()
        uiState.library.books.filter { b ->
            val st = uiState.resourceStates[b.id]
            val matchesDone = !hideDone || st?.completed != true
            val matchesQuery = q.isEmpty() ||
                b.title.lowercase().contains(q) ||
                b.author.lowercase().contains(q) ||
                b.areas.any { it.lowercase().contains(q) }
            matchesDone && matchesQuery
        }
    }

    val filteredSites = remember(uiState.library.freeResources, uiState.resourceStates, query, hideDone) {
        val q = query.trim().lowercase()
        uiState.library.freeResources.filter { r ->
            val st = uiState.resourceStates[r.id]
            val matchesDone = !hideDone || st?.completed != true
            val matchesQuery = q.isEmpty() ||
                r.name.lowercase().contains(q) ||
                r.area.lowercase().contains(q)
            matchesDone && matchesQuery
        }
    }

    fun openExternalUrl(url: String) {
        if (url.isBlank()) return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    fun openLocalPdf(path: String) {
        if (path.isBlank()) return
        try {
            val file = File(path)
            if (!file.exists()) return
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open Offline PDF"))
        } catch (_: Exception) {
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        EditorialHeader(
            eyebrow = "LIBRARY",
            title = "Books & Docs",
            subtitle = "${uiState.library.books.size} books · ${uiState.library.freeResources.size} free resources",
            actions = {
                CompactIconPillButton(icon = Icons.Default.Search, contentDescription = "Search", onClick = onOpenSearch)
                CompactIconPillButton(icon = Icons.Default.Settings, contentDescription = "Settings", onClick = onOpenSettings)
            }
        )

        Spacer(modifier = Modifier.height(6.dp))

        RecessedSegmentedControl(
            options = listOf("Books (${uiState.library.books.size})", "Resources (${uiState.library.freeResources.size})"),
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier.testTag("library_segment")
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search books, authors, areas…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Hide completed items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Switch(checked = hideDone, onCheckedChange = { hideDone = it })
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (tab == 0) {
                if (filteredBooks.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Filled.MenuBook,
                            title = "No books found",
                            subtitle = "Adjust your search or toggle Hide completed items."
                        )
                    }
                } else {
                    items(filteredBooks, key = { it.id }) { book ->
                        val st = uiState.resourceStates[book.id]
                        val done = st?.completed == true
                        val hasPdf = !st?.localPdfPath.isNullOrBlank()
                        val pageProg = if (st != null && st.totalPages > 0) {
                            (st.currentPage.toFloat() / st.totalPages.toFloat()).coerceIn(0f, 1f)
                        } else 0f

                        ArchitecturalCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(book.title, style = MaterialTheme.typography.titleSmall)
                                    val sub = buildString {
                                        if (book.author.isNotBlank()) append(book.author)
                                        if (book.areas.isNotEmpty()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(book.areas.take(2).joinToString(", "))
                                        }
                                    }
                                    if (sub.isNotEmpty()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onUpdateResource(book.id, !done, null, null, null) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Toggle completed",
                                        tint = if (done) PrecisionAccents.Emerald else MaterialTheme.colorScheme.outline
                                    )
                                }
                            }

                            if (book.note.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = book.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (st != null && (st.currentPage > 0 || st.totalPages > 0)) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Bookmark: page ${st.currentPage}" + if (st.totalPages > 0) " / ${st.totalPages}" else "",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (st.totalPages > 0) {
                                        Text(
                                            text = "${(pageProg * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono)
                                        )
                                    }
                                }
                                if (st.totalPages > 0) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    ThinProgressBar(progress = pageProg, color = MaterialTheme.colorScheme.secondary)
                                }
                            }

                            if (hasPdf) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PillBadge(
                                        text = st!!.localPdfName.ifBlank { "Offline PDF" },
                                        color = PrecisionAccents.Coral,
                                        icon = Icons.Default.PictureAsPdf
                                    )
                                    IconButton(
                                        onClick = { onDetachPdf(book.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove offline PDF", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (hasPdf) {
                                    TonalButton(
                                        text = "Open PDF",
                                        icon = Icons.Default.PictureAsPdf,
                                        onClick = { openLocalPdf(st!!.localPdfPath) },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    SecondaryOutlinedButton(
                                        text = "Attach PDF",
                                        icon = Icons.Default.AttachFile,
                                        onClick = {
                                            pendingAttachResourceId = book.id
                                            pdfPickerLauncher.launch(arrayOf("application/pdf"))
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                SecondaryOutlinedButton(
                                    text = "Bookmark",
                                    icon = Icons.Default.Bookmark,
                                    onClick = { bookmarkBook = book },
                                    modifier = Modifier.weight(1f)
                                )
                                val link = book.pdf.ifBlank { book.url }
                                if (link.isNotBlank()) {
                                    CompactIconPillButton(
                                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Open link",
                                        onClick = { openExternalUrl(link) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredSites, key = { it.id }) { res ->
                    val done = uiState.resourceStates[res.id]?.completed == true
                    ArchitecturalCard(
                        onClick = { openExternalUrl(res.url.ifBlank { res.pdf }) },
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(res.name, style = MaterialTheme.typography.titleSmall)
                                Text(res.area, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onUpdateResource(res.id, !done, null, null, null) }) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Toggle done",
                                        tint = if (done) PrecisionAccents.Emerald else MaterialTheme.colorScheme.outline
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open resource",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    bookmarkBook?.let { book ->
        val cur = uiState.resourceStates[book.id]
        var curPage by remember(book.id) { mutableStateOf((cur?.currentPage ?: 0).toString()) }
        var totalPage by remember(book.id) { mutableStateOf((cur?.totalPages ?: 0).toString()) }
        var notes by remember(book.id) { mutableStateOf(cur?.notes.orEmpty()) }
        AlertDialog(
            onDismissRequest = { bookmarkBook = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Reading Bookmark", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(book.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = curPage,
                            onValueChange = { curPage = it.filter(Char::isDigit) },
                            label = { Text("Current page") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = totalPage,
                            onValueChange = { totalPage = it.filter(Char::isDigit) },
                            label = { Text("Total pages") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Chapter / note") },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateResource(
                        book.id,
                        null,
                        curPage.toIntOrNull() ?: 0,
                        totalPage.toIntOrNull() ?: 0,
                        notes
                    )
                    bookmarkBook = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { bookmarkBook = null }) { Text("Cancel") }
            }
        )
    }
}
