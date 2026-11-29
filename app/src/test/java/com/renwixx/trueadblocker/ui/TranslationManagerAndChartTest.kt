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
	fun allTranslationsHaveNonBlankFieldsAndValidFormatSpecifiers() {
		val formatRegex = Regex("%[sd]")
		fun extractFields(obj: Any): Map<String, String> =
			obj.javaClass.declaredFields
				.filter { it.type == String::class.java }
				.associate { f ->
					f.isAccessible = true
					f.name to (f.get(obj) as String)
				}

		val enMain = extractFields(ENGLISH_STRINGS.main)
		val enTools = extractFields(ENGLISH_STRINGS.tools)
		val enSys = extractFields(ENGLISH_STRINGS.sys)

		for (opt in TranslationManager.supportedLanguages) {
			if (opt.isSystem) continue
			val s = TranslationManager.resolve(opt.code)
			val groups = listOf(
				Triple("main", enMain, extractFields(s.main)),
				Triple("tools", enTools, extractFields(s.tools)),
				Triple("sys", enSys, extractFields(s.sys)),
			)
			var translatedCount = 0
			var totalCount = 0
			for ((groupName, enMap, locMap) in groups) {
				for ((field, enVal) in enMap) {
					val locVal = locMap.getValue(field)
					assertTrue("${opt.code}.$groupName.$field is blank", locVal.isNotBlank())
					val enSpecs = formatRegex.findAll(enVal).map { it.value }.toList()
					val locSpecs = formatRegex.findAll(locVal).map { it.value }.toList()
					assertEquals(
						"${opt.code}.$groupName.$field format specifiers mismatch",
						enSpecs,
						locSpecs,
					)
					totalCount++
					if (locVal != enVal) translatedCount++
				}
			}
			// Exercise all formatted templates to guarantee runtime safety
			s.main.timeSecAgo.format(5)
			s.main.timeMinAgo.format(3)
			s.main.timeHrAgo.format(2)
			s.main.timeDayAgo.format(4)
			s.tools.trackRulesDesc.format(12)
			s.tools.blIntervalEvery.format(6)
			s.tools.httpsPinnedSub.format(7)
			s.sys.engLiveNote.format(1, "ON")
			s.sys.engStripParamsSub.format(10)
			s.sys.engCosmeticSub.format(150)
			s.sys.msgRulesImported.format(25)

			if (opt.code != "en") {
				assertTrue(
					"${opt.code} has too few translated strings: $translatedCount / $totalCount",
					translatedCount > totalCount * 7 / 10,
				)
			}
		}
	}

	@Test
	fun localizationHelpersTranslateDynamicLabels() {
		val ru = TranslationManager.resolve("ru")
		assertEquals(ru.main.transportMobile, TranslationManager.localizeTransport("Mobile", ru))
		assertEquals("Wi-Fi", TranslationManager.localizeTransport("Wi-Fi", ru))
		assertEquals(ru.tools.catAdsTrackers, TranslationManager.localizeBlocklistCategory("Ads & Trackers", ru))
		assertEquals(ru.main.ruleSourceFirewall, TranslationManager.localizeRuleSource("Per-App Firewall", ru))
		assertEquals(
			"${ru.main.ruleSourceCustom} (${ru.main.filterAllowed} • ${ru.tools.ruleModeExact} • ${ru.tools.ruleRouteTag})",
			TranslationManager.localizeRuleSource("Custom Rule (Allowed • Exact • Route)", ru),
		)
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
