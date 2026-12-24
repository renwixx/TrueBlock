package com.renwixx.trueadblocker.ui.i18n

import android.app.Application
import android.content.Context
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.renwixx.trueadblocker.R
import java.lang.reflect.Modifier
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class TranslationManagerTest {
	private lateinit var ctx: Context

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
	}

	@Test
	fun supportedLanguages_allEntries_contains26UniqueLocalesAndSystemFirst() {
		// Given
		val expectedCodes = setOf(
			"system",
			"ru", "uk", "be", "kk", "uz", "az", "ka", "hy", "ky", "tg", "ro",
			"en", "zh", "es", "hi", "ar", "pt", "fr", "de", "ja", "ko", "tr", "it", "pl", "id", "vi",
		)

		// When
		val actualLanguages = TranslationManager.supportedLanguages
		val actualCodes = actualLanguages.map { it.code }

		// Then
		assertEquals("Language codes must be unique", actualCodes.size, actualCodes.toSet().size)
		assertTrue(actualLanguages.first().isSystem)
		assertEquals(expectedCodes, actualCodes.toSet())
		assertTrue(actualLanguages.all { it.nativeName.isNotBlank() && it.englishName.isNotBlank() })
	}

	@Test
	fun localizedContext_allSupportedLocales_translatesCoreStringsAndSettingsTitle() {
		// Given / When
		val actualFailures = findMissingOrUntranslatedCoreStrings(ctx)

		// Then
		assertEquals(emptyList<String>(), actualFailures)
	}

	@Test
	fun layoutDirectionForCode_rtlAndLtrCodes_returnsExpectedDirection() {
		// Given / When
		val actualArabic = TranslationManager.layoutDirectionForCode("ar")
		val actualEnglish = TranslationManager.layoutDirectionForCode("en")
		val actualRussian = TranslationManager.layoutDirectionForCode("ru")

		// Then
		assertEquals(LayoutDirection.Rtl, actualArabic)
		assertEquals(LayoutDirection.Ltr, actualEnglish)
		assertEquals(LayoutDirection.Ltr, actualRussian)
	}

	@Test
	fun localizedContext_allStringResourcesAcross26Locales_haveNonBlankValuesMatchingFormatSpecifiersAndCoverage() {
		// Given / When
		val actualReport = auditAllLocaleStringResources(ctx)

		// Then
		assertTrue("Expected >500 string resources, found ${actualReport.resourceCount}", actualReport.resourceCount > 500)
		assertEquals(emptyList<String>(), actualReport.failures)
	}

	@Test
	fun localizeTransport_knownAndUnknownLabels_returnsLocalizedOrRawLabel() {
		// Given
		val ruCtx = TranslationManager.localizedContext(ctx, "ru")

		// When
		val actualMobile = TranslationManager.localizeTransport(ruCtx, "Mobile")
		val actualDefault = TranslationManager.localizeTransport(ruCtx, "Default")
		val actualUnknown = TranslationManager.localizeTransport(ruCtx, "Unknown")
		val actualWifi = TranslationManager.localizeTransport(ruCtx, "Wi-Fi")

		// Then
		assertEquals(ruCtx.getString(R.string.transport_mobile), actualMobile)
		assertEquals(ruCtx.getString(R.string.transport_default), actualDefault)
		assertEquals(ruCtx.getString(R.string.transport_default), actualUnknown)
		assertEquals("Wi-Fi", actualWifi)
	}

	@Test
	fun localizeBlocklistCategory_knownLegacyAndUnknownCategories_returnsLocalizedOrRawCategory() {
		// Given
		val ruCtx = TranslationManager.localizedContext(ctx, "ru")

		// When
		val actualAds = TranslationManager.localizeBlocklistCategory(ruCtx, "Ads & Trackers")
		val actualCustomLocal = TranslationManager.localizeBlocklistCategory(ruCtx, "Custom Local")
		val actualLegacyCustom = TranslationManager.localizeBlocklistCategory(ruCtx, "Custom")
		val actualCustomUrl = TranslationManager.localizeBlocklistCategory(ruCtx, "Custom URL")
		val actualUnmapped = TranslationManager.localizeBlocklistCategory(ruCtx, "Other")

		// Then
		assertEquals(ruCtx.getString(R.string.cat_ads_trackers), actualAds)
		assertEquals(ruCtx.getString(R.string.cat_custom_local), actualCustomLocal)
		assertEquals(ruCtx.getString(R.string.cat_custom_local), actualLegacyCustom)
		assertEquals(ruCtx.getString(R.string.cat_custom_url), actualCustomUrl)
		assertEquals("Other", actualUnmapped)
	}

	@Test
	fun localizeRuleSource_firewallCustomSystemDnsAndComposite_returnsLocalizedLabels() {
		// Given
		val ruCtx = TranslationManager.localizedContext(ctx, "ru")
		val expectedComposite =
			"${ruCtx.getString(R.string.rule_source_custom)} (${ruCtx.getString(R.string.filter_allowed)} • ${ruCtx.getString(R.string.rule_mode_exact)} • ${ruCtx.getString(R.string.rule_route_tag)})"

		// When
		val actualFirewall = TranslationManager.localizeRuleSource(ruCtx, "Per-App Firewall")
		val actualCustom = TranslationManager.localizeRuleSource(ruCtx, "Custom Rule")
		val actualSystemDns = TranslationManager.localizeRuleSource(ruCtx, "System DNS")
		val actualComposite = TranslationManager.localizeRuleSource(ruCtx, "Custom Rule (Allowed • Exact • Route)")
		val actualBlocklist = TranslationManager.localizeRuleSource(ruCtx, "HaGeZi Multi PRO")

		// Then
		assertEquals(ruCtx.getString(R.string.rule_source_firewall), actualFirewall)
		assertEquals(ruCtx.getString(R.string.rule_source_custom), actualCustom)
		assertEquals(ruCtx.getString(R.string.system_dns_label), actualSystemDns)
		assertEquals(expectedComposite, actualComposite)
		assertEquals("HaGeZi Multi PRO", actualBlocklist)
	}

	@Test
	fun normalizeCode_systemLocale_mapsSupportedLegacyAndFallbackCodes() {
		// Given / When
		val actualRussian = TranslationManager.normalizeCode("system", Locale("ru", "RU"))
		val actualUkrainian = TranslationManager.normalizeCode("system", Locale("uk", "UA"))
		val actualMoldovan = TranslationManager.normalizeCode("system", Locale("mo", "MD"))
		val actualLegacyIndonesian = TranslationManager.normalizeCode("system", Locale("in", "ID"))
		val actualUnsupported = TranslationManager.normalizeCode("system", Locale("xx", "XX"))

		// Then
		assertEquals("ru", actualRussian)
		assertEquals("uk", actualUkrainian)
		assertEquals("ro", actualMoldovan)
		assertEquals("id", actualLegacyIndonesian)
		assertEquals("en", actualUnsupported)
	}

	@Test
	fun normalizeCode_explicitRegionAndUnknownCodes_stripsRegionAndFallsBackToEnglish() {
		// Given / When
		val actualPortuguese = TranslationManager.normalizeCode("pt-BR")
		val actualChinese = TranslationManager.normalizeCode("zh_CN")
		val actualMoldovan = TranslationManager.normalizeCode("md")
		val actualUnknown = TranslationManager.normalizeCode("unknown_lang")

		// Then
		assertEquals("pt", actualPortuguese)
		assertEquals("zh", actualChinese)
		assertEquals("ro", actualMoldovan)
		assertEquals("en", actualUnknown)
	}

	private data class LocaleAuditReport(
		val resourceCount: Int,
		val failures: List<String>,
	)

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

	private fun findMissingOrUntranslatedCoreStrings(baseCtx: Context): List<String> {
		val failures = mutableListOf<String>()
		val enSettings = TranslationManager.localizedContext(baseCtx, "en").getString(R.string.settings_title)
		for (opt in TranslationManager.supportedLanguages) {
			if (opt.isSystem) continue
			val locCtx = TranslationManager.localizedContext(baseCtx, opt.code)
			if (locCtx.getString(R.string.nav_home).isBlank()) failures.add("${opt.code}.nav_home is blank")
			if (locCtx.getString(R.string.home_blocked_prefix).isBlank()) failures.add("${opt.code}.home_blocked_prefix is blank")
			if (locCtx.getString(R.string.proxies_add).isBlank()) failures.add("${opt.code}.proxies_add is blank")
			if (opt.code != "en" && locCtx.getString(R.string.settings_title) == enSettings) {
				failures.add("${opt.code}.settings_title is not translated")
			}
		}
		return failures
	}

	private fun auditAllLocaleStringResources(baseCtx: Context): LocaleAuditReport {
		val formatRegex = Regex("%(?:\\d+\\$)?[sd]")
		val allEntries = allTranslatableStringRes()
		val enCtx = TranslationManager.localizedContext(baseCtx, "en")
		val enValues = allEntries.associate { (name, id) -> name to enCtx.getString(id) }
		val failures = mutableListOf<String>()

		for (opt in TranslationManager.supportedLanguages) {
			if (opt.isSystem) continue
			val locCtx = TranslationManager.localizedContext(baseCtx, opt.code)
			var translatedCount = 0

			for ((name, id) in allEntries) {
				val enVal = enValues.getValue(name)
				val locVal = locCtx.getString(id)
				if (locVal.isBlank()) {
					failures.add("${opt.code}.$name is blank")
				}
				val enSpecs = formatRegex.findAll(enVal).map { it.value }.toList()
				val locSpecs = formatRegex.findAll(locVal).map { it.value }.toList()
				if (enSpecs != locSpecs) {
					failures.add("${opt.code}.$name format specifiers mismatch: expected $enSpecs, actual $locSpecs")
				}
				if (locVal != enVal) translatedCount++
			}

			val formatFailure = runCatching {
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
			}.exceptionOrNull()
			if (formatFailure != null) {
				failures.add("${opt.code} runtime formatting failed: ${formatFailure.message}")
			}

			if (opt.code != "en" && translatedCount <= allEntries.size * 7 / 10) {
				failures.add("${opt.code} has too few translated strings: $translatedCount / ${allEntries.size}")
			}
		}

		return LocaleAuditReport(allEntries.size, failures)
	}
}
