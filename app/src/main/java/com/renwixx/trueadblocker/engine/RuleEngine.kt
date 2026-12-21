package com.renwixx.trueadblocker.engine

import android.content.Context
import com.renwixx.trueadblocker.BuildConfig
import com.renwixx.trueadblocker.data.AppDatabase
import com.renwixx.trueadblocker.data.BlocklistSource
import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.MODE_EXACT
import com.renwixx.trueadblocker.data.MODE_WILDCARD
import com.renwixx.trueadblocker.net.SharedHttp
import com.renwixx.trueadblocker.data.sanitizeBlocklistId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class MatchVerdict(
	val isBlocked: Boolean,
	val matchedRule: String,
	val ruleSource: String = "",
) {
	fun summaryText(): String {
		if (ruleSource.isEmpty())
			return matchedRule
		if (matchedRule.isEmpty())
			return ruleSource

		return "$ruleSource • $matchedRule"
	}

	companion object {
		val ALLOWED_DEFAULT = MatchVerdict(false, "", "")
	}
}

class CompiledCustomRule(
	val raw: CustomRule,
	val normPattern: String,
	val isSchemeIncluded: Boolean,
	val compiledRegex: Regex?,
	val appSet: Set<String> = emptySet(),
)

class FastRouteRule(
	val pattern: String,
	val isHostAnchored: Boolean,
	val isWebSocketOnly: Boolean,
	val sourceTitle: String,
	val displayRule: String,
	val typeMask: Int = 0,
	val partyMode: Int = 0,
) {
	fun matchesContext(isWebSocket: Boolean, reqTypeMask: Int, isThirdParty: Boolean?): Boolean {
		if (isWebSocketOnly && !isWebSocket)
			return false
		if (partyMode == PARTY_THIRD_ONLY && isThirdParty != true)
			return false
		if (partyMode == PARTY_FIRST_ONLY && isThirdParty != false)
			return false
		if (typeMask != 0) {
			val effectiveReqMask = if (isWebSocket) (reqTypeMask or RuleEngine.RES_WEBSOCKET) else reqTypeMask
			if ((effectiveReqMask and typeMask) == 0)
				return false
		}

		return true
	}

	companion object {
		const val PARTY_ANY = 0
		const val PARTY_THIRD_ONLY = 1
		const val PARTY_FIRST_ONLY = 2
	}
}

class CustomSnapshot(
	val allowExactDomains: Map<String, CustomRule> = emptyMap(),
	val allowZones: Map<String, CustomRule> = emptyMap(),
	val blockExactDomains: Map<String, CustomRule> = emptyMap(),
	val blockZones: Map<String, CustomRule> = emptyMap(),
	val allowComplex: List<CompiledCustomRule> = emptyList(),
	val blockComplex: List<CompiledCustomRule> = emptyList(),
	val perAppRules: List<CompiledCustomRule> = emptyList(),
	val domainCount: Int = 0,
	val routeCount: Int = 0,
) {
	val hasPerAppRules: Boolean get() = perAppRules.isNotEmpty()
}

class BlocklistSnapshot(
	val allowExact: Map<String, String> = emptyMap(),
	val allowZones: Map<String, String> = emptyMap(),
	val blockExact: Map<String, String> = emptyMap(),
	val blockZones: Map<String, String> = emptyMap(),
	val hostRouteAllows: Map<String, List<FastRouteRule>> = emptyMap(),
	val hostRouteBlocks: Map<String, List<FastRouteRule>> = emptyMap(),
	val tokenRouteAllows: Map<String, List<FastRouteRule>> = emptyMap(),
	val tokenRouteBlocks: Map<String, List<FastRouteRule>> = emptyMap(),
	val fallbackRouteBlocks: List<FastRouteRule> = emptyList(),
	val genericCosmeticSelectors: List<String> = emptyList(),
	val domainCosmeticMap: Map<String, List<String>> = emptyMap(),
	val domainCosmeticExceptions: Map<String, Set<String>> = emptyMap(),
	val removeParams: Set<String> = emptySet(),
	val domainCount: Int = 0,
	val routeCount: Int = 0,
	val cosmeticCount: Int = 0,
) {
	@Volatile
	var cachedGenericCss: Pair<Int, String> = 0 to ""
}

data class EngineStats(
	val totalDomainRules: Int = 0,
	val totalRouteRules: Int = 0,
	val totalCosmeticRules: Int = 0,
	val totalRemoveParamRules: Int = 0,
	val isSyncing: Boolean = false,
	val syncingListId: String = "",
)

