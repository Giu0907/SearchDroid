package com.searchdroid.browser.data

import com.searchdroid.browser.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Mac -> Android "Bring Things Over" importer & full backup exporter.
 * Supports Search's native Mac formats:
 *  - Search Settings.json (format: "search-settings")
 *  - Search Spaces.json (format: "search-spaces")
 *  - History.json (metadata.data_type: "history")
 *  - Bookmarks.html (Netscape bookmarks HTML)
 *  - Curtain.json (per-host hidden CSS selectors)
 *  - Passwords.csv (name,url,username,password)
 *  - SearchDroid Full Backup.json (all-in-one bundle)
 */
object MacTransfer {

    data class ImportSummary(
        val itemsImported: Int,
        val description: String
    )

    fun detectAndImport(
        rawText: String,
        fileName: String,
        currentSettings: BrowserSettings,
        currentProfiles: List<ProfileItem>,
        currentSpaces: List<SpaceItem>,
        currentTabs: List<TabItem>,
        currentBookmarks: List<BookmarkItem>,
        currentHistory: List<HistoryEntry>,
        currentHidden: Map<String, List<String>>,
        currentAccounts: List<SavedAccount>,
        onApply: (
            settings: BrowserSettings?,
            profiles: List<ProfileItem>?,
            spaces: List<SpaceItem>?,
            tabs: List<TabItem>?,
            bookmarks: List<BookmarkItem>?,
            history: List<HistoryEntry>?,
            hidden: Map<String, List<String>>?,
            accounts: List<SavedAccount>?
        ) -> Unit
    ): ImportSummary {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return ImportSummary(0, "Empty file")

        // 1. HTML Bookmarks
        if (fileName.endsWith(".html", true) || fileName.endsWith(".htm", true) || trimmed.startsWith("<!DOCTYPE NETSCAPE-Bookmark-file", true)) {
            val parsed = parseNetscapeBookmarks(trimmed, currentSettings.activeProfileId)
            val existingUrls = currentBookmarks.map { it.url }.toHashSet()
            val merged = currentBookmarks + parsed.filter { existingUrls.add(it.url) }
            onApply(null, null, null, null, merged, null, null, null)
            return ImportSummary(parsed.size, "Imported ${parsed.size} bookmarks from HTML")
        }

        // 2. CSV Passwords
        if (fileName.endsWith(".csv", true) || (!trimmed.startsWith("{") && !trimmed.startsWith("[") && trimmed.lines().firstOrNull()?.contains(",") == true)) {
            val parsed = parsePasswordsCsv(trimmed)
            val existingKeys = currentAccounts.map { "${it.url}|${it.username}" }.toHashSet()
            val merged = currentAccounts + parsed.filter { existingKeys.add("${it.url}|${it.username}") }
            onApply(null, null, null, null, null, null, null, merged)
            return ImportSummary(parsed.size, "Imported ${parsed.size} accounts from CSV")
        }

        // 3. JSON formats
        if (trimmed.startsWith("{")) {
            val json = JSONObject(trimmed)
            val format = json.optString("format")
            val dataType = json.optJSONObject("metadata")?.optString("data_type")

            when {
                format == "searchdroid-backup" -> {
                    return importFullBackup(json, onApply)
                }
                format == "search-settings" -> {
                    val updated = applySearchSettings(json, currentSettings)
                    onApply(updated, null, null, null, null, null, null, null)
                    return ImportSummary(1, "Imported Mac Search settings & custom filters")
                }
                format == "search-spaces" -> {
                    val (profiles, spaces, tabs) = importSearchSpaces(json, currentProfiles, currentSpaces, currentTabs)
                    onApply(null, profiles, spaces, tabs, null, null, null, null)
                    return ImportSummary(spaces.size, "Imported ${spaces.size} spaces & ${tabs.size} tabs from Mac Search")
                }
                dataType == "history" || json.has("history") -> {
                    val imported = importSearchHistory(json)
                    val byUrl = currentHistory.associateBy { it.url }.toMutableMap()
                    imported.forEach { entry ->
                        val old = byUrl[entry.url]
                        if (old == null || entry.lastVisitedMs > old.lastVisitedMs) {
                            byUrl[entry.url] = entry.copy(visitsCount = maxOf(old?.visitsCount ?: 0, entry.visitsCount))
                        }
                    }
                    val merged = byUrl.values.sortedByDescending { it.lastVisitedMs }
                    onApply(null, null, null, null, null, merged, null, null)
                    return ImportSummary(imported.size, "Imported ${imported.size} history entries")
                }
                else -> {
                    // Assume Curtain hidden selectors map { "example.com": [".cookie-banner"] }
                    val merged = currentHidden.toMutableMap()
                    var count = 0
                    json.keys().forEach { host ->
                        val arr = json.optJSONArray(host)
                        if (arr != null) {
                            val list = (0 until arr.length()).map { arr.getString(it) }
                            val existing = merged[host].orEmpty().toMutableSet()
                            existing.addAll(list)
                            merged[host] = existing.toList()
                            count += list.size
                        }
                    }
                    if (count > 0) {
                        onApply(null, null, null, null, null, null, merged, null)
                        return ImportSummary(count, "Imported $count hidden element rules")
                    }
                }
            }
        }

        return ImportSummary(0, "Unrecognized format. Supported: Search Settings.json, Spaces.json, History.json, Bookmarks.html, Passwords.csv")
    }

