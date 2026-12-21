package com.renwixx.trueadblocker.engine

import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.MODE_EXACT
import com.renwixx.trueadblocker.data.MODE_REGEX
import com.renwixx.trueadblocker.data.MODE_WILDCARD
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_ALL_MASK
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_DOCUMENT
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_FONT
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_IMAGE
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_MEDIA
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_OTHER
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_PING
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_SCRIPT
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_STYLESHEET
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_SUBDOCUMENT
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_WEBSOCKET
import com.renwixx.trueadblocker.engine.RuleEngine.Companion.RES_XHR
import java.net.IDN

private val IGNORED_HOSTS = setOf(
	"localhost",
	"localhost.localdomain",
	"local",
	"broadcasthost",
	"ip6-localhost",
	"ip6-loopback",
	"ip6-localnet",
	"ip6-mcastprefix",
	"ip6-allnodes",
	"ip6-allrouters",
	"ip6-allhosts",
	"0.0.0.0",
	"127.0.0.1",
	"::1",
	"::",
)

fun normalizeHost(input: String): String {
	var s = input.trim().removeSurrounding("[", "]").lowercase()
	if (s.endsWith('.'))
		s = s.dropLast(1)
	if (s.isNotEmpty() && !s.contains('*') && !s.contains('?') && !s.contains('/') && s.any { it.code > 127 })
		s = runCatching { IDN.toASCII(s, IDN.ALLOW_UNASSIGNED).lowercase() }.getOrDefault(s)

	return s
}

private val MULTI_LEVEL_TLDS = setOf(
	"co.uk", "org.uk", "ac.uk", "gov.uk",
	"com.ua", "org.ua", "net.ua", "in.ua", "kiev.ua",
	"com.au", "net.au", "org.au",
	"com.br", "net.br", "org.br",
	"co.jp", "ne.jp", "or.jp", "ac.jp",
	"co.kr", "or.kr",
	"com.cn", "net.cn", "org.cn",
	"com.tr", "gen.tr", "org.tr",
	"co.il", "co.in", "co.nz", "co.za",
	"com.mx", "com.ar", "com.pl", "com.sg", "com.hk", "com.tw",
)

inline fun forEachHostAndParent(normHost: String, block: (String) -> Unit) {
	if (normHost.isEmpty())
		return
	block(normHost)
	var dot = normHost.indexOf('.')
	while (dot >= 0 && dot + 1 < normHost.length) {
		block(normHost.substring(dot + 1))
		dot = normHost.indexOf('.', dot + 1)
	}
}

fun matchesHostOrParent(rawHost: String, domains: Set<String>): Boolean {
	if (domains.isEmpty())
		return false
	val host = rawHost.trim().lowercase().trimEnd('.')
	if (host.isEmpty())
		return false
	forEachHostAndParent(host) { zone ->
		if (domains.contains(zone))
			return true
	}
	return false
}

fun extractRegistrableDomain(rawHost: String): String {
	val host = normalizeHost(rawHost)
	if (host.isEmpty() || host.contains(':') || host.all { it.isDigit() || it == '.' })
		return host
	val dots = ArrayList<Int>(4)
	for (i in host.indices) {
		if (host[i] == '.')
			dots.add(i)
	}
	if (dots.size <= 1)
		return host

	val lastTwo = host.substring(dots[dots.size - 2] + 1)
	val lastLabel = host.substring(dots.last() + 1)
	val prevLabel = host.substring(dots[dots.size - 2] + 1, dots.last())
	val isMultipartTld = MULTI_LEVEL_TLDS.contains(lastTwo) || (
		lastLabel.length == 2 && prevLabel.length in 2..3 &&
			(prevLabel == "co" || prevLabel == "com" || prevLabel == "org" || prevLabel == "net" || prevLabel == "gov" || prevLabel == "edu" || prevLabel == "ac")
		)

	if (isMultipartTld && dots.size >= 3)
		return host.substring(dots[dots.size - 3] + 1)

	return lastTwo
}

