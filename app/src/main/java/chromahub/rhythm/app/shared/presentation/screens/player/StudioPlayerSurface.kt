/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.shared.presentation.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import chromahub.rhythm.app.R
import chromahub.rhythm.app.shared.data.model.Song
import chromahub.rhythm.app.shared.presentation.components.icons.Icon
import chromahub.rhythm.app.shared.presentation.components.icons.MaterialSymbolIcon
import chromahub.rhythm.app.shared.presentation.components.player.formatDuration
import coil.compose.AsyncImage
import chromahub.rhythm.app.shared.presentation.components.common.StyledProgressBar
import chromahub.rhythm.app.shared.presentation.components.common.ProgressStyle
import chromahub.rhythm.app.shared.presentation.components.common.ThumbStyle
import kotlin.math.abs

/** Presentation only: transport, seeking, queue and sheets retain their existing owners. */
@Composable
internal fun StudioPlayerSurface(
    song: Song?, isPlaying: Boolean, progress: () -> Float, isLoading: Boolean,
    isFavorite: Boolean, shuffled: Boolean, repeatMode: Int,
    onPlayPause: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit,
    onSeek: (Float) -> Unit, onBack: () -> Unit, onFavorite: () -> Unit,
    onShuffle: () -> Unit, onRepeat: () -> Unit, onLyrics: () -> Unit,
    onQueue: () -> Unit, onEqualizer: () -> Unit, onMore: () -> Unit,
    onArtist: () -> Unit, onOutput: () -> Unit, swipeEnabled: Boolean,
    artworkRadius: Int, queuePosition: Int, queueTotal: Int,
    canvas: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    var seek by remember(song?.id) { mutableStateOf<Float?>(null) }
    val position = (seek ?: progress()).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val artSize = minOf(maxWidth - 72.dp, maxHeight * .39f, 400.dp).coerceAtLeast(120.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                var horizontalDrag by remember { mutableFloatStateOf(0f) }
                var verticalDrag by remember { mutableFloatStateOf(0f) }
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    StudioIcon("keyboard_arrow_down", stringResource(R.string.cd_back), onBack)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.studio_now_playing), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("$queuePosition / $queueTotal", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                    StudioIcon("more_vert", stringResource(R.string.studio_more_controls), onMore)
                }
                Spacer(Modifier.height(20.dp))
                Box(Modifier.size(artSize).testTag("studio-artwork").clip(RoundedCornerShape(artworkRadius.dp))
                    .background(colors.surfaceContainer)
                    .pointerInput(song?.id, swipeEnabled) {
                        if (swipeEnabled) detectDragGestures(
                            onDragStart = { horizontalDrag = 0f; verticalDrag = 0f },
                            onDragCancel = { horizontalDrag = 0f; verticalDrag = 0f },
                            onDragEnd = {
                                val threshold = 72.dp.toPx()
                                if (abs(horizontalDrag) > abs(verticalDrag) && abs(horizontalDrag) > threshold) {
                                    if (horizontalDrag < 0) onNext() else onPrevious()
                                } else if (verticalDrag > threshold) onBack()
                                horizontalDrag = 0f; verticalDrag = 0f
                            }
                        ) { change, amount -> change.consume(); horizontalDrag += amount.x; verticalDrag += amount.y }
                    }.clickable(onClick = onLyrics), contentAlignment = Alignment.Center) {
                    if (canvas != null) canvas() else AsyncImage(song?.artworkUri, null,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(song?.title ?: stringResource(R.string.common_unknown), fontSize = 26.sp,
                            lineHeight = 39.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(song?.artist, song?.album).filter { it.isNotBlank() }.joinToString(" · "),
                            modifier = Modifier.clickable(onClick = onArtist), fontSize = 14.sp,
                            color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    StudioIcon(if (isFavorite) "favorite" else "favorite_border",
                        stringResource(R.string.studio_favorite), onFavorite, isFavorite)
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                    StyledProgressBar(progress = position, style = ProgressStyle.THIN,
                        modifier = Modifier.fillMaxWidth().height(48.dp), height = 2.dp,
                        progressColor = colors.primary, trackColor = colors.outlineVariant,
                        showThumb = true, thumbStyle = ThumbStyle.CIRCLE, thumbSize = 10.dp,
                        enabled = !isLoading && (song?.duration ?: 0) > 0,
                        onSeek = { seek = it }, onSeekFinished = { seek?.let(onSeek); seek = null })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(((song?.duration ?: 0) * position).toLong()), fontSize = 11.sp, color = colors.onSurfaceVariant)
                    Text(formatDuration(song?.duration ?: 0), fontSize = 11.sp, color = colors.onSurfaceVariant)
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    StudioIcon("shuffle", stringResource(R.string.studio_shuffle), onShuffle, shuffled)
                    StudioIcon("skip_previous", stringResource(R.string.studio_previous), onPrevious)
                    FilledIconButton(onPlayPause, Modifier.size(64.dp), shape = CircleShape) {
                        if (isLoading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp,
                            color = colors.onPrimary)
                        else Icon(MaterialSymbolIcon(if (isPlaying) "pause" else "play_arrow", filled = true),
                            stringResource(R.string.studio_play_pause), Modifier.size(28.dp))
                    }
                    StudioIcon("skip_next", stringResource(R.string.studio_next), onNext)
                    StudioIcon(if (repeatMode == 2) "repeat_one" else "repeat",
                        stringResource(R.string.studio_repeat), onRepeat, repeatMode != 0)
                }
                Spacer(Modifier.height(16.dp))
                Text(listOfNotNull(song?.codec?.takeIf { it.isNotBlank() }, song?.sampleRate?.takeIf { it > 0 }?.let { "${it / 1000f} kHz" }).joinToString(" · "),
                    fontSize = 11.sp, color = colors.onSurfaceVariant, modifier = Modifier.clickable(onClick = onOutput))
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StudioFooter("lyrics", stringResource(R.string.studio_lyrics), onLyrics)
                    StudioFooter("queue_music", stringResource(R.string.studio_queue), onQueue)
                    StudioFooter("equalizer", stringResource(R.string.studio_equalizer), onEqualizer)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable private fun StudioIcon(symbol: String, description: String, action: () -> Unit, selected: Boolean = false) {
    IconButton(action, Modifier.size(48.dp)) {
        Icon(MaterialSymbolIcon(symbol), description, Modifier.size(24.dp),
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable private fun RowScope.StudioFooter(symbol: String, label: String, action: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = action).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(MaterialSymbolIcon(symbol), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
