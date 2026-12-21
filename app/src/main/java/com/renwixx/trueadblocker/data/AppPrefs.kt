package com.renwixx.trueadblocker.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

internal enum class PrefSection {
	INTERNAL,
	GENERAL,
	DNS,
	APPS,
}

internal interface PrefCodec<T> {
	fun readSp(sp: SharedPreferences, key: String, default: T): T
	fun writeSp(ed: SharedPreferences.Editor, key: String, value: T)
	fun readJson(obj: JSONObject, key: String, current: T): T
	fun writeJson(obj: JSONObject, key: String, value: T)
}

private object BoolCodec : PrefCodec<Boolean> {
	override fun readSp(sp: SharedPreferences, key: String, default: Boolean): Boolean = sp.getBoolean(key, default)
	override fun writeSp(ed: SharedPreferences.Editor, key: String, value: Boolean) { ed.putBoolean(key, value) }
	override fun readJson(obj: JSONObject, key: String, current: Boolean): Boolean = obj.optBoolean(key, current)
	override fun writeJson(obj: JSONObject, key: String, value: Boolean) { obj.put(key, value) }
}

private object IntCodec : PrefCodec<Int> {
	override fun readSp(sp: SharedPreferences, key: String, default: Int): Int = sp.getInt(key, default)
	override fun writeSp(ed: SharedPreferences.Editor, key: String, value: Int) { ed.putInt(key, value) }
	override fun readJson(obj: JSONObject, key: String, current: Int): Int = obj.optInt(key, current)
	override fun writeJson(obj: JSONObject, key: String, value: Int) { obj.put(key, value) }
}

private object LongCodec : PrefCodec<Long> {
	override fun readSp(sp: SharedPreferences, key: String, default: Long): Long = sp.getLong(key, default)
	override fun writeSp(ed: SharedPreferences.Editor, key: String, value: Long) { ed.putLong(key, value) }
	override fun readJson(obj: JSONObject, key: String, current: Long): Long = obj.optLong(key, current)
	override fun writeJson(obj: JSONObject, key: String, value: Long) { obj.put(key, value) }
}

private object StringCodec : PrefCodec<String> {
	override fun readSp(sp: SharedPreferences, key: String, default: String): String = sp.getString(key, default) ?: default
	override fun writeSp(ed: SharedPreferences.Editor, key: String, value: String) { ed.putString(key, value) }
	override fun readJson(obj: JSONObject, key: String, current: String): String =
		if (!obj.has(key) || obj.isNull(key)) current else obj.optString(key, current)
	override fun writeJson(obj: JSONObject, key: String, value: String) { obj.put(key, value) }
}

private object StringSetCodec : PrefCodec<Set<String>> {
	override fun readSp(sp: SharedPreferences, key: String, default: Set<String>): Set<String> =
		sp.getStringSet(key, null)?.toSet() ?: default

	override fun writeSp(ed: SharedPreferences.Editor, key: String, value: Set<String>) {
		ed.putStringSet(key, value)
	}

	override fun readJson(obj: JSONObject, key: String, current: Set<String>): Set<String> {
		val arr = obj.optJSONArray(key) ?: return current
		val out = HashSet<String>(arr.length())
		for (i in 0 until arr.length())
			out.add(arr.getString(i))
		return out
	}

	override fun writeJson(obj: JSONObject, key: String, value: Set<String>) {
		obj.put(key, JSONArray(value.toList()))
	}
}

private object StringSetMapCodec : PrefCodec<Map<String, Set<String>>> {
	override fun readSp(sp: SharedPreferences, key: String, default: Map<String, Set<String>>): Map<String, Set<String>> {
		val raw = sp.getString(key, null) ?: return default
		return parseStringSetMapJson(raw)
	}

	override fun writeSp(ed: SharedPreferences.Editor, key: String, value: Map<String, Set<String>>) {
		ed.putString(key, encodeStringSetMapJson(value))
	}

	override fun readJson(obj: JSONObject, key: String, current: Map<String, Set<String>>): Map<String, Set<String>> {
		val mapObj = obj.optJSONObject(key) ?: return current
		return parseStringSetMapJsonObj(mapObj)
	}

