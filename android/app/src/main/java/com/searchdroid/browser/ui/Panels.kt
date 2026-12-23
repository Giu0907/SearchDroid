package com.searchdroid.browser.ui

import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.searchdroid.browser.model.*

@Composable
fun SearchPanelHost(
    state: BrowserState,
    onPickImportFile: () -> Unit,
    onExportBackup: () -> Unit,
    onExportBookmarks: () -> Unit,
    onExportHistory: () -> Unit,
    onExportSpaces: () -> Unit,
    onExportPasswords: () -> Unit,
    isDefaultBrowser: Boolean,
    onRequestDefaultBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalSearchPalette.current
    if (state.activePanel == ActivePanel.NONE) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.ground)
    ) {
        when (state.activePanel) {
            ActivePanel.TABS -> TabsPanel(state, onExportSpaces)
            ActivePanel.BOOKMARKS -> BookmarksPanel(state, onExportBookmarks)
            ActivePanel.HISTORY -> HistoryPanel(state, onExportHistory)
            ActivePanel.DOWNLOADS -> DownloadsPanel(state)
            ActivePanel.PASSWORDS -> PasswordsPanel(state, onPickImportFile, onExportPasswords)
            ActivePanel.HIDDEN_ELEMENTS -> HiddenElementsPanel(state)
            ActivePanel.EXTENSIONS -> ExtensionsPanel(state)
            ActivePanel.DEVTOOLS -> DevToolsPanel(state)
            ActivePanel.READER -> ReaderPanel(state)
            ActivePanel.SETTINGS -> SettingsPanel(state, onPickImportFile, onExportBackup, isDefaultBrowser, onRequestDefaultBrowser)
            ActivePanel.NONE -> Unit
        }
    }
}

@Composable
private fun PanelHeader(title: String, onClose: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    val p = LocalSearchPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        trailing?.invoke()
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = p.muted)
        }
    }
    HorizontalDivider(color = p.hairline, thickness = 0.5.dp)
}

