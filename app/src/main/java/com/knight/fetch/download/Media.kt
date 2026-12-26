package com.knight.fetch.download

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class YtFormat(
    @SerialName("format_id") val formatId: String = "",
    val ext: String = "",
    val vcodec: String? = null,
    val acodec: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Double = 0.0,
    val tbr: Double = 0.0,
    val abr: Double = 0.0,
    @SerialName("format_note") val note: String? = null,
    @SerialName("filesize") val fileSize: Long = 0L,
    @SerialName("filesize_approx") val fileSizeApprox: Long = 0L,
    val protocol: String? = null,
) {
    val isVideo: Boolean get() = !vcodec.isNullOrEmpty() && vcodec != "none"
    val isAudioOnly: Boolean get() = (vcodec.isNullOrEmpty() || vcodec == "none") && !acodec.isNullOrEmpty() && acodec != "none"
    val bytes: Long get() = if (fileSize > 0) fileSize else fileSizeApprox
    val isAv1: Boolean get() = vcodec?.startsWith("av01") == true
}

@Serializable
data class YtSubtitle(
    val ext: String = "",
    val name: String? = null,
)

@Serializable
data class YtThumbnail(
    val url: String = "",
)

@Serializable
data class YtInfo(
    val id: String = "",
    val title: String = "",
    val fulltitle: String? = null,
    val duration: Double = 0.0,
    val thumbnail: String? = null,
    val thumbnails: List<YtThumbnail> = emptyList(),
    val uploader: String? = null,
    val webpage_url: String? = null,
    val extractor: String? = null,
    val formats: List<YtFormat> = emptyList(),
    val subtitles: Map<String, List<YtSubtitle>> = emptyMap(),
    @SerialName("automatic_captions") val automaticCaptions: Map<String, List<YtSubtitle>> = emptyMap(),
    @SerialName("_type") val type: String? = null,
    val entries: List<YtInfo?>? = null,
    @SerialName("playlist_count") val playlistCount: Int = 0,
) {
    val displayTitle: String get() = fulltitle?.takeIf { it.isNotBlank() } ?: title
    val bestThumbnail: String?
        get() = thumbnail?.takeIf { it.isNotBlank() }
            ?: thumbnails.lastOrNull { it.url.isNotBlank() }?.url
            ?: entries?.firstNotNullOfOrNull { it?.bestThumbnail }
    val isPlaylist: Boolean get() = (type == "playlist" || !entries.isNullOrEmpty())
    val entryCount: Int get() = playlistCount.takeIf { it > 0 } ?: entries?.count { it != null } ?: 0
    val subtitleLangs: List<String> get() = subtitles.keys.sorted()
    val autoCaptionLangs: List<String> get() = automaticCaptions.keys.sorted()
}

object YtJson {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    fun parse(raw: String): YtInfo = json.decodeFromString(YtInfo.serializer(), raw.trim())
}
