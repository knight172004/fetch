package com.knight.fetch.download

import android.media.MediaCodecList

enum class QualityKind { VIDEO, AUDIO }

data class QualityOption(
    val label: String,
    val detail: String,
    val selector: String,
    val kind: QualityKind,
    val bytes: Long,
    val height: Int = 0,
)

object CodecSupport {
    fun hasDecoder(mime: String): Boolean = try {
        MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.any { info ->
            !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
        }
    } catch (ignored: Throwable) {
        false
    }

    val av1Supported: Boolean by lazy { hasDecoder("video/av01") }
}

object FormatBuilder {
    fun qualities(
        info: YtInfo,
        av1Ok: Boolean = CodecSupport.av1Supported,
        audioFormat: String = "m4a",
    ): List<QualityOption> {
        val videos = info.formats.filter { it.isVideo && it.height > 0 }
        val audios = info.formats.filter { it.isAudioOnly }
        val bestAudioBytes = audios.maxOfOrNull { it.bytes } ?: 0L

        val usable = videos.filter { av1Ok || !it.isAv1 }
        val byHeight = usable.groupBy { it.height }

        val options = mutableListOf<QualityOption>()
        options += QualityOption(
            label = "Best quality",
            detail = "Highest video and audio available",
            selector = videoSelector(null, av1Ok),
            kind = QualityKind.VIDEO,
            bytes = (usable.maxOfOrNull { it.bytes } ?: 0L) + bestAudioBytes,
        )

        byHeight.keys.sortedDescending().forEach { height ->
            val group = byHeight.getValue(height)
            val best = group.maxByOrNull { it.tbr }
            val mp4Friendly = group.any { it.vcodec?.startsWith("avc1") == true }
            val fps = best?.fps ?: 0.0
            val detail = buildString {
                append(if (mp4Friendly) "MP4" else (best?.ext?.uppercase() ?: "video"))
                if (fps >= 50) append(" · ").append(fps.toInt()).append("fps")
            }
            options += QualityOption(
                label = "${height}p",
                detail = detail,
                selector = videoSelector(height, av1Ok),
                kind = QualityKind.VIDEO,
                bytes = (best?.bytes ?: 0L) + bestAudioBytes,
                height = height,
            )
        }

        if (info.isPlaylist && byHeight.isEmpty()) {
            listOf(1080, 720, 480).forEach { height ->
                options += QualityOption(
                    label = "${height}p",
                    detail = "Up to ${height}p for each video",
                    selector = playlistSelector(QualityKind.VIDEO, height, av1Ok),
                    kind = QualityKind.VIDEO,
                    bytes = 0L,
                    height = height,
                )
            }
        }

        val bestAudio = audios.maxByOrNull { it.abr }
        options += QualityOption(
            label = "Audio only",
            detail = buildString {
                append(audioFormat.ifBlank { "m4a" }.uppercase())
                bestAudio?.abr?.takeIf { it > 0 }?.let { append(" · ").append(it.toInt()).append("kbps") }
            },
            selector = "ba/b",
            kind = QualityKind.AUDIO,
            bytes = bestAudioBytes,
        )
        return options
    }

    private fun videoSelector(height: Int?, av1Ok: Boolean): String {
        val cap = if (height != null) "[height<=$height]" else ""
        val noAv1 = if (av1Ok) "" else "[vcodec!*=av01]"
        val mp4 = "bv*$cap$noAv1[vcodec^=avc1]+ba[acodec^=mp4a]"
        val anyVideo = "bv*$cap$noAv1+ba"
        val merged = if (height != null) "b$cap" else "b"
        return "$mp4/$anyVideo/$merged/best"
    }

    fun playlistSelector(kind: QualityKind, height: Int?, av1Ok: Boolean): String =
        if (kind == QualityKind.AUDIO) "ba/b" else videoSelector(height, av1Ok)
}
