package com.renwixx.trueadblocker.ui.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.text.TextUtils
import android.view.View
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.LayoutDirection
import com.renwixx.trueadblocker.R
import java.util.Locale

@Immutable
data class LanguageOption(
	val code: String,
	val nativeName: String,
	val englishName: String,
	val isSystem: Boolean = false,
)

class LocalizedActivityContext(
	base: Context,
	private val _localizedResources: Resources,
) : ContextWrapper(base) {
	override fun getResources(): Resources = _localizedResources
	override fun getAssets(): AssetManager = _localizedResources.assets
}

object TranslationManager {
	const val CODE_SYSTEM = "system"

	@Volatile
	private var _lastSyncedSystemCode: String? = null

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

	private val _supportedCodes: Set<String> = supportedLanguages
		.filterNot { it.isSystem }
		.map { it.code }
		.toHashSet()

	fun normalizeCode(rawCode: String, systemLocale: Locale = Locale.getDefault()): String {
		val clean = rawCode.trim().lowercase(Locale.ROOT)
		if (clean.isEmpty() || clean == CODE_SYSTEM) {
			val sysLang = systemLocale.language.lowercase(Locale.ROOT)
			return when (sysLang) {
				"mo", "md" -> "ro"
				"in" -> "id"
				"iw" -> "he"
				else -> if (_supportedCodes.contains(sysLang)) sysLang else "en"
			}
		}
		val base = clean.substringBefore('-').substringBefore('_')
		return when (base) {
			"mo", "md" -> "ro"
			"in" -> "id"
			else -> if (_supportedCodes.contains(base)) base else "en"
		}
	}

	fun localeForCode(languageCode: String, systemLocale: Locale = Locale.getDefault()): Locale {
		return Locale.forLanguageTag(normalizeCode(languageCode, systemLocale))
	}

	fun layoutDirectionForCode(languageCode: String, systemLocale: Locale = Locale.getDefault()): LayoutDirection {
		val locale = localeForCode(languageCode, systemLocale)
		return if (TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL) {
			LayoutDirection.Rtl
		} else {
			LayoutDirection.Ltr
		}
	}

	fun localizedContext(
		base: Context,
		languageCode: String,
		systemLocale: Locale = currentSystemLocale(base),
	): Context {
		val targetLocale = localeForCode(languageCode, systemLocale)
		val cfg = Configuration(base.resources.configuration)
		cfg.setLocales(LocaleList(targetLocale))
		cfg.setLayoutDirection(targetLocale)
		return base.createConfigurationContext(cfg)
	}

	fun applySystemLocaleIfSupported(ctx: Context, languageCode: String) {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
			return
		runCatching {
			val lm = ctx.getSystemService(LocaleManager::class.java) ?: return
			val clean = languageCode.trim().lowercase(Locale.ROOT)
			val normalized = if (clean.isEmpty() || clean == CODE_SYSTEM) CODE_SYSTEM else normalizeCode(clean)
			val desired = if (normalized == CODE_SYSTEM) {
				LocaleList.getEmptyLocaleList()
			} else {
				LocaleList.forLanguageTags(normalized)
			}
			_lastSyncedSystemCode = normalized
			if (lm.applicationLocales != desired)
				lm.applicationLocales = desired
		}
	}

	// Syncs Android 13+ System Per-App Language changes with AppPrefs without clobbering migrated prefs
	fun syncSystemLocaleOnStartupOrResume(
		ctx: Context,
		currentPrefCode: String,
		isStartup: Boolean,
		onAdoptExternalCode: (String) -> Unit,
	) {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
			return
		runCatching {
			val lm = ctx.getSystemService(LocaleManager::class.java) ?: return
			val appLocales = lm.applicationLocales
			val sysAppCode = if (appLocales.isEmpty) CODE_SYSTEM else normalizeCode(appLocales[0].toLanguageTag())
			if (isStartup && appLocales.isEmpty && currentPrefCode.isNotBlank() && currentPrefCode != CODE_SYSTEM) {
				applySystemLocaleIfSupported(ctx, currentPrefCode)
				return
			}
			val prevSynced = _lastSyncedSystemCode
			_lastSyncedSystemCode = sysAppCode
			if (sysAppCode != currentPrefCode && (sysAppCode != CODE_SYSTEM || prevSynced != null))
				onAdoptExternalCode(sysAppCode)
		}
	}

	fun currentSystemLocale(ctx: Context): Locale {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
			val sys = runCatching {
				ctx.getSystemService(LocaleManager::class.java)?.systemLocales?.takeIf { !it.isEmpty }?.get(0)
			}.getOrNull()
			if (sys != null)
				return sys
		}
		return Locale.getDefault()
	}

	fun displayNameFor(ctx: Context, languageCode: String): String {
		if (languageCode.isBlank() || languageCode.equals(CODE_SYSTEM, ignoreCase = true)) {
			val auto = normalizeCode(CODE_SYSTEM, currentSystemLocale(ctx))
			val autoOpt = supportedLanguages.firstOrNull { it.code == auto }
			val sysLabel = ctx.getString(R.string.language_system)
			return if (autoOpt != null) "$sysLabel (${autoOpt.nativeName})" else sysLabel
		}
		return supportedLanguages.firstOrNull { it.code.equals(languageCode, ignoreCase = true) }?.nativeName
			?: languageCode
	}

	fun localizeTransport(ctx: Context, raw: String): String = when (raw) {
		"Mobile" -> ctx.getString(R.string.transport_mobile)
		"Default", "Unknown" -> ctx.getString(R.string.transport_default)
		else -> raw
	}

	fun localizeBlocklistCategory(ctx: Context, raw: String): String = when (raw) {
		"Ads & Trackers" -> ctx.getString(R.string.cat_ads_trackers)
		"Mobile Ads" -> ctx.getString(R.string.cat_mobile_ads)
		"Privacy" -> ctx.getString(R.string.cat_privacy)
		"Security" -> ctx.getString(R.string.cat_security)
		"Web Routes & Ads" -> ctx.getString(R.string.cat_web_routes)
		"Custom URL" -> ctx.getString(R.string.cat_custom_url)
		"Custom Local", "Custom" -> ctx.getString(R.string.cat_custom_local)
		else -> raw
	}

	fun localizeRuleSource(ctx: Context, raw: String): String {
		if (raw == "Per-App Firewall") return ctx.getString(R.string.rule_source_firewall)
		if (raw == "Custom Rule") return ctx.getString(R.string.rule_source_custom)
		if (raw == "System DNS") return ctx.getString(R.string.system_dns_label)
		if (raw.startsWith("Custom Rule (")) {
			val inner = raw.removePrefix("Custom Rule (")
			val localizedInner = inner
				.replace("Allowed", ctx.getString(R.string.filter_allowed))
				.replace("Blocked", ctx.getString(R.string.filter_blocked))
				.replace("Exact", ctx.getString(R.string.rule_mode_exact))
				.replace("Wildcard", ctx.getString(R.string.rule_mode_wildcard))
				.replace("Regex", ctx.getString(R.string.rule_mode_regex))
				.replace(" • Route", " • ${ctx.getString(R.string.rule_route_tag)}")
			return "${ctx.getString(R.string.rule_source_custom)} ($localizedInner"
		}
		return raw
	}
}