    private fun applySearchSettings(j: JSONObject, current: BrowserSettings): BrowserSettings {
        val subs = mutableListOf<String>()
        j.optJSONArray("filterSubscriptions")?.let { arr ->
            for (i in 0 until arr.length()) subs.add(arr.optString(i))
        }
        return current.copy(
            look = if (j.has("look")) LookMode.fromRaw(j.optString("look")) else current.look,
            sidebar = if (j.has("sidebar")) j.optBoolean("sidebar") else current.sidebar,
            sidebarPosition = if (j.has("sidebarPosition")) j.optString("sidebarPosition") else current.sidebarPosition,
            roomyTabs = if (j.has("roomyTabs")) j.optBoolean("roomyTabs") else current.roomyTabs,
            compactTabStrip = if (j.has("compactTabStrip")) j.optBoolean("compactTabStrip") else current.compactTabStrip,
            showsBookmarksBar = if (j.has("showsBookmarksBar")) j.optBoolean("showsBookmarksBar") else current.showsBookmarksBar,
            newTabAfterCurrent = if (j.has("newTabAfterCurrent")) j.optBoolean("newTabAfterCurrent") else current.newTabAfterCurrent,
            sleepsTabs = if (j.has("sleepsTabs")) j.optBoolean("sleepsTabs") else current.sleepsTabs,
            blocksAdsAndTrackers = if (j.has("blocksAdsAndTrackers")) j.optBoolean("blocksAdsAndTrackers") else current.blocksAdsAndTrackers,
            removesClickIDs = if (j.has("removesClickIDs")) j.optBoolean("removesClickIDs") else current.removesClickIDs,
            sendsPrivacySignal = if (j.has("sendsPrivacySignal")) j.optBoolean("sendsPrivacySignal") else current.sendsPrivacySignal,
            usesCustomFilters = if (j.has("usesCustomFilters")) j.optBoolean("usesCustomFilters") else current.usesCustomFilters,
            customFilters = if (j.has("customFilters")) j.optString("customFilters") else current.customFilters,
            filterSubscriptions = if (subs.isNotEmpty()) subs else current.filterSubscriptions
        )
    }

