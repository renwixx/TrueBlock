package com.renwixx.trueadblocker.ui

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.renwixx.trueadblocker.data.AppDatabase
import com.renwixx.trueadblocker.data.RawLog
import com.renwixx.trueadblocker.data.TrafficDao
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
class AnalyticsAggregatorTest {
	private lateinit var db: AppDatabase
	private lateinit var dao: TrafficDao
	private lateinit var aggregator: AnalyticsAggregator

	@Before
	fun setUp() {
		val ctx: Context = ApplicationProvider.getApplicationContext()
		db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
			.allowMainThreadQueries()
			.build()
		dao = db.trafficDao()
		aggregator = AnalyticsAggregator(dao)
	}

	@After
	fun tearDown() {
		db.close()
	}

	@Test
	fun normalizeRuleSourceLabel_customRuleVariants_returnsCustomRule() {
		// Given / When
		val actualTitleCase = AnalyticsAggregator.normalizeRuleSourceLabel("Custom Rule (Blocked • Exact) • ads.example.com")
		val actualPrefix = AnalyticsAggregator.normalizeRuleSourceLabel("custom:ads.example.com")

		// Then
		assertEquals("Custom Rule", actualTitleCase)
		assertEquals("Custom Rule", actualPrefix)
	}

	@Test
	fun normalizeRuleSourceLabel_firewallBlocklistColonAndBlank_returnsNormalizedLabel() {
		// Given / When
		val actualFirewall = AnalyticsAggregator.normalizeRuleSourceLabel("Per-App Firewall • com.example.app")
		val actualBlocklist = AnalyticsAggregator.normalizeRuleSourceLabel("HaGeZi Multi PRO • ||ads.example.com^")
		val actualColonPrefix = AnalyticsAggregator.normalizeRuleSourceLabel("OISD: ads.example.com")
		val actualBlank = AnalyticsAggregator.normalizeRuleSourceLabel("   ")

		// Then
		assertEquals("Per-App Firewall", actualFirewall)
		assertEquals("HaGeZi Multi PRO", actualBlocklist)
		assertEquals("OISD", actualColonPrefix)
		assertEquals("Blocklist", actualBlank)
	}

	@Test
	fun compute_24HourPeriodWithExcludedApp_subtractsExcludedTotalsAndFiltersDomains() = runBlocking {
		// Given
		val nowMs = 1_700_006_400_000L
		val curHour = nowMs / 3_600_000L
		dao.upsertHourlyBucket(curHour, blockedDelta = 110L, allowedDelta = 40L)
		dao.upsertAppHourlyBucket("com.noisy.app", curHour, blockedDelta = 100L, allowedDelta = 10L)
		dao.upsertAppHourlyBucket("com.clean.app", curHour, blockedDelta = 10L, allowedDelta = 30L)
		insertAggLog(
			target = "ads.noisy.example",
			host = "ads.noisy.example",
			appPkg = "com.noisy.app",
			rule = "HaGeZi Multi PRO • ||ads.noisy.example^",
			blockedHits = 100L,
			allowedHits = 0L,
			ts = nowMs,
		)
		insertAggLog(
			target = "metrics.clean.example",
			host = "metrics.clean.example",
			appPkg = "com.clean.app",
			rule = "OISD • ||metrics.clean.example^",
			blockedHits = 10L,
			allowedHits = 30L,
			ts = nowMs,
		)
		val filter = AnalyticsFilterState(
			periodHours = ANALYTICS_PERIOD_24H,
			excludedApps = setOf("com.noisy.app"),
		)

		// When
		val actualSnapshot = aggregator.compute(
			filter = filter,
			globalAllTimeRequests = 999L,
			globalAllTimeBlocked = 500L,
			nowMs = nowMs,
		)

		// Then
		assertFalse(actualSnapshot.isDailyMode)
		assertNotNull(actualSnapshot.hourlyBuckets)
		assertNull(actualSnapshot.dailyBuckets)
		assertEquals(150L, actualSnapshot.summary.globalTotalRequests)
		assertEquals(110L, actualSnapshot.summary.globalTotalBlocked)
		assertEquals(110L, actualSnapshot.summary.excludedRequests)
		assertEquals(100L, actualSnapshot.summary.excludedBlocked)
		assertEquals(40L, actualSnapshot.summary.totalRequests)
		assertEquals(10L, actualSnapshot.summary.totalBlocked)
		assertEquals(30L, actualSnapshot.summary.totalAllowed)
		assertEquals(listOf("metrics.clean.example"), actualSnapshot.topDomains.map { it.host })
	}

	@Test
	fun compute_7DayPeriod_switchesToDailyModeAndAggregatesDailyBuckets() = runBlocking {
		// Given
		val nowMs = 1_700_006_400_000L
		val today = nowMs / 86_400_000L
		dao.upsertDailyBucket(today - 10L, "com.noisy.app", blockedDelta = 500L, allowedDelta = 50L)
		dao.upsertDailyBucket(today - 1L, "com.noisy.app", blockedDelta = 120L, allowedDelta = 30L)
		dao.upsertDailyBucket(today, "com.clean.app", blockedDelta = 15L, allowedDelta = 85L)
		val filter = AnalyticsFilterState(periodHours = ANALYTICS_PERIOD_7D)

		// When
		val actualSnapshot = aggregator.compute(
			filter = filter,
			globalAllTimeRequests = 0L,
			globalAllTimeBlocked = 0L,
			nowMs = nowMs,
		)

		// Then
		assertTrue(actualSnapshot.isDailyMode)
		assertNull(actualSnapshot.hourlyBuckets)
		assertNotNull(actualSnapshot.dailyBuckets)
		assertEquals(2, actualSnapshot.dailyBuckets!!.size)
		assertEquals(250L, actualSnapshot.summary.totalRequests)
		assertEquals(135L, actualSnapshot.summary.totalBlocked)
		assertEquals(115L, actualSnapshot.summary.totalAllowed)
	}

