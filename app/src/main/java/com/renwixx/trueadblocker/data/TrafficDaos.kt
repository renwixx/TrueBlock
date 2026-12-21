package com.renwixx.trueadblocker.data

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface TrafficDao {
	@Query("SELECT appPkg FROM app_traffic_stats WHERE appPkg != '' ORDER BY totalHits DESC LIMIT 200")
	fun observeLoggedAppPackages(): Flow<List<String>>

	@RawQuery
	suspend fun rawQueryAgg(query: SupportSQLiteQuery): List<AggregatedLog>

	@RawQuery
	suspend fun rawQueryHttpsDomains(query: SupportSQLiteQuery): List<HttpsDomainGroup>

	@RawQuery
	suspend fun rawQueryRaw(query: SupportSQLiteQuery): List<RawLog>

	suspend fun queryPageRecent(
		q: String,
		blockFilter: Int,
		routeMode: Int,
		appPkg: String = "",
		typeFilter: String = "",
		customExt: String = "",
		hostFilter: String = "",
		limit: Int,
		offset: Int,
	): List<AggregatedLog> = rawQueryAgg(
		TrafficQueryBuilder.buildAggPageQuery(
			q = q,
			blockFilter = blockFilter,
			routeMode = routeMode,
			appPkg = appPkg,
			typeFilter = typeFilter,
			customExt = customExt,
			hostFilter = hostFilter,
			isTopSort = false,
			limit = limit,
			offset = offset,
		)
	)

	suspend fun queryPageTop(
		q: String,
		blockFilter: Int,
		routeMode: Int,
		appPkg: String = "",
		typeFilter: String = "",
		customExt: String = "",
		hostFilter: String = "",
		limit: Int,
		offset: Int,
	): List<AggregatedLog> = rawQueryAgg(
		TrafficQueryBuilder.buildAggPageQuery(
			q = q,
			blockFilter = blockFilter,
			routeMode = routeMode,
			appPkg = appPkg,
			typeFilter = typeFilter,
			customExt = customExt,
			hostFilter = hostFilter,
			isTopSort = true,
			limit = limit,
			offset = offset,
		)
	)

	suspend fun queryPageHttpsDomains(
		q: String,
		blockFilter: Int,
		appPkg: String,
		typeFilter: String,
		customExt: String,
		isTopSort: Int,
		limit: Int,
		offset: Int,
	): List<HttpsDomainGroup> = rawQueryHttpsDomains(
		TrafficQueryBuilder.buildHttpsDomainsQuery(
			q = q,
			blockFilter = blockFilter,
			appPkg = appPkg,
			typeFilter = typeFilter,
			customExt = customExt,
			isTopSort = isTopSort == 1,
			limit = limit,
			offset = offset,
		)
	)

	@Query("SELECT COALESCE(MAX(id), 0) FROM traffic_raw")
	suspend fun getMaxRawId(): Long

	suspend fun queryPageRaw(
		q: String,
		blockFilter: Int,
		isRoutesOnly: Int = 0,
		appPkg: String = "",
		typeFilter: String = "",
		customExt: String = "",
		maxId: Long,
		limit: Int,
		offset: Int,
	): List<RawLog> = rawQueryRaw(
		TrafficQueryBuilder.buildRawPageQuery(
			q = q,
			blockFilter = blockFilter,
			isRoutesOnly = isRoutesOnly,
			appPkg = appPkg,
			typeFilter = typeFilter,
			customExt = customExt,
			maxId = maxId,
			limit = limit,
			offset = offset,
		)
	)

	@Query(
		"""
		SELECT appPkg FROM traffic_raw
		WHERE target = :target AND appPkg != ''
		GROUP BY appPkg
		ORDER BY MAX(ts) DESC
		LIMIT :limit
		"""
	)
	suspend fun getAppsForTarget(target: String, limit: Int = 30): List<String>

	@Query(
		"""
		INSERT INTO traffic_agg (
			target, isBlocked, isRoute, hitCount, firstSeen, lastSeen, lastApp, lastRule,
			blockedHits, allowedHits, cnameHits, host, contentType, fileExt, isModified
		)
		VALUES (
			:target, :isBlocked, :isRoute, :delta, :firstSeen, :lastSeen, :lastApp, :lastRule,
			:blockedDelta, :allowedDelta, :cnameDelta, :host, :contentType, :fileExt, :isModified
		)
		ON CONFLICT(target) DO UPDATE SET
			hitCount = hitCount + :delta,
			blockedHits = blockedHits + :blockedDelta,
			allowedHits = allowedHits + :allowedDelta,
			cnameHits = cnameHits + :cnameDelta,
			lastSeen = MAX(lastSeen, :lastSeen),
			isBlocked = :isBlocked,
			isRoute = :isRoute,
			lastApp = CASE
				WHEN :lastApp != '' AND :lastApp != 'System DNS' THEN :lastApp
				WHEN lastApp = '' THEN :lastApp
				ELSE lastApp
			END,
			lastRule = :lastRule,
			host = CASE WHEN :host != '' THEN :host ELSE host END,
			contentType = CASE WHEN :contentType != '' THEN :contentType ELSE contentType END,
			fileExt = CASE WHEN :fileExt != '' THEN :fileExt ELSE fileExt END,
			isModified = :isModified
		"""
	)
	suspend fun upsertAgg(
		target: String,
		isBlocked: Boolean,
		isRoute: Boolean,
		delta: Long,
		blockedDelta: Long,
		allowedDelta: Long,
		cnameDelta: Long,
		firstSeen: Long,
		lastSeen: Long,
		lastApp: String,
		lastRule: String,
		host: String,
		contentType: String,
		fileExt: String,
		isModified: Boolean = false,
	)

	@Query(
		"""
		INSERT INTO traffic_totals (id, totalRequests, totalBlocked, totalAllowed, totalCname)
		VALUES (1, :reqDelta, :blockedDelta, :allowedDelta, :cnameDelta)
		ON CONFLICT(id) DO UPDATE SET
			totalRequests = MAX(0, totalRequests + :reqDelta),
			totalBlocked = MAX(0, totalBlocked + :blockedDelta),
			totalAllowed = MAX(0, totalAllowed + :allowedDelta),
			totalCname = MAX(0, totalCname + :cnameDelta)
		"""
	)
	suspend fun addGlobalTotals(
		reqDelta: Long,
		blockedDelta: Long,
		allowedDelta: Long,
		cnameDelta: Long,
	)

	@Query(
		"""
		INSERT INTO hourly_traffic_stats (hourEpoch, blockedCount, allowedCount)
		VALUES (:hourEpoch, :blockedDelta, :allowedDelta)
		ON CONFLICT(hourEpoch) DO UPDATE SET
			blockedCount = blockedCount + :blockedDelta,
			allowedCount = allowedCount + :allowedDelta
		"""
	)
	suspend fun upsertHourlyBucket(hourEpoch: Long, blockedDelta: Long, allowedDelta: Long)

	@Query(
		"""
		INSERT INTO app_hourly_traffic_stats (appPkg, hourEpoch, blockedCount, allowedCount)
		VALUES (:appPkg, :hourEpoch, :blockedDelta, :allowedDelta)
		ON CONFLICT(appPkg, hourEpoch) DO UPDATE SET
			blockedCount = blockedCount + :blockedDelta,
			allowedCount = allowedCount + :allowedDelta
		"""
	)
	suspend fun upsertAppHourlyBucket(appPkg: String, hourEpoch: Long, blockedDelta: Long, allowedDelta: Long)

	@Query(
		"""
		INSERT INTO app_traffic_stats (appPkg, totalHits, blockedHits, lastSeen)
		VALUES (:appPkg, :totalDelta, :blockedDelta, :lastSeen)
		ON CONFLICT(appPkg) DO UPDATE SET
			totalHits = totalHits + :totalDelta,
			blockedHits = blockedHits + :blockedDelta,
			lastSeen = MAX(lastSeen, :lastSeen)
		"""
	)
	suspend fun upsertAppStat(appPkg: String, totalDelta: Long, blockedDelta: Long, lastSeen: Long)

	@Insert(onConflict = OnConflictStrategy.IGNORE)
	suspend fun insertRawBatch(items: List<RawLog>)

	@Query(
		"""
		INSERT INTO daily_traffic_stats (dayEpoch, appPkg, blockedCount, allowedCount)
		VALUES (:dayEpoch, :appPkg, :blockedDelta, :allowedDelta)
		ON CONFLICT(dayEpoch, appPkg) DO UPDATE SET
			blockedCount = blockedCount + :blockedDelta,
			allowedCount = allowedCount + :allowedDelta
		"""
	)
	suspend fun upsertDailyBucket(dayEpoch: Long, appPkg: String, blockedDelta: Long, allowedDelta: Long)

	@Transaction
	suspend fun flushSamples(
		aggItems: Collection<AggBatchItem>,
		hourlyItems: Collection<HourlyBatchItem>,
		appItems: Collection<AppBatchItem>,
		rawItems: List<RawLog>,
		totalReqDelta: Long,
		totalBlockedDelta: Long,
		totalAllowedDelta: Long,
		totalCnameDelta: Long,
		appHourlyItems: Collection<AppHourlyBatchItem> = emptyList(),
		dailyItems: Collection<DailyBatchItem> = emptyList(),
	) {
		for (item in aggItems) {
			upsertAgg(
				target = item.target,
				isBlocked = item.isBlocked,
				isRoute = item.isRoute,
				delta = item.delta,
				blockedDelta = item.blockedDelta,
				allowedDelta = item.allowedDelta,
				cnameDelta = item.cnameDelta,
				firstSeen = item.firstSeen,
				lastSeen = item.lastSeen,
				lastApp = item.lastApp,
				lastRule = item.lastRule,
				host = item.host,
				contentType = item.contentType,
				fileExt = item.fileExt,
				isModified = item.isModified,
			)
		}
		if (totalReqDelta > 0L)
			addGlobalTotals(totalReqDelta, totalBlockedDelta, totalAllowedDelta, totalCnameDelta)
		for (hb in hourlyItems)
			upsertHourlyBucket(hb.hourEpoch, hb.blockedDelta, hb.allowedDelta)
		for (ahb in appHourlyItems)
			upsertAppHourlyBucket(ahb.appPkg, ahb.hourEpoch, ahb.blockedDelta, ahb.allowedDelta)
		for (dbItem in dailyItems)
			upsertDailyBucket(dbItem.dayEpoch, dbItem.appPkg, dbItem.blockedDelta, dbItem.allowedDelta)
		for (ab in appItems)
			upsertAppStat(ab.appPkg, ab.totalDelta, ab.blockedDelta, ab.lastSeen)
		if (rawItems.isNotEmpty())
			insertRawBatch(rawItems)
	}

	@Query(
		"""
		DELETE FROM traffic_raw
		WHERE id <= COALESCE(
			(SELECT id FROM traffic_raw ORDER BY id DESC LIMIT 1 OFFSET :maxRows),
			-1
		)
		"""
	)
	suspend fun trimRaw(maxRows: Int)

	@Query("DELETE FROM hourly_traffic_stats WHERE hourEpoch < :minHourEpoch")
	suspend fun trimHourlyBefore(minHourEpoch: Long)

	@Query("DELETE FROM app_hourly_traffic_stats WHERE hourEpoch < :minHourEpoch")
	suspend fun trimAppHourlyBefore(minHourEpoch: Long)

	@Query("DELETE FROM daily_traffic_stats WHERE dayEpoch < :minDayEpoch")
	suspend fun trimDailyBefore(minDayEpoch: Long)

	@Query("SELECT COUNT(*) FROM traffic_agg")
	suspend fun countAgg(): Int

	@Query(
		"""
		DELETE FROM traffic_agg
		WHERE target IN (
			SELECT target FROM traffic_agg
			ORDER BY lastSeen ASC
			LIMIT :deleteCount
		)
		"""
	)
	suspend fun trimOldestAgg(deleteCount: Int)

	@Query("SELECT * FROM traffic_totals WHERE id = 1 LIMIT 1")
	fun observeTotalsEntity(): Flow<TrafficTotalsEntity?>

	@Query(
		"""
		SELECT hourEpoch, blockedCount, allowedCount
		FROM hourly_traffic_stats
		WHERE hourEpoch >= (:sinceTs / 3600000)
		ORDER BY hourEpoch ASC
		"""
	)
	suspend fun getHourlyActivity(sinceTs: Long): List<HourlyBucket>

	@Query(
		"""
		SELECT hourEpoch, blockedCount, allowedCount
		FROM app_hourly_traffic_stats
		WHERE appPkg = :appPkg AND hourEpoch >= (:sinceTs / 3600000)
		ORDER BY hourEpoch ASC
		"""
	)
	suspend fun getHourlyActivityForApp(appPkg: String, sinceTs: Long): List<HourlyBucket>

	@Query(
		"""
		SELECT
			s.appPkg AS appPkg,
			s.totalHits AS totalHits,
			s.blockedHits AS blockedHits,
			(SELECT COUNT(*) FROM traffic_agg a WHERE a.lastApp = s.appPkg) AS uniqueDomains
		FROM app_traffic_stats s
		WHERE s.appPkg != '' AND s.appPkg != 'System DNS'
		ORDER BY s.blockedHits DESC, s.totalHits DESC
		LIMIT :limit
		"""
	)
	suspend fun getTopAppsBreakdown(limit: Int = 60): List<AppTrafficRow>

	@Query(
		"""
		SELECT
			h.appPkg AS appPkg,
			SUM(h.blockedCount + h.allowedCount) AS totalHits,
			SUM(h.blockedCount) AS blockedHits,
			(SELECT COUNT(*) FROM traffic_agg a WHERE a.lastApp = h.appPkg AND a.lastSeen >= :sinceTs) AS uniqueDomains
		FROM app_hourly_traffic_stats h
		WHERE h.appPkg != '' AND h.appPkg != 'System DNS' AND h.hourEpoch >= (:sinceTs / 3600000)
		GROUP BY h.appPkg
		ORDER BY SUM(h.blockedCount) DESC, SUM(h.blockedCount + h.allowedCount) DESC
		LIMIT :limit
		"""
	)
	suspend fun getTopAppsBreakdownSince(sinceTs: Long, limit: Int = 60): List<AppTrafficRow>

	@Query(
		"""
		SELECT
			COALESCE(SUM(blockedCount), 0) AS blockedCount,
			COALESCE(SUM(allowedCount), 0) AS allowedCount
		FROM hourly_traffic_stats
		WHERE hourEpoch >= (:sinceTs / 3600000)
		"""
	)
	suspend fun getPeriodTotals(sinceTs: Long): PeriodTotals

	@Query(
		"""
		SELECT
			COALESCE(SUM(blockedCount), 0) AS blockedCount,
			COALESCE(SUM(allowedCount), 0) AS allowedCount
		FROM app_hourly_traffic_stats
		WHERE appPkg = :appPkg AND hourEpoch >= (:sinceTs / 3600000)
		"""
	)
	suspend fun getPeriodTotalsForApp(appPkg: String, sinceTs: Long): PeriodTotals

	@Query(
		"""
		SELECT
			CASE WHEN host != '' THEN host ELSE target END AS host,
			SUM(hitCount) AS totalHits,
			SUM(blockedHits) AS blockedHits,
			SUM(allowedHits) AS allowedHits,
			MAX(lastApp) AS lastApp,
			MAX(lastRule) AS lastRule
		FROM traffic_agg
		WHERE (:appPkg = '' OR lastApp = :appPkg)
		AND (:sinceTs = 0 OR lastSeen >= :sinceTs)
		AND (
			:statusFilter = -1
			OR (:statusFilter = 1 AND blockedHits > 0)
			OR (:statusFilter = 0 AND allowedHits > 0)
		)
		GROUP BY CASE WHEN host != '' THEN host ELSE target END
		ORDER BY
			CASE
				WHEN :statusFilter = 1 THEN SUM(blockedHits)
				WHEN :statusFilter = 0 THEN SUM(allowedHits)
				ELSE SUM(hitCount)
			END DESC
		LIMIT :limit
		"""
	)
	suspend fun getTopDomainsBreakdown(
		appPkg: String = "",
		sinceTs: Long = 0L,
		statusFilter: Int = 1,
		limit: Int = 20,
	): List<DomainStatRow>

	@Query(
		"""
		SELECT
			lastRule AS ruleSource,
			SUM(blockedHits) AS blockedHits,
			COUNT(*) AS uniqueTargets
		FROM traffic_agg
		WHERE blockedHits > 0
		AND lastRule != ''
		AND (:appPkg = '' OR lastApp = :appPkg)
		AND (:sinceTs = 0 OR lastSeen >= :sinceTs)
		GROUP BY lastRule
		ORDER BY SUM(blockedHits) DESC
		LIMIT :limit
		"""
	)
	suspend fun getTopRuleSourcesRaw(
		appPkg: String = "",
		sinceTs: Long = 0L,
		limit: Int = 50,
	): List<RuleSourceStatRow>

	@Query(
		"""
		SELECT
			dayEpoch AS dayEpoch,
			COALESCE(SUM(blockedCount), 0) AS blockedCount,
			COALESCE(SUM(allowedCount), 0) AS allowedCount
		FROM daily_traffic_stats
		WHERE dayEpoch >= :sinceDay
		AND (:appPkg = '' OR appPkg = :appPkg)
		GROUP BY dayEpoch
		ORDER BY dayEpoch ASC
		"""
	)
	suspend fun getDailyActivity(sinceDay: Long, appPkg: String = ""): List<DailyBucket>

	@Query(
		"""
		SELECT
			COALESCE(SUM(blockedCount), 0) AS blockedCount,
			COALESCE(SUM(allowedCount), 0) AS allowedCount
		FROM daily_traffic_stats
		WHERE dayEpoch >= :sinceDay
		AND (:appPkg = '' OR appPkg = :appPkg)
		"""
	)
	suspend fun getDailyPeriodTotals(sinceDay: Long, appPkg: String = ""): PeriodTotals

	@Query(
		"""
		SELECT
			d.appPkg AS appPkg,
			SUM(d.blockedCount + d.allowedCount) AS totalHits,
			SUM(d.blockedCount) AS blockedHits,
			(SELECT COUNT(*) FROM traffic_agg a WHERE a.lastApp = d.appPkg AND a.lastSeen >= :sinceTs) AS uniqueDomains
		FROM daily_traffic_stats d
		WHERE d.appPkg != '' AND d.appPkg != 'System DNS' AND d.dayEpoch >= :sinceDay
		GROUP BY d.appPkg
		ORDER BY SUM(d.blockedCount) DESC, SUM(d.blockedCount + d.allowedCount) DESC
		LIMIT :limit
		"""
	)
	suspend fun getTopAppsBreakdownDailySince(sinceDay: Long, sinceTs: Long, limit: Int = 60): List<AppTrafficRow>

	@Query(
		"""
		SELECT
			COALESCE(SUM(blockedCount), 0) AS blockedCount,
			COALESCE(SUM(allowedCount), 0) AS allowedCount
		FROM hourly_traffic_stats
		WHERE hourEpoch = :hourEpoch
		"""
	)
	suspend fun getHourTotals(hourEpoch: Long): PeriodTotals

	@Query(
		"""
		SELECT
			COALESCE(SUM(blockedCount), 0) AS blockedCount,
			COALESCE(SUM(allowedCount), 0) AS allowedCount
		FROM app_hourly_traffic_stats
		WHERE appPkg = :appPkg AND hourEpoch = :hourEpoch
		"""
	)
	suspend fun getHourTotalsForApp(appPkg: String, hourEpoch: Long): PeriodTotals

	@Query(
		"""
		SELECT
			COALESCE(SUM(blockedCount), 0) AS blockedCount,
			COALESCE(SUM(allowedCount), 0) AS allowedCount
		FROM daily_traffic_stats
		WHERE dayEpoch = :dayEpoch
		AND (:appPkg = '' OR appPkg = :appPkg)
		"""
	)
	suspend fun getDayTotals(dayEpoch: Long, appPkg: String = ""): PeriodTotals

	@Query(
		"""
		SELECT
			h.appPkg AS appPkg,
			SUM(h.blockedCount + h.allowedCount) AS totalHits,
			SUM(h.blockedCount) AS blockedHits,
			(SELECT COUNT(DISTINCT CASE WHEN r.host != '' THEN r.host ELSE r.target END) FROM traffic_raw r WHERE r.appPkg = h.appPkg AND r.ts >= :fromTs AND r.ts < :toTs) AS uniqueDomains
		FROM app_hourly_traffic_stats h
		WHERE h.appPkg != '' AND h.appPkg != 'System DNS' AND h.hourEpoch = :hourEpoch
		GROUP BY h.appPkg
		ORDER BY SUM(h.blockedCount) DESC, SUM(h.blockedCount + h.allowedCount) DESC
		LIMIT :limit
		"""
	)
	suspend fun getTopAppsBreakdownForHour(hourEpoch: Long, fromTs: Long, toTs: Long, limit: Int = 60): List<AppTrafficRow>

	@Query(
		"""
		SELECT
			d.appPkg AS appPkg,
			SUM(d.blockedCount + d.allowedCount) AS totalHits,
			SUM(d.blockedCount) AS blockedHits,
			(SELECT COUNT(DISTINCT CASE WHEN r.host != '' THEN r.host ELSE r.target END) FROM traffic_raw r WHERE r.appPkg = d.appPkg AND r.ts >= :fromTs AND r.ts < :toTs) AS uniqueDomains
		FROM daily_traffic_stats d
		WHERE d.appPkg != '' AND d.appPkg != 'System DNS' AND d.dayEpoch = :dayEpoch
		GROUP BY d.appPkg
		ORDER BY SUM(d.blockedCount) DESC, SUM(d.blockedCount + d.allowedCount) DESC
		LIMIT :limit
		"""
	)
	suspend fun getTopAppsBreakdownForDay(dayEpoch: Long, fromTs: Long, toTs: Long, limit: Int = 60): List<AppTrafficRow>

	@Query(
		"""
		SELECT
			CASE WHEN host != '' THEN host ELSE target END AS host,
			COUNT(*) AS totalHits,
			SUM(CASE WHEN isBlocked = 1 THEN 1 ELSE 0 END) AS blockedHits,
			SUM(CASE WHEN isBlocked = 0 THEN 1 ELSE 0 END) AS allowedHits,
			MAX(appPkg) AS lastApp,
			MAX(matchedRule) AS lastRule
		FROM traffic_raw
		WHERE ts >= :fromTs AND ts < :toTs
		AND (:appPkg = '' OR appPkg = :appPkg)
		AND (
			:statusFilter = -1
			OR (:statusFilter = 1 AND isBlocked = 1)
			OR (:statusFilter = 0 AND isBlocked = 0)
		)
		GROUP BY CASE WHEN host != '' THEN host ELSE target END
		ORDER BY
			CASE
				WHEN :statusFilter = 1 THEN SUM(CASE WHEN isBlocked = 1 THEN 1 ELSE 0 END)
				WHEN :statusFilter = 0 THEN SUM(CASE WHEN isBlocked = 0 THEN 1 ELSE 0 END)
				ELSE COUNT(*)
			END DESC
		LIMIT :limit
		"""
	)
	suspend fun getTopDomainsInRange(
		appPkg: String = "",
		fromTs: Long,
		toTs: Long,
		statusFilter: Int = 1,
		limit: Int = 35,
	): List<DomainStatRow>

	@Query(
		"""
		SELECT
			matchedRule AS ruleSource,
			COUNT(*) AS blockedHits,
			COUNT(DISTINCT target) AS uniqueTargets
		FROM traffic_raw
		WHERE isBlocked = 1
		AND matchedRule != ''
		AND ts >= :fromTs AND ts < :toTs
		AND (:appPkg = '' OR appPkg = :appPkg)
		GROUP BY matchedRule
		ORDER BY COUNT(*) DESC
		LIMIT :limit
		"""
	)
	suspend fun getTopRuleSourcesInRange(
		appPkg: String = "",
		fromTs: Long,
		toTs: Long,
		limit: Int = 100,
	): List<RuleSourceStatRow>

	@Query("DELETE FROM traffic_agg")
	suspend fun clearAgg()

	@Query("DELETE FROM traffic_raw")
	suspend fun clearRaw()

	@Query("DELETE FROM traffic_totals")
	suspend fun clearTotals()

	@Query("DELETE FROM hourly_traffic_stats")
	suspend fun clearHourly()

	@Query("DELETE FROM app_hourly_traffic_stats")
	suspend fun clearAppHourly()

	@Query("DELETE FROM daily_traffic_stats")
	suspend fun clearDaily()

	@Query("DELETE FROM app_traffic_stats")
	suspend fun clearAppStats()

	@Transaction
	suspend fun clearAllTraffic() {
		clearAgg()
		clearRaw()
		clearTotals()
		clearHourly()
		clearAppHourly()
		clearDaily()
		clearAppStats()
	}

	@Query("SELECT * FROM app_traffic_stats WHERE appPkg = :pkg LIMIT 1")
	suspend fun getAppStat(pkg: String): AppTrafficStatEntity?

	@Query("DELETE FROM app_traffic_stats WHERE appPkg = :pkg")
	suspend fun deleteAppStat(pkg: String)

	@Query("DELETE FROM app_hourly_traffic_stats WHERE appPkg = :pkg")
	suspend fun deleteAppHourlyByApp(pkg: String)

	@Query("DELETE FROM daily_traffic_stats WHERE appPkg = :pkg")
	suspend fun deleteDailyByApp(pkg: String)

	@Query("UPDATE traffic_agg SET lastApp = '' WHERE lastApp = :pkg AND hitCount > :appTotalHits")
	suspend fun detachSharedAggApp(pkg: String, appTotalHits: Long)

	@Query("DELETE FROM traffic_agg WHERE lastApp = :pkg")
	suspend fun deleteAggByApp(pkg: String)

	@Query("DELETE FROM traffic_raw WHERE appPkg = :pkg")
	suspend fun deleteRawByApp(pkg: String)

	@Transaction
	suspend fun deleteAllByApp(pkg: String) {
		val st = getAppStat(pkg)
		if (st != null) {
			val allowed = (st.totalHits - st.blockedHits).coerceAtLeast(0L)
			addGlobalTotals(-st.totalHits, -st.blockedHits, -allowed, 0L)
			detachSharedAggApp(pkg, st.totalHits)
			deleteAppStat(pkg)
		}
		deleteAppHourlyByApp(pkg)
		deleteDailyByApp(pkg)
		deleteRawByApp(pkg)
		deleteAggByApp(pkg)
	}
}

