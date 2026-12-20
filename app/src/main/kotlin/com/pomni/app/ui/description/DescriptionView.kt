package com.pomni.app.ui.description

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pomni.app.R
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.VoiceNoteStore

fun formatVoiceDuration(durationMs: Long?): String {
    val totalSeconds = ((durationMs ?: 0L).coerceAtLeast(0L) / 1000L).toInt()
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

@Composable
fun DescriptionContent(
    blocks: List<DescriptionBlock>,
    voiceNoteStore: VoiceNoteStore,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        blocks.forEach { block ->
            val weight = if (block.bold) FontWeight.Bold else FontWeight.Normal
            val decoration = if (block.strike) TextDecoration.LineThrough else null
            when (block) {
                is DescriptionBlock.Paragraph -> {
                    Text(
                        text = block.text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = weight,
                        textDecoration = decoration,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                is DescriptionBlock.ChecklistItem -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = block.checked,
                            onCheckedChange = null,
                        )
                        Text(
                            text = block.text,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = weight,
                            textDecoration = decoration,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                is DescriptionBlock.VoiceNote -> {
                    VoiceNotePlayer(
                        relativePath = block.relativePath,
                        durationMs = block.durationMs,
                        voiceNoteStore = voiceNoteStore,
                        title = block.title,
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceNotePlayer(
    relativePath: String?,
    durationMs: Long?,
    voiceNoteStore: VoiceNoteStore,
    modifier: Modifier = Modifier,
    title: String = "",
) {
    if (relativePath.isNullOrBlank()) return
    var isPlaying by remember(relativePath) { mutableStateOf(false) }
    var player by remember(relativePath) { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(relativePath) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }
    fun stop() {
        runCatching { player?.release() }
        player = null
        isPlaying = false
    }
    val togglePlayback = {
        if (isPlaying) {
            stop()
        } else {
            val file = voiceNoteStore.fromRelativePath(relativePath)
            if (file.exists()) {
                runCatching {
                    val mp = MediaPlayer()
                    mp.setDataSource(file.absolutePath)
                    mp.setOnCompletionListener { stop() }
                    mp.prepare()
                    mp.start()
                    player = mp
                    isPlaying = true
                }.onFailure { stop() }
            }
        }
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable(onClick = togglePlayback)
                .testTag("voice_play_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(
                    if (isPlaying) R.drawable.ic_stop else R.drawable.ic_play_arrow,
                ),
                contentDescription = stringResource(
                    if (isPlaying) R.string.description_voice_stop else R.string.description_voice_play_action,
                ),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = title.ifBlank { stringResource(R.string.description_voice_note) },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatVoiceDuration(durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
    }
}