	override fun writeJson(obj: JSONObject, key: String, value: Map<String, Set<String>>) {
		obj.put(key, stringSetMapToJsonObject(value))
	}
}

private object ProxyListCodec : PrefCodec<List<ProxyProfile>> {
	override fun readSp(sp: SharedPreferences, key: String, default: List<ProxyProfile>): List<ProxyProfile> {
		val raw = sp.getString(key, null) ?: return default
		return runCatching {
			val arr = JSONArray(raw)
			List(arr.length()) { i -> ProxyProfile.fromJson(arr.getJSONObject(i)) }
		}.getOrDefault(default)
	}

	override fun writeSp(ed: SharedPreferences.Editor, key: String, value: List<ProxyProfile>) {
		val arr = JSONArray().apply {
			for (p in value)
				put(p.toJson())
		}
		ed.putString(key, arr.toString())
	}

	override fun readJson(obj: JSONObject, key: String, current: List<ProxyProfile>): List<ProxyProfile> {
		val arr = obj.optJSONArray(key) ?: return current
		return List(arr.length()) { i -> ProxyProfile.fromJson(arr.getJSONObject(i)) }
	}

	override fun writeJson(obj: JSONObject, key: String, value: List<ProxyProfile>) {
		val arr = JSONArray().apply {
			for (p in value)
				put(p.toJson())
		}
		obj.put(key, arr)
	}
}

internal class PrefField<T>(
	val spKey: String,
	val jsonKey: String?,
	val section: PrefSection,
	private val codec: PrefCodec<T>,
	private val get: (AppConfig) -> T,
	private val set: (AppConfig, T) -> AppConfig,
) {
	fun readFromSp(sp: SharedPreferences, cfg: AppConfig): AppConfig {
		val cur = get(cfg)
		val loaded = codec.readSp(sp, spKey, cur)
		return if (loaded == cur) cfg else set(cfg, loaded)
	}

	fun writeDiffToSp(ed: SharedPreferences.Editor, prev: AppConfig, next: AppConfig) {
		val nextVal = get(next)
		if (nextVal != get(prev))
			codec.writeSp(ed, spKey, nextVal)
	}

	fun isSelectedFor(sections: BackupSections): Boolean {
		if (jsonKey == null)
			return false
		return when (section) {
			PrefSection.INTERNAL -> false
			PrefSection.GENERAL -> sections.isGeneralConfig
			PrefSection.DNS -> sections.isDnsAndNetworks
			PrefSection.APPS -> sections.isAppsAndProxies
		}
	}

	fun writeToJson(obj: JSONObject, cfg: AppConfig) {
		val key = jsonKey ?: return
		codec.writeJson(obj, key, get(cfg))
	}

	fun readFromJson(obj: JSONObject, cfg: AppConfig): AppConfig {
		val key = jsonKey ?: return cfg
		val cur = get(cfg)
		val parsed = codec.readJson(obj, key, cur)
		return if (parsed == cur) cfg else set(cfg, parsed)
	}
}

private fun boolPref(spKey: String, jsonKey: String?, sec: PrefSection, get: (AppConfig) -> Boolean, set: (AppConfig, Boolean) -> AppConfig) =
	PrefField(spKey, jsonKey, sec, BoolCodec, get, set)

private fun intPref(spKey: String, jsonKey: String?, sec: PrefSection, get: (AppConfig) -> Int, set: (AppConfig, Int) -> AppConfig) =
	PrefField(spKey, jsonKey, sec, IntCodec, get, set)

private fun longPref(spKey: String, jsonKey: String?, sec: PrefSection, get: (AppConfig) -> Long, set: (AppConfig, Long) -> AppConfig) =
	PrefField(spKey, jsonKey, sec, LongCodec, get, set)

private fun strPref(spKey: String, jsonKey: String?, sec: PrefSection, get: (AppConfig) -> String, set: (AppConfig, String) -> AppConfig) =
	PrefField(spKey, jsonKey, sec, StringCodec, get, set)

private fun setPref(spKey: String, jsonKey: String?, sec: PrefSection, get: (AppConfig) -> Set<String>, set: (AppConfig, Set<String>) -> AppConfig) =
	PrefField(spKey, jsonKey, sec, StringSetCodec, get, set)

