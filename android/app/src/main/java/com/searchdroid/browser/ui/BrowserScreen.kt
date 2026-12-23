package com.searchdroid.browser.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.searchdroid.browser.engine.EngineSuggest
import com.searchdroid.browser.model.BlankWallStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun BrowserScreen(
    state: BrowserState,
    onEnterPiP: () -> Unit,
    onPickImportFile: () -> Unit,
    onExportBackup: () -> Unit,
    onExportBookmarks: () -> Unit,
    onExportHistory: () -> Unit,
    onExportSpaces: () -> Unit,
    onExportPasswords: () -> Unit,
    isDefaultBrowser: Boolean,
    onRequestDefaultBrowser: () -> Unit
) {
    val p = LocalSearchPalette.current
    val focusManager = LocalFocusManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var menuExpanded by remember { mutableStateOf(false) }

    // First-open Welcome Overview screen
    if (!state.settings.hasSeenWelcome) {
        WelcomeOverlay(
            state = state,
            isDefaultBrowser = isDefaultBrowser,
            onRequestDefaultBrowser = onRequestDefaultBrowser,
            onPickImportFile = onPickImportFile,
            onFinish = { state.updateSettings { it.copy(hasSeenWelcome = true) } }
        )
        return
    }

    // Fullscreen HTML5 video container
    state.fullscreenVideoView?.let { videoView ->
        BackHandler {
            state.fullscreenVideoCallback?.onCustomViewHidden()
            state.fullscreenVideoView = null
            state.fullscreenVideoCallback = null
        }
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { videoView },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    BackHandler(enabled = state.activePanel != ActivePanel.NONE || state.findInPageVisible || state.elementPickerActive || state.siteCardVisible || state.peekUrl != null || state.canGoBackCurrent) {
        when {
            state.peekUrl != null -> state.peekUrl = null
            state.siteCardVisible -> state.siteCardVisible = false
            state.elementPickerActive -> state.toggleElementPicker()
            state.findInPageVisible -> {
                state.findInPageVisible = false
                state.clearFind()
            }
            state.activePanel != ActivePanel.NONE -> state.activePanel = ActivePanel.NONE
            state.canGoBackCurrent -> state.goBack()
        }
    }

    // Periodic automatic tab sleep check
    LaunchedEffect(state.settings.sleepsTabs, state.settings.sleepAfterMinutes) {
        while (true) {
            delay(60_000L)
            state.checkSleepInactiveTabs()
        }
    }

    // Live search suggestions (disabled in private tabs)
    LaunchedEffect(state.omniboxText, state.omniboxFocused, state.settings.searchSuggestions) {
        val q = state.omniboxText
        if (!state.omniboxFocused || !state.settings.searchSuggestions || state.focusedTab?.isPrivate == true) {
            state.liveSuggestions.clear()
            return@LaunchedEffect
        }
        delay(220)
        val fetched = withContext(Dispatchers.IO) {
            EngineSuggest.fetch(q, state.settings.searchEngine)
        }
        state.liveSuggestions.clear()
        state.liveSuggestions.addAll(fetched)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.frame)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
    ) {
        val omniboxBar: @Composable () -> Unit = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = { state.goBack() }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = p.muted, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { state.goHome() }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Home, contentDescription = "Home", tint = p.muted, modifier = Modifier.size(18.dp))
                }

                // Single Omnibox Field
                val currentUrl = state.focusedTab?.url.orEmpty()
                val isHttps = currentUrl.startsWith("https://", true)
                val isHttp = currentUrl.startsWith("http://", true)
                val shownText = if (state.omniboxFocused || !state.settings.showOnlySiteInOmnibox) {
                    state.omniboxText
                } else {
                    state.displayHostOrUrl(currentUrl)
                }

                var swipeAccum by remember { mutableFloatStateOf(0f) }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.ground)
                        .border(0.5.dp, p.hairline, RoundedCornerShape(10.dp))
                        .pointerInput(state.spaceTabs.size, state.activeTabId) {
                            detectHorizontalDragGestures(
                                onDragStart = { swipeAccum = 0f },
                                onHorizontalDrag = { _, dragAmount -> swipeAccum += dragAmount },
                                onDragEnd = {
                                    if (swipeAccum < -70f) state.switchAdjacentTab(1)
                                    else if (swipeAccum > 70f) state.switchAdjacentTab(-1)
                                    swipeAccum = 0f
                                }
                            )
                        }
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.focusedTab?.isPrivate == true) {
                        Icon(Icons.Default.Lock, contentDescription = "Private", tint = p.privateAccent, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(6.dp))
                    } else if (isHttps || isHttp) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { state.siteCardVisible = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isHttps) p.safe else p.unsafe)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (shownText.isEmpty()) {
                            Text("Search or enter address", color = p.muted, fontSize = 13.5.sp, maxLines = 1)
                        }
                        val submitOmnibox: (String) -> Unit = { rawQuery ->
                            val query = rawQuery.trim()
                            if (query.isNotEmpty()) {
                                state.navigate(query)
                            }
                            focusManager.clearFocus()
                        }
                        BasicTextField(
                            value = shownText,
                            onValueChange = { incoming ->
                                if (incoming.contains('\n') || incoming.contains('\r')) {
                                    val cleaned = incoming.replace("\r", "").replace("\n", "")
                                    state.omniboxText = cleaned
                                    submitOmnibox(cleaned)
                                } else {
                                    state.omniboxText = incoming
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = p.ink, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(p.ink),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = { submitOmnibox(state.omniboxText) },
                                onSearch = { submitOmnibox(state.omniboxText) },
                                onDone = { submitOmnibox(state.omniboxText) },
                                onSend = { submitOmnibox(state.omniboxText) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyUp && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                        submitOmnibox(state.omniboxText)
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .onFocusChanged { f ->
                                    state.omniboxFocused = f.isFocused
                                    if (f.isFocused && state.omniboxText.isBlank() && currentUrl.isNotBlank()) {
                                        state.omniboxText = currentUrl
                                    } else if (!f.isFocused) {
                                        state.omniboxText = state.focusedTab?.url.orEmpty()
                                    }
                                }
                        )
                    }
                    if (state.omniboxFocused && state.omniboxText.isNotEmpty()) {
                        IconButton(onClick = { state.omniboxText = "" }, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = p.muted, modifier = Modifier.size(13.dp))
                        }
                    } else if (currentUrl.isNotBlank()) {
                        IconButton(onClick = { state.reload() }, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = p.muted, modifier = Modifier.size(14.dp))
                        }
                    }
                }

                // Tab count pill
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.wash)
                        .clickable {
                            state.activePanel = if (state.activePanel == ActivePanel.TABS) ActivePanel.NONE else ActivePanel.TABS
                        }
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${state.spaceTabs.size}", color = p.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                }

                // Overflow Menu (monochrome Search popover)
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Menu", tint = p.muted, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(p.ground).border(0.5.dp, p.hairline, RoundedCornerShape(10.dp))
                    ) {
                        DropdownMenuItem(text = { Text("Forward") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, null) }, onClick = { menuExpanded = false; state.goForward() })
                        DropdownMenuItem(text = { Text("Reload from Origin") }, onClick = { menuExpanded = false; state.reloadFromOrigin() })
                        DropdownMenuItem(text = { Text("Duplicate Tab") }, onClick = { menuExpanded = false; state.duplicateCurrentTab() })
                        if (state.closedTabs.isNotEmpty()) {
                            DropdownMenuItem(text = { Text("Reopen Closed Tab") }, onClick = { menuExpanded = false; state.reopenClosedTab() })
                        }
                        DropdownMenuItem(text = { Text("Paste & Go") }, onClick = {
                            menuExpanded = false
                            val clip = clipboard.getText()?.text?.trim().orEmpty()
                            if (clip.isNotEmpty()) state.navigate(clip) else state.statusBanner = "Clipboard is empty"
                        })
                        if (currentUrl.isNotBlank()) {
                            DropdownMenuItem(text = { Text("Copy Address") }, onClick = {
                                menuExpanded = false
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(currentUrl))
                                state.statusBanner = "Address copied"
                            })
                            DropdownMenuItem(text = { Text("Share Page") }, leadingIcon = { Icon(Icons.Default.Share, null) }, onClick = {
                                menuExpanded = false
                                val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_TEXT, currentUrl)
                                }
                                context.startActivity(android.content.Intent.createChooser(share, "Share"))
                            })
                            DropdownMenuItem(text = { Text("Print / Save as PDF") }, onClick = {
                                menuExpanded = false
                                state.printCurrentPage(context)
                            })
                            DropdownMenuItem(text = { Text("Save Page Offline") }, onClick = {
                                menuExpanded = false
                                state.saveCurrentPageOffline(context)
                            })
                            DropdownMenuItem(text = { Text("Translate Page (${state.settings.translateTargetLang.uppercase()})") }, onClick = {
                                menuExpanded = false
                                state.translateCurrentPage()
                            })
                            DropdownMenuItem(text = { Text("Scroll to Top") }, onClick = {
                                menuExpanded = false
                                state.scrollToTop()
                            })
                        }
                        DropdownMenuItem(text = { Text(if (state.isBookmarked(currentUrl)) "Remove Bookmark" else "Bookmark Page") }, leadingIcon = { Icon(Icons.Default.Star, null) }, onClick = { menuExpanded = false; state.toggleBookmarkForCurrent() })
                        DropdownMenuItem(text = { Text("Reading Mode") }, onClick = { menuExpanded = false; state.openReaderMode() })
                        DropdownMenuItem(text = { Text(if (state.elementPickerActive) "Stop Hiding Elements" else "Hide Element") }, onClick = { menuExpanded = false; state.toggleElementPicker() })
                        DropdownMenuItem(text = { Text("Floating Video (PiP)") }, onClick = { menuExpanded = false; onEnterPiP() })
                        DropdownMenuItem(text = { Text("Find in Page") }, onClick = { menuExpanded = false; state.findInPageVisible = true })
                        val host = currentUrl.let { runCatching { Uri.parse(it).host?.lowercase() }.getOrNull() }
                        val shieldPaused = host != null && state.shieldAllowlist.contains(host)
                        DropdownMenuItem(text = { Text(if (shieldPaused) "Resume Shield on Site" else "Pause Shield on Site (${state.blockedCountForTab} blocked)") }, onClick = { menuExpanded = false; state.toggleShieldForCurrentSite() })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Extensions (${state.extensions.count { it.enabled }} active)") }, onClick = { menuExpanded = false; state.activePanel = ActivePanel.EXTENSIONS })
                        DropdownMenuItem(text = { Text("Bookmarks") }, onClick = { menuExpanded = false; state.activePanel = ActivePanel.BOOKMARKS })
                        DropdownMenuItem(text = { Text("History") }, onClick = { menuExpanded = false; state.activePanel = ActivePanel.HISTORY })
                        DropdownMenuItem(text = { Text("Downloads") }, onClick = { menuExpanded = false; state.activePanel = ActivePanel.DOWNLOADS })
                        DropdownMenuItem(text = { Text("Passwords Vault") }, onClick = { menuExpanded = false; state.activePanel = ActivePanel.PASSWORDS })
                        DropdownMenuItem(text = { Text("Hidden Elements") }, onClick = { menuExpanded = false; state.activePanel = ActivePanel.HIDDEN_ELEMENTS })
                        DropdownMenuItem(text = { Text("DevTools Console") }, onClick = { menuExpanded = false; state.activePanel = ActivePanel.DEVTOOLS })
                        DropdownMenuItem(text = { Text("Settings") }, onClick = { menuExpanded = false; state.activePanel = ActivePanel.SETTINGS })
                    }
                }
            }
        }

        if (state.settings.addressBarAtTop) {
            omniboxBar()
        }

        // Bookmarks Bar (when enabled in Settings)
        if (state.settings.showsBookmarksBar && state.bookmarks.isNotEmpty() && state.activePanel == ActivePanel.NONE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.bookmarks.take(20).forEach { bm ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(p.wash)
                            .clickable { state.navigate(bm.url) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(bm.title.ifBlank { bm.url }, color = p.ink, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Main Page Card(s)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(p.ground)
        ) {
            val primaryTab = state.activeTab
            val secondaryTab = state.splitTabId?.let { id -> state.tabs.firstOrNull { it.id == id } }

            if (primaryTab != null) {
                if (secondaryTab != null && secondaryTab.id != primaryTab.id) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .border(
                                    width = if (!state.focusedSplitIsSecondary) 1.5.dp else 0.dp,
                                    color = if (!state.focusedSplitIsSecondary) p.ink.copy(alpha = 0.25f) else Color.Transparent
                                )
                                .clickable { state.focusedSplitIsSecondary = false }
                        ) {
                            TabContentArea(primaryTab, state)
                        }
                        HorizontalDivider(color = p.hairline, thickness = 2.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .border(
                                    width = if (state.focusedSplitIsSecondary) 1.5.dp else 0.dp,
                                    color = if (state.focusedSplitIsSecondary) p.ink.copy(alpha = 0.25f) else Color.Transparent
                                )
                                .clickable { state.focusedSplitIsSecondary = true }
                        ) {
                            TabContentArea(secondaryTab, state)
                        }
                    }
                } else {
                    TabContentArea(primaryTab, state)
                }
            }

            // Loading progress hairline
            if (state.pageProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { state.pageProgress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopCenter),
                    color = p.ink,
                    trackColor = Color.Transparent
                )
            }

            // Autocomplete overlay (History + Live Search Suggestions) when typing in omnibox
            if (state.omniboxFocused && state.omniboxText.isNotBlank()) {
                val historyMatches = remember(state.omniboxText, state.history.size) {
                    state.history.filter {
                        it.url.contains(state.omniboxText, true) || it.title.contains(state.omniboxText, true)
                    }.take(4)
                }
                val suggestMatches = state.liveSuggestions.take(4)
                if (historyMatches.isNotEmpty() || suggestMatches.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.ground)
                            .border(0.5.dp, p.hairline, RoundedCornerShape(12.dp))
                    ) {
                        historyMatches.forEach { h ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusManager.clearFocus()
                                        state.navigate(h.url)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = p.muted, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(h.title.ifBlank { h.url }, color = p.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(h.url, color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        suggestMatches.forEach { s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusManager.clearFocus()
                                        state.navigate(s)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = p.faint, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(s, color = p.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Find in page bar
            if (state.findInPageVisible) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(p.wash)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = state.findQuery,
                        onValueChange = {
                            state.findQuery = it
                            state.findNext(it, true)
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = p.ink, fontSize = 14.sp),
                        cursorBrush = SolidColor(p.ink),
                        modifier = Modifier.weight(1f)
                    )
                    if (state.findMatchText.isNotEmpty()) {
                        Text(state.findMatchText, color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                    TextButton(onClick = { state.findNext(state.findQuery, false) }) { Text("Prev", color = p.ink) }
                    TextButton(onClick = { state.findNext(state.findQuery, true) }) { Text("Next", color = p.ink) }
                    IconButton(onClick = { state.findInPageVisible = false; state.clearFind() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close find", tint = p.muted)
                    }
                }
            }

            // Site permission prompt (Camera / Mic / Location)
            state.pendingSitePermission?.let { perm ->
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.wash)
                        .border(0.5.dp, p.hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow ${perm.origin} to ${perm.description}?", color = p.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = perm.onDeny) { Text("Deny", color = p.muted) }
                    TextButton(onClick = perm.onAllow) { Text("Allow", color = p.safe) }
                }
            }

            // Save password prompt
            state.pendingSaveCredential?.let { prompt ->
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.wash)
                        .border(0.5.dp, p.hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Save login for ${prompt.siteName}?", color = p.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { state.pendingSaveCredential = null }) { Text("Not now", color = p.muted) }
                    TextButton(onClick = { state.saveCredential(prompt) }) { Text("Save", color = p.safe) }
                }
            }

            // Site Card overlay (tapping SSL dot in omnibox)
            if (state.siteCardVisible) {
                val currentUrl = state.focusedTab?.url.orEmpty()
                val host = runCatching { Uri.parse(currentUrl).host?.lowercase() }.getOrNull() ?: currentUrl
                val isHttps = currentUrl.startsWith("https://", true)
                val sitePref = state.getSitePref(host)
                val shieldPaused = state.shieldAllowlist.contains(host)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                        .clickable { state.siteCardVisible = false }
                ) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(10.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.ground)
                            .border(0.5.dp, p.hairline, RoundedCornerShape(14.dp))
                            .clickable(enabled = false) {}
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(if (isHttps) p.safe else p.unsafe))
                            Text(host.ifBlank { "Site" }, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(if (isHttps) "Encrypted" else "Not encrypted", color = if (isHttps) p.safe else p.unsafe, fontSize = 12.sp)
                        }
                        HorizontalDivider(color = p.hairline, thickness = 0.5.dp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Shield (${state.blockedCountForTab} blocked)", color = p.ink, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { state.toggleShieldForCurrentSite() }) {
                                Text(if (shieldPaused) "Resume" else "Pause", color = p.ink)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Desktop site", color = p.ink, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { state.toggleSiteDesktop(host) }) {
                                Text(if (sitePref.desktopMode) "On" else "Off", color = p.ink)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Keep This Site Awake", color = p.ink, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { state.toggleSiteKeepAwake(host) }) {
                                Text(if (sitePref.keepAwake) "On" else "Off", color = p.ink)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Page Zoom", color = p.ink, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { state.adjustSiteZoom(host, -10) }) { Text("−", color = p.ink) }
                            Text("${sitePref.zoomPercent}%", color = p.muted, fontSize = 13.sp)
                            TextButton(onClick = { state.adjustSiteZoom(host, 10) }) { Text("+", color = p.ink) }
                        }
                        val activeExts = state.extensions.count {
                            it.enabled && com.searchdroid.browser.engine.ExtensionsEngine.matches(it.matchPattern, currentUrl)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Extensions on this site ($activeExts)", color = p.ink, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                state.siteCardVisible = false
                                state.activePanel = ActivePanel.EXTENSIONS
                            }) { Text("Manage", color = p.muted) }
                        }
                        HorizontalDivider(color = p.hairline, thickness = 0.5.dp)
                        TextButton(onClick = {
                            state.clearSiteDataForCurrent()
                            state.siteCardVisible = false
                        }) {
                            Text("Clear Site Data & Storage", color = p.unsafe, fontSize = 13.sp)
                        }
                    }
                }
            }

            // Link Peek Overlay
            state.peekUrl?.let { peek ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable { state.peekUrl = null }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.ground)
                            .border(0.5.dp, p.hairline, RoundedCornerShape(14.dp))
                            .clickable(enabled = false) {}
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(peek, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                state.newTab(url = peek, select = true)
                                state.peekUrl = null
                            }) { Text("Open in Tab", color = p.ink, fontSize = 12.5.sp) }
                            IconButton(onClick = { state.peekUrl = null }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Close peek", tint = p.muted, modifier = Modifier.size(16.dp))
                            }
                        }
                        HorizontalDivider(color = p.hairline, thickness = 0.5.dp)
                        WebViewPane(
                            tab = com.searchdroid.browser.model.TabItem(id = "peek-${peek.hashCode()}", url = peek),
                            state = state,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }

            // Full-screen Panel Host
            SearchPanelHost(
                state = state,
                onPickImportFile = onPickImportFile,
                onExportBackup = onExportBackup,
                onExportBookmarks = onExportBookmarks,
                onExportHistory = onExportHistory,
                onExportSpaces = onExportSpaces,
                onExportPasswords = onExportPasswords,
                isDefaultBrowser = isDefaultBrowser,
                onRequestDefaultBrowser = onRequestDefaultBrowser
            )

            // Status toast banner (rendered above panels so feedback is always visible)
            state.statusBanner?.let { msg ->
                LaunchedEffect(msg) {
                    kotlinx.coroutines.delay(3500)
                    if (state.statusBanner == msg) state.statusBanner = null
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(p.ink)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(msg, color = p.ground, fontSize = 12.sp)
                }
            }
        }

        if (!state.settings.addressBarAtTop) {
            omniboxBar()
        }
    }

    state.pendingJsDialog?.let { dlg ->
        var promptInput by remember(dlg) { mutableStateOf(dlg.defaultValue) }
        AlertDialog(
            onDismissRequest = dlg.onCancel,
            title = { Text(dlg.host) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(dlg.message)
                    if (dlg.kind == "prompt") {
                        OutlinedTextField(value = promptInput, onValueChange = { promptInput = it }, singleLine = true)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dlg.onConfirm(if (dlg.kind == "prompt") promptInput else null) }) { Text("OK") }
            },
            dismissButton = if (dlg.kind != "alert") {
                { TextButton(onClick = dlg.onCancel) { Text("Cancel") } }
            } else null
        )
    }

    state.pendingSslWarning?.let { ssl ->
        AlertDialog(
            onDismissRequest = ssl.onCancel,
            title = { Text("Connection Not Private") },
            text = { Text("${ssl.host}: ${ssl.reason}\n\nProceeding may expose your data.") },
            confirmButton = {
                TextButton(onClick = ssl.onCancel) { Text("Go Back (Safe)", color = p.ink, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = ssl.onProceed) { Text("Proceed anyway", color = p.unsafe) }
            }
        )
    }

    state.imageContextUrl?.let { imgUrl ->
        AlertDialog(
            onDismissRequest = { state.imageContextUrl = null },
            title = { Text("Image") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(imgUrl, color = p.muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = {
                        state.startDownload(imgUrl, null, null, "image/*")
                        state.imageContextUrl = null
                    }) { Text("Save Image", color = p.ink) }
                    TextButton(onClick = {
                        state.newTab(url = imgUrl, select = true)
                        state.imageContextUrl = null
                    }) { Text("Open Image in New Tab", color = p.ink) }
                    TextButton(onClick = {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(imgUrl))
                        state.statusBanner = "Image URL copied"
                        state.imageContextUrl = null
                    }) { Text("Copy Image URL", color = p.ink) }
                }
            },
            confirmButton = {
                TextButton(onClick = { state.imageContextUrl = null }) { Text("Close", color = p.muted) }
            }
        )
    }
}