fun classifyRequestTypeMask(
	method: String,
	pathAndQuery: String,
	acceptHeader: String,
	secDest: String,
	isWebSocket: Boolean,
): Int {
	if (isWebSocket)
		return RES_WEBSOCKET

	val dest = secDest.trim().lowercase()
	when (dest) {
		"script", "worker", "sharedworker", "serviceworker", "audioworklet", "paintworklet" -> return RES_SCRIPT
		"image" -> return RES_IMAGE
		"style" -> return RES_STYLESHEET
		"iframe", "frame", "fencedframe", "embed" -> return RES_SUBDOCUMENT
		"document" -> return RES_DOCUMENT
		"audio", "video", "track" -> return RES_MEDIA
		"font" -> return RES_FONT
		"object" -> return RES_OTHER
	}

	if (method.equals("POST", ignoreCase = true) && dest == "empty")
		return RES_XHR or RES_PING

	val cleanPath = pathAndQuery.substringBefore('?').substringBefore('#').lowercase()
	val accept = acceptHeader.lowercase()

	if (cleanPath.endsWith(".js") || cleanPath.endsWith(".mjs") || accept.contains("javascript"))
		return RES_SCRIPT
	if (cleanPath.endsWith(".css") || accept.contains("text/css"))
		return RES_STYLESHEET
	if (
		cleanPath.endsWith(".png") || cleanPath.endsWith(".jpg") || cleanPath.endsWith(".jpeg") ||
		cleanPath.endsWith(".gif") || cleanPath.endsWith(".webp") || cleanPath.endsWith(".svg") ||
		cleanPath.endsWith(".ico") || cleanPath.endsWith(".avif") || accept.startsWith("image/")
	) {
		return RES_IMAGE
	}
	if (
		cleanPath.endsWith(".woff2") || cleanPath.endsWith(".woff") ||
		cleanPath.endsWith(".ttf") || cleanPath.endsWith(".otf")
	) {
		return RES_FONT
	}
	if (
		cleanPath.endsWith(".mp4") || cleanPath.endsWith(".webm") ||
		cleanPath.endsWith(".m3u8") || cleanPath.endsWith(".mp3")
	) {
		return RES_MEDIA
	}
	if (accept.contains("text/html"))
		return RES_DOCUMENT
	if (dest == "empty" || accept.contains("application/json") || accept.contains("*/*"))
		return RES_XHR

	return RES_OTHER
}

fun validateRegex(pattern: String): String? {
	return try {
		Regex(pattern, RegexOption.IGNORE_CASE)
		null
	} catch (e: Exception) {
		e.message ?: "Invalid regular expression"
	}
}

fun compileCustomRule(rule: CustomRule): CompiledCustomRule? {
	val rawPat = rule.pattern.trim()
	if (rawPat.isEmpty())
		return null
	val apps = rule.targetAppSet()

	if (rule.matchMode == MODE_REGEX) {
		val rx = runCatching { Regex(rawPat, RegexOption.IGNORE_CASE) }.getOrNull() ?: return null
		return CompiledCustomRule(rule, rawPat, true, rx, apps)
	}

	val lower = rawPat.lowercase()
	val hasScheme = lower.startsWith("http://") ||
		lower.startsWith("https://") ||
		lower.startsWith("ws://") ||
		lower.startsWith("wss://")

	val cleaned = if (!rule.isRoute && !hasScheme) {
		val stripped = lower.removePrefix("||").removeSuffix("^").trimEnd('.')
		if (stripped.startsWith("*.")) {
			"*.${normalizeHost(stripped.substring(2))}"
		} else {
			normalizeHost(stripped)
		}
	} else {
		lower
	}

	return CompiledCustomRule(rule, cleaned, hasScheme, null, apps)
}

