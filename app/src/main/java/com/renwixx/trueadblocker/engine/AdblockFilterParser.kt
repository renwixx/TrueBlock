package com.renwixx.trueadblocker.engine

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

private fun putMergedSource(
	map: MutableMap<String, String>,
	key: String,
	addedSource: String,
	pool: MutableMap<String, String>,
) {
	val prev = map[key]
	if (prev == null) {
		map[key] = addedSource
		return
	}
	if (prev == addedSource || prev.contains(addedSource))
		return
	val commaCount = prev.count { it == ',' }
	val combined = if (commaCount >= 2) {
		if (prev.endsWith("...")) prev else "$prev, ..."
	} else {
		"$prev, $addedSource"
	}
	map[key] = pool.getOrPut(combined) { combined }
}

internal fun compactRuleSets(
	allowExact: Map<String, String>,
	allowZones: Map<String, String>,
	blockExact: MutableMap<String, String>,
	blockZones: MutableMap<String, String>,
	hostRouteBlocks: MutableMap<String, MutableList<FastRouteRule>>,
	sourcePool: MutableMap<String, String> = HashMap(),
) {
	if (blockZones.isNotEmpty()) {
		val redundantZones = ArrayList<String>()
		for (zone in blockZones.keys) {
			var dot = zone.indexOf('.')
			while (dot >= 0 && dot + 1 < zone.length) {
				val parent = zone.substring(dot + 1)
				if (blockZones.containsKey(parent)) {
					redundantZones.add(zone)
					break
				}
				dot = zone.indexOf('.', dot + 1)
			}
		}
		for (rz in redundantZones)
			blockZones.remove(rz)
	}

	if (blockExact.isNotEmpty() && blockZones.isNotEmpty()) {
		val it = blockExact.entries.iterator()
		while (it.hasNext()) {
			val entry = it.next()
			val host = entry.key
			val zoneHit = matchesZoneMap(host, blockZones)
			if (zoneHit != null) {
				if (zoneHit.first == host)
					putMergedSource(blockZones, host, entry.value, sourcePool)
				it.remove()
			}
		}
	}

	if (hostRouteBlocks.isNotEmpty() && blockZones.isNotEmpty()) {
		val allowedRootsAndParents = HashSet<String>(allowExact.size + allowZones.size)
		for (a in allowExact.keys)
			addSelfAndParents(a, allowedRootsAndParents)
		for (a in allowZones.keys)
			addSelfAndParents(a, allowedRootsAndParents)

		val it = hostRouteBlocks.entries.iterator()
		while (it.hasNext()) {
			val dom = it.next().key
			val isAnySubAllowed = allowedRootsAndParents.contains(dom) || matchesZoneMap(dom, allowZones) != null
			if (!isAnySubAllowed && matchesZoneMap(dom, blockZones) != null)
				it.remove()
		}
	}
}

private fun addSelfAndParents(host: String, dst: MutableSet<String>) {
	forEachHostAndParent(host) { dst.add(it) }
}

internal fun compileChunkedHideCss(selectors: List<String>, chunkSize: Int): String {
	if (selectors.isEmpty())
		return ""
	val step = chunkSize.coerceAtLeast(1)
	val sb = StringBuilder(selectors.size * 36)
	var i = 0
	while (i < selectors.size) {
		val end = minOf(i + step, selectors.size)
		for (j in i until end) {
			if (j > i)
				sb.append(',')
			sb.append(selectors[j])
		}
		sb.append("{display:none!important}")
		i = end
	}
	return sb.toString()
}

internal fun isBalancedAndSafeCssSelector(rawSel: String): Boolean {
	val sel = rawSel.trim()
	if (sel.isEmpty() || sel.startsWith(',') || sel.endsWith(',') || sel.startsWith('/'))
		return false
	var inSingle = false
	var inDouble = false
	var escaped = false
	var parenDepth = 0
	var bracketDepth = 0
	for (c in sel) {
		if (escaped) {
			escaped = false
			continue
		}
		if (c == '\\') {
			escaped = true
			continue
		}
		if (inSingle) {
			if (c == '\'') inSingle = false
			continue
		}
		if (inDouble) {
			if (c == '"') inDouble = false
			continue
		}
		when (c) {
			'\'' -> inSingle = true
			'"' -> inDouble = true
			'(' -> parenDepth++
			')' -> {
				parenDepth--
				if (parenDepth < 0) return false
			}
			'[' -> bracketDepth++
			']' -> {
				bracketDepth--
				if (bracketDepth < 0) return false
			}
			'{', '}', '<', ';', '\r', '\n' -> return false
		}
	}
	return !escaped && !inSingle && !inDouble && parenDepth == 0 && bracketDepth == 0
}