	@Test
	fun compute_selectedHourSlice_scopesTotalsDomainsAndGroupedRuleSourcesToHour() = runBlocking {
		// Given
		val nowMs = 1_700_006_400_000L
		val targetHour = nowMs / 3_600_000L
		val hourStartTs = targetHour * 3_600_000L
		dao.upsertHourlyBucket(targetHour, blockedDelta = 3L, allowedDelta = 1L)
		dao.upsertAppHourlyBucket("com.browser.app", targetHour, blockedDelta = 3L, allowedDelta = 1L)
		dao.insertRawBatch(
			listOf(
				createRawLog("ads1.example.com", "com.browser.app", true, "HaGeZi Multi PRO • ||ads1.example.com^", hourStartTs + 1000L),
				createRawLog("ads2.example.com", "com.browser.app", true, "HaGeZi Multi PRO • ||ads2.example.com^", hourStartTs + 2000L),
				createRawLog("custom.example.com", "com.browser.app", true, "Custom Rule (Blocked • Exact) • custom.example.com", hourStartTs + 3000L),
				createRawLog("ok.example.com", "com.browser.app", false, "", hourStartTs + 4000L),
				createRawLog("outside.example.com", "com.browser.app", true, "OISD • ||outside.example.com^", hourStartTs - 1000L),
			),
		)
		val filter = AnalyticsFilterState(
			periodHours = ANALYTICS_PERIOD_24H,
			selectedHourEpoch = targetHour,
		)

		// When
		val actualSnapshot = aggregator.compute(
			filter = filter,
			globalAllTimeRequests = 0L,
			globalAllTimeBlocked = 0L,
			nowMs = nowMs,
		)

		// Then
		assertEquals(4L, actualSnapshot.summary.totalRequests)
		assertEquals(3L, actualSnapshot.summary.totalBlocked)
		assertEquals(1L, actualSnapshot.summary.totalAllowed)
		assertEquals(2, actualSnapshot.topRuleSources.size)
		assertEquals("HaGeZi Multi PRO", actualSnapshot.topRuleSources[0].ruleSource)
		assertEquals(2L, actualSnapshot.topRuleSources[0].blockedHits)
		assertEquals("Custom Rule", actualSnapshot.topRuleSources[1].ruleSource)
		assertEquals(1L, actualSnapshot.topRuleSources[1].blockedHits)
		assertFalse(actualSnapshot.topDomains.any { it.host == "outside.example.com" })
	}

	@Test
	fun compute_allTimePeriodForSingleApp_readsAppStatAndIgnoresExcludedApps() = runBlocking {
		// Given
		val nowMs = 1_700_006_400_000L
		dao.upsertAppStat("com.target.app", totalDelta = 80L, blockedDelta = 25L, lastSeen = nowMs)
		val filter = AnalyticsFilterState(
			periodHours = ANALYTICS_PERIOD_ALL,
			appPkg = "com.target.app",
			excludedApps = setOf("com.target.app"),
		)

		// When
		val actualSnapshot = aggregator.compute(
			filter = filter,
			globalAllTimeRequests = 500L,
			globalAllTimeBlocked = 200L,
			nowMs = nowMs,
		)

		// Then
		assertEquals(500L, actualSnapshot.summary.globalTotalRequests)
		assertEquals(200L, actualSnapshot.summary.globalTotalBlocked)
		assertEquals(80L, actualSnapshot.summary.totalRequests)
		assertEquals(25L, actualSnapshot.summary.totalBlocked)
		assertEquals(55L, actualSnapshot.summary.totalAllowed)
		assertEquals(0L, actualSnapshot.summary.excludedRequests)
	}

	private suspend fun insertAggLog(
		target: String,
		host: String,
		appPkg: String,
		rule: String,
		blockedHits: Long,
		allowedHits: Long,
		ts: Long,
	) {
		dao.upsertAgg(
			target = target,
			isBlocked = blockedHits > 0L,
			isRoute = false,
			delta = blockedHits + allowedHits,
			blockedDelta = blockedHits,
			allowedDelta = allowedHits,
			cnameDelta = 0L,
			firstSeen = ts,
			lastSeen = ts,
			lastApp = appPkg,
			lastRule = rule,
			host = host,
			contentType = "",
			fileExt = "",
		)
	}

	private fun createRawLog(
		host: String,
		appPkg: String,
		isBlocked: Boolean,
		matchedRule: String,
		ts: Long,
	): RawLog = RawLog(
		target = host,
		host = host,
		proto = "DNS",
		isBlocked = isBlocked,
		appPkg = appPkg,
		matchedRule = matchedRule,
		ts = ts,
	)
}
