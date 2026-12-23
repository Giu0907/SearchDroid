package com.searchdroid.browser.data

import com.searchdroid.browser.model.BrowserSettings
import com.searchdroid.browser.model.LookMode
import com.searchdroid.browser.model.ProfileItem
import com.searchdroid.browser.model.SpaceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MacTransferTest {

    @Test
    fun importsSearchSettingsJson() {
        val json = """
            {
              "format": "search-settings",
              "version": 1,
              "look": "dark",
              "blocksAdsAndTrackers": true,
              "removesClickIDs": true,
              "usesCustomFilters": true,
              "customFilters": "||ads.test^"
            }
        """.trimIndent()

        var appliedSettings: BrowserSettings? = null
        val summary = MacTransfer.detectAndImport(
            rawText = json,
            fileName = "Search Settings.json",
            currentSettings = BrowserSettings(),
            currentProfiles = listOf(ProfileItem("default", "Personal")),
            currentSpaces = listOf(SpaceItem("default-space", "General")),
            currentTabs = emptyList(),
            currentBookmarks = emptyList(),
            currentHistory = emptyList(),
            currentHidden = emptyMap(),
            currentAccounts = emptyList()
        ) { s, _, _, _, _, _, _, _ -> appliedSettings = s }

        assertEquals(1, summary.itemsImported)
        assertNotNull(appliedSettings)
        assertEquals(LookMode.DARK, appliedSettings!!.look)
        assertTrue(appliedSettings!!.usesCustomFilters)
        assertEquals("||ads.test^", appliedSettings!!.customFilters)
    }

    @Test
    fun importsSearchSpacesAndTabsJson() {
        val json = """
            {
              "format": "search-spaces",
              "version": 1,
              "profiles": [
                {
                  "name": "Work",
                  "spaces": [
                    {
                      "name": "Dev",
                      "colour": 2,
                      "pins": [{ "title": "GitHub", "url": "https://github.com" }],
                      "tabs": [{ "title": "Docs", "url": "https://developer.android.com" }]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        var importedSpacesCount = 0
        var importedTabsCount = 0
        MacTransfer.detectAndImport(
            rawText = json,
            fileName = "Spaces.json",
            currentSettings = BrowserSettings(),
            currentProfiles = listOf(ProfileItem("default", "Personal")),
            currentSpaces = listOf(SpaceItem("default-space", "General")),
            currentTabs = emptyList(),
            currentBookmarks = emptyList(),
            currentHistory = emptyList(),
            currentHidden = emptyMap(),
            currentAccounts = emptyList()
        ) { _, _, spaces, tabs, _, _, _, _ ->
            importedSpacesCount = spaces?.size ?: 0
            importedTabsCount = tabs?.size ?: 0
        }

        assertEquals(2, importedSpacesCount)
        assertEquals(2, importedTabsCount)
    }

    @Test
    fun importsNetscapeBookmarksHtmlAndPasswordsCsv() {
        val html = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
                <DT><A HREF="https://searchbrowser.app">Search</A>
                <DT><A HREF="https://github.com/Giu0907/SearchDroid">SearchDroid</A>
            </DL><p>
        """.trimIndent()

        var bmCount = 0
        MacTransfer.detectAndImport(
            rawText = html,
            fileName = "Search Bookmarks.html",
            currentSettings = BrowserSettings(),
            currentProfiles = emptyList(),
            currentSpaces = emptyList(),
            currentTabs = emptyList(),
            currentBookmarks = emptyList(),
            currentHistory = emptyList(),
            currentHidden = emptyMap(),
            currentAccounts = emptyList()
        ) { _, _, _, _, bms, _, _, _ -> bmCount = bms?.size ?: 0 }
        assertEquals(2, bmCount)

        val csv = """
            name,url,username,password
            GitHub,https://github.com,Giu0907,secret123
        """.trimIndent()

        var accCount = 0
        MacTransfer.detectAndImport(
            rawText = csv,
            fileName = "Passwords.csv",
            currentSettings = BrowserSettings(),
            currentProfiles = emptyList(),
            currentSpaces = emptyList(),
            currentTabs = emptyList(),
            currentBookmarks = emptyList(),
            currentHistory = emptyList(),
            currentHidden = emptyMap(),
            currentAccounts = emptyList()
        ) { _, _, _, _, _, _, _, accs -> accCount = accs?.size ?: 0 }
        assertEquals(1, accCount)
    }

    @Test
    fun exportsBookmarksHtmlHistoryAndSpacesJson() {
        val bmHtml = MacTransfer.exportBookmarksHtml(
            listOf(com.searchdroid.browser.model.BookmarkItem(title = "Search", url = "https://searchbrowser.app"))
        )
        assertTrue(bmHtml.contains("NETSCAPE-Bookmark-file-1"))
        assertTrue(bmHtml.contains("https://searchbrowser.app"))

        val histJson = MacTransfer.exportHistoryJson(
            listOf(com.searchdroid.browser.model.HistoryEntry(url = "https://example.com", title = "Example", visitsCount = 3))
        )
        assertTrue(histJson.contains("\"data_type\": \"history\""))
        assertTrue(histJson.contains("https://example.com"))

        val spJson = MacTransfer.exportSpacesJson(
            profiles = listOf(ProfileItem("p1", "Personal")),
            spaces = listOf(SpaceItem("s1", "Work", colour = 2, profileId = "p1")),
            tabs = listOf(com.searchdroid.browser.model.TabItem(url = "https://github.com", title = "GitHub", isPinned = true, spaceId = "s1"))
        )
        assertTrue(spJson.contains("\"format\": \"search-spaces\""))
        assertTrue(spJson.contains("https://github.com"))

        val csvOut = MacTransfer.exportPasswordsCsv(
            listOf(com.searchdroid.browser.model.SavedAccount(siteName = "GitHub", url = "https://github.com", username = "Giu0907", password = "p,w"))
        )
        assertTrue(csvOut.contains("name,url,username,password"))
        assertTrue(csvOut.contains("\"p,w\""))
    }

    @Test
    fun fullBackupJsonRoundTripPreservesAllData() {
        val origSettings = BrowserSettings(look = LookMode.DARK, usesCustomFilters = true, customFilters = "||tracker.net^")
        val origProfiles = listOf(ProfileItem("p1", "Personal"))
        val origSpaces = listOf(SpaceItem("s1", "Dev", colour = 1, profileId = "p1"))
        val origTabs = listOf(com.searchdroid.browser.model.TabItem(url = "https://github.com/Giu0907/SearchDroid", title = "SearchDroid", isPinned = true, spaceId = "s1"))
        val origBookmarks = listOf(com.searchdroid.browser.model.BookmarkItem(title = "Android Docs", url = "https://developer.android.com", folder = "Dev", profileId = "p1"))
        val origHistory = listOf(com.searchdroid.browser.model.HistoryEntry(url = "https://example.com", title = "Example", visitsCount = 4))
        val origHidden = mapOf("example.com" to listOf(".cookie-banner"))
        val origAccounts = listOf(com.searchdroid.browser.model.SavedAccount(siteName = "GitHub", url = "https://github.com", username = "Giu0907", password = "secret"))

        val json = MacTransfer.exportFullBackupJson(
            settings = origSettings,
            profiles = origProfiles,
            spaces = origSpaces,
            tabs = origTabs,
            bookmarks = origBookmarks,
            history = origHistory,
            hidden = origHidden,
            accounts = origAccounts
        )

        var restoredSettings: BrowserSettings? = null
        var restoredSpacesCount = 0
        var restoredTabsCount = 0
        var restoredBookmarksFolder = ""
        var restoredHistoryCount = 0
        var restoredHiddenCount = 0
        var restoredAccountsCount = 0

        val summary = MacTransfer.detectAndImport(
            rawText = json,
            fileName = "SearchDroid-Backup.json",
            currentSettings = BrowserSettings(),
            currentProfiles = emptyList(),
            currentSpaces = emptyList(),
            currentTabs = emptyList(),
            currentBookmarks = emptyList(),
            currentHistory = emptyList(),
            currentHidden = emptyMap(),
            currentAccounts = emptyList()
        ) { s, _, sp, tb, bm, hi, hd, ac ->
            restoredSettings = s
            restoredSpacesCount = sp?.size ?: 0
            restoredTabsCount = tb?.size ?: 0
            restoredBookmarksFolder = bm?.firstOrNull()?.folder.orEmpty()
            restoredHistoryCount = hi?.size ?: 0
            restoredHiddenCount = hd?.get("example.com")?.size ?: 0
            restoredAccountsCount = ac?.size ?: 0
        }

        assertTrue(summary.itemsImported >= 6)
        assertEquals(LookMode.DARK, restoredSettings?.look)
        assertEquals("||tracker.net^", restoredSettings?.customFilters)
        assertEquals(1, restoredSpacesCount)
        assertEquals(1, restoredTabsCount)
        assertEquals("Dev", restoredBookmarksFolder)
        assertEquals(1, restoredHistoryCount)
        assertEquals(1, restoredHiddenCount)
        assertEquals(1, restoredAccountsCount)
    }

    @Test
    fun exportsBookmarksWithFolders() {
        val html = MacTransfer.exportBookmarksHtml(
            listOf(
                com.searchdroid.browser.model.BookmarkItem(title = "Root Link", url = "https://root.example"),
                com.searchdroid.browser.model.BookmarkItem(title = "Kotlin", url = "https://kotlinlang.org", folder = "Programming")
            )
        )
        assertTrue(html.contains("<H3>Programming</H3>"))
        assertTrue(html.contains("https://kotlinlang.org"))
        assertTrue(html.contains("https://root.example"))
    }
}