private fun isStandardCssSelector(sel: String): Boolean {
	if (sel.length !in 2..220)
		return false
	if (sel.startsWith("+js(") || sel.startsWith('^') || sel.startsWith("script:"))
		return false
	if (!isBalancedAndSafeCssSelector(sel))
		return false
	val lower = sel.lowercase()
	if (
		lower.contains(":has(") ||
		lower.contains(":has-text(") ||
		lower.contains(":xpath(") ||
		lower.contains(":style(") ||
		lower.contains(":matches-css(") ||
		lower.contains(":matches-attr(") ||
		lower.contains(":matches-path(") ||
		lower.contains(":matches-media(") ||
		lower.contains(":min-text-length(") ||
		lower.contains(":watch-attr(") ||
		lower.contains(":others(") ||
		lower.contains(":nth-ancestor(") ||
		lower.contains(":upward(") ||
		lower.contains(":remove(") ||
		lower.contains(":remove-attr(") ||
		lower.contains(":remove-class(") ||
		lower.contains(":shadow(") ||
		lower.contains("::shadow") ||
		lower.contains("/deep/") ||
		lower.contains(">>>") ||
		lower.contains(":-abp-") ||
		lower.contains(":contains(")
	) {
		return false
	}

	return true
}

private class ParsedModifiers(
	val isWebSocketOnly: Boolean,
	val typeMask: Int,
	val partyMode: Int,
) {
	val isUnconditional: Boolean
		get() = !isWebSocketOnly && typeMask == 0 && partyMode == FastRouteRule.PARTY_ANY
}

private fun parseAdblockModifiers(modsRaw: String): ParsedModifiers? {
	var isWsOnly = false
	var posTypes = 0
	var negTypes = 0
	var hasNegType = false
	var party = FastRouteRule.PARTY_ANY

	for (rawTok in modsRaw.split(',')) {
		val m = rawTok.trim()
		if (m.isEmpty())
			continue
		when (m) {
			"important", "all", "match-case" -> {}
			"3p", "third-party" -> party = FastRouteRule.PARTY_THIRD_ONLY
			"~3p", "~third-party", "1p", "first-party" -> party = FastRouteRule.PARTY_FIRST_ONLY
			"websocket" -> {
				isWsOnly = true
				posTypes = posTypes or RES_WEBSOCKET
			}
			"~websocket" -> {
				hasNegType = true
				negTypes = negTypes or RES_WEBSOCKET
			}
			"script" -> posTypes = posTypes or RES_SCRIPT
			"~script" -> {
				hasNegType = true
				negTypes = negTypes or RES_SCRIPT
			}
			"image" -> posTypes = posTypes or RES_IMAGE
			"~image" -> {
				hasNegType = true
				negTypes = negTypes or RES_IMAGE
			}
			"stylesheet", "css" -> posTypes = posTypes or RES_STYLESHEET
			"~stylesheet", "~css" -> {
				hasNegType = true
				negTypes = negTypes or RES_STYLESHEET
			}
			"xmlhttprequest", "xhr" -> posTypes = posTypes or RES_XHR
			"~xmlhttprequest", "~xhr" -> {
				hasNegType = true
				negTypes = negTypes or RES_XHR
			}
			"subdocument", "frame" -> posTypes = posTypes or RES_SUBDOCUMENT
			"~subdocument", "~frame" -> {
				hasNegType = true
				negTypes = negTypes or RES_SUBDOCUMENT
			}
			"media" -> posTypes = posTypes or RES_MEDIA
			"~media" -> {
				hasNegType = true
				negTypes = negTypes or RES_MEDIA
			}
			"font" -> posTypes = posTypes or RES_FONT
			"~font" -> {
				hasNegType = true
				negTypes = negTypes or RES_FONT
			}
			"ping", "beacon" -> posTypes = posTypes or RES_PING
			"~ping", "~beacon" -> {
				hasNegType = true
				negTypes = negTypes or RES_PING
			}
			"document", "doc" -> posTypes = posTypes or RES_DOCUMENT
			"~document", "~doc" -> {
				hasNegType = true
				negTypes = negTypes or RES_DOCUMENT
			}
			"other", "object", "object-subrequest" -> posTypes = posTypes or RES_OTHER
			"~other", "~object" -> {
				hasNegType = true
				negTypes = negTypes or RES_OTHER
			}
			else -> return null
		}
	}

	val finalMask = when {
		posTypes != 0 && !hasNegType -> {
			if (posTypes == RES_WEBSOCKET) 0 else posTypes
		}
		posTypes != 0 && hasNegType -> posTypes and negTypes.inv()
		hasNegType -> RES_ALL_MASK and negTypes.inv()
		else -> 0
	}
	if ((posTypes != 0 || hasNegType) && finalMask == 0 && !isWsOnly)
		return null

	return ParsedModifiers(
		isWebSocketOnly = isWsOnly && (finalMask == 0 || finalMask == RES_WEBSOCKET),
		typeMask = if (isWsOnly && finalMask == RES_WEBSOCKET) 0 else finalMask,
		partyMode = party,
	)
}

