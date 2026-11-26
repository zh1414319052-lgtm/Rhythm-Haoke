/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import chromahub.rhythm.app.features.local.presentation.navigation.LocalNavigation
import chromahub.rhythm.app.features.local.presentation.screens.LibraryScreen
import chromahub.rhythm.app.features.local.presentation.viewmodel.MusicViewModel
import chromahub.rhythm.app.shared.data.model.*
import chromahub.rhythm.app.shared.presentation.components.common.ExpressiveNavigationBar
import chromahub.rhythm.app.shared.presentation.components.common.ExpressiveNavigationBarItem
import chromahub.rhythm.app.shared.presentation.components.icons.Icon
import chromahub.rhythm.app.shared.presentation.components.icons.RhythmIcons
import chromahub.rhythm.app.shared.presentation.components.lyrics.FullScreenLyricsView
import chromahub.rhythm.app.shared.presentation.components.player.MiniPlayer
import chromahub.rhythm.app.shared.presentation.screens.player.MaterialPlayerScreen
import chromahub.rhythm.app.shared.presentation.screens.settings.*
import chromahub.rhythm.app.shared.presentation.viewmodel.ThemeViewModel
import chromahub.rhythm.app.ui.theme.RhythmTheme
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Actual app composables with isolated synthetic inputs; never scans the device media library. */
@RunWith(AndroidJUnit4::class)
class StudioNativeUiTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val page = mutableStateOf("library")
    private val dark = mutableStateOf(true)
    private val playing = mutableStateOf(true)
    private lateinit var settings: AppSettings
    private lateinit var music: MusicViewModel
    private lateinit var theme: ThemeViewModel
    private lateinit var songs: List<Song>
    private lateinit var albums: List<Album>
    private lateinit var artists: List<Artist>
    private lateinit var playlists: List<Playlist>
    private var selected = mutableIntStateOf(0)
    private val lyrics = LyricsData(
        plainLyrics = null,
        syncedLyrics = "[00:10.00]雨停在街角的屋檐\n[00:24.00]风轻轻翻过这一页\n[01:26.00]我们沿着微光往前\n[02:10.00]把匆忙留给昨天\n[02:45.00]让晚风慢一点",
        source = "Synthetic QA"
    )

    @Before fun prepare() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        settings = AppSettings.getInstance(context)
        settings.setOfflineMode(true)
        settings.setUseSystemTheme(false)
        settings.setDarkMode(true)
        val directory = File(context.filesDir,"studio-synthetic-fixtures").apply { mkdirs() }
        val art = listOf("moon-forest", "forest", "sunset").map { name ->
            File(directory,"$name.jpg").also { file ->
                instrumentation.context.assets.open("studio/$name.jpg").use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
            }
        }
        val audio=File(directory,"synthetic.mp3")
        instrumentation.context.assets.open("haoke/light.mp3").use { input ->
            audio.outputStream().use { input.copyTo(it) }
        }
        val names=listOf("雨后散步","傍晚六点","返程列车","短暂的停留","慢慢走")
        val durations=listOf(222000L,248000L,236000L,167000L,261000L)
        songs=names.mapIndexed { i,name ->
            val group=if(i<2) 0 else if(i<4) 1 else 2
            Song(id="studio-$i",title=name,artist=listOf("林间来信","北岸","微光计划")[group],
                album=listOf("夜行记","北岸来信","慢慢走")[group],albumId="studio-album-$group",
                duration=durations[i],uri=Uri.fromFile(audio),artworkUri=Uri.fromFile(art[group]),
                trackNumber=i+1,year=2026,dateAdded=1795470000000L-i*1000L,
                dateModified=1795470000000L-i*1000L,codec="FLAC",sampleRate=44100,bitrate=800000)
        }
        albums=songs.groupBy{it.albumId}.map { (id,tracks) ->
            Album(id,tracks.first().album,tracks.first().artist,tracks.first().artworkUri,
                2026,tracks,tracks.size,1795470000000L)
        }
        artists=songs.groupBy{it.artist}.map { (name,tracks) ->
            val related=albums.filter{it.artist==name}
            Artist("artist-$name",name,tracks.first().artworkUri,related,tracks,related.size,tracks.size)
        }
        playlists=listOf(Playlist("studio-walk","晚间散步",songs),
            Playlist("studio-trip","旅途",songs.take(3)),Playlist("studio-liked","我喜欢的音乐",songs.take(2)))
        ui.runOnUiThread {
            ui.activity.enableEdgeToEdge()
            val provider=ViewModelProvider(ui.activity,
                ViewModelProvider.AndroidViewModelFactory.getInstance(ui.activity.application))
            music=provider[MusicViewModel::class.java]
            theme=provider[ThemeViewModel::class.java]
        }
    }

    @Composable private fun Fixture() {
        val nav=rememberNavController()
        RhythmTheme(darkTheme=dark.value,customFont="Noto Sans SC") {
            Surface(Modifier.fillMaxSize()) {
                when(page.value) {
                    "catalog-about" -> AboutScreen(onBackClick={page.value="settings"})
                    "catalog-apimanagement" -> ApiManagementSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-artistseparators" -> ArtistSeparatorsSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-backuprestore" -> BackupRestoreSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-cachemanagement" -> CacheManagementSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-crashloghistory" -> CrashLogHistorySettingsScreen(onBackClick={page.value="settings"},appSettings=settings)
                    "catalog-crossfade" -> CrossfadeSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-decoderextensions" -> DecoderExtensionsSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-defaultplaylists" -> DefaultPlaylistsSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-experimentalfeatures" -> ExperimentalFeaturesScreen(onBackClick={page.value="settings"})
                    "catalog-expressiveshapes" -> ExpressiveShapesSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-externalcapabilities" -> ExternalCapabilitiesSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-festive" -> FestiveSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-gestures" -> GesturesSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-homescreencustomization" -> HomeScreenCustomizationSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-library" -> LibrarySettingsScreen(onBackClick={page.value="settings"})
                    "catalog-lyrics" -> LyricsSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-mediascan" -> MediaScanSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-miniplayercustomization" -> MiniPlayerCustomizationSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-nativecapabilities" -> NativeCapabilitiesSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-notifications" -> NotificationsSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-performance" -> PerformanceSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-playback" -> PlaybackSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-playercustomization" -> PlayerCustomizationSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-playlists" -> PlaylistsSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-queue" -> QueueSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-replaygain" -> ReplayGainSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-rhythmguard" -> RhythmGuardSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-themecustomization" -> ThemeCustomizationSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-updates" -> UpdatesSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-widget" -> WidgetSettingsScreen(onBackClick={page.value="settings"})
                    "catalog-go" -> chromahub.rhythm.app.features.streaming.presentation.screens.GoSettingsScreen(onBackClick={page.value="settings"})
                    "player" -> MaterialPlayerScreen(
                        song=songs[selected.intValue],isPlaying=playing.value,
                        progress={86000f/songs[selected.intValue].duration.toFloat()},location=null,
                        onPlayPause={playing.value=!playing.value},onSkipNext={selected.intValue=(selected.intValue+1)%songs.size},
                        onSkipPrevious={selected.intValue=(selected.intValue+songs.size-1)%songs.size},onSeek={},
                        onBack={page.value="library"},onLocationClick={},onQueueClick={},
                        appSettings=settings,musicViewModel=music,navController=nav,queue=songs,
                        queuePosition=selected.intValue+1,queueTotal=songs.size,
                        lyrics=lyrics,onOpenFullScreenLyrics={page.value="lyrics"})
                    "lyrics" -> FullScreenLyricsView(
                        song=songs[0],isPlaying=playing.value,currentTimeMs=86000,lyrics=lyrics,isLoadingLyrics=false,
                        onPlayPause={playing.value=!playing.value},onSkipNext={},onSkipPrevious={},onSeek={},
                        onLyricsSeek={},onRetryLyrics={},onClose={page.value="player"},
                        onShowLyricsEditor={},onNavigateToLyricsSettings={page.value="lyrics-settings"})
                    "theme" -> ThemeCustomizationSettingsScreen(onBackClick={page.value="settings"})
                    "playback" -> PlaybackSettingsScreen(onBackClick={page.value="settings"})
                    "crossfade" -> CrossfadeSettingsScreen(onBackClick={page.value="settings"})
                    "replaygain" -> ReplayGainSettingsScreen(onBackClick={page.value="settings"})
                    "widgets" -> WidgetSettingsScreen(onBackClick={page.value="settings"})
                    "lyrics-settings" -> LyricsSettingsScreen(onBackClick={page.value="settings"})
                    else -> Scaffold(bottomBar={
                        Column {
                            if(page.value=="library") MiniPlayer(song=songs[0],isPlaying=playing.value,
                                progress={86f/222f},onPlayPause={playing.value=!playing.value},
                                onPlayerClick={page.value="player"},onSkipNext={})
                            ExpressiveNavigationBar {
                                listOf("首页","音乐库","设置").forEachIndexed { i,label ->
                                    ExpressiveNavigationBarItem(selected=(i==1&&page.value=="library")||(i==2&&page.value=="settings"),
                                        onClick={page.value=if(i==2)"settings" else "library"},
                                        icon={Icon(imageVector=if(i==2)RhythmIcons.Settings else RhythmIcons.MusicNote,contentDescription=null)},
                                        label={Text(label)})
                                }
                            }
                        }
                    }) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding)) {
                            if(page.value=="settings") SettingsScreen(onBackClick={page.value="library"},onNavigateTo={page.value="theme"})
                            else LibraryScreen(songs,albums,playlists,artists,songs[0],playing.value,
                                onSongClick={selected.intValue=songs.indexOf(it);page.value="player"},
                                onPlayPause={playing.value=!playing.value},onPlayerClick={page.value="player"},
                                onPlaylistClick={},onAddPlaylist={},onAlbumClick={},onArtistClick={},
                                onAddToQueue={},onRefreshClick={},musicViewModel=music,
                                onPlayQueueFromIndex={ queue,index -> selected.intValue=songs.indexOf(queue[index]);page.value="player" })
                        }
                    }
                }
            }
        }
    }
    private fun capture(name:String) {
        ui.waitForIdle()
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        val frame=java.util.concurrent.CountDownLatch(1)
        ui.runOnUiThread {
            val decor=ui.activity.window.decorView
            val listener=object:android.view.ViewTreeObserver.OnDrawListener {
                override fun onDraw() { decor.post { frame.countDown();decor.viewTreeObserver.removeOnDrawListener(this) } }
            }
            decor.viewTreeObserver.addOnDrawListener(listener)
            decor.invalidate()
        }
        assertTrue("No completed native frame for $name",frame.await(3,java.util.concurrent.TimeUnit.SECONDS))
        val bitmap=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        assertNotNull("No Android screenshot",bitmap)
        val directory=File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"studio-ui").apply{mkdirs()}
        File(directory,"$name.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        bitmap.recycle()
    }
    @Test fun actualPagesRenderWithSyntheticDataInBothThemes() {
        ui.setContent { Fixture() }
        for(mode in listOf(true,false)) {
            for(target in listOf("library","player","lyrics","settings","theme","playback","crossfade","replaygain","widgets")) {
                ui.runOnIdle { dark.value=mode;page.value=target }
                capture("$target-${if(mode)"dark" else "light"}")
            }
        }
    }
    @Test fun settingsCatalogInitialStatesRenderInBothThemes() {
        ui.setContent { Fixture() }
        val targets=listOf("catalog-about","catalog-apimanagement","catalog-artistseparators","catalog-backuprestore","catalog-cachemanagement","catalog-crashloghistory","catalog-crossfade","catalog-decoderextensions","catalog-defaultplaylists","catalog-experimentalfeatures","catalog-expressiveshapes","catalog-externalcapabilities","catalog-festive","catalog-gestures","catalog-homescreencustomization","catalog-library","catalog-lyrics","catalog-mediascan","catalog-miniplayercustomization","catalog-nativecapabilities","catalog-notifications","catalog-performance","catalog-playback","catalog-playercustomization","catalog-playlists","catalog-queue","catalog-replaygain","catalog-rhythmguard","catalog-themecustomization","catalog-updates","catalog-widget","catalog-go")
        for(mode in listOf(true,false)) {
            ui.runOnIdle { dark.value=mode;settings.setDarkMode(mode) }
            for(target in targets) {
                ui.runOnIdle { page.value=target }
                capture("$target-${if(mode)"dark" else "light"}")
            }
        }
    }

    @Test fun actualLibraryCallbacksOpenThePlayerAndRemainResponsive() {
        ui.setContent { Fixture() }
        ui.onAllNodesWithText("返程列车").onFirst().performTouchInput { click(center) }
        ui.waitForIdle()
        assertEquals("player",page.value)
        assertEquals(2,selected.intValue)
        capture("player-after-library-tap")
    }
    @Test fun playerTransportQueueDismissAndGestureCancellation() {
        page.value="player"
        ui.setContent { Fixture() }
        ui.onNodeWithContentDescription("播放或暂停").performClick()
        assertFalse(playing.value)
        ui.onNodeWithContentDescription("下一首").performClick()
        assertEquals(1,selected.intValue)
        ui.onNodeWithContentDescription("上一首").performClick()
        assertEquals(0,selected.intValue)
        ui.onNodeWithText("播放队列").performClick()
        ui.onAllNodesWithText("返程列车").onFirst().assertExists()
        capture("queue-open")
        Espresso.pressBack()
        ui.waitForIdle()
        assertEquals("player",page.value)
        ui.onNodeWithTag("studio-artwork").performTouchInput {
            swipe(center,center+Offset(0f,60f),durationMillis=220)
        }
        assertEquals("player",page.value)
        ui.onNodeWithTag("studio-artwork").performTouchInput { swipeLeft(durationMillis=220) }
        assertEquals(1,selected.intValue)
        ui.onNodeWithText("歌词").performClick()
        assertEquals("lyrics",page.value)
        capture("lyrics-after-footer-tap")
    }

    @Test fun realNavigationSwitchAndBackWithoutMediaPermission() {
        ui.setContent {
            RhythmTheme(darkTheme=true,customFont="Noto Sans SC") {
                LocalNavigation(viewModel=music,themeViewModel=theme,appSettings=settings)
            }
        }
        ui.onAllNodes(hasText("音乐库") and hasClickAction()).onFirst().performClick()
        ui.onAllNodes(hasText("设置") and hasClickAction()).onFirst().performClick()
        ui.waitForIdle()
        capture("real-settings-navigation")
        Espresso.pressBack()
        ui.waitForIdle()
        ui.onAllNodes(hasText("音乐库") and hasClickAction()).onFirst().assertExists()
        capture("real-navigation-back")
    }
}
