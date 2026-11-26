/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.util

/** Only the primary system language decides the automatic UI language. */
object SystemLanguagePolicy {
    fun resolve(primaryLanguageTag: String?): String =
        if (primaryLanguageTag.orEmpty().replace('_', '-').substringBefore('-').equals("zh", true))
            "zh-CN" else "en"

    fun resolve(languageTags: List<String>): String = resolve(languageTags.firstOrNull())
}
