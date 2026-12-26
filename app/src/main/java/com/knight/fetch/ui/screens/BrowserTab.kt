package com.knight.fetch.ui.screens

import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class TabController {
    var webView: WebView? = null

    fun load(url: String) {
        webView?.loadUrl(url)
    }

    fun back() {
        webView?.let { if (it.canGoBack()) it.goBack() }
    }

    fun forward() {
        webView?.let { if (it.canGoForward()) it.goForward() }
    }

    fun reload() {
        webView?.reload()
    }

    fun stop() {
        webView?.stopLoading()
    }
}

class BrowserTab(val id: String, initialUrl: String) {
    var url by mutableStateOf(initialUrl)
    var title by mutableStateOf("")
    var progress by mutableFloatStateOf(0f)
    var loading by mutableStateOf(false)
    var canBack by mutableStateOf(false)
    var canForward by mutableStateOf(false)
    var scrollY by mutableIntStateOf(0)
    val controller = TabController()
}

fun normalizeInput(input: String, engine: String): String {
    val text = input.trim()
    if (text.isEmpty()) return ""
    if (text.startsWith("http://") || text.startsWith("https://")) return text
    if (text.startsWith("about:") || text.startsWith("file:")) return text
    val looksLikeHost = text.contains(".") && !text.contains(" ")
    return if (looksLikeHost) "https://$text" else com.knight.fetch.data.SettingsState.searchUrl(engine, text)
}
