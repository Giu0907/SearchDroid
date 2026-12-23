package com.searchdroid.browser.engine

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Network-level ad & tracker blocker + click-ID stripper + custom filter rules.
 * Runs inside WebViewClient.shouldInterceptRequest before any request hits the network.
 */
object Shield {

    private val EMPTY_RESPONSE = WebResourceResponse(
        "text/plain",
        "utf-8",
        ByteArrayInputStream(ByteArray(0))
    )

    private val CLICK_ID_PARAMS = setOf(
        "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "yclid",
        "mc_cid", "mc_eid", "igshid", "igsh", "si", "ref_src", "ref_url",
        "_hsenc", "_hsmi", "mkt_tok", "vero_id", "oly_enc_id", "oly_anon_id"
    )

    private val BUILT_IN_TRACKER_DOMAINS = hashSetOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "google-analytics.com", "googletagmanager.com", "googletagservices.com",
        "adservice.google.com", "pagead2.googlesyndication.com",
        "connect.facebook.net", "pixel.facebook.com", "an.facebook.com",
        "ads.twitter.com", "analytics.twitter.com", "static.ads-twitter.com",
        "ads.linkedin.com", "px.ads.linkedin.com", "snap.licdn.com",
        "bat.bing.com", "ads.yahoo.com", "analytics.yahoo.com",
        "amazon-adsystem.com", "aax.amazon-adsystem.com",
        "scorecardresearch.com", "quantserve.com", "taboola.com", "outbrain.com",
        "criteo.com", "criteo.net", "pubmatic.com", "rubiconproject.com",
        "openx.net", "adnxs.com", "casalemedia.com", "indexww.com",
        "moatads.com", "doubleverify.com", "adsafeprotected.com",
        "hotjar.com", "mixpanel.com", "segment.io", "segment.com",
        "amplitude.com", "heapanalytics.com", "fullstory.com",
        "branch.io", "app.link", "adjust.com", "appsflyer.com",
        "chartbeat.com", "newrelic.com", "nr-data.net",
        "sentry.io", "bugsnag.com", "tiktok.com/i18n/pixel",
        "ads.tiktok.com", "analytics.tiktok.com"
    )

    private val customBlockedDomains = ConcurrentHashMap.newKeySet<String>()
    private val customUrlSubstrings = ConcurrentHashMap.newKeySet<String>()

    fun updateCustomFilters(rawFilters: String, enabled: Boolean) {
        customBlockedDomains.clear()
        customUrlSubstrings.clear()
        if (!enabled || rawFilters.isBlank()) return
        rawFilters.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("!") && !it.startsWith("#") }
            .forEach { rule ->
                when {
                    rule.startsWith("||") -> {
                        val domain = rule.removePrefix("||").substringBefore("^").substringBefore("/").lowercase()
                        if (domain.isNotEmpty()) customBlockedDomains.add(domain)
                    }
                    rule.contains(".") && !rule.contains("/") && !rule.contains("*") -> {
                        customBlockedDomains.add(rule.lowercase())
                    }
                    else -> {
                        customUrlSubstrings.add(rule.lowercase())
                    }
                }
            }
    }

    fun shouldBlock(requestUrl: String, pageHost: String?, shieldEnabled: Boolean, allowlistedHosts: Set<String>): Boolean {
        if (!shieldEnabled) return false
        if (pageHost != null && allowlistedHosts.contains(pageHost.lowercase())) return false

        val uri = try { Uri.parse(requestUrl) } catch (_: Exception) { return false }
        val reqHost = uri.host?.lowercase() ?: return false

        // Never block first-party host
        if (pageHost != null && (reqHost == pageHost.lowercase() || reqHost.endsWith(".${pageHost.lowercase()}"))) {
            return false
        }

        if (matchesDomainSet(reqHost, BUILT_IN_TRACKER_DOMAINS)) return true
        if (customBlockedDomains.isNotEmpty() && matchesDomainSet(reqHost, customBlockedDomains)) return true

        if (customUrlSubstrings.isNotEmpty()) {
            val lowerUrl = requestUrl.lowercase()
            if (customUrlSubstrings.any { lowerUrl.contains(it) }) return true
        }
        return false
    }

    fun emptyBlockedResponse(): WebResourceResponse = EMPTY_RESPONSE

    private fun matchesDomainSet(host: String, set: Set<String>): Boolean {
        var current = host
        while (true) {
            if (set.contains(current)) return true
            val dot = current.indexOf('.')
            if (dot < 0) break
            current = current.substring(dot + 1)
        }
        return false
    }

    fun stripClickIds(rawUrl: String): String {
        val uri = try { Uri.parse(rawUrl) } catch (_: Exception) { return rawUrl }
        val names = uri.queryParameterNames
        if (names.isEmpty()) return rawUrl
        val hasTracker = names.any { it.startsWith("utm_", ignoreCase = true) || CLICK_ID_PARAMS.contains(it.lowercase()) }
        if (!hasTracker) return rawUrl

        val builder = uri.buildUpon().clearQuery()
        for (name in names) {
            if (!name.startsWith("utm_", ignoreCase = true) && !CLICK_ID_PARAMS.contains(name.lowercase())) {
                uri.getQueryParameters(name).forEach { value ->
                    builder.appendQueryParameter(name, value)
                }
            }
        }
        return builder.build().toString()
    }
}
