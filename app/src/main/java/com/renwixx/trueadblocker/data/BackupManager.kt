package com.renwixx.trueadblocker.data

import org.json.JSONArray
import org.json.JSONObject

data class BackupSections(
	val isGeneralConfig: Boolean = true,
	val isDnsAndNetworks: Boolean = true,
	val isAppsAndProxies: Boolean = true,
	val isCustomRules: Boolean = true,
	val isBlocklists: Boolean = true,
) {
	val hasAnySelected: Boolean
		get() = isGeneralConfig || isDnsAndNetworks || isAppsAndProxies || isCustomRules || isBlocklists
}

data class BackupInspection(
	val isPlainTextRules: Boolean = false,
	val hasGeneralConfig: Boolean = false,
	val hasDnsAndNetworks: Boolean = false,
	val hasAppsAndProxies: Boolean = false,
	val proxyCount: Int = 0,
	val hasCustomCss: Boolean = false,
	val customRulesCount: Int = 0,
	val blocklistsCount: Int = 0,
)

internal object BackupManager {
	suspend fun exportJson(
		cfg: AppConfig,
		db: AppDatabase,
		sections: BackupSections = BackupSections(),
	): String {
		val root = JSONObject()
		root.put("version", 3)
		root.put("exportedAt", System.currentTimeMillis())

		if (sections.isGeneralConfig || sections.isDnsAndNetworks || sections.isAppsAndProxies) {
			val settingsObj = JSONObject()
			for (field in CONFIG_PREF_FIELDS) {
				if (field.isSelectedFor(sections))
					field.writeToJson(settingsObj, cfg)
			}
			root.put("settings", settingsObj)
		}

		if (sections.isCustomRules) {
			val rules = db.ruleDao().getAll()
			val rulesArr = JSONArray()
			for (r in rules) {
				rulesArr.put(
					JSONObject().apply {
						put("pattern", r.pattern)
						put("matchMode", r.matchMode)
						put("isAllow", r.isAllow)
						put("isRoute", r.isRoute)
						put("isEnabled", r.isEnabled)
						put("note", r.note)
						if (r.appPackages.isNotEmpty())
							put("appPackages", r.appPackages)
					}
				)
			}
			root.put("customRules", rulesArr)
		}

		if (sections.isBlocklists) {
			val lists = db.blocklistDao().getAll()
			val listsArr = JSONArray()
			for (b in lists) {
				listsArr.put(
					JSONObject().apply {
						put("id", b.id)
						put("title", b.title)
						put("url", b.url)
						put("category", b.category)
						put("desc", b.desc)
						put("isHighlight", b.isHighlight)
						put("isEnabled", b.isEnabled)
					}
				)
			}
			root.put("blocklists", listsArr)
		}

		return root.toString(2)
	}

	fun inspectBackupContent(rawText: String): BackupInspection {
		val trimmed = rawText.trim()
		if (!trimmed.startsWith("{")) {
			val ruleLines = parsePlainTextRules(trimmed)
			return BackupInspection(
				isPlainTextRules = true,
				customRulesCount = ruleLines.size,
			)
		}

		val root = JSONObject(trimmed)
		val s = root.optJSONObject("settings")
		val hasGeneral = s != null && (
			s.has("isPureOled") ||
				CONFIG_PREF_FIELDS.any { it.section == PrefSection.GENERAL && it.jsonKey != null && s.has(it.jsonKey) }
			)
		val hasDns = s != null &&
			CONFIG_PREF_FIELDS.any { it.section == PrefSection.DNS && it.jsonKey != null && s.has(it.jsonKey) }
		val proxiesLen = s?.optJSONArray("proxies")?.length() ?: 0
		val hasApps = s != null &&
			CONFIG_PREF_FIELDS.any { it.section == PrefSection.APPS && it.jsonKey != null && s.has(it.jsonKey) }
		val hasCss = s?.optString("customCosmeticCss", "")?.isNotBlank() == true
		val rulesCnt = root.optJSONArray("customRules")?.length() ?: 0
		val listsCnt = root.optJSONArray("blocklists")?.length() ?: 0

		return BackupInspection(
			isPlainTextRules = false,
			hasGeneralConfig = hasGeneral,
			hasDnsAndNetworks = hasDns,
			hasAppsAndProxies = hasApps,
			proxyCount = proxiesLen,
			hasCustomCss = hasCss,
			customRulesCount = rulesCnt,
			blocklistsCount = listsCnt,
		)
	}

