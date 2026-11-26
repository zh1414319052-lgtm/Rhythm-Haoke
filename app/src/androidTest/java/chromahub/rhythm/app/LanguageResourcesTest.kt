package chromahub.rhythm.app

import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import chromahub.rhythm.app.util.SystemLanguagePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class LanguageResourcesTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun languageChangesResolveFreshResourcesWithoutChangingDeviceLanguage() {
        for (tags in listOf(listOf("zh-TW", "en"), listOf("en-US", "zh-CN"), listOf("ja-JP", "zh-TW"), listOf("zh-Hant"))) {
            val chosen = SystemLanguagePolicy.resolve(tags)
            val config = Configuration(context.resources.configuration).apply {
                setLocales(LocaleList.forLanguageTags(chosen))
            }
            val localized = context.createConfigurationContext(config)
            val chinese = chosen == "zh-CN"
            assertEquals(if (chinese) "正在下载…" else "Downloading…", localized.getString(R.string.streaming_downloading))
            assertTrue(localized.getString(R.string.app_name).startsWith(if (chinese) "节拍音乐播放器" else "Rhythm"))
            assertTrue(localized.getString(R.string.media3_notification_channel_name).isNotBlank())
            assertTrue(localized.getString(R.string.settings_allowed_formats_desc, 2, 9).contains("2"))
        }
    }

    @Test fun launcherLabelsUseSimplifiedChineseAndRespectPrimaryEnglishAndJapanese() {
        for ((tags, chinese) in listOf("zh-TW,en" to true, "zh-Hant-HK,en" to true, "en-US,zh-CN" to false, "ja-JP,zh-CN" to false)) {
            val config = Configuration(context.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(tags)) }
            val name = context.createConfigurationContext(config).getString(R.string.app_name)
            assertTrue("$tags resolved to $name", name.startsWith(if (chinese) "节拍音乐播放器" else "Rhythm"))
        }
    }
}