@Composable
private fun TabsPanel(state: BrowserState, onExportSpaces: () -> Unit) {
    val p = LocalSearchPalette.current
    var showNewSpaceDialog by remember { mutableStateOf(false) }
    var editingSpace by remember { mutableStateOf<SpaceItem?>(null) }
    var groupingTab by remember { mutableStateOf<TabItem?>(null) }
    var tabFilter by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Tabs · ${state.activeSpace.name}", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = onExportSpaces) {
                Text("Export", color = p.muted, fontSize = 12.sp)
            }
            TextButton(onClick = { editingSpace = state.activeSpace }) {
                Text("Edit", color = p.muted, fontSize = 13.sp)
            }
            TextButton(onClick = { showNewSpaceDialog = true }) {
                Text("+ Space", color = p.ink, fontSize = 13.sp)
            }
        }
        OutlinedTextField(
            value = tabFilter,
            onValueChange = { tabFilter = it },
            placeholder = { Text("Switch tab (⌘K)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
        )

        // Spaces bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.spaces.forEach { space ->
                val selected = space.id == state.activeSpace.id
                val accent = SpaceAccentColors[space.colour.coerceIn(0, SpaceAccentColors.lastIndex)]
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) p.wash else p.tile)
                        .clickable { state.selectSpace(space.id) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
                    Text(
                        space.name,
                        color = if (selected) p.ink else p.muted,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                    )
                }
            }
        }

        val filteredTabs = state.spaceTabs.filter {
            tabFilter.isBlank() || it.title.contains(tabFilter, true) || it.url.contains(tabFilter, true)
        }
        val pinned = filteredTabs.filter { it.isPinned }
        val regular = filteredTabs.filter { !it.isPinned }

        if (pinned.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                pinned.forEach { tab ->
                    val isSelected = tab.id == state.activeTabId
                    val letter = (tab.title.firstOrNull() ?: 'S').uppercaseChar().toString()
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) p.pinLive else p.tile)
                            .border(
                                width = if (isSelected) 1.dp else 0.dp,
                                color = if (isSelected) p.ink.copy(alpha = 0.25f) else p.ground.copy(alpha = 0f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { state.selectTab(tab.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(letter, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                pinned.firstOrNull { it.id == state.activeTabId }?.let { activePin ->
                    TextButton(onClick = { state.togglePin(activePin.id) }) {
                        Text("Unpin", color = p.muted, fontSize = 12.sp)
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val grouped = regular.groupBy { it.groupName.orEmpty() }
            val orderedKeys = listOf("") + grouped.keys.filter { it.isNotEmpty() }.sorted()
            orderedKeys.forEach { groupKey ->
                val groupTabs = grouped[groupKey].orEmpty()
                if (groupKey.isNotEmpty() && groupTabs.isNotEmpty()) {
                    item(key = "grp-$groupKey") {
                        Text(
                            groupKey,
                            color = p.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 2.dp)
                        )
                    }
                }
                items(groupTabs, key = { it.id }) { tab ->
                    val isSelected = tab.id == state.activeTabId
                    val isSplit = tab.id == state.splitTabId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) p.wash else p.ground)
                            .clickable { state.selectTab(tab.id) }
                            .padding(horizontal = 12.dp, vertical = if (state.settings.roomyTabs) 14.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (tab.isPrivate) {
                            Icon(Icons.Default.Lock, contentDescription = "Private", tint = p.privateAccent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                (if (tab.isSleeping) "◦ " else "") + tab.title.ifBlank { "New Tab" },
                                color = if (tab.isSleeping) p.muted else p.ink,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (tab.url.isNotBlank()) {
                                Text(
                                    tab.url,
                                    color = p.muted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(onClick = { groupingTab = tab }) {
                            Text("Group", color = p.muted, fontSize = 11.sp)
                        }
                        TextButton(onClick = { state.toggleSplitWith(tab.id); state.activePanel = ActivePanel.NONE }) {
                            Text(if (isSplit) "Unsplit" else "Split", color = p.muted, fontSize = 11.sp)
                        }
                        TextButton(onClick = { state.togglePin(tab.id) }) {
                            Text("Pin", color = p.muted, fontSize = 11.sp)
                        }
                        IconButton(onClick = { state.closeTab(tab.id) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close tab", tint = p.muted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            if (regular.size > 1) {
                item(key = "close-others") {
                    TextButton(onClick = { state.closeOtherTabsInSpace() }) {
                        Text("Close other tabs in ${state.activeSpace.name}", color = p.muted, fontSize = 12.sp)
                    }
                }
            }
        }

        HorizontalDivider(color = p.hairline, thickness = 0.5.dp)
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { state.newTab(isPrivate = false) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.ground),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Tab")
            }
            OutlinedButton(
                onClick = { state.newTab(isPrivate = true) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = p.privateAccent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Private Tab", color = p.ink)
            }
        }
    }

    if (showNewSpaceDialog) {
        var name by remember { mutableStateOf("") }
        var colour by remember { mutableIntStateOf(1) }
        AlertDialog(
            onDismissRequest = { showNewSpaceDialog = false },
            title = { Text("New Space") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Space name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpaceAccentColors.forEachIndexed { idx, c ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(if (colour == idx) 2.dp else 0.dp, p.ink, CircleShape)
                                    .clickable { colour = idx }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) state.addSpace(name.trim(), colour)
                    showNewSpaceDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewSpaceDialog = false }) { Text("Cancel") }
            }
        )
    }

    editingSpace?.let { sp ->
        var name by remember(sp.id) { mutableStateOf(sp.name) }
        var colour by remember(sp.id) { mutableIntStateOf(sp.colour) }
        AlertDialog(
            onDismissRequest = { editingSpace = null },
            title = { Text("Edit Space") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Space name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpaceAccentColors.forEachIndexed { idx, c ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(if (colour == idx) 2.dp else 0.dp, p.ink, CircleShape)
                                    .clickable { colour = idx }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    state.renameSpace(sp.id, name)
                    state.recolorSpace(sp.id, colour)
                    editingSpace = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (state.spaces.size > 1) {
                        TextButton(onClick = {
                            state.deleteSpace(sp.id)
                            editingSpace = null
                        }) { Text("Delete", color = p.unsafe) }
                    }
                    TextButton(onClick = { editingSpace = null }) { Text("Cancel") }
                }
            }
        )
    }

    groupingTab?.let { tab ->
        var groupText by remember(tab.id) { mutableStateOf(tab.groupName.orEmpty()) }
        AlertDialog(
            onDismissRequest = { groupingTab = null },
            title = { Text("Tab Group") },
            text = {
                OutlinedTextField(value = groupText, onValueChange = { groupText = it }, label = { Text("Group name (leave blank to ungroup)") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    state.setTabGroup(tab.id, groupText)
                    groupingTab = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { groupingTab = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun BookmarksPanel(state: BrowserState, onExportBookmarks: () -> Unit) {
    val p = LocalSearchPalette.current
    var query by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("") }
    var editingBookmark by remember { mutableStateOf<BookmarkItem?>(null) }

    val folders = remember(state.bookmarks.size, state.bookmarks.map { it.folder }) {
        state.bookmarks.map { it.folder.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }
    val filtered = state.bookmarks.filter {
        (selectedFolder.isEmpty() || it.folder.equals(selectedFolder, true)) &&
            (query.isBlank() || it.title.contains(query, true) || it.url.contains(query, true))
    }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Bookmarks", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = onExportBookmarks) { Text("Export HTML", color = p.ink, fontSize = 12.5.sp) }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search bookmarks") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        if (folders.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchChoicePill("All", selectedFolder.isEmpty()) { selectedFolder = "" }
                folders.forEach { f ->
                    SearchChoicePill(f, selectedFolder == f) { selectedFolder = f }
                }
            }
        }
        LazyColumn(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            items(filtered, key = { it.id }) { bm ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            state.navigate(bm.url)
                            state.activePanel = ActivePanel.NONE
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = p.muted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bm.title.ifBlank { bm.url }, color = p.ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (bm.folder.isNotBlank()) "${bm.folder} · ${bm.url}" else bm.url,
                            color = p.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = { editingBookmark = bm }) { Text("Edit", color = p.muted, fontSize = 11.5.sp) }
                    IconButton(onClick = { state.deleteBookmark(bm.id) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove", tint = p.muted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }

    editingBookmark?.let { bm ->
        var title by remember(bm.id) { mutableStateOf(bm.title) }
        var url by remember(bm.id) { mutableStateOf(bm.url) }
        var folder by remember(bm.id) { mutableStateOf(bm.folder) }
        AlertDialog(
            onDismissRequest = { editingBookmark = null },
            title = { Text("Edit Bookmark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true)
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    state.updateBookmark(bm.id, title, url, folder)
                    editingBookmark = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingBookmark = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HistoryPanel(state: BrowserState, onExportHistory: () -> Unit) {
    val p = LocalSearchPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = state.history.filter {
        query.isBlank() || it.title.contains(query, true) || it.url.contains(query, true)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("History", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = onExportHistory) { Text("Export", color = p.ink, fontSize = 12.5.sp) }
            TextButton(onClick = { state.clearHistory() }) { Text("Clear", color = p.unsafe) }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search history") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L
        val startOfToday = now - (now % dayMs)
        val grouped = filtered.take(300).groupBy { h ->
            when {
                h.lastVisitedMs >= startOfToday -> "Today"
                h.lastVisitedMs >= startOfToday - dayMs -> "Yesterday"
                else -> "Earlier"
            }
        }
        LazyColumn(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            listOf("Today", "Yesterday", "Earlier").forEach { section ->
                val list = grouped[section].orEmpty()
                if (list.isNotEmpty()) {
                    item(key = "sec-$section") {
                        Text(
                            section,
                            color = p.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp)
                        )
                    }
                    items(list, key = { it.url }) { h ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    state.navigate(h.url)
                                    state.activePanel = ActivePanel.NONE
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(h.title.ifBlank { h.url }, color = p.ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(h.url, color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("${h.visitsCount}×", color = p.muted, fontSize = 11.sp)
                            IconButton(onClick = { state.deleteHistoryEntry(h.url) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Delete", tint = p.muted, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsPanel(state: BrowserState) {
    val p = LocalSearchPalette.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var query by remember { mutableStateOf("") }
    val filtered = state.downloads.filter {
        query.isBlank() || it.fileName.contains(query, true) || it.url.contains(query, true)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Downloads", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = {
                runCatching {
                    ctx.startActivity(android.content.Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS))
                }
            }) { Text("Folder", color = p.ink, fontSize = 12.sp) }
            TextButton(onClick = { state.clearDownloads() }) { Text("Clear", color = p.unsafe, fontSize = 12.sp) }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search downloads") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No downloads yet", color = p.muted)
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f).padding(12.dp)) {
                items(filtered, key = { it.id }) { d ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(d.fileName, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${d.status} · ${d.url}", color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (d.url.startsWith("file://")) {
                            TextButton(onClick = {
                                state.navigate(d.url)
                                state.activePanel = ActivePanel.NONE
                            }) { Text("Open", color = p.ink, fontSize = 11.5.sp) }
                        } else {
                            TextButton(onClick = {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(d.url))
                                state.statusBanner = "Download URL copied"
                            }) { Text("Copy", color = p.muted, fontSize = 11.5.sp) }
                        }
                        IconButton(onClick = { state.removeDownload(d.id) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = p.muted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordsPanel(state: BrowserState, onImportCsv: () -> Unit, onExportCsv: () -> Unit) {
    val p = LocalSearchPalette.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    val filtered = state.accounts.filter {
        query.isBlank() || it.siteName.contains(query, true) || it.url.contains(query, true) || it.username.contains(query, true)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Passwords Vault", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = { showAddDialog = true }) { Text("+ Add", color = p.ink, fontSize = 12.sp) }
            TextButton(onClick = onImportCsv) { Text("Import", color = p.muted, fontSize = 12.sp) }
            TextButton(onClick = onExportCsv) { Text("Export", color = p.muted, fontSize = 12.sp) }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search accounts") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        LazyColumn(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            items(filtered, key = { it.id }) { acc ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(acc.siteName.ifBlank { acc.url }, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(acc.username, color = p.muted, fontSize = 12.sp)
                    }
                    if (!state.focusedTab?.url.isNullOrBlank()) {
                        TextButton(onClick = { state.autofillAccount(acc) }) {
                            Text("Fill", color = p.safe)
                        }
                    }
                    TextButton(onClick = {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(acc.password))
                        state.statusBanner = "Password copied"
                    }) { Text("Copy", color = p.muted, fontSize = 12.sp) }
                    IconButton(onClick = { state.deleteAccount(acc.id) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = p.muted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var site by remember { mutableStateOf("") }
        var url by remember { mutableStateOf(state.focusedTab?.url.orEmpty()) }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = site, onValueChange = { site = it }, label = { Text("Site name") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true)
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username / Email") }, singleLine = true)
                    OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    state.addManualAccount(site, url, user, pass)
                    showAddDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HiddenElementsPanel(state: BrowserState) {
    val p = LocalSearchPalette.current
    val host = state.focusedTab?.url?.let { Uri.parse(it).host?.lowercase() }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Hidden Elements", onClose = { state.activePanel = ActivePanel.NONE })
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.hiddenSelectors.forEach { (h, selectors) ->
                item {
                    Text(
                        if (h == host) "$h (current)" else h,
                        color = p.ink,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
                items(selectors) { sel ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.wash).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(sel, color = p.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        TextButton(onClick = { state.removeHiddenSelector(h, sel) }) {
                            Text("Show", color = p.ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderPanel(state: BrowserState) {
    val p = LocalSearchPalette.current
    val context = LocalContext.current
    val article = state.readerArticle
    val s = state.settings
    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    val tts = remember(context) {
        val engine = TextToSpeech(context.applicationContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId == "reader_end") isSpeaking = false
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                isSpeaking = false
            }
        })
        engine
    }
    DisposableEffect(tts) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    val bgColor = when (s.readerTheme) {
        "light" -> androidx.compose.ui.graphics.Color(0xFFFFFFFF)
        "sepia" -> androidx.compose.ui.graphics.Color(0xFFF6F0E4)
        "dark" -> androidx.compose.ui.graphics.Color(0xFF181818)
        else -> p.ground
    }
    val fgColor = when (s.readerTheme) {
        "light", "sepia" -> androidx.compose.ui.graphics.Color(0xFF171717)
        "dark" -> androidx.compose.ui.graphics.Color(0xFFEDEDED)
        else -> p.ink
    }
    val fontFamily = if (s.readerSerif) FontFamily.Serif else FontFamily.SansSerif

    Column(modifier = Modifier.fillMaxSize().background(bgColor)) {
        PanelHeader("Reading Mode", onClose = {
            tts.stop()
            isSpeaking = false
            state.activePanel = ActivePanel.NONE
        }) {
            TextButton(onClick = {
                if (isSpeaking) {
                    tts.stop()
                    isSpeaking = false
                } else if (ttsReady && article != null) {
                    val fullText = buildString {
                        append(article.title).append(". ")
                        article.blocks.forEach { append(it.second).append(". ") }
                    }.trim()
                    val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceAtLeast(1000)
                    val chunks = fullText.chunked(maxLen)
                    chunks.forEachIndexed { idx, chunk ->
                        val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                        val uttId = if (idx == chunks.lastIndex) "reader_end" else "reader_$idx"
                        tts.speak(chunk, mode, null, uttId)
                    }
                    isSpeaking = chunks.isNotEmpty()
                }
            }) {
                Text(if (isSpeaking) "Stop" else "Listen", color = fgColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            TextButton(onClick = { state.updateSettings { it.copy(readerSerif = !it.readerSerif) } }) {
                Text(if (s.readerSerif) "Serif" else "Sans", color = fgColor, fontSize = 12.sp)
            }
            TextButton(onClick = {
                val next = when (s.readerTheme) {
                    "auto" -> "light"
                    "light" -> "sepia"
                    "sepia" -> "dark"
                    else -> "auto"
                }
                state.updateSettings { it.copy(readerTheme = next) }
            }) {
                Text(s.readerTheme.replaceFirstChar { it.uppercase() }, color = fgColor, fontSize = 12.sp)
            }
            TextButton(onClick = { state.updateSettings { it.copy(readerFontSize = (it.readerFontSize - 2).coerceAtLeast(13)) } }) { Text("A-", color = fgColor) }
            TextButton(onClick = { state.updateSettings { it.copy(readerFontSize = (it.readerFontSize + 2).coerceAtMost(26)) } }) { Text("A+", color = fgColor) }
        }
        if (article != null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(article.title, color = fgColor, fontFamily = fontFamily, fontSize = (s.readerFontSize + 7).sp, fontWeight = FontWeight.Bold, lineHeight = (s.readerFontSize + 13).sp)
                HorizontalDivider(color = p.hairline)
                article.blocks.forEach { (tag, text) ->
                    val isHeading = tag.startsWith("h")
                    Text(
                        text = text,
                        color = fgColor,
                        fontFamily = fontFamily,
                        fontSize = if (isHeading) (s.readerFontSize + 3).sp else s.readerFontSize.sp,
                        fontWeight = if (isHeading) FontWeight.SemiBold else FontWeight.Normal,
                        lineHeight = (s.readerFontSize * 1.55f).sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtensionsPanel(state: BrowserState) {
    val p = LocalSearchPalette.current
    var showAddDialog by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Extensions", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = { showUrlDialog = true }) { Text("From URL", color = p.muted, fontSize = 12.sp) }
            TextButton(onClick = { showAddDialog = true }) { Text("+ Add", color = p.ink, fontSize = 12.sp) }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.extensions, key = { it.id }) { ext ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.wash)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ext.name, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        if (ext.description.isNotBlank()) {
                            Text(ext.description, color = p.muted, fontSize = 11.5.sp)
                        }
                        Text("Match: ${ext.matchPattern}", color = p.faint, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                    }
                    if (!ext.id.startsWith("ext-")) {
                        IconButton(onClick = { state.removeExtension(ext.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = p.muted, modifier = Modifier.size(16.dp))
                        }
                    }
                    SearchToggleControl(checked = ext.enabled, onCheckedChange = { state.toggleExtension(ext.id) })
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var match by remember { mutableStateOf("*://*/*") }
        var js by remember { mutableStateOf("") }
        var css by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Userscript / Extension") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = match, onValueChange = { match = it }, label = { Text("@match pattern") }, singleLine = true)
                    OutlinedTextField(value = css, onValueChange = { css = it }, label = { Text("CSS (optional)") }, minLines = 2)
                    OutlinedTextField(value = js, onValueChange = { js = it }, label = { Text("JavaScript (optional)") }, minLines = 3)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    state.addExtension(name, match, js, css)
                    showAddDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    if (showUrlDialog) {
        var urlInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text("Install Userscript from URL") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Raw .user.js URL") },
                    placeholder = { Text("https://.../script.user.js") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    state.installExtensionFromUrl(urlInput)
                    showUrlDialog = false
                }) { Text("Install") }
            },
            dismissButton = { TextButton(onClick = { showUrlDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun DevToolsPanel(state: BrowserState) {
    val p = LocalSearchPalette.current
    var jsInput by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("DevTools Console", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = { state.viewPageSource() }) { Text("Source", color = p.ink) }
            TextButton(onClick = { state.consoleLogs.clear() }) { Text("Clear", color = p.muted) }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(state.consoleLogs) { line ->
                Text(line, color = p.ink, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
            }
        }
        HorizontalDivider(color = p.hairline, thickness = 0.5.dp)
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = jsInput,
                onValueChange = { jsInput = it },
                placeholder = { Text("document.title") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    state.evalDevToolsJs(jsInput)
                    jsInput = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.ground),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Run") }
        }
    }
}

@Composable
private fun SettingsPanel(
    state: BrowserState,
    onPickImportFile: () -> Unit,
    onExportBackup: () -> Unit,
    isDefaultBrowser: Boolean,
    onRequestDefaultBrowser: () -> Unit
) {
    val p = LocalSearchPalette.current
    val s = state.settings
    var settingQuery by remember { mutableStateOf("") }
    var customFilterText by remember(s.customFilters) { mutableStateOf(s.customFilters) }
    var newProfileName by remember { mutableStateOf("") }
    var clearHist by remember { mutableStateOf(true) }
    var clearCookies by remember { mutableStateOf(false) }
    var clearCache by remember { mutableStateOf(true) }

    fun matches(vararg terms: String): Boolean =
        settingQuery.isBlank() || terms.any { it.contains(settingQuery.trim(), ignoreCase = true) }

    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Settings", onClose = { state.activePanel = ActivePanel.NONE })
        OutlinedTextField(
            value = settingQuery,
            onValueChange = { settingQuery = it },
            placeholder = { Text("Find a setting") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (matches("default", "browser", "system")) {
                Text("Default Browser", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                OutlinedButton(
                    onClick = onRequestDefaultBrowser,
                    enabled = !isDefaultBrowser,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (isDefaultBrowser) "Search is your default browser" else "Make Search Default Browser",
                        color = if (isDefaultBrowser) p.safe else p.ink
                    )
                }
                HorizontalDivider(color = p.hairline)
            }

            if (matches("mac", "import", "export", "backup", "transfer", "bring")) {
                Text("Bring Things Over (Mac → Android)", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(
                    "1. On Mac, run `curl -fsSL https://raw.githubusercontent.com/Giu0907/SearchDroid/main/scripts/export-to-android.py | python3 -` (creates SearchDroid-Mac-Transfer.json on Desktop).\n" +
                        "2. Send the file to your phone (USB, Drive, Telegram, etc.).\n" +
                        "3. Tap Import Mac File below to restore Settings, Spaces, Tabs, Bookmarks, History & Passwords.",
                    color = p.muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPickImportFile,
                        colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.ground),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Import Mac File") }
                    OutlinedButton(onClick = onExportBackup, shape = RoundedCornerShape(10.dp)) {
                        Text("Export Backup", color = p.ink)
                    }
                }
                state.lastTransferMessage?.let { msg ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(p.wash)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(msg, color = p.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
                HorizontalDivider(color = p.hairline)
            }

            if (matches("general", "startup", "session", "home")) {
                Text("General", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("At startup", color = p.muted, fontSize = 12.5.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StartupMode.entries.forEach { mode ->
                        SearchChoicePill(
                            label = mode.label,
                            selected = s.startupMode == mode,
                            onClick = { state.updateSettings { it.copy(startupMode = mode) } }
                        )
                    }
                }
                if (s.startupMode == StartupMode.HOME) {
                    var homeUrl by remember(s.homePageUrl) { mutableStateOf(s.homePageUrl) }
                    OutlinedTextField(
                        value = homeUrl,
                        onValueChange = {
                            homeUrl = it
                            state.updateSettings { st -> st.copy(homePageUrl = it) }
                        },
                        label = { Text("Home page URL") },
                        placeholder = { Text("https://example.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                HorizontalDivider(color = p.hairline)
            }

            if (matches("appearance", "light", "dark", "theme", "wall", "bookmarks bar", "motion", "roomy")) {
                Text("Appearance & Themes", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LookMode.entries.forEach { mode ->
                        SearchChoicePill(
                            label = mode.rawValue.replaceFirstChar { it.uppercase() },
                            selected = s.look == mode,
                            onClick = { state.updateSettings { it.copy(look = mode) } }
                        )
                    }
                }
                Text("Blank Tab Wall", color = p.muted, fontSize = 13.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BlankWallStyle.entries.forEach { wall ->
                        SearchChoicePill(
                            label = wall.label,
                            selected = s.blankWallStyle == wall,
                            onClick = { state.updateSettings { it.copy(blankWallStyle = wall) } }
                        )
                    }
                }
                SettingSwitch("Show bookmarks bar", s.showsBookmarksBar) { v ->
                    state.updateSettings { it.copy(showsBookmarksBar = v) }
                }
                SettingSwitch("Show quick tiles on blank tab", s.showQuickTilesOnBlankTab) { v ->
                    state.updateSettings { it.copy(showQuickTilesOnBlankTab = v) }
                }
                SettingSwitch("Show only site in address bar", s.showOnlySiteInOmnibox) { v ->
                    state.updateSettings { it.copy(showOnlySiteInOmnibox = v) }
                }
                SettingSwitch("Address bar at top", s.addressBarAtTop) { v ->
                    state.updateSettings { it.copy(addressBarAtTop = v) }
                }
                SettingSwitch("Roomy tab rows", s.roomyTabs) { v ->
                    state.updateSettings { it.copy(roomyTabs = v) }
                }
                SettingSwitch("Reduce motion", s.reduceMotion) { v ->
                    state.updateSettings { it.copy(reduceMotion = v) }
                }
                HorizontalDivider(color = p.hairline)
            }

            if (matches("search", "engine", "suggestions", "browsing", "zoom", "desktop", "autoplay", "javascript")) {
                Text("Browsing & Search", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchEngineOption.entries.forEach { engine ->
                        SearchChoicePill(
                            label = engine.label,
                            selected = s.searchEngine == engine && s.customSearchUrl.isBlank(),
                            onClick = { state.updateSettings { it.copy(searchEngine = engine, customSearchUrl = "") } }
                        )
                    }
                }
                var customSearch by remember(s.customSearchUrl) { mutableStateOf(s.customSearchUrl) }
                OutlinedTextField(
                    value = customSearch,
                    onValueChange = {
                        customSearch = it
                        state.updateSettings { st -> st.copy(customSearchUrl = it) }
                    },
                    label = { Text("Custom search URL (use %s for query)") },
                    placeholder = { Text("https://startpage.com/sp/search?q=%s") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SettingSwitch("Suggestions from your search engine", s.searchSuggestions) { v ->
                    state.updateSettings { it.copy(searchSuggestions = v) }
                }
                SettingSwitch("Request desktop site by default", s.desktopModeDefault) { v ->
                    state.updateSettings { it.copy(desktopModeDefault = v) }
                }
                var customUa by remember(s.customUserAgent) { mutableStateOf(s.customUserAgent) }
                OutlinedTextField(
                    value = customUa,
                    onValueChange = {
                        customUa = it
                        state.updateSettings { st -> st.copy(customUserAgent = it) }
                    },
                    label = { Text("Custom User-Agent (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SettingSwitch("Allow JavaScript", s.javascriptEnabled) { v ->
                    state.updateSettings { it.copy(javascriptEnabled = v) }
                }
                SettingSwitch("Load images (off = Low-Data Mode)", s.loadImages) { v ->
                    state.updateSettings { it.copy(loadImages = v) }
                }
                SettingSwitch("Allow media auto-play", s.autoPlayAllowed) { v ->
                    state.updateSettings { it.copy(autoPlayAllowed = v) }
                }
                Text("Translate pages to", color = p.muted, fontSize = 12.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("it" to "IT", "en" to "EN", "es" to "ES", "fr" to "FR", "de" to "DE").forEach { (code, label) ->
                        SearchChoicePill(label, s.translateTargetLang == code) {
                            state.updateSettings { it.copy(translateTargetLang = code) }
                        }
                    }
                }
                HorizontalDivider(color = p.hairline)
            }

            if (matches("spaces", "profiles", "tabs", "sleep", "memory")) {
                Text("Spaces, Profiles & Tabs", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.profiles.forEach { prof ->
                        SearchChoicePill(
                            label = prof.name,
                            selected = prof.id == s.activeProfileId,
                            onClick = { state.switchProfile(prof.id) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newProfileName,
                        onValueChange = { newProfileName = it },
                        placeholder = { Text("New profile name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            state.addProfile(newProfileName)
                            newProfileName = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.ground),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Add") }
                }
                SettingSwitch("Sleep inactive tabs to save RAM", s.sleepsTabs) { v ->
                    state.updateSettings { it.copy(sleepsTabs = v) }
                }
                if (s.sleepsTabs) {
                    Text("Sleep after (minutes)", color = p.muted, fontSize = 12.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 15, 30, 60).forEach { mins ->
                            SearchChoicePill(
                                label = "${mins}m",
                                selected = s.sleepAfterMinutes == mins,
                                onClick = { state.updateSettings { it.copy(sleepAfterMinutes = mins) } }
                            )
                        }
                    }
                }
                SettingSwitch("Open new tab after current", s.newTabAfterCurrent) { v ->
                    state.updateSettings { it.copy(newTabAfterCurrent = v) }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.wash)
                        .border(0.5.dp, p.hairline, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Memory & Performance", color = p.ink, fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
                    Text(
                        "Active WebViews: ${state.activeWebViewCount()} · Sleeping tabs: ${state.sleepingTabCount()} · Total tabs: ${state.tabs.size}",
                        color = p.muted,
                        fontSize = 12.5.sp
                    )
                    OutlinedButton(
                        onClick = { state.sleepAllBackgroundTabsNow() },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Sleep All Background Tabs Now", color = p.ink, fontSize = 12.5.sp)
                    }
                }
                HorizontalDivider(color = p.hairline)
            }

            if (matches("shield", "privacy", "ad", "tracker", "filter", "cookies", "clear", "password", "allowlist")) {
                Text("Shield, Privacy & Passwords", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                SettingSwitch("Block ads and trackers", s.blocksAdsAndTrackers) { v ->
                    state.updateSettings { it.copy(blocksAdsAndTrackers = v) }
                }
                SettingSwitch("Remove click trackers from links", s.removesClickIDs) { v ->
                    state.updateSettings { it.copy(removesClickIDs = v) }
                }
                SettingSwitch("Send privacy signal (GPC / DNT)", s.sendsPrivacySignal) { v ->
                    state.updateSettings { it.copy(sendsPrivacySignal = v) }
                }
                SettingSwitch("Block third-party cookies", s.blockThirdPartyCookies) { v ->
                    state.updateSettings { it.copy(blockThirdPartyCookies = v) }
                }
                SettingSwitch("Offer to save sign-ins", s.offerSavePasswords) { v ->
                    state.updateSettings { it.copy(offerSavePasswords = v) }
                }
                SettingSwitch("Use custom filters", s.usesCustomFilters) { v ->
                    state.updateSettings { it.copy(usesCustomFilters = v) }
                }
                if (s.usesCustomFilters) {
                    OutlinedTextField(
                        value = customFilterText,
                        onValueChange = {
                            customFilterText = it
                            state.updateSettings { st -> st.copy(customFilters = it) }
                        },
                        label = { Text("Custom filter rules (e.g. ||ads.example.com^)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    var subUrl by remember { mutableStateOf("") }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = subUrl,
                            onValueChange = { subUrl = it },
                            placeholder = { Text("Filter list URL (hosts / EasyList)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                state.addFilterSubscription(subUrl)
                                subUrl = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.ground),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text("Add") }
                    }
                    s.filterSubscriptions.forEach { url ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(url, color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            TextButton(onClick = { state.removeFilterSubscription(url) }) { Text("Remove", color = p.unsafe, fontSize = 11.sp) }
                        }
                    }
                }
                Text("Shield Paused Sites (${state.shieldAllowlist.size})", color = p.muted, fontSize = 13.sp)
                var allowHostInput by remember { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = allowHostInput,
                        onValueChange = { allowHostInput = it },
                        placeholder = { Text("example.com") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            state.addShieldAllowlistHost(allowHostInput)
                            allowHostInput = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.ground),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Pause") }
                }
                if (state.shieldAllowlist.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.shieldAllowlist.toList().sorted().forEach { host ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(p.wash)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(host, color = p.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { state.removeShieldAllowlistHost(host) }) {
                                    Text("Re-enable", color = p.ink, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                Text("Clear Browsing Data", color = p.muted, fontSize = 13.sp)
                SettingSwitch("History", clearHist) { clearHist = it }
                SettingSwitch("Cookies", clearCookies) { clearCookies = it }
                SettingSwitch("Cached files", clearCache) { clearCache = it }
                OutlinedButton(
                    onClick = { state.clearBrowsingData(clearHist, clearCookies, clearCache) },
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Clear Selected Data", color = p.unsafe) }
                HorizontalDivider(color = p.hairline)
            }

            if (matches("extensions", "developer", "devtools", "about", "version")) {
                Text("Extensions & Developer", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { state.activePanel = ActivePanel.EXTENSIONS }, shape = RoundedCornerShape(10.dp)) {
                        Text("Manage Extensions (${state.extensions.count { it.enabled }})", color = p.ink)
                    }
                    OutlinedButton(onClick = { state.activePanel = ActivePanel.DEVTOOLS }, shape = RoundedCornerShape(10.dp)) {
                        Text("DevTools Console", color = p.ink)
                    }
                }
                OutlinedButton(
                    onClick = {
                        state.activePanel = ActivePanel.NONE
                        state.updateSettings { it.copy(hasSeenWelcome = false) }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Show Welcome Overview", color = p.ink)
                }
                Text("SearchDroid v1.1.0 · Android WebView", color = p.muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SearchChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalSearchPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) p.ink else p.ground)
            .border(0.5.dp, if (selected) p.ink else p.hairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = if (selected) p.ground else p.muted,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}

@Composable
private fun SearchToggleControl(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val p = LocalSearchPalette.current
    Box(
        modifier = Modifier
            .size(width = 42.dp, height = 24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (checked) p.ink else p.wash)
            .clickable { onCheckedChange(!checked) }
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(p.ground)
        )
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val p = LocalSearchPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = p.ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
        SearchToggleControl(checked = checked, onCheckedChange = onCheckedChange)
    }
}
