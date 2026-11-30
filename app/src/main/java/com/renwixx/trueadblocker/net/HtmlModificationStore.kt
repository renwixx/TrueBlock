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
	private const val MAX_RECORDS = 20
	private const val MAX_HTML_CHARS = 256 * 1024

	private val _lock = Any()
	private val _byTarget = object : LinkedHashMap<String, HtmlModificationRecord>(32, 0.75f, true) {
		override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HtmlModificationRecord>?): Boolean {
			return size > MAX_RECORDS
		}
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
			_byTarget[target] = entry
		}
	}

	fun findForTargetOrHost(target: String, host: String): HtmlModificationRecord? {
		val normHost = host.trim().lowercase()
		synchronized(_lock) {
			_byTarget[target]?.let { return it }
			if (normHost.isEmpty())
				return null
			var latest: HtmlModificationRecord? = null
			for (rec in _byTarget.values) {
				if (rec.host == normHost && (latest == null || rec.ts > latest.ts))
					latest = rec
			}
			return latest
		}
	}

	fun clear() {
		synchronized(_lock) {
			_byTarget.clear()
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
