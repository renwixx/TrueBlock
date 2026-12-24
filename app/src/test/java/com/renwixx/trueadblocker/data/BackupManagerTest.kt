package com.renwixx.trueadblocker.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class BackupManagerTest {
	private lateinit var ctx: Context
	private lateinit var db: AppDatabase
	private lateinit var prefs: AppPrefs

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
		ctx.getSharedPreferences("true_adblocker_prefs", Context.MODE_PRIVATE).edit().clear().commit()
		db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
			.allowMainThreadQueries()
			.build()
		prefs = AppPrefs(ctx)
	}

	@After
	fun tearDown() {
		db.close()
	}

	@Test
	fun inspectBackupContent_exportedFullJson_detectsAllSectionsAndCounts() = runBlocking {
		// Given
		val proxy = ProxyProfile(id = "px1", name = "PX", host = "127.0.0.1", port = 1080, isAllApps = true)
		prefs.update {
			it.copy(
				themeMode = THEME_LIGHT,
				languageCode = "ru",
				customCosmeticCss = ".promo{display:none}",
				dnsPresetKey = "quad9",
				isUseDoh = true,
				bypassedApps = setOf("com.bypass"),
				proxies = listOf(proxy),
			)
		}
		db.ruleDao().upsert(CustomRule(pattern = "ads.example.com", matchMode = MODE_EXACT, isAllow = false, isRoute = false))
		db.blocklistDao().upsert(
			BlocklistSource("my_list", "My List", "https://example.com/list.txt", "Custom URL", "desc", isHighlight = false, isEnabled = true)
		)
		val fullJson = prefs.exportJson(db, BackupSections())

		// When
		val actualInspection = prefs.inspectBackupContent(fullJson)

		// Then
		assertFalse(actualInspection.isPlainTextRules)
		assertTrue(actualInspection.hasGeneralConfig)
		assertTrue(actualInspection.hasDnsAndNetworks)
		assertTrue(actualInspection.hasAppsAndProxies)
		assertEquals(1, actualInspection.proxyCount)
		assertTrue(actualInspection.hasCustomCss)
		assertEquals(1, actualInspection.customRulesCount)
		assertEquals(1, actualInspection.blocklistsCount)
	}

	@Test
	fun importJson_onlyDnsSectionSelected_importsOnlyDnsSettings() = runBlocking {
		// Given
		val backupJson = """
			{
				"version": 3,
				"settings": {
					"themeMode": 2,
					"dnsPresetKey": "quad9",
					"isUseDoh": true,
					"proxies": [{ "id": "px1", "name": "PX", "host": "127.0.0.1", "port": 1080, "isAllApps": true }]
				},
				"customRules": [
					{ "pattern": "ads.example.com", "matchMode": 0, "isAllow": false, "isRoute": false }
				]
			}
		""".trimIndent()
		val dnsOnly = BackupSections(
			isGeneralConfig = false,
			isDnsAndNetworks = true,
			isAppsAndProxies = false,
			isCustomRules = false,
			isBlocklists = false,
		)

		// When
		prefs.importJson(backupJson, db, dnsOnly)
		val actualConfig = prefs.state.value

		// Then
		assertEquals("quad9", actualConfig.dnsPresetKey)
		assertTrue(actualConfig.isUseDoh)
		assertEquals(THEME_OLED, actualConfig.themeMode)
		assertTrue(actualConfig.proxies.isEmpty())
		assertTrue(db.ruleDao().getAll().isEmpty())
	}

	@Test
	fun importJson_allSectionsSelected_restoresSettingsRulesBlocklistsAndCosmeticOverrides() = runBlocking {
		// Given
		val backupJson = """
			{
				"version": 3,
				"settings": {
					"themeMode": 2,
					"languageCode": "ru",
					"cosmeticDisabledDomains": ["broken.example.com"],
					"cosmeticSelectorExceptions": { "news.example.com": ["#main-modal"] },
					"customDomainCosmeticSelectors": { "news.example.com": [".floating-video"] },
					"trackParamDisabledDomains": ["shop.example.com"],
					"trackParamExceptions": { "video.example.com": ["si"], "*": ["ref"] },
					"proxies": [{ "id": "px1", "name": "PX", "host": "127.0.0.1", "port": 1080, "isAllApps": true }]
				},
				"customRules": [
					{ "pattern": "yandex.com", "matchMode": 0, "isAllow": false, "isRoute": false, "appPackages": "com.pinned.app" }
				],
				"blocklists": [
					{ "id": "my_list", "title": "My List", "url": "https://example.com/list.txt", "isEnabled": true }
				]
			}
		""".trimIndent()

		// When
		prefs.importJson(backupJson, db, BackupSections())
		val actualConfig = prefs.state.value
		val actualRules = db.ruleDao().getAll()
		val actualLists = db.blocklistDao().getAll()

		// Then
		assertEquals(THEME_LIGHT, actualConfig.themeMode)
		assertEquals("ru", actualConfig.languageCode)
		assertEquals(setOf("broken.example.com"), actualConfig.cosmeticDisabledDomains)
		assertEquals(setOf("#main-modal"), actualConfig.cosmeticSelectorExceptions["news.example.com"])
		assertEquals(setOf(".floating-video"), actualConfig.customDomainCosmeticSelectors["news.example.com"])
		assertTrue(actualConfig.isTrackParamDisabledForHost("shop.example.com"))
		assertEquals(setOf("si", "ref"), actualConfig.excludedTrackParamsForHost("video.example.com"))
		assertEquals(1, actualConfig.proxies.size)
		assertEquals(1, actualRules.size)
		assertEquals("com.pinned.app", actualRules.first().appPackages)
		assertEquals(1, actualLists.size)
		assertEquals("Custom URL", actualLists.first().category)
	}

	@Test
	fun importJson_legacyV2IsPureOledFalse_setsDarkTheme() = runBlocking {
		// Given
		val legacyV2Json = """
			{
				"version": 2,
				"settings": { "isPureOled": false }
			}
		""".trimIndent()

		// When
		prefs.importJson(legacyV2Json, db, BackupSections())

		// Then
		assertEquals(THEME_DARK, prefs.state.value.themeMode)
	}

	@Test
	fun importJson_nonHttpsBlocklistUrl_rejectsInsecureEntryAndImportsHttpsEntry() = runBlocking {
		// Given
		val backupJson = """
			{
				"version": 3,
				"blocklists": [
					{ "id": "../../evil", "title": "Evil", "url": "http://insecure.example/list.txt", "isEnabled": true },
					{ "id": "safe_https", "title": "Safe", "url": "https://secure.example/list.txt", "isEnabled": true }
				]
			}
		""".trimIndent()

		// When
		prefs.importJson(backupJson, db, BackupSections())
		val actualListIds = db.blocklistDao().getAll().map { it.id }.toSet()

		// Then
		assertFalse(actualListIds.contains("evil"))
		assertTrue(actualListIds.contains("safe_https"))
	}

	@Test
	fun inspectBackupContent_plainTextRuleList_countsOnlySupportedNetworkRules() {
		// Given
		val rawText = createSamplePlainTextRules()

		// When
		val actualInspection = prefs.inspectBackupContent(rawText)

		// Then
		assertTrue(actualInspection.isPlainTextRules)
		assertEquals(5, actualInspection.customRulesCount)
	}

	@Test
	fun importJson_plainTextRuleList_importsSupportedRulesWithCorrectModes() = runBlocking {
		// Given
		val rawText = createSamplePlainTextRules()

		// When
		prefs.importJson(rawText, db, BackupSections(isCustomRules = true))
		val actualImported = db.ruleDao().getAll()

		// Then
		assertEquals(5, actualImported.size)
		assertTrue(actualImported.any { it.pattern == "tracker.example.com" && !it.isAllow && it.matchMode == MODE_EXACT })
		assertTrue(actualImported.any { it.pattern == "allowed.site.net" && it.isAllow })
		assertTrue(actualImported.any { it.pattern == "news.com/ads/*" && it.isRoute && it.matchMode == MODE_WILDCARD })
	}

	@Test
	fun proxyProfileFromJson_explicitJsonObject_restoresAllFields() {
		// Given
		val json = JSONObject(
			"""
			{
				"id": "p_test",
				"name": "My SOCKS",
				"isEnabled": true,
				"type": "SOCKS5",
				"host": "10.0.0.2",
				"port": 1080,
				"username": "u",
				"password": "p",
				"isRemoteDns": false,
				"isUdpRelay": false,
				"isBlockUdpFallback": false,
				"isAllApps": false,
				"appPackages": ["com.a", "com.b"],
				"hostFilter": "*.example.com",
				"portFilter": "443,8443"
			}
			""".trimIndent()
		)

		// When
		val actualProfile = ProxyProfile.fromJson(json)

		// Then
		val expectedProfile = ProxyProfile(
			id = "p_test",
			name = "My SOCKS",
			isEnabled = true,
			type = "SOCKS5",
			host = "10.0.0.2",
			port = 1080,
			username = "u",
			password = "p",
			isRemoteDns = false,
			isUdpRelay = false,
			isBlockUdpFallback = false,
			isAllApps = false,
			appPackages = setOf("com.a", "com.b"),
			hostFilter = "*.example.com",
			portFilter = "443,8443",
		)
		assertEquals(expectedProfile, actualProfile)
	}

	@Test
	fun proxyProfileFromJson_outOfRangePortAndMissingHost_clampsPortAndUsesDefaultHost() {
		// Given
		val json = JSONObject("""{"port": 999999}""")

		// When
		val actualProfile = ProxyProfile.fromJson(json)

		// Then
		assertEquals(65535, actualProfile.port)
		assertEquals("127.0.0.1", actualProfile.host)
	}

	private fun createSamplePlainTextRules(): String {
		return """
			! Comment
			# Another comment
			[Adblock Plus]
			example.com##.cosmetic
			0.0.0.0 localhost
			0.0.0.0 tracker.example.com # inline comment
			127.0.0.1 ads.example.org
			||banner.site.net^
			@@||allowed.site.net^
			||news.com/ads/*
			||skip.me^${'$'}popup
			||skip2.me^${'$'}badfilter
		""".trimIndent()
	}
}