@Composable
private fun TabContentArea(tab: com.searchdroid.browser.model.TabItem, state: BrowserState) {
    val p = LocalSearchPalette.current
    if (tab.url.isBlank()) {
        val wallColor = when (state.settings.blankWallStyle) {
            BlankWallStyle.PLAIN -> p.ground
            else -> Color(state.settings.blankWallStyle.colorHex)
        }
        Box(
            modifier = Modifier.fillMaxSize().background(wallColor),
            contentAlignment = Alignment.Center
        ) {
            if (tab.isPrivate) {
                Text(
                    "Private Tab",
                    color = p.muted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                )
            } else {
                // Ultra-minimal quiet Search pill mark, matching Mac Search's blank tab
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = 56.dp, height = 26.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(p.wash),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "S",
                            color = p.muted,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (state.settings.showQuickTilesOnBlankTab) {
                        val tiles = remember(state.bookmarks.size, state.history.size) {
                            (state.bookmarks.map { it.title to it.url } + state.history.sortedByDescending { it.visitsCount }.map { it.title to it.url })
                                .distinctBy { it.second }
                                .take(5)
                        }
                        if (tiles.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                tiles.forEach { (title, url) ->
                                    val letter = (title.firstOrNull() ?: 'S').uppercaseChar().toString()
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(p.wash)
                                            .clickable { state.navigate(url) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(letter, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        WebViewPane(tab = tab, state = state, modifier = Modifier.fillMaxSize())
    }
}
