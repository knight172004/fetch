package com.knight.fetch.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.knight.fetch.browser.AdBlocker
import com.knight.fetch.browser.BrowserStore
import com.knight.fetch.browser.InjectedScript
import com.knight.fetch.browser.MediaCandidate
import com.knight.fetch.browser.MediaSniffer
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewHost(
    tab: BrowserTab,
    store: BrowserStore,
    adBlocker: AdBlocker,
    privateMode: Boolean,
    adBlockEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = !privateMode
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    setSupportMultipleWindows(false)
                    javaScriptCanOpenWindowsAutomatically = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString = "$userAgentString Fetch/1.0"
                }
                val cookies = CookieManager.getInstance()
                cookies.setAcceptCookie(!privateMode)
                cookies.setAcceptThirdPartyCookies(this, !privateMode)

                addJavascriptInterface(Bridge(tab, store, privateMode), "FetchBridge")

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        tab.progress = newProgress / 100f
                        tab.loading = newProgress in 1..99
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        if (!title.isNullOrBlank()) tab.title = title
                    }

                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?,
                    ): Boolean = false
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val url = request?.url?.toString() ?: return null
                        if (adBlockEnabled && adBlocker.isBlocked(url)) {
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        val kind = MediaSniffer.classify(url)
                        if (kind != null && !MediaSniffer.looksLikeSegment(url)) {
                            store.addCandidate(
                                tab.id,
                                MediaCandidate(
                                    url = url,
                                    kind = kind,
                                    pageUrl = tab.url,
                                    pageTitle = tab.title,
                                    headers = buildHeaders(tab.url, privateMode),
                                ),
                            )
                        }
                        return null
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        if (url != null) tab.url = url
                        tab.progress = 0.02f
                        tab.loading = true
                        tab.scrollY = 0
                        store.clearCandidates(tab.id)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        view?.evaluateJavascript(InjectedScript.JS, null)
                        tab.canBack = view?.canGoBack() ?: false
                        tab.canForward = view?.canGoForward() ?: false
                        tab.loading = false
                        tab.progress = 1f
                        if (url != null) {
                            tab.url = url
                            store.recordVisit(url, tab.title)
                        }
                    }

                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                        tab.canBack = view?.canGoBack() ?: false
                        tab.canForward = view?.canGoForward() ?: false
                        if (url != null) tab.url = url
                    }

                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val url = request?.url?.toString() ?: return false
                        return !(url.startsWith("http://") || url.startsWith("https://"))
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                    ) {
                        if (request?.isForMainFrame == true) tab.loading = false
                    }
                }

                tab.controller.webView = this
                if (tab.url.isNotBlank()) loadUrl(tab.url)
            }
        },
    )
}

fun buildHeaders(pageUrl: String, privateMode: Boolean): String {
    val parts = mutableListOf<String>()
    if (pageUrl.startsWith("http")) parts += "Referer: $pageUrl"
    if (!privateMode) {
        try {
            val cookie = CookieManager.getInstance().getCookie(pageUrl)
            if (!cookie.isNullOrBlank()) parts += "Cookie: $cookie"
        } catch (ignored: Throwable) {
        }
    }
    return parts.joinToString("\n")
}

private class Bridge(
    private val tab: BrowserTab,
    private val store: BrowserStore,
    private val privateMode: Boolean,
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun media(url: String, type: String) {
        val kind = MediaSniffer.classify(url) ?: return
        if (MediaSniffer.looksLikeSegment(url)) return
        main.post {
            store.addCandidate(
                tab.id,
                MediaCandidate(
                    url = url,
                    kind = kind,
                    pageUrl = tab.url,
                    pageTitle = tab.title,
                    headers = buildHeaders(tab.url, privateMode),
                ),
            )
        }
    }

    @JavascriptInterface
    fun scroll(y: Int) {
        main.post { tab.scrollY = y }
    }
}