fun testSingleCustomRule(rule: CustomRule, sampleInput: String): Boolean {
	val compiled = compileCustomRule(rule) ?: return false
	val s = sampleInput.trim()
	if (s.isEmpty())
		return false

	val schemeIdx = s.indexOf("://")
	val withoutScheme = if (schemeIdx >= 0) s.substring(schemeIdx + 3) else s
	val slashIdx = withoutScheme.indexOf('/')
	val hostPart = normalizeHost(if (slashIdx >= 0) withoutScheme.substring(0, slashIdx) else withoutScheme)
	val pathPart = if (slashIdx >= 0) withoutScheme.substring(slashIdx) else "/"
	val fullUrl = if (schemeIdx >= 0) s else "https://$hostPart$pathPart"
	val hostWithPath = "$hostPart$pathPart"

	return if (!rule.isRoute) {
		matchesCustomDomain(hostPart, compiled)
	} else {
		matchesCustomFull(fullUrl, hostPart, hostWithPath, compiled)
	}
}

internal fun matchesCustomDomain(host: String, r: CompiledCustomRule): Boolean {
	return when (r.raw.matchMode) {
		MODE_EXACT -> host == r.normPattern
		MODE_WILDCARD -> {
			if (r.normPattern.startsWith("*.")) {
				val base = r.normPattern.substring(2)
				host == base || (host.endsWith(base) && host.length > base.length && host[host.length - base.length - 1] == '.')
			} else {
				globMatch(host, r.normPattern)
			}
		}
		MODE_REGEX -> r.compiledRegex?.containsMatchIn(host) == true
		else -> false
	}
}

internal fun matchesCustomFull(
	fullUrl: String,
	host: String,
	hostWithPath: String,
	r: CompiledCustomRule,
): Boolean {
	if (!r.raw.isRoute)
		return matchesCustomDomain(host, r)

	val candidate = if (r.isSchemeIncluded) fullUrl else hostWithPath
	return when (r.raw.matchMode) {
		MODE_EXACT -> {
			if (candidate.equals(r.normPattern, ignoreCase = true))
				return true
			if (candidate.startsWith(r.normPattern, ignoreCase = true) && candidate.length > r.normPattern.length) {
				val nextChar = candidate[r.normPattern.length]
				nextChar == '/' || nextChar == '?' || nextChar == '#'
			} else {
				false
			}
		}
		MODE_WILDCARD -> globMatch(candidate, r.normPattern)
		MODE_REGEX -> r.compiledRegex?.containsMatchIn(fullUrl) == true ||
			r.compiledRegex?.containsMatchIn(hostWithPath) == true
		else -> false
	}
}

internal fun formatCustomSource(rule: CustomRule): String {
	val action = if (rule.isAllow) "Allowed" else "Blocked"
	val mode = when (rule.matchMode) {
		MODE_WILDCARD -> "Wildcard"
		MODE_REGEX -> "Regex"
		else -> "Exact"
	}
	val scope = if (rule.isRoute) " • Route" else ""
	val noteSuffix = if (rule.note.isNotBlank()) " — ${rule.note}" else ""

	return "Custom Rule ($action • $mode$scope)$noteSuffix"
}

internal fun matchesZoneSet(host: String, zones: Set<String>): String? {
	if (zones.isEmpty())
		return null
	forEachHostAndParent(host) { zone ->
		if (zones.contains(zone))
			return zone
	}
	return null
}

internal fun matchesZoneMap(host: String, zones: Map<String, String>): Pair<String, String>? {
	if (zones.isEmpty())
		return null
	forEachHostAndParent(host) { zone ->
		zones[zone]?.let { return zone to it }
	}
	return null
}

internal fun matchesHostRouteMap(
	host: String,
	hostWithPath: String,
	isWebSocket: Boolean,
	reqTypeMask: Int,
	isThirdParty: Boolean?,
	map: Map<String, List<FastRouteRule>>,
): FastRouteRule? {
	if (map.isEmpty())
		return null

	map[host]?.let { list ->
		for (r in list) {
			if (r.matchesContext(isWebSocket, reqTypeMask, isThirdParty) && adblockWildcardMatch(hostWithPath, r.pattern))
				return r
		}
	}

	var dot = host.indexOf('.')
	while (dot >= 0 && dot + 1 < host.length) {
		val parent = host.substring(dot + 1)
		map[parent]?.let { list ->
			for (r in list) {
				val subPath = hostWithPath.substring(dot + 1)
				if (r.matchesContext(isWebSocket, reqTypeMask, isThirdParty) && adblockWildcardMatch(subPath, r.pattern))
					return r
			}
		}
		dot = host.indexOf('.', dot + 1)
	}

	return null
}

