package com.example

import com.example.model.formatBytes
import com.example.model.formatSpeed
import com.example.network.MediaLinkExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLinkExtractorTest {

    @Test
    fun extractFirstUrl_handlesSharedTextAndBareDomains() {
        val fromShare = MediaLinkExtractor.extractFirstUrl("Check this video out: https://cdn.example.com/clip_720p.mp4?token=abc !")
        assertEquals("https://cdn.example.com/clip_720p.mp4?token=abc", fromShare)

        val bareDomain = MediaLinkExtractor.extractFirstUrl("example.com/video.mp4")
        assertEquals("https://example.com/video.mp4", bareDomain)
    }

    @Test
    fun isMediaResourceUrl_detectsVideoAudioAndHls() {
        assertTrue(MediaLinkExtractor.isMediaResourceUrl("https://cdn.site.org/movie/hd_1080p.mp4?exp=123"))
        assertTrue(MediaLinkExtractor.isMediaResourceUrl("https://stream.site.org/live/master.m3u8"))
        assertTrue(MediaLinkExtractor.isMediaResourceUrl("https://audio.site.org/track.m4a"))
        assertFalse(MediaLinkExtractor.isMediaResourceUrl("https://site.org/watch?v=12345"))
    }

    @Test
    fun buildMediaFromHeaders_assignsQualityAndExtension() {
        val media = MediaLinkExtractor.buildMediaFromHeaders(
            url = "https://cdn.example.com/videos/trailer_1080p.mp4",
            title = "Sample: Trailer/Clip?",
            mimeType = "video/mp4",
            sizeBytes = 15_728_640L,
            sourcePageUrl = "https://example.com/watch"
        )
        assertEquals("1080p FHD", media.qualityLabel)
        assertEquals("mp4", media.extension)
        assertEquals("Sample Trailer Clip", media.title)
        assertFalse(media.isAudioOnly)
    }

    @Test
    fun formattingHelpers_formatBytesAndSpeed() {
        assertEquals("15.0 MB", formatBytes(15_728_640L))
        assertEquals("Unknown size", formatBytes(-1L))
        assertEquals("512 KB/s", formatSpeed(512 * 1024L))
        assertEquals("2.00 MB/s", formatSpeed(2 * 1024L * 1024L))
    }
}