internal fun parseLineIntoSets(
	rawLine: String,
	listTitle: String,
	allowExact: MutableMap<String, String>,
	allowZones: MutableMap<String, String>,
	blockExact: MutableMap<String, String>,
	blockZones: MutableMap<String, String>,
	hostRouteAllows: MutableMap<String, MutableList<FastRouteRule>>,
	hostRouteBlocks: MutableMap<String, MutableList<FastRouteRule>>,
	tokenRouteAllows: MutableMap<String, MutableList<FastRouteRule>>,
	tokenRouteBlocks: MutableMap<String, MutableList<FastRouteRule>>,
	fallbackRouteBlocks: MutableList<FastRouteRule>,
	seenRouteKeys: MutableSet<String>? = null,
	sourcePool: MutableMap<String, String> = HashMap(),
	genericCosmetics: MutableSet<String>? = null,
	domainCosmetics: MutableMap<String, MutableList<String>>? = null,
	domainCosmeticExceptions: MutableMap<String, MutableSet<String>>? = null,
	removeParams: MutableSet<String>? = null,
): Boolean? {
	var line = rawLine.trim()
	if (line.isEmpty() || line[0] == '!' || line[0] == '[')
		return null
	if (line[0] == '#' && !line.startsWith("##") && !line.startsWith("#@#"))
		return null
	if (line.contains("#?#") || line.contains("#$#") || line.contains("#%#"))
		return null

	val cosAllowIdx = line.indexOf("#@#")
	if (cosAllowIdx >= 0) {
		if (domainCosmeticExceptions == null)
			return null
		val domainsPart = line.substring(0, cosAllowIdx).trim()
		val selector = line.substring(cosAllowIdx + 3).trim()
		if (domainsPart.isNotEmpty() && isStandardCssSelector(selector)) {
			for (rawDom in domainsPart.split(',')) {
				val d = normalizeHost(rawDom.removePrefix("~"))
				if (isValidDomain(d)) {
					val exSet = domainCosmeticExceptions.getOrPut(d) { HashSet(2) }
					if (exSet.size < 256)
						exSet.add(selector)
				}
			}
		}
		return null
	}

	val cosIdx = line.indexOf("##")
	if (cosIdx >= 0) {
		if (genericCosmetics == null && domainCosmetics == null)
			return null
		val domainsPart = line.substring(0, cosIdx).trim()
		val selector = line.substring(cosIdx + 2).trim()
		if (!isStandardCssSelector(selector))
			return null

		if (domainsPart.isEmpty() || domainsPart == "*") {
			if (genericCosmetics != null && genericCosmetics.size < 5000)
				genericCosmetics.add(selector)
		} else {
			val posDoms = ArrayList<String>(2)
			val negDoms = ArrayList<String>(2)
			for (rawDom in domainsPart.split(',')) {
				val trimmedDom = rawDom.trim()
				if (trimmedDom.startsWith('~')) {
					val nd = normalizeHost(trimmedDom.substring(1))
					if (isValidDomain(nd))
						negDoms.add(nd)
				} else {
					val pd = normalizeHost(trimmedDom)
					if (isValidDomain(pd))
						posDoms.add(pd)
				}
			}

			if (posDoms.isEmpty() && negDoms.isNotEmpty()) {
				if (genericCosmetics != null && genericCosmetics.size < 5000)
					genericCosmetics.add(selector)
			} else if (domainCosmetics != null) {
				for (d in posDoms) {
					val list = domainCosmetics.getOrPut(d) { ArrayList(2) }
					if (list.size < 128 && !list.contains(selector))
						list.add(selector)
				}
			}

			if (domainCosmeticExceptions != null && negDoms.isNotEmpty()) {
				for (nd in negDoms) {
					val exSet = domainCosmeticExceptions.getOrPut(nd) { HashSet(2) }
					if (exSet.size < 256)
						exSet.add(selector)
				}
			}
		}
		return null
	}

	val wsCommentIdx = findInlineCommentIndex(line)
	if (wsCommentIdx > 0)
		line = line.substring(0, wsCommentIdx).trim()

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
		val hashAny = line.indexOf('#')
		val cleanHostsLine = if (hashAny >= 0) line.substring(0, hashAny).trim() else line
		val spaceIdx = cleanHostsLine.indexOfFirst { it == ' ' || it == '\t' }
		if (spaceIdx > 0) {
			var isAdded = false
			val tail = cleanHostsLine.substring(spaceIdx + 1)
			for (tok in tail.split(' ', '\t')) {
				if (tok.isEmpty())
					continue
				val host = normalizeHost(tok)
				if (isValidDomain(host)) {
					putMergedSource(blockExact, host, listTitle, sourcePool)
					isAdded = true
				}
			}
			if (isAdded)
				return false
		}
		return null
	}

	if (line.startsWith("address=/")) {
		val inner = line.removePrefix("address=/").substringBefore('/')
		val host = normalizeHost(inner)
		if (isValidDomain(host)) {
			putMergedSource(blockZones, host, listTitle, sourcePool)
			return false
		}
		return null
	}

	if (line.startsWith("*.") && !line.contains('/')) {
		val host = normalizeHost(line.substring(2))
		if (isValidDomain(host)) {
			putMergedSource(blockZones, host, listTitle, sourcePool)
			return false
		}
		return null
	}

	if (!line.contains('$') && !line.contains('/') && !line.contains('*') && !line.contains('^') && !line.startsWith("||") && !line.startsWith("@@")) {
		val host = normalizeHost(line)
		if (isValidDomain(host)) {
			putMergedSource(blockZones, host, listTitle, sourcePool)
			return false
		}
		return null
	}

	val isAllow = line.startsWith("@@")
	if (isAllow)
		line = line.substring(2)

	var parsedMods = DEFAULT_PARSED_MODS
	val dollarIdx = line.indexOf('$')
	if (dollarIdx >= 0) {
		val patPart = line.substring(0, dollarIdx).trim()
		val mods = line.substring(dollarIdx + 1).lowercase()
		if (!isAllow && removeParams != null && mods.contains("removeparam=") && !mods.contains("domain=")) {
			val isGlobalPattern = patPart.isEmpty() ||
				patPart == "*" ||
				patPart == "||*" ||
				patPart == "http://*" ||
				patPart == "https://*"
			if (isGlobalPattern) {
				for (tok in mods.split(',')) {
					val m = tok.trim()
					if (m.startsWith("removeparam=")) {
						val rp = m.substring("removeparam=".length).trim()
						if (rp.length in 2..64 && !rp.startsWith('/') && !rp.startsWith('~') && !rp.contains('|') && !rp.contains('*'))
							removeParams.add(rp)
					}
				}
			}
			return null
		}
		if (
			mods.contains("badfilter") ||
			mods.contains("elemhide") ||
			mods.contains("generichide") ||
			mods.contains("specifichide") ||
			mods.contains("csp=") ||
			mods.contains("removeparam") ||
			mods.contains("redirect-rule=") ||
			mods.contains("redirect=") ||
			mods.contains("domain=") ||
			mods.contains("popup")
		) {
			return null
		}
		parsedMods = parseAdblockModifiers(mods) ?: return null
		line = patPart
	}

	if (line.isEmpty() || (line.startsWith('/') && line.endsWith('/')))
		return null

	if (line.startsWith("||")) {
		val body = line.substring(2)
		val slashIdx = body.indexOf('/')
		val caretIdx = body.indexOf('^')
		val sepIdx = when {
			slashIdx >= 0 && caretIdx in 0 until slashIdx -> caretIdx
			slashIdx >= 0 -> slashIdx
			caretIdx >= 0 && caretIdx < body.length - 1 -> caretIdx
			else -> -1
		}

		if (sepIdx < 0) {
			val cleanHost = normalizeHost(body.removeSuffix("^").removeSuffix("|"))
			if (isValidDomain(cleanHost)) {
				if (parsedMods.isUnconditional) {
					if (isAllow)
						putMergedSource(allowZones, cleanHost, listTitle, sourcePool)
					else
						putMergedSource(blockZones, cleanHost, listTitle, sourcePool)
					return false
				}

				val pat = "$cleanHost^*"
				val dedupKey = "$isAllow|1|${parsedMods.isWebSocketOnly}|${parsedMods.typeMask}|${parsedMods.partyMode}|$pat"
				if (seenRouteKeys != null && !seenRouteKeys.add(dedupKey))
					return null
				val rule = FastRouteRule(
					pattern = pat,
					isHostAnchored = true,
					isWebSocketOnly = parsedMods.isWebSocketOnly,
					sourceTitle = listTitle,
					displayRule = "||$cleanHost^",
					typeMask = parsedMods.typeMask,
					partyMode = parsedMods.partyMode,
				)
				val targetMap = if (isAllow) hostRouteAllows else hostRouteBlocks
				targetMap.getOrPut(cleanHost) { ArrayList(2) }.add(rule)
				return true
			}
		} else {
			val rawDomain = normalizeHost(body.substring(0, sepIdx).removeSuffix("^"))
			if (isValidDomain(rawDomain)) {
				val isEndPipe = body.endsWith('|')
				val trimmedBody = if (isEndPipe) body.dropLast(1) else body
				val pat = "$rawDomain${trimmedBody.substring(sepIdx).lowercase()}".let { p ->
					if (isEndPipe || p.endsWith('*')) p else "$p*"
				}
				val dedupKey = "$isAllow|1|${parsedMods.isWebSocketOnly}|${parsedMods.typeMask}|${parsedMods.partyMode}|$pat"
				if (seenRouteKeys != null && !seenRouteKeys.add(dedupKey))
					return null
				val rule = FastRouteRule(
					pattern = pat,
					isHostAnchored = true,
					isWebSocketOnly = parsedMods.isWebSocketOnly,
					sourceTitle = listTitle,
					displayRule = "||${body.take(80)}",
					typeMask = parsedMods.typeMask,
					partyMode = parsedMods.partyMode,
				)
				val targetMap = if (isAllow) hostRouteAllows else hostRouteBlocks
				targetMap.getOrPut(rawDomain) { ArrayList(2) }.add(rule)
				return true
			}
		}
	}

	if (line.length < 5)
		return null

	val isStartAnchored = line.startsWith('|')
	val afterLeftPipe = line.removePrefix("|")
	val isEndAnchored = afterLeftPipe.endsWith('|')
	val corePat = if (isEndAnchored) afterLeftPipe.dropLast(1) else afterLeftPipe
	if (corePat.isEmpty())
		return null

	val wildPat = buildString(corePat.length + 2) {
		if (!isStartAnchored && !corePat.startsWith('*'))
			append('*')
		append(corePat.lowercase())
		if (!isEndAnchored && !corePat.endsWith('*'))
			append('*')
	}

	val bestToken = extractBoundedToken(corePat)
	val dedupKey = "$isAllow|0|${parsedMods.isWebSocketOnly}|${parsedMods.typeMask}|${parsedMods.partyMode}|$wildPat"
	if (seenRouteKeys != null && !seenRouteKeys.add(dedupKey))
		return null

	val rule = FastRouteRule(
		pattern = wildPat,
		isHostAnchored = false,
		isWebSocketOnly = parsedMods.isWebSocketOnly,
		sourceTitle = listTitle,
		displayRule = line.take(80),
		typeMask = parsedMods.typeMask,
		partyMode = parsedMods.partyMode,
	)

	if (bestToken != null) {
		val map = if (isAllow) tokenRouteAllows else tokenRouteBlocks
		map.getOrPut(bestToken) { ArrayList(2) }.add(rule)
		return true
	} else if (!isAllow && fallbackRouteBlocks.size < 200) {
		fallbackRouteBlocks.add(rule)
		return true
	}

	return null
}

private val DEFAULT_PARSED_MODS = ParsedModifiers(false, 0, FastRouteRule.PARTY_ANY)

private fun findInlineCommentIndex(line: String): Int {
	for (i in 1 until line.length) {
		if (line[i] == '#' && (line[i - 1] == ' ' || line[i - 1] == '\t'))
			return i
	}

	return -1
}

private fun extractBoundedToken(pattern: String): String? {
	var best: String? = null
	var i = 0
	val n = pattern.length
	while (i < n) {
		while (i < n && !isAlphaNumAscii(pattern[i]))
			i++
		val start = i
		while (i < n && isAlphaNumAscii(pattern[i]))
			i++
		val wordLen = i - start
		if (wordLen >= 4) {
			val leftOk = start == 0 || (pattern[start - 1] != '*' && pattern[start - 1] != '?')
			val rightOk = i == n || (pattern[i] != '*' && pattern[i] != '?')
			if (leftOk && rightOk) {
				val tok = pattern.substring(start, i).lowercase()
				if (tok != "http" && tok != "https" && tok != "html" && (best == null || tok.length > best.length))
					best = tok
			}
		}
	}

	return best
}
