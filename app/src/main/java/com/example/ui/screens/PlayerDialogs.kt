package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.TrackGroup
import com.example.data.addons.PlayableStream
import com.example.data.addons.StreamQualityTierOption
import com.example.ui.i18n.LocalStrings

data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int,
    val bitrate: Int,
    val trackGroup: TrackGroup,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class MediaTrackOption(
    val id: String,
    val label: String,
    val trackGroup: TrackGroup,
    val trackIndex: Int,
    val isSelected: Boolean
)

@Composable
fun QualityPickerDialog(
    options: List<VideoQualityOption>,
    streamTierOptions: List<StreamQualityTierOption> = emptyList(),
    activeStreamId: String = "",
    activeStreamQualityScore: Int = 0,
    isAuto: Boolean,
    onSelectAuto: () -> Unit,
    onSelectOption: (VideoQualityOption) -> Unit,
    onSelectStreamTier: (PlayableStream) -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val showAdaptiveSection = options.size > 1 || streamTierOptions.size <= 1
    val showStreamTiersSection = streamTierOptions.size > 1 || (options.isEmpty() && streamTierOptions.isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.qualityLabel) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.heightIn(max = 320.dp)
            ) {
                item(key = "auto") {
                    TrackOptionRow(
                        label = strings.autoHighestQuality,
                        selected = isAuto && options.size > 1,
                        onClick = onSelectAuto
                    )
                }

                if (showAdaptiveSection && options.isNotEmpty()) {
                    if (showStreamTiersSection) {
                        item(key = "header_adaptive") {
                            Text(
                                text = strings.adaptiveQualitySectionTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                    }
                    items(options, key = { it.id }) { option ->
                        TrackOptionRow(
                            label = option.label,
                            selected = !isAuto && option.isSelected,
                            onClick = { onSelectOption(option) }
                        )
                    }
                }

                if (showStreamTiersSection) {
                    item(key = "header_stream_tiers") {
                        Text(
                            text = strings.streamQualitySectionTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(streamTierOptions, key = { "tier_${it.qualityScore}" }) { tier ->
                        val isCurrentTier = tier.bestStream.id == activeStreamId ||
                            (activeStreamQualityScore >= 720 && tier.qualityScore == activeStreamQualityScore)
                        TrackOptionRow(
                            label = tier.label,
                            subtitle = "${tier.bestStream.addonName} • ${tier.bestStream.title}",
                            selected = isCurrentTier,
                            onClick = { onSelectStreamTier(tier.bestStream) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun SubtitlePickerDialog(
    options: List<MediaTrackOption>,
    isOff: Boolean,
    onSelectOff: () -> Unit,
    onSelectOption: (MediaTrackOption) -> Unit,
    onPickLocalSubtitle: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.subtitlesLabel) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.heightIn(max = 240.dp)
                ) {
                    item(key = "sub_off") {
                        TrackOptionRow(
                            label = strings.subtitlesOff,
                            selected = isOff,
                            onClick = onSelectOff
                        )
                    }
                    items(options, key = { it.id }) { option ->
                        TrackOptionRow(
                            label = option.label,
                            selected = !isOff && option.isSelected,
                            onClick = { onSelectOption(option) }
                        )
                    }
                    if (options.isEmpty()) {
                        item(key = "sub_empty_hint") {
                            Text(
                                text = strings.noSubtitlesFoundHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onPickLocalSubtitle,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.externalSubtitleOption)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun AudioTrackPickerDialog(
    options: List<MediaTrackOption>,
    onSelectOption: (MediaTrackOption) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.audioLabel) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.heightIn(max = 260.dp)
            ) {
                items(options, key = { it.id }) { option ->
                    TrackOptionRow(
                        label = option.label,
                        selected = option.isSelected,
                        onClick = { onSelectOption(option) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun SpeedPickerDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.speedLabel) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.heightIn(max = 280.dp)
            ) {
                items(speeds, key = { it }) { speed ->
                    val label = if (speed == 1.0f) "1.0x (Normal)" else "${speed}x"
                    TrackOptionRow(
                        label = label,
                        selected = kotlin.math.abs(currentSpeed - speed) < 0.01f,
                        onClick = { onSelectSpeed(speed) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun StreamSourcePickerDialog(
    streams: List<PlayableStream>,
    activeStreamId: String,
    onSelectStream: (PlayableStream) -> Unit,
    onOpenAllSources: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.switchStreamTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.heightIn(max = 260.dp)
                ) {
                    items(streams, key = { it.id }) { stream ->
                        val qualityBadge = when {
                            stream.qualityScore >= 2160 -> "4K • "
                            stream.qualityScore >= 720 -> "${stream.qualityScore}p • "
                            else -> ""
                        }
                        TrackOptionRow(
                            label = "$qualityBadge${stream.addonName} — ${stream.title}",
                            subtitle = stream.description,
                            selected = stream.id == activeStreamId,
                            onClick = { onSelectStream(stream) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenAllSources,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.showAllSources)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
private fun TrackOptionRow(
    label: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
