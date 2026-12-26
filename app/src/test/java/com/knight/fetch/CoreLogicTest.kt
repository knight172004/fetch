package com.knight.fetch

import com.knight.fetch.download.DownloadManager
import com.knight.fetch.download.Engine
import com.knight.fetch.download.FileKind
import com.knight.fetch.download.FormatBuilder
import com.knight.fetch.download.MediaPublisher
import com.knight.fetch.download.QualityKind
import com.knight.fetch.download.YtJson
import com.knight.fetch.util.displayHost
import com.knight.fetch.util.extractUrl
import com.knight.fetch.util.fallbackTitleFromUrl
import com.knight.fetch.util.formatBytes
import com.knight.fetch.util.formatDuration
import com.knight.fetch.util.formatEta
import com.knight.fetch.util.hasVideoAndPlaylist
import com.knight.fetch.util.looksLikeDirectMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CoreLogicTest {

    private val sample = """
    {
      "_type": "video",
      "id": "abc123",
      "title": "Short title",
      "fulltitle": "A much longer full title",
      "duration": 312.4,
      "thumbnail": "https://i.example.com/thumb.jpg",
      "uploader": "Someone",
      "formats": [
        {"format_id":"137","ext":"mp4","vcodec":"avc1.640028","acodec":"none","height":1080,"fps":30,"tbr":4500.0,"filesize":52000000},
        {"format_id":"399","ext":"mp4","vcodec":"av01.0.08M.08","acodec":"none","height":1080,"fps":30,"tbr":3000.0,"filesize":30000000},
        {"format_id":"136","ext":"mp4","vcodec":"avc1.4d401f","acodec":"none","height":720,"fps":30,"tbr":2200.0,"filesize_approx":24000000},
        {"format_id":"18","ext":"mp4","vcodec":"avc1.42001E","acodec":"mp4a.40.2","height":360,"fps":30,"tbr":700.0,"filesize":9000000},
        {"format_id":"140","ext":"m4a","vcodec":"none","acodec":"mp4a.40.2","abr":128.0,"filesize":4200000},
        {"format_id":"251","ext":"webm","vcodec":"none","acodec":"opus","abr":160.0,"filesize":5000000}
      ],
      "subtitles": {"en":[{"ext":"vtt"}],"ar":[{"ext":"vtt"}]},
      "automatic_captions": {"en":[{"ext":"vtt"}],"de":[{"ext":"vtt"}]}
    }
    """.trimIndent()

    private val flatPlaylistSample = """
    {
      "_type": "playlist",
      "id": "PL123",
      "title": "My Playlist",
      "thumbnails": [{"url": "https://i.example.com/pl.jpg"}],
      "entries": [
        {"id": "v1", "title": "First"},
        null,
        {"id": "v2", "title": "Second", "thumbnail": "https://i.example.com/v2.jpg"}
      ]
    }
    """.trimIndent()

    @Test
    fun parsesVideoInfo() {
        val info = YtJson.parse(sample)
        assertEquals("A much longer full title", info.displayTitle)
        assertEquals(6, info.formats.size)
        assertEquals(312.4, info.duration, 0.01)
        assertEquals(listOf("ar", "en"), info.subtitleLangs)
        assertEquals(listOf("de", "en"), info.autoCaptionLangs)
        assertTrue(info.formats.any { it.isAv1 })
        assertTrue(info.formats.any { it.isAudioOnly })
        assertFalse(info.isPlaylist)
    }

    @Test
    fun parsesFlatPlaylistWithNullEntriesAndBuildsResolutionLadder() {
        val info = YtJson.parse(flatPlaylistSample)
        assertTrue(info.isPlaylist)
        assertEquals(2, info.entryCount)
        assertEquals("https://i.example.com/pl.jpg", info.bestThumbnail)

        val options = FormatBuilder.qualities(info, av1Ok = false, audioFormat = "opus")
        assertEquals(listOf("Best quality", "1080p", "720p", "480p", "Audio only"), options.map { it.label })
        assertTrue(options[1].selector.contains("height<=1080"))
        assertTrue(options[1].selector.contains("vcodec!*=av01"))
        assertTrue(options.last().detail.startsWith("OPUS"))
    }

    @Test
    fun buildsQualityLadderWithAv1Guard() {
        val info = YtJson.parse(sample)
        val withAv1 = FormatBuilder.qualities(info, av1Ok = true, audioFormat = "mp3")
        val withoutAv1 = FormatBuilder.qualities(info, av1Ok = false, audioFormat = "m4a")

        assertEquals("Best quality", withAv1.first().label)
        assertEquals(QualityKind.AUDIO, withAv1.last().kind)
        assertTrue(withAv1.last().detail.startsWith("MP3"))
        assertTrue(withAv1.first().selector.contains("bv*"))
        assertTrue(withoutAv1.first().selector.contains("vcodec!*=av01"))
        assertTrue(withAv1.any { it.label == "1080p" })
        assertTrue(withoutAv1.any { it.label == "720p" })

        val heights = withAv1.filter { it.kind == QualityKind.VIDEO && it.height > 0 }.map { it.height }
        assertEquals(heights.sortedDescending(), heights)
        assertTrue(withAv1.first().bytes > 0)
    }

    @Test
    fun normalizesYoutubeDlProgressScale() {
        assertEquals(0.455f, DownloadManager.normalizeProgress(45.5f, 0.1f), 0.0001f)
        assertEquals(0.01f, DownloadManager.normalizeProgress(1.0f, 0f), 0.0001f)
        assertEquals(1.0f, DownloadManager.normalizeProgress(100.0f, 0.9f), 0.0001f)
        assertEquals(1.0f, DownloadManager.normalizeProgress(120.0f, 0.9f), 0.0001f)
        assertEquals(0.32f, DownloadManager.normalizeProgress(-1.0f, 0.32f), 0.0001f)
        assertEquals(0.32f, DownloadManager.normalizeProgress(Float.NaN, 0.32f), 0.0001f)
    }

    @Test
    fun parsesDownloadSpeedFromProgressLine() {
        assertEquals(
            "3.45MiB/s",
            DownloadManager.parseSpeed("[download]  42.3% of 50.00MiB at 3.45MiB/s ETA 00:08"),
        )
        assertEquals("", DownloadManager.parseSpeed("[download] Destination: clip.mp4"))
    }

    @Test
    fun buildsSubtitleArgumentsIncludingAutoCaptionsWithoutManualLangs() {
        assertTrue(Engine.buildSubtitleArgs("", autoSubs = false, embedSubs = true, audioOnly = false).isEmpty())

        val autoOnly = Engine.buildSubtitleArgs(
            subLangs = "",
            autoSubs = true,
            embedSubs = true,
            audioOnly = false,
            defaultLang = "ar",
        )
        assertTrue(autoOnly.contains("--write-auto-subs" to null))
        assertTrue(autoOnly.contains("--sub-langs" to "ar.*,en.*"))
        assertTrue(autoOnly.contains("--embed-subs" to null))
        assertFalse(autoOnly.any { it.first == "--write-subs" })

        val audioOnlyAuto = Engine.buildSubtitleArgs(
            subLangs = "en",
            autoSubs = true,
            embedSubs = true,
            audioOnly = true,
        )
        assertTrue(audioOnlyAuto.contains("--write-subs" to null))
        assertTrue(audioOnlyAuto.contains("--write-auto-subs" to null))
        assertTrue(audioOnlyAuto.contains("--sub-langs" to "en"))
        assertFalse(audioOnlyAuto.any { it.first == "--embed-subs" })
    }

    @Test
    fun classifiesMediaAndSubtitleFilesCorrectly() {
        assertEquals(FileKind.SUBTITLE, MediaPublisher.classifyFile(File("clip.en.vtt"), audioOnly = false))
        assertEquals("text/vtt", MediaPublisher.mimeFor(File("clip.en.vtt"), audioOnly = false))
        assertEquals("application/x-subrip", MediaPublisher.mimeFor(File("clip.ar.srt"), audioOnly = false))
        assertEquals(FileKind.VIDEO, MediaPublisher.classifyFile(File("clip.mp4"), audioOnly = false))
        assertEquals(FileKind.AUDIO, MediaPublisher.classifyFile(File("song.opus"), audioOnly = true))
    }

    @Test
    fun readsPastedLinksAndExtractsFallbackTitlesAndPlaylistFlags() {
        assertEquals("https://example.com/watch?v=1", extractUrl("https://example.com/watch?v=1"))
        assertEquals("https://example.com/clip", extractUrl("look at this https://example.com/clip wow"))
        assertEquals("https://example.com", extractUrl("example.com"))
        assertEquals("https://example.com/x", extractUrl("https://example.com/x."))
        assertNull(extractUrl("just some words"))
        assertNull(extractUrl("   "))

        assertEquals("my clip", fallbackTitleFromUrl("https://cdn.example.com/files/my%20clip.mp4?token=1"))
        assertEquals("youtube.com", displayHost("https://www.youtube.com/watch?v=abc"))

        assertTrue(hasVideoAndPlaylist("https://www.youtube.com/watch?v=abc123&list=PL999"))
        assertTrue(hasVideoAndPlaylist("https://youtu.be/abc123?list=PL999"))
        assertFalse(hasVideoAndPlaylist("https://www.youtube.com/playlist?list=PL999"))
        assertFalse(hasVideoAndPlaylist("https://www.youtube.com/watch?v=abc123"))
    }

    @Test
    fun spotsDirectMediaLinksAndFormatsUnits() {
        assertTrue(looksLikeDirectMedia("https://cdn.example.com/master.m3u8?token=1"))
        assertTrue(looksLikeDirectMedia("https://cdn.example.com/clip.MP4"))
        assertFalse(looksLikeDirectMedia("https://example.com/article/how-to-download"))

        assertEquals("512 B", formatBytes(512))
        assertEquals("1.5 MB", formatBytes(1572864))
        assertEquals("5:12", formatDuration(312.4))
        assertEquals("1:01:05", formatDuration(3665.0))
        assertEquals("2m 5s", formatEta(125))
    }
}
