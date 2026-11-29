package com.renwixx.trueadblocker.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

enum class LanguageGroup {
	SYSTEM,
	CIS,
	WORLD,
}

@Immutable
data class LanguageOption(
	val code: String,
	val nativeName: String,
	val englishName: String,
	val group: LanguageGroup,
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
	val chartFilteredLine: String = "Filtered",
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

	// Advanced
	val advancedTitle: String = "Advanced",
	val advBlocklists: String = "Blocklists",
	val advCustomRules: String = "Custom Rules",
	val advHttpsFiltering: String = "HTTPS Filtering & Root CA",
	val advAppsPolicy: String = "Apps & Firewall",
	val advProxies: String = "Upstream Proxies",
	val advNetworksDns: String = "Networks & DNS",
	val advEngineConfig: String = "Live Engine Config",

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
	val languageGroupCis: String = "CIS & Post-Soviet",
	val languageGroupWorld: String = "World Languages",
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
		LanguageOption(CODE_SYSTEM, "System Default", "System Default", LanguageGroup.SYSTEM),
		// CIS & Post-Soviet
		LanguageOption("ru", "Русский", "Russian", LanguageGroup.CIS),
		LanguageOption("uk", "Українська", "Ukrainian", LanguageGroup.CIS),
		LanguageOption("be", "Беларуская", "Belarusian", LanguageGroup.CIS),
		LanguageOption("kk", "Қазақша", "Kazakh", LanguageGroup.CIS),
		LanguageOption("uz", "Oʻzbekcha", "Uzbek", LanguageGroup.CIS),
		LanguageOption("az", "Azərbaycan", "Azerbaijani", LanguageGroup.CIS),
		LanguageOption("ka", "ქართული", "Georgian", LanguageGroup.CIS),
		LanguageOption("hy", "Հայերեն", "Armenian", LanguageGroup.CIS),
		LanguageOption("ky", "Кыргызча", "Kyrgyz", LanguageGroup.CIS),
		LanguageOption("tg", "Тоҷикӣ", "Tajik", LanguageGroup.CIS),
		LanguageOption("ro", "Română", "Romanian / Moldovan", LanguageGroup.CIS),
		// World Languages
		LanguageOption("en", "English", "English", LanguageGroup.WORLD),
		LanguageOption("zh", "中文 (简体)", "Chinese (Simplified)", LanguageGroup.WORLD),
		LanguageOption("es", "Español", "Spanish", LanguageGroup.WORLD),
		LanguageOption("hi", "हिन्दी", "Hindi", LanguageGroup.WORLD),
		LanguageOption("ar", "العربية", "Arabic", LanguageGroup.WORLD),
		LanguageOption("pt", "Português", "Portuguese", LanguageGroup.WORLD),
		LanguageOption("fr", "Français", "French", LanguageGroup.WORLD),
		LanguageOption("de", "Deutsch", "German", LanguageGroup.WORLD),
		LanguageOption("ja", "日本語", "Japanese", LanguageGroup.WORLD),
		LanguageOption("ko", "한국어", "Korean", LanguageGroup.WORLD),
		LanguageOption("tr", "Türkçe", "Turkish", LanguageGroup.WORLD),
		LanguageOption("it", "Italiano", "Italian", LanguageGroup.WORLD),
		LanguageOption("pl", "Polski", "Polish", LanguageGroup.WORLD),
		LanguageOption("id", "Bahasa Indonesia", "Indonesian", LanguageGroup.WORLD),
		LanguageOption("vi", "Tiếng Việt", "Vietnamese", LanguageGroup.WORLD),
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
