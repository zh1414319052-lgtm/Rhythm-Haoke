/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import chromahub.rhythm.app.infrastructure.widget.glance.*
import chromahub.rhythm.app.ui.theme.RhythmTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Hosts only newly allocated IDs owned by this QA activity; never edits the launcher. */
@RunWith(AndroidJUnit4::class)
class StudioWidgetHostTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun fourWidgetFamiliesRenderInAnOwnedAndroidHost() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val manager=AppWidgetManager.getInstance(context)
        val host=AppWidgetHost(context, 241124)
        val ids=mutableListOf<Int>()
        val widgets=listOf(
            Triple("music","RhythmWidgetReceiver",RhythmMusicWidget() as GlanceAppWidget),
            Triple("lyrics","RhythmLyricsWidgetReceiver",RhythmLyricsWidget() as GlanceAppWidget),
            Triple("stats","RhythmStatsWidgetReceiver",RhythmStatsWidget() as GlanceAppWidget),
            Triple("cookie","RhythmCookieWidgetReceiver",RhythmCookieWidget() as GlanceAppWidget))
        try {
            host.startListening()
            for((name,receiver,widget) in widgets) {
                val id=host.allocateAppWidgetId();ids+=id
                val provider=ComponentName(context.packageName,
                    "chromahub.rhythm.app.infrastructure.widget.glance.$receiver")
                instrumentation.uiAutomation.adoptShellPermissionIdentity("android.permission.BIND_APPWIDGET")
                try { assertTrue("Could not bind owned widget $name",manager.bindAppWidgetIdIfAllowed(id,provider)) }
                finally { instrumentation.uiAutomation.dropShellPermissionIdentity() }
                manager.updateAppWidgetOptions(id,Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,320)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,320)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,180)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,180)
                })
                val info=manager.getAppWidgetInfo(id);assertNotNull(info)
                val view=ui.runOnUiThread { host.createView(ui.activity,id,info) }
                ui.runOnUiThread { view.setPadding(0,0,0,0) }
                ui.runOnUiThread {
                    val density=ui.activity.resources.displayMetrics.density
                    val root=android.widget.FrameLayout(ui.activity).apply {
                        setBackgroundColor(android.graphics.Color.rgb(17,24,23))
                        setPadding((20*density).toInt(),(28*density).toInt(),(20*density).toInt(),0)
                    }
                    root.addView(view,android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,(180*density).toInt()))
                    ui.activity.setContentView(root)
                }
                runBlocking { widget.update(context,GlanceAppWidgetManager(context).getGlanceIdBy(id)) }
                ui.waitForIdle()
                // RemoteViews updates arrive asynchronously outside the Compose clock.
                ui.waitUntil(timeoutMillis=20000) {
                    ui.runOnUiThread {
                        val labels=labels(view)
                        view.isAttachedToWindow && (labels.isNotEmpty() || images(view)>0) && labels.none {
                            it.contains("无法添加") || it.contains("Problem loading",ignoreCase=true) ||
                            it.contains("正在加载") || it.contains("Loading",ignoreCase=true) || it.contains("Couldn't add",ignoreCase=true)
                        }
                    }
                }
                val drawn=java.util.concurrent.CountDownLatch(1)
                ui.runOnUiThread {
                    val listener=object:android.view.ViewTreeObserver.OnDrawListener {
                        override fun onDraw() { view.post { drawn.countDown();view.viewTreeObserver.removeOnDrawListener(this) } }
                    }
                    view.viewTreeObserver.addOnDrawListener(listener)
                    view.invalidate()
                }
                assertTrue("No completed widget frame for $name",drawn.await(3,java.util.concurrent.TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
                assertTrue("No RemoteViews for $name",view.childCount>0)
                val dir=File(context.getExternalFilesDir(null),"studio-ui").apply{mkdirs()}
                val bitmap=instrumentation.uiAutomation.takeScreenshot()
                File(dir,"widget-host-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
                bitmap.recycle()
            }
        } finally {
            ids.forEach(host::deleteAppWidgetId)
            host.stopListening()
        }
    }
    private fun labels(view:android.view.View):List<String> = when(view) {
        is android.widget.TextView -> listOf(view.text.toString()).filter{it.isNotBlank()}
        is android.view.ViewGroup -> (0 until view.childCount).flatMap { labels(view.getChildAt(it)) }
        else -> emptyList()
    }
    private fun images(view:android.view.View):Int = when(view) {
        is android.widget.ImageView -> if(view.drawable!=null) 1 else 0
        is android.view.ViewGroup -> (0 until view.childCount).sumOf { images(view.getChildAt(it)) }
        else -> 0
    }
}
