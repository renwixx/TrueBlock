package com.renwixx.trueadblocker.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class TrafficPipelineTest {
	private lateinit var ctx: Context
	private lateinit var db: AppDatabase
	private lateinit var prefs: AppPrefs
	private val pipelines = mutableListOf<TrafficPipeline>()

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
		ctx.getSharedPreferences("true_adblocker_prefs", Context.MODE_PRIVATE).edit().clear().commit()
		db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
			.allowMainThreadQueries()
			.build()
		prefs = AppPrefs(ctx)
		prefs.update {
			it.copy(
				logFlushIntervalMs = 50,
				bypassedApps = setOf("com.bypassed"),
				isRawLoggingEnabled = true,
			)
		}
	}

	@After
	fun tearDown() {
		pipelines.forEach { stopPipelineScope(it) }
		pipelines.clear()
		db.close()
	}

	@Test
	fun push_bypassedAndNormalSamples_dropsBypassedAndAggregatesNormalAndCnameHits() = runBlocking {
		// Given
		val pipeline = createPipeline()
		val baseTs = 1_700_000_000_000L

		// When
		pipeline.push(TrafficSample("bypass.com", "bypass.com", "DNS", isBlocked = false, isRoute = false, appPkg = "com.bypassed", matchedRule = "", ts = baseTs))
		pipeline.push(TrafficSample("ads.com", "ads.com", "DNS", isBlocked = true, isRoute = false, appPkg = "com.browser", matchedRule = "EasyList", ts = baseTs))
		pipeline.push(TrafficSample("ads.com", "ads.com", "CNAME", isBlocked = true, isRoute = false, appPkg = "com.browser", matchedRule = "CNAME (t.io)", ts = baseTs + 1000L))
		awaitCondition { (db.trafficDao().observeTotalsEntity().first()?.totalRequests ?: 0L) >= 2L }

		// Then
		val actualRows = db.trafficDao().queryPageRecent(q = "", blockFilter = -1, routeMode = -1, limit = 20, offset = 0)
		assertNull(actualRows.firstOrNull { it.target == "bypass.com" })
		val actualAds = actualRows.firstOrNull { it.target == "ads.com" }
		assertNotNull(actualAds)
		assertEquals(2L, actualAds!!.hitCount)
		assertEquals(2L, actualAds.blockedHits)
		assertEquals(1L, actualAds.cnameHits)
		val actualAppHourly = db.trafficDao().getHourlyActivityForApp("com.browser", baseTs - 3_600_000L)
		assertEquals(2L, actualAppHourly.single().blockedCount)
	}

	@Test
	fun pushRemovedParams_mixedCaseNames_persistsNormalizedParamCounts() = runBlocking {
		// Given
		val pipeline = createPipeline()

		// When
		pipeline.pushRemovedParams("shop.com", listOf("UTM_SOURCE", "fbclid"))
		awaitCondition { db.trackerParamDao().observeTotalRemoved().first() >= 2L }

		// Then
		assertEquals(2L, db.trackerParamDao().observeTotalRemoved().first())
	}

	@Test
	fun clearAll_persistedTraffic_wipesTotalsAggAndAppHourlyTables() = runBlocking {
		// Given
		val pipeline = createPipeline()
		val baseTs = 1_700_000_000_000L
		pipeline.push(TrafficSample("ads.com", "ads.com", "DNS", isBlocked = true, isRoute = false, appPkg = "com.browser", matchedRule = "EasyList", ts = baseTs))
		awaitCondition { (db.trafficDao().observeTotalsEntity().first()?.totalRequests ?: 0L) >= 1L }

		// When
		pipeline.clearAll()

		// Then
		assertNull(db.trafficDao().observeTotalsEntity().first())
		assertEquals(0, db.trafficDao().countAgg())
		assertTrue(db.trafficDao().getHourlyActivityForApp("com.browser", 0L).isEmpty())
	}

	private fun createPipeline(): TrafficPipeline =
		TrafficPipeline(db.trafficDao(), db.trackerParamDao(), prefs).also { pipelines.add(it) }

	private fun stopPipelineScope(pipeline: TrafficPipeline) {
		val field = TrafficPipeline::class.java.getDeclaredField("_scope")
		field.isAccessible = true
		(field.get(pipeline) as CoroutineScope).cancel()
	}

	private suspend fun awaitCondition(timeoutMs: Long = 3000L, predicate: suspend () -> Boolean) {
		val deadline = System.currentTimeMillis() + timeoutMs
		while (System.currentTimeMillis() < deadline) {
			if (predicate())
				return
			delay(40L)
		}
	}
}
