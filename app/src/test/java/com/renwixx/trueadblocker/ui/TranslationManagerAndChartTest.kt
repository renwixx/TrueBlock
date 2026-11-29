package com.renwixx.trueadblocker.ui

import com.renwixx.trueadblocker.ui.i18n.ENGLISH_STRINGS
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationManagerAndChartTest {
	@Test
	fun translationManagerCoversAll26LanguagesInUnifiedList() {
		val all = TranslationManager.supportedLanguages
		val codes = all.map { it.code }
		assertEquals("Language codes must be unique", codes.size, codes.toSet().size)
		assertTrue(all.first().isSystem)

		val expectedCodes = setOf(
			"system",
			"ru", "uk", "be", "kk", "uz", "az", "ka", "hy", "ky", "tg", "ro",
			"en", "zh", "es", "hi", "ar", "pt", "fr", "de", "ja", "ko", "tr", "it", "pl", "id", "vi",
		)
		assertEquals(expectedCodes, codes.toSet())

		for (opt in all) {
			assertTrue(opt.nativeName.isNotBlank())
			assertTrue(opt.englishName.isNotBlank())
			if (!opt.isSystem) {
				val s = TranslationManager.resolve(opt.code)
				assertTrue("navHome blank for ${opt.code}", s.navHome.isNotBlank())
				assertTrue("homeBlockedPrefix blank for ${opt.code}", s.homeBlockedPrefix.isNotBlank())
				assertTrue("proxiesAdd blank for ${opt.code}", s.proxiesAdd.isNotBlank())
				if (opt.code != "en")
					assertNotEquals("Language ${opt.code} must be translated", ENGLISH_STRINGS.settingsTitle, s.settingsTitle)
			}
		}
	}

	@Test
	fun translationManagerNormalizesSystemLocaleAndLegacyCodes() {
		assertEquals("ru", TranslationManager.normalizeCode("system", Locale("ru", "RU")))
		assertEquals("uk", TranslationManager.normalizeCode("system", Locale("uk", "UA")))
		assertEquals("ro", TranslationManager.normalizeCode("system", Locale("mo", "MD")))
		assertEquals("id", TranslationManager.normalizeCode("system", Locale("in", "ID")))
		assertEquals("en", TranslationManager.normalizeCode("system", Locale("xx", "XX")))
		assertEquals("pt", TranslationManager.normalizeCode("pt-BR"))
		assertEquals("zh", TranslationManager.normalizeCode("zh_CN"))
		assertEquals("en", TranslationManager.normalizeCode("unknown_lang"))
	}

	@Test
	fun formatChartHourLabelAndRangeUseLocalClockAndWrapMidnight() {
		val utc = TimeZone.getTimeZone("UTC")
		val msk = TimeZone.getTimeZone("GMT+03:00")

		assertEquals("13:00", formatChartHourLabel(13L, utc))
		assertEquals("16:00", formatChartHourLabel(13L, msk))
		assertEquals("13:00 – 14:00", formatChartHourRange(13L, utc))
		assertEquals("23:00 – 00:00", formatChartHourRange(23L, utc))
	}
}
