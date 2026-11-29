package com.renwixx.trueadblocker.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

@Immutable
data class LanguageOption(
	val code: String,
	val nativeName: String,
	val englishName: String,
	val isSystem: Boolean = false,
)

@Immutable
data class AppStrings(
	// Navigation tabs
	val navHome: String = "Home",
	val navActivity: String = "Activity",
	val navAnalytics: String = "Analytics",
	val navAdvanced: String = "Advanced",
	val navSettings: String = "Settings",

	// Home
	val statusActive: String = "ACTIVE",
	val statusDeactivated: String = "DEACTIVATED",
	val statusPaused: String = "PAUSED",
	val statusSnoozed: String = "SNOOZED",
	val menuActivityLogs: String = "Activity Logs",
	val menuHttpsSetup: String = "HTTPS Route Setup",
	val menuEngineConfig: String = "Live Engine Config",
	val menuSyncBlocklists: String = "Sync Blocklists",
	val snooze: String = "Snooze",
	val resume: String = "Resume",
	val homeBlockedPrefix: String = "Blocked",
	val homeOutOf: String = "out of",
	val homeRequestsSuffix: String = "requests",
	val homeParamsRemoved: String = "tracker parameters removed",
	val homeDomains: String = "domains",
	val homeRoutes: String = "routes",
	val homeSyncing: String = "Syncing...",
	val homeSnoozedBanner: String = "Protection Snoozed — Tap to Resume Now",
	val homeUpdateAvailable: String = "Update available",
	val homeInstall: String = "Install",
	val homeUpdate: String = "Update",
	val homeHttpsActiveTitle: String = "HTTPS & Route Filtering Active",
	val homeHttpsInstallTitle: String = "Install Root CA in Android Settings",
	val homeHttpsConfigureTitle: String = "Configure HTTPS URL Route Filtering",
	val homeHttpsActiveSub: String = "Trusted by Chrome • uBlock noop, CSS & WebSocket shield",
	val homeHttpsInstallSub: String = "CA generated, tap here to save .crt & install in Android User Store",
	val homeHttpsConfigureSub: String = "Enable local Root CA to filter paths like xxx.com/ad in browsers",
	val appsCountUnit: String = "apps",
	val minShort: String = "m",

	// Activity
	val activityTitle: String = "Activity",
	val tabGrouped: String = "GROUPED",
	val tabHttpsUrls: String = "HTTPS URLS",
	val tabLiveRaw: String = "LIVE RAW",
	val filterAll: String = "All",
	val filterBlocked: String = "Blocked",
	val filterAllowed: String = "Allowed",
	val allApps: String = "All Apps",
	val searchPlaceholder: String = "Search...",
	val actLive: String = "Live",
	val actGrouped: String = "Grouped",
	val actAllRequests: String = "All requests",
	val actBlockedOnly: String = "Blocked only",
	val actAllowedOnly: String = "Allowed only",
	val actRecent: String = "Recent",
	val actTopHits: String = "Top Hits",
	val actShortUrls: String = "Short URLs",
	val actByDomain: String = "By Domain",
	val actTypePrefix: String = "Type",
	val actTypeImages: String = "Images",
	val actTypeVideo: String = "Video",
	val actTypeAudio: String = "Audio",
	val actTypeFiles: String = "Files",
	val actTypeDefault: String = "Default",
	val actSearchHint: String = "Filter domain, full HTTPS URL, or package...",

	// Analytics & Chart
	val analyticsTitle: String = "Analytics",
	val kpiBlockRatio: String = "Block Ratio",
	val kpiTotalRequests: String = "Total Requests",
	val kpiAllowed: String = "allowed",
	val kpiTrackerParams: String = "Tracker Params Removed",
	val kpiTapToEditRules: String = "Tap to edit rules",
	val kpiCleanerDisabled: String = "Cleaner disabled",
	val kpiCnameUncloaked: String = "CNAME Uncloaked",
	val kpiUncloakingOff: String = "Uncloaking off",
	val chartTitle24h: String = "24-Hour Request Volume",
	val chartTotalLine: String = "Total",
	val chartFilteredLine: String = "Blocked",
	val chartAllowedLine: String = "Allowed",
	val chartPeakPerHr: String = "Peak",
	val chartPerHrSuffix: String = "/ hr",
	val chartTapHint: String = "Tap or drag chart to inspect hourly stats",
	val strippedParamsTitle: String = "Stripped URL Tracking Parameters",
	val strippedParamsEmpty: String = "No tracking query parameters stripped yet.",
	val topAppsTitle: String = "Top Apps by Network Activity",
	val topAppsEmpty: String = "App breakdown populates automatically as apps generate traffic.",
	val topAppsTapHint: String = "Tap an app to inspect its requests in Activity",
	val targetsLabel: String = "targets",
	val totalLabel: String = "total",
	val blockedLabel: String = "blocked",
	val firewallOn: String = "Firewalled",
	val firewallOff: String = "Firewall",
	val rulesButton: String = "Rules",
	val clearButton: String = "Clear",

	// Advanced & Proxies
	val advancedTitle: String = "Advanced",
	val advBlocklists: String = "Blocklists",
	val advCustomRules: String = "Custom Rules",
	val advHttpsFiltering: String = "HTTPS Filtering & Root CA",
	val advAppsPolicy: String = "Apps & Firewall",
	val advProxies: String = "Per-App Proxies",
	val advNetworksDns: String = "Networks & DNS",
	val advEngineConfig: String = "Live Engine Config",
	val advAutoSyncEvery: String = "Auto-sync every",
	val advAutoSyncOff: String = "Auto-sync off",
	val advBypassed: String = "bypassed",
	val advHttpsActiveShort: String = "Active & Trusted by Chrome",
	val advHttpsInstallShort: String = "CA generated — install .crt in Settings",
	val advHttpsConfigShort: String = "Configure Root CA for URL path rules",
	val advNetworksSub: String = "Upstream DNS / DoH & separate Wi-Fi / Mobile policies",
	val proxiesAdd: String = "Add Proxy",
	val proxiesDesc: String = "Route all device traffic or selected apps via SOCKS5 (TCP + UDP + Remote DNS) or HTTP CONNECT with UDP/IPv6 leak protection.",
	val proxiesEmpty: String = "No upstream proxies configured yet.",
	val proxiesAllApps: String = "All non-bypassed apps",
	val proxiesSelectedApps: String = "selected app(s)",
	val proxiesHosts: String = "Hosts",
	val proxiesPorts: String = "Ports",
	val btnTest: String = "Test",
	val btnEdit: String = "Edit",
	val btnDelete: String = "Delete",

	// Settings & Language Manager
	val settingsTitle: String = "Settings",
	val secAppearance: String = "Appearance",
	val accentColor: String = "Accent Color",
	val themeMode: String = "Theme Mode",
	val themeModeDesc: String = "Switch between pure AMOLED black (#000000), dark slate, or light theme",
	val themeOled: String = "OLED Black",
	val themeDark: String = "Dark",
	val themeLight: String = "Light",
	val languageTitle: String = "Language",
	val languageSystem: String = "System Default",
	val secAutomation: String = "Automation & Database Optimization",
	val startOnBoot: String = "Start on Device Boot",
	val autoUpdateLists: String = "Auto-Update Blocklists",
	val recordRawStream: String = "Record Live Raw Request Stream",
	val dbRetentionLimit: String = "Aggregated DB Retention Limit",
	val openEngineConfig: String = "Open Full Live Engine Config",
	val secBackup: String = "Backup & Restore",
	val exportBackup: String = "Export Backup",
	val importBackup: String = "Import Backup",
	val secAbout: String = "About",
	val checkUpdates: String = "Check for Updates",
	val upToDate: String = "Up to date",
	val aboutLoadedRam: String = "Loaded in RAM",
	val close: String = "Close",
	val cancel: String = "Cancel",
	val save: String = "Save",
)