@Dao
interface TrackerParamDao {
	@Query(
		"""
		INSERT INTO tracker_param_stats (paramName, removedCount, lastHost, lastSeen)
		VALUES (:paramName, :delta, :lastHost, :lastSeen)
		ON CONFLICT(paramName) DO UPDATE SET
			removedCount = removedCount + :delta,
			lastHost = :lastHost,
			lastSeen = MAX(lastSeen, :lastSeen)
		"""
	)
	suspend fun upsertParamStat(paramName: String, delta: Long, lastHost: String, lastSeen: Long)

	@Transaction
	suspend fun upsertBatch(items: Collection<ParamBatchItem>) {
		for (item in items)
			upsertParamStat(item.paramName, item.delta, item.lastHost, item.lastSeen)
	}

	@Query("SELECT COALESCE(SUM(removedCount), 0) FROM tracker_param_stats")
	fun observeTotalRemoved(): Flow<Long>

	@Query("SELECT * FROM tracker_param_stats ORDER BY removedCount DESC LIMIT 100")
	fun observeTopParams(): Flow<List<TrackerParamStat>>

	@Query("DELETE FROM tracker_param_stats")
	suspend fun clearAll()
}

@Dao
interface RuleDao {
	@Query(
		"""
		SELECT * FROM custom_rules
		WHERE (:q = '' OR pattern LIKE '%' || :q || '%' ESCAPE '\' OR note LIKE '%' || :q || '%' ESCAPE '\')
		ORDER BY createdAt DESC
		"""
	)
	fun pageAllRules(q: String): PagingSource<Int, CustomRule>

