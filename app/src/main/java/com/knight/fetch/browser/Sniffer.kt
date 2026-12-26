package com.knight.fetch.browser

enum class MediaKind(val label: String) {
    HLS("HLS stream"),
    DASH("DASH stream"),
    VIDEO("Video"),
    AUDIO("Audio"),
}

data class MediaCandidate(
    val url: String,
    val kind: MediaKind,
    val pageUrl: String,
    val pageTitle: String,
    val headers: String = "",
)

object MediaSniffer {
    fun classify(rawUrl: String): MediaKind? {
        if (rawUrl.startsWith("blob:") || rawUrl.startsWith("data:")) return null
        val clean = rawUrl.substringBefore('#').substringBefore('?').lowercase()
        return when {
            clean.endsWith(".m3u8") -> MediaKind.HLS
            clean.endsWith(".mpd") -> MediaKind.DASH
            clean.endsWith(".mp4") || clean.endsWith(".m4v") || clean.endsWith(".webm") ||
                clean.endsWith(".mkv") || clean.endsWith(".mov") -> MediaKind.VIDEO
            clean.endsWith(".m4a") || clean.endsWith(".mp3") || clean.endsWith(".ogg") ||
                clean.endsWith(".opus") || clean.endsWith(".flac") -> MediaKind.AUDIO
            else -> null
        }
    }

    fun looksLikeSegment(url: String): Boolean {
        val clean = url.substringBefore('?').lowercase()
        return clean.endsWith(".ts") || clean.endsWith(".m4s") || clean.contains("seg-") ||
            clean.contains("/seg/") || clean.endsWith(".aac")
    }
}
