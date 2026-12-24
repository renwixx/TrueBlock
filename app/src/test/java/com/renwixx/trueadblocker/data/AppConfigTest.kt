package com.renwixx.trueadblocker.data

import com.renwixx.trueadblocker.engine.BUILTIN_BLOCKLISTS
import com.renwixx.trueadblocker.engine.REMOVED_BLOCKLIST_IDS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppConfigTest {
	@Test
	fun hasActiveUpstreamProxy_disabledBlankHostOrEmptyApps_returnsFalse() {
		// Given
		val disabledProxy = createProxy(isEnabled = false, isAllApps = true)
		val blankHostProxy = createProxy(host = "   ", isAllApps = true)
		val emptyAppsProxy = createProxy(isAllApps = false, appPackages = emptySet())
		val config = AppConfig(proxies = listOf(disabledProxy, blankHostProxy, emptyAppsProxy))

		// When
		val actualHasActive = config.hasActiveUpstreamProxy()

		// Then
		assertFalse(actualHasActive)
	}

	@Test
	fun hasActiveUpstreamProxy_enabledAllAppsProxy_returnsTrue() {
		// Given
		val config = AppConfig(proxies = listOf(createProxy(isEnabled = true, isAllApps = true)))

		// When
		val actualHasActive = config.hasActiveUpstreamProxy()

		// Then
		assertTrue(actualHasActive)
	}

	@Test
	fun hasActiveUpstreamProxy_enabledAppScopedProxy_returnsTrue() {
		// Given
		val config = AppConfig(
			proxies = listOf(createProxy(isEnabled = true, isAllApps = false, appPackages = setOf("com.app")))
		)

		// When
		val actualHasActive = config.hasActiveUpstreamProxy()

		// Then
		assertTrue(actualHasActive)
	}

	@Test
	fun isAppBypassed_blankPackage_returnsFalse() {
		// Given
		val config = AppConfig(bypassedApps = setOf("com.bypass"))

		// When
		val actualBypassed = config.isAppBypassed("")

		// Then
		assertFalse(actualBypassed)
	}

	@Test
	fun isAppBypassed_listedPackage_returnsTrue() {
		// Given
		val config = AppConfig(bypassedApps = setOf("com.bypass"))

		// When
		val actualBypassed = config.isAppBypassed("com.bypass")

		// Then
		assertTrue(actualBypassed)
	}

	@Test
	fun isAppBypassed_unlistedPackage_returnsFalse() {
		// Given
		val config = AppConfig(bypassedApps = setOf("com.bypass"))

		// When
		val actualBypassed = config.isAppBypassed("com.other")

		// Then
		assertFalse(actualBypassed)
	}

	@Test
	fun isAppFirewalled_bypassedApp_returnsFalseEvenWhenInFirewallLists() {
		// Given
		val config = AppConfig(
			bypassedApps = setOf("com.bypass"),
			firewallWifiApps = setOf("com.bypass"),
			firewallMobileApps = setOf("com.bypass"),
		)

		// When
		val actualFirewalled = config.isAppFirewalled("com.bypass", isOnWifi = true, isOnMobile = true)

		// Then
		assertFalse(actualFirewalled)
	}

	@Test
	fun isAppFirewalled_emptyPackage_returnsFalse() {
		// Given
		val config = AppConfig(firewallWifiApps = setOf("com.wifi.only"))

		// When
		val actualFirewalled = config.isAppFirewalled("", isOnWifi = true, isOnMobile = true)

		// Then
		assertFalse(actualFirewalled)
	}

	@Test
	fun isAppFirewalled_wifiOnlyAppOnWifi_returnsTrue() {
		// Given
		val config = AppConfig(firewallWifiApps = setOf("com.wifi.only"))

		// When
		val actualFirewalled = config.isAppFirewalled("com.wifi.only", isOnWifi = true, isOnMobile = false)

		// Then
		assertTrue(actualFirewalled)
	}

	@Test
	fun isAppFirewalled_wifiOnlyAppOnMobile_returnsFalse() {
		// Given
		val config = AppConfig(firewallWifiApps = setOf("com.wifi.only"))

		// When
		val actualFirewalled = config.isAppFirewalled("com.wifi.only", isOnWifi = false, isOnMobile = true)

		// Then
		assertFalse(actualFirewalled)
	}

	@Test
	fun isAppFirewalled_mobileOnlyAppOnMobile_returnsTrue() {
		// Given
		val config = AppConfig(firewallMobileApps = setOf("com.mobile.only"))

		// When
		val actualFirewalled = config.isAppFirewalled("com.mobile.only", isOnWifi = false, isOnMobile = true)

		// Then
		assertTrue(actualFirewalled)
	}

	@Test
	fun isAppFirewalled_unknownTransportWithAppInBothLists_returnsTrue() {
		// Given
		val config = AppConfig(
			firewallWifiApps = setOf("com.both"),
			firewallMobileApps = setOf("com.both"),
		)

		// When
		val actualFirewalled = config.isAppFirewalled("com.both", isOnWifi = false, isOnMobile = false)

		// Then
		assertTrue(actualFirewalled)
	}

	@Test
	fun isAppFirewalled_unknownTransportWithAppOnlyInWifiList_returnsFalse() {
		// Given
		val config = AppConfig(firewallWifiApps = setOf("com.wifi.only"))

		// When
		val actualFirewalled = config.isAppFirewalled("com.wifi.only", isOnWifi = false, isOnMobile = false)

		// Then
		assertFalse(actualFirewalled)
	}

	@Test
	fun shouldEnableFullL3Capture_alwaysMode_returnsTrue() {
		// Given
		val config = AppConfig(l3RoutingMode = L3_MODE_ALWAYS)

		// When
		val actualEnabled = config.shouldEnableFullL3Capture(isOnWifi = false, isOnMobile = false)

		// Then
		assertTrue(actualEnabled)
	}

	@Test
	fun shouldEnableFullL3Capture_offModeWithActiveProxy_returnsFalse() {
		// Given
		val config = AppConfig(
			l3RoutingMode = L3_MODE_OFF,
			proxies = listOf(createProxy(isEnabled = true, isAllApps = true)),
		)

		// When
		val actualEnabled = config.shouldEnableFullL3Capture(isOnWifi = true, isOnMobile = true)

		// Then
		assertFalse(actualEnabled)
	}

	@Test
	fun shouldEnableFullL3Capture_autoModeWithOnlyBypassedFirewalledApp_returnsFalse() {
		// Given
		val config = AppConfig(
			l3RoutingMode = L3_MODE_AUTO,
			bypassedApps = setOf("com.bypass"),
			firewallWifiApps = setOf("com.bypass"),
		)

		// When
		val actualEnabled = config.shouldEnableFullL3Capture(isOnWifi = true, isOnMobile = false)

		// Then
		assertFalse(actualEnabled)
	}

	@Test
	fun shouldEnableFullL3Capture_autoModeWithWifiFirewallOnWifi_returnsTrue() {
		// Given
		val config = AppConfig(
			l3RoutingMode = L3_MODE_AUTO,
			firewallWifiApps = setOf("com.wifi"),
		)

		// When
		val actualEnabled = config.shouldEnableFullL3Capture(isOnWifi = true, isOnMobile = false)

		// Then
		assertTrue(actualEnabled)
	}

	@Test
	fun shouldEnableFullL3Capture_autoModeWithWifiFirewallOnMobile_returnsFalse() {
		// Given
		val config = AppConfig(
			l3RoutingMode = L3_MODE_AUTO,
			firewallWifiApps = setOf("com.wifi"),
		)

		// When
		val actualEnabled = config.shouldEnableFullL3Capture(isOnWifi = false, isOnMobile = true)

		// Then
		assertFalse(actualEnabled)
	}

	@Test
	fun shouldEnableFullL3Capture_autoModeUnknownTransportWithMobileFirewall_returnsTrue() {
		// Given
		val config = AppConfig(
			l3RoutingMode = L3_MODE_AUTO,
			firewallMobileApps = setOf("com.mob"),
		)

		// When
		val actualEnabled = config.shouldEnableFullL3Capture(isOnWifi = false, isOnMobile = false)

		// Then
		assertTrue(actualEnabled)
	}

	@Test
	fun shouldEnableFullL3Capture_autoModeWithActiveProxy_returnsTrue() {
		// Given
		val config = AppConfig(
			l3RoutingMode = L3_MODE_AUTO,
			proxies = listOf(createProxy(isEnabled = true, isAllApps = true)),
		)

		// When
		val actualEnabled = config.shouldEnableFullL3Capture(isOnWifi = false, isOnMobile = false)

		// Then
		assertTrue(actualEnabled)
	}

	@Test
	fun activeDnsServers_wifiOverrideEnabledOnWifi_returnsWifiDnsPair() {
		// Given
		val config = createCustomNetworkConfig()

		// When
		val actualPair = config.activeDnsServers(isOnWifi = true, isOnMobile = false)

		// Then
		val expectedPair = "192.168.1.1" to ""
		assertEquals(expectedPair, actualPair)
	}

	@Test
	fun activeDnsServers_mobileOverrideEnabledOnMobile_returnsMobileDnsPair() {
		// Given
		val config = createCustomNetworkConfig()

		// When
		val actualPair = config.activeDnsServers(isOnWifi = false, isOnMobile = true)

		// Then
		val expectedPair = "10.0.0.53" to "10.0.0.54"
		assertEquals(expectedPair, actualPair)
	}

	@Test
	fun activeDnsServers_customPresetWithoutTransportOverride_returnsCustomDnsPair() {
		// Given
		val config = createCustomNetworkConfig()

		// When
		val actualPair = config.activeDnsServers(isOnWifi = false, isOnMobile = false)

		// Then
		val expectedPair = "9.9.9.9" to ""
		assertEquals(expectedPair, actualPair)
	}

	@Test
	fun activeDnsServers_knownPresetQuad9_returnsQuad9Servers() {
		// Given
		val config = AppConfig(dnsPresetKey = "quad9")

		// When
		val actualPair = config.activeDnsServers(isOnWifi = false, isOnMobile = false)

		// Then
		val expectedPair = "9.9.9.9" to "149.112.112.112"
		assertEquals(expectedPair, actualPair)
	}

	@Test
	fun activeDnsServers_unknownPresetKey_fallsBackToCloudflare() {
		// Given
		val config = AppConfig(dnsPresetKey = "nonexistent")

		// When
		val actualPair = config.activeDnsServers(isOnWifi = false, isOnMobile = false)

		// Then
		val expectedPair = "1.1.1.1" to "1.0.0.1"
		assertEquals(expectedPair, actualPair)
	}

	@Test
	fun activeDohEndpoint_wifiOverrideWithDohEnabled_returnsWifiDohUrl() {
		// Given
		val config = createCustomNetworkConfig()

		// When
		val actualUrl = config.activeDohEndpoint(isOnWifi = true, isOnMobile = false)

		// Then
		val expectedUrl = "https://wifi.doh.test/dns-query"
		assertEquals(expectedUrl, actualUrl)
	}

	@Test
	fun activeDohEndpoint_mobileOverrideWithDohDisabled_returnsNull() {
		// Given
		val config = createCustomNetworkConfig()

		// When
		val actualUrl = config.activeDohEndpoint(isOnWifi = false, isOnMobile = true)

		// Then
		assertNull(actualUrl)
	}

	@Test
	fun activeDohEndpoint_customPresetWithHttpsDohUrl_returnsCustomDohUrl() {
		// Given
		val config = createCustomNetworkConfig()

		// When
		val actualUrl = config.activeDohEndpoint(isOnWifi = false, isOnMobile = false)

		// Then
		val expectedUrl = "https://custom.doh.test/dns-query"
		assertEquals(expectedUrl, actualUrl)
	}

	@Test
	fun activeDohEndpoint_knownPresetQuad9WithDohEnabled_returnsQuad9DohUrl() {
		// Given
		val config = AppConfig(dnsPresetKey = "quad9", isUseDoh = true)

		// When
		val actualUrl = config.activeDohEndpoint(isOnWifi = false, isOnMobile = false)

		// Then
		val expectedUrl = "https://dns.quad9.net/dns-query"
		assertEquals(expectedUrl, actualUrl)
	}

	@Test
	fun activeDohEndpoint_unknownPresetWithDohEnabled_fallsBackToCloudflareDoh() {
		// Given
		val config = AppConfig(dnsPresetKey = "nonexistent", isUseDoh = true)

		// When
		val actualUrl = config.activeDohEndpoint(isOnWifi = false, isOnMobile = false)

		// Then
		val expectedUrl = "https://cloudflare-dns.com/dns-query"
		assertEquals(expectedUrl, actualUrl)
	}

	@Test
	fun activeDohEndpoint_insecureHttpCustomDohUrl_fallsBackToCloudflareDoh() {
		// Given
		val config = AppConfig(
			dnsPresetKey = "custom",
			customDohUrl = "http://plain.example/dns",
			isUseDoh = true,
		)

		// When
		val actualUrl = config.activeDohEndpoint(isOnWifi = false, isOnMobile = false)

		// Then
		val expectedUrl = "https://cloudflare-dns.com/dns-query"
		assertEquals(expectedUrl, actualUrl)
	}

	@Test
	fun activeDohEndpoint_dohDisabled_returnsNull() {
		// Given
		val config = AppConfig(isUseDoh = false)

		// When
		val actualUrl = config.activeDohEndpoint(isOnWifi = false, isOnMobile = false)

		// Then
		assertNull(actualUrl)
	}

	@Test
	fun sanitized_belowMinimumBounds_clampsAllFieldsToLowerBounds() {
		// Given
		val rawConfig = AppConfig(
			themeMode = -5,
			maxCnameDepth = 0,
			maxGenericCosmeticSelectors = 1,
			maxAggEntries = 1,
			maxRawEntries = 1,
			logFlushIntervalMs = 1,
			logMaxBatchSize = 1,
			autoUpdateIntervalHours = 0,
			vpnMtu = 500,
			dnsWorkerThreads = 0,
			l3RoutingMode = -1,
			dnsCacheSize = 1,
			dnsCacheTtlSec = 0,
			blockedDnsMode = -2,
			upstreamDnsTimeoutMs = 10,
			proxyConnectTimeoutMs = 10,
			proxyReadTimeoutMs = 10,
			leafCertValidityDays = 0,
		)

		// When
		val actualConfig = rawConfig.sanitized()

		// Then
		assertEquals(THEME_OLED, actualConfig.themeMode)
		assertEquals(1, actualConfig.maxCnameDepth)
		assertEquals(50, actualConfig.maxGenericCosmeticSelectors)
		assertEquals(10_000, actualConfig.maxAggEntries)
		assertEquals(1000, actualConfig.maxRawEntries)
		assertEquals(50, actualConfig.logFlushIntervalMs)
		assertEquals(32, actualConfig.logMaxBatchSize)
		assertEquals(1, actualConfig.autoUpdateIntervalHours)
		assertEquals(1280, actualConfig.vpnMtu)
		assertEquals(2, actualConfig.dnsWorkerThreads)
		assertEquals(0, actualConfig.l3RoutingMode)
		assertEquals(64, actualConfig.dnsCacheSize)
		assertEquals(5, actualConfig.dnsCacheTtlSec)
		assertEquals(0, actualConfig.blockedDnsMode)
		assertEquals(500, actualConfig.upstreamDnsTimeoutMs)
		assertEquals(1000, actualConfig.proxyConnectTimeoutMs)
		assertEquals(2000, actualConfig.proxyReadTimeoutMs)
		assertEquals(1, actualConfig.leafCertValidityDays)
	}

	@Test
	fun sanitized_aboveMaximumBounds_clampsAllFieldsToUpperBounds() {
		// Given
		val rawConfig = AppConfig(
			themeMode = 99,
			maxCnameDepth = 99,
			maxGenericCosmeticSelectors = 99_999,
			maxAggEntries = 99_999_999,
			maxRawEntries = 99_999_999,
			logFlushIntervalMs = 99_999,
			logMaxBatchSize = 99_999,
			autoUpdateIntervalHours = 99_999,
			vpnMtu = 99_999,
			dnsWorkerThreads = 999,
			l3RoutingMode = 99,
			dnsCacheSize = 99_999,
			dnsCacheTtlSec = 99_999,
			blockedDnsMode = 99,
			upstreamDnsTimeoutMs = 99_999,
			proxyConnectTimeoutMs = 99_999,
			proxyReadTimeoutMs = 99_999,
			leafCertValidityDays = 999,
		)

		// When
		val actualConfig = rawConfig.sanitized()

		// Then
		assertEquals(THEME_LIGHT, actualConfig.themeMode)
		assertEquals(16, actualConfig.maxCnameDepth)
		assertEquals(5000, actualConfig.maxGenericCosmeticSelectors)
		assertEquals(2_000_000, actualConfig.maxAggEntries)
		assertEquals(500_000, actualConfig.maxRawEntries)
		assertEquals(5000, actualConfig.logFlushIntervalMs)
		assertEquals(4096, actualConfig.logMaxBatchSize)
		assertEquals(720, actualConfig.autoUpdateIntervalHours)
		assertEquals(9000, actualConfig.vpnMtu)
		assertEquals(32, actualConfig.dnsWorkerThreads)
		assertEquals(2, actualConfig.l3RoutingMode)
		assertEquals(16384, actualConfig.dnsCacheSize)
		assertEquals(3600, actualConfig.dnsCacheTtlSec)
		assertEquals(2, actualConfig.blockedDnsMode)
		assertEquals(15_000, actualConfig.upstreamDnsTimeoutMs)
		assertEquals(30_000, actualConfig.proxyConnectTimeoutMs)
		assertEquals(60_000, actualConfig.proxyReadTimeoutMs)
		assertEquals(397, actualConfig.leafCertValidityDays)
	}

	@Test
	fun excludedTrackParamsForHost_parentDomainAndGlobalExceptions_mergesBothSets() {
		// Given
		val config = AppConfig(
			trackParamExceptions = mapOf(
				"video.example.com" to setOf("SI"),
				"*" to setOf("Ref"),
			),
		)

		// When
		val actualExcluded = config.excludedTrackParamsForHost("cdn.video.example.com")

		// Then
		val expectedExcluded = setOf("si", "ref")
		assertEquals(expectedExcluded, actualExcluded)
	}

	@Test
	fun excludedTrackParamsForHost_unrelatedDomain_returnsGlobalExceptionsOnly() {
		// Given
		val config = AppConfig(
			trackParamExceptions = mapOf(
				"video.example.com" to setOf("si"),
				"*" to setOf("ref"),
			),
		)

		// When
		val actualExcluded = config.excludedTrackParamsForHost("other.org")

		// Then
		val expectedExcluded = setOf("ref")
		assertEquals(expectedExcluded, actualExcluded)
	}

	@Test
	fun isTrackParamDisabledForHost_subdomainOfDisabledDomain_returnsTrue() {
		// Given
		val config = AppConfig(trackParamDisabledDomains = setOf("shop.example.com"))

		// When
		val actualDisabled = config.isTrackParamDisabledForHost("m.shop.example.com")

		// Then
		assertTrue(actualDisabled)
	}

	@Test
	fun backupSectionsHasAnySelected_singleSectionEnabled_returnsTrue() {
		// Given
		val sections = BackupSections(
			isGeneralConfig = false,
			isDnsAndNetworks = false,
			isAppsAndProxies = false,
			isCustomRules = true,
			isBlocklists = false,
		)

		// When
		val actualSelected = sections.hasAnySelected

		// Then
		assertTrue(actualSelected)
	}

	@Test
	fun backupSectionsHasAnySelected_allSectionsDisabled_returnsFalse() {
		// Given
		val sections = BackupSections(
			isGeneralConfig = false,
			isDnsAndNetworks = false,
			isAppsAndProxies = false,
			isCustomRules = false,
			isBlocklists = false,
		)

		// When
		val actualSelected = sections.hasAnySelected

		// Then
		assertFalse(actualSelected)
	}

	@Test
	fun escapeSqlLike_emptyString_returnsEmpty() {
		// Given-When
		val actualEscaped = escapeSqlLike("")

		// Then
		assertEquals("", actualEscaped)
	}

	@Test
	fun escapeSqlLike_specialWildcardsAndBackslash_escapesAllSpecialCharacters() {
		// Given-When
		val actualEscaped = escapeSqlLike("utm_source%20\\x")

		// Then
		val expectedEscaped = "utm\\_source\\%20\\\\x"
		assertEquals(expectedEscaped, actualEscaped)
	}

	@Test
	fun encodeAppPackages_unsortedWithSystemDnsAndDuplicates_returnsSortedUniqueCsv() {
		// Given
		val packages = listOf("com.pinned.app", "System DNS", "com.other.app", "com.pinned.app", "  ")

		// When
		val actualEncoded = CustomRule.encodeAppPackages(packages)

		// Then
		val expectedEncoded = "com.other.app,com.pinned.app"
		assertEquals(expectedEncoded, actualEncoded)
	}

	@Test
	fun sanitizeBlocklistId_pathTraversalInput_stripsSlashesAndDots() {
		// Given-When
		val actualId = sanitizeBlocklistId("../../etc/passwd")

		// Then
		assertEquals("etc_passwd", actualId)
	}

	@Test
	fun sanitizeBlocklistId_onlySpecialCharacters_returnsEmptyString() {
		// Given-When
		val actualId = sanitizeBlocklistId("///...___")

		// Then
		assertEquals("", actualId)
	}

	@Test
	fun sanitizeBlocklistId_longerThan64Chars_truncatesTo64Chars() {
		// Given
		val longId = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"

		// When
		val actualId = sanitizeBlocklistId(longId)

		// Then
		assertEquals(64, actualId.length)
	}

	@Test
	fun builtinBlocklists_allEntries_haveUniquePreSanitizedIdsHttpsUrlsAndNonBlankMetadata() {
		// Given-When
		val actualIds = BUILTIN_BLOCKLISTS.map { it.id }

		// Then
		assertEquals(actualIds.size, actualIds.toSet().size)
		assertTrue(BUILTIN_BLOCKLISTS.all { it.id == sanitizeBlocklistId(it.id) })
		assertTrue(BUILTIN_BLOCKLISTS.all { it.url.startsWith("https://") })
		assertTrue(BUILTIN_BLOCKLISTS.all { it.title.isNotBlank() })
		assertTrue(BUILTIN_BLOCKLISTS.all { it.category.isNotBlank() })
		assertTrue(BUILTIN_BLOCKLISTS.none { REMOVED_BLOCKLIST_IDS.contains(it.id) })
	}

	private fun createProxy(
		isEnabled: Boolean = true,
		host: String = "127.0.0.1",
		isAllApps: Boolean = true,
		appPackages: Set<String> = emptySet(),
	): ProxyProfile {
		return ProxyProfile(
			id = "p1",
			name = "P1",
			isEnabled = isEnabled,
			host = host,
			port = 1080,
			isAllApps = isAllApps,
			appPackages = appPackages,
		)
	}

	private fun createCustomNetworkConfig(): AppConfig {
		return AppConfig(
			dnsPresetKey = "custom",
			customDnsIp = "9.9.9.9",
			customSecondaryDnsIp = "",
			isUseDoh = true,
			customDohUrl = "https://custom.doh.test/dns-query",
			isWifiCustomOverride = true,
			wifiDnsIp = "192.168.1.1",
			wifiSecondaryDnsIp = "",
			isWifiUseDoh = true,
			wifiDohUrl = "https://wifi.doh.test/dns-query",
			isMobileCustomOverride = true,
			mobileDnsIp = "10.0.0.53",
			mobileSecondaryDnsIp = "10.0.0.54",
			isMobileUseDoh = false,
		)
	}
}
