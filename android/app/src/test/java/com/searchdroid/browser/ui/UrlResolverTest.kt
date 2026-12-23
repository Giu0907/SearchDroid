package com.searchdroid.browser.ui

import com.searchdroid.browser.model.BrowserSettings
import com.searchdroid.browser.model.SearchEngineOption
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlResolverTest {

    @Test
    fun resolvesQuickSearchBangs() {
        val s = BrowserSettings()
        assertEquals("https://m.youtube.com/results?search_query=kotlin+compose", BrowserState.resolveInput("!yt kotlin compose", s))
        assertEquals("https://en.wikipedia.org/wiki/Special:Search?search=Android", BrowserState.resolveInput("!w Android", s))
        assertEquals("https://github.com/search?q=SearchDroid", BrowserState.resolveInput("!gh SearchDroid", s))
        assertEquals("https://duckduckgo.com/?q=privacy", BrowserState.resolveInput("!ddg privacy", s))
        assertEquals("https://search.brave.com/search?q=minimal+browser", BrowserState.resolveInput("!b minimal browser", s))
        assertEquals("https://www.google.com/search?q=weather", BrowserState.resolveInput("!g weather", s))
    }

    @Test
    fun resolvesCustomSearchUrlAndDefaultEngine() {
        val customSettings = BrowserSettings(customSearchUrl = "https://startpage.com/sp/search?q=%s")
        assertEquals("https://startpage.com/sp/search?q=hello+world", BrowserState.resolveInput("hello world", customSettings))

        val ddgSettings = BrowserSettings(searchEngine = SearchEngineOption.DUCKDUCKGO)
        assertEquals("https://duckduckgo.com/?q=hello+world", BrowserState.resolveInput("hello world", ddgSettings))
    }

    @Test
    fun resolvesDirectUrlsDomainsAndOfflineFiles() {
        val s = BrowserSettings()
        assertEquals("https://example.com", BrowserState.resolveInput("example.com", s))
        assertEquals("https://searchbrowser.app/docs", BrowserState.resolveInput("https://searchbrowser.app/docs", s))
        assertEquals("file:///data/user/0/com.searchdroid.browser/files/Search/Offline/page.mht", BrowserState.resolveInput("file:///data/user/0/com.searchdroid.browser/files/Search/Offline/page.mht", s))
        assertEquals("about:blank", BrowserState.resolveInput("about:blank", s))
    }
}
