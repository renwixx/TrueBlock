package com.renwixx.trueadblocker.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.renwixx.trueadblocker.R
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import java.lang.reflect.Modifier
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class TranslationManagerAndChartTest {
	private lateinit var ctx: Context

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
	}

	private fun allTranslatableStringRes(): List<Pair<String, Int>> {
		return R.string::class.java.declaredFields
			.filter { f ->
				Modifier.isStatic(f.modifiers) &&
					f.type == Int::class.javaPrimitiveType &&
					f.name != "app_name"
			}
			.map { f -> f.name to f.getInt(null) }
			.sortedBy { it.first }
	}

	@Test
	fun translationManagerCoversAll26LanguagesInAndroidStringResources() {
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

		val enCtx = TranslationManager.localizedContext(ctx, "en")
		val enSettings = enCtx.getString(R.string.settings_title)

		for (opt in all) {
			assertTrue(opt.nativeName.isNotBlank())
			assertTrue(opt.englishName.isNotBlank())
			if (!opt.isSystem) {
				val locCtx = TranslationManager.localizedContext(ctx, opt.code)
				assertTrue("nav_home blank for ${opt.code}", locCtx.getString(R.string.nav_home).isNotBlank())
				assertTrue("home_blocked_prefix blank for ${opt.code}", locCtx.getString(R.string.home_blocked_prefix).isNotBlank())
				assertTrue("proxies_add blank for ${opt.code}", locCtx.getString(R.string.proxies_add).isNotBlank())
				if (opt.code != "en")
					assertNotEquals("Language ${opt.code} must be translated", enSettings, locCtx.getString(R.string.settings_title))
			}
		}

		assertEquals(LayoutDirection.Rtl, TranslationManager.layoutDirectionForCode("ar"))
		assertEquals(LayoutDirection.Ltr, TranslationManager.layoutDirectionForCode("en"))
		assertEquals(LayoutDirection.Ltr, TranslationManager.layoutDirectionForCode("ru"))
	}

	@Test
	fun allAndroidStringResourcesHaveNonBlankValuesAndValidFormatSpecifiers() {
		val formatRegex = Regex("%(?:\\d+\\$)?[sd]")
		val allEntries = allTranslatableStringRes()
		assertTrue("Expected >500 string resources, found ${allEntries.size}", allEntries.size > 500)

		val enCtx = TranslationManager.localizedContext(ctx, "en")
		val enValues = allEntries.associate { (name, id) -> name to enCtx.getString(id) }

		for (opt in TranslationManager.supportedLanguages) {
			if (opt.isSystem) continue
			val locCtx = TranslationManager.localizedContext(ctx, opt.code)
			var translatedCount = 0
			var totalCount = 0

			for ((name, id) in allEntries) {
				val enVal = enValues.getValue(name)
				val locVal = locCtx.getString(id)
				assertTrue("${opt.code}.$name is blank", locVal.isNotBlank())

				val enSpecs = formatRegex.findAll(enVal).map { it.value }.toList()
				val locSpecs = formatRegex.findAll(locVal).map { it.value }.toList()
				assertEquals("${opt.code}.$name format specifiers mismatch", enSpecs, locSpecs)

				totalCount++
				if (locVal != enVal) translatedCount++
			}

			// Exercise all formatted string resources at runtime
			locCtx.getString(R.string.time_sec_ago, 5)
			locCtx.getString(R.string.time_min_ago, 3)
			locCtx.getString(R.string.time_hr_ago, 2)
			locCtx.getString(R.string.time_day_ago, 4)
			locCtx.getString(R.string.track_rules_desc, 12)
			locCtx.getString(R.string.bl_interval_every, 6)
			locCtx.getString(R.string.https_pinned_sub, 7)
			locCtx.getString(R.string.eng_live_note, 1, "ON")
			locCtx.getString(R.string.eng_strip_params_sub, 10)
			locCtx.getString(R.string.eng_cosmetic_sub, 150)
			locCtx.getString(R.string.msg_rules_imported, 25)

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
		val ruCtx = TranslationManager.localizedContext(ctx, "ru")
		assertEquals(ruCtx.getString(R.string.transport_mobile), TranslationManager.localizeTransport(ruCtx, "Mobile"))
		assertEquals("Wi-Fi", TranslationManager.localizeTransport(ruCtx, "Wi-Fi"))
		assertEquals(ruCtx.getString(R.string.cat_ads_trackers), TranslationManager.localizeBlocklistCategory(ruCtx, "Ads & Trackers"))
		assertEquals(ruCtx.getString(R.string.cat_custom_local), TranslationManager.localizeBlocklistCategory(ruCtx, "Custom Local"))
		assertEquals(ruCtx.getString(R.string.cat_custom_local), TranslationManager.localizeBlocklistCategory(ruCtx, "Custom"))
		assertEquals(ruCtx.getString(R.string.cat_custom_url), TranslationManager.localizeBlocklistCategory(ruCtx, "Custom URL"))
		assertEquals(ruCtx.getString(R.string.rule_source_firewall), TranslationManager.localizeRuleSource(ruCtx, "Per-App Firewall"))
		assertEquals(
			"${ruCtx.getString(R.string.rule_source_custom)} (${ruCtx.getString(R.string.filter_allowed)} • ${ruCtx.getString(R.string.rule_mode_exact)} • ${ruCtx.getString(R.string.rule_route_tag)})",
			TranslationManager.localizeRuleSource(ruCtx, "Custom Rule (Allowed • Exact • Route)"),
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
