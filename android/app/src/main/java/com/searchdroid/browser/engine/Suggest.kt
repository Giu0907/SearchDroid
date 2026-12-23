package com.searchdroid.browser.engine

import com.searchdroid.browser.model.SearchEngineOption
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Search suggestions fetcher mirroring Mac Search's EngineSuggest.swift.
 * Filters out URLs, file paths, emails, and secret-looking strings before querying.
 */
object EngineSuggest {

    fun shouldFetch(query: String): Boolean {
        val q = query.trim()
        if (q.length < 2 || q.length > 100) return false
        if (q.startsWith("http://", true) || q.startsWith("https://", true)) return false
        if (q.startsWith("/") || q.startsWith("~")) return false
        if (q.contains("@")) return false
        if (!q.contains(" ") && q.contains(".")) return false
        if (q.startsWith("sk-", true) || q.startsWith("ghp_", true) || q.startsWith("gho_", true)) return false
        return true
    }

    fun fetch(query: String, engine: SearchEngineOption): List<String> {
        if (!shouldFetch(query)) return emptyList()
        val template = engine.suggestUrlTemplate ?: return emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val endpoint = template.replace("%s", encoded)
        return try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                setRequestProperty("User-Agent", "SearchDroid/1.0")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            parseSuggestions(body)
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseSuggestions(raw: String): List<String> {
        return try {
            val root = JSONArray(raw)
            if (root.length() >= 2) {
                val arr = root.optJSONArray(1) ?: return emptyList()
                (0 until arr.length()).mapNotNull { i ->
                    arr.optString(i).takeIf { it.isNotBlank() }
                }.take(6)
            } else emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
