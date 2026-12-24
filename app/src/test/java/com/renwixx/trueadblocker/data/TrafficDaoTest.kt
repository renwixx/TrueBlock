package com.renwixx.trueadblocker.data

import android.app.Application
import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class TrafficDaoTest {
	private lateinit var ctx: Context
	private lateinit var db: AppDatabase

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
		db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
			.allowMainThreadQueries()
			.build()
	}

	@After
	fun tearDown() {
		db.close()
	}

	@Test
	fun flushSamples_validBatch_updatesGlobalTotals() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val baseTs = 1_700_000_000_000L

		// When
		dao.flushSamples(
			aggItems = listOf(createAggBatch("ads.example.com", isBlocked = true, delta = 5L, ts = baseTs)),
			hourlyItems = listOf(HourlyBatchItem(baseTs / 3_600_000L, blockedDelta = 5L, allowedDelta = 4L)),
			appItems = listOf(AppBatchItem("com.app.one", totalDelta = 5L, blockedDelta = 5L, lastSeen = baseTs)),
			rawItems = emptyList(),
			totalReqDelta = 9L,
			totalBlockedDelta = 5L,
			totalAllowedDelta = 4L,
			totalCnameDelta = 2L,
		)
		val actualTotals = dao.observeTotalsEntity().first()!!

		// Then
		assertEquals(9L, actualTotals.totalRequests)
		assertEquals(5L, actualTotals.totalBlocked)
		assertEquals(4L, actualTotals.totalAllowed)
		assertEquals(2L, actualTotals.totalCname)
	}

	@Test
	fun upsertAgg_systemDnsConflict_preservesExistingAppPackage() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val baseTs = 1_700_000_000_000L
		dao.upsertAgg("ads.example.com", true, false, 5L, 5L, 0L, 0L, baseTs, baseTs + 1000L, "com.app.one", "List", "ads.example.com", "", "")

		// When
		dao.upsertAgg("ads.example.com", true, false, 1L, 1L, 0L, 0L, baseTs, baseTs + 5000L, "System DNS", "EasyList", "ads.example.com", "", "")
		val actualEntry = dao.queryPageRecent(q = "ads.example.com", blockFilter = -1, routeMode = -1, limit = 10, offset = 0).first()

		// Then
		assertEquals(6L, actualEntry.hitCount)
		assertEquals("com.app.one", actualEntry.lastApp)
	}

	@Test
	fun queryPageTop_multipleEntries_ordersByHitCountDescending() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val baseTs = 1_700_000_000_000L
		dao.upsertAgg("low.test", false, false, 1L, 0L, 1L, 0L, baseTs, baseTs + 3000L, "com.a", "", "low.test", "", "")
		dao.upsertAgg("high.test", true, false, 10L, 10L, 0L, 0L, baseTs, baseTs + 1000L, "com.a", "L", "high.test", "", "")
		dao.upsertAgg("mid.test", false, false, 4L, 0L, 4L, 0L, baseTs, baseTs + 2000L, "com.a", "", "mid.test", "", "")

		// When
		val actualTargets = dao.queryPageTop(q = "", blockFilter = -1, routeMode = -1, limit = 10, offset = 0).map { it.target }

		// Then
		assertEquals(listOf("high.test", "mid.test", "low.test"), actualTargets)
	}

	@Test
	fun queryPageRecent_imageAndCustomExtAndEscapedSearchFilters_returnsMatchingRowsOnly() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val baseTs = 1_700_000_000_000L
		dao.upsertAgg("cdn.site.com/pic/hero.webp", false, true, 3L, 0L, 3L, 0L, baseTs, baseTs + 2000L, "com.app.two", "", "cdn.site.com", "image", "webp")
		dao.upsertAgg("dl.site.com/app_v1.apk", false, true, 1L, 0L, 1L, 0L, baseTs, baseTs + 3000L, "com.app.two", "", "dl.site.com", "file", "apk")
		dao.upsertAgg("dl.site.com/appXv1.txt", false, true, 1L, 0L, 1L, 0L, baseTs, baseTs + 4000L, "com.app.two", "", "dl.site.com", "default", "")

		// When
		val actualImages = dao.queryPageRecent(q = "", blockFilter = -1, routeMode = 1, typeFilter = "image", limit = 20, offset = 0).map { it.target }
		val actualApks = dao.queryPageRecent(q = "", blockFilter = -1, routeMode = 1, typeFilter = "file", customExt = "apk", limit = 20, offset = 0).map { it.target }
		val actualEscaped = dao.queryPageRecent(q = escapeSqlLike("app_v1"), blockFilter = -1, routeMode = -1, limit = 20, offset = 0).map { it.target }

		// Then
		assertEquals(listOf("cdn.site.com/pic/hero.webp"), actualImages)
		assertEquals(listOf("dl.site.com/app_v1.apk"), actualApks)
		assertEquals(listOf("dl.site.com/app_v1.apk"), actualEscaped)
	}

	@Test
	fun queryPageRecent_blockFilterValues_filtersBlockedAllowedAndModifiedSeparately() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val ts = 1_700_000_000_000L
		dao.upsertAgg("ok.example.com/", false, true, 1L, 0L, 1L, 0L, ts, ts, "com.chrome", "", "ok.example.com", "default", "", isModified = false)
		dao.upsertAgg("mod.example.com/page", false, true, 1L, 0L, 1L, 0L, ts, ts + 1L, "com.chrome", "HTML/CSS", "mod.example.com", "default", "", isModified = true)
		dao.upsertAgg("ads.example.com/ad.js", true, true, 1L, 1L, 0L, 0L, ts, ts + 2L, "com.chrome", "Blocklist", "ads.example.com", "default", "", isModified = false)

		// When
		val actualBlocked = dao.queryPageRecent(q = "", blockFilter = 1, routeMode = 1, limit = 20, offset = 0).map { it.target }
		val actualAllowed = dao.queryPageRecent(q = "", blockFilter = 0, routeMode = 1, limit = 20, offset = 0).map { it.target }
		val actualModified = dao.queryPageRecent(q = "", blockFilter = 2, routeMode = 1, limit = 20, offset = 0).map { it.target }

		// Then
		assertEquals(listOf("ads.example.com/ad.js"), actualBlocked)
		assertEquals(listOf("mod.example.com/page", "ok.example.com/"), actualAllowed)
		assertEquals(listOf("mod.example.com/page"), actualModified)
	}

	@Test
	fun queryPageHttpsDomains_topSortByApp_groupsRoutesByHostDescending() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val ts = 1_700_000_000_000L
		dao.upsertAgg("cdn.site.com/a.webp", false, true, 3L, 0L, 3L, 0L, ts, ts + 1000L, "com.app.two", "", "cdn.site.com", "image", "webp")
		dao.upsertAgg("dl.site.com/app.apk", false, true, 1L, 0L, 1L, 0L, ts, ts + 2000L, "com.app.two", "", "dl.site.com", "file", "apk")

		// When
		val actualHosts = dao.queryPageHttpsDomains(
			q = "",
			blockFilter = -1,
			appPkg = "com.app.two",
			typeFilter = "",
			customExt = "",
			isTopSort = 1,
			limit = 20,
			offset = 0,
		).map { it.host }

		// Then
		assertEquals(listOf("cdn.site.com", "dl.site.com"), actualHosts)
	}

	@Test
	fun queryPageRaw_pinnedMaxId_excludesRowsInsertedAfterSnapshot() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val ts = 1_700_000_000_000L
		dao.insertRawBatch(
			listOf(
				RawLog(target = "r1.test", host = "r1.test", proto = "DNS", isBlocked = true, appPkg = "com.app.a", matchedRule = "H", ts = ts - 3000L),
				RawLog(target = "r2.test/route", host = "r2.test", proto = "HTTPS", isBlocked = false, appPkg = "com.app.a", matchedRule = "", ts = ts - 2000L),
			)
		)
		val snapshotMaxId = dao.getMaxRawId()
		dao.insertRawBatch(
			listOf(
				RawLog(target = "r3.new.test", host = "r3.new.test", proto = "DNS", isBlocked = true, appPkg = "com.app.a", matchedRule = "H", ts = ts),
			)
		)

		// When
		val actualPinnedAll = dao.queryPageRaw(q = "", blockFilter = -1, isRoutesOnly = 0, maxId = snapshotMaxId, limit = 10, offset = 0).map { it.target }
		val actualPinnedRoutes = dao.queryPageRaw(q = "", blockFilter = -1, isRoutesOnly = 1, maxId = snapshotMaxId, limit = 10, offset = 0).map { it.target }
		val actualPinnedBlocked = dao.queryPageRaw(q = "", blockFilter = 1, isRoutesOnly = 0, maxId = snapshotMaxId, limit = 10, offset = 0).map { it.target }

		// Then
		assertEquals(listOf("r2.test/route", "r1.test"), actualPinnedAll)
		assertEquals(listOf("r2.test/route"), actualPinnedRoutes)
		assertEquals(listOf("r1.test"), actualPinnedBlocked)
	}

	@Test
	fun deleteAllByApp_sharedAggEntry_detachesAppDeletesDailyStatsAndSubtractsTotals() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val baseTs = 1_700_000_000_000L
		val day = baseTs / 86_400_000L
		dao.flushSamples(
			aggItems = listOf(createAggBatch("ads.example.com", isBlocked = true, delta = 6L, ts = baseTs)),
			hourlyItems = emptyList(),
			appItems = listOf(
				AppBatchItem("com.app.one", totalDelta = 5L, blockedDelta = 5L, lastSeen = baseTs),
				AppBatchItem("com.app.two", totalDelta = 4L, blockedDelta = 0L, lastSeen = baseTs),
			),
			rawItems = emptyList(),
			totalReqDelta = 9L,
			totalBlockedDelta = 5L,
			totalAllowedDelta = 4L,
			totalCnameDelta = 0L,
			dailyItems = listOf(
				DailyBatchItem(day, "com.app.one", blockedDelta = 5L, allowedDelta = 0L),
				DailyBatchItem(day, "com.app.two", blockedDelta = 0L, allowedDelta = 4L),
			),
		)

		// When
		dao.deleteAllByApp("com.app.one")

		// Then
		assertNull(dao.getAppStat("com.app.one"))
		assertTrue(dao.getDailyActivity(day, "com.app.one").isEmpty())
		assertEquals(1, dao.getDailyActivity(day, "com.app.two").size)
		val actualDetached = dao.queryPageRecent(q = "ads.example.com", blockFilter = -1, routeMode = -1, limit = 10, offset = 0).first()
		assertEquals("", actualDetached.lastApp)
		val actualTotals = dao.observeTotalsEntity().first()!!
		assertEquals(4L, actualTotals.totalRequests)
		assertEquals(0L, actualTotals.totalBlocked)
	}

	@Test
	fun trimAndClearAllTraffic_existingRows_removesOldestAndResetsTables() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val ts = 1_700_000_000_000L
		dao.upsertAgg("a.test", true, false, 1L, 1L, 0L, 0L, ts, ts + 1000L, "com.a", "", "a.test", "", "")
		dao.upsertAgg("b.test", true, false, 1L, 1L, 0L, 0L, ts, ts + 2000L, "com.a", "", "b.test", "", "")
		dao.upsertAgg("c.test", true, false, 1L, 1L, 0L, 0L, ts, ts + 3000L, "com.a", "", "c.test", "", "")
		dao.insertRawBatch(listOf(RawLog(target = "a.test", host = "a.test", proto = "DNS", isBlocked = true, appPkg = "com.a", matchedRule = "", ts = ts)))
		dao.addGlobalTotals(3L, 3L, 0L, 0L)

		// When
		dao.trimOldestAgg(1)
		val actualCountAfterTrim = dao.countAgg()
		dao.trimRaw(0)
		val actualRawAfterTrim = dao.queryPageRaw(q = "", blockFilter = -1, maxId = Long.MAX_VALUE, limit = 10, offset = 0)
		dao.clearAllTraffic()

		// Then
		assertEquals(2, actualCountAfterTrim)
		assertTrue(actualRawAfterTrim.isEmpty())
		assertEquals(0, dao.countAgg())
		assertNull(dao.observeTotalsEntity().first())
	}

	@Test
	fun analyticsPeriodQueries_hourlyAppDomainAndRuleSources_returnFilteredBreakdowns() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val now = 1_700_000_000_000L
		val curHour = now / 3_600_000L
		val since24h = now - 24L * 3_600_000L
		dao.upsertHourlyBucket(curHour, blockedDelta = 110L, allowedDelta = 40L)
		dao.upsertAppHourlyBucket("com.zhiliaoapp.musically", curHour, blockedDelta = 100L, allowedDelta = 10L)
		dao.upsertAppHourlyBucket("org.telegram.messenger", curHour, blockedDelta = 10L, allowedDelta = 30L)
		dao.upsertAppStat("com.zhiliaoapp.musically", totalDelta = 110L, blockedDelta = 100L, lastSeen = now)
		dao.upsertAppStat("org.telegram.messenger", totalDelta = 40L, blockedDelta = 10L, lastSeen = now)
		dao.upsertAgg("log.tiktokv.com", true, false, 100L, 100L, 0L, 0L, now, now, "com.zhiliaoapp.musically", "HaGeZi Multi PRO • ||log.tiktokv.com^", "log.tiktokv.com", "", "")
		dao.upsertAgg("api.telegram.org", false, false, 30L, 0L, 30L, 0L, now, now, "org.telegram.messenger", "", "api.telegram.org", "", "")

		// When
		val actualPeriodTotals = dao.getPeriodTotals(since24h)
		val actualTiktokTotals = dao.getPeriodTotalsForApp("com.zhiliaoapp.musically", since24h)
		val actualTopApps = dao.getTopAppsBreakdownSince(since24h, 10)
		val actualBlockedDomains = dao.getTopDomainsBreakdown(appPkg = "com.zhiliaoapp.musically", sinceTs = since24h, statusFilter = 1, limit = 10)
		val actualRuleSources = dao.getTopRuleSourcesRaw(appPkg = "", sinceTs = since24h, limit = 10)

		// Then
		assertEquals(110L, actualPeriodTotals.blockedCount)
		assertEquals(40L, actualPeriodTotals.allowedCount)
		assertEquals(100L, actualTiktokTotals.blockedCount)
		assertEquals(10L, actualTiktokTotals.allowedCount)
		assertEquals(listOf("com.zhiliaoapp.musically", "org.telegram.messenger"), actualTopApps.map { it.appPkg })
		assertEquals(listOf("log.tiktokv.com"), actualBlockedDomains.map { it.host })
		assertEquals(100L, actualRuleSources.single().blockedHits)
	}

	@Test
	fun dailyTrafficStatsQueries_7dAnd30dWindows_aggregateExpectedBuckets() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val today = 20_000L
		val nowMs = today * 86_400_000L
		dao.upsertDailyBucket(today - 10L, "com.noisy.app", blockedDelta = 500L, allowedDelta = 50L)
		dao.upsertDailyBucket(today, "com.noisy.app", blockedDelta = 200L, allowedDelta = 20L)
		dao.upsertDailyBucket(today, "com.clean.app", blockedDelta = 5L, allowedDelta = 95L)

		// When
		val actualTotals7d = dao.getDailyPeriodTotals(today - 6L, "")
		val actualTotals30d = dao.getDailyPeriodTotals(today - 29L, "")
		val actualDailySeries = dao.getDailyActivity(today - 29L, "com.noisy.app")
		val actualTopApps30d = dao.getTopAppsBreakdownDailySince(today - 29L, nowMs - 30L * 86_400_000L, 10)

		// Then
		assertEquals(205L, actualTotals7d.blockedCount)
		assertEquals(115L, actualTotals7d.allowedCount)
		assertEquals(705L, actualTotals30d.blockedCount)
		assertEquals(165L, actualTotals30d.allowedCount)
		assertEquals(2, actualDailySeries.size)
		assertEquals("com.noisy.app", actualTopApps30d.first().appPkg)
		assertEquals(700L, actualTopApps30d.first().blockedHits)
	}

	@Test
	fun timeSliceQueries_specificHourWindow_isolatesSendersAppsDomainsAndSources() = runBlocking {
		// Given
		val dao = db.trafficDao()
		val hourA = 500_000L
		val hourB = 500_001L
		val fromA = hourA * 3_600_000L
		val toA = (hourA + 1L) * 3_600_000L
		val fromB = hourB * 3_600_000L
		dao.upsertHourlyBucket(hourA, blockedDelta = 15L, allowedDelta = 5L)
		dao.upsertHourlyBucket(hourB, blockedDelta = 40L, allowedDelta = 10L)
		dao.upsertAppHourlyBucket("com.app.one", hourA, blockedDelta = 12L, allowedDelta = 3L)
		dao.upsertAppHourlyBucket("com.app.two", hourA, blockedDelta = 3L, allowedDelta = 2L)
		dao.upsertAppHourlyBucket("com.app.two", hourB, blockedDelta = 40L, allowedDelta = 10L)
		dao.insertRawBatch(
			listOf(
				RawLog(target = "shared.ad.test", host = "shared.ad.test", proto = "DNS", isBlocked = true, appPkg = "com.app.one", matchedRule = "HaGeZi • ||shared.ad.test^", ts = fromA + 1_000L),
				RawLog(target = "shared.ad.test", host = "shared.ad.test", proto = "DNS", isBlocked = true, appPkg = "com.app.two", matchedRule = "HaGeZi • ||shared.ad.test^", ts = fromA + 2_000L),
				RawLog(target = "other.hour.test", host = "other.hour.test", proto = "DNS", isBlocked = true, appPkg = "com.app.two", matchedRule = "OISD • ||other.hour.test^", ts = fromB + 1_000L),
			)
		)

		// When
		val actualSenders = dao.getAppsForTarget("shared.ad.test")
		val actualTotalsA = dao.getHourTotals(hourA)
		val actualAppsA = dao.getTopAppsBreakdownForHour(hourA, fromA, toA, 10)
		val actualDomainsA = dao.getTopDomainsInRange(appPkg = "", fromTs = fromA, toTs = toA, statusFilter = 1, limit = 10)
		val actualSourcesA = dao.getTopRuleSourcesInRange(appPkg = "", fromTs = fromA, toTs = toA, limit = 10)

		// Then
		assertEquals(listOf("com.app.two", "com.app.one"), actualSenders)
		assertEquals(15L, actualTotalsA.blockedCount)
		assertEquals(5L, actualTotalsA.allowedCount)
		assertEquals("com.app.one", actualAppsA.first().appPkg)
		assertEquals(12L, actualAppsA.first().blockedHits)
		assertEquals("shared.ad.test", actualDomainsA.single().host)
		assertEquals(2L, actualSourcesA.single().blockedHits)
	}

	@Test
	fun ruleDao_crudAndPagingQueries_filterAndMutateRulesCorrectly() = runBlocking {
		// Given
		val dao = db.ruleDao()
		val id1 = dao.upsert(CustomRule(pattern = "ads.test", matchMode = MODE_EXACT, isAllow = false, isRoute = false, note = "block_note"))
		dao.upsert(CustomRule(pattern = "site.test/ad*", matchMode = MODE_WILDCARD, isAllow = false, isRoute = true))
		dao.upsert(CustomRule(pattern = "safe.test", matchMode = MODE_EXACT, isAllow = true, isRoute = false))

		// When
		dao.setEnabled(id1, false)
		val actualEnabledCount = dao.getEnabled().size
		val actualRoutePage = loadPagingData(dao.pageRouteRules(""))
		val actualAllowPage = loadPagingData(dao.pageRules(isAllow = true, isRoutesOnly = 0, q = ""))
		val actualEscapedNotePage = loadPagingData(dao.pageAllRules("block\\_note"))
		dao.deleteByPatternAndApps("safe.test", isAllow = true)
		val actualAfterPatternDelete = dao.getAll().size
		dao.deleteById(id1)
		val actualAfterIdDelete = dao.getAll().size
		dao.clearAll()

		// Then
		assertEquals(2, actualEnabledCount)
		assertEquals(1, actualRoutePage.size)
		assertEquals(1, actualAllowPage.size)
		assertEquals(1, actualEscapedNotePage.size)
		assertEquals(2, actualAfterPatternDelete)
		assertEquals(1, actualAfterIdDelete)
		assertTrue(dao.getAll().isEmpty())
	}

	@Test
	fun blocklistDao_insertIgnoreUpdateAndDelete_preservesExistingAndUpdatesStats() = runBlocking {
		// Given
		val dao = db.blocklistDao()
		val source = BlocklistSource("id1", "List 1", "https://example.com/1.txt", "Ads", "desc", isHighlight = true, isEnabled = true)

		// When
		dao.insertIgnore(listOf(source))
		dao.insertIgnore(listOf(source.copy(title = "ShouldBeIgnored")))
		val actualTitle = dao.getAll().single().title
		dao.updateStats("id1", 100, 20, 12345L, "")
		val actualRuleCount = dao.getEnabled().single().ruleCount
		dao.setEnabled("id1", false)
		val actualEnabledAfterDisable = dao.getEnabled()
		dao.deleteByIds(listOf("id1"))

		// Then
		assertEquals("List 1", actualTitle)
		assertEquals(100, actualRuleCount)
		assertTrue(actualEnabledAfterDisable.isEmpty())
		assertTrue(dao.getAll().isEmpty())
	}

	@Test
	fun trackerParamDao_upsertBatchAndClear_accumulatesCountsAndUpdatesLastHost() = runBlocking {
		// Given
		val dao = db.trackerParamDao()

		// When
		dao.upsertBatch(
			listOf(
				ParamBatchItem("utm_source", 3L, "a.com", 1000L),
				ParamBatchItem("fbclid", 2L, "b.com", 2000L),
			)
		)
		dao.upsertBatch(listOf(ParamBatchItem("utm_source", 4L, "c.com", 3000L)))
		val actualTotal = dao.observeTotalRemoved().first()
		val actualTop = dao.observeTopParams().first().first()
		dao.clearAll()

		// Then
		assertEquals(9L, actualTotal)
		assertEquals("utm_source", actualTop.paramName)
		assertEquals(7L, actualTop.removedCount)
		assertEquals("c.com", actualTop.lastHost)
		assertEquals(0L, dao.observeTotalRemoved().first())
	}

	@Test
	fun buildAggPageQuery_routeModeOnly_omitsInactivePredicatesAndUsesCompositeIndex() {
		// Given
		val query = TrafficQueryBuilder.buildAggPageQuery(
			q = "",
			blockFilter = -1,
			routeMode = 1,
			appPkg = "",
			typeFilter = "",
			customExt = "",
			hostFilter = "",
			isTopSort = false,
			limit = 50,
			offset = 0,
		)

		// When
		val actualPlan = ArrayList<String>()
		db.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN ${query.sql}", arrayOf(1, 50, 0)).use { cursor ->
			while (cursor.moveToNext())
				actualPlan.add(cursor.getString(cursor.columnCount - 1))
		}

		// Then
		assertFalse(query.sql.contains("lastApp"))
		assertFalse(query.sql.contains("LIKE"))
		assertTrue(query.sql.contains("WHERE isRoute = ? ORDER BY lastSeen DESC"))
		assertTrue(actualPlan.any { it.contains("index_traffic_agg_isRoute_lastSeen") })
	}

	private fun createAggBatch(
		target: String,
		isBlocked: Boolean,
		delta: Long,
		ts: Long,
	): AggBatchItem {
		return AggBatchItem(
			target = target,
			isBlocked = isBlocked,
			isRoute = false,
			delta = delta,
			blockedDelta = if (isBlocked) delta else 0L,
			allowedDelta = if (isBlocked) 0L else delta,
			cnameDelta = 0L,
			firstSeen = ts,
			lastSeen = ts,
			lastApp = "com.app.one",
			lastRule = "TestList",
			host = target,
		)
	}

	private suspend fun <V : Any> loadPagingData(source: PagingSource<Int, V>): List<V> {
		val res = source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 100, placeholdersEnabled = false))
		return (res as PagingSource.LoadResult.Page).data
	}
}