class RuleEngine(
	private val _ctx: Context,
	private val _db: AppDatabase,
	private val _http: OkHttpClient = SharedHttp.newBuilder()
		.connectTimeout(20, TimeUnit.SECONDS)
		.readTimeout(45, TimeUnit.SECONDS)
		.followRedirects(true)
		.build(),
) {
	@Volatile
	private var _customSnap = CustomSnapshot()

	@Volatile
	private var _listSnap = BlocklistSnapshot()

	@Volatile
	private var _activeCall: Call? = null

	@Volatile
	private var _isCancelRequested = false

	private val _listMutex = Mutex()
	private val _customMutex = Mutex()
	private val _syncOpMutex = Mutex()

	private val _stats = MutableStateFlow(EngineStats())
	val stats: StateFlow<EngineStats> = _stats.asStateFlow()

	private val _revision = MutableStateFlow(0L)
	val revision: StateFlow<Long> = _revision.asStateFlow()

	private val _cacheDir = File(_ctx.filesDir, "blocklists").apply { mkdirs() }
	private val _binCacheFile = File(_cacheDir, "compiled_lists_v3.bin")

	fun listRemoveParams(): Set<String> = _listSnap.removeParams

	data class CosmeticPlan(
		val host: String,
		val isDisabledForHost: Boolean = false,
		val isGenericDisabledForHost: Boolean = false,
		val activeDomainSelectors: List<String> = emptyList(),
		val activeCustomDomainSelectors: List<String> = emptyList(),
		val activeGenericSelectors: List<String> = emptyList(),
		val listDomainSelectorsAll: List<String> = emptyList(),
		val excludedSelectors: Set<String> = emptySet(),
		val customCss: String = "",
		val compiledCss: String = "",
		val domainAndCustomCss: String = "",
	) {
		val totalActiveSelectors: Int
			get() = activeDomainSelectors.size + activeCustomDomainSelectors.size + activeGenericSelectors.size
	}

	fun cosmeticPlanForHost(
		rawHost: String,
		maxGeneric: Int,
		customCss: String,
		disabledDomains: Set<String> = emptySet(),
		genericDisabledDomains: Set<String> = emptySet(),
		userSelectorExceptions: Map<String, Set<String>> = emptyMap(),
		userDomainSelectors: Map<String, Set<String>> = emptyMap(),
	): CosmeticPlan {
		val host = normalizeHost(rawHost)
		val ls = _listSnap
		val cap = maxGeneric.coerceIn(0, MAX_GENERIC_COSMETICS)

		val isDisabled = matchesHostOrParent(host, disabledDomains)
		val isGenericDisabled = matchesHostOrParent(host, genericDisabledDomains)

		val excluded = HashSet<String>()
		userSelectorExceptions["*"]?.let { excluded.addAll(it) }
		forEachHostAndParent(host) { zone ->
			ls.domainCosmeticExceptions[zone]?.let { excluded.addAll(it) }
			userSelectorExceptions[zone]?.let { excluded.addAll(it) }
		}

		val allListDomain = LinkedHashSet<String>(16)
		val customDomain = LinkedHashSet<String>(8)
		forEachHostAndParent(host) { zone ->
			ls.domainCosmeticMap[zone]?.let { allListDomain.addAll(it) }
			userDomainSelectors[zone]?.let { customDomain.addAll(it) }
		}

		if (isDisabled) {
			return CosmeticPlan(
				host = host,
				isDisabledForHost = true,
				isGenericDisabledForHost = isGenericDisabled,
				listDomainSelectorsAll = allListDomain.toList(),
				excludedSelectors = excluded,
				customCss = "",
				compiledCss = "",
			)
		}

		val activeDomain = allListDomain.filter { sel ->
			!excluded.contains(sel) && isBalancedAndSafeCssSelector(sel)
		}
		val activeCustom = customDomain.filter { sel ->
			!excluded.contains(sel) &&
				sel.length <= 512 &&
				isBalancedAndSafeCssSelector(sel)
		}

		val activeGeneric: List<String>
		val genericCss: String
		if (!isGenericDisabled && cap > 0 && ls.genericCosmeticSelectors.isNotEmpty()) {
			val limit = minOf(cap, ls.genericCosmeticSelectors.size)
			val slice = ls.genericCosmeticSelectors.subList(0, limit)
			if (excluded.isEmpty()) {
				activeGeneric = slice
				val cur = ls.cachedGenericCss
				genericCss = if (cur.first == cap && cur.second.isNotEmpty()) {
					cur.second
				} else {
					val built = compileChunkedHideCss(slice, GENERIC_CSS_CHUNK_SIZE)
					ls.cachedGenericCss = cap to built
					built
				}
			} else {
				val filtered = slice.filterNot { excluded.contains(it) }
				activeGeneric = filtered
				genericCss = compileChunkedHideCss(filtered, GENERIC_CSS_CHUNK_SIZE)
			}
		} else {
			activeGeneric = emptyList()
			genericCss = ""
		}

		// Isolate each domain/custom selector into its own CSS rule so one invalid selector never voids the rest
		val combinedDomain = LinkedHashSet<String>(activeDomain.size + activeCustom.size).apply {
			addAll(activeDomain)
			addAll(activeCustom)
		}
		val domainCss = compileChunkedHideCss(combinedDomain.toList(), chunkSize = 1)

		val extra = customCss.trim()
		val domainAndCustom = if (domainCss.isEmpty() && extra.isEmpty()) {
			""
		} else {
			buildString(domainCss.length + extra.length + 2) {
				append(domainCss)
				if (extra.isNotEmpty())
					append(extra)
			}
		}
		val compiled = if (genericCss.isEmpty() && domainAndCustom.isEmpty()) {
			""
		} else {
			buildString(genericCss.length + domainAndCustom.length + 2) {
				append(genericCss)
				append(domainAndCustom)
			}
		}

		return CosmeticPlan(
			host = host,
			isDisabledForHost = false,
			isGenericDisabledForHost = isGenericDisabled,
			activeDomainSelectors = activeDomain,
			activeCustomDomainSelectors = activeCustom,
			activeGenericSelectors = activeGeneric,
			listDomainSelectorsAll = allListDomain.toList(),
			excludedSelectors = excluded,
			customCss = extra,
			compiledCss = compiled,
			domainAndCustomCss = domainAndCustom,
		)
	}

	fun cosmeticCssForHost(
		rawHost: String,
		maxGeneric: Int,
		customCss: String,
		disabledDomains: Set<String> = emptySet(),
		genericDisabledDomains: Set<String> = emptySet(),
		userSelectorExceptions: Map<String, Set<String>> = emptyMap(),
		userDomainSelectors: Map<String, Set<String>> = emptyMap(),
	): String {
		return cosmeticPlanForHost(
			rawHost = rawHost,
			maxGeneric = maxGeneric,
			customCss = customCss,
			disabledDomains = disabledDomains,
			genericDisabledDomains = genericDisabledDomains,
			userSelectorExceptions = userSelectorExceptions,
			userDomainSelectors = userDomainSelectors,
		).compiledCss
	}

	fun cancelActiveSync() {
		_isCancelRequested = true
		_activeCall?.cancel()
		_activeCall = null
		_stats.value = _stats.value.copy(isSyncing = false, syncingListId = "")
	}

	fun resetCancelFlag() {
		_isCancelRequested = false
	}

	val isCancelRequested: Boolean
		get() = _isCancelRequested

	private data class CustomCandidate(
		val verdict: MatchVerdict,
		val isPerApp: Boolean,
		val createdAt: Long,
		val id: Long,
		val specificity: Int,
		val isAllow: Boolean,
	)

	private fun isCandidateHigherPriority(next: CustomCandidate, cur: CustomCandidate?): Boolean {
		if (cur == null)
			return true
		if (next.isPerApp != cur.isPerApp)
			return next.isPerApp
		if (next.createdAt != cur.createdAt)
			return next.createdAt > cur.createdAt
		if (next.id != cur.id)
			return next.id > cur.id
		if (next.specificity != cur.specificity)
			return next.specificity > cur.specificity
		return next.isAllow && !cur.isAllow
	}

	private fun ruleSpecificity(rule: CustomRule): Int {
		return when (rule.matchMode) {
			MODE_EXACT -> if (rule.isRoute) 4 else 3
			MODE_WILDCARD -> 2
			else -> 1
		}
	}

	private fun matchCustomZoneBest(host: String, zones: Map<String, CustomRule>): Pair<String, CustomRule>? {
		if (zones.isEmpty())
			return null
		var bestZone: String? = null
		var bestRule: CustomRule? = null
		forEachHostAndParent(host) { candidateHost ->
			val r = zones[candidateHost] ?: return@forEachHostAndParent
			if (bestRule == null || r.createdAt > bestRule!!.createdAt || (r.createdAt == bestRule!!.createdAt && r.id > bestRule!!.id)) {
				bestZone = candidateHost
				bestRule = r
			}
		}
		return if (bestZone != null && bestRule != null) bestZone!! to bestRule!! else null
	}

	fun hasPerAppCustomRules(): Boolean = _customSnap.hasPerAppRules

	private fun matchCustomBest(
		cs: CustomSnapshot,
		host: String,
		fullUrl: String?,
		hostWithPath: String?,
		appPkg: String = "",
	): MatchVerdict? {
		var best: CustomCandidate? = null

		fun consider(rule: CustomRule, verdict: MatchVerdict, specOverride: Int? = null, isPerApp: Boolean = false) {
			val cand = CustomCandidate(
				verdict = verdict,
				isPerApp = isPerApp,
				createdAt = rule.createdAt,
				id = rule.id,
				specificity = specOverride ?: ruleSpecificity(rule),
				isAllow = rule.isAllow,
			)
			if (isCandidateHigherPriority(cand, best))
				best = cand
		}

		cs.allowExactDomains[host]?.let { r ->
			consider(r, MatchVerdict(false, "@@$host", "Custom Rule (Allowed • Exact)"), 3)
		}
		matchCustomZoneBest(host, cs.allowZones)?.let { (zone, r) ->
			consider(r, MatchVerdict(false, "@@*.$zone", "Custom Rule (Allowed • Wildcard)"), 2)
		}
		for (r in cs.allowComplex) {
			val hit = if (fullUrl != null && hostWithPath != null) {
				matchesCustomFull(fullUrl, host, hostWithPath, r)
			} else {
				!r.raw.isRoute && matchesCustomDomain(host, r)
			}
			if (hit)
				consider(r.raw, MatchVerdict(false, "@@${r.raw.pattern}", formatCustomSource(r.raw)))
		}

		cs.blockExactDomains[host]?.let { r ->
			consider(r, MatchVerdict(true, host, "Custom Rule (Blocked • Exact)"), 3)
		}
		matchCustomZoneBest(host, cs.blockZones)?.let { (zone, r) ->
			consider(r, MatchVerdict(true, "*.$zone", "Custom Rule (Blocked • Wildcard)"), 2)
		}
		for (r in cs.blockComplex) {
			val hit = if (fullUrl != null && hostWithPath != null) {
				matchesCustomFull(fullUrl, host, hostWithPath, r)
			} else {
				!r.raw.isRoute && matchesCustomDomain(host, r)
			}
			if (hit)
				consider(r.raw, MatchVerdict(true, r.raw.pattern, formatCustomSource(r.raw)))
		}

		if (appPkg.isNotEmpty() && cs.perAppRules.isNotEmpty()) {
			for (r in cs.perAppRules) {
				if (!r.appSet.contains(appPkg))
					continue
				val hit = if (fullUrl != null && hostWithPath != null) {
					matchesCustomFull(fullUrl, host, hostWithPath, r)
				} else {
					!r.raw.isRoute && matchesCustomDomain(host, r)
				}
				if (hit) {
					val pat = if (r.raw.isAllow) "@@${r.raw.pattern}" else r.raw.pattern
					val src = if (r.raw.isAllow) "Custom Rule (Allowed • App)" else "Custom Rule (Blocked • App)"
					consider(r.raw, MatchVerdict(!r.raw.isAllow, pat, src), ruleSpecificity(r.raw), isPerApp = true)
				}
			}
		}

		return best?.verdict
	}

	fun matchDns(rawHost: String, appPkg: String = ""): MatchVerdict {
		val host = normalizeHost(rawHost)
		if (host.isEmpty())
			return MatchVerdict.ALLOWED_DEFAULT

		matchCustomBest(_customSnap, host, fullUrl = null, hostWithPath = null, appPkg = appPkg)?.let { return it }

		val ls = _listSnap
		ls.allowExact[host]?.let { src ->
			return MatchVerdict(false, "@@$host", src)
		}
		matchesZoneMap(host, ls.allowZones)?.let { (zone, src) ->
			return MatchVerdict(false, "@@||$zone^", src)
		}

		ls.blockExact[host]?.let { src ->
			return MatchVerdict(true, host, src)
		}
		matchesZoneMap(host, ls.blockZones)?.let { (zone, src) ->
			return MatchVerdict(true, "||$zone^", src)
		}

		return MatchVerdict.ALLOWED_DEFAULT
	}

	fun matchUrl(
		fullUrl: String,
		rawHost: String,
		pathAndQuery: String,
		isWebSocket: Boolean,
		reqTypeMask: Int = 0,
		isThirdParty: Boolean? = null,
		appPkg: String = "",
	): MatchVerdict {
		val host = normalizeHost(rawHost)
		if (host.isEmpty())
			return MatchVerdict.ALLOWED_DEFAULT

		val path = if (pathAndQuery.isEmpty()) "/" else if (pathAndQuery.startsWith('/')) pathAndQuery else "/$pathAndQuery"
		val hostWithPath = "$host$path"

		matchCustomBest(_customSnap, host, fullUrl = fullUrl, hostWithPath = hostWithPath, appPkg = appPkg)?.let { return it }

		val ls = _listSnap
		ls.allowExact[host]?.let { src ->
			return MatchVerdict(false, "@@$host", src)
		}
		matchesZoneMap(host, ls.allowZones)?.let { (zone, src) ->
			return MatchVerdict(false, "@@||$zone^", src)
		}
		matchesHostRouteMap(host, hostWithPath, isWebSocket, reqTypeMask, isThirdParty, ls.hostRouteAllows)?.let { r ->
			return MatchVerdict(false, "@@${r.displayRule}", r.sourceTitle)
		}
		matchesTokenRoutes(fullUrl, hostWithPath, isWebSocket, reqTypeMask, isThirdParty, ls.tokenRouteAllows)?.let { r ->
			return MatchVerdict(false, "@@${r.displayRule}", r.sourceTitle)
		}

		ls.blockExact[host]?.let { src ->
			return MatchVerdict(true, host, src)
		}
		matchesZoneMap(host, ls.blockZones)?.let { (zone, src) ->
			return MatchVerdict(true, "||$zone^", src)
		}

		val hostRouteHit = matchesHostRouteMap(host, hostWithPath, isWebSocket, reqTypeMask, isThirdParty, ls.hostRouteBlocks)
		if (hostRouteHit != null)
			return MatchVerdict(true, hostRouteHit.displayRule, hostRouteHit.sourceTitle)

		val tokenHit = matchesTokenRoutes(fullUrl, hostWithPath, isWebSocket, reqTypeMask, isThirdParty, ls.tokenRouteBlocks)
		if (tokenHit != null)
			return MatchVerdict(true, tokenHit.displayRule, tokenHit.sourceTitle)

		for (fb in ls.fallbackRouteBlocks) {
			if (!fb.matchesContext(isWebSocket, reqTypeMask, isThirdParty))
				continue
			val target = if (fb.isHostAnchored) hostWithPath else fullUrl
			if (adblockWildcardMatch(target, fb.pattern))
				return MatchVerdict(true, fb.displayRule, fb.sourceTitle)
		}

		return MatchVerdict.ALLOWED_DEFAULT
	}

	fun matchCustomOnly(target: String, isRoute: Boolean, appPkg: String = ""): MatchVerdict? {
		val cs = _customSnap
		if (
			cs.allowExactDomains.isEmpty() &&
			cs.allowZones.isEmpty() &&
			cs.blockExactDomains.isEmpty() &&
			cs.blockZones.isEmpty() &&
			cs.allowComplex.isEmpty() &&
			cs.blockComplex.isEmpty() &&
			cs.perAppRules.isEmpty()
		) {
			return null
		}

		val slash = target.indexOf('/')
		val rawHost = if (slash >= 0) target.substring(0, slash) else target
		val host = normalizeHost(rawHost)
		if (host.isEmpty())
			return null

		val hasPath = isRoute || slash >= 0
		val path = if (slash >= 0) target.substring(slash) else "/"
		val hostWithPath = "$host$path"
		val fullUrl = "https://$hostWithPath"

		return matchCustomBest(
			cs = cs,
			host = host,
			fullUrl = if (hasPath) fullUrl else null,
			hostWithPath = if (hasPath) hostWithPath else null,
			appPkg = appPkg,
		)
	}

	fun evaluateTargetLive(target: String, isRoute: Boolean, appPkg: String = ""): MatchVerdict {
		if (isRoute || target.contains('/')) {
			val slash = target.indexOf('/')
			val host = if (slash > 0) target.substring(0, slash) else target
			val path = if (slash > 0) target.substring(slash) else "/"
			return matchUrl("https://$target", host, path, isWebSocket = false, reqTypeMask = RES_ALL_MASK, isThirdParty = true, appPkg = appPkg)
		}

		return matchDns(target, appPkg = appPkg)
	}

	private fun safeCacheFile(id: String, ext: String = "txt"): File? {
		val cleanId = sanitizeBlocklistId(id)
		if (cleanId.isEmpty())
			return null
		val f = File(_cacheDir, "$cleanId.$ext")
		val ok = runCatching { f.canonicalFile.parentFile == _cacheDir.canonicalFile }.getOrDefault(false)

		return if (ok) f else null
	}

	suspend fun areAllEnabledCached(): Boolean = withContext(Dispatchers.IO) {
		val enabled = _db.blocklistDao().getEnabled()
		enabled.all { src ->
			val f = safeCacheFile(src.id)
			f != null && f.exists() && f.length() > 0L
		}
	}

	suspend fun ensureCatalogSeeded() {
		withContext(Dispatchers.IO) {
			File(_cacheDir, "compiled_lists_v1.bin").delete()
			File(_cacheDir, "compiled_lists_v2.bin").delete()
			_db.blocklistDao().deleteByIds(REMOVED_BLOCKLIST_IDS)
			for (oldId in REMOVED_BLOCKLIST_IDS)
				safeCacheFile(oldId)?.delete()
			_db.blocklistDao().insertIgnore(BUILTIN_BLOCKLISTS)
		}
	}

	suspend fun reloadCustomRulesOnly() {
		_customMutex.withLock {
			withContext(Dispatchers.Default) {
				val customRules = _db.ruleDao().getEnabled()
				val built = buildCustomSnapshot(customRules)
				_customSnap = built
				publishTotals()
			}
		}
	}

	suspend fun reloadBlocklists() {
		_listMutex.withLock {
			withContext(Dispatchers.IO) {
				val enabledLists = _db.blocklistDao().getEnabled()
				val fp = computeListFingerprint(enabledLists)
				val cached = loadBinarySnapshotIfValid(_binCacheFile, fp)
				if (cached != null) {
					_listSnap = cached
					publishTotals()
					return@withContext
				}

				val built = withContext(Dispatchers.Default) {
					buildBlocklistSnapshot(enabledLists)
				}
				_listSnap = built
				publishTotals()
				saveBinarySnapshot(_cacheDir, _binCacheFile, fp, built)
			}
		}
	}

	suspend fun reloadFromDiskAndDb() {
		reloadCustomRulesOnly()
		reloadBlocklists()
	}

	private fun publishTotals() {
		val cs = _customSnap
		val ls = _listSnap
		_stats.value = _stats.value.copy(
			totalDomainRules = cs.domainCount + ls.domainCount,
			totalRouteRules = cs.routeCount + ls.routeCount,
			totalCosmeticRules = ls.cosmeticCount,
			totalRemoveParamRules = ls.removeParams.size,
		)
		_revision.value = _revision.value + 1L
	}

	suspend fun syncBlocklist(src: BlocklistSource, isReloadAfter: Boolean = true): Result<Pair<Int, Int>> {
		return _syncOpMutex.withLock {
			syncBlocklistUnlocked(src, isReloadAfter)
		}
	}

	private suspend fun syncBlocklistUnlocked(src: BlocklistSource, isReloadAfter: Boolean): Result<Pair<Int, Int>> = withContext(Dispatchers.IO) {
		if (_isCancelRequested)
			return@withContext Result.failure(CancellationException("Sync stopped"))

		val tmpFile = safeCacheFile(src.id, "tmp") ?: return@withContext Result.failure(IllegalArgumentException("Invalid blocklist ID"))
		val dstFile = safeCacheFile(src.id, "txt") ?: return@withContext Result.failure(IllegalArgumentException("Invalid blocklist ID"))
		val hasLocalCache = dstFile.exists() && dstFile.length() > 0L

		_stats.value = _stats.value.copy(isSyncing = true, syncingListId = src.id)

		try {
			var nextEtag = src.remoteEtag
			var nextLastMod = src.remoteLastModified

			if (src.url.startsWith("file://")) {
				val local = File(src.url.removePrefix("file://"))
				val isInsideCache = runCatching {
					local.canonicalPath.startsWith(_cacheDir.canonicalPath + File.separator)
				}.getOrDefault(false)
				if (!isInsideCache || !local.exists())
					throw IllegalStateException("Local list file missing")
				if (local.canonicalFile != dstFile.canonicalFile)
					local.copyTo(tmpFile, overwrite = true)
				else
					dstFile.copyTo(tmpFile, overwrite = true)
			} else {
				val reqBuilder = Request.Builder()
					.url(src.url)
					.header("User-Agent", "TrueBlock/${BuildConfig.VERSION_NAME}")
				if (hasLocalCache && src.remoteEtag.isNotBlank())
					reqBuilder.header("If-None-Match", src.remoteEtag)
				if (hasLocalCache && src.remoteLastModified.isNotBlank())
					reqBuilder.header("If-Modified-Since", src.remoteLastModified)
				val call = _http.newCall(reqBuilder.build())
				_activeCall = call
				var isNotModified = false
				call.execute().use { resp ->
					if (resp.code == 304 && hasLocalCache) {
						isNotModified = true
						resp.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }?.let { nextEtag = it }
						resp.header("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() }?.let { nextLastMod = it }
					} else {
						if (!resp.isSuccessful)
							throw IllegalStateException("HTTP ${resp.code}")
						nextEtag = resp.header("ETag")?.trim().orEmpty()
						nextLastMod = resp.header("Last-Modified")?.trim().orEmpty()
						val body = resp.body ?: throw IllegalStateException("Empty body")
						val declaredLen = body.contentLength()
						if (declaredLen > MAX_BLOCKLIST_BYTES)
							throw IllegalStateException("List exceeds 150 MB limit")

						body.byteStream().use { input ->
							tmpFile.outputStream().buffered(32 * 1024).use { output ->
								val buf = ByteArray(32 * 1024)
								var written = 0L
								while (true) {
									if (_isCancelRequested || call.isCanceled())
										throw CancellationException("Sync stopped")
									val n = input.read(buf)
									if (n < 0)
										break
									written += n
									if (written > MAX_BLOCKLIST_BYTES)
										throw IllegalStateException("List exceeds 150 MB limit")
									output.write(buf, 0, n)
								}
							}
						}
					}
				}
				if (isNotModified) {
					val now = System.currentTimeMillis()
					_db.blocklistDao().updateSyncResult(
						id = src.id,
						ruleCount = src.ruleCount,
						routeCount = src.routeRuleCount,
						ts = now,
						err = "",
						remoteEtag = nextEtag,
						remoteLastModified = nextLastMod,
						hasUpdateAvailable = false,
					)
					return@withContext Result.success(src.ruleCount to src.routeRuleCount)
				}
			}

			if (_isCancelRequested)
				throw CancellationException("Sync stopped")

			val counts = countRulesInFile(tmpFile)
			if (_isCancelRequested)
				throw CancellationException("Sync stopped")

			replaceFileAtomically(tmpFile, dstFile)

			val now = System.currentTimeMillis()
			_db.blocklistDao().updateSyncResult(
				id = src.id,
				ruleCount = counts.first,
				routeCount = counts.second,
				ts = now,
				err = "",
				remoteEtag = nextEtag,
				remoteLastModified = nextLastMod,
				hasUpdateAvailable = false,
			)
			if (isReloadAfter && !_isCancelRequested)
				reloadBlocklists()

			Result.success(counts)
		} catch (ce: CancellationException) {
			tmpFile.delete()
			Result.failure(ce)
		} catch (e: Throwable) {
			tmpFile.delete()
			if (_isCancelRequested || _activeCall?.isCanceled() == true) {
				Result.failure(CancellationException("Sync stopped"))
			} else {
				val msg = e.message ?: "Download failed"
				_db.blocklistDao().updateStats(src.id, src.ruleCount, src.routeRuleCount, src.lastUpdated, msg)
				Result.failure(e)
			}
		} finally {
			_activeCall = null
			if (!_isCancelRequested)
				_stats.value = _stats.value.copy(isSyncing = false, syncingListId = "")
		}
	}

	private fun normalizeHttpEtag(raw: String): String {
		return raw.trim().removePrefix("W/").removePrefix("w/").trim('"').trim()
	}

	private fun parseHttpDateMs(raw: String): Long? {
		val clean = raw.trim()
		if (clean.isEmpty())
			return null
		val patterns = arrayOf(
			"EEE, dd MMM yyyy HH:mm:ss zzz",
			"EEEE, dd-MMM-yy HH:mm:ss zzz",
			"EEE MMM d HH:mm:ss yyyy",
		)
		for (p in patterns) {
			val parsed = runCatching {
				java.text.SimpleDateFormat(p, java.util.Locale.US).apply {
					timeZone = java.util.TimeZone.getTimeZone("GMT")
				}.parse(clean)?.time
			}.getOrNull()
			if (parsed != null)
				return parsed
		}
		return null
	}

	suspend fun checkBlocklistUpdates(): Int = withContext(Dispatchers.IO) {
		val enabled = _db.blocklistDao().getEnabled()
		var updatesFound = 0
		for (src in enabled) {
			if (!src.url.startsWith("https://", ignoreCase = true) && !src.url.startsWith("http://", ignoreCase = true)) {
				if (src.hasUpdateAvailable)
					_db.blocklistDao().setUpdateAvailable(src.id, false)
				continue
			}
			val dstFile = safeCacheFile(src.id, "txt")
			val hasLocalCache = dstFile != null && dstFile.exists() && dstFile.length() > 0L
			if (!hasLocalCache || src.lastUpdated <= 0L || src.lastError.isNotEmpty()) {
				if (!src.hasUpdateAvailable)
					_db.blocklistDao().setUpdateAvailable(src.id, true)
				updatesFound++
				continue
			}

			val probeResult = runCatching {
				fun buildReq(method: String): Request {
					val b = Request.Builder()
						.url(src.url)
						.header("User-Agent", "TrueBlock/${BuildConfig.VERSION_NAME}")
					if (src.remoteEtag.isNotBlank())
						b.header("If-None-Match", src.remoteEtag)
					if (src.remoteLastModified.isNotBlank())
						b.header("If-Modified-Since", src.remoteLastModified)
					if (method == "HEAD") b.head() else b.get()
					return b.build()
				}

				var code = 0
				var respEtag = ""
				var respLastMod = ""
				var respContentLen = -1L
				var respEncoding = ""

				_http.newCall(buildReq("HEAD")).execute().use { resp ->
					code = resp.code
					respEtag = resp.header("ETag")?.trim().orEmpty()
					respLastMod = resp.header("Last-Modified")?.trim().orEmpty()
					respContentLen = resp.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
					respEncoding = resp.header("Content-Encoding")?.trim().orEmpty()
				}
				if (code == 405 || code == 501) {
					_http.newCall(buildReq("GET")).execute().use { resp ->
						code = resp.code
						respEtag = resp.header("ETag")?.trim().orEmpty()
						respLastMod = resp.header("Last-Modified")?.trim().orEmpty()
						respContentLen = resp.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
						respEncoding = resp.header("Content-Encoding")?.trim().orEmpty()
					}
				}

				when {
					code == 304 -> {
						if (src.hasUpdateAvailable)
							_db.blocklistDao().setUpdateAvailable(src.id, false)
						false
					}
					code in 200..299 -> {
						val hasSavedEtag = src.remoteEtag.isNotBlank()
						val hasSavedMod = src.remoteLastModified.isNotBlank()
						when {
							hasSavedEtag && respEtag.isNotEmpty() -> {
								val changed = normalizeHttpEtag(respEtag) != normalizeHttpEtag(src.remoteEtag)
								_db.blocklistDao().setUpdateAvailable(src.id, changed)
								changed
							}
							hasSavedMod && respLastMod.isNotEmpty() -> {
								val changed = respLastMod != src.remoteLastModified
								_db.blocklistDao().setUpdateAvailable(src.id, changed)
								changed
							}
							!hasSavedEtag && !hasSavedMod -> {
								// First check after upgrading DB: compare server Last-Modified vs local lastUpdated
								val remoteModMs = parseHttpDateMs(respLastMod)
								val isUpToDate = remoteModMs != null && remoteModMs <= src.lastUpdated
								val isLenSame = remoteModMs == null && respEtag.isEmpty() &&
									respEncoding.isEmpty() && respContentLen > 0L && respContentLen == dstFile!!.length()
								if (isUpToDate || isLenSame) {
									_db.blocklistDao().updateRemoteVersion(src.id, respEtag, respLastMod, false)
									false
								} else {
									_db.blocklistDao().setUpdateAvailable(src.id, true)
									true
								}
							}
							else -> {
								val changed = respEncoding.isEmpty() && respContentLen > 0L && respContentLen != dstFile!!.length()
								_db.blocklistDao().setUpdateAvailable(src.id, changed)
								changed
							}
						}
					}
					else -> src.hasUpdateAvailable
				}
			}.getOrDefault(src.hasUpdateAvailable)

			if (probeResult)
				updatesFound++
		}
		updatesFound
	}

	suspend fun syncAllEnabled(isForce: Boolean = false): Boolean {
		return _syncOpMutex.withLock {
			_isCancelRequested = false
			val enabled = withContext(Dispatchers.IO) { _db.blocklistDao().getEnabled() }
			var isAnyUpdated = false

			try {
				for (src in enabled) {
					if (_isCancelRequested)
						break
					val cacheFile = safeCacheFile(src.id)
					if (cacheFile == null)
						continue
					if (isForce || !cacheFile.exists() || cacheFile.length() == 0L) {
						val res = syncBlocklistUnlocked(src, isReloadAfter = false)
						if (res.isSuccess)
							isAnyUpdated = true
						if (_isCancelRequested)
							break
					}
				}
				if (isAnyUpdated && !_isCancelRequested)
					reloadBlocklists()
			} finally {
				_stats.value = _stats.value.copy(isSyncing = false, syncingListId = "")
			}

			!_isCancelRequested
		}
	}

	suspend fun importLocalListFile(id: String, title: String, content: String) {
		importLocalListStream(id, title, content.byteInputStream(Charsets.UTF_8))
	}

	suspend fun importLocalListStream(id: String, title: String, input: InputStream) {
		val safeId = sanitizeBlocklistId(id).ifEmpty { "local_${System.currentTimeMillis()}" }
		withContext(Dispatchers.IO) {
			val dstFile = safeCacheFile(safeId) ?: throw IllegalArgumentException("Invalid local list ID")
			val tmpFile = safeCacheFile(safeId, "tmp") ?: throw IllegalArgumentException("Invalid local list ID")
			try {
				tmpFile.outputStream().buffered(32 * 1024).use { out ->
					val buf = ByteArray(32 * 1024)
					var total = 0L
					while (true) {
						val n = input.read(buf)
						if (n < 0)
							break
						total += n
						if (total > MAX_BLOCKLIST_BYTES)
							throw IllegalStateException("File exceeds 150 MB limit")
						out.write(buf, 0, n)
					}
				}
				replaceFileAtomically(tmpFile, dstFile)
			} catch (e: Throwable) {
				tmpFile.delete()
				throw e
			}
			val counts = countRulesInFile(dstFile)
			val src = BlocklistSource(
				id = safeId,
				title = title,
				url = "file://${dstFile.absolutePath}",
				category = "Custom Local",
				desc = "Imported local filter file",
				isHighlight = false,
				isEnabled = true,
				ruleCount = counts.first,
				routeRuleCount = counts.second,
				lastUpdated = System.currentTimeMillis(),
			)
			_db.blocklistDao().upsert(src)
		}
		reloadBlocklists()
	}

	fun deleteCachedList(id: String) {
		safeCacheFile(id)?.delete()
	}


	private fun computeListFingerprint(enabledLists: List<BlocklistSource>): String {
		if (enabledLists.isEmpty())
			return "empty"

		return enabledLists
			.sortedBy { it.id }
			.joinToString("|") { src ->
				val f = safeCacheFile(src.id)
				val len = f?.length() ?: 0L
				val mod = f?.lastModified() ?: 0L
				"${src.id}:${src.title}:${len}_$mod"
			}
	}

	private fun countRulesInFile(file: File): Pair<Int, Int> {
		val allowExact = HashMap<String, String>(256)
		val allowZones = HashMap<String, String>(512)
		val blockExact = HashMap<String, String>(4096)
		val blockZones = HashMap<String, String>(8192)
		val hostAllows = HashMap<String, MutableList<FastRouteRule>>(128)
		val hostBlocks = HashMap<String, MutableList<FastRouteRule>>(512)
		val tokAllows = HashMap<String, MutableList<FastRouteRule>>(128)
		val tokBlocks = HashMap<String, MutableList<FastRouteRule>>(512)
		val fallback = ArrayList<FastRouteRule>(32)
		val seenRoutes = HashSet<String>(1024)
		val pool = HashMap<String, String>(8)

		BufferedReader(InputStreamReader(file.inputStream(), Charsets.UTF_8), 32 * 1024).use { reader ->
			while (true) {
				val line = reader.readLine() ?: break
				parseLineIntoSets(
					rawLine = line,
					listTitle = "src",
					allowExact = allowExact,
					allowZones = allowZones,
					blockExact = blockExact,
					blockZones = blockZones,
					hostRouteAllows = hostAllows,
					hostRouteBlocks = hostBlocks,
					tokenRouteAllows = tokAllows,
					tokenRouteBlocks = tokBlocks,
					fallbackRouteBlocks = fallback,
					seenRouteKeys = seenRoutes,
					sourcePool = pool,
				)
			}
		}

		val domainCount = allowExact.size + allowZones.size + blockExact.size + blockZones.size
		val routeCount = hostAllows.values.sumOf { it.size } +
			hostBlocks.values.sumOf { it.size } +
			tokAllows.values.sumOf { it.size } +
			tokBlocks.values.sumOf { it.size } +
			fallback.size

		return domainCount to routeCount
	}

	private fun buildCustomSnapshot(customRules: List<CustomRule>): CustomSnapshot {
		val allowExact = HashMap<String, CustomRule>()
		val allowZones = HashMap<String, CustomRule>()
		val blockExact = HashMap<String, CustomRule>()
		val blockZones = HashMap<String, CustomRule>()
		val allowComplex = ArrayList<CompiledCustomRule>()
		val blockComplex = ArrayList<CompiledCustomRule>()
		val perAppRules = ArrayList<CompiledCustomRule>()

		fun putNewer(map: MutableMap<String, CustomRule>, key: String, rule: CustomRule) {
			val prev = map[key]
			if (prev == null || rule.createdAt > prev.createdAt || (rule.createdAt == prev.createdAt && rule.id > prev.id))
				map[key] = rule
		}

		for (r in customRules) {
			val compiled = compileCustomRule(r) ?: continue
			if (compiled.appSet.isNotEmpty()) {
				perAppRules.add(compiled)
			} else if (!r.isRoute && r.matchMode == MODE_EXACT && !compiled.isSchemeIncluded) {
				if (r.isAllow)
					putNewer(allowExact, compiled.normPattern, r)
				else
					putNewer(blockExact, compiled.normPattern, r)
			} else if (
				!r.isRoute &&
				r.matchMode == MODE_WILDCARD &&
				compiled.normPattern.startsWith("*.") &&
				compiled.normPattern.indexOf('*', 2) == -1 &&
				!compiled.normPattern.contains('?')
			) {
				val zone = compiled.normPattern.substring(2)
				if (r.isAllow)
					putNewer(allowZones, zone, r)
				else
					putNewer(blockZones, zone, r)
			} else {
				if (r.isAllow)
					allowComplex.add(compiled)
				else
					blockComplex.add(compiled)
			}
		}

		val domCnt = allowExact.size + allowZones.size + blockExact.size + blockZones.size +
			allowComplex.count { !it.raw.isRoute } + blockComplex.count { !it.raw.isRoute } +
			perAppRules.count { !it.raw.isRoute }
		val rtCnt = allowComplex.count { it.raw.isRoute } + blockComplex.count { it.raw.isRoute } +
			perAppRules.count { it.raw.isRoute }

		return CustomSnapshot(
			allowExactDomains = allowExact,
			allowZones = allowZones,
			blockExactDomains = blockExact,
			blockZones = blockZones,
			allowComplex = allowComplex,
			blockComplex = blockComplex,
			perAppRules = perAppRules,
			domainCount = domCnt,
			routeCount = rtCnt,
		)
	}

	private fun buildBlocklistSnapshot(enabledLists: List<BlocklistSource>): BlocklistSnapshot {
		val listAllowExact = HashMap<String, String>(4096)
		val listAllowZones = HashMap<String, String>(8192)
		val listBlockExact = HashMap<String, String>(131072)
		val listBlockZones = HashMap<String, String>(262144)
		val hostRouteAllows = HashMap<String, MutableList<FastRouteRule>>(1024)
		val hostRouteBlocks = HashMap<String, MutableList<FastRouteRule>>(8192)
		val tokenRouteAllows = HashMap<String, MutableList<FastRouteRule>>(1024)
		val tokenRouteBlocks = HashMap<String, MutableList<FastRouteRule>>(16384)
		val fallbackRouteBlocks = ArrayList<FastRouteRule>(256)
		val genericCosmetics = LinkedHashSet<String>(2048)
		val domainCosmetics = HashMap<String, MutableList<String>>(4096)
		val domainCosmeticExceptions = HashMap<String, MutableSet<String>>(512)
		val removeParams = HashSet<String>(128)
		val seenRouteKeys = HashSet<String>(32768)
		val sourcePool = HashMap<String, String>(256)

		for (src in enabledLists) {
			val f = safeCacheFile(src.id)
			if (f == null || !f.exists())
				continue

			val titleInterned = sourcePool.getOrPut(src.title) { src.title }

			runCatching {
				BufferedReader(InputStreamReader(f.inputStream(), Charsets.UTF_8), 64 * 1024).use { reader ->
					while (true) {
						val rawLine = reader.readLine() ?: break
						parseLineIntoSets(
							rawLine = rawLine,
							listTitle = titleInterned,
							allowExact = listAllowExact,
							allowZones = listAllowZones,
							blockExact = listBlockExact,
							blockZones = listBlockZones,
							hostRouteAllows = hostRouteAllows,
							hostRouteBlocks = hostRouteBlocks,
							tokenRouteAllows = tokenRouteAllows,
							tokenRouteBlocks = tokenRouteBlocks,
							fallbackRouteBlocks = fallbackRouteBlocks,
							seenRouteKeys = seenRouteKeys,
							sourcePool = sourcePool,
							genericCosmetics = genericCosmetics,
							domainCosmetics = domainCosmetics,
							domainCosmeticExceptions = domainCosmeticExceptions,
							removeParams = removeParams,
						)
					}
				}
			}
		}

		compactRuleSets(
			allowExact = listAllowExact,
			allowZones = listAllowZones,
			blockExact = listBlockExact,
			blockZones = listBlockZones,
			hostRouteBlocks = hostRouteBlocks,
			sourcePool = sourcePool,
		)

		val routeTotal = hostRouteAllows.values.sumOf { it.size } +
			hostRouteBlocks.values.sumOf { it.size } +
			tokenRouteAllows.values.sumOf { it.size } +
			tokenRouteBlocks.values.sumOf { it.size } +
			fallbackRouteBlocks.size

		val domainTotal = listAllowExact.size + listAllowZones.size + listBlockExact.size + listBlockZones.size
		val cosmeticTotal = genericCosmetics.size + domainCosmetics.values.sumOf { it.size }

		return BlocklistSnapshot(
			allowExact = listAllowExact,
			allowZones = listAllowZones,
			blockExact = listBlockExact,
			blockZones = listBlockZones,
			hostRouteAllows = hostRouteAllows,
			hostRouteBlocks = hostRouteBlocks,
			tokenRouteAllows = tokenRouteAllows,
			tokenRouteBlocks = tokenRouteBlocks,
			fallbackRouteBlocks = fallbackRouteBlocks,
			genericCosmeticSelectors = genericCosmetics.toList(),
			domainCosmeticMap = domainCosmetics,
			domainCosmeticExceptions = domainCosmeticExceptions,
			removeParams = removeParams,
			domainCount = domainTotal,
			routeCount = routeTotal,
			cosmeticCount = cosmeticTotal,
		)
	}

	companion object {
		private const val MAX_GENERIC_COSMETICS = 5000
		private const val GENERIC_CSS_CHUNK_SIZE = 16
		private const val MAX_BLOCKLIST_BYTES = 150L * 1024L * 1024L

		const val RES_SCRIPT = 1 shl 0
		const val RES_IMAGE = 1 shl 1
		const val RES_STYLESHEET = 1 shl 2
		const val RES_XHR = 1 shl 3
		const val RES_SUBDOCUMENT = 1 shl 4
		const val RES_MEDIA = 1 shl 5
		const val RES_FONT = 1 shl 6
		const val RES_PING = 1 shl 7
		const val RES_WEBSOCKET = 1 shl 8
		const val RES_DOCUMENT = 1 shl 9
		const val RES_OTHER = 1 shl 10
		const val RES_ALL_MASK = (1 shl 11) - 1


		fun normalizeHost(input: String): String = com.renwixx.trueadblocker.engine.normalizeHost(input)

		inline fun forEachHostAndParent(normHost: String, block: (String) -> Unit) =
			com.renwixx.trueadblocker.engine.forEachHostAndParent(normHost, block)

		fun matchesHostOrParent(rawHost: String, domains: Set<String>): Boolean =
			com.renwixx.trueadblocker.engine.matchesHostOrParent(rawHost, domains)

		fun extractRegistrableDomain(rawHost: String): String =
			com.renwixx.trueadblocker.engine.extractRegistrableDomain(rawHost)

		fun classifyRequestTypeMask(
			method: String,
			pathAndQuery: String,
			acceptHeader: String,
			secDest: String,
			isWebSocket: Boolean,
		): Int = com.renwixx.trueadblocker.engine.classifyRequestTypeMask(
			method, pathAndQuery, acceptHeader, secDest, isWebSocket
		)

		fun validateRegex(pattern: String): String? = com.renwixx.trueadblocker.engine.validateRegex(pattern)

		fun compileCustomRule(rule: CustomRule): CompiledCustomRule? = com.renwixx.trueadblocker.engine.compileCustomRule(rule)

		fun testSingleCustomRule(rule: CustomRule, sampleInput: String): Boolean =
			com.renwixx.trueadblocker.engine.testSingleCustomRule(rule, sampleInput)

		fun globMatch(text: String, pattern: String): Boolean = com.renwixx.trueadblocker.engine.globMatch(text, pattern)

		fun adblockWildcardMatch(text: String, pattern: String): Boolean =
			com.renwixx.trueadblocker.engine.adblockWildcardMatch(text, pattern)

		internal fun compactRuleSets(
			allowExact: Map<String, String>,
			allowZones: Map<String, String>,
			blockExact: MutableMap<String, String>,
			blockZones: MutableMap<String, String>,
			hostRouteBlocks: MutableMap<String, MutableList<FastRouteRule>>,
			sourcePool: MutableMap<String, String> = HashMap(),
		) = com.renwixx.trueadblocker.engine.compactRuleSets(allowExact, allowZones, blockExact, blockZones, hostRouteBlocks, sourcePool)

		internal fun compileChunkedHideCss(selectors: List<String>, chunkSize: Int): String =
			com.renwixx.trueadblocker.engine.compileChunkedHideCss(selectors, chunkSize)

		internal fun isBalancedAndSafeCssSelector(rawSel: String): Boolean =
			com.renwixx.trueadblocker.engine.isBalancedAndSafeCssSelector(rawSel)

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
		): Boolean? = com.renwixx.trueadblocker.engine.parseLineIntoSets(
			rawLine, listTitle, allowExact, allowZones, blockExact, blockZones,
			hostRouteAllows, hostRouteBlocks, tokenRouteAllows, tokenRouteBlocks, fallbackRouteBlocks,
			seenRouteKeys, sourcePool, genericCosmetics, domainCosmetics, domainCosmeticExceptions, removeParams,
		)
	}
}
