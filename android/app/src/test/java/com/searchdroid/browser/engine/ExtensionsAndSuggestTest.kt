package com.searchdroid.browser.engine

import com.searchdroid.browser.model.ExtensionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionsAndSuggestTest {

    @Test
    fun matchesExtensionUrlPatterns() {
        assertTrue(ExtensionsEngine.matches("*://*.youtube.com/*", "https://m.youtube.com/watch?v=123"))
        assertFalse(ExtensionsEngine.matches("*://*.youtube.com/*", "https://example.com/"))
        assertTrue(ExtensionsEngine.matches("*://*/*", "https://searchbrowser.app/"))
    }

    @Test
    fun buildsExtensionInjectionJs() {
        val ext = ExtensionItem(
            id = "test-1",
            name = "TestExt",
            css = ".banner { display: none; }",
            script = "console.log('hi');"
        )
        val js = ExtensionsEngine.buildInjectionJs(ext)
        assertTrue(js.contains("sd-ext-css-test-1"))
        assertTrue(js.contains("console.log('hi');"))
    }

    @Test
    fun filtersUrlsAndSecretsFromSuggestions() {
        assertTrue(EngineSuggest.shouldFetch("android compose"))
        assertFalse(EngineSuggest.shouldFetch("https://example.com"))
        assertFalse(EngineSuggest.shouldFetch("example.com"))
        assertFalse(EngineSuggest.shouldFetch("user@example.com"))
        assertFalse(EngineSuggest.shouldFetch("ghp_1234567890"))
        assertFalse(EngineSuggest.shouldFetch("/etc/passwd"))
    }

    @Test
    fun parsesOpenSearchSuggestionsJson() {
        val raw = """["android",["android studio","android auto","android 15"]]"""
        val parsed = EngineSuggest.parseSuggestions(raw)
        assertEquals(listOf("android studio", "android auto", "android 15"), parsed)
    }

    @Test
    fun parsesUserscriptMetadataHeaders() {
        val code = """
            // ==UserScript==
            // @name Auto Dark Mode
            // @description Forces dark background
            // @match *://*.example.com/*
            // @run-at document-start
            // ==/UserScript==
            console.log('ready');
        """.trimIndent()
        val ext = ExtensionsEngine.parseUserscript(code)
        assertEquals("Auto Dark Mode", ext.name)
        assertEquals("Forces dark background", ext.description)
        assertEquals("*://*.example.com/*", ext.matchPattern)
        assertTrue(ext.runAtStart)
    }
}
