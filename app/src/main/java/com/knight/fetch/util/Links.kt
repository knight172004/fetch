package com.knight.fetch.util

import java.net.URI
import java.net.URLDecoder

private val DIRECT_MEDIA = listOf(".m3u8", ".mpd", ".mp4", ".m4v", ".webm", ".mkv", ".mov", ".m4a", ".mp3", ".ogg", ".opus", ".flac")

fun looksLikeDirectMedia(url: String): Boolean {
    val clean = url.substringBefore('#').substringBefore('?').lowercase()
    return DIRECT_MEDIA.any { clean.endsWith(it) }
}

fun extractUrl(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    val match = Regex("https?://\\S+").find(trimmed)
    if (match != null) return match.value.trimEnd('.', ',', ')', '"', '\'')
    return if (trimmed.contains('.') && !trimmed.contains(" ") && !trimmed.startsWith("http")) "https://$trimmed" else null
}

fun fallbackTitleFromUrl(url: String): String {
    val clean = url.substringBefore('#').substringBefore('?')
    val segment = clean.substringAfterLast('/', "").trim()
    if (segment.isNotBlank() && !segment.contains("://")) {
        val decoded = runCatching { URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
        val base = decoded.substringBeforeLast('.').ifBlank { decoded }
        if (base.isNotBlank()) return base.take(120)
    }
    return displayHost(url).ifBlank { url }
}

fun displayHost(url: String): String =
    runCatching { URI(url).host?.removePrefix("www.") }.getOrNull().orEmpty()

fun hasVideoAndPlaylist(url: String): Boolean {
    val query = url.substringAfter('?', "").substringBefore('#')
    if (query.isEmpty()) return false
    val params = query.split('&').mapNotNull { part ->
        val idx = part.indexOf('=')
        if (idx <= 0) null else part.substring(0, idx).lowercase() to part.substring(idx + 1)
    }.toMap()
    val hasList = !params["list"].isNullOrBlank()
    if (!hasList) return false
    val hasVideoParam = !params["v"].isNullOrBlank()
    val path = url.substringBefore('?').lowercase()
    val isShortLink = path.contains("youtu.be/") || path.contains("/shorts/")
    return hasVideoParam || isShortLink
}
