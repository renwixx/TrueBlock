package com.renwixx.trueadblocker.ui

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import com.renwixx.trueadblocker.AppContainer
import com.renwixx.trueadblocker.appContainer
import com.renwixx.trueadblocker.data.AggregatedLog
import com.renwixx.trueadblocker.data.AppConfig
import com.renwixx.trueadblocker.data.AppTrafficRow
import com.renwixx.trueadblocker.data.BackupInspection
import com.renwixx.trueadblocker.data.BackupSections
import com.renwixx.trueadblocker.data.BlocklistSource
import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.DailyBucket
import com.renwixx.trueadblocker.data.DomainStatRow
import com.renwixx.trueadblocker.data.HourlyBucket
import com.renwixx.trueadblocker.data.HttpsDomainGroup
import com.renwixx.trueadblocker.data.MODE_EXACT
import com.renwixx.trueadblocker.data.MODE_WILDCARD
import com.renwixx.trueadblocker.data.ProxyProfile
import com.renwixx.trueadblocker.data.RawLog
import com.renwixx.trueadblocker.data.RuleSourceStatRow
import com.renwixx.trueadblocker.data.TrackerParamStat
import com.renwixx.trueadblocker.data.TrafficTotalsEntity
import com.renwixx.trueadblocker.data.escapeSqlLike
import com.renwixx.trueadblocker.engine.GitHubBlocklistExplorer
import com.renwixx.trueadblocker.engine.GitHubRawListCandidate
import com.renwixx.trueadblocker.engine.GitHubRepoItem
import com.renwixx.trueadblocker.net.AdBlockTileService
import com.renwixx.trueadblocker.net.AdBlockVpnService
import com.renwixx.trueadblocker.net.AppUpdater
import com.renwixx.trueadblocker.net.MitmProxy
import androidx.annotation.StringRes
import com.renwixx.trueadblocker.R
import com.renwixx.trueadblocker.net.UpdateInfo
import com.renwixx.trueadblocker.net.UpdateUiState
import com.renwixx.trueadblocker.net.UpstreamProxy
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

const val ACTIVITY_MODE_GROUPED = 0
const val ACTIVITY_MODE_HTTPS_URLS = 1
const val ACTIVITY_MODE_LIVE_RAW = 2

data class ActivityFilter(
	val query: String = "",
	val blockFilter: Int = -1,
	val isTopSort: Boolean = false,
	val viewMode: Int = ACTIVITY_MODE_GROUPED,
	val isHttpsLiveStream: Boolean = false,
	val appPkgFilter: String = "",
	val isShortenUrls: Boolean = true,
	val isGroupHttpsByDomain: Boolean = false,
	val selectedHttpsDomain: String = "",
	val responseTypeFilter: String = "",
	val customFileExt: String = "",
)

data class RuleFilter(
	val tabIndex: Int = 0,
	val query: String = "",
)

const val ANALYTICS_PERIOD_ALL = 0
const val ANALYTICS_PERIOD_24H = 24
const val ANALYTICS_PERIOD_72H = 72
const val ANALYTICS_PERIOD_7D = 168
const val ANALYTICS_PERIOD_30D = 720

const val ANALYTICS_SORT_BLOCKED = 0
const val ANALYTICS_SORT_RATE = 1
const val ANALYTICS_SORT_TOTAL = 2
const val ANALYTICS_SORT_ALLOWED = 3

data class AnalyticsFilterState(
	val periodHours: Int = ANALYTICS_PERIOD_ALL,
	val appPkg: String = "",
	val domainStatusFilter: Int = 1,
	val appSortMode: Int = ANALYTICS_SORT_BLOCKED,
	val excludedApps: Set<String> = emptySet(),
	val selectedHourEpoch: Long? = null,
	val selectedDayEpoch: Long? = null,
)

data class AnalyticsScopeSummary(
	val totalRequests: Long = 0L,
	val totalBlocked: Long = 0L,
	val totalAllowed: Long = 0L,
	val globalTotalRequests: Long = 0L,
	val globalTotalBlocked: Long = 0L,
	val excludedRequests: Long = 0L,
	val excludedBlocked: Long = 0L,
)

data class InstalledAppItem(
	val packageName: String,
	val label: String,
	val isSystem: Boolean,
)


