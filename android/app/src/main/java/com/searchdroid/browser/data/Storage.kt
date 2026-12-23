package com.searchdroid.browser.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.searchdroid.browser.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight JSON persistence mirroring Mac Search's ~/Library/Application Support/Search/
 * plus Android Keystore-backed EncryptedSharedPreferences for SavedAccounts (Vault).
 */
class SearchStorage(private val context: Context) {

    private val baseDir: File by lazy {
        File(context.filesDir, "Search").apply { mkdirs() }
    }

    private val settingsFile get() = File(baseDir, "settings.json")
    private val profilesFile get() = File(baseDir, "profiles.json")
    private val spacesFile get() = File(baseDir, "spaces.json")
    private val tabsFile get() = File(baseDir, "session_tabs.json")
    private val bookmarksFile get() = File(baseDir, "bookmarks.json")
    private val historyFile get() = File(baseDir, "history.json")
    private val downloadsFile get() = File(baseDir, "downloads.json")
    private val curtainFile get() = File(baseDir, "curtain_hidden.json")
    private val shieldAllowFile get() = File(baseDir, "shield_allowlist.json")
    private val extensionsFile get() = File(baseDir, "extensions.json")
    private val sitePrefsFile get() = File(baseDir, "site_prefs.json")

    private val vaultPrefs by lazy {
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "search_vault",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            context.getSharedPreferences("search_vault_fallback", Context.MODE_PRIVATE)
        }
    }

    fun loadSettings(): BrowserSettings {
        if (!settingsFile.exists()) return BrowserSettings()
        return try {
            val j = JSONObject(settingsFile.readText())
            val subs = mutableListOf<String>()
            j.optJSONArray("filterSubscriptions")?.let { arr ->
                for (i in 0 until arr.length()) subs.add(arr.optString(i))
            }
            BrowserSettings(
                look = LookMode.fromRaw(j.optString("look", "system")),
                startupMode = StartupMode.entries.firstOrNull { it.name == j.optString("startupMode") } ?: StartupMode.RESTORE_SESSION,
                homePageUrl = j.optString("homePageUrl", ""),
                sidebar = j.optBoolean("sidebar", true),
                sidebarPosition = j.optString("sidebarPosition", "left"),
                roomyTabs = j.optBoolean("roomyTabs", false),
                compactTabStrip = j.optBoolean("compactTabStrip", false),
                showsGroupColourBelowTabs = j.optBoolean("showsGroupColourBelowTabs", true),
                showsBookmarksBar = j.optBoolean("showsBookmarksBar", false),
                reduceMotion = j.optBoolean("reduceMotion", false),
                newTabAfterCurrent = j.optBoolean("newTabAfterCurrent", true),
                sleepsTabs = j.optBoolean("sleepsTabs", true),
                sleepAfterMinutes = j.optInt("sleepAfterMinutes", 15),
                blocksAdsAndTrackers = j.optBoolean("blocksAdsAndTrackers", true),
                removesClickIDs = j.optBoolean("removesClickIDs", true),
                sendsPrivacySignal = j.optBoolean("sendsPrivacySignal", true),
                usesCustomFilters = j.optBoolean("usesCustomFilters", false),
                customFilters = j.optString("customFilters", ""),
                filterSubscriptions = subs,
                searchEngine = SearchEngineOption.fromLabel(j.optString("searchEngine", "Google")),
                customSearchUrl = j.optString("customSearchUrl", ""),
                searchSuggestions = j.optBoolean("searchSuggestions", true),
                blankWallStyle = BlankWallStyle.fromLabel(j.optString("blankWallStyle", "Plain")),
                defaultZoomPercent = j.optInt("defaultZoomPercent", 100),
                desktopModeDefault = j.optBoolean("desktopModeDefault", false),
                customUserAgent = j.optString("customUserAgent", ""),
                javascriptEnabled = j.optBoolean("javascriptEnabled", true),
                loadImages = j.optBoolean("loadImages", true),
                blockThirdPartyCookies = j.optBoolean("blockThirdPartyCookies", true),
                autoPlayAllowed = j.optBoolean("autoPlayAllowed", false),
                offerSavePasswords = j.optBoolean("offerSavePasswords", true),
                readerFontSize = j.optInt("readerFontSize", 17),
                readerSerif = j.optBoolean("readerSerif", false),
                readerTheme = j.optString("readerTheme", "auto"),
                translateTargetLang = j.optString("translateTargetLang", "it"),
                addressBarAtTop = j.optBoolean("addressBarAtTop", false),
                showOnlySiteInOmnibox = j.optBoolean("showOnlySiteInOmnibox", true),
                showQuickTilesOnBlankTab = j.optBoolean("showQuickTilesOnBlankTab", false),
                hasSeenWelcome = j.optBoolean("hasSeenWelcome", false),
                activeProfileId = j.optString("activeProfileId", "default"),
                activeSpaceId = j.optString("activeSpaceId", "default-space")
            )
        } catch (_: Exception) {
            BrowserSettings()
        }
    }

    fun saveSettings(s: BrowserSettings) {
        val j = JSONObject().apply {
            put("look", s.look.rawValue)
            put("startupMode", s.startupMode.name)
            put("homePageUrl", s.homePageUrl)
            put("sidebar", s.sidebar)
            put("sidebarPosition", s.sidebarPosition)
            put("roomyTabs", s.roomyTabs)
            put("compactTabStrip", s.compactTabStrip)
            put("showsGroupColourBelowTabs", s.showsGroupColourBelowTabs)
            put("showsBookmarksBar", s.showsBookmarksBar)
            put("reduceMotion", s.reduceMotion)
            put("newTabAfterCurrent", s.newTabAfterCurrent)
            put("sleepsTabs", s.sleepsTabs)
            put("sleepAfterMinutes", s.sleepAfterMinutes)
            put("blocksAdsAndTrackers", s.blocksAdsAndTrackers)
            put("removesClickIDs", s.removesClickIDs)
            put("sendsPrivacySignal", s.sendsPrivacySignal)
            put("usesCustomFilters", s.usesCustomFilters)
            put("customFilters", s.customFilters)
            put("filterSubscriptions", JSONArray(s.filterSubscriptions))
            put("searchEngine", s.searchEngine.label)
            put("customSearchUrl", s.customSearchUrl)
            put("searchSuggestions", s.searchSuggestions)
            put("blankWallStyle", s.blankWallStyle.label)
            put("defaultZoomPercent", s.defaultZoomPercent)
            put("desktopModeDefault", s.desktopModeDefault)
            put("customUserAgent", s.customUserAgent)
            put("javascriptEnabled", s.javascriptEnabled)
            put("loadImages", s.loadImages)
            put("blockThirdPartyCookies", s.blockThirdPartyCookies)
            put("autoPlayAllowed", s.autoPlayAllowed)
            put("offerSavePasswords", s.offerSavePasswords)
            put("readerFontSize", s.readerFontSize)
            put("readerSerif", s.readerSerif)
            put("readerTheme", s.readerTheme)
            put("translateTargetLang", s.translateTargetLang)
            put("addressBarAtTop", s.addressBarAtTop)
            put("showOnlySiteInOmnibox", s.showOnlySiteInOmnibox)
            put("showQuickTilesOnBlankTab", s.showQuickTilesOnBlankTab)
            put("hasSeenWelcome", s.hasSeenWelcome)
            put("activeProfileId", s.activeProfileId)
            put("activeSpaceId", s.activeSpaceId)
        }
        settingsFile.writeText(j.toString())
    }

    fun loadProfiles(): List<ProfileItem> {
        if (!profilesFile.exists()) return listOf(ProfileItem(id = "default", name = "Personal"))
        return try {
            val arr = JSONArray(profilesFile.readText())
            val list = (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                ProfileItem(id = o.getString("id"), name = o.getString("name"))
            }
            list.ifEmpty { listOf(ProfileItem(id = "default", name = "Personal")) }
        } catch (_: Exception) {
            listOf(ProfileItem(id = "default", name = "Personal"))
        }
    }

    fun saveProfiles(profiles: List<ProfileItem>) {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(JSONObject().put("id", p.id).put("name", p.name))
        }
        profilesFile.writeText(arr.toString())
    }

    fun loadSpaces(): List<SpaceItem> {
        if (!spacesFile.exists()) return listOf(SpaceItem(id = "default-space", name = "General", colour = 0))
        return try {
            val arr = JSONArray(spacesFile.readText())
            val list = (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                SpaceItem(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    colour = o.optInt("colour", 0),
                    icon = o.optString("icon").takeIf { s -> s.isNotEmpty() },
                    profileId = o.optString("profileId", "default")
                )
            }
            list.ifEmpty { listOf(SpaceItem(id = "default-space", name = "General", colour = 0)) }
        } catch (_: Exception) {
            listOf(SpaceItem(id = "default-space", name = "General", colour = 0))
        }
    }

    fun saveSpaces(spaces: List<SpaceItem>) {
        val arr = JSONArray()
        spaces.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("colour", s.colour)
                put("icon", s.icon ?: "")
                put("profileId", s.profileId)
            })
        }
        spacesFile.writeText(arr.toString())
    }

    fun loadTabs(): List<TabItem> {
        if (!tabsFile.exists()) return listOf(TabItem())
        return try {
            val arr = JSONArray(tabsFile.readText())
            val list = (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                TabItem(
                    id = o.getString("id"),
                    url = o.optString("url", ""),
                    title = o.optString("title", "New Tab"),
                    isPinned = o.optBoolean("isPinned", false),
                    isPrivate = false, // Private tabs never persist across restarts
                    spaceId = o.optString("spaceId", "default-space"),
                    groupName = o.optString("groupName").takeIf { g -> g.isNotEmpty() },
                    keepAwake = o.optBoolean("keepAwake", false),
                    isSleeping = true, // Lazy restore on launch just like Mac Search
                    lastActiveMs = o.optLong("lastActiveMs", System.currentTimeMillis())
                )
            }
            list.ifEmpty { listOf(TabItem()) }
        } catch (_: Exception) {
            listOf(TabItem())
        }
    }

    fun saveTabs(tabs: List<TabItem>) {
        val arr = JSONArray()
        tabs.filter { !it.isPrivate }.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("url", t.url)
                put("title", t.title)
                put("isPinned", t.isPinned)
                put("spaceId", t.spaceId)
                put("groupName", t.groupName ?: "")
                put("keepAwake", t.keepAwake)
                put("lastActiveMs", t.lastActiveMs)
            })
        }
        tabsFile.writeText(arr.toString())
    }

    fun loadBookmarks(): List<BookmarkItem> {
        if (!bookmarksFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(bookmarksFile.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                BookmarkItem(
                    id = o.optString("id", java.util.UUID.randomUUID().toString()),
                    title = o.optString("title", ""),
                    url = o.getString("url"),
                    folder = o.optString("folder", ""),
                    profileId = o.optString("profileId", "default"),
                    createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveBookmarks(items: List<BookmarkItem>) {
        val arr = JSONArray()
        items.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("url", b.url)
                put("folder", b.folder)
                put("profileId", b.profileId)
                put("createdAtMs", b.createdAtMs)
            })
        }
        bookmarksFile.writeText(arr.toString())
    }

    fun loadHistory(): List<HistoryEntry> {
        if (!historyFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(historyFile.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                HistoryEntry(
                    url = o.getString("url"),
                    title = o.optString("title", ""),
                    visitsCount = o.optInt("visitsCount", 1),
                    lastVisitedMs = o.optLong("lastVisitedMs", System.currentTimeMillis())
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveHistory(entries: List<HistoryEntry>) {
        val arr = JSONArray()
        entries.take(5000).forEach { h ->
            arr.put(JSONObject().apply {
                put("url", h.url)
                put("title", h.title)
                put("visitsCount", h.visitsCount)
                put("lastVisitedMs", h.lastVisitedMs)
            })
        }
        historyFile.writeText(arr.toString())
    }

    fun loadDownloads(): List<DownloadItem> {
        if (!downloadsFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(downloadsFile.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                DownloadItem(
                    id = o.optString("id", java.util.UUID.randomUUID().toString()),
                    fileName = o.getString("fileName"),
                    url = o.getString("url"),
                    mimeType = o.optString("mimeType", ""),
                    status = o.optString("status", "Completed"),
                    timestampMs = o.optLong("timestampMs", System.currentTimeMillis())
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveDownloads(items: List<DownloadItem>) {
        val arr = JSONArray()
        items.take(500).forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("fileName", d.fileName)
                put("url", d.url)
                put("mimeType", d.mimeType)
                put("status", d.status)
                put("timestampMs", d.timestampMs)
            })
        }
        downloadsFile.writeText(arr.toString())
    }

    fun loadHiddenSelectors(): Map<String, List<String>> {
        if (!curtainFile.exists()) return emptyMap()
        return try {
            val j = JSONObject(curtainFile.readText())
            val map = mutableMapOf<String, List<String>>()
            j.keys().forEach { host ->
                val arr = j.getJSONArray(host)
                map[host] = (0 until arr.length()).map { arr.getString(it) }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveHiddenSelectors(map: Map<String, List<String>>) {
        val j = JSONObject()
        map.forEach { (host, list) ->
            if (list.isNotEmpty()) j.put(host, JSONArray(list))
        }
        curtainFile.writeText(j.toString())
    }

    fun loadShieldAllowlist(): Set<String> {
        if (!shieldAllowFile.exists()) return emptySet()
        return try {
            val arr = JSONArray(shieldAllowFile.readText())
            (0 until arr.length()).map { arr.getString(it) }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun saveShieldAllowlist(hosts: Set<String>) {
        shieldAllowFile.writeText(JSONArray(hosts.toList()).toString())
    }

    fun loadAccounts(): List<SavedAccount> {
        val raw = vaultPrefs.getString("accounts_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                SavedAccount(
                    id = o.optString("id", java.util.UUID.randomUUID().toString()),
                    siteName = o.optString("siteName", ""),
                    url = o.getString("url"),
                    username = o.getString("username"),
                    password = o.getString("password")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveAccounts(accounts: List<SavedAccount>) {
        val arr = JSONArray()
        accounts.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("siteName", a.siteName)
                put("url", a.url)
                put("username", a.username)
                put("password", a.password)
            })
        }
        vaultPrefs.edit().putString("accounts_json", arr.toString()).apply()
    }

    fun loadExtensions(): List<ExtensionItem> {
        if (!extensionsFile.exists()) return com.searchdroid.browser.engine.ExtensionsEngine.CURATED_EXTENSIONS
        return try {
            val arr = JSONArray(extensionsFile.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                ExtensionItem(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    description = o.optString("description", ""),
                    matchPattern = o.optString("matchPattern", "*://*/*"),
                    script = o.optString("script", ""),
                    css = o.optString("css", ""),
                    enabled = o.optBoolean("enabled", false),
                    runAtStart = o.optBoolean("runAtStart", false)
                )
            }
        } catch (_: Exception) {
            com.searchdroid.browser.engine.ExtensionsEngine.CURATED_EXTENSIONS
        }
    }

    fun saveExtensions(items: List<ExtensionItem>) {
        val arr = JSONArray()
        items.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("name", e.name)
                put("description", e.description)
                put("matchPattern", e.matchPattern)
                put("script", e.script)
                put("css", e.css)
                put("enabled", e.enabled)
                put("runAtStart", e.runAtStart)
            })
        }
        extensionsFile.writeText(arr.toString())
    }

    fun loadSitePrefs(): Map<String, SitePreference> {
        if (!sitePrefsFile.exists()) return emptyMap()
        return try {
            val j = JSONObject(sitePrefsFile.readText())
            val map = mutableMapOf<String, SitePreference>()
            j.keys().forEach { host ->
                val o = j.getJSONObject(host)
                map[host] = SitePreference(
                    host = host,
                    desktopMode = o.optBoolean("desktopMode", false),
                    zoomPercent = o.optInt("zoomPercent", 100),
                    keepAwake = o.optBoolean("keepAwake", false)
                )
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveSitePrefs(map: Map<String, SitePreference>) {
        val j = JSONObject()
        map.forEach { (host, pref) ->
            j.put(host, JSONObject().apply {
                put("desktopMode", pref.desktopMode)
                put("zoomPercent", pref.zoomPercent)
                put("keepAwake", pref.keepAwake)
            })
        }
        sitePrefsFile.writeText(j.toString())
    }
}