    private fun importSearchSpaces(
        j: JSONObject,
        existingProfiles: List<ProfileItem>,
        existingSpaces: List<SpaceItem>,
        existingTabs: List<TabItem>
    ): Triple<List<ProfileItem>, List<SpaceItem>, List<TabItem>> {
        val profiles = existingProfiles.toMutableList()
        val spaces = existingSpaces.toMutableList()
        val tabs = existingTabs.toMutableList()

        val profilesArr = j.optJSONArray("profiles") ?: return Triple(profiles, spaces, tabs)
        for (pi in 0 until profilesArr.length()) {
            val pObj = profilesArr.getJSONObject(pi)
            val pName = pObj.optString("name", "Imported")
            val profile = profiles.firstOrNull { it.name.equals(pName, true) }
                ?: ProfileItem(name = pName).also { profiles.add(it) }

            val spacesArr = pObj.optJSONArray("spaces") ?: continue
            for (si in 0 until spacesArr.length()) {
                val sObj = spacesArr.getJSONObject(si)
                val sName = sObj.optString("name", "Space")
                val colour = sObj.optInt("colour", 0)
                val icon = sObj.optString("icon").takeIf { it.isNotEmpty() }
                val space = spaces.firstOrNull { it.name.equals(sName, true) && it.profileId == profile.id }
                    ?: SpaceItem(name = sName, colour = colour, icon = icon, profileId = profile.id).also { spaces.add(it) }

                val pinsArr = sObj.optJSONArray("pins")
                if (pinsArr != null) {
                    for (k in 0 until pinsArr.length()) {
                        val pin = pinsArr.getJSONObject(k)
                        val url = pin.optString("url")
                        if (url.isNotEmpty()) {
                            tabs.add(
                                TabItem(
                                    url = url,
                                    title = pin.optString("title", url),
                                    isPinned = true,
                                    spaceId = space.id,
                                    isSleeping = true
                                )
                            )
                        }
                    }
                }

                val tabsArr = sObj.optJSONArray("tabs")
                if (tabsArr != null) {
                    for (k in 0 until tabsArr.length()) {
                        val t = tabsArr.getJSONObject(k)
                        val url = t.optString("url")
                        if (url.isNotEmpty()) {
                            tabs.add(
                                TabItem(
                                    url = url,
                                    title = t.optString("title", url),
                                    isPinned = false,
                                    spaceId = space.id,
                                    isSleeping = true
                                )
                            )
                        }
                    }
                }
            }
        }
        return Triple(profiles, spaces, tabs)
    }

