package com.example

import androidx.media3.common.MimeTypes
import com.example.data.addons.SubtitleCacheHelper
import com.example.data.addons.isArabicLanguageCode
import com.example.data.addons.isEnglishLanguageCode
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
}
