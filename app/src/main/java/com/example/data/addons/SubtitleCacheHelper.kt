package com.example.data.addons

import android.content.Context
import android.net.Uri
import androidx.media3.common.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.concurrent.TimeUnit

data class DecodedSubtitle(
    val text: String,
    val extension: String,
    val mimeType: String
)

data class CachedSubtitleTrack(
    val id: String,
    val fileUri: Uri,
    val lang: String,
    val label: String,
    val mimeType: String,
    val isArabic: Boolean
)

object SubtitleCacheHelper {

    private val subtitleHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val windows1256Charset: Charset by lazy {
        runCatching { Charset.forName("windows-1256") }.getOrElse { Charsets.ISO_8859_1 }
    }

    private val windows1252Charset: Charset by lazy {
        runCatching { Charset.forName("windows-1252") }.getOrElse { Charsets.ISO_8859_1 }
    }

    fun decodeSubtitleBytesToUtf8(
        rawBytes: ByteArray,
        preferArabicEncoding: Boolean = false
    ): DecodedSubtitle? {
        if (rawBytes.isEmpty()) return null

        val rawText = when {
            rawBytes.size >= 3 &&
                rawBytes[0] == 0xEF.toByte() &&
                rawBytes[1] == 0xBB.toByte() &&
                rawBytes[2] == 0xBF.toByte() -> {
                String(rawBytes, 3, rawBytes.size - 3, Charsets.UTF_8)
            }
            rawBytes.size >= 2 &&
                rawBytes[0] == 0xFF.toByte() &&
                rawBytes[1] == 0xFE.toByte() -> {
                String(rawBytes, 2, rawBytes.size - 2, Charsets.UTF_16LE)
            }
            rawBytes.size >= 2 &&
                rawBytes[0] == 0xFE.toByte() &&
                rawBytes[1] == 0xFF.toByte() -> {
                String(rawBytes, 2, rawBytes.size - 2, Charsets.UTF_16BE)
            }
            else -> decodeSmartSingleByteOrUtf8(rawBytes, preferArabicEncoding)
        }.trimStart('\uFEFF').replace("\r\n", "\n").replace("\r", "\n")

        val trimmed = rawText.trimStart()
        if (trimmed.isEmpty()) return null

        val headerSample = trimmed.take(256).lowercase()
        if (headerSample.startsWith("<!doctype") ||
            headerSample.startsWith("<html") ||
            headerSample.startsWith("{\"error") ||
            headerSample.startsWith("{\"message")
        ) {
            return null
        }

        val (extension, mimeType) = when {
            trimmed.startsWith("WEBVTT", ignoreCase = true) ->
                "vtt" to MimeTypes.TEXT_VTT
            "[script info]" in headerSample || "dialogue:" in rawText.take(2048).lowercase() ->
                "ass" to MimeTypes.TEXT_SSA
            "-->" in rawText ->
                "srt" to MimeTypes.APPLICATION_SUBRIP
            else -> return null
        }

        return DecodedSubtitle(
            text = rawText,
            extension = extension,
            mimeType = mimeType
        )
    }