@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
	application: Application,
	private val _container: AppContainer,
) : AndroidViewModel(application) {
	constructor(application: Application) : this(application, application.appContainer())

	private val _app: Application = application
	private val _db = _container.db
	private val _labelSp = _app.getSharedPreferences("trueblock_pkg_labels", Context.MODE_PRIVATE)
	val prefs = _container.prefs
	val engine = _container.engine
	val ca = _container.ca

	val config: StateFlow<AppConfig> = prefs.state
	val vpnState = AdBlockVpnService.runtime
	val engineStats = engine.stats
	val rulesRevision = engine.revision
	val caStatus = ca.status

	private val _totals: StateFlow<TrafficTotalsEntity> = _db.trafficDao().observeTotalsEntity()
		.map { it ?: TrafficTotalsEntity() }
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TrafficTotalsEntity())

	val totalRequests: StateFlow<Long> = _totals
		.map { it.totalRequests }
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

	val totalBlocked: StateFlow<Long> = _totals
		.map { it.totalBlocked }
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

	val totalAllowed: StateFlow<Long> = _totals
		.map { it.totalAllowed }
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

	val totalCnameUncloaked: StateFlow<Long> = _totals
		.map { it.totalCname }
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

	val totalTrackerParamsRemoved: StateFlow<Long> = _db.trackerParamDao().observeTotalRemoved()
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

	val topTrackerParams: StateFlow<List<TrackerParamStat>> = _db.trackerParamDao().observeTopParams()
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

	val blocklists: StateFlow<List<BlocklistSource>> = _db.blocklistDao().observeAll()
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

	val loggedApps: StateFlow<List<String>> = _db.trafficDao().observeLoggedAppPackages()
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

	private val _activityFilter = MutableStateFlow(ActivityFilter())
	val activityFilter: StateFlow<ActivityFilter> = _activityFilter.asStateFlow()

	private val _ruleFilter = MutableStateFlow(RuleFilter())
	val ruleFilter: StateFlow<RuleFilter> = _ruleFilter.asStateFlow()

	private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
	val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

	private val _installedPkgSet = MutableStateFlow<Set<String>>(emptySet())
	val installedPkgSet: StateFlow<Set<String>> = _installedPkgSet.asStateFlow()

	private val _isAppsLoading = MutableStateFlow(false)
	val isAppsLoading: StateFlow<Boolean> = _isAppsLoading.asStateFlow()

	private val _hourlyBuckets = MutableStateFlow<List<HourlyBucket>>(emptyList())
	val hourlyBuckets: StateFlow<List<HourlyBucket>> = _hourlyBuckets.asStateFlow()

	private val _dailyBuckets = MutableStateFlow<List<DailyBucket>>(emptyList())
	val dailyBuckets: StateFlow<List<DailyBucket>> = _dailyBuckets.asStateFlow()

	private val _analyticsFilter = MutableStateFlow(AnalyticsFilterState())
	val analyticsFilter: StateFlow<AnalyticsFilterState> = _analyticsFilter.asStateFlow()

	private val _analyticsScopeSummary = MutableStateFlow(AnalyticsScopeSummary())
	val analyticsScopeSummary: StateFlow<AnalyticsScopeSummary> = _analyticsScopeSummary.asStateFlow()

	private val _topAppsBreakdown = MutableStateFlow<List<AppTrafficRow>>(emptyList())
	val topAppsBreakdown: StateFlow<List<AppTrafficRow>> = _topAppsBreakdown.asStateFlow()

	private val _topDomainsBreakdown = MutableStateFlow<List<DomainStatRow>>(emptyList())
	val topDomainsBreakdown: StateFlow<List<DomainStatRow>> = _topDomainsBreakdown.asStateFlow()

	private val _topRuleSources = MutableStateFlow<List<RuleSourceStatRow>>(emptyList())
	val topRuleSources: StateFlow<List<RuleSourceStatRow>> = _topRuleSources.asStateFlow()

	private val _collapsedAnalyticsSections = MutableStateFlow<Set<String>>(emptySet())
	val collapsedAnalyticsSections: StateFlow<Set<String>> = _collapsedAnalyticsSections.asStateFlow()

	private val _testingProxyId = MutableStateFlow("")
	val testingProxyId: StateFlow<String> = _testingProxyId.asStateFlow()

	private val _githubRepos = MutableStateFlow<List<GitHubRepoItem>>(emptyList())
	val githubRepos: StateFlow<List<GitHubRepoItem>> = _githubRepos.asStateFlow()

	private val _isGithubLoading = MutableStateFlow(false)
	val isGithubLoading: StateFlow<Boolean> = _isGithubLoading.asStateFlow()

	private val _repoFiles = MutableStateFlow<List<GitHubRawListCandidate>>(emptyList())
	val repoFiles: StateFlow<List<GitHubRawListCandidate>> = _repoFiles.asStateFlow()

	private val _isRepoFilesLoading = MutableStateFlow(false)
	val isRepoFilesLoading: StateFlow<Boolean> = _isRepoFilesLoading.asStateFlow()

	private val _isCheckingBlocklistUpdates = MutableStateFlow(false)
	val isCheckingBlocklistUpdates: StateFlow<Boolean> = _isCheckingBlocklistUpdates.asStateFlow()
	private var _lastBlocklistCheckMs = 0L

	private val _stagedImport = MutableStateFlow<Pair<String, BackupInspection>?>(null)
	val stagedImport: StateFlow<Pair<String, BackupInspection>?> = _stagedImport.asStateFlow()

	val updateState: StateFlow<UpdateUiState> = AppUpdater.state
	val tlsRejectedApps: StateFlow<Set<String>> = MitmProxy.tlsRejectedApps

	private val _toastChannel = Channel<String>(Channel.BUFFERED)
	val toastEvents: Flow<String> = _toastChannel.receiveAsFlow()

	private val _labelRevision = MutableStateFlow(0)
	val labelRevision: StateFlow<Int> = _labelRevision.asStateFlow()

	private val _iconCache = LruCache<String, ImageBitmap>(400)
	private val _iconCacheDir = File(_app.cacheDir, "app_icons")
	private val _fastLabels = ConcurrentHashMap<String, String>(128)
	private val _pendingLookups: MutableSet<String> = Collections.synchronizedSet(HashSet())

	private val _syncQueue = ConcurrentLinkedQueue<suspend () -> Unit>()
	private var _syncWorkerJob: Job? = null
	private var _analyticsJob: Job? = null

	private val _pagingCfg = PagingConfig(
		pageSize = 50,
		prefetchDistance = 25,
		initialLoadSize = 60,
		enablePlaceholders = false,
	)

	init {
		viewModelScope.launch(Dispatchers.IO) {
			_iconCacheDir.mkdirs()
			var loadedAny = false
			for ((k, v) in _labelSp.all) {
				if (v is String && _fastLabels.putIfAbsent(k, v) == null)
					loadedAny = true
			}
			if (loadedAny)
				_labelRevision.value = _labelRevision.value + 1
		}
		loadInstalledAppsIfNeeded()
		if (prefs.state.value.isAutoCheckUpdates && AppUpdater.state.value is UpdateUiState.Idle)
			checkForUpdates(isSilent = true)
	}

	internal class SnapshotOffsetPagingSource<T : Any>(
		private val loader: suspend (limit: Int, offset: Int) -> List<T>,
	) : PagingSource<Int, T>() {
		override fun getRefreshKey(state: PagingState<Int, T>): Int? {
			val anchor = state.anchorPosition ?: return null
			val page = state.closestPageToPosition(anchor) ?: return null
			val pageStart = page.prevKey ?: page.nextKey?.minus(page.data.size)?.coerceAtLeast(0) ?: 0
			return pageStart.coerceAtLeast(0)
		}

		// prevKey stores the current page's start offset so Prepend loads [max(0, end - loadSize), end) with zero overlap
		override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
			return try {
				when (params) {
					is LoadParams.Prepend -> {
						val endExclusive = params.key.coerceAtLeast(0)
						if (endExclusive == 0) {
							return LoadResult.Page(data = emptyList(), prevKey = null, nextKey = null)
						}
						val startOffset = (endExclusive - params.loadSize).coerceAtLeast(0)
						val count = endExclusive - startOffset
						val items = loader(count, startOffset)
						LoadResult.Page(
							data = items,
							prevKey = if (startOffset == 0) null else startOffset,
							nextKey = if (items.isEmpty()) null else startOffset + items.size,
						)
					}
					else -> {
						val offset = (params.key ?: 0).coerceAtLeast(0)
						val limit = params.loadSize
						val items = loader(limit, offset)
						LoadResult.Page(
							data = items,
							prevKey = if (offset == 0) null else offset,
							nextKey = if (items.size < limit) null else offset + items.size,
						)
					}
				}
			} catch (t: Throwable) {
				LoadResult.Error(t)
			}
		}
	}

	private val _activityResetTick = MutableStateFlow(0L)

	val pagedAggregated: Flow<PagingData<AggregatedLog>> = combine(_activityFilter, _activityResetTick) { f, _ -> f }
		.flatMapLatest { f ->
			val routeMode = if (f.viewMode == ACTIVITY_MODE_HTTPS_URLS) 1 else 0
			val safeQuery = escapeSqlLike(f.query.trim())
			val typeF = if (f.viewMode == ACTIVITY_MODE_HTTPS_URLS) f.responseTypeFilter else ""
			val extF = if (typeF == "file") escapeSqlLike(f.customFileExt.trim().lowercase().removePrefix(".")) else ""
			val hostF = if (f.viewMode == ACTIVITY_MODE_HTTPS_URLS && f.isGroupHttpsByDomain) f.selectedHttpsDomain else ""
			Pager(_pagingCfg) {
				SnapshotOffsetPagingSource { limit, offset ->
					if (f.isTopSort) {
						_db.trafficDao().queryPageTop(safeQuery, f.blockFilter, routeMode, f.appPkgFilter, typeF, extF, hostF, limit, offset)
					} else {
						_db.trafficDao().queryPageRecent(safeQuery, f.blockFilter, routeMode, f.appPkgFilter, typeF, extF, hostF, limit, offset)
					}
				}
			}.flow
		}
		.cachedIn(viewModelScope)

	val pagedHttpsDomains: Flow<PagingData<HttpsDomainGroup>> = combine(_activityFilter, _activityResetTick) { f, _ -> f }
		.flatMapLatest { f ->
			val safeQuery = escapeSqlLike(f.query.trim())
			val extF = if (f.responseTypeFilter == "file") escapeSqlLike(f.customFileExt.trim().lowercase().removePrefix(".")) else ""
			Pager(_pagingCfg) {
				SnapshotOffsetPagingSource { limit, offset ->
					_db.trafficDao().queryPageHttpsDomains(
						q = safeQuery,
						blockFilter = f.blockFilter,
						appPkg = f.appPkgFilter,
						typeFilter = f.responseTypeFilter,
						customExt = extF,
						isTopSort = if (f.isTopSort) 1 else 0,
						limit = limit,
						offset = offset,
					)
				}
			}.flow
		}
		.cachedIn(viewModelScope)

	val pagedRaw: Flow<PagingData<RawLog>> = combine(_activityFilter, _activityResetTick) { f, _ -> f }
		.flatMapLatest { f ->
			val routesFlag = if (f.viewMode == ACTIVITY_MODE_HTTPS_URLS) 1 else 0
			val safeQuery = escapeSqlLike(f.query.trim())
			val typeF = if (f.viewMode == ACTIVITY_MODE_HTTPS_URLS) f.responseTypeFilter else ""
			val extF = if (typeF == "file") escapeSqlLike(f.customFileExt.trim().lowercase().removePrefix(".")) else ""
			Pager(_pagingCfg) {
				var snapshotMaxId = -1L
				SnapshotOffsetPagingSource { limit, offset ->
					if (snapshotMaxId < 0L)
						snapshotMaxId = _db.trafficDao().getMaxRawId()
					if (snapshotMaxId <= 0L) {
						emptyList()
					} else {
						_db.trafficDao().queryPageRaw(safeQuery, f.blockFilter, routesFlag, f.appPkgFilter, typeF, extF, snapshotMaxId, limit, offset)
					}
				}
			}.flow
		}
		.cachedIn(viewModelScope)

	val pagedCustomRules: Flow<PagingData<CustomRule>> = _ruleFilter
		.flatMapLatest { rf ->
			val safeQuery = escapeSqlLike(rf.query.trim())
			Pager(_pagingCfg) {
				when (rf.tabIndex) {
					1 -> _db.ruleDao().pageRules(isAllow = false, isRoutesOnly = 0, q = safeQuery)
					2 -> _db.ruleDao().pageRules(isAllow = true, isRoutesOnly = 0, q = safeQuery)
					3 -> _db.ruleDao().pageRouteRules(q = safeQuery)
					else -> _db.ruleDao().pageAllRules(q = safeQuery)
				}
			}.flow
		}
		.cachedIn(viewModelScope)

	val customRulesSummary: StateFlow<Pair<Int, Int>> = _db.ruleDao().observeEnabled()
		.combine(engineStats) { rules, _ ->
			val blockedCount = rules.count { !it.isAllow }
			val allowedCount = rules.count { it.isAllow }
			blockedCount to allowedCount
		}
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0 to 0)

	fun localizedContext(): Context = TranslationManager.localizedContext(_app, prefs.state.value.languageCode)

	fun str(@StringRes id: Int, vararg args: Any): String {
		val ctx = localizedContext()
		return if (args.isEmpty()) ctx.getString(id) else ctx.getString(id, *args)
	}

	fun setLanguage(code: String) {
		prefs.update { it.copy(languageCode = code) }
		TranslationManager.applySystemLocaleIfSupported(_app, code)
		AdBlockTileService.requestRefresh(_app)
		AdBlockVpnService.refreshNotification(_app)
	}

	fun postMessage(msg: String) {
		if (msg.isNotEmpty())
			_toastChannel.trySend(msg)
	}

	fun updateActivityFilter(transform: (ActivityFilter) -> ActivityFilter) {
		_activityFilter.value = transform(_activityFilter.value)
	}

	fun updateRuleFilter(transform: (RuleFilter) -> RuleFilter) {
		_ruleFilter.value = transform(_ruleFilter.value)
	}

	fun evaluateLive(target: String, isRoute: Boolean, appPkg: String = "") = engine.evaluateTargetLive(target, isRoute, appPkg)

	fun matchCustomFast(target: String, isRoute: Boolean, appPkg: String = "") = engine.matchCustomOnly(target, isRoute, appPkg)

	fun snoozeProtection(minutes: Int) {
		AdBlockVpnService.snooze(_app, minutes)
		val ctx = localizedContext()
		postMessage("${ctx.getString(R.string.msg_snoozed_for)} ${minutes}${ctx.getString(R.string.min_short)}")
	}

	fun resumeProtection() {
		AdBlockVpnService.resume(_app)
		postMessage(str(R.string.msg_resumed))
	}

	fun setAnalyticsAppFilter(appPkg: String) {
		updateAnalyticsFilter { it.copy(appPkg = appPkg) }
	}

	fun toggleAnalyticsExcludedApp(appPkg: String) {
		if (appPkg.isBlank())
			return
		updateAnalyticsFilter { cur ->
			val next = if (cur.excludedApps.contains(appPkg)) cur.excludedApps - appPkg else cur.excludedApps + appPkg
			cur.copy(excludedApps = next)
		}
	}

	fun clearAnalyticsExcludedApps() {
		updateAnalyticsFilter { it.copy(excludedApps = emptySet()) }
	}

	fun toggleAnalyticsSection(sectionKey: String) {
		val cur = _collapsedAnalyticsSections.value
		_collapsedAnalyticsSections.value = if (cur.contains(sectionKey)) cur - sectionKey else cur + sectionKey
	}

	fun setAllAnalyticsSectionsCollapsed(keys: Set<String>, isCollapseAll: Boolean) {
		_collapsedAnalyticsSections.value = if (isCollapseAll) keys else emptySet()
	}

	fun updateAnalyticsFilter(transform: (AnalyticsFilterState) -> AnalyticsFilterState) {
		val next = transform(_analyticsFilter.value)
		if (next == _analyticsFilter.value)
			return
		_analyticsFilter.value = next
		refreshAnalytics()
	}

	fun refreshAnalytics() {
		_analyticsJob?.cancel()
		_analyticsJob = viewModelScope.launch(Dispatchers.IO) {
			val f = _analyticsFilter.value
			val now = System.currentTimeMillis()
			val isDailyMode = f.periodHours >= ANALYTICS_PERIOD_7D
			val periodDays = (f.periodHours / 24).coerceAtLeast(1)
			val sinceDay = (now / 86_400_000L) - (periodDays - 1).toLong()
			val chartHours = if (f.periodHours == ANALYTICS_PERIOD_72H) 72L else 24L
			val chartSince = now - chartHours * 3_600_000L
			val periodSince = if (f.periodHours > 0) now - f.periodHours.toLong() * 3_600_000L else 0L
			val appPkg = f.appPkg

			val activeHour = if (!isDailyMode) f.selectedHourEpoch else null
			val activeDay = if (isDailyMode) f.selectedDayEpoch else null
			val sliceFromTs = when {
				activeHour != null -> activeHour * 3_600_000L
				activeDay != null -> activeDay * 86_400_000L
				else -> 0L
			}
			val sliceToTs = when {
				activeHour != null -> (activeHour + 1L) * 3_600_000L
				activeDay != null -> (activeDay + 1L) * 86_400_000L
				else -> 0L
			}
			val isSliceActive = activeHour != null || activeDay != null

			if (isDailyMode) {
				_dailyBuckets.value = _db.trafficDao().getDailyActivity(sinceDay, appPkg)
			} else {
				_hourlyBuckets.value = if (appPkg.isEmpty()) {
					_db.trafficDao().getHourlyActivity(chartSince)
				} else {
					_db.trafficDao().getHourlyActivityForApp(appPkg, chartSince)
				}
			}

			val apps = when {
				activeHour != null -> _db.trafficDao().getTopAppsBreakdownForHour(activeHour, sliceFromTs, sliceToTs, 60)
				activeDay != null -> _db.trafficDao().getTopAppsBreakdownForDay(activeDay, sliceFromTs, sliceToTs, 60)
				isDailyMode -> _db.trafficDao().getTopAppsBreakdownDailySince(sinceDay, periodSince, 60)
				periodSince > 0L -> _db.trafficDao().getTopAppsBreakdownSince(periodSince, 60)
				else -> _db.trafficDao().getTopAppsBreakdown(60)
			}
			_topAppsBreakdown.value = apps

			val globalTotalReq: Long
			val globalTotalBlocked: Long
			var scopeReq: Long
			var scopeBlocked: Long
			if (activeHour != null) {
				val g = _db.trafficDao().getHourTotals(activeHour)
				globalTotalBlocked = g.blockedCount
				globalTotalReq = g.blockedCount + g.allowedCount
				if (appPkg.isEmpty()) {
					scopeBlocked = g.blockedCount
					scopeReq = globalTotalReq
				} else {
					val a = _db.trafficDao().getHourTotalsForApp(appPkg, activeHour)
					scopeBlocked = a.blockedCount
					scopeReq = a.blockedCount + a.allowedCount
				}
			} else if (activeDay != null) {
				val g = _db.trafficDao().getDayTotals(activeDay, "")
				globalTotalBlocked = g.blockedCount
				globalTotalReq = g.blockedCount + g.allowedCount
				if (appPkg.isEmpty()) {
					scopeBlocked = g.blockedCount
					scopeReq = globalTotalReq
				} else {
					val a = _db.trafficDao().getDayTotals(activeDay, appPkg)
					scopeBlocked = a.blockedCount
					scopeReq = a.blockedCount + a.allowedCount
				}
			} else if (isDailyMode) {
				val g = _db.trafficDao().getDailyPeriodTotals(sinceDay, "")
				globalTotalBlocked = g.blockedCount
				globalTotalReq = g.blockedCount + g.allowedCount
				if (appPkg.isEmpty()) {
					scopeBlocked = g.blockedCount
					scopeReq = globalTotalReq
				} else {
					val a = _db.trafficDao().getDailyPeriodTotals(sinceDay, appPkg)
					scopeBlocked = a.blockedCount
					scopeReq = a.blockedCount + a.allowedCount
				}
			} else if (periodSince > 0L) {
				val g = _db.trafficDao().getPeriodTotals(periodSince)
				globalTotalBlocked = g.blockedCount
				globalTotalReq = g.blockedCount + g.allowedCount
				if (appPkg.isEmpty()) {
					scopeBlocked = g.blockedCount
					scopeReq = globalTotalReq
				} else {
					val a = _db.trafficDao().getPeriodTotalsForApp(appPkg, periodSince)
					scopeBlocked = a.blockedCount
					scopeReq = a.blockedCount + a.allowedCount
				}
			} else {
				globalTotalReq = totalRequests.value
				globalTotalBlocked = totalBlocked.value
				if (appPkg.isEmpty()) {
					scopeReq = globalTotalReq
					scopeBlocked = globalTotalBlocked
				} else {
					val st = _db.trafficDao().getAppStat(appPkg)
					scopeReq = st?.totalHits ?: 0L
					scopeBlocked = st?.blockedHits ?: 0L
				}
			}

			var exclReq = 0L
			var exclBlocked = 0L
			if (appPkg.isEmpty() && f.excludedApps.isNotEmpty()) {
				val byPkg = apps.associateBy { it.appPkg }
				for (exPkg in f.excludedApps) {
					val row = byPkg[exPkg]
					if (row != null) {
						exclReq += row.totalHits
						exclBlocked += row.blockedHits
					} else if (activeHour != null) {
						val p = _db.trafficDao().getHourTotalsForApp(exPkg, activeHour)
						exclReq += p.blockedCount + p.allowedCount
						exclBlocked += p.blockedCount
					} else if (activeDay != null) {
						val p = _db.trafficDao().getDayTotals(activeDay, exPkg)
						exclReq += p.blockedCount + p.allowedCount
						exclBlocked += p.blockedCount
					} else if (isDailyMode) {
						val p = _db.trafficDao().getDailyPeriodTotals(sinceDay, exPkg)
						exclReq += p.blockedCount + p.allowedCount
						exclBlocked += p.blockedCount
					} else if (periodSince > 0L) {
						val p = _db.trafficDao().getPeriodTotalsForApp(exPkg, periodSince)
						exclReq += p.blockedCount + p.allowedCount
						exclBlocked += p.blockedCount
					} else {
						val st = _db.trafficDao().getAppStat(exPkg)
						if (st != null) {
							exclReq += st.totalHits
							exclBlocked += st.blockedHits
						}
					}
				}
				scopeReq = (scopeReq - exclReq).coerceAtLeast(0L)
				scopeBlocked = (scopeBlocked - exclBlocked).coerceAtLeast(0L)
			}

			_analyticsScopeSummary.value = AnalyticsScopeSummary(
				totalRequests = scopeReq,
				totalBlocked = scopeBlocked,
				totalAllowed = (scopeReq - scopeBlocked).coerceAtLeast(0L),
				globalTotalRequests = globalTotalReq,
				globalTotalBlocked = globalTotalBlocked,
				excludedRequests = exclReq,
				excludedBlocked = exclBlocked,
			)

			val rawDomains = if (isSliceActive) {
				_db.trafficDao().getTopDomainsInRange(
					appPkg = appPkg,
					fromTs = sliceFromTs,
					toTs = sliceToTs,
					statusFilter = f.domainStatusFilter,
					limit = 35,
				)
			} else {
				_db.trafficDao().getTopDomainsBreakdown(
					appPkg = appPkg,
					sinceTs = periodSince,
					statusFilter = f.domainStatusFilter,
					limit = 35,
				)
			}
			_topDomainsBreakdown.value = if (appPkg.isEmpty() && f.excludedApps.isNotEmpty()) {
				rawDomains.filterNot { f.excludedApps.contains(it.lastApp) }.take(20)
			} else {
				rawDomains.take(20)
			}

			val rawSources = if (isSliceActive) {
				_db.trafficDao().getTopRuleSourcesInRange(
					appPkg = appPkg,
					fromTs = sliceFromTs,
					toTs = sliceToTs,
					limit = 100,
				)
			} else {
				_db.trafficDao().getTopRuleSourcesRaw(
					appPkg = appPkg,
					sinceTs = periodSince,
					limit = 100,
				)
			}
			val grouped = LinkedHashMap<String, Pair<Long, Int>>()
			for (row in rawSources) {
				val cleanName = normalizeRuleSourceLabel(row.ruleSource)
				val prev = grouped[cleanName]
				if (prev == null)
					grouped[cleanName] = row.blockedHits to row.uniqueTargets
				else
					grouped[cleanName] = (prev.first + row.blockedHits) to (prev.second + row.uniqueTargets)
			}
			_topRuleSources.value = grouped.entries
				.map { (name, pair) -> RuleSourceStatRow(name, pair.first, pair.second) }
				.sortedByDescending { it.blockedHits }
				.take(12)
		}
	}

	private fun normalizeRuleSourceLabel(raw: String): String {
		val head = raw.substringBefore(" • ").trim()
		return when {
			head.startsWith("Custom Rule", ignoreCase = true) || head.startsWith("custom:", ignoreCase = true) -> "Custom Rule"
			head.startsWith("Per-App Firewall", ignoreCase = true) -> "Per-App Firewall"
			head.contains(':') -> head.substringBefore(':').trim().ifEmpty { head }
			else -> head.ifEmpty { "Blocklist" }
		}
	}

	fun clearTrackerParamStats() {
		viewModelScope.launch(Dispatchers.IO) {
			_db.trackerParamDao().clearAll()
			postMessage(str(R.string.msg_track_stats_cleared))
		}
	}

	fun saveCustomRule(rule: CustomRule) {
		viewModelScope.launch(Dispatchers.IO) {
			val cleanPattern = rule.pattern.trim()
			val normalizedApps = CustomRule.encodeAppPackages(rule.targetAppSet())
			val updated = rule.copy(
				pattern = cleanPattern,
				appPackages = normalizedApps,
				createdAt = System.currentTimeMillis(),
			)
			_db.ruleDao().deleteByPatternAndApps(cleanPattern, !updated.isAllow, updated.appPackages)
			_db.ruleDao().upsert(updated)
			engine.reloadCustomRulesOnly()
			AdBlockVpnService.instance?.refreshTunnelModeIfNeeded()
			postMessage(str(if (updated.isAllow) R.string.msg_saved_allow else R.string.msg_saved_block))
		}
	}

	fun quickToggleDomainRule(domainOrRoute: String, isMakeBlocked: Boolean) {
		viewModelScope.launch(Dispatchers.IO) {
			val clean = domainOrRoute.trim()
			val slashIdx = clean.indexOf('/')
			val isRoute = slashIdx >= 0
			val isLikelyTruncatedRoute = isRoute && (clean.length - slashIdx) >= 320
			val effectivePattern = if (isLikelyTruncatedRoute && !clean.endsWith('*')) "$clean*" else clean
			val effectiveMode = if (isLikelyTruncatedRoute) MODE_WILDCARD else MODE_EXACT

			// Remove opposite and stale global rules for this exact pattern so the latest user decision always wins
			_db.ruleDao().deleteByPatternAndApps(effectivePattern, isMakeBlocked, "")
			_db.ruleDao().deleteByPatternAndApps(effectivePattern, !isMakeBlocked, "")
			_db.ruleDao().upsert(
				CustomRule(
					pattern = effectivePattern,
					matchMode = effectiveMode,
					isAllow = !isMakeBlocked,
					isRoute = isRoute,
					isEnabled = true,
					createdAt = System.currentTimeMillis(),
				)
			)
			engine.reloadCustomRulesOnly()
			AdBlockVpnService.instance?.refreshTunnelModeIfNeeded()
			val prefix = str(if (isMakeBlocked) R.string.filter_blocked else R.string.filter_allowed)
			postMessage("$prefix: $effectivePattern")
		}
	}

	fun toggleCustomRuleEnabled(rule: CustomRule) {
		viewModelScope.launch(Dispatchers.IO) {
			_db.ruleDao().setEnabled(rule.id, !rule.isEnabled)
			engine.reloadCustomRulesOnly()
			AdBlockVpnService.instance?.refreshTunnelModeIfNeeded()
		}
	}

	fun deleteCustomRule(id: Long) {
		viewModelScope.launch(Dispatchers.IO) {
			_db.ruleDao().deleteById(id)
			engine.reloadCustomRulesOnly()
			AdBlockVpnService.instance?.refreshTunnelModeIfNeeded()
		}
	}

	fun clearTrafficLogs() {
		viewModelScope.launch(Dispatchers.IO) {
			_container.traffic.clearAll()
			_activityResetTick.value = _activityResetTick.value + 1L
			refreshAnalytics()
			postMessage(str(R.string.msg_history_cleared))
		}
	}

	@Synchronized
	private fun enqueueSyncTask(task: suspend () -> Unit) {
		_syncQueue.add(task)
		if (_syncWorkerJob?.isActive == true)
			return

		engine.resetCancelFlag()
		_syncWorkerJob = viewModelScope.launch(Dispatchers.IO) {
			while (true) {
				if (engine.isCancelRequested) {
					_syncQueue.clear()
					break
				}
				val next = _syncQueue.poll() ?: break
				try {
					next()
				} catch (_: CancellationException) {
					_syncQueue.clear()
					break
				}
			}
		}
	}

	@Synchronized
	fun cancelSync() {
		_syncQueue.clear()
		engine.cancelActiveSync()
		_syncWorkerJob?.cancel()
		_syncWorkerJob = null
		postMessage(str(R.string.msg_sync_stopped))
	}

	fun toggleBlocklist(src: BlocklistSource) {
		val nextEnabled = !src.isEnabled
		if (!nextEnabled) {
			viewModelScope.launch(Dispatchers.IO) {
				_db.blocklistDao().setEnabled(src.id, false)
				engine.reloadBlocklists()
			}
			return
		}

		viewModelScope.launch(Dispatchers.IO) {
			_db.blocklistDao().setEnabled(src.id, true)
		}
		enqueueSyncTask {
			val res = engine.syncBlocklist(src.copy(isEnabled = true))
			if (res.isFailure && res.exceptionOrNull() !is CancellationException)
				postMessage("${str(R.string.msg_sync_error)} (${src.title}): ${res.exceptionOrNull()?.message}")
		}
	}

	fun refreshSingleBlocklist(src: BlocklistSource) {
		enqueueSyncTask {
			val res = engine.syncBlocklist(src)
			if (res.isSuccess)
				postMessage("${src.title}: ${str(R.string.msg_updated)}")
			else if (res.exceptionOrNull() !is CancellationException)
				postMessage("${str(R.string.msg_update_failed)}: ${res.exceptionOrNull()?.message}")
		}
	}

	fun checkBlocklistUpdatesIfNeeded(isForce: Boolean = false) {
		val now = System.currentTimeMillis()
		if (!isForce && now - _lastBlocklistCheckMs < 5 * 60_000L)
			return
		if (_isCheckingBlocklistUpdates.value || engineStats.value.isSyncing)
			return
		_isCheckingBlocklistUpdates.value = true
		viewModelScope.launch(Dispatchers.IO) {
			try {
				val updates = engine.checkBlocklistUpdates()
				_lastBlocklistCheckMs = System.currentTimeMillis()
				if (isForce && updates == 0)
					postMessage(str(R.string.msg_latest_version))
			} finally {
				_isCheckingBlocklistUpdates.value = false
			}
		}
	}

	fun refreshAllBlocklists() {
		enqueueSyncTask {
			val updates = engine.checkBlocklistUpdates()
			_lastBlocklistCheckMs = System.currentTimeMillis()
			if (updates == 0 && engine.areAllEnabledCached()) {
				postMessage(str(R.string.msg_latest_version))
				return@enqueueSyncTask
			}
			val isCompleted = engine.syncAllEnabled(isForce = true)
			if (isCompleted) {
				prefs.update { it.copy(lastAutoSyncMs = System.currentTimeMillis()) }
				postMessage(str(R.string.msg_lists_updated))
			}
		}
	}

	fun addCustomUrlBlocklist(title: String, url: String) {
		val cleanUrl = url.trim()
		val digest = MessageDigest.getInstance("SHA-256").digest(cleanUrl.toByteArray(Charsets.UTF_8))
		val hexId = digest.take(8).joinToString("") { "%02x".format(it) }
		val id = "custom_$hexId"
		val src = BlocklistSource(
			id = id,
			title = title.trim().ifEmpty { cleanUrl.substringAfterLast('/') },
			url = cleanUrl,
			category = "Custom URL",
			desc = cleanUrl,
			isHighlight = false,
			isEnabled = true,
		)
		viewModelScope.launch(Dispatchers.IO) {
			_db.blocklistDao().upsert(src)
		}
		enqueueSyncTask {
			val res = engine.syncBlocklist(src)
			if (res.isSuccess)
				postMessage("${str(R.string.msg_added_synced)}: ${src.title}")
			else if (res.exceptionOrNull() !is CancellationException)
				postMessage("${str(R.string.msg_download_failed)}: ${res.exceptionOrNull()?.message}")
		}
	}

	fun deleteCustomBlocklist(src: BlocklistSource) {
		viewModelScope.launch(Dispatchers.IO) {
			_db.blocklistDao().deleteById(src.id)
			engine.deleteCachedList(src.id)
			engine.reloadBlocklists()
		}
	}

	fun importLocalBlocklistContent(fileName: String, content: String) {
		viewModelScope.launch(Dispatchers.IO) {
			val ctx = localizedContext()
			runCatching {
				val id = "local_${System.currentTimeMillis()}"
				engine.importLocalListFile(id, fileName.ifBlank { "Local Filter" }, content)
				postMessage("${ctx.getString(R.string.msg_list_imported)}: $fileName")
			}.onFailure { e ->
				postMessage("${ctx.getString(R.string.msg_import_error)}: ${e.message}")
			}
		}
	}

	fun importLocalBlocklistStream(fileName: String, openStream: () -> InputStream?) {
		viewModelScope.launch(Dispatchers.IO) {
			val ctx = localizedContext()
			runCatching {
				val stream = openStream() ?: throw IllegalStateException(ctx.getString(R.string.msg_file_open_failed))
				val id = "local_${System.currentTimeMillis()}"
				stream.use { inp ->
					engine.importLocalListStream(id, fileName.ifBlank { "Local Filter" }, inp)
				}
				postMessage("${ctx.getString(R.string.msg_list_imported)}: $fileName")
			}.onFailure { e ->
				postMessage("${ctx.getString(R.string.msg_import_error)}: ${e.message}")
			}
		}
	}

	fun searchGitHubLists(query: String) {
		if (_isGithubLoading.value)
			return
		_isGithubLoading.value = true
		viewModelScope.launch {
			val res = GitHubBlocklistExplorer.searchRepos(query)
			res.onSuccess { _githubRepos.value = it }
				.onFailure { postMessage("${str(R.string.msg_gh_search_failed)}: ${it.message}") }
			_isGithubLoading.value = false
		}
	}

	fun inspectGitHubRepoFiles(repo: GitHubRepoItem) {
		_isRepoFilesLoading.value = true
		_repoFiles.value = emptyList()
		viewModelScope.launch {
			val res = GitHubBlocklistExplorer.listFilterFilesInRepo(repo)
			res.onSuccess { _repoFiles.value = it }
				.onFailure { postMessage("${str(R.string.msg_repo_tree_failed)}: ${it.message}") }
			_isRepoFilesLoading.value = false
		}
	}

	fun clearInspectedRepoFiles() {
		_repoFiles.value = emptyList()
	}

	fun generateCa() {
		viewModelScope.launch(Dispatchers.Default) {
			ca.generateOrRegenerateCa()
			postMessage(str(R.string.msg_ca_generated))
		}
	}

	fun appLabelFast(pkg: String): String {
		if (pkg.isEmpty() || pkg == "System DNS")
			return pkg
		_fastLabels[pkg]?.let { return it }

		if (_pendingLookups.add(pkg)) {
			viewModelScope.launch(Dispatchers.IO) {
				val pm = _app.packageManager
				val label = runCatching {
					val ai = pm.getApplicationInfo(pkg, 0)
					pm.getApplicationLabel(ai).toString()
				}.getOrDefault(pkg)
				val formatted = if (label == pkg) pkg else "$label ($pkg)"
				_fastLabels[pkg] = formatted
				_labelSp.edit().putString(pkg, formatted).apply()
				_pendingLookups.remove(pkg)
				_labelRevision.value = _labelRevision.value + 1
			}
		}

		return pkg
	}

	fun appNameOnlyFast(pkg: String): String {
		if (pkg.isEmpty() || pkg == "System DNS")
			return pkg
		val full = appLabelFast(pkg)
		val suffix = " ($pkg)"
		return if (full.endsWith(suffix) && full.length > suffix.length) {
			full.substring(0, full.length - suffix.length)
		} else {
			full
		}
	}

	suspend fun getAppsForTarget(target: String, fallbackApp: String): List<String> {
		val fromRaw = kotlinx.coroutines.withContext(Dispatchers.IO) {
			_db.trafficDao().getAppsForTarget(target, 30)
		}
		val merged = LinkedHashSet<String>(fromRaw.size + 1)
		for (p in fromRaw) {
			if (p.isNotBlank())
				merged.add(p)
		}
		if (fallbackApp.isNotBlank())
			merged.add(fallbackApp)
		val realApps = merged.filter { it != "System DNS" }
		return if (realApps.isNotEmpty()) realApps else merged.toList()
	}

	fun loadInstalledAppsIfNeeded() {
		if (_installedApps.value.isNotEmpty() || _isAppsLoading.value)
			return

		_isAppsLoading.value = true
		viewModelScope.launch(Dispatchers.IO) {
			val pm = _app.packageManager
			val pkgs = pm.getInstalledApplications(PackageManager.GET_META_DATA)
			val ownPkg = _app.packageName
			val list = ArrayList<InstalledAppItem>(pkgs.size)
			val pkgSet = HashSet<String>(pkgs.size)
			val spEditor = _labelSp.edit()

			for (ai in pkgs) {
				if (ai.packageName == ownPkg)
					continue
				pkgSet.add(ai.packageName)
				val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(ai.packageName)
				val formatted = if (label == ai.packageName) label else "$label (${ai.packageName})"
				_fastLabels[ai.packageName] = formatted
				spEditor.putString(ai.packageName, formatted)
				val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
					(ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
				list.add(
					InstalledAppItem(
						packageName = ai.packageName,
						label = label,
						isSystem = isSys,
					)
				)
			}
			spEditor.apply()

			list.sortBy { it.label.lowercase() }
			_installedPkgSet.value = pkgSet
			_installedApps.value = list
			_labelRevision.value = _labelRevision.value + 1
			_isAppsLoading.value = false

			for (item in list) {
				if (!item.isSystem && _iconCache.get(item.packageName) == null)
					loadAndCacheIconSync(item.packageName)
			}
		}
	}

	fun getCachedAppIcon(packageName: String): ImageBitmap? = _iconCache.get(packageName)

	suspend fun getAppIcon(packageName: String): ImageBitmap? {
		_iconCache.get(packageName)?.let { return it }

		return withContext(Dispatchers.IO) {
			loadAndCacheIconSync(packageName)
		}
	}

	private fun loadAndCacheIconSync(packageName: String): ImageBitmap? {
		_iconCache.get(packageName)?.let { return it }
		if (packageName.isEmpty() || packageName == "System DNS")
			return null

		val safeName = packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
		val diskFile = File(_iconCacheDir, "$safeName.png")
		if (diskFile.exists()) {
			val decoded = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap() }.getOrNull()
			if (decoded != null) {
				_iconCache.put(packageName, decoded)
				return decoded
			}
		}

		return runCatching {
			val d = _app.packageManager.getApplicationIcon(packageName)
			val w = d.intrinsicWidth.coerceIn(48, 96)
			val h = d.intrinsicHeight.coerceIn(48, 96)
			val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
			val canvas = Canvas(bmp)
			d.setBounds(0, 0, w, h)
			d.draw(canvas)
			runCatching {
				_iconCacheDir.mkdirs()
				FileOutputStream(diskFile).use { fos ->
					bmp.compress(Bitmap.CompressFormat.PNG, 90, fos)
				}
			}
			bmp.asImageBitmap().also { _iconCache.put(packageName, it) }
		}.getOrNull()
	}

	fun toggleAppBypass(pkg: String) {
		var isAdded = false
		prefs.update { cur ->
			val next = cur.bypassedApps.toMutableSet()
			isAdded = next.add(pkg)
			if (!isAdded)
				next.remove(pkg)
			cur.copy(bypassedApps = next)
		}
		if (isAdded) {
			viewModelScope.launch(Dispatchers.IO) {
				runCatching { _db.trafficDao().deleteAllByApp(pkg) }
			}
		}
	}

	fun toggleAppHttpsInspect(pkg: String) {
		var isNowEnabled = false
		prefs.update { cur ->
			val next = cur.httpsInspectedApps.toMutableSet()
			isNowEnabled = next.add(pkg)
			if (!isNowEnabled)
				next.remove(pkg)
			cur.copy(httpsInspectedApps = next)
		}
		if (isNowEnabled && !com.renwixx.trueadblocker.data.DEFAULT_BROWSER_PACKAGES.contains(pkg))
			postMessage(str(R.string.apps_https_may_not_trust))
	}

	fun toggleAppFirewallWifi(pkg: String) {
		prefs.update { cur ->
			val next = cur.firewallWifiApps.toMutableSet()
			if (!next.add(pkg))
				next.remove(pkg)
			cur.copy(firewallWifiApps = next)
		}
	}

	fun toggleAppFirewallMobile(pkg: String) {
		prefs.update { cur ->
			val next = cur.firewallMobileApps.toMutableSet()
			if (!next.add(pkg))
				next.remove(pkg)
			cur.copy(firewallMobileApps = next)
		}
	}

	fun toggleAppFirewallBoth(pkg: String) {
		prefs.update { cur ->
			val isCurrentlyBlocked = cur.firewallWifiApps.contains(pkg) || cur.firewallMobileApps.contains(pkg)
			val nextWifi = cur.firewallWifiApps.toMutableSet()
			val nextMob = cur.firewallMobileApps.toMutableSet()
			if (isCurrentlyBlocked) {
				nextWifi.remove(pkg)
				nextMob.remove(pkg)
			} else {
				nextWifi.add(pkg)
				nextMob.add(pkg)
			}
			cur.copy(firewallWifiApps = nextWifi, firewallMobileApps = nextMob)
		}
	}

	fun saveProxyProfile(profile: ProxyProfile) {
		prefs.update { cur ->
			val mutable = cur.proxies.toMutableList()
			val idx = mutable.indexOfFirst { it.id == profile.id }
			if (idx >= 0)
				mutable[idx] = profile
			else
				mutable.add(profile)
			cur.copy(proxies = mutable)
		}
		postMessage("${str(R.string.msg_proxy_saved)}: ${profile.name}")
	}

	fun deleteProxyProfile(id: String) {
		prefs.update { cur ->
			cur.copy(proxies = cur.proxies.filterNot { it.id == id })
		}
		postMessage(str(R.string.msg_proxy_removed))
	}

	fun toggleProxyProfileEnabled(id: String) {
		prefs.update { cur ->
			val updated = cur.proxies.map { p ->
				if (p.id == id) p.copy(isEnabled = !p.isEnabled) else p
			}
			cur.copy(proxies = updated)
		}
	}

	fun toggleAppInPrimaryProxy(pkg: String): Boolean {
		val curProxies = prefs.state.value.proxies
		if (curProxies.isEmpty())
			return false

		val target = curProxies.firstOrNull { it.isEnabled && !it.isAllApps }
			?: curProxies.firstOrNull { !it.isAllApps }
			?: curProxies.first()

		val nextPkgs = target.appPackages.toMutableSet()
		val isAdded = nextPkgs.add(pkg)
		if (!isAdded)
			nextPkgs.remove(pkg)

		val updatedTarget = target.copy(isAllApps = false, appPackages = nextPkgs)
		prefs.update { cur ->
			cur.copy(proxies = cur.proxies.map { if (it.id == target.id) updatedTarget else it })
		}
		val msgPrefix = str(if (isAdded) R.string.msg_routed_via else R.string.msg_removed_from)
		postMessage("$msgPrefix ${target.name}")

		return true
	}

	fun testProxyProfile(profile: ProxyProfile) {
		if (_testingProxyId.value.isNotEmpty())
			return

		_testingProxyId.value = profile.id
		viewModelScope.launch(Dispatchers.IO) {
			val protector: ((java.net.Socket) -> Boolean)? = AdBlockVpnService.instance?.let { svc ->
				{ sock -> svc.protect(sock) }
			}
			val res = UpstreamProxy.testProxyLatency(profile, protector)
			val ctx = localizedContext()
			res.onSuccess { ms ->
				postMessage("${profile.name}: ${ctx.getString(R.string.msg_proxy_ok)} (${ms} ms)")
			}.onFailure { e ->
				postMessage("${profile.name} ${ctx.getString(R.string.msg_proxy_failed)}: ${e.message ?: ctx.getString(R.string.msg_unreachable)}")
			}
			_testingProxyId.value = ""
		}
	}

	fun resetEngineTuning() {
		prefs.resetEngineTuningToDefaults()
		postMessage(str(R.string.msg_defaults_restored))
	}

	suspend fun buildBackupJson(sections: BackupSections = BackupSections()): String {
		return withContext(Dispatchers.IO) {
			prefs.exportJson(_db, sections)
		}
	}

	fun stageBackupImport(text: String) {
		viewModelScope.launch(Dispatchers.IO) {
			val ctx = localizedContext()
			runCatching {
				val info = prefs.inspectBackupContent(text)
				if (info.isPlainTextRules) {
					val rulesOnly = BackupSections(
						isGeneralConfig = false,
						isDnsAndNetworks = false,
						isAppsAndProxies = false,
						isCustomRules = true,
						isBlocklists = false,
					)
					prefs.importJson(text, _db, rulesOnly)
					engine.reloadCustomRulesOnly()
					postMessage(ctx.getString(R.string.msg_rules_imported, info.customRulesCount))
				} else {
					_stagedImport.value = text to info
				}
			}.onFailure {
				postMessage("${ctx.getString(R.string.msg_import_error)}: ${it.message}")
			}
		}
	}

	fun confirmStagedImport(sections: BackupSections) {
		val staged = _stagedImport.value ?: return
		_stagedImport.value = null
		if (!sections.hasAnySelected)
			return

		viewModelScope.launch(Dispatchers.IO) {
			val ctx = localizedContext()
			runCatching {
				prefs.importJson(staged.first, _db, sections)
				engine.reloadFromDiskAndDb()
				postMessage(ctx.getString(R.string.msg_backup_imported))
				if (sections.isBlocklists)
					refreshAllBlocklists()
			}.onFailure {
				postMessage("${ctx.getString(R.string.msg_import_error)}: ${it.message}")
			}
		}
	}

	fun dismissStagedImport() {
		_stagedImport.value = null
	}

	fun checkForUpdates(isSilent: Boolean = false) {
		val cur = AppUpdater.state.value
		if (cur is UpdateUiState.Checking || cur is UpdateUiState.Downloading)
			return

		if (!isSilent)
			AppUpdater.updateState(UpdateUiState.Checking)

		viewModelScope.launch(Dispatchers.IO) {
			val res = AppUpdater.checkForUpdate()
			val ctx = localizedContext()
			res.onSuccess { info ->
				prefs.update { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
				if (info != null) {
					val existing = AppUpdater.state.value
					val isSameReady = existing is UpdateUiState.ReadyToInstall &&
						existing.info.identityKey() == info.identityKey() &&
						existing.file.exists()
					if (!isSameReady)
						AppUpdater.updateState(UpdateUiState.Available(info))

					if (isSilent) {
						val latestCfg = prefs.state.value
						if (AppUpdater.shouldNotifyUpdate(info, latestCfg.lastNotifiedUpdateKey)) {
							if (AppUpdater.showUpdateNotification(ctx, info))
								prefs.update { it.copy(lastNotifiedUpdateKey = info.identityKey()) }
						}
					} else {
						postMessage("${ctx.getString(R.string.home_update_available)}: ${info.versionName}")
					}
				} else {
					AppUpdater.updateState(UpdateUiState.UpToDate)
					if (!isSilent)
						postMessage(ctx.getString(R.string.msg_latest_version))
				}
			}.onFailure { err ->
				if (isSilent) {
					if (AppUpdater.state.value is UpdateUiState.Checking)
						AppUpdater.updateState(UpdateUiState.Idle)
				} else {
					val msg = err.message ?: ctx.getString(R.string.msg_network_error)
					AppUpdater.updateState(UpdateUiState.Error(msg))
					postMessage("${ctx.getString(R.string.msg_update_check_failed)}: $msg")
				}
			}
		}
	}

	fun downloadAndInstallUpdate() {
		val cur = AppUpdater.state.value
		if (cur is UpdateUiState.ReadyToInstall && cur.file.exists()) {
			triggerApkInstall(cur.file)
			return
		}
		val info = when (cur) {
			is UpdateUiState.Available -> cur.info
			is UpdateUiState.ReadyToInstall -> cur.info
			else -> return
		}

		AppUpdater.updateState(UpdateUiState.Downloading(info, 0f))
		viewModelScope.launch(Dispatchers.IO) {
			val res = AppUpdater.downloadAndVerifyApk(_app, info) { p ->
				AppUpdater.updateState(UpdateUiState.Downloading(info, p))
			}
			val ctx = localizedContext()
			res.onSuccess { apkFile ->
				AppUpdater.updateState(UpdateUiState.ReadyToInstall(info, apkFile))
				withContext(Dispatchers.Main) {
					triggerApkInstall(apkFile)
				}
			}.onFailure { err ->
				val msg = err.message ?: ctx.getString(R.string.msg_download_failed)
				AppUpdater.updateState(UpdateUiState.Error(msg))
				postMessage("${ctx.getString(R.string.msg_update_failed)}: $msg")
			}
		}
	}

	private fun triggerApkInstall(apkFile: File) {
		val ctx = localizedContext()
		if (!AppUpdater.canInstallPackages(_app)) {
			postMessage(ctx.getString(R.string.msg_enable_unknown_apps))
			runCatching { AppUpdater.openUnknownSourcesSettings(_app) }
			return
		}
		runCatching {
			AppUpdater.launchApkInstaller(_app, apkFile)
		}.onFailure { err ->
			postMessage("${ctx.getString(R.string.msg_installer_error)}: ${err.message}")
		}
	}

	fun setCosmeticDisabledForHost(rawHost: String, isDisabled: Boolean) {
		val host = rawHost.trim().lowercase().trimEnd('.')
		if (host.isEmpty())
			return
		prefs.update { cfg ->
			val next = if (isDisabled) cfg.cosmeticDisabledDomains + host else cfg.cosmeticDisabledDomains - host
			cfg.copy(cosmeticDisabledDomains = next)
		}
	}

	fun setCosmeticGenericDisabledForHost(rawHost: String, isDisabled: Boolean) {
		val host = rawHost.trim().lowercase().trimEnd('.')
		if (host.isEmpty())
			return
		prefs.update { cfg ->
			val next = if (isDisabled) cfg.cosmeticGenericDisabledDomains + host else cfg.cosmeticGenericDisabledDomains - host
			cfg.copy(cosmeticGenericDisabledDomains = next)
		}
	}

	fun setCosmeticSelectorException(scopeHost: String, rawSelector: String, isExcluded: Boolean) {
		val key = scopeHost.trim().lowercase().trimEnd('.')
		val sel = rawSelector.trim()
		if (key.isEmpty() || sel.isEmpty())
			return
		prefs.update { cfg ->
			val curMap = cfg.cosmeticSelectorExceptions.toMutableMap()
			val curSet = curMap[key]?.toMutableSet() ?: LinkedHashSet()
			if (isExcluded) curSet.add(sel) else curSet.remove(sel)
			if (curSet.isEmpty()) curMap.remove(key) else curMap[key] = curSet
			cfg.copy(cosmeticSelectorExceptions = curMap)
		}
	}

	fun setCosmeticSelectorsExceptionBulk(scopeHost: String, selectors: Collection<String>, isExcluded: Boolean) {
		val key = scopeHost.trim().lowercase().trimEnd('.')
		val cleanSels = selectors.map { it.trim() }.filter { it.isNotEmpty() }
		if (key.isEmpty() || cleanSels.isEmpty())
			return
		prefs.update { cfg ->
			val curMap = cfg.cosmeticSelectorExceptions.toMutableMap()
			val curSet = curMap[key]?.toMutableSet() ?: LinkedHashSet()
			if (isExcluded) curSet.addAll(cleanSels) else curSet.removeAll(cleanSels.toSet())
			if (curSet.isEmpty()) curMap.remove(key) else curMap[key] = curSet
			cfg.copy(cosmeticSelectorExceptions = curMap)
		}
	}

	fun addCustomDomainCosmeticSelector(rawHost: String, rawSelector: String) {
		val host = rawHost.trim().lowercase().trimEnd('.')
		val sel = rawSelector.trim()
		if (
			host.isEmpty() ||
			sel.isEmpty() ||
			sel.length > 512 ||
			sel.contains('{') ||
			sel.contains('}') ||
			sel.contains('<')
		) {
			return
		}
		prefs.update { cfg ->
			val curMap = cfg.customDomainCosmeticSelectors.toMutableMap()
			val curSet = curMap[host]?.toMutableSet() ?: LinkedHashSet()
			curSet.add(sel)
			curMap[host] = curSet
			cfg.copy(customDomainCosmeticSelectors = curMap)
		}
	}

	fun removeCustomDomainCosmeticSelector(rawHost: String, rawSelector: String) {
		val host = rawHost.trim().lowercase().trimEnd('.')
		val sel = rawSelector.trim()
		if (host.isEmpty() || sel.isEmpty())
			return
		prefs.update { cfg ->
			val curMap = cfg.customDomainCosmeticSelectors.toMutableMap()
			val curSet = curMap[host]?.toMutableSet() ?: return@update cfg
			curSet.remove(sel)
			if (curSet.isEmpty()) curMap.remove(host) else curMap[host] = curSet
			cfg.copy(customDomainCosmeticSelectors = curMap)
		}
	}

	fun setTrackParamDisabledForHost(rawHost: String, isDisabled: Boolean) {
		val host = rawHost.trim().lowercase().trimEnd('.')
		if (host.isEmpty())
			return
		prefs.update { cfg ->
			val next = if (isDisabled) cfg.trackParamDisabledDomains + host else cfg.trackParamDisabledDomains - host
			cfg.copy(trackParamDisabledDomains = next)
		}
	}

	fun setTrackParamException(scopeHost: String, rawParam: String, isExcluded: Boolean) {
		val key = scopeHost.trim().lowercase().trimEnd('.')
		val param = rawParam.trim().lowercase()
		if (key.isEmpty() || param.isEmpty())
			return
		prefs.update { cfg ->
			val curMap = cfg.trackParamExceptions.toMutableMap()
			val curSet = curMap[key]?.toMutableSet() ?: LinkedHashSet()
			if (isExcluded) curSet.add(param) else curSet.remove(param)
			if (curSet.isEmpty()) curMap.remove(key) else curMap[key] = curSet
			cfg.copy(trackParamExceptions = curMap)
		}
	}
}
