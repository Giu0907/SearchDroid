package com.searchdroid.browser.ui

import android.net.Uri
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
            ActivePanel.TABS -> TabsPanel(state)
            ActivePanel.BOOKMARKS -> BookmarksPanel(state)
            ActivePanel.HISTORY -> HistoryPanel(state)
            ActivePanel.DOWNLOADS -> DownloadsPanel(state)
            ActivePanel.PASSWORDS -> PasswordsPanel(state, onPickImportFile)
            ActivePanel.HIDDEN_ELEMENTS -> HiddenElementsPanel(state)
            ActivePanel.READER -> ReaderPanel(state)
            ActivePanel.SETTINGS -> SettingsPanel(state, onPickImportFile, onExportBackup)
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
private fun TabsPanel(state: BrowserState) {
    val p = LocalSearchPalette.current
    var showNewSpaceDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Tabs · ${state.activeSpace.name}", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = { showNewSpaceDialog = true }) {
                Text("+ Space", color = p.ink, fontSize = 13.sp)
            }
        }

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

        val pinned = state.spaceTabs.filter { it.isPinned }
        val regular = state.spaceTabs.filter { !it.isPinned }

        if (pinned.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(regular, key = { it.id }) { tab ->
                val isSelected = tab.id == state.activeTabId
                val isSplit = tab.id == state.splitTabId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) p.wash else p.ground)
                        .clickable { state.selectTab(tab.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (tab.isPrivate) {
                        Icon(Icons.Default.Lock, contentDescription = "Private", tint = p.privateAccent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            tab.title.ifBlank { "New Tab" },
                            color = p.ink,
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
}

@Composable
private fun BookmarksPanel(state: BrowserState) {
    val p = LocalSearchPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = state.bookmarks.filter {
        query.isBlank() || it.title.contains(query, true) || it.url.contains(query, true)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Bookmarks", onClose = { state.activePanel = ActivePanel.NONE })
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search bookmarks") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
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
                        Text(bm.url, color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { state.bookmarks.remove(bm) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove", tint = p.muted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryPanel(state: BrowserState) {
    val p = LocalSearchPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = state.history.filter {
        query.isBlank() || it.title.contains(query, true) || it.url.contains(query, true)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("History", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = { state.clearHistory() }) { Text("Clear", color = p.unsafe) }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search history") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        LazyColumn(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            items(filtered.take(300), key = { it.url }) { h ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            state.navigate(h.url)
                            state.activePanel = ActivePanel.NONE
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(h.title.ifBlank { h.url }, color = p.ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(h.url, color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${h.visitsCount}×", color = p.muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun DownloadsPanel(state: BrowserState) {
    val p = LocalSearchPalette.current
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Downloads", onClose = { state.activePanel = ActivePanel.NONE })
        if (state.downloads.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No downloads yet", color = p.muted)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                items(state.downloads, key = { it.id }) { d ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 8.dp)
                    ) {
                        Text(d.fileName, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("${d.status} · ${d.url}", color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordsPanel(state: BrowserState, onImportCsv: () -> Unit) {
    val p = LocalSearchPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = state.accounts.filter {
        query.isBlank() || it.siteName.contains(query, true) || it.url.contains(query, true) || it.username.contains(query, true)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Passwords Vault", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = onImportCsv) { Text("Import CSV", color = p.ink) }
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
                }
            }
        }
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
    val article = state.readerArticle
    var fontSize by remember { mutableFloatStateOf(17f) }
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Reading Mode", onClose = { state.activePanel = ActivePanel.NONE }) {
            TextButton(onClick = { fontSize = (fontSize - 2f).coerceAtLeast(13f) }) { Text("A-", color = p.ink) }
            TextButton(onClick = { fontSize = (fontSize + 2f).coerceAtMost(26f) }) { Text("A+", color = p.ink) }
        }
        if (article != null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(article.title, color = p.ink, fontSize = (fontSize + 7).sp, fontWeight = FontWeight.Bold, lineHeight = (fontSize + 13).sp)
                HorizontalDivider(color = p.hairline)
                article.blocks.forEach { (tag, text) ->
                    val isHeading = tag.startsWith("h")
                    Text(
                        text = text,
                        color = p.ink,
                        fontSize = if (isHeading) (fontSize + 3).sp else fontSize.sp,
                        fontWeight = if (isHeading) FontWeight.SemiBold else FontWeight.Normal,
                        lineHeight = (fontSize * 1.55f).sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsPanel(
    state: BrowserState,
    onPickImportFile: () -> Unit,
    onExportBackup: () -> Unit
) {
    val p = LocalSearchPalette.current
    val s = state.settings
    var customFilterText by remember(s.customFilters) { mutableStateOf(s.customFilters) }

    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("Settings", onClose = { state.activePanel = ActivePanel.NONE })
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mac -> Android Transfer
            Text("Bring Things Over (Mac → Android)", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                "1. On Mac, run `python3 scripts/export-to-android.py` (creates SearchDroid-Mac-Transfer.json on Desktop) or export files from Mac Search.\n" +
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
            Text("Appearance", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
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

            HorizontalDivider(color = p.hairline)
            Text("Search Engine", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchEngineOption.entries.forEach { engine ->
                    SearchChoicePill(
                        label = engine.label,
                        selected = s.searchEngine == engine,
                        onClick = { state.updateSettings { it.copy(searchEngine = engine) } }
                    )
                }
            }

            HorizontalDivider(color = p.hairline)
            Text("Shield & Privacy", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            SettingSwitch("Block ads and trackers", s.blocksAdsAndTrackers) { v ->
                state.updateSettings { it.copy(blocksAdsAndTrackers = v) }
            }
            SettingSwitch("Remove click trackers from links", s.removesClickIDs) { v ->
                state.updateSettings { it.copy(removesClickIDs = v) }
            }
            SettingSwitch("Send privacy signal (GPC / DNT)", s.sendsPrivacySignal) { v ->
                state.updateSettings { it.copy(sendsPrivacySignal = v) }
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
            }

            HorizontalDivider(color = p.hairline)
            Text("Tabs & Performance", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            SettingSwitch("Sleep inactive tabs to save RAM", s.sleepsTabs) { v ->
                state.updateSettings { it.copy(sleepsTabs = v) }
            }
            SettingSwitch("Open new tab after current", s.newTabAfterCurrent) { v ->
                state.updateSettings { it.copy(newTabAfterCurrent = v) }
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
        Box(
            modifier = Modifier
                .size(width = 42.dp, height = 24.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (checked) p.ink else p.wash)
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
}
