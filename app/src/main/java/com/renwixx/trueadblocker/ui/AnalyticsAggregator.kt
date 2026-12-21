package com.renwixx.trueadblocker.ui

import com.renwixx.trueadblocker.data.AppTrafficRow
import com.renwixx.trueadblocker.data.DailyBucket
import com.renwixx.trueadblocker.data.DomainStatRow
import com.renwixx.trueadblocker.data.HourlyBucket
import com.renwixx.trueadblocker.data.RuleSourceStatRow
import com.renwixx.trueadblocker.data.TrafficDao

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

data class AnalyticsSnapshot(
	val isDailyMode: Boolean,
	val hourlyBuckets: List<HourlyBucket>? = null,
	val dailyBuckets: List<DailyBucket>? = null,
	val topApps: List<AppTrafficRow>,
	val summary: AnalyticsScopeSummary,
	val topDomains: List<DomainStatRow>,
	val topRuleSources: List<RuleSourceStatRow>,
)

class AnalyticsAggregator(
	private val _dao: TrafficDao,
) {
	suspend fun compute(
		filter: AnalyticsFilterState,
		globalAllTimeRequests: Long,
		globalAllTimeBlocked: Long,
		nowMs: Long = System.currentTimeMillis(),
	): AnalyticsSnapshot {
		val isDailyMode = filter.periodHours >= ANALYTICS_PERIOD_7D
		val periodDays = (filter.periodHours / 24).coerceAtLeast(1)
		val sinceDay = (nowMs / 86_400_000L) - (periodDays - 1).toLong()
		val chartHours = if (filter.periodHours == ANALYTICS_PERIOD_72H) 72L else 24L
		val chartSince = nowMs - chartHours * 3_600_000L
		val periodSince = if (filter.periodHours > 0) nowMs - filter.periodHours.toLong() * 3_600_000L else 0L
		val appPkg = filter.appPkg

		val activeHour = if (!isDailyMode) filter.selectedHourEpoch else null
		val activeDay = if (isDailyMode) filter.selectedDayEpoch else null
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

		val dailyBuckets = if (isDailyMode) _dao.getDailyActivity(sinceDay, appPkg) else null
		val hourlyBuckets = if (!isDailyMode) {
			if (appPkg.isEmpty()) _dao.getHourlyActivity(chartSince)
			else _dao.getHourlyActivityForApp(appPkg, chartSince)
		} else {
			null
		}

		val apps = when {
			activeHour != null -> _dao.getTopAppsBreakdownForHour(activeHour, sliceFromTs, sliceToTs, 60)
			activeDay != null -> _dao.getTopAppsBreakdownForDay(activeDay, sliceFromTs, sliceToTs, 60)
			isDailyMode -> _dao.getTopAppsBreakdownDailySince(sinceDay, periodSince, 60)
			periodSince > 0L -> _dao.getTopAppsBreakdownSince(periodSince, 60)
			else -> _dao.getTopAppsBreakdown(60)
		}

		val globalTotalReq: Long
		val globalTotalBlocked: Long
		var scopeReq: Long
		var scopeBlocked: Long
		if (activeHour != null) {
			val g = _dao.getHourTotals(activeHour)
			globalTotalBlocked = g.blockedCount
			globalTotalReq = g.blockedCount + g.allowedCount
			if (appPkg.isEmpty()) {
				scopeBlocked = g.blockedCount
				scopeReq = globalTotalReq
			} else {
				val a = _dao.getHourTotalsForApp(appPkg, activeHour)
				scopeBlocked = a.blockedCount
				scopeReq = a.blockedCount + a.allowedCount
			}
		} else if (activeDay != null) {
			val g = _dao.getDayTotals(activeDay, "")
			globalTotalBlocked = g.blockedCount
			globalTotalReq = g.blockedCount + g.allowedCount
			if (appPkg.isEmpty()) {
				scopeBlocked = g.blockedCount
				scopeReq = globalTotalReq
			} else {
				val a = _dao.getDayTotals(activeDay, appPkg)
				scopeBlocked = a.blockedCount
				scopeReq = a.blockedCount + a.allowedCount
			}
		} else if (isDailyMode) {
			val g = _dao.getDailyPeriodTotals(sinceDay, "")
			globalTotalBlocked = g.blockedCount
			globalTotalReq = g.blockedCount + g.allowedCount
			if (appPkg.isEmpty()) {
				scopeBlocked = g.blockedCount
				scopeReq = globalTotalReq
			} else {
				val a = _dao.getDailyPeriodTotals(sinceDay, appPkg)
				scopeBlocked = a.blockedCount
				scopeReq = a.blockedCount + a.allowedCount
			}
		} else if (periodSince > 0L) {
			val g = _dao.getPeriodTotals(periodSince)
			globalTotalBlocked = g.blockedCount
			globalTotalReq = g.blockedCount + g.allowedCount
			if (appPkg.isEmpty()) {
				scopeBlocked = g.blockedCount
				scopeReq = globalTotalReq
			} else {
				val a = _dao.getPeriodTotalsForApp(appPkg, periodSince)
				scopeBlocked = a.blockedCount
				scopeReq = a.blockedCount + a.allowedCount
			}
		} else {
			globalTotalReq = globalAllTimeRequests
			globalTotalBlocked = globalAllTimeBlocked
			if (appPkg.isEmpty()) {
				scopeReq = globalTotalReq
				scopeBlocked = globalTotalBlocked
			} else {
				val st = _dao.getAppStat(appPkg)
				scopeReq = st?.totalHits ?: 0L
				scopeBlocked = st?.blockedHits ?: 0L
			}
		}

		var exclReq = 0L
		var exclBlocked = 0L
		if (appPkg.isEmpty() && filter.excludedApps.isNotEmpty()) {
			val byPkg = apps.associateBy { it.appPkg }
			for (exPkg in filter.excludedApps) {
				val row = byPkg[exPkg]
				if (row != null) {
					exclReq += row.totalHits
					exclBlocked += row.blockedHits
				} else if (activeHour != null) {
					val p = _dao.getHourTotalsForApp(exPkg, activeHour)
					exclReq += p.blockedCount + p.allowedCount
					exclBlocked += p.blockedCount
				} else if (activeDay != null) {
					val p = _dao.getDayTotals(activeDay, exPkg)
					exclReq += p.blockedCount + p.allowedCount
					exclBlocked += p.blockedCount
				} else if (isDailyMode) {
					val p = _dao.getDailyPeriodTotals(sinceDay, exPkg)
					exclReq += p.blockedCount + p.allowedCount
					exclBlocked += p.blockedCount
				} else if (periodSince > 0L) {
					val p = _dao.getPeriodTotalsForApp(exPkg, periodSince)
					exclReq += p.blockedCount + p.allowedCount
					exclBlocked += p.blockedCount
				} else {
					val st = _dao.getAppStat(exPkg)
					if (st != null) {
						exclReq += st.totalHits
						exclBlocked += st.blockedHits
					}
				}
			}
			scopeReq = (scopeReq - exclReq).coerceAtLeast(0L)
			scopeBlocked = (scopeBlocked - exclBlocked).coerceAtLeast(0L)
		}

		val summary = AnalyticsScopeSummary(
			totalRequests = scopeReq,
			totalBlocked = scopeBlocked,
			totalAllowed = (scopeReq - scopeBlocked).coerceAtLeast(0L),
			globalTotalRequests = globalTotalReq,
			globalTotalBlocked = globalTotalBlocked,
			excludedRequests = exclReq,
			excludedBlocked = exclBlocked,
		)

		val rawDomains = if (isSliceActive) {
			_dao.getTopDomainsInRange(
				appPkg = appPkg,
				fromTs = sliceFromTs,
				toTs = sliceToTs,
				statusFilter = filter.domainStatusFilter,
				limit = 35,
			)
		} else {
			_dao.getTopDomainsBreakdown(
				appPkg = appPkg,
				sinceTs = periodSince,
				statusFilter = filter.domainStatusFilter,
				limit = 35,
			)
		}
		val topDomains = if (appPkg.isEmpty() && filter.excludedApps.isNotEmpty()) {
			rawDomains.filterNot { filter.excludedApps.contains(it.lastApp) }.take(20)
		} else {
			rawDomains.take(20)
		}

		val rawSources = if (isSliceActive) {
			_dao.getTopRuleSourcesInRange(
				appPkg = appPkg,
				fromTs = sliceFromTs,
				toTs = sliceToTs,
				limit = 100,
			)
		} else {
			_dao.getTopRuleSourcesRaw(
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
		val topRuleSources = grouped.entries
			.map { (name, pair) -> RuleSourceStatRow(name, pair.first, pair.second) }
			.sortedByDescending { it.blockedHits }
			.take(12)

		return AnalyticsSnapshot(
			isDailyMode = isDailyMode,
			hourlyBuckets = hourlyBuckets,
			dailyBuckets = dailyBuckets,
			topApps = apps,
			summary = summary,
			topDomains = topDomains,
			topRuleSources = topRuleSources,
		)
	}

	companion object {
		internal fun normalizeRuleSourceLabel(raw: String): String {
			val head = raw.substringBefore(" • ").trim()
			return when {
				head.startsWith("Custom Rule", ignoreCase = true) || head.startsWith("custom:", ignoreCase = true) -> "Custom Rule"
				head.startsWith("Per-App Firewall", ignoreCase = true) -> "Per-App Firewall"
				head.contains(':') -> head.substringBefore(':').trim().ifEmpty { head }
				else -> head.ifEmpty { "Blocklist" }
			}
		}
	}
}