    private fun decodeSmartSingleByteOrUtf8(
        rawBytes: ByteArray,
        preferArabicEncoding: Boolean
    ): String {
        val strictUtf8 = runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(rawBytes))
                .toString()
        }.getOrNull()

        if (strictUtf8 != null) {
            return strictUtf8
        }

        val cp1256Text = String(rawBytes, windows1256Charset)
        val hasArabicGlyphs = cp1256Text.any { ch -> ch in '\u0600'..'\u06FF' }
        return if (preferArabicEncoding || hasArabicGlyphs) {
            cp1256Text
        } else {
            String(rawBytes, windows1252Charset)
        }
    }

    suspend fun prepareCachedSubtitles(
        context: Context,
        tracks: List<SubtitleTrackItem>,
        maxArabic: Int = 3,
        maxEnglish: Int = 1,
        maxOther: Int = 1
    ): List<CachedSubtitleTrack> = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext emptyList()

        val cacheDir = File(context.cacheDir, "subtitles").apply {
            if (!exists()) mkdirs()
        }
        cleanupOldCacheFiles(cacheDir)

        val unique = tracks.distinctBy { it.url }
        val arabicCandidates = unique.filter { isArabicLanguageCode(it.lang) }
        val englishCandidates = unique.filter { !isArabicLanguageCode(it.lang) && isEnglishLanguageCode(it.lang) }
        val otherCandidates = unique.filter { !isArabicLanguageCode(it.lang) && !isEnglishLanguageCode(it.lang) }

        val resolved = mutableListOf<CachedSubtitleTrack>()

        var arabicSaved = 0
        for (track in arabicCandidates.take(8)) {
            if (arabicSaved >= maxArabic) break
            val cached = downloadAndCacheTrack(cacheDir, track, isArabic = true)
            if (cached != null) {
                resolved.add(cached)
                arabicSaved++
            }
        }

        var englishSaved = 0
        for (track in englishCandidates.take(3)) {
            if (englishSaved >= maxEnglish) break
            val cached = downloadAndCacheTrack(cacheDir, track, isArabic = false)
            if (cached != null) {
                resolved.add(cached)
                englishSaved++
            }
        }

        var otherSaved = 0
        for (track in otherCandidates.take(2)) {
            if (otherSaved >= maxOther) break
            val cached = downloadAndCacheTrack(cacheDir, track, isArabic = false)
            if (cached != null) {
                resolved.add(cached)
                otherSaved++
            }
        }

        resolved
    }

    suspend fun normalizeLocalSubtitleToUtf8(
        context: Context,
        uri: Uri,
        label: String = "Local Subtitle"
    ): CachedSubtitleTrack? = withContext(Dispatchers.IO) {
        val rawBytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext null

        val decoded = decodeSubtitleBytesToUtf8(rawBytes, preferArabicEncoding = true)
            ?: return@withContext null

        val cacheDir = File(context.cacheDir, "subtitles").apply {
            if (!exists()) mkdirs()
        }
        val outFile = File(cacheDir, "local_${uri.toString().hashCode().toUInt()}.${decoded.extension}")
        outFile.writeText(decoded.text, Charsets.UTF_8)

        val containsArabic = decoded.text.any { it in '\u0600'..'\u06FF' }
        CachedSubtitleTrack(
            id = "local_${uri.hashCode()}",
            fileUri = Uri.fromFile(outFile),
            lang = if (containsArabic) "ar" else "und",
            label = label,
            mimeType = decoded.mimeType,
            isArabic = containsArabic
        )
    }

    private fun downloadAndCacheTrack(
        cacheDir: File,
        track: SubtitleTrackItem,
        isArabic: Boolean
    ): CachedSubtitleTrack? {
        return runCatching {
            val request = Request.Builder()
                .url(track.url)
                .header("User-Agent", "CineBoard/1.0")
                .header("Accept", "text/plain, application/x-subrip, text/vtt, */*")
                .build()

            subtitleHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val bytes = response.body?.bytes() ?: return@runCatching null
                if (bytes.size > 5 * 1024 * 1024) return@runCatching null

                val decoded = decodeSubtitleBytesToUtf8(bytes, preferArabicEncoding = isArabic)
                    ?: return@runCatching null

                val safeHash = track.url.hashCode().toUInt()
                val outFile = File(cacheDir, "sub_${safeHash}.${decoded.extension}")
                outFile.writeText(decoded.text, Charsets.UTF_8)

                val normalizedLang = when {
                    isArabic -> "ar"
                    isEnglishLanguageCode(track.lang) -> "en"
                    else -> track.lang.ifBlank { "und" }
                }

                CachedSubtitleTrack(
                    id = track.id,
                    fileUri = Uri.fromFile(outFile),
                    lang = normalizedLang,
                    label = track.label,
                    mimeType = decoded.mimeType,
                    isArabic = isArabic
                )
            }
        }.getOrNull()
    }

    private fun cleanupOldCacheFiles(cacheDir: File) {
        val cutoffMs = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        runCatching {
            cacheDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoffMs) {
                    file.delete()
                }
            }
        }
    }
}
