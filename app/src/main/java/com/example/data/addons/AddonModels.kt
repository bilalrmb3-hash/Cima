package com.example.data.addons

import android.net.Uri
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class InstalledAddon(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val manifestUrl: String,
    val baseUrl: String,
    val resources: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val enabled: Boolean = true
) {
    fun supportsResource(resource: String): Boolean =
        resources.any { it.equals(resource, ignoreCase = true) }

    fun supportsType(type: String): Boolean =
        types.isEmpty() || types.any { it.equals(type, ignoreCase = true) }
}

@JsonClass(generateAdapter = true)
data class InstalledAddonsEnvelope(
    val addons: List<InstalledAddon> = emptyList()
)

data class SubtitleTrackItem(
    val id: String,
    val url: String,
    val lang: String,
    val label: String,
    val format: String? = null
)

fun isArabicLanguageCode(lang: String?): Boolean {
    val clean = lang?.trim()?.lowercase().orEmpty()
    return clean == "ar" ||
        clean == "ara" ||
        clean == "arb" ||
        clean == "arabic" ||
        clean.startsWith("ar-") ||
        clean.startsWith("ar_")
}

fun isEnglishLanguageCode(lang: String?): Boolean {
    val clean = lang?.trim()?.lowercase().orEmpty()
    return clean == "en" ||
        clean == "eng" ||
        clean == "english" ||
        clean.startsWith("en-") ||
        clean.startsWith("en_")
}

enum class StreamSourceType {
    ADDON_HTTP,
    ADDON_EXTERNAL,
    DIRECT_URL,
    LOCAL_FILE
}

data class PlayableStream(
    val id: String,
    val addonName: String,
    val title: String,
    val description: String? = null,
    val url: String,
    val sourceType: StreamSourceType,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrackItem> = emptyList(),
    val qualityScore: Int = 0,
    val languageScore: Int = 0,
    val externalUrl: String? = null,
    val isTorrentOnly: Boolean = false
) {
    val isDirectlyPlayable: Boolean
        get() = sourceType == StreamSourceType.DIRECT_URL ||
            sourceType == StreamSourceType.LOCAL_FILE ||
            (sourceType == StreamSourceType.ADDON_HTTP && url.isNotBlank())
}

data class AddonStreamFetchResult(
    val streams: List<PlayableStream> = emptyList(),
    val subtitles: List<SubtitleTrackItem> = emptyList(),
    val failedAddons: List<String> = emptyList()
)

data class PlaybackTarget(
    val playbackKey: String,
    val mediaId: String,
    val mediaType: String,
    val streamId: String,
    val title: String,
    val subtitle: String? = null,
    val poster: String? = null,
    val nextEpisodeStreamId: String? = null,
    val nextEpisodePlaybackKey: String? = null,
    val nextEpisodeTitle: String? = null,
    val nextEpisodeSubtitle: String? = null
)

data class ActivePlaybackSession(
    val target: PlaybackTarget,
    val stream: PlayableStream,
    val availableStreams: List<PlayableStream> = emptyList(),
    val extraSubtitles: List<SubtitleTrackItem> = emptyList(),
    val localSubtitleUri: Uri? = null,
    val initialSeekOverrideMs: Long? = null
)

fun detectQualityScore(text: String): Int {
    val lower = text.lowercase()
    return when {
        Regex("""\b(2160p?|4k|uhd)\b""").containsMatchIn(lower) -> 2160
        Regex("""\b(1440p?|2k|qhd)\b""").containsMatchIn(lower) -> 1440
        Regex("""\b(1080p?|fhd|full\s*hd)\b""").containsMatchIn(lower) -> 1080
        Regex("""\b(720p?|hd)\b""").containsMatchIn(lower) &&
            !Regex("""\b(hdcam|hdts|hdr|hdrip)\b""").containsMatchIn(lower) -> 720
        Regex("""\b(480p?|sd)\b""").containsMatchIn(lower) -> 480
        Regex("""\b360p?\b""").containsMatchIn(lower) -> 360
        else -> 500
    }
}

fun formatQualityLabel(heightOrScore: Int): String = when {
    heightOrScore >= 2160 -> "4K • 2160p"
    heightOrScore >= 1440 -> "2K • 1440p"
    heightOrScore >= 1080 -> "1080p"
    heightOrScore >= 720 -> "720p"
    heightOrScore > 0 -> "${heightOrScore}p"
    else -> "SD"
}

fun formatQualityShortBadge(heightOrScore: Int): String = when {
    heightOrScore >= 2160 -> "4K"
    heightOrScore >= 1440 -> "2K"
    heightOrScore >= 1080 -> "1080p"
    heightOrScore >= 720 -> "720p"
    heightOrScore > 0 -> "${heightOrScore}p"
    else -> ""
}

fun selectPreferredPlayableStream(
    streams: List<PlayableStream>,
    maxHeight: Int?
): PlayableStream? {
    val playable = streams.filter { it.isDirectlyPlayable }
    if (playable.isEmpty()) return null
    if (maxHeight == null) return playable.firstOrNull()

    val nonRegionalPool = playable.filter { it.languageScore >= 0 }.ifEmpty { playable }
    val withinCap = nonRegionalPool
        .filter { it.qualityScore in 720..maxHeight }
        .sortedWith(
            compareByDescending<PlayableStream> { it.qualityScore }
                .thenByDescending { it.languageScore }
        )
    if (withinCap.isNotEmpty()) return withinCap.first()

    val above720 = nonRegionalPool
        .filter { it.qualityScore >= 720 }
        .sortedWith(
            compareBy<PlayableStream> { it.qualityScore }
                .thenByDescending { it.languageScore }
        )
    if (above720.isNotEmpty()) return above720.first()

    return playable.firstOrNull()
}

data class StreamQualityTierOption(
    val qualityScore: Int,
    val label: String,
    val bestStream: PlayableStream
)

fun extractStreamQualityTiers(streams: List<PlayableStream>): List<StreamQualityTierOption> {
    val playableHigh = streams.filter { it.isDirectlyPlayable && it.qualityScore >= 720 }
    if (playableHigh.isEmpty()) return emptyList()
    return playableHigh
        .groupBy { it.qualityScore }
        .toSortedMap(compareByDescending { it })
        .map { (score, group) ->
            val best = group.sortedWith(
                compareByDescending<PlayableStream> { it.languageScore }
                    .thenBy { it.addonName }
            ).first()
            StreamQualityTierOption(
                qualityScore = score,
                label = formatQualityLabel(score),
                bestStream = best
            )
        }
}