private fun mapPref(
	spKey: String,
	jsonKey: String?,
	sec: PrefSection,
	get: (AppConfig) -> Map<String, Set<String>>,
	set: (AppConfig, Map<String, Set<String>>) -> AppConfig,
) = PrefField(spKey, jsonKey, sec, StringSetMapCodec, get, set)

// Single source of truth for SharedPreferences persistence and JSON backup export/import
internal val CONFIG_PREF_FIELDS: List<PrefField<*>> = listOf(
	// Internal runtime metadata (SharedPreferences only)
	boolPref("is_vpn_desired", null, PrefSection.INTERNAL, { it.isVpnDesired }, { c, v -> c.copy(isVpnDesired = v) }),
	longPref("snooze_until_ms", null, PrefSection.INTERNAL, { it.snoozeUntilMs }, { c, v -> c.copy(snoozeUntilMs = v) }),
	longPref("last_auto_sync_ms", null, PrefSection.INTERNAL, { it.lastAutoSyncMs }, { c, v -> c.copy(lastAutoSyncMs = v) }),
	longPref("last_update_check_ms", null, PrefSection.INTERNAL, { it.lastUpdateCheckMs }, { c, v -> c.copy(lastUpdateCheckMs = v) }),
	strPref("last_notified_update_key", null, PrefSection.INTERNAL, { it.lastNotifiedUpdateKey }, { c, v -> c.copy(lastNotifiedUpdateKey = v) }),

	// General configuration
	boolPref("is_start_on_boot", "isStartOnBoot", PrefSection.GENERAL, { it.isStartOnBoot }, { c, v -> c.copy(isStartOnBoot = v) }),
	boolPref("is_https_filtering", "isHttpsFiltering", PrefSection.GENERAL, { it.isHttpsFiltering }, { c, v -> c.copy(isHttpsFiltering = v) }),
	boolPref("is_strip_https_dns", "isStripHttpsDnsRecord", PrefSection.GENERAL, { it.isStripHttpsDnsRecord }, { c, v -> c.copy(isStripHttpsDnsRecord = v) }),
	boolPref("is_cname_uncloaking", "isCnameUncloaking", PrefSection.GENERAL, { it.isCnameUncloaking }, { c, v -> c.copy(isCnameUncloaking = v) }),
	intPref("max_cname_depth", "maxCnameDepth", PrefSection.GENERAL, { it.maxCnameDepth }, { c, v -> c.copy(maxCnameDepth = v) }),
	boolPref("is_remove_track_params", "isRemoveTrackParams", PrefSection.GENERAL, { it.isRemoveTrackParams }, { c, v -> c.copy(isRemoveTrackParams = v) }),
	strPref("tracked_param_rules", "trackedParamRules", PrefSection.GENERAL, { it.trackedParamRules }, { c, v -> c.copy(trackedParamRules = v) }),
	setPref("track_param_disabled_domains", "trackParamDisabledDomains", PrefSection.GENERAL, { it.trackParamDisabledDomains }, { c, v -> c.copy(trackParamDisabledDomains = v) }),
	mapPref("track_param_exceptions_json", "trackParamExceptions", PrefSection.GENERAL, { it.trackParamExceptions }, { c, v -> c.copy(trackParamExceptions = v) }),
	boolPref("is_cosmetic_filtering", "isCosmeticFiltering", PrefSection.GENERAL, { it.isCosmeticFiltering }, { c, v -> c.copy(isCosmeticFiltering = v) }),
	intPref("max_cosmetic_selectors", "maxGenericCosmeticSelectors", PrefSection.GENERAL, { it.maxGenericCosmeticSelectors }, { c, v -> c.copy(maxGenericCosmeticSelectors = v) }),
	strPref("custom_cosmetic_css", "customCosmeticCss", PrefSection.GENERAL, { it.customCosmeticCss }, { c, v -> c.copy(customCosmeticCss = v) }),
	setPref("cosmetic_disabled_domains", "cosmeticDisabledDomains", PrefSection.GENERAL, { it.cosmeticDisabledDomains }, { c, v -> c.copy(cosmeticDisabledDomains = v) }),
	setPref("cosmetic_generic_disabled_domains", "cosmeticGenericDisabledDomains", PrefSection.GENERAL, { it.cosmeticGenericDisabledDomains }, { c, v -> c.copy(cosmeticGenericDisabledDomains = v) }),
	mapPref("cosmetic_selector_exceptions_json", "cosmeticSelectorExceptions", PrefSection.GENERAL, { it.cosmeticSelectorExceptions }, { c, v -> c.copy(cosmeticSelectorExceptions = v) }),
	mapPref("custom_domain_cosmetic_selectors_json", "customDomainCosmeticSelectors", PrefSection.GENERAL, { it.customDomainCosmeticSelectors }, { c, v -> c.copy(customDomainCosmeticSelectors = v) }),
	boolPref("is_raw_logging", "isRawLoggingEnabled", PrefSection.GENERAL, { it.isRawLoggingEnabled }, { c, v -> c.copy(isRawLoggingEnabled = v) }),
	intPref("max_agg_entries", "maxAggEntries", PrefSection.GENERAL, { it.maxAggEntries }, { c, v -> c.copy(maxAggEntries = v) }),
	intPref("max_raw_entries", "maxRawEntries", PrefSection.GENERAL, { it.maxRawEntries }, { c, v -> c.copy(maxRawEntries = v) }),
	intPref("log_flush_ms", "logFlushIntervalMs", PrefSection.GENERAL, { it.logFlushIntervalMs }, { c, v -> c.copy(logFlushIntervalMs = v) }),
	intPref("log_max_batch", "logMaxBatchSize", PrefSection.GENERAL, { it.logMaxBatchSize }, { c, v -> c.copy(logMaxBatchSize = v) }),
	intPref("accent_argb", "accentArgb", PrefSection.GENERAL, { it.accentArgb }, { c, v -> c.copy(accentArgb = v) }),
	intPref("theme_mode", "themeMode", PrefSection.GENERAL, { it.themeMode }, { c, v -> c.copy(themeMode = v) }),
	strPref("app_language_code", "languageCode", PrefSection.GENERAL, { it.languageCode }, { c, v -> c.copy(languageCode = v) }),
	boolPref("is_auto_update_lists", "isAutoUpdateLists", PrefSection.GENERAL, { it.isAutoUpdateLists }, { c, v -> c.copy(isAutoUpdateLists = v) }),
	intPref("auto_update_hours", "autoUpdateIntervalHours", PrefSection.GENERAL, { it.autoUpdateIntervalHours }, { c, v -> c.copy(autoUpdateIntervalHours = v) }),
	boolPref("is_auto_check_updates", "isAutoCheckUpdates", PrefSection.GENERAL, { it.isAutoCheckUpdates }, { c, v -> c.copy(isAutoCheckUpdates = v) }),
	strPref("vpn_client_ip", "vpnClientIp", PrefSection.GENERAL, { it.vpnClientIp }, { c, v -> c.copy(vpnClientIp = v) }),
	strPref("vpn_dns_ip", "vpnDnsIp", PrefSection.GENERAL, { it.vpnDnsIp }, { c, v -> c.copy(vpnDnsIp = v) }),
	intPref("vpn_mtu", "vpnMtu", PrefSection.GENERAL, { it.vpnMtu }, { c, v -> c.copy(vpnMtu = v) }),
	intPref("dns_worker_threads", "dnsWorkerThreads", PrefSection.GENERAL, { it.dnsWorkerThreads }, { c, v -> c.copy(dnsWorkerThreads = v) }),
	intPref("l3_routing_mode", "l3RoutingMode", PrefSection.GENERAL, { it.l3RoutingMode }, { c, v -> c.copy(l3RoutingMode = v) }),
	boolPref("is_block_ipv6", "isBlockIpv6", PrefSection.GENERAL, { it.isBlockIpv6 }, { c, v -> c.copy(isBlockIpv6 = v) }),
	intPref("dns_cache_size", "dnsCacheSize", PrefSection.GENERAL, { it.dnsCacheSize }, { c, v -> c.copy(dnsCacheSize = v) }),
	intPref("dns_cache_ttl_sec", "dnsCacheTtlSec", PrefSection.GENERAL, { it.dnsCacheTtlSec }, { c, v -> c.copy(dnsCacheTtlSec = v) }),
	intPref("blocked_dns_mode", "blockedDnsMode", PrefSection.GENERAL, { it.blockedDnsMode }, { c, v -> c.copy(blockedDnsMode = v) }),
	intPref("upstream_dns_timeout_ms", "upstreamDnsTimeoutMs", PrefSection.GENERAL, { it.upstreamDnsTimeoutMs }, { c, v -> c.copy(upstreamDnsTimeoutMs = v) }),
	intPref("proxy_connect_timeout_ms", "proxyConnectTimeoutMs", PrefSection.GENERAL, { it.proxyConnectTimeoutMs }, { c, v -> c.copy(proxyConnectTimeoutMs = v) }),
	intPref("proxy_read_timeout_ms", "proxyReadTimeoutMs", PrefSection.GENERAL, { it.proxyReadTimeoutMs }, { c, v -> c.copy(proxyReadTimeoutMs = v) }),
	intPref("leaf_cert_days", "leafCertValidityDays", PrefSection.GENERAL, { it.leafCertValidityDays }, { c, v -> c.copy(leafCertValidityDays = v) }),

	// DNS & network profiles
	boolPref("is_use_doh", "isUseDoh", PrefSection.DNS, { it.isUseDoh }, { c, v -> c.copy(isUseDoh = v) }),
	boolPref("is_strict_doh", "isStrictDoh", PrefSection.DNS, { it.isStrictDoh }, { c, v -> c.copy(isStrictDoh = v) }),
	strPref("dns_preset_key", "dnsPresetKey", PrefSection.DNS, { it.dnsPresetKey }, { c, v -> c.copy(dnsPresetKey = v) }),
	strPref("custom_dns_ip", "customDnsIp", PrefSection.DNS, { it.customDnsIp }, { c, v -> c.copy(customDnsIp = v) }),
	strPref("custom_secondary_dns_ip", "customSecondaryDnsIp", PrefSection.DNS, { it.customSecondaryDnsIp }, { c, v -> c.copy(customSecondaryDnsIp = v) }),
	strPref("custom_doh_url", "customDohUrl", PrefSection.DNS, { it.customDohUrl }, { c, v -> c.copy(customDohUrl = v) }),
	boolPref("is_wifi_protection", "isWifiProtection", PrefSection.DNS, { it.isWifiProtection }, { c, v -> c.copy(isWifiProtection = v) }),
	boolPref("is_mobile_protection", "isMobileProtection", PrefSection.DNS, { it.isMobileProtection }, { c, v -> c.copy(isMobileProtection = v) }),
	boolPref("is_wifi_use_doh", "isWifiUseDoh", PrefSection.DNS, { it.isWifiUseDoh }, { c, v -> c.copy(isWifiUseDoh = v) }),
	boolPref("is_mobile_use_doh", "isMobileUseDoh", PrefSection.DNS, { it.isMobileUseDoh }, { c, v -> c.copy(isMobileUseDoh = v) }),
	boolPref("is_wifi_override", "isWifiCustomOverride", PrefSection.DNS, { it.isWifiCustomOverride }, { c, v -> c.copy(isWifiCustomOverride = v) }),
	boolPref("is_mobile_override", "isMobileCustomOverride", PrefSection.DNS, { it.isMobileCustomOverride }, { c, v -> c.copy(isMobileCustomOverride = v) }),
	strPref("wifi_dns_ip", "wifiDnsIp", PrefSection.DNS, { it.wifiDnsIp }, { c, v -> c.copy(wifiDnsIp = v) }),
	strPref("wifi_secondary_dns_ip", "wifiSecondaryDnsIp", PrefSection.DNS, { it.wifiSecondaryDnsIp }, { c, v -> c.copy(wifiSecondaryDnsIp = v) }),
	strPref("wifi_doh_url", "wifiDohUrl", PrefSection.DNS, { it.wifiDohUrl }, { c, v -> c.copy(wifiDohUrl = v) }),
	strPref("mobile_dns_ip", "mobileDnsIp", PrefSection.DNS, { it.mobileDnsIp }, { c, v -> c.copy(mobileDnsIp = v) }),
	strPref("mobile_secondary_dns_ip", "mobileSecondaryDnsIp", PrefSection.DNS, { it.mobileSecondaryDnsIp }, { c, v -> c.copy(mobileSecondaryDnsIp = v) }),
	strPref("mobile_doh_url", "mobileDohUrl", PrefSection.DNS, { it.mobileDohUrl }, { c, v -> c.copy(mobileDohUrl = v) }),

	// Per-app rules & upstream proxies
	setPref("bypassed_apps", "bypassedApps", PrefSection.APPS, { it.bypassedApps }, { c, v -> c.copy(bypassedApps = v) }),
	setPref("https_inspected_apps", "httpsInspectedApps", PrefSection.APPS, { it.httpsInspectedApps }, { c, v -> c.copy(httpsInspectedApps = v) }),
	setPref("firewall_wifi_apps", "firewallWifiApps", PrefSection.APPS, { it.firewallWifiApps }, { c, v -> c.copy(firewallWifiApps = v) }),
	setPref("firewall_mobile_apps", "firewallMobileApps", PrefSection.APPS, { it.firewallMobileApps }, { c, v -> c.copy(firewallMobileApps = v) }),
	PrefField("proxy_profiles_json", "proxies", PrefSection.APPS, ProxyListCodec, { it.proxies }, { c, v -> c.copy(proxies = v) }),
)

