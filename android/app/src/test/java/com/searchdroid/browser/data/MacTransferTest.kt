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
}
