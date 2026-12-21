package com.renwixx.trueadblocker.data

import androidx.compose.runtime.Immutable
import com.renwixx.trueadblocker.engine.RuleEngine
import org.json.JSONArray
import org.json.JSONObject

val DEFAULT_BROWSER_PACKAGES = setOf(
	"com.android.chrome",
	"com.chrome.beta",
	"com.chrome.dev",
	"com.chrome.canary",
	"com.brave.browser",
	"com.brave.browser_beta",
	"org.mozilla.firefox",
	"org.mozilla.firefox_beta",
	"org.mozilla.fenix",
	"com.microsoft.emmx",
	"com.vivaldi.browser",
	"com.opera.browser",
	"com.opera.gx",
	"com.sec.android.app.sbrowser",
	"com.duckduckgo.mobile.android",
	"com.kiwibrowser.browser",
	"org.cromite.cromite",
	"mark.via.gp",
)

const val DEFAULT_TRACKING_PARAM_RULES =
	"utm_*, fbclid, gclid, dclid, gbraid, wbraid, msclkid, yclid, ymclid, _openstat, " +
		"igshid, igsh, mc_cid, mc_eid, mkt_tok, _hsenc, _hsmi, vero_id, oly_enc_id, oly_anon_id, " +
		"rb_clickid, s_kwcid, wickedid, twclid, ttclid, li_fat_id, epik, spm, scm, si"

const val BLOCKED_DNS_ZERO_IP = 0
const val BLOCKED_DNS_NXDOMAIN = 1
const val BLOCKED_DNS_NODATA = 2

const val L3_MODE_AUTO = 0
const val L3_MODE_ALWAYS = 1
const val L3_MODE_OFF = 2

const val THEME_OLED = 0
const val THEME_DARK = 1
const val THEME_LIGHT = 2

@Immutable
data class ProxyProfile(
	val id: String,
	val name: String,
	val isEnabled: Boolean = true,
	val type: String = "SOCKS5",
	val host: String,
	val port: Int,
	val username: String = "",
	val password: String = "",
	val isRemoteDns: Boolean = true,
	val isUdpRelay: Boolean = true,
	val isBlockUdpFallback: Boolean = true,
	val isAllApps: Boolean = false,
	val appPackages: Set<String> = emptySet(),
	val hostFilter: String = "*",
	val portFilter: String = "*",
) {
	fun toJson(): JSONObject {
		return JSONObject().apply {
			put("id", id)
			put("name", name)
			put("isEnabled", isEnabled)
			put("type", type)
			put("host", host)
			put("port", port)
			put("username", username)
			put("password", password)
			put("isRemoteDns", isRemoteDns)
			put("isUdpRelay", isUdpRelay)
			put("isBlockUdpFallback", isBlockUdpFallback)
			put("isAllApps", isAllApps)
			put("appPackages", JSONArray(appPackages.toList()))
			put("hostFilter", hostFilter)
			put("portFilter", portFilter)
		}
	}

	companion object {
		fun fromJson(o: JSONObject): ProxyProfile {
			val pkgs = HashSet<String>()
			o.optJSONArray("appPackages")?.let { arr ->
				for (i in 0 until arr.length())
					pkgs.add(arr.getString(i))
			}
			return ProxyProfile(
				id = o.optString("id", "proxy_${System.currentTimeMillis()}"),
				name = o.optString("name", "SOCKS5 Proxy"),
				isEnabled = o.optBoolean("isEnabled", true),
				type = o.optString("type", "SOCKS5"),
				host = o.optString("host", "127.0.0.1"),
				port = o.optInt("port", 1080).coerceIn(1, 65535),
				username = o.optString("username", ""),
				password = o.optString("password", ""),
				isRemoteDns = o.optBoolean("isRemoteDns", true),
				isUdpRelay = o.optBoolean("isUdpRelay", true),
				isBlockUdpFallback = o.optBoolean("isBlockUdpFallback", true),
				isAllApps = o.optBoolean("isAllApps", false),
				appPackages = pkgs,
				hostFilter = o.optString("hostFilter", "*"),
				portFilter = o.optString("portFilter", "*"),
			)
		}
	}
}

data class DnsPreset(
	val key: String,
	val name: String,
	val primaryIp: String,
	val secondaryIp: String,
	val dohUrl: String,
)

val DNS_PRESETS = listOf(
	DnsPreset("cloudflare", "Cloudflare", "1.1.1.1", "1.0.0.1", "https://cloudflare-dns.com/dns-query"),
	DnsPreset("google", "Google Public DNS", "8.8.8.8", "8.8.4.4", "https://dns.google/dns-query"),
	DnsPreset("quad9", "Quad9 Security", "9.9.9.9", "149.112.112.112", "https://dns.quad9.net/dns-query"),
	DnsPreset("adguard_unfiltered", "AdGuard Unfiltered", "94.140.14.140", "94.140.14.141", "https://unfiltered.adguard-dns.com/dns-query"),
	DnsPreset("mullvad", "Mullvad DNS", "194.242.2.2", "194.242.2.3", "https://dns.mullvad.net/dns-query"),
)

