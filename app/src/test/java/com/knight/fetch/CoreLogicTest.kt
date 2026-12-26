package com.knight.fetch

import com.knight.fetch.browser.MediaKind
import com.knight.fetch.browser.MediaSniffer
import com.knight.fetch.data.SettingsState
import com.knight.fetch.download.FormatBuilder
import com.knight.fetch.download.QualityKind
import com.knight.fetch.download.YtJson
import com.knight.fetch.ui.screens.normalizeInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
        assertTrue(!info.isPlaylist)
    }

    @Test
    fun buildsQualityLadderWithAv1Guard() {
        val info = YtJson.parse(sample)
        val withAv1 = FormatBuilder.qualities(info, av1Ok = true)
        val withoutAv1 = FormatBuilder.qualities(info, av1Ok = false)

        assertEquals("Best quality", withAv1.first().label)
        assertEquals(QualityKind.AUDIO, withAv1.last().kind)
        assertTrue(withAv1.first().selector.contains("bv*"))
        assertTrue(withoutAv1.first().selector.contains("vcodec!*=av01"))
        assertTrue(withAv1.any { it.label == "1080p" })
        assertTrue(withoutAv1.any { it.label == "720p" })

        val heights = withAv1.filter { it.kind == QualityKind.VIDEO && it.height > 0 }.map { it.height }
        assertEquals(heights.sortedDescending(), heights)
        assertTrue(withAv1.first().bytes > 0)
    }

    @Test
    fun detectsMediaLinks() {
        assertEquals(MediaKind.HLS, MediaSniffer.classify("https://cdn.example.com/master.m3u8?token=1"))
        assertEquals(MediaKind.DASH, MediaSniffer.classify("https://cdn.example.com/stream.mpd"))
        assertEquals(MediaKind.VIDEO, MediaSniffer.classify("https://cdn.example.com/clip.MP4"))
        assertEquals(MediaKind.AUDIO, MediaSniffer.classify("https://cdn.example.com/track.m4a"))
        assertNull(MediaSniffer.classify("https://example.com/article/how-to-download"))
        assertNull(MediaSniffer.classify("blob:https://example.com/1234"))
        assertTrue(MediaSniffer.looksLikeSegment("https://cdn.example.com/seg-12.m4s"))
    }

    @Test
    fun normalizesAddressBarInput() {
        assertEquals("https://example.com", normalizeInput("example.com", SettingsState.ENGINE_DUCK))
        assertEquals("https://a.b/c?d=1", normalizeInput("https://a.b/c?d=1", SettingsState.ENGINE_DUCK))
        assertTrue(normalizeInput("how to sew", SettingsState.ENGINE_DUCK).startsWith("https://duckduckgo.com/"))
        assertTrue(normalizeInput("how to sew", SettingsState.ENGINE_GOOGLE).contains("google.com/search"))
        assertEquals("", normalizeInput("   ", SettingsState.ENGINE_DUCK))
    }
}