	suspend fun importJson(
		jsonText: String,
		prefs: AppPrefs,
		db: AppDatabase,
		sections: BackupSections = BackupSections(),
	) {
		val trimmed = jsonText.trim()
		if (!trimmed.startsWith("{")) {
			if (!sections.isCustomRules)
				return
			val plainRules = parsePlainTextRules(trimmed)
			if (plainRules.isNotEmpty())
				db.ruleDao().upsertAll(plainRules)
			return
		}

		val root = JSONObject(trimmed)
		root.optJSONObject("settings")?.let { s ->
			prefs.update { cur ->
				var next = cur
				for (field in CONFIG_PREF_FIELDS) {
					if (field.isSelectedFor(sections))
						next = field.readFromJson(s, next)
				}
				if (sections.isGeneralConfig && !s.has("themeMode") && s.has("isPureOled")) {
					next = next.copy(
						themeMode = if (s.optBoolean("isPureOled", true)) THEME_OLED else THEME_DARK
					)
				}
				next
			}
		}

		if (sections.isCustomRules) {
			root.optJSONArray("customRules")?.let { arr ->
				val imported = ArrayList<CustomRule>(arr.length())
				for (i in 0 until arr.length()) {
					val o = arr.getJSONObject(i)
					imported.add(
						CustomRule(
							pattern = o.getString("pattern"),
							matchMode = o.optInt("matchMode", MODE_EXACT),
							isAllow = o.optBoolean("isAllow", false),
							isRoute = o.optBoolean("isRoute", o.getString("pattern").contains('/')),
							isEnabled = o.optBoolean("isEnabled", true),
							note = o.optString("note", ""),
							appPackages = o.optString("appPackages", ""),
						)
					)
				}
				if (imported.isNotEmpty())
					db.ruleDao().upsertAll(imported)
			}
		}

		if (sections.isBlocklists) {
			root.optJSONArray("blocklists")?.let { arr ->
				for (i in 0 until arr.length()) {
					val o = arr.getJSONObject(i)
					val safeId = sanitizeBlocklistId(o.getString("id"))
					if (safeId.isEmpty())
						continue
					val rawUrl = o.getString("url").trim()
					if (!rawUrl.startsWith("https://"))
						continue
					db.blocklistDao().upsert(
						BlocklistSource(
							id = safeId,
							title = o.getString("title"),
							url = rawUrl,
							category = o.optString("category", "Custom URL"),
							desc = o.optString("desc", ""),
							isHighlight = o.optBoolean("isHighlight", false),
							isEnabled = o.optBoolean("isEnabled", false),
						)
					)
				}
			}
		}
	}

	private fun parsePlainTextRules(trimmed: String): List<CustomRule> {
		return trimmed.lineSequence()
			.map { it.trim() }
			.filter {
				it.isNotEmpty() &&
					!it.startsWith("#") &&
					!it.startsWith("!") &&
					!it.startsWith("[") &&
					!it.contains("##") &&
					!it.contains("#@#") &&
					!it.contains("#?#") &&
					!it.contains("#$#") &&
					!it.contains("#%#")
			}
			.mapNotNull { rawLine ->
				var line = rawLine
				val commentIdx = line.indexOfFirst { it == '#' }
				if (commentIdx > 0 && (line[commentIdx - 1] == ' ' || line[commentIdx - 1] == '\t'))
					line = line.substring(0, commentIdx).trim()

				if (
					line.startsWith("0.0.0.0 ") ||
					line.startsWith("127.0.0.1 ") ||
					line.startsWith("0.0.0.0\t") ||
					line.startsWith("127.0.0.1\t") ||
					line.startsWith("::1 ") ||
					line.startsWith("::1\t") ||
					line.startsWith(":: ") ||
					line.startsWith("::\t")
				) {
					val ws = line.indexOfFirst { it == ' ' || it == '\t' }
					line = line.substring(ws + 1).trim().split(Regex("\\s+")).firstOrNull().orEmpty()
				}

				val dollarIdx = line.indexOf('$')
				if (dollarIdx >= 0) {
					val mods = line.substring(dollarIdx + 1).lowercase()
					if (
						mods.contains("badfilter") ||
						mods.contains("elemhide") ||
						mods.contains("generichide") ||
						mods.contains("specifichide") ||
						mods.contains("csp=") ||
						mods.contains("removeparam") ||
						mods.contains("popup")
					) {
						return@mapNotNull null
					}
					line = line.substring(0, dollarIdx).trim()
				}

				val isAllow = line.startsWith("@@")
				val clean = line
					.removePrefix("@@")
					.removePrefix("||")
					.removeSuffix("^")
					.removeSuffix("|")
					.trim()
				if (clean.isEmpty() || clean == "localhost" || clean == "0.0.0.0" || clean == "127.0.0.1")
					return@mapNotNull null

				val isWildcard = clean.contains('*') || clean.contains('?')
				val isRoute = clean.contains('/')
				CustomRule(
					pattern = clean,
					matchMode = if (isWildcard) MODE_WILDCARD else MODE_EXACT,
					isAllow = isAllow,
					isRoute = isRoute,
					isEnabled = true,
				)
			}
			.toList()
	}
}

fun sanitizeBlocklistId(raw: String): String {
	return raw.trim()
		.replace(Regex("[^a-zA-Z0-9_-]"), "_")
		.trim('_')
		.take(64)
}

internal fun parseStringSetMapJson(raw: String): Map<String, Set<String>> {
	return runCatching {
		parseStringSetMapJsonObj(JSONObject(raw))
	}.getOrDefault(emptyMap())
}

internal fun parseStringSetMapJsonObj(obj: JSONObject): Map<String, Set<String>> {
	val out = LinkedHashMap<String, Set<String>>()
	val keys = obj.keys()
	while (keys.hasNext()) {
		val k = keys.next().trim().lowercase()
		if (k.isEmpty())
			continue
		val arr = obj.optJSONArray(k) ?: continue
		val set = LinkedHashSet<String>(arr.length())
		for (i in 0 until arr.length()) {
			val v = arr.optString(i, "").trim()
			if (v.isNotEmpty())
				set.add(v)
		}
		if (set.isNotEmpty())
			out[k] = set
	}
	return out
}

internal fun stringSetMapToJsonObject(map: Map<String, Set<String>>): JSONObject {
	val obj = JSONObject()
	for ((k, v) in map) {
		val cleanKey = k.trim().lowercase()
		if (cleanKey.isEmpty() || v.isEmpty())
			continue
		val arr = JSONArray()
		for (item in v) {
			val t = item.trim()
			if (t.isNotEmpty())
				arr.put(t)
		}
		if (arr.length() > 0)
			obj.put(cleanKey, arr)
	}
	return obj
}

internal fun encodeStringSetMapJson(map: Map<String, Set<String>>): String {
	return stringSetMapToJsonObject(map).toString()
}