    private fun importSearchHistory(j: JSONObject): List<HistoryEntry> {
        val arr = j.optJSONArray("history") ?: return emptyList()
        val list = mutableListOf<HistoryEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val url = o.optString("url")
            if (url.isNotEmpty()) {
                val usec = o.optLong("time_usec", System.currentTimeMillis() * 1000L)
                list.add(
                    HistoryEntry(
                        url = url,
                        title = o.optString("title", url),
                        visitsCount = o.optInt("visits_count", 1),
                        lastVisitedMs = usec / 1000L
                    )
                )
            }
        }
        return list
    }

    private fun parseNetscapeBookmarks(html: String, profileId: String): List<BookmarkItem> {
        val regex = Regex("""<A\s+[^>]*HREF="([^"]+)"[^>]*>(.*?)</A>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return regex.findAll(html).mapNotNull { match ->
            val url = match.groupValues[1].trim()
            val title = match.groupValues[2].replace(Regex("<[^>]+>"), "").trim()
            if (url.startsWith("http://") || url.startsWith("https://")) {
                BookmarkItem(title = title.ifEmpty { url }, url = url, profileId = profileId)
            } else null
        }.toList()
    }

    private fun parsePasswordsCsv(csv: String): List<SavedAccount> {
        val lines = csv.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size <= 1) return emptyList()
        val result = mutableListOf<SavedAccount>()
        for (i in 1 until lines.size) {
            val cols = splitCsvLine(lines[i])
            if (cols.size >= 4) {
                val name = cols[0].trim()
                val url = cols[1].trim()
                val user = cols[2].trim()
                val pass = cols[3]
                if (url.isNotEmpty() && pass.isNotEmpty()) {
                    result.add(SavedAccount(siteName = name.ifEmpty { url }, url = url, username = user, password = pass))
                }
            }
        }
        return result
    }

    private fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    out.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        out.add(cur.toString())
        return out
    }

    fun exportFullBackupJson(
        settings: BrowserSettings,
        profiles: List<ProfileItem>,
        spaces: List<SpaceItem>,
        tabs: List<TabItem>,
        bookmarks: List<BookmarkItem>,
        history: List<HistoryEntry>,
        hidden: Map<String, List<String>>,
        accounts: List<SavedAccount>
    ): String {
        val root = JSONObject().apply {
            put("format", "searchdroid-backup")
            put("version", 1)
            put("settings", JSONObject().apply {
                put("look", settings.look.rawValue)
                put("sidebar", settings.sidebar)
                put("blocksAdsAndTrackers", settings.blocksAdsAndTrackers)
                put("removesClickIDs", settings.removesClickIDs)
                put("sendsPrivacySignal", settings.sendsPrivacySignal)
                put("usesCustomFilters", settings.usesCustomFilters)
                put("customFilters", settings.customFilters)
                put("searchEngine", settings.searchEngine.label)
                put("searchSuggestions", settings.searchSuggestions)
                put("blankWallStyle", settings.blankWallStyle.label)
            })
            put("profiles", JSONArray().apply {
                profiles.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) }
            })
            put("spaces", JSONArray().apply {
                spaces.forEach {
                    put(JSONObject().put("id", it.id).put("name", it.name).put("colour", it.colour).put("profileId", it.profileId))
                }
            })
            put("tabs", JSONArray().apply {
                tabs.filter { !it.isPrivate }.forEach {
                    put(JSONObject().put("url", it.url).put("title", it.title).put("isPinned", it.isPinned).put("spaceId", it.spaceId))
                }
            })
            put("bookmarks", JSONArray().apply {
                bookmarks.forEach {
                    put(JSONObject().put("title", it.title).put("url", it.url).put("folder", it.folder).put("profileId", it.profileId))
                }
            })
            put("history", JSONArray().apply {
                history.take(2000).forEach {
                    put(JSONObject().put("url", it.url).put("title", it.title).put("visits_count", it.visitsCount).put("time_usec", it.lastVisitedMs * 1000L))
                }
            })
            put("hidden", JSONObject().apply {
                hidden.forEach { (h, list) -> put(h, JSONArray(list)) }
            })
            put("accounts", JSONArray().apply {
                accounts.forEach {
                    put(JSONObject().put("siteName", it.siteName).put("url", it.url).put("username", it.username).put("password", it.password))
                }
            })
        }
        return root.toString(2)
    }

    fun exportBookmarksHtml(bookmarks: List<BookmarkItem>): String {
        val sb = StringBuilder()
        sb.appendLine("<!DOCTYPE NETSCAPE-Bookmark-file-1>")
        sb.appendLine("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">")
        sb.appendLine("<TITLE>Search Bookmarks</TITLE>")
        sb.appendLine("<H1>Bookmarks</H1>")
        sb.appendLine("<DL><p>")
        val grouped = bookmarks.groupBy { it.folder.trim() }
        grouped[""].orEmpty().forEach { b ->
            val safeUrl = b.url.replace("\"", "&quot;")
            val safeTitle = b.title.replace("<", "&lt;").replace(">", "&gt;")
            sb.appendLine("    <DT><A HREF=\"$safeUrl\">$safeTitle</A>")
        }
        grouped.filterKeys { it.isNotEmpty() }.forEach { (folder, list) ->
            val safeFolder = folder.replace("<", "&lt;").replace(">", "&gt;")
            sb.appendLine("    <DT><H3>$safeFolder</H3>")
            sb.appendLine("    <DL><p>")
            list.forEach { b ->
                val safeUrl = b.url.replace("\"", "&quot;")
                val safeTitle = b.title.replace("<", "&lt;").replace(">", "&gt;")
                sb.appendLine("        <DT><A HREF=\"$safeUrl\">$safeTitle</A>")
            }
            sb.appendLine("    </DL><p>")
        }
        sb.appendLine("</DL><p>")
        return sb.toString()
    }

    fun exportHistoryJson(history: List<HistoryEntry>): String {
        val root = JSONObject().apply {
            put("metadata", JSONObject().apply {
                put("data_type", "history")
                put("version", 1)
            })
            put("history", JSONArray().apply {
                history.forEach { h ->
                    put(JSONObject().apply {
                        put("url", h.url)
                        put("title", h.title)
                        put("visits_count", h.visitsCount)
                        put("time_usec", h.lastVisitedMs * 1000L)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun exportSpacesJson(profiles: List<ProfileItem>, spaces: List<SpaceItem>, tabs: List<TabItem>): String {
        val root = JSONObject().apply {
            put("format", "search-spaces")
            put("version", 1)
            put("profiles", JSONArray().apply {
                profiles.forEach { prof ->
                    put(JSONObject().apply {
                        put("name", prof.name)
                        put("spaces", JSONArray().apply {
                            spaces.filter { it.profileId == prof.id }.forEach { sp ->
                                val spTabs = tabs.filter { !it.isPrivate && it.spaceId == sp.id }
                                put(JSONObject().apply {
                                    put("name", sp.name)
                                    put("colour", sp.colour)
                                    put("pins", JSONArray().apply {
                                        spTabs.filter { it.isPinned }.forEach { t ->
                                            put(JSONObject().put("title", t.title).put("url", t.url))
                                        }
                                    })
                                    put("tabs", JSONArray().apply {
                                        spTabs.filter { !it.isPinned }.forEach { t ->
                                            put(JSONObject().put("title", t.title).put("url", t.url))
                                        }
                                    })
                                })
                            }
                        })
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun exportPasswordsCsv(accounts: List<SavedAccount>): String {
        fun esc(v: String): String = if (v.contains(',') || v.contains('"') || v.contains('\n')) {
            "\"${v.replace("\"", "\"\"")}\""
        } else v
        val sb = StringBuilder()
        sb.appendLine("name,url,username,password")
        accounts.forEach { a ->
            sb.appendLine("${esc(a.siteName)},${esc(a.url)},${esc(a.username)},${esc(a.password)}")
        }
        return sb.toString()
    }

    private fun importFullBackup(
        root: JSONObject,
        onApply: (
            settings: BrowserSettings?,
            profiles: List<ProfileItem>?,
            spaces: List<SpaceItem>?,
            tabs: List<TabItem>?,
            bookmarks: List<BookmarkItem>?,
            history: List<HistoryEntry>?,
            hidden: Map<String, List<String>>?,
            accounts: List<SavedAccount>?
        ) -> Unit
    ): ImportSummary {
        var total = 0
        val sObj = root.optJSONObject("settings")
        val newSettings = sObj?.let {
            total++
            BrowserSettings(
                look = LookMode.fromRaw(it.optString("look", "system")),
                sidebar = it.optBoolean("sidebar", true),
                blocksAdsAndTrackers = it.optBoolean("blocksAdsAndTrackers", true),
                removesClickIDs = it.optBoolean("removesClickIDs", true),
                sendsPrivacySignal = it.optBoolean("sendsPrivacySignal", true),
                usesCustomFilters = it.optBoolean("usesCustomFilters", false),
                customFilters = it.optString("customFilters", ""),
                searchEngine = SearchEngineOption.fromLabel(it.optString("searchEngine", "Google")),
                searchSuggestions = it.optBoolean("searchSuggestions", false),
                blankWallStyle = BlankWallStyle.fromLabel(it.optString("blankWallStyle", "Plain"))
            )
        }
        val profiles = root.optJSONArray("profiles")?.let { arr ->
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                ProfileItem(id = o.optString("id", UUID.randomUUID().toString()), name = o.getString("name"))
            }
        }
        val spaces = root.optJSONArray("spaces")?.let { arr ->
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                SpaceItem(id = o.optString("id", UUID.randomUUID().toString()), name = o.getString("name"), colour = o.optInt("colour", 0), profileId = o.optString("profileId", "default"))
            }
        }
        val tabs = root.optJSONArray("tabs")?.let { arr ->
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                TabItem(url = o.optString("url"), title = o.optString("title", "Tab"), isPinned = o.optBoolean("isPinned", false), spaceId = o.optString("spaceId", "default-space"), isSleeping = true)
            }
        }
        val bookmarks = root.optJSONArray("bookmarks")?.let { arr ->
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                BookmarkItem(title = o.optString("title"), url = o.getString("url"), folder = o.optString("folder", ""), profileId = o.optString("profileId", "default"))
            }
        }
        val history = importSearchHistory(root)
        val hidden = root.optJSONObject("hidden")?.let { hObj ->
            val map = mutableMapOf<String, List<String>>()
            hObj.keys().forEach { host ->
                val a = hObj.getJSONArray(host)
                map[host] = (0 until a.length()).map { a.getString(it) }
            }
            map
        }
        val accounts = root.optJSONArray("accounts")?.let { arr ->
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                SavedAccount(siteName = o.optString("siteName"), url = o.getString("url"), username = o.getString("username"), password = o.getString("password"))
            }
        }
        total += (spaces?.size ?: 0) + (tabs?.size ?: 0) + (bookmarks?.size ?: 0) + history.size + (accounts?.size ?: 0)
        onApply(newSettings, profiles, spaces, tabs, bookmarks, history.takeIf { it.isNotEmpty() }, hidden, accounts)
        return ImportSummary(total, "Restored full SearchDroid backup ($total items)")
    }
}
