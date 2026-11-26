/*
 * SPDX-FileCopyrightText: 2024-2026 Anjishnu Nandi <https://github.com/cromaguy>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package chromahub.rhythm.app.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import chromahub.rhythm.app.R
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import chromahub.rhythm.app.shared.presentation.components.common.AutoScrollingTextOnDemand
import chromahub.rhythm.app.shared.presentation.components.common.WaveSlider
import chromahub.rhythm.app.shared.presentation.components.common.M3CircularLoader
import chromahub.rhythm.app.ui.theme.RhythmTheme
import chromahub.rhythm.app.util.MediaUtils
import chromahub.rhythm.app.features.local.presentation.viewmodel.MusicViewModel
import chromahub.rhythm.app.shared.presentation.viewmodel.ThemeViewModel
import chromahub.rhythm.app.activities.MainActivity
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import androidx.compose.ui.res.stringResource
import java.util.Locale

/**
 * Compact bottom sheet activity for playing external audio files.
 * Provides a minimal, focused UI without jumping to the main app.
 */
class ExternalPlaybackActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(chromahub.rhythm.app.util.RhythmLocale.wrap(base))
    }

    private val TAG = "ExternalPlaybackActivity"
    private val musicViewModel: MusicViewModel by viewModels()
    private val themeViewModel: ThemeViewModel by viewModels()
    private var playbackRequestJob: Job? = null
    private var lastHandledUri: String? = null
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        // Connect eagerly and handle the incoming intent immediately for snappier startup.
        lifecycleScope.launch {
            musicViewModel.connectToMediaService()
            handleIntent(intent)
        }
        
        setContent {
            val useSystemTheme by themeViewModel.useSystemTheme.collectAsState()
            val darkMode by themeViewModel.darkMode.collectAsState()
            val useDynamicColors by themeViewModel.useDynamicColors.collectAsState()
            
            val appearance = remember { chromahub.rhythm.app.shared.data.model.AppSettings.getInstance(this) }
            val amoled by appearance.amoledTheme.collectAsState()
            val palette by appearance.customColorScheme.collectAsState()
            val font by appearance.customFont.collectAsState()
            val fontSource by appearance.fontSource.collectAsState()
            val fontPath by appearance.customFontPath.collectAsState()
            val colorSource by appearance.colorSource.collectAsState()
            val albumColors by appearance.extractedAlbumColors.collectAsState()
            val expressive by appearance.expressiveColors.collectAsState()
            val intensity by appearance.themeIntensity.collectAsState()
            RhythmTheme(
                darkTheme = if (useSystemTheme) isSystemInDarkTheme() else darkMode,
                dynamicColor = useDynamicColors, amoledTheme = amoled,
                customColorScheme = palette, customFont = font, fontSource = fontSource,
                customFontPath = fontPath, colorSource = colorSource,
                extractedAlbumColorsJson = albumColors, expressiveColors = expressive,
                themeIntensity = intensity
            ) {
                ExternalPlaybackBottomSheet(
                    musicViewModel = musicViewModel,
                    onDismiss = { finish() },
                    onOpenFullPlayer = {
                        val intent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                            putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
                        }
                        startActivity(intent)
                        finish()
                    }
                )
            }
        }
    }
    
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        musicViewModel.connectToMediaService()
        handleIntent(intent)
    }

    override fun onDestroy() {
        playbackRequestJob?.cancel()
        super.onDestroy()
    }

    private fun handleIntent(intent: Intent) {
        Log.d(TAG, "handleIntent called, action=${intent.action}")
        if (intent.action != Intent.ACTION_VIEW) {
            Log.w(TAG, "Unsupported intent action for external playback: ${intent.action}")
            return
        }

        val uri = intent.data ?: run {
            Log.e(TAG, "Intent data is null")
            Toast.makeText(this, R.string.externalplaybackactivity_unable_to_open_audio, Toast.LENGTH_SHORT).show()
            return
        }

        if (!isValidAudioUri(uri)) {
            Log.w(TAG, "Rejected non-audio or unreadable URI: $uri")
            Toast.makeText(this, R.string.externalplaybackactivity_unsupported_or_unreadable_audio, Toast.LENGTH_SHORT).show()
            return
        }

        val uriKey = uri.toString()
        if (playbackRequestJob?.isActive == true && lastHandledUri == uriKey) {
            Log.d(TAG, "Duplicate playback request ignored for URI: $uri")
            return
        }

        lastHandledUri = uriKey
        playbackRequestJob?.cancel()
        playbackRequestJob = lifecycleScope.launch {
            musicViewModel.connectToMediaService()
            playExternalFile(uri)
        }
    }

    private fun isValidAudioUri(uri: Uri): Boolean {
        return try {
            val mimeType = MediaUtils.getMimeType(applicationContext, uri)
            mimeType?.startsWith("audio/") == true ||
                mimeType?.contains("matroska", ignoreCase = true) == true ||
                uri.toString().let { uriStr ->
                    uriStr.endsWith(".mp3", ignoreCase = true) ||
                        uriStr.endsWith(".m4a", ignoreCase = true) ||
                        uriStr.endsWith(".mp4", ignoreCase = true) ||
                        uriStr.endsWith(".alac", ignoreCase = true) ||
                        uriStr.endsWith(".wav", ignoreCase = true) ||
                        uriStr.endsWith(".ogg", ignoreCase = true) ||
                        uriStr.endsWith(".flac", ignoreCase = true) ||
                        uriStr.endsWith(".aac", ignoreCase = true) ||
                        uriStr.endsWith(".opus", ignoreCase = true) ||
                        uriStr.endsWith(".opa", ignoreCase = true) ||
                        uriStr.endsWith(".wma", ignoreCase = true) ||
                        uriStr.endsWith(".mkv", ignoreCase = true) ||
                        uriStr.endsWith(".mka", ignoreCase = true) ||
                        uriStr.endsWith(".ac3", ignoreCase = true) ||
                        uriStr.endsWith(".eac", ignoreCase = true) ||
                        uriStr.endsWith(".eac3", ignoreCase = true) ||
                        uriStr.endsWith(".ac4", ignoreCase = true) ||
                        uriStr.endsWith(".mhm", ignoreCase = true) ||
                        uriStr.endsWith(".mhm1", ignoreCase = true) ||
                        uriStr.endsWith(".oga", ignoreCase = true) ||
                        uriStr.endsWith(".mid", ignoreCase = true) ||
                        uriStr.endsWith(".midi", ignoreCase = true) ||
                        uriStr.endsWith(".adts", ignoreCase = true) ||
                        uriStr.endsWith(".m4b", ignoreCase = true) ||
                        uriStr.endsWith(".ape", ignoreCase = true) ||
                        uriStr.endsWith(".wv", ignoreCase = true) ||
                        uriStr.endsWith(".tta", ignoreCase = true) ||
                        uriStr.endsWith(".tak", ignoreCase = true) ||
                        uriStr.endsWith(".aiff", ignoreCase = true) ||
                        uriStr.endsWith(".aif", ignoreCase = true) ||
                        uriStr.endsWith(".dsf", ignoreCase = true) ||
                        uriStr.endsWith(".dff", ignoreCase = true) ||
                        uriStr.endsWith(".dsd", ignoreCase = true) ||
                        uriStr.endsWith(".dts", ignoreCase = true) ||
                        uriStr.endsWith(".dtshd", ignoreCase = true) ||
                        uriStr.endsWith(".dtsx", ignoreCase = true) ||
                        uriStr.endsWith(".truehd", ignoreCase = true) ||
                        uriStr.endsWith(".thd", ignoreCase = true) ||
                        uriStr.endsWith(".mlp", ignoreCase = true)
                }
        } catch (e: Exception) {
            Log.e(TAG, "Error validating external URI: $uri", e)
            false
        }
    }

    private suspend fun playExternalFile(uri: Uri) = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "playExternalFile: Starting, URI=$uri")

            // Check if file exists in MediaStore
            val existingSong = MediaUtils.findSongInMediaStore(this@ExternalPlaybackActivity, uri)

            val targetSong = if (existingSong != null) {
                Log.d(TAG, "Found existing song in MediaStore: ${existingSong.title}")
                existingSong
            } else {
                Log.d(TAG, "Extracting metadata from external file")
                MediaUtils.extractMetadataFromUri(this@ExternalPlaybackActivity, uri)
            }

            Log.d(TAG, "Resolved external song: title=${targetSong.title}, artist=${targetSong.artist}, uri=${targetSong.uri}")

            withContext(Dispatchers.Main) {
                Log.d(TAG, "Calling playExternalAudioFile")
                musicViewModel.playExternalAudioFile(targetSong)

                // Small delay to let playback start, then check state
                delay(500)
                Log.d(TAG, "After playback start - isPlaying=${musicViewModel.isPlaying.value}, currentSong=${musicViewModel.currentSong.value?.title}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error playing external file", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(this@ExternalPlaybackActivity, R.string.externalplaybackactivity_failed_to_play_audio, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExternalPlaybackBottomSheet(
    musicViewModel: MusicViewModel,
    onDismiss: () -> Unit,
    onOpenFullPlayer: () -> Unit
) {
    val currentSong by musicViewModel.currentSong.collectAsState()
    val isPlaying by musicViewModel.isPlaying.collectAsState()
    val isBuffering by musicViewModel.isBuffering.collectAsState()
    val isSeeking by musicViewModel.isSeeking.collectAsState()
    val progress by musicViewModel.progress.collectAsState()

    // Animation states
    var showContent by remember { mutableStateOf(false) }
    var awaitingSong by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        delay(100)
        showContent = true
    }

    LaunchedEffect(progress, isScrubbing) {
        if (!isScrubbing) {
            scrubProgress = progress.coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(currentSong, isBuffering, isSeeking) {
        if (currentSong != null) {
            awaitingSong = false
            return@LaunchedEffect
        }

        if (!awaitingSong && !isBuffering && !isSeeking) {
            // Avoid dismissing on transient nulls during controller/service churn.
            delay(1200)
            if (currentSong == null && !isBuffering && !isSeeking) {
                onDismiss()
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val shownProgress = (if (isScrubbing) scrubProgress else progress).takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: 0f
    Surface(
        modifier = Modifier.fillMaxWidth().systemBarsPadding(),
        shape = RoundedCornerShape(28.dp), color = colors.surfaceContainer,
        tonalElevation = 0.dp, shadowElevation = 0.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cd_rhythm_splash),modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.SemiBold)
                IconButton(onDismiss,Modifier.size(48.dp)) {
                    chromahub.rhythm.app.shared.presentation.components.icons.Icon(
                        chromahub.rhythm.app.shared.presentation.components.icons.MaterialSymbolIcon("close"),
                        stringResource(R.string.cd_back),Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                currentSong?.artworkUri?.let { artwork ->
                    AsyncImage(artwork,null,Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(currentSong?.title ?: stringResource(R.string.common_unknown),style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,overflow = TextOverflow.Ellipsis,fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(currentSong?.artist.orEmpty(),style = MaterialTheme.typography.bodyMedium,color = colors.onSurfaceVariant,
                        maxLines = 1,overflow = TextOverflow.Ellipsis)
                    currentSong?.album?.takeIf { it.isNotBlank() }?.let { album ->
                        Text(album,style = MaterialTheme.typography.bodySmall,color = colors.onSurfaceVariant,
                            maxLines = 1,overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Box(Modifier.fillMaxWidth().height(48.dp),contentAlignment = Alignment.Center) {
                chromahub.rhythm.app.shared.presentation.components.common.StyledProgressBar(
                    progress = shownProgress,
                    style = chromahub.rhythm.app.shared.presentation.components.common.ProgressStyle.THIN,
                    modifier = Modifier.fillMaxWidth().height(48.dp),height = 2.dp,progressColor = colors.primary,
                    trackColor = colors.outlineVariant,showThumb = true,thumbSize = 10.dp,
                    thumbStyle = chromahub.rhythm.app.shared.presentation.components.common.ThumbStyle.CIRCLE,
                    enabled = (currentSong?.duration ?: 0) > 0 && !isBuffering && !isSeeking,
                    onSeek = { isScrubbing = true;scrubProgress = it },
                    onSeekFinished = {
                        if (isScrubbing) musicViewModel.seekTo(scrubProgress)
                        isScrubbing = false
                    })
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(((currentSong?.duration ?: 0L)*shownProgress).toLong()),
                    style = MaterialTheme.typography.labelSmall,color = colors.onSurfaceVariant)
                Text(formatTime(currentSong?.duration ?: 0L),style = MaterialTheme.typography.labelSmall,color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(20.dp))
            FilledIconButton(onClick = { musicViewModel.togglePlayPause() },modifier = Modifier.size(64.dp),shape = CircleShape) {
                if (isBuffering || isSeeking) CircularProgressIndicator(Modifier.size(24.dp),color = colors.onPrimary,strokeWidth = 2.dp)
                else Icon(painterResource(if(isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow),
                    stringResource(R.string.studio_play_pause),Modifier.size(28.dp))
            }
            Spacer(Modifier.height(24.dp))
            Button(onOpenFullPlayer,modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.externalplaybackactivity_open_rhythm))
            }
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val totalSeconds = milliseconds / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
}
