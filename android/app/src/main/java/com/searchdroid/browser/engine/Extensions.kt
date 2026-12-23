package com.searchdroid.browser.engine

import com.searchdroid.browser.model.ExtensionItem

/**
 * Lightweight Userscript & Content Extension Engine for Android WebView.
 * Runs matching JS/CSS extensions at document-start or document-end.
 */
object ExtensionsEngine {

    val CURATED_EXTENSIONS = listOf(
        ExtensionItem(
            id = "ext-cookie-killer",
            name = "Cookie Banner Dismiss",
            description = "Hides common GDPR/cookie consent overlays automatically.",
            matchPattern = "*://*/*",
            css = "[id*='cookie-banner'],[class*='cookie-banner'],[id*='onetrust'],#CybotCookiebotDialog,.qc-cmp2-container { display: none !important; }",
            enabled = false,
            runAtStart = false
        ),
        ExtensionItem(
            id = "ext-json-pretty",
            name = "JSON Formatter",
            description = "Formats raw JSON pages with clean monospace indentation.",
            matchPattern = "*://*/*",
            script = """
                (function() {
                    if (document.contentType && document.contentType.indexOf('json') !== -1 && document.body && document.body.children.length <= 1) {
                        try {
                            var parsed = JSON.parse(document.body.innerText);
                            var pre = document.createElement('pre');
                            pre.style.cssText = 'font-family:monospace;font-size:13px;line-height:1.45;padding:16px;white-space:pre-wrap;word-break:break-word;';
                            pre.textContent = JSON.stringify(parsed, null, 2);
                            document.body.innerHTML = '';
                            document.body.appendChild(pre);
                        } catch (e) {}
                    }
                })();
            """.trimIndent(),
            enabled = false,
            runAtStart = false
        ),
        ExtensionItem(
            id = "ext-link-preview",
            name = "Clean Typography",
            description = "Improves line height and contrast on long-form web pages.",
            matchPattern = "*://*/*",
            css = "article p, main p { line-height: 1.65 !important; }",
            enabled = false,
            runAtStart = false
        ),
        ExtensionItem(
            id = "ext-yt-clean",
            name = "YouTube Focus",
            description = "Hides YouTube Shorts shelf and end-screen clutter on m.youtube.com.",
            matchPattern = "*://*.youtube.com/*",
            css = "ytm-reel-shelf-renderer, ytm-rich-section-renderer { display: none !important; }",
            enabled = false,
            runAtStart = false
        )
    )

    fun matches(pattern: String, url: String): Boolean {
        val p = pattern.trim()
        if (p.isEmpty() || p == "*" || p == "*://*/*" || p == "<all_urls>") return true
        val regexStr = buildString {
            append("^")
            for (ch in p) {
                when (ch) {
                    '*' -> append(".*")
                    '.', '?', '+', '(', ')', '[', ']', '{', '}', '^', '$', '|', '\\' -> {
                        append('\\'); append(ch)
                    }
                    else -> append(ch)
                }
            }
            append("$")
        }
        return runCatching { Regex(regexStr, RegexOption.IGNORE_CASE).matches(url) }.getOrDefault(false)
    }

    fun buildInjectionJs(ext: ExtensionItem): String {
        val sb = StringBuilder()
        if (ext.css.isNotBlank()) {
            val escaped = ext.css.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ")
            sb.append(
                """
                (function() {
                    var id = 'sd-ext-css-${ext.id}';
                    if (!document.getElementById(id)) {
                        var s = document.createElement('style');
                        s.id = id;
                        s.textContent = '$escaped';
                        (document.head || document.documentElement).appendChild(s);
                    }
                })();
                """.trimIndent()
            )
            sb.append("\n")
        }
        if (ext.script.isNotBlank()) {
            sb.append("try {\n").append(ext.script).append("\n} catch (e) { console.error('Ext ${ext.name}:', e); }")
        }
        return sb.toString()
    }

    fun parseUserscript(rawCode: String, fallbackName: String = "Userscript"): ExtensionItem {
        var name = fallbackName
        var desc = ""
        var match = "*://*/*"
        var runAtStart = false
        rawCode.lineSequence().take(60).forEach { line ->
            val t = line.trim()
            when {
                t.startsWith("// @name ") -> name = t.removePrefix("// @name ").trim().ifEmpty { name }
                t.startsWith("// @description ") -> desc = t.removePrefix("// @description ").trim()
                t.startsWith("// @match ") -> match = t.removePrefix("// @match ").trim().ifEmpty { match }
                t.startsWith("// @run-at ") && t.contains("document-start", true) -> runAtStart = true
            }
        }
        return ExtensionItem(
            name = name,
            description = desc,
            matchPattern = match,
            script = rawCode,
            enabled = true,
            runAtStart = runAtStart
        )
    }
}
