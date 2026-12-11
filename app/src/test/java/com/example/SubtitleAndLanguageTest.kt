package com.example

import androidx.media3.common.MimeTypes
import com.example.data.addons.PlayableStream
import com.example.data.addons.StreamSourceType
import com.example.data.addons.SubtitleCacheHelper
import com.example.data.addons.detectQualityScore
import com.example.data.addons.extractStreamQualityTiers
import com.example.data.addons.isArabicLanguageCode
import com.example.data.addons.isEnglishLanguageCode
import com.example.data.addons.selectPreferredPlayableStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class SubtitleAndLanguageTest {

    @Test
    fun decodesWindows1256ArabicSrtToUtf8() {
        val sampleSrt = "1\r\n00:00:01,000 --> 00:00:04,000\r\nمرحبا بكم في السينما\r\n"
        val cp1256Bytes = sampleSrt.toByteArray(Charset.forName("windows-1256"))

        val decoded = SubtitleCacheHelper.decodeSubtitleBytesToUtf8(
            rawBytes = cp1256Bytes,
            preferArabicEncoding = true
        )

        assertNotNull(decoded)
        assertEquals("srt", decoded?.extension)
        assertEquals(MimeTypes.APPLICATION_SUBRIP, decoded?.mimeType)
        assertTrue(decoded?.text.orEmpty().contains("مرحبا بكم في السينما"))
    }

    @Test
    fun decodesUtf8BomWebVttCleanly() {
        val vttBody = "WEBVTT\n\n00:00:02.000 --> 00:00:05.000\nترجمة عربية تلقائية\n"
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            vttBody.toByteArray(Charsets.UTF_8)

        val decoded = SubtitleCacheHelper.decodeSubtitleBytesToUtf8(bomBytes)

        assertNotNull(decoded)
        assertEquals("vtt", decoded?.extension)
        assertEquals(MimeTypes.TEXT_VTT, decoded?.mimeType)
        assertTrue(decoded?.text.orEmpty().startsWith("WEBVTT"))
        assertTrue(decoded?.text.orEmpty().contains("ترجمة عربية تلقائية"))
    }

    @Test
    fun rejectsHtmlRateLimitOrErrorPages() {
        val htmlError = "<!DOCTYPE html><html><body><h1>429 Too Many Requests</h1></body></html>"
            .toByteArray(Charsets.UTF_8)

        val decoded = SubtitleCacheHelper.decodeSubtitleBytesToUtf8(htmlError, preferArabicEncoding = true)
        assertNull(decoded)
    }

    @Test
    fun detectsArabicAndEnglishLanguageCodes() {
        assertTrue(isArabicLanguageCode("ar"))
        assertTrue(isArabicLanguageCode("ara"))
        assertTrue(isArabicLanguageCode("arb"))
        assertTrue(isArabicLanguageCode("ar-SA"))
        assertFalse(isArabicLanguageCode("hin"))

        assertTrue(isEnglishLanguageCode("en"))
        assertTrue(isEnglishLanguageCode("eng"))
        assertTrue(isEnglishLanguageCode("en-US"))
        assertFalse(isEnglishLanguageCode("ara"))
    }

    @Test
    fun detectsQualityScoresAccuratelyFrom720To4K() {
        assertEquals(2160, detectQualityScore("Movie.2025.2160p.WEB-DL.4K"))
        assertEquals(1440, detectQualityScore("Movie.2025.1440p.2K"))
        assertEquals(1080, detectQualityScore("Movie.2025.1080p.FHD.BluRay"))
        assertEquals(720, detectQualityScore("Movie.2025.720p.HD.WEB"))
        assertEquals(500, detectQualityScore("Movie.2025.HDR.WEB"))
    }

    @Test
    fun selectsPreferredQualityAndExtracts720PlusTiers() {
        val streams = listOf(
            PlayableStream("s4k", "Addon", "Movie 4K 2160p", url = "https://ex/4k.mp4", sourceType = StreamSourceType.ADDON_HTTP, qualityScore = 2160, languageScore = 1500),
            PlayableStream("s2k", "Addon", "Movie 1440p", url = "https://ex/2k.mp4", sourceType = StreamSourceType.ADDON_HTTP, qualityScore = 1440, languageScore = 1500),
            PlayableStream("s1080", "Addon", "Movie 1080p", url = "https://ex/1080.mp4", sourceType = StreamSourceType.ADDON_HTTP, qualityScore = 1080, languageScore = 1500),
            PlayableStream("s720", "Addon", "Movie 720p", url = "https://ex/720.mp4", sourceType = StreamSourceType.ADDON_HTTP, qualityScore = 720, languageScore = 1500),
            PlayableStream("s480", "Addon", "Movie 480p", url = "https://ex/480.mp4", sourceType = StreamSourceType.ADDON_HTTP, qualityScore = 480, languageScore = 1500)
        )

        assertEquals("s4k", selectPreferredPlayableStream(streams, null)?.id)
        assertEquals("s1080", selectPreferredPlayableStream(streams, 1080)?.id)
        assertEquals("s720", selectPreferredPlayableStream(streams, 720)?.id)
        assertEquals("s2k", selectPreferredPlayableStream(streams, 1440)?.id)

        val tiers = extractStreamQualityTiers(streams)
        assertEquals(listOf(2160, 1440, 1080, 720), tiers.map { it.qualityScore })
    }
}
