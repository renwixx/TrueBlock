package com.renwixx.trueadblocker.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AppPrefsTest {
	private lateinit var ctx: Context

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
		ctx.getSharedPreferences("true_adblocker_prefs", Context.MODE_PRIVATE).edit().clear().commit()
	}

	@Test
	fun init_freshPreferences_initializesDefaultBrowserPackages() {
		// Given
		val prefs = AppPrefs(ctx)

		// When
		val actualApps = prefs.state.value.httpsInspectedApps

		// Then
		assertEquals(DEFAULT_BROWSER_PACKAGES, actualApps)
	}

	@Test
	fun init_legacyPureOledFalseWithoutThemeMode_migratesToDarkTheme() {
		// Given
		val sp = ctx.getSharedPreferences("true_adblocker_prefs", Context.MODE_PRIVATE)
		sp.edit().putBoolean("is_pure_oled", false).commit()

		// When
		val actualThemeMode = AppPrefs(ctx).state.value.themeMode

		// Then
		assertEquals(THEME_DARK, actualThemeMode)
	}

	@Test
	fun update_modifiedFields_persistsChangesAcrossReinstantiation() {
		// Given
		val prefs = AppPrefs(ctx)

		// When
		prefs.update {
			it.copy(
				themeMode = THEME_LIGHT,
				vpnMtu = 1420,
				dnsCacheSize = 4096,
				bypassedApps = setOf("com.keep"),
			)
		}
		val actualReloaded = AppPrefs(ctx).state.value

		// Then
		assertEquals(THEME_LIGHT, actualReloaded.themeMode)
		assertEquals(1420, actualReloaded.vpnMtu)
		assertEquals(4096, actualReloaded.dnsCacheSize)
		assertEquals(setOf("com.keep"), actualReloaded.bypassedApps)
	}

	@Test
	fun update_cosmeticAndTrackParamOverrides_persistsAcrossReinstantiation() {
		// Given
		val prefs = AppPrefs(ctx)

		// When
		prefs.update {
			it.copy(
				cosmeticDisabledDomains = setOf("broken.example.com"),
				cosmeticGenericDisabledDomains = setOf("news.example.com"),
				cosmeticSelectorExceptions = mapOf(
					"news.example.com" to setOf("#main-modal"),
					"*" to setOf(".cookie-wall"),
				),
				customDomainCosmeticSelectors = mapOf(
					"news.example.com" to setOf(".floating-video"),
				),
				trackParamDisabledDomains = setOf("shop.example.com"),
				trackParamExceptions = mapOf(
					"video.example.com" to setOf("si"),
					"*" to setOf("ref"),
				),
			)
		}
		val actualReloaded = AppPrefs(ctx).state.value

		// Then
		assertEquals(setOf("broken.example.com"), actualReloaded.cosmeticDisabledDomains)
		assertEquals(setOf("news.example.com"), actualReloaded.cosmeticGenericDisabledDomains)
		assertEquals(setOf("#main-modal"), actualReloaded.cosmeticSelectorExceptions["news.example.com"])
		assertEquals(setOf(".cookie-wall"), actualReloaded.cosmeticSelectorExceptions["*"])
		assertEquals(setOf(".floating-video"), actualReloaded.customDomainCosmeticSelectors["news.example.com"])
		assertEquals(setOf("shop.example.com"), actualReloaded.trackParamDisabledDomains)
		assertEquals(setOf("si"), actualReloaded.trackParamExceptions["video.example.com"])
		assertEquals(setOf("ref"), actualReloaded.trackParamExceptions["*"])
	}

	@Test
	fun resetEngineTuningToDefaults_customTuningAndUiState_resetsOnlyEngineFields() {
		// Given
		val prefs = AppPrefs(ctx)
		prefs.update {
			it.copy(
				themeMode = THEME_LIGHT,
				vpnMtu = 1420,
				dnsCacheSize = 4096,
				bypassedApps = setOf("com.keep"),
			)
		}

		// When
		prefs.resetEngineTuningToDefaults()
		val actualConfig = prefs.state.value

		// Then
		assertEquals(1500, actualConfig.vpnMtu)
		assertEquals(2048, actualConfig.dnsCacheSize)
		assertEquals(THEME_LIGHT, actualConfig.themeMode)
		assertEquals(setOf("com.keep"), actualConfig.bypassedApps)
	}

	@Test
	fun configPrefFields_allAppConfigProperties_hasExactCoverageAndUniqueKeys() {
		// Given
		val appConfigProperties = AppConfig::class.java.declaredFields
			.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }

		// When
		val actualSpKeys = CONFIG_PREF_FIELDS.map { it.spKey }
		val actualJsonKeys = CONFIG_PREF_FIELDS.mapNotNull { it.jsonKey }

		// Then
		assertEquals(appConfigProperties.size, CONFIG_PREF_FIELDS.size)
		assertEquals(actualSpKeys.size, actualSpKeys.toSet().size)
		assertEquals(actualJsonKeys.size, actualJsonKeys.toSet().size)
	}
}
