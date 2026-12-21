package com.renwixx.trueadblocker.net

import com.renwixx.trueadblocker.engine.StrippedParamDetail

data class HtmlModificationRecord(
	val target: String,
	val host: String,
	val url: String,
	val ts: Long,
	val originalHtml: String,
	val domainSelectors: List<String>,
	val genericSelectorsSnapshot: List<String>,
	val totalGenericCount: Int,
	val removedParams: List<String>,
	val removedParamDetails: List<StrippedParamDetail> = emptyList(),
	val isCustomCssApplied: Boolean,
) {
	val matchedGenericSelectors: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
		if (originalHtml.isNotEmpty() && genericSelectorsSnapshot.isNotEmpty()) {
			HtmlModificationStore.findCandidateGenericSelectorsInHtml(originalHtml, genericSelectorsSnapshot)
		} else {
			emptyList()
		}
	}
}

object HtmlModificationStore {
	private const val MAX_HTML_RECORDS = 48
	private const val MAX_META_RECORDS = 120
	private const val MAX_HTML_CHARS = 1_500_000
	private const val MAX_TOTAL_HTML_CHARS = 12 * 1024 * 1024

	private val _lock = Any()
	private var _totalHtmlChars = 0L

	private val _htmlByTarget = LinkedHashMap<String, HtmlModificationRecord>(64, 0.75f, true)
	private val _metaByTarget = object : LinkedHashMap<String, HtmlModificationRecord>(64, 0.75f, true) {
		override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HtmlModificationRecord>?): Boolean {
			return size > MAX_META_RECORDS
		}
	}

	internal fun looksLikeFullHtmlDocument(html: String): Boolean {
		if (html.isBlank())
			return false
		return html.contains("<body", ignoreCase = true) ||
			html.contains("</body", ignoreCase = true) ||
			html.contains("<html", ignoreCase = true) ||
			html.contains("<!doctype", ignoreCase = true)
	}

	fun record(
		target: String,
		host: String,
		url: String,
		originalHtml: String,
		domainSelectors: List<String>,
		genericSelectors: List<String>,
		removedParams: List<String>,
		removedParamDetails: List<StrippedParamDetail> = emptyList(),
		isCustomCssApplied: Boolean,
		ts: Long = System.currentTimeMillis(),
	) {
		val boundedHtml = if (originalHtml.length > MAX_HTML_CHARS) {
			originalHtml.substring(0, MAX_HTML_CHARS)
		} else {
			originalHtml
		}

		val entry = HtmlModificationRecord(
			target = target,
			host = host.lowercase(),
			url = url,
			ts = ts,
			originalHtml = boundedHtml,
			domainSelectors = domainSelectors.distinct(),
			genericSelectorsSnapshot = genericSelectors,
			totalGenericCount = genericSelectors.size,
			removedParams = removedParams,
			removedParamDetails = removedParamDetails,
			isCustomCssApplied = isCustomCssApplied,
		)
		synchronized(_lock) {
			if (boundedHtml.isNotBlank()) {
				val prev = _htmlByTarget.remove(target)
				if (prev != null)
					_totalHtmlChars -= prev.originalHtml.length.toLong()
				_htmlByTarget[target] = entry
				_totalHtmlChars += boundedHtml.length.toLong()
				trimHtmlCacheLocked()
			}
			if (removedParams.isNotEmpty() || removedParamDetails.isNotEmpty() || boundedHtml.isBlank()) {
				_metaByTarget[target] = entry.copy(originalHtml = "")
			}
		}
	}

	private fun trimHtmlCacheLocked() {
		while (_htmlByTarget.size > MAX_HTML_RECORDS || (_totalHtmlChars > MAX_TOTAL_HTML_CHARS && _htmlByTarget.size > 1)) {
			val it = _htmlByTarget.entries.iterator()
			if (!it.hasNext())
				break
			val eldest = it.next()
			it.remove()
			_totalHtmlChars = (_totalHtmlChars - eldest.value.originalHtml.length.toLong()).coerceAtLeast(0L)
		}
	}

	fun findForTargetOrHost(target: String, host: String): HtmlModificationRecord? {
		val normHost = host.trim().lowercase()
		val targetNoQuery = target.substringBefore('?')
		synchronized(_lock) {
			val exactHtml = _htmlByTarget[target]
				?: _htmlByTarget.values.lastOrNull { it.target.substringBefore('?') == targetNoQuery && targetNoQuery.contains('/') }
			val exactMeta = _metaByTarget[target]

			if (exactHtml != null) {
				return if (exactMeta != null && exactMeta.removedParams.isNotEmpty() && exactHtml.removedParams.isEmpty()) {
					exactHtml.copy(
						removedParams = exactMeta.removedParams,
						removedParamDetails = exactMeta.removedParamDetails,
					)
				} else {
					exactHtml
				}
			}

			val hostHtml = if (normHost.isNotEmpty()) findBestHtmlForHostLocked(normHost) else null
			if (exactMeta != null) {
				return if (hostHtml != null) {
					hostHtml.copy(
						target = exactMeta.target,
						url = exactMeta.url.ifBlank { hostHtml.url },
						removedParams = exactMeta.removedParams,
						removedParamDetails = exactMeta.removedParamDetails,
					)
				} else {
					exactMeta
				}
			}

			return hostHtml
		}
	}

	private fun findBestHtmlForHostLocked(normHost: String): HtmlModificationRecord? {
		var bestFull: HtmlModificationRecord? = null
		var bestAny: HtmlModificationRecord? = null
		for (rec in _htmlByTarget.values) {
			if (rec.host != normHost || rec.originalHtml.isBlank())
				continue
			if (bestAny == null || rec.ts > bestAny.ts)
				bestAny = rec
			if (looksLikeFullHtmlDocument(rec.originalHtml) && (bestFull == null || rec.ts > bestFull.ts))
				bestFull = rec
		}
		return bestFull ?: bestAny
	}

	fun clear() {
		synchronized(_lock) {
			_htmlByTarget.clear()
			_metaByTarget.clear()
			_totalHtmlChars = 0L
		}
	}

	internal fun findCandidateGenericSelectorsInHtml(
		html: String,
		genericSelectors: List<String>,
		maxResults: Int = 120,
	): List<String> {
		if (html.isEmpty() || genericSelectors.isEmpty())
			return emptyList()

		val htmlLower = html.lowercase()
		val out = ArrayList<String>(minOf(maxResults, 32))
		for (sel in genericSelectors) {
			if (out.size >= maxResults)
				break
			val token = extractPrimarySelectorToken(sel) ?: continue
			if (htmlLower.contains(token))
				out.add(sel)
		}
		return out
	}

	internal fun extractPrimarySelectorToken(selector: String): String? {
		val s = selector.trim()
		if (s.isEmpty())
			return null
		val idIdx = s.indexOf('#')
		if (idIdx >= 0) {
			val tok = readCssIdent(s, idIdx + 1)
			if (tok.length >= 2)
				return tok.lowercase()
		}
		val clsIdx = s.indexOf('.')
		if (clsIdx >= 0) {
			val tok = readCssIdent(s, clsIdx + 1)
			if (tok.length >= 2)
				return tok.lowercase()
		}
		val attrIdx = s.indexOf('[')
		if (attrIdx >= 0) {
			val endIdx = s.indexOf(']', attrIdx + 1)
			if (endIdx > attrIdx + 1) {
				val inside = s.substring(attrIdx + 1, endIdx)
				val eq = inside.indexOf('=')
				val raw = if (eq > 0) {
					inside.substring(eq + 1).trim().trim('"', '\'', ' ')
				} else {
					inside.trim()
				}
				if (raw.length >= 3)
					return raw.lowercase()
			}
		}
		return null
	}

	private fun readCssIdent(src: String, start: Int): String {
		var i = start
		while (i < src.length) {
			val c = src[i]
			if (c.isLetterOrDigit() || c == '-' || c == '_')
				i++
			else
				break
		}
		return src.substring(start, i)
	}
}
