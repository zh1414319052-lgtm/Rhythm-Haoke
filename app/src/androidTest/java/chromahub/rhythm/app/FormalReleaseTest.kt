/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.net.Uri
import android.os.SystemClock
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.fillMaxSize
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import chromahub.rhythm.app.ui.theme.RhythmTheme
import chromahub.rhythm.app.updates.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.time.Instant

/** Phased, signature-bound acceptance of the installed minified APK; synthetic data only. */
@RunWith(AndroidJUnit4::class)
class FormalReleaseTest {
    @get:Rule val ui=createEmptyComposeRule()
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrumentation.targetContext
    private val prefs get()=context.getSharedPreferences("rhythm_preferences",Context.MODE_PRIVATE)
    private val updatePrefs get()=context.getSharedPreferences("haoke_updates_v1.org.haoke.rhythm.stable.26677bbe6db01ba38b09146c261c2286b06108d7dc58f1aedadb7c02e76d8758",Context.MODE_PRIVATE)
    private fun shot(name: String) {
        ui.waitForIdle()
        saveImage(name, instrumentation.uiAutomation.takeScreenshot())
    }
    private fun saveImage(name: String, bitmap: android.graphics.Bitmap) {
        val file=File(context.getExternalFilesDir("formal-evidence"),"$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)) }
    }
    private fun textOrDescription(vararg values: String): SemanticsMatcher = values.map { hasText(it) or hasContentDescription(it) }.reduce { a,b -> a or b }
    private fun SemanticsNodeInteractionCollection.first()=get(0)
    private fun SemanticsNodeInteractionCollection.last()=get(fetchSemanticsNodes().lastIndex)
    private fun launch() {
        context.startActivity(context.packageManager.getLaunchIntentForPackage(context.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        ui.waitUntil(30_000) { ui.onAllNodes(textOrDescription("Home","Library","首页","主页","曲库","音乐库"),useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty() }
    }
    @Suppress("DEPRECATION")
    @Test fun formalAcceptancePhase() {
        assertEquals("org.haoke.rhythm",context.packageName)
        val info=context.packageManager.getPackageInfo(context.packageName,PackageManager.GET_SIGNING_CERTIFICATES)
        val cert=MessageDigest.getInstance("SHA-256").digest(info.signingInfo!!.apkContentsSigners.single().toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals("26677bbe6db01ba38b09146c261c2286b06108d7dc58f1aedadb7c02e76d8758",cert)
        when(InstrumentationRegistry.getArguments().getString("phase")) {
            "seed" -> {
                assertEquals(554991304L,info.longVersionCode)
                assertTrue(prefs.edit().putBoolean("use_system_theme",false).putBoolean("dark_mode",false)
                    .putBoolean("offline_mode",true).putBoolean("onboarding_completed",true)
                    .putString("media_scan_mode","whitelist")
                    .putString("whitelisted_folders","[\"/storage/emulated/0/Music/HaokeRhythmFormal20261126/\"]")
                    .putString("formal_upgrade_probe","rhythm-20261126").commit())
                assertTrue(context.getSharedPreferences("rhythm_language_policy",Context.MODE_PRIVATE).edit().putString("selection","en").commit())
                val digest=MessageDigest.getInstance("SHA-256").digest("[\"none\",null]".toByteArray()).joinToString("") { "%02x".format(it) }
                assertTrue(updatePrefs.edit().putString("state","""{"revision":0,"digest":"$digest","maxVersion":0,"lastCheck":0,"prompted":8,"ignored":7,"snoozed":0,"snoozeUntil":0}""").commit())
            }
            "upgrade" -> {
                assertEquals(554991305L,info.longVersionCode)
                assertEquals("rhythm-20261126",prefs.getString("formal_upgrade_probe",null))
                assertFalse(prefs.getBoolean("use_system_theme",true)); assertFalse(prefs.getBoolean("dark_mode",true))
                assertTrue(prefs.getBoolean("offline_mode",false))
                assertEquals("en",context.getSharedPreferences("rhythm_language_policy",Context.MODE_PRIVATE).getString("selection",null))
                val update=org.json.JSONObject(updatePrefs.getString("state",null)!!)
                assertEquals(8,update.getInt("prompted")); assertEquals(7,update.getInt("ignored"))
                launch()
            }
            "updates" -> {
                launch()
                val settings=hasText("Settings") or hasContentDescription("Settings") or hasText("Tuner") or hasContentDescription("Tuner")
                ui.onAllNodes(settings,useUnmergedTree=true).first().performClick()
                ui.waitForIdle()
                ui.onAllNodes(hasScrollAction()).first().performScrollToNode(hasText("Updates"))
                ui.onAllNodesWithText("Updates").first().performClick()
                ui.waitUntil(15_000) { ui.onAllNodesWithText("Check for Haoke updates").fetchSemanticsNodes().isNotEmpty() }
                ui.onNodeWithText("Check for Haoke updates").performClick()
                ui.waitUntil(20_000) {
                    ui.onAllNodes(
                        hasText("No newer compatible update is available.") or
                            hasText("Could not verify updates. Please try again later.")
                    ).fetchSemanticsNodes().isNotEmpty()
                }
                shot("native-updates-result")
                ui.onNodeWithText("No newer compatible update is available.").assertIsDisplayed()
                val state=org.json.JSONObject(updatePrefs.getString("state",null)!!)
                assertEquals(0,state.getInt("revision")); assertEquals(8,state.getInt("prompted")); assertEquals(7,state.getInt("ignored"))
            }
            "audio" -> {
                val directory=File(context.getExternalFilesDir(null),"formal-fixtures").apply { mkdirs() }
                val audio=context.getSystemService(AudioManager::class.java)
                var browser: MediaBrowser?=null
                var controller: MediaController?=null
                for((name,type) in listOf("light.mp3" to "audio/mpeg","calm.flac" to "audio/flac")) {
                    val file=File(directory,name)
                    instrumentation.context.assets.open("haoke/$name").use { source -> file.outputStream().use { source.copyTo(it) } }
                    val uri=Uri.parse("content://org.haoke.rhythm.provider/app_external_files/formal-fixtures/$name")
                    context.startActivity(Intent(Intent.ACTION_VIEW).setClassName(context.packageName,"chromahub.rhythm.app.activities.ExternalPlaybackActivity")
                        .setDataAndType(uri,type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    val deadline=SystemClock.elapsedRealtime()+10_000
                    while(!audio.isMusicActive && SystemClock.elapsedRealtime()<deadline) SystemClock.sleep(100)
                    assertTrue("Playback did not start for $name",audio.isMusicActive)
                    if(browser==null) {
                        val connected=CountDownLatch(1)
                        instrumentation.runOnMainSync {
                            browser=MediaBrowser(context,ComponentName(context.packageName,"chromahub.rhythm.app.infrastructure.service.MediaPlaybackService"),object:MediaBrowser.ConnectionCallback() {
                                override fun onConnected() { controller=MediaController(context,browser!!.sessionToken); connected.countDown() }
                                override fun onConnectionFailed() { connected.countDown() }
                            },null)
                            browser!!.connect()
                        }
                        assertTrue(connected.await(10,TimeUnit.SECONDS)); assertNotNull(controller)
                        assertEquals(context.packageName,controller!!.packageName)
                    }
                    val metadataDeadline=SystemClock.elapsedRealtime()+10_000
                    while(controller!!.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.contains(file.nameWithoutExtension,true)!=true && SystemClock.elapsedRealtime()<metadataDeadline) SystemClock.sleep(100)
                    assertTrue("New URI did not replace the track",controller!!.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.contains(file.nameWithoutExtension,true)==true)
                }
                controller!!.transportControls.pause()
                val deadline=SystemClock.elapsedRealtime()+5000
                while(audio.isMusicActive && SystemClock.elapsedRealtime()<deadline) SystemClock.sleep(100)
                assertFalse("Pause did not stop audio",audio.isMusicActive)
                instrumentation.runOnMainSync { browser?.disconnect() }
            }
            "metadata" -> {
                for(name in listOf("light.mp3","calm.flac")) {
                    val file=File(context.cacheDir,"formal-taglib-$name")
                    instrumentation.context.assets.open("haoke/$name").use { input -> file.outputStream().use { input.copyTo(it) } }
                    fun read()=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY).use { com.kyant.taglib.TagLib.getMetadata(it.detachFd()) }
                    val original=read(); assertNotNull(original)
                    val properties=HashMap(original!!.propertyMap)
                    properties["TITLE"]=arrayOf("Haoke formal 标签 fixture")
                    ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_WRITE).use {
                        assertTrue(com.kyant.taglib.TagLib.savePropertyMap(it.detachFd(),properties))
                    }
                    assertEquals("Haoke formal 标签 fixture",read()!!.propertyMap["TITLE"]!!.first())
                    assertTrue(file.delete())
                }
            }
            "launcher" -> {
                val icon = context.applicationInfo.loadIcon(context.packageManager)
                assertTrue(icon is android.graphics.drawable.AdaptiveIconDrawable)
                icon as android.graphics.drawable.AdaptiveIconDrawable
                assertNotNull(icon.monochrome)
                val bitmap = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
                icon.setBounds(0, 0, 192, 192)
                icon.draw(android.graphics.Canvas(bitmap))
                val forest = android.graphics.Color.rgb(20, 34, 29)
                assertEquals(forest, bitmap.getPixel(96, 12))
                val mark = bitmap.getPixel(96, 111)
                assertTrue(android.graphics.Color.green(mark) > 180)
                saveImage("native-launcher", bitmap)
            }
            "dialogs" -> {
                launch()
                val release=HaokeRelease("fixture-2","94c5ebb353ca11e3",554991306,"UI fixture",
                    Instant.now().toString(),"本地界面测试，不发布通知。","Local presentation test. No notification is published.",
                    "https://haoke.org/software/94c5ebb353ca11e3/releases/fixture-2","a".repeat(64),cert,1024,26,setOf("x86_64"))
                for(dark in listOf(false,true)) {
                    val visible=mutableStateOf(true); var selected=""
                    instrumentation.runOnMainSync {
                        val activity=ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).single() as ComponentActivity
                        activity.setContent {
                            val density=LocalDensity.current
                            CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
                                RhythmTheme(darkTheme=dark) {
                                    androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) {
                                        if(visible.value) HaokeReleaseDialog(HaokeOffer(release,Instant.now().plusSeconds(3600)),HaokeUpdateUi(),
                                            onDismiss={selected="dismiss"; visible.value=false},onIgnore={selected="ignore";visible.value=false},onLater={selected="later";visible.value=false})
                                    }
                                }
                            }
                        }
                    }
                    ui.onNodeWithText("Ignore version").assertIsDisplayed()
                    ui.onNodeWithText("Later").assertIsDisplayed()
                    ui.onNodeWithText("View update").assertIsDisplayed()
                    val screenshot=instrumentation.uiAutomation.takeScreenshot()
                    val file=File(context.getExternalFilesDir("formal-evidence"),"update-dialog-${if(dark) "dark" else "light"}-large.png")
                    file.parentFile!!.mkdirs()
                    file.outputStream().use { assertTrue(screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)) }
                    ui.onNodeWithText("Later").performClick(); ui.waitForIdle(); assertEquals("later",selected)
                    instrumentation.runOnMainSync { visible.value=true }
                    ui.onNodeWithText("Ignore version").performClick(); ui.waitForIdle(); assertEquals("ignore",selected)
                    instrumentation.runOnMainSync { visible.value=true }
                    androidx.test.espresso.Espresso.pressBack(); ui.waitForIdle(); assertEquals("dismiss",selected)
                }
            }
            "seed-media" -> FormalMediaFixture.seed(context)
            "library" -> {
                launch(); shot("native-home")
                ui.onAllNodes(textOrDescription("Library","曲库","音乐库")).first().performClick()
                ui.waitUntil(60_000) { ui.onAllNodesWithText("雨后散步").fetchSemanticsNodes().isNotEmpty() }
                shot("native-library")
                ui.onAllNodesWithText("雨后散步").first().performClick()
                val audio=context.getSystemService(AudioManager::class.java)
                val replace=hasText("清除并播放",substring=true) or hasText("Clear and play",substring=true,ignoreCase=true) or hasText("Clear & Play",substring=true,ignoreCase=true)
                ui.waitUntil(15_000) { audio.isMusicActive || ui.onAllNodes(replace).fetchSemanticsNodes().isNotEmpty() }
                if(!audio.isMusicActive) ui.onAllNodes(replace).first().performClick()
                ui.waitUntil(15_000) { audio.isMusicActive }
                ui.onAllNodesWithText("雨后散步").last().performClick(); ui.waitForIdle()
                shot("native-player")
                ui.onAllNodes(hasContentDescription("pause",substring=true,ignoreCase=true) or hasContentDescription("暂停",substring=true)).first().performClick()
                ui.waitUntil(5000) { !audio.isMusicActive }
                androidx.test.espresso.Espresso.pressBack(); ui.waitForIdle()
                ui.onAllNodes(textOrDescription("Settings","Tuner","设置","调音台")).first().performClick(); shot("native-settings")
                val label=context.getString(context.resources.getIdentifier("settings_updates_title","string",context.packageName))
                ui.onAllNodes(hasScrollAction()).first().performScrollToNode(hasText(label))
                ui.onAllNodesWithText(label).first().performClick()
                ui.waitUntil(10_000) { ui.onAllNodesWithText("检查浩科版更新").fetchSemanticsNodes().isNotEmpty() }
                shot("native-updates")
            }
            "reset" -> {
                FormalMediaFixture.cleanup(context)
                assertTrue(prefs.edit().remove("formal_upgrade_probe").remove("use_system_theme")
                    .remove("dark_mode").remove("offline_mode").remove("onboarding_completed")
                    .remove("media_scan_mode").remove("whitelisted_folders").commit())
                assertTrue(context.getSharedPreferences("rhythm_language_policy",Context.MODE_PRIVATE).edit().remove("selection").commit())
                updatePrefs.getString("state",null)?.let {
                    val state=org.json.JSONObject(it)
                    if(state.optLong("prompted")==8L) state.put("prompted",0)
                    if(state.optLong("ignored")==7L) state.put("ignored",0)
                    assertTrue(updatePrefs.edit().putString("state",state.toString()).commit())
                }
                val dir=File(context.getExternalFilesDir(null),"formal-fixtures")
                if(dir.exists()) {
                    require(dir.listFiles().orEmpty().all { it.name in setOf("light.mp3","calm.flac") && it.isFile })
                    dir.listFiles().orEmpty().forEach { check(it.delete()) }; check(dir.delete())
                }
            }
            else -> error("Explicit acceptance phase required")
        }
    }
}
