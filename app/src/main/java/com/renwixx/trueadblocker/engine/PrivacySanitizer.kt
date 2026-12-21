package com.renwixx.trueadblocker.engine

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.nio.charset.Charset
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

data class StrippedParamDetail(
	val name: String,
	val originalValue: String,
)

data class SanitizeOutcome(
	val cleanedPathAndQuery: String,
	val removedParams: List<String>,
	val removedDetails: List<StrippedParamDetail> = emptyList(),
)

private class CompiledParamMatcher(
	val sourceText: String,
	val exactNames: Set<String>,
	val prefixes: List<String>,
	val wildcards: List<String>,
)

object PrivacySanitizer {
	private const val MAX_HTML_PLAIN_BYTES = 1_572_864

	@Volatile
	private var _cachedMatcher: CompiledParamMatcher? = null

	fun sanitizePathAndQuery(
		pathAndQuery: String,
		userRulesText: String,
		extraExactParams: Set<String> = emptySet(),
		excludedParams: Set<String> = emptySet(),
	): SanitizeOutcome {
		val qIdx = pathAndQuery.indexOf('?')
		if (qIdx < 0 || qIdx == pathAndQuery.length - 1)
			return SanitizeOutcome(pathAndQuery, emptyList(), emptyList())

		val pathPart = pathAndQuery.substring(0, qIdx)
		val afterQ = pathAndQuery.substring(qIdx + 1)
		val hashIdx = afterQ.indexOf('#')
		val queryStr = if (hashIdx >= 0) afterQ.substring(0, hashIdx) else afterQ
		val fragPart = if (hashIdx >= 0) afterQ.substring(hashIdx) else ""

		if (queryStr.isEmpty() || isCryptographicallySignedQuery(queryStr))
			return SanitizeOutcome(pathAndQuery, emptyList(), emptyList())

		val matcher = getOrCompile(userRulesText)
		var removed: ArrayList<String>? = null
		var removedDetails: ArrayList<StrippedParamDetail>? = null
		val keptSegments = ArrayList<String>(8)

		var start = 0
		val qLen = queryStr.length
		while (start <= qLen) {
			val ampIdx = queryStr.indexOf('&', start)
			val end = if (ampIdx >= 0) ampIdx else qLen
			val seg = queryStr.substring(start, end)

			if (seg.isNotEmpty()) {
				val eqIdx = seg.indexOf('=')
				val rawKey = if (eqIdx >= 0) seg.substring(0, eqIdx) else seg
				val rawVal = if (eqIdx >= 0) seg.substring(eqIdx + 1) else ""
				val decodedKey = if (rawKey.contains('%')) {
					runCatching { URLDecoder.decode(rawKey, "UTF-8") }.getOrDefault(rawKey)
				} else {
					rawKey
				}
				val keyLower = decodedKey.trim().lowercase()

				if (keyLower.isNotEmpty() && !excludedParams.contains(keyLower) && isTrackingParam(keyLower, matcher, extraExactParams)) {
					if (removed == null)
						removed = ArrayList(4)
					if (removedDetails == null)
						removedDetails = ArrayList(4)
					removed.add(keyLower)
					val decodedVal = if (rawVal.contains('%') || rawVal.contains('+')) {
						runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
					} else {
						rawVal
					}
					removedDetails.add(StrippedParamDetail(name = keyLower, originalValue = decodedVal.take(256)))
				} else {
					keptSegments.add(seg)
				}
			}

			if (ampIdx < 0)
				break
			start = ampIdx + 1
		}

		val remList = removed ?: return SanitizeOutcome(pathAndQuery, emptyList(), emptyList())
		val rebuilt = buildString(pathAndQuery.length) {
			append(pathPart)
			if (keptSegments.isNotEmpty()) {
				append('?')
				for (i in keptSegments.indices) {
					if (i > 0)
						append('&')
					append(keptSegments[i])
				}
			}
			append(fragPart)
		}

		return SanitizeOutcome(rebuilt, remList, removedDetails.orEmpty())
	}

	// Preserves signed URLs (AWS SigV4/V2, GCS, Azure SAS, CloudFront) where stripping params invalidates HMAC/RSA signatures
	private fun isCryptographicallySignedQuery(queryStr: String): Boolean {
		val lower = queryStr.lowercase()
		if (
			lower.contains("x-amz-signature=") ||
			lower.contains("awsaccesskeyid=") ||
			lower.contains("x-goog-signature=") ||
			lower.contains("googleaccessid=")
		) {
			return true
		}
		if (lower.contains("sig=") && (lower.contains("sv=") || lower.contains("se=") || lower.contains("sp=")))
			return true
		if (lower.contains("signature=") && (lower.contains("key-pair-id=") || lower.contains("expires=")))
			return true

		return false
	}