	@Query(
		"""
		SELECT * FROM custom_rules
		WHERE isAllow = :isAllow
		AND (:isRoutesOnly = 0 OR isRoute = 1)
		AND (:q = '' OR pattern LIKE '%' || :q || '%' ESCAPE '\' OR note LIKE '%' || :q || '%' ESCAPE '\')
		ORDER BY createdAt DESC
		"""
	)
	fun pageRules(isAllow: Boolean, isRoutesOnly: Int, q: String): PagingSource<Int, CustomRule>

	@Query(
		"""
		SELECT * FROM custom_rules
		WHERE isRoute = 1
		AND (:q = '' OR pattern LIKE '%' || :q || '%' ESCAPE '\' OR note LIKE '%' || :q || '%' ESCAPE '\')
		ORDER BY createdAt DESC
		"""
	)
	fun pageRouteRules(q: String): PagingSource<Int, CustomRule>

	@Query("SELECT * FROM custom_rules WHERE isEnabled = 1")
	fun observeEnabled(): Flow<List<CustomRule>>

	@Query("SELECT * FROM custom_rules WHERE isEnabled = 1")
	suspend fun getEnabled(): List<CustomRule>

	@Query("SELECT * FROM custom_rules ORDER BY createdAt DESC")
	suspend fun getAll(): List<CustomRule>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsert(rule: CustomRule): Long

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertAll(rules: List<CustomRule>)