val ENGLISH_STRINGS = AppStrings()

val LocalAppStrings = staticCompositionLocalOf { ENGLISH_STRINGS }

@Composable
fun tr(): AppStrings = LocalAppStrings.current

object TranslationManager {
	const val CODE_SYSTEM = "system"

	val supportedLanguages: List<LanguageOption> = listOf(
		LanguageOption(CODE_SYSTEM, "System Default", "System Default", isSystem = true),
		LanguageOption("en", "English", "English"),
		LanguageOption("ru", "Русский", "Russian"),
		LanguageOption("uk", "Українська", "Ukrainian"),
		LanguageOption("be", "Беларуская", "Belarusian"),
		LanguageOption("kk", "Қазақша", "Kazakh"),
		LanguageOption("uz", "Oʻzbekcha", "Uzbek"),
		LanguageOption("az", "Azərbaycan", "Azerbaijani"),
		LanguageOption("ka", "ქართული", "Georgian"),
		LanguageOption("hy", "Հայերեն", "Armenian"),
		LanguageOption("ky", "Кыргызча", "Kyrgyz"),
		LanguageOption("tg", "Тоҷикӣ", "Tajik"),
		LanguageOption("ro", "Română", "Romanian / Moldovan"),
		LanguageOption("zh", "中文 (简体)", "Chinese (Simplified)"),
		LanguageOption("es", "Español", "Spanish"),
		LanguageOption("hi", "हिन्दी", "Hindi"),
		LanguageOption("ar", "العربية", "Arabic"),
		LanguageOption("pt", "Português", "Portuguese"),
		LanguageOption("fr", "Français", "French"),
		LanguageOption("de", "Deutsch", "German"),
		LanguageOption("ja", "日本語", "Japanese"),
		LanguageOption("ko", "한국어", "Korean"),
		LanguageOption("tr", "Türkçe", "Turkish"),
		LanguageOption("it", "Italiano", "Italian"),
		LanguageOption("pl", "Polski", "Polish"),
		LanguageOption("id", "Bahasa Indonesia", "Indonesian"),
		LanguageOption("vi", "Tiếng Việt", "Vietnamese"),
	)