	private fun isTrackingParam(
		keyLower: String,
		matcher: CompiledParamMatcher,
		extraExact: Set<String>,
	): Boolean {
		if (matcher.exactNames.contains(keyLower) || extraExact.contains(keyLower))
			return true
		for (pref in matcher.prefixes) {
			if (keyLower.startsWith(pref))
				return true
		}
		for (w in matcher.wildcards) {
			if (RuleEngine.globMatch(keyLower, w))
				return true
		}

		return false
	}

	private fun getOrCompile(rulesText: String): CompiledParamMatcher {
		val cur = _cachedMatcher
		if (cur != null && cur.sourceText == rulesText)
			return cur

		val exact = HashSet<String>(64)
		val prefixes = ArrayList<String>(8)
		val wilds = ArrayList<String>(8)

		val tokens = rulesText.split(',', '\n', ';', ' ', '\t')
		for (raw in tokens) {
			val clean = raw.trim().lowercase()
			if (clean.isEmpty())
				continue
			if (!clean.contains('*') && !clean.contains('?')) {
				exact.add(clean)
			} else if (clean.endsWith('*') && clean.indexOf('*') == clean.length - 1 && !clean.contains('?')) {
				val pref = clean.dropLast(1)
				if (pref.isNotEmpty())
					prefixes.add(pref)
			} else {
				wilds.add(clean)
			}
		}

		return CompiledParamMatcher(rulesText, exact, prefixes, wilds).also {
			_cachedMatcher = it
		}
	}

	data class HtmlInjectionResult(
		val originalHtml: String,
		val injectedBytes: ByteArray,
	)

	fun injectCosmeticCssIntoHtml(
		rawBody: ByteArray,
		isGzipEncoded: Boolean,
		cssContent: String,
		charset: Charset = Charsets.UTF_8,
		isDeflateEncoded: Boolean = false,
		tailCssContent: String = "",
	): ByteArray? {
		return injectCosmeticCssIntoHtmlWithOriginal(
			rawBody = rawBody,
			isGzipEncoded = isGzipEncoded,
			cssContent = cssContent,
			charset = charset,
			isDeflateEncoded = isDeflateEncoded,
			tailCssContent = tailCssContent,
		)?.injectedBytes
	}

	fun injectCosmeticCssIntoHtmlWithOriginal(
		rawBody: ByteArray,
		isGzipEncoded: Boolean,
		cssContent: String,
		charset: Charset = Charsets.UTF_8,
		isDeflateEncoded: Boolean = false,
		tailCssContent: String = "",
	): HtmlInjectionResult? {
		if (cssContent.isBlank() || rawBody.isEmpty())
			return null

		val plainBytes = when {
			isGzipEncoded -> decompressGzipBounded(rawBody, MAX_HTML_PLAIN_BYTES) ?: return null
			isDeflateEncoded -> decompressDeflateBounded(rawBody, MAX_HTML_PLAIN_BYTES) ?: return null
			else -> {
				if (rawBody.size > MAX_HTML_PLAIN_BYTES)
					return null
				rawBody
			}
		}

		val safeCss = sanitizeStyleTagPayload(cssContent)
		if (safeCss.isBlank())
			return null
		val safeTailCss = sanitizeStyleTagPayload(tailCssContent)

		val originalHtml = String(plainBytes, charset)
		val htmlForInject = relaxMetaCspForInlineStyle(originalHtml)
		val styleTag = "<style id=\"tb-cosmetic\">$safeCss</style>"

		val headClose = findSafeTagClose(htmlForInject, "</head>")
		var modified = if (headClose >= 0) {
			StringBuilder(htmlForInject.length + styleTag.length + safeTailCss.length + 48)
				.append(htmlForInject, 0, headClose)
				.append(styleTag)
				.append(htmlForInject, headClose, htmlForInject.length)
				.toString()
		} else {
			val bodyClose = findSafeTagClose(htmlForInject, "</body>")
			if (bodyClose >= 0) {
				StringBuilder(htmlForInject.length + styleTag.length)
					.append(htmlForInject, 0, bodyClose)
					.append(styleTag)
					.append(htmlForInject, bodyClose, htmlForInject.length)
					.toString()
			} else {
				return null
			}
		}

		// Mirror domain/custom rules before </body> (or </html>) so they win cascade order over late <body> <style> chunks
		if (headClose >= 0 && safeTailCss.isNotBlank()) {
			val tailClose = findSafeTagClose(modified, "</body>").let { bodyIdx ->
				if (bodyIdx > headClose) bodyIdx else findSafeTagClose(modified, "</html>")
			}
			if (tailClose > headClose) {
				val tailTag = "<style id=\"tb-cosmetic-end\">$safeTailCss</style>"
				modified = StringBuilder(modified.length + tailTag.length)
					.append(modified, 0, tailClose)
					.append(tailTag)
					.append(modified, tailClose, modified.length)
					.toString()
			}
		}

		return HtmlInjectionResult(
			originalHtml = originalHtml,
			injectedBytes = modified.toByteArray(charset),
		)
	}

