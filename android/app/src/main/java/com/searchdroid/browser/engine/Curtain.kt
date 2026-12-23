package com.searchdroid.browser.engine

import org.json.JSONObject

/**
 * Curtain (Element Hider), Reading Mode extractor, and Password/Autofill JS bridges.
 */
object Curtain {

    fun buildHideStylesheetJs(selectors: List<String>): String {
        if (selectors.isEmpty()) return ""
        val css = selectors.joinToString(",") { it } + " { display: none !important; visibility: hidden !important; }"
        val escaped = css.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ")
        return """
            (function() {
                var id = 'searchdroid-curtain-style';
                var el = document.getElementById(id);
                if (!el) {
                    el = document.createElement('style');
                    el.id = id;
                    (document.head || document.documentElement).appendChild(el);
                }
                el.textContent = '$escaped';
            })();
        """.trimIndent()
    }

    val ENABLE_ELEMENT_PICKER_JS = """
        (function() {
            if (window.__searchDroidPickerActive) return;
            window.__searchDroidPickerActive = true;
            var overlay = document.createElement('div');
            overlay.id = '__sd_picker_overlay';
            overlay.style.cssText = 'position:fixed;pointer-events:none;border:2px solid #2563EB;background:rgba(37,99,235,0.12);z-index:2147483647;transition:all 60ms ease;display:none;';
            document.documentElement.appendChild(overlay);

            function cssPath(el) {
                if (!el || el.nodeType !== 1) return '';
                if (el.id) return '#' + CSS.escape(el.id);
                var parts = [];
                while (el && el.nodeType === 1 && el !== document.body && el !== document.documentElement) {
                    var selector = el.tagName.toLowerCase();
                    if (el.classList && el.classList.length > 0) {
                        var cls = Array.from(el.classList).slice(0, 2).map(function(c){ return '.' + CSS.escape(c); }).join('');
                        selector += cls;
                    }
                    var sib = el, nth = 1;
                    while (sib = sib.previousElementSibling) {
                        if (sib.tagName === el.tagName) nth++;
                    }
                    if (nth > 1) selector += ':nth-of-type(' + nth + ')';
                    parts.unshift(selector);
                    if (document.querySelectorAll(parts.join(' > ')).length === 1) break;
                    el = el.parentElement;
                }
                return parts.join(' > ');
            }

            function onTouch(e) {
                var t = e.target;
                if (!t || t === overlay) return;
                e.preventDefault();
                e.stopPropagation();
                var r = t.getBoundingClientRect();
                overlay.style.display = 'block';
                overlay.style.left = r.left + 'px';
                overlay.style.top = r.top + 'px';
                overlay.style.width = r.width + 'px';
                overlay.style.height = r.height + 'px';
                var sel = cssPath(t);
                if (sel && window.SearchDroidBridge) {
                    t.style.setProperty('display', 'none', 'important');
                    window.SearchDroidBridge.onElementPicked(sel);
                }
                cleanup();
            }

            function cleanup() {
                window.__searchDroidPickerActive = false;
                document.removeEventListener('click', onTouch, true);
                if (overlay.parentNode) overlay.parentNode.removeChild(overlay);
            }
            window.__searchDroidStopPicker = cleanup;
            document.addEventListener('click', onTouch, true);
        })();
    """.trimIndent()

    val EXTRACT_READER_JS = """
        (function() {
            var title = document.title || '';
            var article = document.querySelector('article') || document.querySelector('main') || document.body;
            if (!article) return JSON.stringify({ title: title, paragraphs: [] });
            var clone = article.cloneNode(true);
            var junk = clone.querySelectorAll('script,style,nav,aside,footer,header,iframe,noscript,form,.ad,.ads');
            junk.forEach(function(n) { n.remove(); });
            var blocks = clone.querySelectorAll('h1,h2,h3,p,li,blockquote,pre');
            var out = [];
            blocks.forEach(function(b) {
                var txt = (b.innerText || b.textContent || '').trim();
                if (txt.length > 20 || b.tagName.startsWith('H')) {
                    out.push({ tag: b.tagName.toLowerCase(), text: txt });
                }
            });
            if (out.length === 0) {
                var raw = (clone.innerText || '').split('\n').map(function(s){ return s.trim(); }).filter(function(s){ return s.length > 30; });
                raw.forEach(function(t){ out.push({ tag: 'p', text: t }); });
            }
            return JSON.stringify({ title: title, blocks: out.slice(0, 300) });
        })();
    """.trimIndent()

    val PASSWORD_HOOK_JS = """
        (function() {
            if (window.__sdPasswordHooked) return;
            window.__sdPasswordHooked = true;
            document.addEventListener('submit', function(e) {
                var form = e.target;
                if (!form || !form.querySelector) return;
                var pass = form.querySelector('input[type="password"]');
                if (!pass || !pass.value) return;
                var user = form.querySelector('input[type="email"], input[type="text"], input[name*="user"], input[name*="email"]');
                if (window.SearchDroidBridge) {
                    window.SearchDroidBridge.onCredentialsSubmitted(
                        location.href,
                        document.title || location.hostname,
                        user ? user.value : '',
                        pass.value
                    );
                }
            }, true);
        })();
    """.trimIndent()

    fun buildAutofillJs(username: String, password: String): String {
        val u = JSONObject.quote(username)
        val p = JSONObject.quote(password)
        return """
            (function() {
                var pass = document.querySelector('input[type="password"]');
                var user = document.querySelector('input[type="email"], input[type="text"], input[name*="user"], input[name*="email"]');
                function setVal(el, val) {
                    if (!el) return;
                    el.focus();
                    el.value = val;
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                }
                setVal(user, $u);
                setVal(pass, $p);
            })();
        """.trimIndent()
    }
}