	private val _packs: Map<String, AppStrings> by lazy {
		HashMap<String, AppStrings>(32).apply {
			put("en", ENGLISH_STRINGS)
			putAll(CIS_TRANSLATIONS)
			putAll(WORLD_TRANSLATIONS)
		}
	}

	fun normalizeCode(rawCode: String, systemLocale: Locale = Locale.getDefault()): String {
		val clean = rawCode.trim().lowercase(Locale.ROOT)
		if (clean.isEmpty() || clean == CODE_SYSTEM) {
			val sysLang = systemLocale.language.lowercase(Locale.ROOT)
			return when (sysLang) {
				"mo", "md" -> "ro"
				"in" -> "id"
				"iw" -> "he"
				else -> if (_packs.containsKey(sysLang)) sysLang else "en"
			}
		}
		val base = clean.substringBefore('-').substringBefore('_')
		return when (base) {
			"mo", "md" -> "ro"
			"in" -> "id"
			else -> if (_packs.containsKey(base)) base else "en"
		}
	}

	fun resolve(languageCode: String, systemLocale: Locale = Locale.getDefault()): AppStrings {
		val resolvedCode = normalizeCode(languageCode, systemLocale)
		return _packs[resolvedCode] ?: ENGLISH_STRINGS
	}

	fun displayNameFor(languageCode: String, strings: AppStrings): String {
		if (languageCode.isBlank() || languageCode.equals(CODE_SYSTEM, ignoreCase = true)) {
			val auto = normalizeCode(CODE_SYSTEM)
			val autoOpt = supportedLanguages.firstOrNull { it.code == auto }
			return if (autoOpt != null) "${strings.languageSystem} (${autoOpt.nativeName})" else strings.languageSystem
		}
		return supportedLanguages.firstOrNull { it.code.equals(languageCode, ignoreCase = true) }?.nativeName
			?: languageCode
	}
}
