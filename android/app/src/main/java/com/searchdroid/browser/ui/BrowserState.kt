package com.searchdroid.browser.ui

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.searchdroid.browser.data.MacTransfer
import com.searchdroid.browser.data.SearchStorage
import com.searchdroid.browser.engine.Curtain
import com.searchdroid.browser.engine.Shield
import com.searchdroid.browser.model.*
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

enum class ActivePanel {
    NONE, TABS, BOOKMARKS, HISTORY, DOWNLOADS, PASSWORDS, HIDDEN_ELEMENTS, EXTENSIONS, DEVTOOLS, SETTINGS, READER
}

data class ReaderArticle(
    val title: String,
    val blocks: List<Pair<String, String>>
)

data class PendingCredentialPrompt(
    val url: String,
    val siteName: String,
    val username: String,
    val password: String
)

data class PendingSitePermission(
    val origin: String,
    val description: String,
    val onAllow: () -> Unit,
    val onDeny: () -> Unit
)

data class PendingJsDialog(
    val kind: String, // "alert", "confirm", "prompt"
    val host: String,
    val message: String,
    val defaultValue: String = "",
    val onConfirm: (String?) -> Unit,
    val onCancel: () -> Unit
)

data class PendingSslWarning(
    val host: String,
    val reason: String,
    val onProceed: () -> Unit,
    val onCancel: () -> Unit
)

class BrowserState(private val context: Context) {
    private val storage = SearchStorage(context)

    var settings by mutableStateOf(storage.loadSettings())
        private set

    val profiles = mutableStateListOf<ProfileItem>().apply { addAll(storage.loadProfiles()) }
    val spaces = mutableStateListOf<SpaceItem>().apply { addAll(storage.loadSpaces()) }
    val tabs = mutableStateListOf<TabItem>().apply { addAll(storage.loadTabs()) }
    val bookmarks = mutableStateListOf<BookmarkItem>().apply { addAll(storage.loadBookmarks()) }
    val history = mutableStateListOf<HistoryEntry>().apply { addAll(storage.loadHistory()) }
    val downloads = mutableStateListOf<DownloadItem>().apply { addAll(storage.loadDownloads()) }
    val accounts = mutableStateListOf<SavedAccount>().apply { addAll(storage.loadAccounts()) }
    val hiddenSelectors = mutableStateMapOf<String, List<String>>().apply { putAll(storage.loadHiddenSelectors()) }
    val shieldAllowlist = mutableStateListOf<String>().apply { addAll(storage.loadShieldAllowlist()) }
    val extensions = mutableStateListOf<ExtensionItem>().apply { addAll(storage.loadExtensions()) }
    val sitePrefs = mutableStateMapOf<String, SitePreference>().apply { putAll(storage.loadSitePrefs()) }
    val closedTabs = mutableStateListOf<TabItem>()
    val consoleLogs = mutableStateListOf<String>()
    val liveSuggestions = mutableStateListOf<String>()

    var activeTabId by mutableStateOf(tabs.firstOrNull()?.id ?: "")
    var splitTabId by mutableStateOf<String?>(null)
    var focusedSplitIsSecondary by mutableStateOf(false)

    var activePanel by mutableStateOf(ActivePanel.NONE)
    var siteCardVisible by mutableStateOf(false)
    var peekUrl by mutableStateOf<String?>(null)
    var imageContextUrl by mutableStateOf<String?>(null)
    var omniboxFocused by mutableStateOf(false)
    var omniboxText by mutableStateOf("")
    var findInPageVisible by mutableStateOf(false)
    var findQuery by mutableStateOf("")
    var findMatchText by mutableStateOf("")
    var elementPickerActive by mutableStateOf(false)
    var readerArticle by mutableStateOf<ReaderArticle?>(null)
    var pendingSaveCredential by mutableStateOf<PendingCredentialPrompt?>(null)
    var pendingSitePermission by mutableStateOf<PendingSitePermission?>(null)
    var pendingJsDialog by mutableStateOf<PendingJsDialog?>(null)
    var pendingSslWarning by mutableStateOf<PendingSslWarning?>(null)
    var statusBanner by mutableStateOf<String?>(null)
    var lastTransferMessage by mutableStateOf<String?>(null)
    var pageProgress by mutableStateOf(0)
    var blockedCountForTab by mutableStateOf(0)
    var canGoBackCurrent by mutableStateOf(false)
    var fullscreenVideoView by mutableStateOf<android.view.View?>(null)
    var fullscreenVideoCallback by mutableStateOf<android.webkit.WebChromeClient.CustomViewCallback?>(null)
    var onOpenFileChooser: ((android.webkit.ValueCallback<Array<Uri>>) -> Unit)? = null