class AppPrefs(ctx: Context) {
	private val _sp = ctx.applicationContext.getSharedPreferences("true_adblocker_prefs", Context.MODE_PRIVATE)
	private val _lock = Any()
	private val _state = MutableStateFlow(load())
	val state: StateFlow<AppConfig> = _state.asStateFlow()

	private fun load(): AppConfig {
		if (!_sp.getBoolean("is_initialized_https_apps", false)) {
			_sp.edit()
				.putStringSet("https_inspected_apps", DEFAULT_BROWSER_PACKAGES)
				.putBoolean("is_initialized_https_apps", true)
				.apply()
		}

		var cfg = AppConfig()
		for (field in CONFIG_PREF_FIELDS)
			cfg = field.readFromSp(_sp, cfg)

		if (!_sp.contains("theme_mode") && !_sp.getBoolean("is_pure_oled", true))
			cfg = cfg.copy(themeMode = THEME_DARK)

		return cfg.sanitized()
	}

	fun update(transform: (AppConfig) -> AppConfig) {
		synchronized(_lock) {
			val prev = _state.value
			val next = transform(prev).sanitized()
			if (next == prev)
				return

			val ed = _sp.edit()
			for (field in CONFIG_PREF_FIELDS)
				field.writeDiffToSp(ed, prev, next)
			ed.apply()
			_state.value = next
		}
	}

