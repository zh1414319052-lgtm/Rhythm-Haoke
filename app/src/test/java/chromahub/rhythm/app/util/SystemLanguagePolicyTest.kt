package chromahub.rhythm.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemLanguagePolicyTest {
    @Test fun allChineseVariantsUseSimplifiedChinese() {
        for (tag in listOf("zh", "zh-CN", "zh-SG", "zh-Hans", "zh-Hant", "zh-HK", "zh-TW", "ZH_hant_TW"))
            assertEquals(tag, "zh-CN", SystemLanguagePolicy.resolve(tag))
    }
    @Test fun unsupportedPrimaryDoesNotFallThroughToChinese() {
        assertEquals("en", SystemLanguagePolicy.resolve(listOf("ja-JP", "zh-TW")))
        assertEquals("en", SystemLanguagePolicy.resolve(listOf("en-US", "zh-CN")))
        assertEquals("zh-CN", SystemLanguagePolicy.resolve(listOf("zh-TW", "en-US")))
    }
    @Test fun missingAndOtherLanguagesUseEnglish() {
        for (tag in listOf(null, "", "en-GB", "ar", "ja-JP", "fr-CA", "de-DE"))
            assertEquals("en", SystemLanguagePolicy.resolve(tag))
        assertEquals("en", SystemLanguagePolicy.resolve(emptyList()))
    }
}