	@Query("UPDATE custom_rules SET isEnabled = :isEnabled WHERE id = :id")
	suspend fun setEnabled(id: Long, isEnabled: Boolean)

	@Query("DELETE FROM custom_rules WHERE id = :id")
	suspend fun deleteById(id: Long)

	@Query("DELETE FROM custom_rules WHERE pattern = :pattern AND isAllow = :isAllow AND appPackages = :appPackages")
	suspend fun deleteByPatternAndApps(pattern: String, isAllow: Boolean, appPackages: String = "")

	@Query("DELETE FROM custom_rules")
	suspend fun clearAll()
}

@Dao
interface BlocklistDao {
	@Query("SELECT * FROM blocklist_sources ORDER BY isHighlight DESC, title ASC")
	fun observeAll(): Flow<List<BlocklistSource>>

	@Query("SELECT * FROM blocklist_sources")
	suspend fun getAll(): List<BlocklistSource>

	@Query("SELECT * FROM blocklist_sources WHERE isEnabled = 1")
	suspend fun getEnabled(): List<BlocklistSource>

	@Insert(onConflict = OnConflictStrategy.IGNORE)
	suspend fun insertIgnore(items: List<BlocklistSource>)

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsert(item: BlocklistSource)

	@Query("UPDATE blocklist_sources SET isEnabled = :isEnabled WHERE id = :id")
	suspend fun setEnabled(id: String, isEnabled: Boolean)

