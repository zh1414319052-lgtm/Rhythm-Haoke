/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/** One locale policy shared by UI, services, formatting and the language picker. */
object RhythmLocale {
    const val SYSTEM = "system"
    private const val PREFS = "rhythm_language_policy"
    private const val SELECTION = "selection"

    private fun platformLocales(context: Context): String =
        if (Build.VERSION.SDK_INT >= 33)
            context.getSystemService(LocaleManager::class.java)?.applicationLocales?.toLanguageTags().orEmpty()
        else AppCompatDelegate.getApplicationLocales().toLanguageTags()

    fun selection(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(SELECTION, null) ?: platformLocales(context).substringBefore(',')
            .ifBlank { SYSTEM }
    }

    private fun effectiveTag(context: Context): String {
        val selected = selection(context)
        if (selected != SYSTEM) return if (selected.startsWith("zh", true)) "zh-CN" else selected
        val system = if (Build.VERSION.SDK_INT >= 33)
            context.getSystemService(LocaleManager::class.java)?.systemLocales
        else Resources.getSystem().configuration.locales
        return SystemLanguagePolicy.resolve(system?.takeUnless { it.isEmpty }?.get(0)?.toLanguageTag())
    }

    fun wrap(context: Context): Context {
        val locale = Locale.forLanguageTag(effectiveTag(context))
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(locale))
        config.setLayoutDirection(locale)
        return context.createConfigurationContext(config)
    }

    @Suppress("DEPRECATION") // Also update the application/service context on Android 8–12.
    fun apply(context: Context) {
        // Remember automatic/manual intent separately from Android's persisted app locales.
        // Otherwise the first automatic result would become a permanent user override.
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(SELECTION)) prefs.edit().putString(SELECTION, selection(context)).apply()
        val tag = effectiveTag(context)
        Locale.setDefault(Locale.forLanguageTag(tag))
        val config = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags(tag))
            setLayoutDirection(Locale.forLanguageTag(tag))
        }
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
        if (Build.VERSION.SDK_INT >= 33) {
            val manager = context.getSystemService(LocaleManager::class.java)
            if (manager != null && manager.applicationLocales.toLanguageTags() != tag)
                manager.applicationLocales = LocaleList.forLanguageTags(tag)
        } else {
            if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != tag)
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
    }

    fun select(context: Context, tag: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(SELECTION, tag).apply()
        apply(context)
    }
}