	fun resetEngineTuningToDefaults() {
		update { cur ->
			val def = AppConfig()
			cur.copy(
				vpnClientIp = def.vpnClientIp,
				vpnDnsIp = def.vpnDnsIp,
				vpnMtu = def.vpnMtu,
				dnsWorkerThreads = def.dnsWorkerThreads,
				l3RoutingMode = def.l3RoutingMode,
				isBlockIpv6 = def.isBlockIpv6,
				dnsCacheSize = def.dnsCacheSize,
				dnsCacheTtlSec = def.dnsCacheTtlSec,
				blockedDnsMode = def.blockedDnsMode,
				upstreamDnsTimeoutMs = def.upstreamDnsTimeoutMs,
				proxyConnectTimeoutMs = def.proxyConnectTimeoutMs,
				proxyReadTimeoutMs = def.proxyReadTimeoutMs,
				leafCertValidityDays = def.leafCertValidityDays,
				logFlushIntervalMs = def.logFlushIntervalMs,
				logMaxBatchSize = def.logMaxBatchSize,
				maxCnameDepth = def.maxCnameDepth,
				maxGenericCosmeticSelectors = def.maxGenericCosmeticSelectors,
				trackedParamRules = def.trackedParamRules,
			)
		}
	}

	suspend fun exportJson(db: AppDatabase, sections: BackupSections = BackupSections()): String {
		return BackupManager.exportJson(_state.value, db, sections)
	}

	fun inspectBackupContent(rawText: String): BackupInspection {
		return BackupManager.inspectBackupContent(rawText)
	}

	suspend fun importJson(
		jsonText: String,
		db: AppDatabase,
		sections: BackupSections = BackupSections(),
	) {
		BackupManager.importJson(jsonText, this, db, sections)
	}
}