    // Lazy WebView pool: only allocated when a tab is actually visited
    private val webViews = mutableMapOf<String, WebView>()

    init {
        Shield.updateCustomFilters(settings.customFilters, settings.usesCustomFilters)
        when (settings.startupMode) {
            StartupMode.NEW_TAB -> {
                val t = TabItem(spaceId = settings.activeSpaceId)
                tabs.add(t)
                activeTabId = t.id
            }
            StartupMode.HOME -> {
                val t = TabItem(url = settings.homePageUrl, spaceId = settings.activeSpaceId)
                tabs.add(t)
                activeTabId = t.id
            }
            StartupMode.RESTORE_SESSION -> {
                if (tabs.isEmpty()) {
                    tabs.add(TabItem(spaceId = settings.activeSpaceId))
                    activeTabId = tabs.first().id
                } else {
                    wakeTab(activeTabId)
                }
            }
        }
        omniboxText = activeTab?.url.orEmpty()
    }

    val activeTab: TabItem?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

    val focusedTab: TabItem?
        get() = if (splitTabId != null && focusedSplitIsSecondary) {
            tabs.firstOrNull { it.id == splitTabId } ?: activeTab
        } else activeTab

    val activeSpace: SpaceItem
        get() = spaces.firstOrNull { it.id == settings.activeSpaceId } ?: spaces.first()

    val spaceTabs: List<TabItem>
        get() = tabs.filter { it.spaceId == activeSpace.id }

    fun getOrCreateWebView(tabId: String, factory: (String) -> WebView): WebView {
        return webViews[tabId] ?: factory(tabId).also { webViews[tabId] = it }
    }

    fun getExistingWebView(tabId: String): WebView? = webViews[tabId]

