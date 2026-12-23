package com.searchdroid.browser.model

import java.util.UUID

enum class LookMode(val rawValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromRaw(raw: String?): LookMode =
            entries.firstOrNull { it.rawValue.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class StartupMode(val label: String) {
    RESTORE_SESSION("Restore last session"),
    NEW_TAB("Open a new tab"),
    HOME("Open home page")
}

enum class SearchEngineOption(val label: String, val searchUrlTemplate: String, val suggestUrlTemplate: String?) {
    GOOGLE("Google", "https://www.google.com/search?q=%s", "https://suggestqueries.google.com/complete/search?client=firefox&q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s", "https://duckduckgo.com/ac/?q=%s&type=list"),
    BING("Bing", "https://www.bing.com/search?q=%s", null),
    BRAVE("Brave", "https://search.brave.com/search?q=%s", null),
    KAGI("Kagi", "https://kagi.com/search?q=%s", null);

    companion object {
        fun fromLabel(label: String?): SearchEngineOption =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: GOOGLE
    }
}

enum class BlankWallStyle(val label: String, val colorHex: Long) {
    PLAIN("Plain", 0x00000000),
    WARM_PAPER("Warm Paper", 0xFFF7F3EB),
    SLATE_MIST("Slate Mist", 0xFF1E293B),
    SAGE_LEAF("Sage Leaf", 0xFFECFDF5),
    DUSK_VIOLET("Dusk Violet", 0xFF2E1065);

    companion object {
        fun fromLabel(label: String?): BlankWallStyle =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: PLAIN
    }
}

data class BrowserSettings(
    val look: LookMode = LookMode.SYSTEM,
    val startupMode: StartupMode = StartupMode.RESTORE_SESSION,
    val homePageUrl: String = "",
    val sidebar: Boolean = true,
    val sidebarPosition: String = "left",
    val roomyTabs: Boolean = false,
    val compactTabStrip: Boolean = false,
    val showsGroupColourBelowTabs: Boolean = true,
    val showsBookmarksBar: Boolean = false,
    val reduceMotion: Boolean = false,
    val newTabAfterCurrent: Boolean = true,
    val sleepsTabs: Boolean = true,
    val sleepAfterMinutes: Int = 15,
    val blocksAdsAndTrackers: Boolean = true,
    val removesClickIDs: Boolean = true,
    val sendsPrivacySignal: Boolean = true,
    val usesCustomFilters: Boolean = false,
    val customFilters: String = "",
    val filterSubscriptions: List<String> = emptyList(),
    val searchEngine: SearchEngineOption = SearchEngineOption.GOOGLE,
    val customSearchUrl: String = "",
    val searchSuggestions: Boolean = true,
    val blankWallStyle: BlankWallStyle = BlankWallStyle.PLAIN,
    val defaultZoomPercent: Int = 100,
    val desktopModeDefault: Boolean = false,
    val customUserAgent: String = "",
    val javascriptEnabled: Boolean = true,
    val loadImages: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val autoPlayAllowed: Boolean = false,
    val offerSavePasswords: Boolean = true,
    val readerFontSize: Int = 17,
    val readerSerif: Boolean = false,
    val readerTheme: String = "auto",
    val translateTargetLang: String = "it",
    val addressBarAtTop: Boolean = false,
    val showOnlySiteInOmnibox: Boolean = true,
    val showQuickTilesOnBlankTab: Boolean = false,
    val hasSeenWelcome: Boolean = false,
    val activeProfileId: String = "default",
    val activeSpaceId: String = "default-space"
)

data class ProfileItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String
)

data class SpaceItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colour: Int = 0,
    val icon: String? = null,
    val profileId: String = "default"
)

data class TabItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "",
    val title: String = "New Tab",
    val isPinned: Boolean = false,
    val isPrivate: Boolean = false,
    val spaceId: String = "default-space",
    val groupName: String? = null,
    val keepAwake: Boolean = false,
    val isSleeping: Boolean = false,
    val lastActiveMs: Long = System.currentTimeMillis()
)

data class BookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val folder: String = "",
    val profileId: String = "default",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class HistoryEntry(
    val url: String,
    val title: String,
    val visitsCount: Int = 1,
    val lastVisitedMs: Long = System.currentTimeMillis()
)

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val url: String,
    val mimeType: String = "",
    val status: String = "Started",
    val timestampMs: Long = System.currentTimeMillis()
)

data class SavedAccount(
    val id: String = UUID.randomUUID().toString(),
    val siteName: String,
    val url: String,
    val username: String,
    val password: String
)

data class ExtensionItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val matchPattern: String = "*://*/*",
    val script: String = "",
    val css: String = "",
    val enabled: Boolean = true,
    val runAtStart: Boolean = false
)

data class SitePreference(
    val host: String,
    val desktopMode: Boolean = false,
    val zoomPercent: Int = 100,
    val keepAwake: Boolean = false
)