data class AppConfig(
	val isVpnDesired: Boolean = false,
	val isStartOnBoot: Boolean = false,
	val snoozeUntilMs: Long = 0L,
	val isHttpsFiltering: Boolean = false,
	val isStripHttpsDnsRecord: Boolean = true,
	val isCnameUncloaking: Boolean = true,
	val maxCnameDepth: Int = 8,
	val isRemoveTrackParams: Boolean = true,
	val trackedParamRules: String = DEFAULT_TRACKING_PARAM_RULES,
	val trackParamDisabledDomains: Set<String> = emptySet(),
	val trackParamExceptions: Map<String, Set<String>> = emptyMap(),
	val isCosmeticFiltering: Boolean = true,
	val maxGenericCosmeticSelectors: Int = 1200,
	val customCosmeticCss: String = "",
	val cosmeticDisabledDomains: Set<String> = emptySet(),
	val cosmeticGenericDisabledDomains: Set<String> = emptySet(),
	val cosmeticSelectorExceptions: Map<String, Set<String>> = emptyMap(),
	val customDomainCosmeticSelectors: Map<String, Set<String>> = emptyMap(),
	val isUseDoh: Boolean = false,
	val isStrictDoh: Boolean = false,
	val dnsPresetKey: String = "cloudflare",
	val customDnsIp: String = "1.1.1.1",
	val customSecondaryDnsIp: String = "",
	val customDohUrl: String = "https://cloudflare-dns.com/dns-query",
	val isWifiProtection: Boolean = true,
	val isMobileProtection: Boolean = true,
	val isWifiUseDoh: Boolean = false,
	val isMobileUseDoh: Boolean = false,
	val isWifiCustomOverride: Boolean = false,
	val isMobileCustomOverride: Boolean = false,
	val wifiDnsIp: String = "1.1.1.1",
	val wifiSecondaryDnsIp: String = "",
	val wifiDohUrl: String = "",
	val mobileDnsIp: String = "1.1.1.1",
	val mobileSecondaryDnsIp: String = "",
	val mobileDohUrl: String = "",
	val isRawLoggingEnabled: Boolean = true,
	val maxAggEntries: Int = 500_000,
	val maxRawEntries: Int = 50_000,
	val logFlushIntervalMs: Int = 350,
	val logMaxBatchSize: Int = 512,
	val accentArgb: Int = 0xFF2979FF.toInt(),
	val themeMode: Int = THEME_OLED,
	val languageCode: String = "system",
	val isAutoUpdateLists: Boolean = true,
	val autoUpdateIntervalHours: Int = 24,
	val lastAutoSyncMs: Long = 0L,
	val isAutoCheckUpdates: Boolean = true,
	val lastUpdateCheckMs: Long = 0L,
	val lastNotifiedUpdateKey: String = "",
	val vpnClientIp: String = "10.111.222.2",
	val vpnDnsIp: String = "10.111.222.1",
	val vpnMtu: Int = 1500,
	val dnsWorkerThreads: Int = 12,
	val l3RoutingMode: Int = L3_MODE_AUTO,
	val isBlockIpv6: Boolean = false,
	val dnsCacheSize: Int = 2048,
	val dnsCacheTtlSec: Int = 90,
	val blockedDnsMode: Int = BLOCKED_DNS_ZERO_IP,
	val upstreamDnsTimeoutMs: Int = 3500,
	val proxyConnectTimeoutMs: Int = 10_000,
	val proxyReadTimeoutMs: Int = 20_000,
	val leafCertValidityDays: Int = 89,
	val bypassedApps: Set<String> = emptySet(),
	val httpsInspectedApps: Set<String> = DEFAULT_BROWSER_PACKAGES,
	val firewallWifiApps: Set<String> = emptySet(),
	val firewallMobileApps: Set<String> = emptySet(),
	val proxies: List<ProxyProfile> = emptyList(),
) {
	fun isAppBypassed(pkg: String): Boolean {
		return pkg.isNotEmpty() && bypassedApps.contains(pkg)
	}

	fun isCosmeticDisabledForHost(rawHost: String): Boolean {
		return matchesHostOrParent(rawHost, cosmeticDisabledDomains)
	}

	fun isCosmeticGenericDisabledForHost(rawHost: String): Boolean {
		return matchesHostOrParent(rawHost, cosmeticGenericDisabledDomains)
	}

	fun isTrackParamDisabledForHost(rawHost: String): Boolean {
		return matchesHostOrParent(rawHost, trackParamDisabledDomains)
	}

	fun excludedTrackParamsForHost(rawHost: String): Set<String> {
		if (trackParamExceptions.isEmpty())
			return emptySet()
		val out = HashSet<String>()
		trackParamExceptions["*"]?.forEach { out.add(it.lowercase()) }
		val host = rawHost.trim().lowercase().trimEnd('.')
		RuleEngine.forEachHostAndParent(host) { zone ->
			trackParamExceptions[zone]?.forEach { out.add(it.lowercase()) }
		}
		return out
	}

	fun matchesHostOrParent(rawHost: String, domains: Set<String>): Boolean {
		return RuleEngine.matchesHostOrParent(rawHost, domains)
	}

	fun hasActiveUpstreamProxy(): Boolean {
		return proxies.any { it.isEnabled && it.host.isNotBlank() && (it.isAllApps || it.appPackages.isNotEmpty()) }
	}

	fun isAppFirewalled(pkg: String, isOnWifi: Boolean, isOnMobile: Boolean): Boolean {
		if (pkg.isEmpty() || bypassedApps.contains(pkg))
			return false
		if (isOnWifi && firewallWifiApps.contains(pkg))
			return true
		if (isOnMobile && firewallMobileApps.contains(pkg))
			return true
		if (!isOnWifi && !isOnMobile && firewallWifiApps.contains(pkg) && firewallMobileApps.contains(pkg))
			return true

		return false
	}

	fun shouldEnableFullL3Capture(isOnWifi: Boolean = true, isOnMobile: Boolean = true): Boolean {
		if (l3RoutingMode == L3_MODE_ALWAYS)
			return true
		if (l3RoutingMode == L3_MODE_OFF)
			return false

		val hasFirewall = when {
			isOnWifi -> firewallWifiApps.any { !bypassedApps.contains(it) }
			isOnMobile -> firewallMobileApps.any { !bypassedApps.contains(it) }
			else -> (firewallWifiApps + firewallMobileApps).any { !bypassedApps.contains(it) }
		}

		return hasFirewall || hasActiveUpstreamProxy()
	}

	fun activeDnsServers(isOnWifi: Boolean, isOnMobile: Boolean): Pair<String, String> {
		if (isOnWifi && isWifiCustomOverride && wifiDnsIp.isNotBlank())
			return wifiDnsIp.trim() to wifiSecondaryDnsIp.trim()
		if (isOnMobile && isMobileCustomOverride && mobileDnsIp.isNotBlank())
			return mobileDnsIp.trim() to mobileSecondaryDnsIp.trim()
		if (dnsPresetKey == "custom" && customDnsIp.isNotBlank())
			return customDnsIp.trim() to customSecondaryDnsIp.trim()

		val preset = DNS_PRESETS.firstOrNull { it.key == dnsPresetKey } ?: DNS_PRESETS.first()

		return preset.primaryIp to preset.secondaryIp
	}

	fun activeDohEndpoint(isOnWifi: Boolean, isOnMobile: Boolean): String? {
		if (isOnWifi && isWifiCustomOverride) {
			if (!isWifiUseDoh)
				return null
			if (wifiDohUrl.startsWith("https://"))
				return wifiDohUrl.trim()
		} else if (isOnMobile && isMobileCustomOverride) {
			if (!isMobileUseDoh)
				return null
			if (mobileDohUrl.startsWith("https://"))
				return mobileDohUrl.trim()
		} else if (!isUseDoh) {
			return null
		}

		if (dnsPresetKey == "custom" && customDohUrl.startsWith("https://"))
			return customDohUrl.trim()

		val preset = DNS_PRESETS.firstOrNull { it.key == dnsPresetKey } ?: DNS_PRESETS.first()

		return preset.dohUrl
	}

	fun sanitized(): AppConfig {
		val clampedTheme = themeMode.coerceIn(THEME_OLED, THEME_LIGHT)
		return copy(
			themeMode = clampedTheme,
			maxCnameDepth = maxCnameDepth.coerceIn(1, 16),
			maxGenericCosmeticSelectors = maxGenericCosmeticSelectors.coerceIn(50, 5000),
			maxAggEntries = maxAggEntries.coerceIn(10_000, 2_000_000),
			maxRawEntries = maxRawEntries.coerceIn(1000, 500_000),
			logFlushIntervalMs = logFlushIntervalMs.coerceIn(50, 5000),
			logMaxBatchSize = logMaxBatchSize.coerceIn(32, 4096),
			autoUpdateIntervalHours = autoUpdateIntervalHours.coerceIn(1, 720),
			vpnMtu = vpnMtu.coerceIn(1280, 9000),
			dnsWorkerThreads = dnsWorkerThreads.coerceIn(2, 32),
			l3RoutingMode = l3RoutingMode.coerceIn(0, 2),
			dnsCacheSize = dnsCacheSize.coerceIn(64, 16384),
			dnsCacheTtlSec = dnsCacheTtlSec.coerceIn(5, 3600),
			blockedDnsMode = blockedDnsMode.coerceIn(0, 2),
			upstreamDnsTimeoutMs = upstreamDnsTimeoutMs.coerceIn(500, 15_000),
			proxyConnectTimeoutMs = proxyConnectTimeoutMs.coerceIn(1000, 30_000),
			proxyReadTimeoutMs = proxyReadTimeoutMs.coerceIn(2000, 60_000),
			leafCertValidityDays = leafCertValidityDays.coerceIn(1, 397),
		)
	}
}