	// Relaxes only style-src / style-src-elem so injected <style id="tb-cosmetic"> is never blocked by CSP,
	// while keeping script-src, object-src, connect-src, and default-src restrictions intact.
	fun relaxCspForInlineStyle(cspHeaderValue: String): String {
		if (cspHeaderValue.isBlank())
			return cspHeaderValue

		val policies = cspHeaderValue.split(',')
		var anyChanged = false
		val outPolicies = ArrayList<String>(policies.size)

		for (rawPolicy in policies) {
			val policy = rawPolicy.trim()
			if (policy.isEmpty()) {
				outPolicies.add(policy)
				continue
			}

			val rawDirectives = policy.split(';')
			val directives = ArrayList<Pair<String, List<String>>>(rawDirectives.size)
			var hasStyleSrc = false
			var hasStyleSrcElem = false
			var defaultTokens: List<String>? = null

			for (rawDir in rawDirectives) {
				val trimmed = rawDir.trim()
				if (trimmed.isEmpty())
					continue
				val tokens = trimmed.split(Regex("\\s+"))
				val name = tokens[0]
				val lowerName = name.lowercase()
				val values = if (tokens.size > 1) tokens.subList(1, tokens.size) else emptyList()
				when (lowerName) {
					"style-src" -> hasStyleSrc = true
					"style-src-elem" -> hasStyleSrcElem = true
					"default-src" -> defaultTokens = values
				}
				directives.add(name to values)
			}

			if (!hasStyleSrc && !hasStyleSrcElem && defaultTokens == null) {
				outPolicies.add(policy)
				continue
			}

			val rebuiltDirs = ArrayList<String>(directives.size + 1)
			var policyChanged = false
			for ((name, values) in directives) {
				val lowerName = name.lowercase()
				if (lowerName == "style-src" || lowerName == "style-src-elem") {
					val relaxed = relaxStyleTokens(values)
					if (relaxed != values)
						policyChanged = true
					rebuiltDirs.add("$name ${relaxed.joinToString(" ")}")
				} else if (values.isEmpty()) {
					rebuiltDirs.add(name)
				} else {
					rebuiltDirs.add("$name ${values.joinToString(" ")}")
				}
			}

			if (!hasStyleSrc && !hasStyleSrcElem && defaultTokens != null) {
				val inherited = relaxStyleTokens(defaultTokens)
				rebuiltDirs.add("style-src ${inherited.joinToString(" ")}")
				policyChanged = true
			}

			if (policyChanged) {
				anyChanged = true
				outPolicies.add(rebuiltDirs.joinToString("; "))
			} else {
				outPolicies.add(policy)
			}
		}

		return if (anyChanged) outPolicies.joinToString(", ") else cspHeaderValue
	}

	private fun relaxStyleTokens(tokens: List<String>): List<String> {
		val out = ArrayList<String>(tokens.size + 1)
		var hasUnsafeInline = false
		for (tok in tokens) {
			val lower = tok.lowercase()
			if (
				lower == "'none'" ||
				lower == "'strict-dynamic'" ||
				lower.startsWith("'nonce-") ||
				lower.startsWith("'sha256-") ||
				lower.startsWith("'sha384-") ||
				lower.startsWith("'sha512-")
			) {
				continue
			}
			if (lower == "'unsafe-inline'")
				hasUnsafeInline = true
			out.add(tok)
		}
		if (!hasUnsafeInline)
			out.add("'unsafe-inline'")
		return out
	}