	@Query(
		"""
		UPDATE blocklist_sources
		SET ruleCount = :ruleCount, routeRuleCount = :routeCount, lastUpdated = :ts, lastError = :err
		WHERE id = :id
		"""
	)
	suspend fun updateStats(id: String, ruleCount: Int, routeCount: Int, ts: Long, err: String)

	@Query(
		"""
		UPDATE blocklist_sources
		SET ruleCount = :ruleCount,
			routeRuleCount = :routeCount,
			lastUpdated = :ts,
			lastError = :err,
			remoteEtag = :remoteEtag,
			remoteLastModified = :remoteLastModified,
			hasUpdateAvailable = :hasUpdateAvailable
		WHERE id = :id
		"""
	)
	suspend fun updateSyncResult(
		id: String,
		ruleCount: Int,
		routeCount: Int,
		ts: Long,
		err: String,
		remoteEtag: String,
		remoteLastModified: String,
		hasUpdateAvailable: Boolean,
	)

	@Query("UPDATE blocklist_sources SET hasUpdateAvailable = :hasUpdateAvailable WHERE id = :id")
	suspend fun setUpdateAvailable(id: String, hasUpdateAvailable: Boolean)

	@Query("UPDATE blocklist_sources SET remoteEtag = :etag, remoteLastModified = :lastModified, hasUpdateAvailable = :hasUpdateAvailable WHERE id = :id")
	suspend fun updateRemoteVersion(id: String, etag: String, lastModified: String, hasUpdateAvailable: Boolean)

	@Query("DELETE FROM blocklist_sources WHERE id = :id")
	suspend fun deleteById(id: String)

	@Query("DELETE FROM blocklist_sources WHERE id IN (:ids)")
	suspend fun deleteByIds(ids: List<String>)
}
