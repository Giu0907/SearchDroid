package com.searchdroid.browser.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShieldTest {

    @Test
    fun blocksKnownThirdPartyTrackers() {
        assertTrue(
            Shield.shouldBlock(
                requestUrl = "https://www.google-analytics.com/analytics.js",
                pageHost = "example.com",
                shieldEnabled = true,
                allowlistedHosts = emptySet()
            )
        )
        assertTrue(
            Shield.shouldBlock(
                requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                pageHost = "news.ycombinator.com",
                shieldEnabled = true,
                allowlistedHosts = emptySet()
            )
        )
    }

    @Test
    fun allowsFirstPartyAndAllowlistedSites() {
        assertFalse(
            Shield.shouldBlock(
                requestUrl = "https://cdn.example.com/app.js",
                pageHost = "example.com",
                shieldEnabled = true,
                allowlistedHosts = emptySet()
            )
        )
        assertFalse(
            Shield.shouldBlock(
                requestUrl = "https://www.google-analytics.com/analytics.js",
                pageHost = "example.com",
                shieldEnabled = true,
                allowlistedHosts = setOf("example.com")
            )
        )
    }

    @Test
    fun appliesCustomFilters() {
        Shield.updateCustomFilters("||tracker.custom.test^\n! comment\n/banner-ad/", enabled = true)
        assertTrue(
            Shield.shouldBlock(
                requestUrl = "https://sub.tracker.custom.test/pixel.gif",
                pageHost = "example.com",
                shieldEnabled = true,
                allowlistedHosts = emptySet()
            )
        )
        assertTrue(
            Shield.shouldBlock(
                requestUrl = "https://cdn.other.com/banner-ad/1.png",
                pageHost = "example.com",
                shieldEnabled = true,
                allowlistedHosts = emptySet()
            )
        )
        Shield.updateCustomFilters("", enabled = false)
    }

    @Test
    fun stripsClickIdsAndPreservesOtherParams() {
        val cleaned = Shield.stripClickIds("https://example.com/article?id=42&utm_source=x&fbclid=123#top")
        org.junit.Assert.assertEquals("https://example.com/article?id=42#top", cleaned)
    }

    @Test
    fun parsesAdblockAndHostsFilterLists() {
        val raw = """
            ! Title: Sample List
            ||track.sample.org^
            0.0.0.0 ads.hosts.test
            127.0.0.1 localhost
            # comment
        """.trimIndent()
        val parsed = Shield.parseFilterListDomains(raw)
        assertTrue(parsed.contains("track.sample.org"))
        assertTrue(parsed.contains("ads.hosts.test"))
        assertFalse(parsed.contains("localhost"))
    }
}
