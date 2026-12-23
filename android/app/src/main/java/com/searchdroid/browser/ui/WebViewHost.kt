package com.searchdroid.browser.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.searchdroid.browser.engine.Curtain
import com.searchdroid.browser.engine.Shield
import com.searchdroid.browser.model.TabItem

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewPane(
    tab: TabItem,
    state: BrowserState,
    modifier: Modifier = Modifier
) {
    val isDark = LocalSearchPalette.current.isDark
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            state.getOrCreateWebView(tab.id) {
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = !tab.isPrivate
                        databaseEnabled = !tab.isPrivate
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        builtInZoomControls = true
                        displayZoomControls = false
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    }
                    CookieManager.getInstance().setAcceptCookie(!tab.isPrivate)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun onElementPicked(selector: String) {
                            val host = Uri.parse(url ?: "").host ?: return
                            post { state.addHiddenSelector(host, selector) }
                        }

                        @JavascriptInterface
                        fun onCredentialsSubmitted(pageUrl: String, siteTitle: String, username: String, password: String) {
                            if (tab.isPrivate || password.isBlank()) return
                            post {
                                state.pendingSaveCredential = PendingCredentialPrompt(
                                    url = pageUrl,
                                    siteName = siteTitle.ifBlank { Uri.parse(pageUrl).host ?: pageUrl },
                                    username = username,
                                    password = password
                                )
                            }
                        }
                    }, "SearchDroidBridge")

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            if (tab.id == state.activeTabId) {
                                state.pageProgress = newProgress
                            }
                        }

                        override fun onReceivedTitle(view: WebView?, title: String?) {
                            val u = view?.url ?: return
                            state.onPageMetaUpdated(tab.id, u, title)
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        @Volatile
                        private var currentPageHost: String? = runCatching { Uri.parse(tab.url).host }.getOrNull()

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString() ?: return null
                            if (Shield.shouldBlock(reqUrl, currentPageHost, state.settings.blocksAdsAndTrackers, state.shieldAllowlist.toSet())) {
                                view?.post { if (tab.id == state.activeTabId) state.blockedCountForTab++ }
                                return Shield.emptyBlockedResponse()
                            }
                            return null
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val reqUrl = request?.url?.toString() ?: return false
                            currentPageHost = runCatching { Uri.parse(reqUrl).host }.getOrNull() ?: currentPageHost
                            if (state.settings.removesClickIDs) {
                                val stripped = Shield.stripClickIds(reqUrl)
                                if (stripped != reqUrl) {
                                    view?.loadUrl(stripped)
                                    return true
                                }
                            }
                            return false
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            if (url != null) {
                                currentPageHost = runCatching { Uri.parse(url).host }.getOrNull()
                                state.onPageMetaUpdated(tab.id, url, view?.title)
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (url == null || view == null) return
                            state.onPageMetaUpdated(tab.id, url, view.title)
                            val host = Uri.parse(url).host?.lowercase()
                            if (host != null) {
                                val selectors = state.hiddenSelectors[host].orEmpty()
                                if (selectors.isNotEmpty()) {
                                    view.evaluateJavascript(Curtain.buildHideStylesheetJs(selectors), null)
                                }
                            }
                            view.evaluateJavascript(Curtain.PASSWORD_HOOK_JS, null)
                        }
                    }

                    setDownloadListener { dlUrl, userAgent, contentDisposition, mimeType, _ ->
                        state.startDownload(dlUrl, userAgent, contentDisposition, mimeType)
                    }

                    if (tab.url.isNotBlank()) {
                        loadUrl(tab.url)
                    }
                }
            }
        },
        update = { wv ->
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, isDark)
            }
            if (tab.url.isNotBlank() && wv.url == null) {
                wv.loadUrl(tab.url)
            }
        }
    )
}
