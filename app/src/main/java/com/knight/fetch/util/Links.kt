package com.knight.fetch.util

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