    fun wakeTab(tabId: String) {
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx >= 0 && tabs[idx].isSleeping) {
            tabs[idx] = tabs[idx].copy(isSleeping = false, lastActiveMs = System.currentTimeMillis())
        }
    }

    fun selectTab(tabId: String) {
        activeTabId = tabId
        wakeTab(tabId)
        val tab = tabs.firstOrNull { it.id == tabId }
        omniboxText = tab?.url.orEmpty()
        blockedCountForTab = 0
        activePanel = ActivePanel.NONE
    }

    fun switchAdjacentTab(delta: Int) {
        val list = spaceTabs
        if (list.size <= 1) return
        val cur = list.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
        val nextIdx = (cur + delta + list.size) % list.size
        selectTab(list[nextIdx].id)
    }

    fun newTab(url: String = "", isPrivate: Boolean = false, select: Boolean = true): TabItem {
        val tab = TabItem(
            url = url,
            title = if (url.isEmpty()) (if (isPrivate) "Private Tab" else "New Tab") else url,
            isPrivate = isPrivate,
            spaceId = activeSpace.id,
            isSleeping = !select
        )
        val insertIdx = if (settings.newTabAfterCurrent) {
            val cur = tabs.indexOfFirst { it.id == activeTabId }
            if (cur >= 0) cur + 1 else tabs.size
        } else tabs.size
        tabs.add(insertIdx, tab)
        if (select) {
            activeTabId = tab.id
            omniboxText = url
            activePanel = ActivePanel.NONE
        }
        storage.saveTabs(tabs)
        return tab
    }

    fun closeTab(tabId: String) {
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx < 0) return
        val removed = tabs[idx]
        if (!removed.isPrivate && removed.url.isNotBlank()) {
            closedTabs.add(0, removed)
            if (closedTabs.size > 20) closedTabs.removeAt(closedTabs.lastIndex)
        }
        webViews.remove(tabId)?.destroy()
        tabs.removeAt(idx)
        if (removed.isPrivate && tabs.none { it.isPrivate }) {
            android.webkit.CookieManager.getInstance().flush()
        }
        if (splitTabId == tabId) splitTabId = null
        if (tabs.isEmpty()) {
            newTab()
        } else if (activeTabId == tabId) {
            val next = tabs.getOrNull(idx.coerceAtMost(tabs.lastIndex)) ?: tabs.first()
            selectTab(next.id)
        }
        storage.saveTabs(tabs)
    }

    fun closeOtherTabsInSpace() {
        val spaceId = activeSpace.id
        val toClose = tabs.filter { it.spaceId == spaceId && !it.isPinned && it.id != activeTabId && it.id != splitTabId }
        toClose.forEach { t ->
            if (!t.isPrivate && t.url.isNotBlank()) closedTabs.add(0, t)
            webViews.remove(t.id)?.destroy()
            tabs.remove(t)
        }
        storage.saveTabs(tabs)
        statusBanner = "Closed ${toClose.size} tabs"
    }

    fun reopenClosedTab() {
        val last = closedTabs.removeFirstOrNull() ?: return
        newTab(url = last.url, isPrivate = false, select = true)
        statusBanner = "Reopened ${last.title}"
    }

    fun duplicateCurrentTab() {
        val cur = focusedTab ?: return
        newTab(url = cur.url, isPrivate = cur.isPrivate, select = true)
    }

    fun reloadFromOrigin() {
        val wv = webViews[focusedTab?.id] ?: return
        wv.clearCache(true)
        wv.reload()
        statusBanner = "Reloaded from origin"
    }

    fun printCurrentPage(activityContext: Context) {
        val wv = webViews[focusedTab?.id] ?: return
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as? android.print.PrintManager ?: return
        val jobName = (focusedTab?.title?.takeIf { it.isNotBlank() } ?: "Search Page")
        val adapter = wv.createPrintDocumentAdapter(jobName)
        printManager.print(jobName, adapter, android.print.PrintAttributes.Builder().build())
    }

    fun saveCurrentPageOffline(activityContext: Context) {
        val wv = webViews[focusedTab?.id] ?: return
        val rawTitle = (focusedTab?.title?.takeIf { it.isNotBlank() } ?: "offline_page")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(40)
            .ifBlank { "offline_page" }
        val dir = java.io.File(activityContext.filesDir, "Search/Offline").apply { mkdirs() }
        val file = java.io.File(dir, "${rawTitle}_${System.currentTimeMillis()}.mht")
        wv.saveWebArchive(file.absolutePath, false) { savedPath ->
            if (!savedPath.isNullOrBlank()) {
                val savedFile = java.io.File(savedPath)
                downloads.add(
                    0,
                    DownloadItem(
                        fileName = savedFile.name,
                        url = "file://$savedPath",
                        mimeType = "multipart/related",
                        status = "Offline Page"
                    )
                )
                storage.saveDownloads(downloads)
                statusBanner = "Saved offline: ${savedFile.name}"
            } else {
                statusBanner = "Could not save offline page"
            }
        }
    }

    fun translateCurrentPage() {
        val url = focusedTab?.url ?: return
        if (!url.startsWith("http", true)) return
        val encoded = URLEncoder.encode(url, "UTF-8")
        val target = settings.translateTargetLang.ifBlank { "it" }
        navigate("https://translate.google.com/translate?sl=auto&tl=$target&u=$encoded")
    }

    fun togglePin(tabId: String) {
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx >= 0) {
            tabs[idx] = tabs[idx].copy(isPinned = !tabs[idx].isPinned)
            storage.saveTabs(tabs)
        }
    }

    fun toggleKeepAwake(tabId: String) {
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx >= 0) {
            tabs[idx] = tabs[idx].copy(keepAwake = !tabs[idx].keepAwake)
            storage.saveTabs(tabs)
        }
    }

    fun toggleSplitWith(tabId: String) {
        if (splitTabId == tabId) {
            splitTabId = null
        } else {
            wakeTab(tabId)
            splitTabId = tabId
        }
    }

    fun setTabGroup(tabId: String, groupName: String?) {
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx >= 0) {
            tabs[idx] = tabs[idx].copy(groupName = groupName?.trim()?.takeIf { it.isNotEmpty() })
            storage.saveTabs(tabs)
        }
    }

    fun checkSleepInactiveTabs() {
        if (!settings.sleepsTabs || settings.sleepAfterMinutes <= 0) return
        val cutoffMs = System.currentTimeMillis() - (settings.sleepAfterMinutes * 60_000L)
        var changed = false
        for (i in tabs.indices) {
            val t = tabs[i]
            if (t.id != activeTabId && t.id != splitTabId && !t.isPinned && !t.keepAwake && !t.isSleeping && t.lastActiveMs < cutoffMs) {
                webViews.remove(t.id)?.destroy()
                tabs[i] = t.copy(isSleeping = true)
                changed = true
            }
        }
        if (changed) storage.saveTabs(tabs)
    }

    fun activeWebViewCount(): Int = webViews.size

    fun sleepingTabCount(): Int = tabs.count { it.isSleeping }

    fun sleepAllBackgroundTabsNow() {
        var slept = 0
        for (i in tabs.indices) {
            val t = tabs[i]
            if (t.id != activeTabId && t.id != splitTabId && !t.isPinned && !t.keepAwake && !t.isSleeping) {
                webViews.remove(t.id)?.destroy()
                tabs[i] = t.copy(isSleeping = true)
                slept++
            }
        }
        if (slept > 0) {
            storage.saveTabs(tabs)
            statusBanner = "Put $slept background tab(s) to sleep"
        } else {
            statusBanner = "No eligible background tabs to sleep"
        }
    }

    fun displayHostOrUrl(rawUrl: String): String {
        if (rawUrl.isBlank()) return ""
        if (!settings.showOnlySiteInOmnibox) return rawUrl
        return runCatching { Uri.parse(rawUrl).host?.removePrefix("www.") ?: rawUrl }.getOrDefault(rawUrl)
    }

    fun privacyHeaders(): Map<String, String> =
        if (settings.sendsPrivacySignal) mapOf("Sec-GPC" to "1", "DNT" to "1") else emptyMap()

    fun navigate(input: String, tabId: String = focusedTab?.id ?: activeTabId) {
        val raw = input.trim()
        if (raw.isEmpty()) return
        val resolved = resolveUrlOrSearch(raw)
        val clean = if (settings.removesClickIDs) Shield.stripClickIds(resolved) else resolved
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx >= 0) {
            tabs[idx] = tabs[idx].copy(url = clean, isSleeping = false)
            if (tabId == activeTabId) omniboxText = clean
            webViews[tabId]?.loadUrl(clean, privacyHeaders())
            storage.saveTabs(tabs)
        }
    }

    fun resolveUrlOrSearch(input: String): String = resolveInput(input, settings)

    companion object {
        fun resolveInput(input: String, settings: BrowserSettings): String {
            val trimmed = input.trim()
            if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) || trimmed.startsWith("about:", true) || trimmed.startsWith("file://", true)) {
                return trimmed
            }
            // Quick search bangs (!yt, !w, !gh, !ddg, !g, !b)
            val bangParts = trimmed.split(Regex("\\s+"), limit = 2)
            if (bangParts.size == 2 && bangParts[0].startsWith("!")) {
                val q = URLEncoder.encode(bangParts[1], "UTF-8")
                when (bangParts[0].lowercase()) {
                    "!g" -> return "https://www.google.com/search?q=$q"
                    "!ddg" -> return "https://duckduckgo.com/?q=$q"
                    "!yt" -> return "https://m.youtube.com/results?search_query=$q"
                    "!w" -> return "https://en.wikipedia.org/wiki/Special:Search?search=$q"
                    "!gh" -> return "https://github.com/search?q=$q"
                    "!b" -> return "https://search.brave.com/search?q=$q"
                }
            }
            if (!trimmed.contains(" ") && trimmed.contains(".") && !trimmed.endsWith(".")) {
                return "https://$trimmed"
            }
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val custom = settings.customSearchUrl.trim()
            if (custom.contains("%s") && (custom.startsWith("http://", true) || custom.startsWith("https://", true))) {
                return custom.replace("%s", encoded)
            }
            return settings.searchEngine.searchUrlTemplate.replace("%s", encoded)
        }
    }

    fun onPageMetaUpdated(tabId: String, url: String, title: String?) {
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx >= 0) {
            val t = tabs[idx]
            tabs[idx] = t.copy(
                url = url,
                title = title?.takeIf { it.isNotBlank() } ?: url,
                lastActiveMs = System.currentTimeMillis()
            )
            if (tabId == activeTabId && !omniboxFocused) {
                omniboxText = url
            }
            if (tabId == focusedTab?.id) {
                canGoBackCurrent = webViews[tabId]?.canGoBack() == true
            }
            if (!t.isPrivate && url.startsWith("http")) {
                recordHistory(url, title ?: url)
            }
            storage.saveTabs(tabs)
        }
    }

    private fun recordHistory(url: String, title: String) {
        val existingIdx = history.indexOfFirst { it.url == url }
        if (existingIdx >= 0) {
            val old = history[existingIdx]
            history.removeAt(existingIdx)
            history.add(0, old.copy(title = title.ifBlank { old.title }, visitsCount = old.visitsCount + 1, lastVisitedMs = System.currentTimeMillis()))
        } else {
            history.add(0, HistoryEntry(url = url, title = title, visitsCount = 1, lastVisitedMs = System.currentTimeMillis()))
        }
        storage.saveHistory(history)
    }

    fun goHome() {
        activePanel = ActivePanel.NONE
        siteCardVisible = false
        findInPageVisible = false
        val home = settings.homePageUrl.trim()
        if (home.isNotEmpty()) {
            navigate(home)
        } else {
            val tabId = focusedTab?.id ?: activeTabId
            val idx = tabs.indexOfFirst { it.id == tabId }
            if (idx >= 0) {
                webViews.remove(tabId)?.destroy()
                tabs[idx] = tabs[idx].copy(url = "", title = "New Tab")
                if (tabId == activeTabId) omniboxText = ""
                canGoBackCurrent = false
                storage.saveTabs(tabs)
            }
        }
    }

    fun toggleBookmarkForCurrent() {
        val tab = focusedTab ?: return
        if (tab.url.isBlank()) return
        val existing = bookmarks.indexOfFirst { it.url == tab.url }
        if (existing >= 0) {
            bookmarks.removeAt(existing)
            statusBanner = "Bookmark removed"
        } else {
            bookmarks.add(0, BookmarkItem(title = tab.title, url = tab.url, profileId = settings.activeProfileId))
            statusBanner = "Bookmarked"
        }
        storage.saveBookmarks(bookmarks)
    }

    fun isBookmarked(url: String): Boolean = bookmarks.any { it.url == url }

    fun updateBookmark(id: String, title: String, url: String, folder: String) {
        val idx = bookmarks.indexOfFirst { it.id == id }
        if (idx >= 0) {
            bookmarks[idx] = bookmarks[idx].copy(title = title.trim().ifBlank { url }, url = url.trim(), folder = folder.trim())
            storage.saveBookmarks(bookmarks)
            statusBanner = "Bookmark updated"
        }
    }

    fun deleteBookmark(id: String) {
        bookmarks.removeAll { it.id == id }
        storage.saveBookmarks(bookmarks)
    }

    fun toggleShieldForCurrentSite() {
        val host = focusedTab?.url?.let { Uri.parse(it).host?.lowercase() } ?: return
        if (shieldAllowlist.contains(host)) {
            shieldAllowlist.remove(host)
            statusBanner = "Shield enabled for $host"
        } else {
            shieldAllowlist.add(host)
            statusBanner = "Shield paused for $host"
        }
        storage.saveShieldAllowlist(shieldAllowlist.toSet())
        webViews[focusedTab?.id]?.reload()
    }

    fun addShieldAllowlistHost(raw: String) {
        val cleaned = raw.trim().lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
            .trim()
        if (cleaned.isBlank() || !cleaned.contains(".")) {
            statusBanner = "Enter a valid domain (e.g. example.com)"
            return
        }
        if (!shieldAllowlist.contains(cleaned)) {
            shieldAllowlist.add(cleaned)
            storage.saveShieldAllowlist(shieldAllowlist.toSet())
            statusBanner = "Shield paused for $cleaned"
        }
    }

    fun removeShieldAllowlistHost(host: String) {
        if (shieldAllowlist.remove(host)) {
            storage.saveShieldAllowlist(shieldAllowlist.toSet())
            statusBanner = "Shield re-enabled for $host"
        }
    }

    fun addHiddenSelector(host: String, selector: String) {
        val h = host.lowercase()
        val list = hiddenSelectors[h].orEmpty().toMutableList()
        if (!list.contains(selector)) {
            list.add(selector)
            hiddenSelectors[h] = list
            storage.saveHiddenSelectors(hiddenSelectors.toMap())
        }
        elementPickerActive = false
        statusBanner = "Element hidden on $h"
    }

    fun removeHiddenSelector(host: String, selector: String) {
        val h = host.lowercase()
        val list = hiddenSelectors[h].orEmpty().filterNot { it == selector }
        if (list.isEmpty()) hiddenSelectors.remove(h) else hiddenSelectors[h] = list
        storage.saveHiddenSelectors(hiddenSelectors.toMap())
        webViews[focusedTab?.id]?.reload()
    }

    fun toggleElementPicker() {
        val wv = webViews[focusedTab?.id] ?: return
        if (elementPickerActive) {
            wv.evaluateJavascript("window.__searchDroidStopPicker && window.__searchDroidStopPicker();", null)
            elementPickerActive = false
        } else {
            wv.evaluateJavascript(Curtain.ENABLE_ELEMENT_PICKER_JS, null)
            elementPickerActive = true
            statusBanner = "Tap any element to hide it forever"
        }
    }

    fun openReaderMode() {
        val wv = webViews[focusedTab?.id] ?: return
        wv.evaluateJavascript(Curtain.EXTRACT_READER_JS) { raw ->
            try {
                // evaluateJavascript returns a JSON-encoded string
                val unescaped = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                    JSONObject("{\"v\":$raw}").getString("v")
                } else raw
                val obj = JSONObject(unescaped)
                val title = obj.optString("title", focusedTab?.title ?: "Article")
                val arr = obj.optJSONArray("blocks")
                val blocks = mutableListOf<Pair<String, String>>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val b = arr.getJSONObject(i)
                        blocks.add(b.optString("tag", "p") to b.optString("text", ""))
                    }
                }
                readerArticle = ReaderArticle(title, blocks)
                activePanel = ActivePanel.READER
            } catch (_: Exception) {
                statusBanner = "Couldn't extract article for Reading Mode"
            }
        }
    }

    fun startDownload(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {
        try {
            val fileName = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(fileName)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                userAgent?.let { addRequestHeader("User-Agent", it) }
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            downloads.add(0, DownloadItem(fileName = fileName, url = url, mimeType = mimeType.orEmpty(), status = "Downloading"))
            storage.saveDownloads(downloads)
            statusBanner = "Downloading $fileName"
        } catch (e: Exception) {
            statusBanner = "Download failed: ${e.message}"
        }
    }

    fun saveCredential(prompt: PendingCredentialPrompt) {
        val existingIdx = accounts.indexOfFirst { it.url == prompt.url && it.username == prompt.username }
        val item = SavedAccount(
            siteName = prompt.siteName,
            url = prompt.url,
            username = prompt.username,
            password = prompt.password
        )
        if (existingIdx >= 0) accounts[existingIdx] = item else accounts.add(0, item)
        storage.saveAccounts(accounts)
        pendingSaveCredential = null
        statusBanner = "Password saved in Vault"
    }

    fun autofillAccount(account: SavedAccount) {
        val wv = webViews[focusedTab?.id] ?: return
        wv.evaluateJavascript(Curtain.buildAutofillJs(account.username, account.password), null)
        activePanel = ActivePanel.NONE
        statusBanner = "Filled ${account.username}"
    }

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        settings = transform(settings)
        Shield.updateCustomFilters(settings.customFilters, settings.usesCustomFilters)
        storage.saveSettings(settings)
    }

    fun selectSpace(spaceId: String) {
        updateSettings { it.copy(activeSpaceId = spaceId) }
        val firstTab = tabs.firstOrNull { it.spaceId == spaceId }
        if (firstTab != null) {
            selectTab(firstTab.id)
        } else {
            newTab()
        }
    }

    fun addSpace(name: String, colour: Int) {
        val space = SpaceItem(id = UUID.randomUUID().toString(), name = name, colour = colour, profileId = settings.activeProfileId)
        spaces.add(space)
        storage.saveSpaces(spaces)
        selectSpace(space.id)
    }

    fun renameSpace(spaceId: String, newName: String) {
        val idx = spaces.indexOfFirst { it.id == spaceId }
        if (idx >= 0 && newName.isNotBlank()) {
            spaces[idx] = spaces[idx].copy(name = newName.trim())
            storage.saveSpaces(spaces)
        }
    }

    fun recolorSpace(spaceId: String, colour: Int) {
        val idx = spaces.indexOfFirst { it.id == spaceId }
        if (idx >= 0) {
            spaces[idx] = spaces[idx].copy(colour = colour)
            storage.saveSpaces(spaces)
        }
    }

    fun deleteSpace(spaceId: String) {
        if (spaces.size <= 1) return
        spaces.removeAll { it.id == spaceId }
        val fallback = spaces.first()
        tabs.replaceAll { if (it.spaceId == spaceId) it.copy(spaceId = fallback.id) else it }
        storage.saveSpaces(spaces)
        storage.saveTabs(tabs)
        if (settings.activeSpaceId == spaceId) selectSpace(fallback.id)
    }

    fun addProfile(name: String) {
        if (name.isBlank()) return
        val p = ProfileItem(name = name.trim())
        profiles.add(p)
        val sp = SpaceItem(name = "General", colour = 0, profileId = p.id)
        spaces.add(sp)
        storage.saveProfiles(profiles)
        storage.saveSpaces(spaces)
        switchProfile(p.id)
    }

    fun switchProfile(profileId: String) {
        val space = spaces.firstOrNull { it.profileId == profileId } ?: spaces.first()
        updateSettings { it.copy(activeProfileId = profileId, activeSpaceId = space.id) }
        selectSpace(space.id)
        statusBanner = "Switched to ${profiles.firstOrNull { it.id == profileId }?.name ?: "Profile"}"
    }

    fun toggleExtension(extId: String) {
        val idx = extensions.indexOfFirst { it.id == extId }
        if (idx >= 0) {
            extensions[idx] = extensions[idx].copy(enabled = !extensions[idx].enabled)
            storage.saveExtensions(extensions)
            webViews[focusedTab?.id]?.reload()
        }
    }

    fun addExtension(name: String, matchPattern: String, script: String, css: String) {
        if (name.isBlank()) return
        extensions.add(
            0,
            ExtensionItem(
                name = name.trim(),
                description = "Custom extension",
                matchPattern = matchPattern.ifBlank { "*://*/*" },
                script = script,
                css = css,
                enabled = true
            )
        )
        storage.saveExtensions(extensions)
        statusBanner = "Extension added"
    }

    fun removeExtension(extId: String) {
        extensions.removeAll { it.id == extId }
        storage.saveExtensions(extensions)
    }

    fun installExtensionFromUrl(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) {
            statusBanner = "Invalid extension URL"
            return
        }
        statusBanner = "Downloading extension..."
        Thread {
            try {
                val conn = (java.net.URL(clean).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 8000
                }
                val code = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val ext = com.searchdroid.browser.engine.ExtensionsEngine.parseUserscript(
                    code,
                    clean.substringAfterLast('/').substringBefore('?').ifBlank { "Userscript" }
                )
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    extensions.add(0, ext)
                    storage.saveExtensions(extensions)
                    statusBanner = "Installed ${ext.name}"
                }
            } catch (e: Exception) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    statusBanner = "Install failed: ${e.message}"
                }
            }
        }.start()
    }

    fun getSitePref(host: String): SitePreference =
        sitePrefs[host.lowercase()] ?: SitePreference(host = host.lowercase(), desktopMode = settings.desktopModeDefault, zoomPercent = settings.defaultZoomPercent)

    fun toggleSiteDesktop(host: String) {
        val h = host.lowercase()
        val cur = getSitePref(h)
        sitePrefs[h] = cur.copy(desktopMode = !cur.desktopMode)
        storage.saveSitePrefs(sitePrefs.toMap())
        webViews[focusedTab?.id]?.reload()
    }

    fun adjustSiteZoom(host: String, delta: Int) {
        val h = host.lowercase()
        val cur = getSitePref(h)
        val next = (cur.zoomPercent + delta).coerceIn(50, 200)
        sitePrefs[h] = cur.copy(zoomPercent = next)
        storage.saveSitePrefs(sitePrefs.toMap())
        webViews[focusedTab?.id]?.settings?.textZoom = next
    }

    fun toggleSiteKeepAwake(host: String) {
        val h = host.lowercase()
        val cur = getSitePref(h)
        sitePrefs[h] = cur.copy(keepAwake = !cur.keepAwake)
        storage.saveSitePrefs(sitePrefs.toMap())
    }

    fun evalDevToolsJs(js: String) {
        if (js.isBlank()) return
        consoleLogs.add("> $js")
        val wv = webViews[focusedTab?.id] ?: return
        wv.evaluateJavascript(js) { res ->
            consoleLogs.add("< $res")
        }
    }

    fun viewPageSource() {
        val wv = webViews[focusedTab?.id] ?: return
        wv.evaluateJavascript("document.documentElement.outerHTML") { raw ->
            val unescaped = runCatching {
                if (raw.startsWith("\"") && raw.endsWith("\"")) JSONObject("{\"v\":$raw}").getString("v") else raw
            }.getOrDefault(raw)
            consoleLogs.add("--- PAGE SOURCE (${unescaped.length} chars) ---")
            consoleLogs.add(unescaped.take(4000))
        }
    }

    fun addFilterSubscription(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return
        if (settings.filterSubscriptions.contains(clean)) return
        updateSettings { it.copy(filterSubscriptions = it.filterSubscriptions + clean) }
        refreshFilterSubscriptions()
    }

    fun removeFilterSubscription(url: String) {
        updateSettings { it.copy(filterSubscriptions = it.filterSubscriptions.filterNot { s -> s == url }) }
        refreshFilterSubscriptions()
    }

    fun refreshFilterSubscriptions() {
        val urls = settings.filterSubscriptions
        if (urls.isEmpty()) {
            Shield.loadSubscriptions(emptyList())
            return
        }
        Thread {
            val count = Shield.loadSubscriptions(urls)
            statusBanner = "Loaded $count subscription rules"
        }.start()
    }

    fun clearBrowsingData(clearHist: Boolean, clearCookies: Boolean, clearCache: Boolean) {
        if (clearHist) clearHistory()
        if (clearCookies) android.webkit.CookieManager.getInstance().removeAllCookies(null)
        if (clearCache) webViews.values.forEach { it.clearCache(true) }
        statusBanner = "Browsing data cleared"
    }

    fun clearSiteDataForCurrent() {
        val url = focusedTab?.url ?: return
        val origin = runCatching {
            val u = Uri.parse(url)
            "${u.scheme}://${u.host}"
        }.getOrNull() ?: return
        android.webkit.WebStorage.getInstance().deleteOrigin(origin)
        val wv = webViews[focusedTab?.id]
        wv?.evaluateJavascript("try{localStorage.clear();sessionStorage.clear();}catch(e){}", null)
        wv?.reload()
        statusBanner = "Cleared site data for ${Uri.parse(url).host}"
    }

    fun addManualAccount(site: String, url: String, user: String, pass: String) {
        if (url.isBlank() || pass.isBlank()) return
        accounts.add(0, SavedAccount(siteName = site.ifBlank { url }, url = url, username = user, password = pass))
        storage.saveAccounts(accounts)
        statusBanner = "Account saved"
    }

    fun deleteAccount(id: String) {
        accounts.removeAll { it.id == id }
        storage.saveAccounts(accounts)
    }

    fun clearHistory() {
        history.clear()
        storage.saveHistory(history)
        statusBanner = "History cleared"
    }

    fun deleteHistoryEntry(url: String) {
        history.removeAll { it.url == url }
        storage.saveHistory(history)
    }

    fun clearDownloads() {
        downloads.clear()
        storage.saveDownloads(downloads)
        statusBanner = "Downloads list cleared"
    }

    fun removeDownload(id: String) {
        val target = downloads.firstOrNull { it.id == id }
        if (target != null && target.url.startsWith("file://")) {
            runCatching { java.io.File(target.url.removePrefix("file://")).delete() }
        }
        downloads.removeAll { it.id == id }
        storage.saveDownloads(downloads)
    }

    fun importFromFileText(rawText: String, fileName: String): String {
        val summary = MacTransfer.detectAndImport(
            rawText = rawText,
            fileName = fileName,
            currentSettings = settings,
            currentProfiles = profiles,
            currentSpaces = spaces,
            currentTabs = tabs,
            currentBookmarks = bookmarks,
            currentHistory = history,
            currentHidden = hiddenSelectors,
            currentAccounts = accounts
        ) { newSettings, newProfiles, newSpaces, newTabs, newBookmarks, newHistory, newHidden, newAccounts ->
            newSettings?.let { updateSettings { _ -> it } }
            newProfiles?.let {
                profiles.clear(); profiles.addAll(it); storage.saveProfiles(profiles)
            }
            newSpaces?.let {
                spaces.clear(); spaces.addAll(it); storage.saveSpaces(spaces)
            }
            newTabs?.let {
                tabs.clear(); tabs.addAll(it); storage.saveTabs(tabs)
                if (tabs.isNotEmpty()) selectTab(tabs.first().id)
            }
            newBookmarks?.let {
                bookmarks.clear(); bookmarks.addAll(it); storage.saveBookmarks(bookmarks)
            }
            newHistory?.let {
                history.clear(); history.addAll(it); storage.saveHistory(history)
            }
            newHidden?.let {
                hiddenSelectors.clear(); hiddenSelectors.putAll(it); storage.saveHiddenSelectors(hiddenSelectors)
            }
            newAccounts?.let {
                accounts.clear(); accounts.addAll(it); storage.saveAccounts(accounts)
            }
        }
        statusBanner = summary.description
        lastTransferMessage = summary.description
        return summary.description
    }

    fun exportBackupJson(): String = MacTransfer.exportFullBackupJson(
        settings = settings,
        profiles = profiles,
        spaces = spaces,
        tabs = tabs,
        bookmarks = bookmarks,
        history = history,
        hidden = hiddenSelectors,
        accounts = accounts
    )

    fun exportBookmarksHtml(): String = MacTransfer.exportBookmarksHtml(bookmarks)

    fun exportHistoryJson(): String = MacTransfer.exportHistoryJson(history)

    fun exportSpacesJson(): String = MacTransfer.exportSpacesJson(profiles, spaces, tabs)

    fun exportPasswordsCsv(): String = MacTransfer.exportPasswordsCsv(accounts)

    fun goBack() = webViews[focusedTab?.id]?.takeIf { it.canGoBack() }?.goBack()
    fun goForward() = webViews[focusedTab?.id]?.takeIf { it.canGoForward() }?.goForward()
    fun reload() = webViews[focusedTab?.id]?.reload()
    fun scrollToTop() = webViews[focusedTab?.id]?.scrollTo(0, 0)
    fun findNext(query: String, forward: Boolean = true) {
        val wv = webViews[focusedTab?.id] ?: return
        wv.setFindListener { active, total, _ ->
            findMatchText = if (total > 0) "${active + 1}/$total" else if (query.isNotBlank()) "0/0" else ""
        }
        if (query.isBlank()) {
            wv.clearMatches()
            findMatchText = ""
        } else {
            wv.findAllAsync(query)
            wv.findNext(forward)
        }
    }

    fun clearFind() {
        webViews[focusedTab?.id]?.clearMatches()
        findMatchText = ""
    }
}
