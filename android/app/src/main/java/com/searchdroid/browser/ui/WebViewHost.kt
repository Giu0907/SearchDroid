package com.searchdroid.browser.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.ConsoleMessage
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
import com.searchdroid.browser.engine.ExtensionsEngine
import com.searchdroid.browser.engine.Shield
import com.searchdroid.browser.model.TabItem

private const val DESKTOP_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"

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
                        javaScriptEnabled = state.settings.javascriptEnabled
                        domStorageEnabled = !tab.isPrivate
                        databaseEnabled = !tab.isPrivate
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        builtInZoomControls = true
                        displayZoomControls = false
                        mediaPlaybackRequiresUserGesture = !state.settings.autoPlayAllowed
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        allowFileAccess = true
                        textZoom = state.settings.defaultZoomPercent
                        setSupportMultipleWindows(true)
                        javaScriptCanOpenWindowsAutomatically = true
                    }
                    CookieManager.getInstance().setAcceptCookie(!tab.isPrivate)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, !state.settings.blockThirdPartyCookies)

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

                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                            consoleMessage?.let {
                                state.consoleLogs.add("[${it.messageLevel()}] ${it.message()}")
                                if (state.consoleLogs.size > 200) state.consoleLogs.removeAt(0)
                            }
                            return super.onConsoleMessage(consoleMessage)
                        }

                        override fun onShowFileChooser(
                            webView: WebView?,
                            filePathCallback: android.webkit.ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?
                        ): Boolean {
                            if (filePathCallback == null) return false
                            val handler = state.onOpenFileChooser ?: return false
                            handler(filePathCallback)
                            return true
                        }

                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: android.os.Message?
                        ): Boolean {
                            val hitUrl = view?.hitTestResult?.extra
                            if (!hitUrl.isNullOrBlank() && hitUrl.startsWith("http", true)) {
                                state.newTab(url = hitUrl, isPrivate = tab.isPrivate, select = true)
                                return true
                            }
                            val ctxLocal = view?.context ?: return false
                            val tempWebView = WebView(ctxLocal).apply {
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                                        val target = req?.url?.toString()
                                        if (!target.isNullOrBlank()) {
                                            state.newTab(url = target, isPrivate = tab.isPrivate, select = true)
                                        }
                                        v?.destroy()
                                        return true
                                    }
                                }
                            }
                            val transport = resultMsg?.obj as? WebView.WebViewTransport
                            transport?.webView = tempWebView
                            resultMsg?.sendToTarget()
                            return true
                        }

                        override fun onShowCustomView(view: android.view.View?, callback: CustomViewCallback?) {
                            state.fullscreenVideoView = view
                            state.fullscreenVideoCallback = callback
                        }

                        override fun onHideCustomView() {
                            state.fullscreenVideoCallback?.onCustomViewHidden()
                            state.fullscreenVideoView = null
                            state.fullscreenVideoCallback = null
                        }

                        override fun onGeolocationPermissionsShowPrompt(
                            origin: String?,
                            callback: android.webkit.GeolocationPermissions.Callback?
                        ) {
                            if (origin == null || callback == null) return
                            state.pendingSitePermission = PendingSitePermission(
                                origin = origin,
                                description = "access your location",
                                onAllow = { callback.invoke(origin, true, false); state.pendingSitePermission = null },
                                onDeny = { callback.invoke(origin, false, false); state.pendingSitePermission = null }
                            )
                        }

                        override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                            if (request == null) return
                            val host = request.origin?.host ?: "This site"
                            val desc = request.resources.joinToString(", ") {
                                it.substringAfterLast('.').lowercase()
                            }
                            post {
                                state.pendingSitePermission = PendingSitePermission(
                                    origin = host,
                                    description = "use $desc",
                                    onAllow = { request.grant(request.resources); state.pendingSitePermission = null },
                                    onDeny = { request.deny(); state.pendingSitePermission = null }
                                )
                            }
                        }

                        override fun onJsAlert(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult?): Boolean {
                            val host = runCatching { Uri.parse(url.orEmpty()).host }.getOrNull() ?: "Page"
                            state.pendingJsDialog = PendingJsDialog(
                                kind = "alert",
                                host = host,
                                message = message.orEmpty(),
                                onConfirm = { result?.confirm(); state.pendingJsDialog = null },
                                onCancel = { result?.cancel(); state.pendingJsDialog = null }
                            )
                            return true
                        }

                        override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult?): Boolean {
                            val host = runCatching { Uri.parse(url.orEmpty()).host }.getOrNull() ?: "Page"
                            state.pendingJsDialog = PendingJsDialog(
                                kind = "confirm",
                                host = host,
                                message = message.orEmpty(),
                                onConfirm = { result?.confirm(); state.pendingJsDialog = null },
                                onCancel = { result?.cancel(); state.pendingJsDialog = null }
                            )
                            return true
                        }

                        override fun onJsPrompt(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            defaultValue: String?,
                            result: android.webkit.JsPromptResult?
                        ): Boolean {
                            val host = runCatching { Uri.parse(url.orEmpty()).host }.getOrNull() ?: "Page"
                            state.pendingJsDialog = PendingJsDialog(
                                kind = "prompt",
                                host = host,
                                message = message.orEmpty(),
                                defaultValue = defaultValue.orEmpty(),
                                onConfirm = { value -> result?.confirm(value.orEmpty()); state.pendingJsDialog = null },
                                onCancel = { result?.cancel(); state.pendingJsDialog = null }
                            )
                            return true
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
                            if (!reqUrl.startsWith("http://", true) &&
                                !reqUrl.startsWith("https://", true) &&
                                !reqUrl.startsWith("about:", true)
                            ) {
                                runCatching {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(reqUrl))
                                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    view?.context?.startActivity(intent)
                                }
                                return true
                            }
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
                                if (state.settings.sendsPrivacySignal) {
                                    view?.evaluateJavascript(
                                        "try{Object.defineProperty(navigator,'globalPrivacyControl',{value:true,configurable:true});}catch(e){}",
                                        null
                                    )
                                }
                                currentPageHost?.let { host ->
                                    val pref = state.getSitePref(host)
                                    view?.settings?.textZoom = pref.zoomPercent
                                    val customUa = state.settings.customUserAgent.trim()
                                    view?.settings?.userAgentString = when {
                                        pref.desktopMode -> DESKTOP_UA
                                        customUa.isNotEmpty() -> customUa
                                        else -> null
                                    }
                                }
                                state.extensions.filter { it.enabled && it.runAtStart && ExtensionsEngine.matches(it.matchPattern, url) }
                                    .forEach { ext ->
                                        view?.evaluateJavascript(ExtensionsEngine.buildInjectionJs(ext), null)
                                    }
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
                            if (state.settings.offerSavePasswords) {
                                view.evaluateJavascript(Curtain.PASSWORD_HOOK_JS, null)
                            }
                            state.extensions.filter { it.enabled && !it.runAtStart && ExtensionsEngine.matches(it.matchPattern, url) }
                                .forEach { ext ->
                                    view.evaluateJavascript(ExtensionsEngine.buildInjectionJs(ext), null)
                                }
                        }

                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: android.webkit.SslErrorHandler?,
                            error: android.net.http.SslError?
                        ) {
                            val host = runCatching { Uri.parse(error?.url.orEmpty()).host }.getOrNull() ?: "This site"
                            val reason = when (error?.primaryError) {
                                android.net.http.SslError.SSL_EXPIRED -> "Certificate has expired."
                                android.net.http.SslError.SSL_IDMISMATCH -> "Certificate hostname mismatch."
                                android.net.http.SslError.SSL_UNTRUSTED -> "Certificate authority is not trusted."
                                else -> "Connection certificate is not valid."
                            }
                            view?.post {
                                state.pendingSslWarning = PendingSslWarning(
                                    host = host,
                                    reason = reason,
                                    onProceed = { handler?.proceed(); state.pendingSslWarning = null },
                                    onCancel = { handler?.cancel(); state.pendingSslWarning = null }
                                )
                            }
                        }
                    }

                    setDownloadListener { dlUrl, userAgent, contentDisposition, mimeType, _ ->
                        state.startDownload(dlUrl, userAgent, contentDisposition, mimeType)
                    }

                    // Link Peek & Image Context Menu on long-press
                    setOnLongClickListener {
                        val hit = hitTestResult
                        val extra = hit.extra
                        if (hit.type == WebView.HitTestResult.IMAGE_TYPE && !extra.isNullOrBlank() && extra.startsWith("http", true)) {
                            state.imageContextUrl = extra
                            return@setOnLongClickListener true
                        }
                        if ((hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE || hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) &&
                            !extra.isNullOrBlank() && extra.startsWith("http", true)
                        ) {
                            state.peekUrl = extra
                            return@setOnLongClickListener true
                        }
                        false
                    }

                    if (tab.url.isNotBlank()) {
                        loadUrl(tab.url)
                    }
                }
            }
        },
        update = { wv ->
            wv.settings.javaScriptEnabled = state.settings.javascriptEnabled
            wv.settings.loadsImagesAutomatically = state.settings.loadImages
            wv.settings.blockNetworkImage = !state.settings.loadImages
            wv.settings.mediaPlaybackRequiresUserGesture = !state.settings.autoPlayAllowed
            CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !state.settings.blockThirdPartyCookies)
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, isDark)
            }
            if (tab.url.isNotBlank() && wv.url == null) {
                wv.loadUrl(tab.url)
            }
        }
    )
}