internal fun matchesTokenRoutes(
	fullUrl: String,
	hostWithPath: String,
	isWebSocket: Boolean,
	reqTypeMask: Int,
	isThirdParty: Boolean?,
	tokenMap: Map<String, List<FastRouteRule>>,
): FastRouteRule? {
	if (tokenMap.isEmpty())
		return null

	var i = 0
	val len = fullUrl.length
	while (i < len) {
		while (i < len && !isAlphaNumAscii(fullUrl[i]))
			i++
		val start = i
		while (i < len && isAlphaNumAscii(fullUrl[i]))
			i++
		val wordLen = i - start
		if (wordLen >= 4) {
			val tok = fullUrl.substring(start, i).lowercase()
			tokenMap[tok]?.let { rules ->
				for (r in rules) {
					if (!r.matchesContext(isWebSocket, reqTypeMask, isThirdParty))
						continue
					val target = if (r.isHostAnchored) hostWithPath else fullUrl
					if (adblockWildcardMatch(target, r.pattern))
						return r
				}
			}
		}
	}

	return null
}

fun globMatch(text: String, pattern: String): Boolean {
	var ti = 0
	var pi = 0
	var starIdx = -1
	var matchIdx = 0
	val tLen = text.length
	val pLen = pattern.length

	while (ti < tLen) {
		if (pi < pLen && (pattern[pi] == '?' || pattern[pi].equals(text[ti], ignoreCase = true))) {
			ti++
			pi++
		} else if (pi < pLen && pattern[pi] == '*') {
			starIdx = pi
			matchIdx = ti
			pi++
		} else if (starIdx != -1) {
			pi = starIdx + 1
			matchIdx++
			ti = matchIdx
		} else {
			return false
		}
	}

	while (pi < pLen && pattern[pi] == '*')
		pi++

	return pi == pLen
}

// Adblock '^' matches either end of URL or any separator character outside [a-zA-Z0-9_.-%]
fun adblockWildcardMatch(text: String, pattern: String): Boolean {
	var ti = 0
	var pi = 0
	var starIdx = -1
	var matchIdx = 0
	val tLen = text.length
	val pLen = pattern.length

	while (ti < tLen) {
		if (pi < pLen) {
			val pc = pattern[pi]
			if (pc == '*') {
				starIdx = pi
				matchIdx = ti
				pi++
				continue
			}
			if (pc == '^' && isAdblockSeparator(text[ti])) {
				ti++
				pi++
				continue
			}
			if (pc != '^' && pc.equals(text[ti], ignoreCase = true)) {
				ti++
				pi++
				continue
			}
		}

		if (starIdx != -1) {
			pi = starIdx + 1
			matchIdx++
			ti = matchIdx
		} else {
			return false
		}
	}

	while (pi < pLen && pattern[pi] == '*')
		pi++
	if (pi < pLen && pattern[pi] == '^') {
		var tail = pi + 1
		while (tail < pLen && pattern[tail] == '*')
			tail++
		if (tail == pLen)
			return true
	}

	return pi == pLen
}

internal fun isAdblockSeparator(c: Char): Boolean {
	if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9')
		return false

	return c != '_' && c != '-' && c != '.' && c != '%'
}

internal fun isAlphaNumAscii(c: Char): Boolean {
	return c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9'
}

internal fun isValidDomain(s: String): Boolean {
	if (s.length < 3 || s.length > 253 || !s.contains('.'))
		return false
	if (IGNORED_HOSTS.contains(s))
		return false
	if (s.startsWith('.') || s.endsWith('.') || s.contains(".."))
		return false

	for (c in s) {
		val isOk = (c in 'a'..'z') || (c in '0'..'9') || c == '.' || c == '-' || c == '_'
		if (!isOk)
			return false
	}

	return true
}