	private val META_TAG_REGEX = Regex("""<meta\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
	private val META_HTTP_EQUIV_CSP_REGEX = Regex(
		"""\bhttp-equiv\s*=\s*(?:"content-security-policy"|'content-security-policy'|content-security-policy(?:\s|/|>|$))""",
		RegexOption.IGNORE_CASE,
	)
	private val META_CONTENT_DOUBLE_REGEX = Regex("""(\bcontent\s*=\s*")([^"]*)(")""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
	private val META_CONTENT_SINGLE_REGEX = Regex("""(\bcontent\s*=\s*')([^']*)(')""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

	private fun relaxMetaCspForInlineStyle(html: String): String {
		if (!html.contains("content-security-policy", ignoreCase = true))
			return html
		return META_TAG_REGEX.replace(html) { match ->
			val tag = match.value
			if (!META_HTTP_EQUIV_CSP_REGEX.containsMatchIn(tag))
				return@replace tag
			when {
				META_CONTENT_DOUBLE_REGEX.containsMatchIn(tag) -> META_CONTENT_DOUBLE_REGEX.replace(tag) { cm ->
					"${cm.groupValues[1]}${relaxCspForInlineStyle(cm.groupValues[2])}${cm.groupValues[3]}"
				}
				META_CONTENT_SINGLE_REGEX.containsMatchIn(tag) -> META_CONTENT_SINGLE_REGEX.replace(tag) { cm ->
					"${cm.groupValues[1]}${relaxCspForInlineStyle(cm.groupValues[2])}${cm.groupValues[3]}"
				}
				else -> tag
			}
		}
	}

	// Finds </head> or </body> outside <script>, <style>, and HTML comments so injected styles are never trapped inside JS literals
	internal fun findSafeTagClose(html: String, closeTag: String): Int {
		val len = html.length
		val tagLen = closeTag.length
		var i = 0
		while (i < len) {
			val lt = html.indexOf('<', i)
			if (lt < 0)
				break
			if (html.regionMatches(lt, "<!--", 0, 4, ignoreCase = false)) {
				val endComment = html.indexOf("-->", lt + 4)
				if (endComment < 0)
					break
				i = endComment + 3
				continue
			}
			if (isOpeningRawTextTag(html, lt, "script")) {
				val endScript = html.indexOf("</script", lt + 7, ignoreCase = true)
				if (endScript < 0)
					break
				val gt = html.indexOf('>', endScript + 8)
				i = if (gt >= 0) gt + 1 else len
				continue
			}
			if (isOpeningRawTextTag(html, lt, "style")) {
				val endStyle = html.indexOf("</style", lt + 6, ignoreCase = true)
				if (endStyle < 0)
					break
				val gt = html.indexOf('>', endStyle + 7)
				i = if (gt >= 0) gt + 1 else len
				continue
			}
			if (lt + tagLen <= len && html.regionMatches(lt, closeTag, 0, tagLen, ignoreCase = true)) {
				return lt
			}
			i = lt + 1
		}
		return html.indexOf(closeTag, ignoreCase = true)
	}

	private fun isOpeningRawTextTag(html: String, lt: Int, tagName: String): Boolean {
		val endName = lt + 1 + tagName.length
		if (endName >= html.length)
			return false
		if (!html.regionMatches(lt + 1, tagName, 0, tagName.length, ignoreCase = true))
			return false
		val next = html[endName]
		return next == '>' || next == ' ' || next == '\t' || next == '\r' || next == '\n' || next == '/'
	}

	private fun decompressGzipBounded(rawBody: ByteArray, maxBytes: Int): ByteArray? {
		return runCatching {
			GZIPInputStream(ByteArrayInputStream(rawBody)).use { gz ->
				readStreamBounded(gz, rawBody.size, maxBytes)
			}
		}.getOrNull()
	}

	private fun decompressDeflateBounded(rawBody: ByteArray, maxBytes: Int): ByteArray? {
		val zlibAttempt = runCatching {
			InflaterInputStream(ByteArrayInputStream(rawBody)).use { inf ->
				readStreamBounded(inf, rawBody.size, maxBytes)
			}
		}.getOrNull()
		if (zlibAttempt != null)
			return zlibAttempt

		return runCatching {
			val rawInflater = Inflater(true)
			try {
				InflaterInputStream(ByteArrayInputStream(rawBody), rawInflater).use { inf ->
					readStreamBounded(inf, rawBody.size, maxBytes)
				}
			} finally {
				rawInflater.end()
			}
		}.getOrNull()
	}

	private fun readStreamBounded(stream: java.io.InputStream, hintInputSize: Int, maxBytes: Int): ByteArray? {
		val out = ByteArrayOutputStream(minOf(hintInputSize * 3, 262_144).coerceAtLeast(4096))
		val buf = ByteArray(16 * 1024)
		var total = 0
		while (true) {
			val n = stream.read(buf)
			if (n < 0)
				break
			total += n
			if (total > maxBytes)
				return null
			out.write(buf, 0, n)
		}
		return out.toByteArray()
	}

	private fun sanitizeStyleTagPayload(css: String): String {
		if (!css.contains("</", ignoreCase = true) && !css.contains("<!--"))
			return css

		return css
			.replace(Regex("(?i)</\\s*style"), "")
			.replace("</", "<\\/")
			.replace("<!--", "")
	}
}
