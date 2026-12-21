package com.renwixx.trueadblocker.engine

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.renwixx.trueadblocker.data.AppDatabase
import com.renwixx.trueadblocker.data.AppPrefs
import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.MODE_EXACT
import com.renwixx.trueadblocker.data.MODE_WILDCARD
import com.renwixx.trueadblocker.data.RawLog
import com.renwixx.trueadblocker.data.TrafficPipeline
import com.renwixx.trueadblocker.data.TrafficSample
import com.renwixx.trueadblocker.net.HtmlModificationStore
import com.renwixx.trueadblocker.ui.rootDomainForCosmetic
import com.renwixx.trueadblocker.ui.stripMetaCspForPreview
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class CosmeticInspectorAndModifiedTrafficTest {
	private lateinit var ctx: Context
	private lateinit var db: AppDatabase

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
		ctx.getSharedPreferences("true_adblocker_prefs", Context.MODE_PRIVATE).edit().clear().commit()
		db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
			.allowMainThreadQueries()
			.build()
		HtmlModificationStore.clear()
	}

	@After
	fun tearDown() {
		db.close()
		HtmlModificationStore.clear()
	}

	@Test
	fun cosmeticPlanRespectsDomainDisableGenericDisableAndSelectorExceptions() = runBlocking {
		val engine = RuleEngine(ctx, db)
		val listContent = """
			##.ad-global
			###promo-box
			example.com##.site-banner
			example.com###paywall-overlay
		""".trimIndent()
		engine.importLocalListFile("cosmetic_test", "Cosmetic Test", listContent)

		// Default: all active
		val basePlan = engine.cosmeticPlanForHost("sub.example.com", 100, "")
		assertFalse(basePlan.isDisabledForHost)
		assertEquals(listOf(".site-banner", "#paywall-overlay"), basePlan.activeDomainSelectors)
		assertEquals(listOf(".ad-global", "#promo-box"), basePlan.activeGenericSelectors)
		assertTrue(basePlan.compiledCss.contains(".site-banner"))
		assertTrue(basePlan.compiledCss.contains(".ad-global"))

		// Disable cosmetic filtering completely on example.com (applies to sub.example.com)
		val disabledPlan = engine.cosmeticPlanForHost(
			rawHost = "sub.example.com",
			maxGeneric = 100,
			customCss = ".x{display:none}",
			disabledDomains = setOf("example.com"),
		)
		assertTrue(disabledPlan.isDisabledForHost)
		assertEquals("", disabledPlan.compiledCss)

		// Disable generic selectors only on example.com
		val noGenPlan = engine.cosmeticPlanForHost(
			rawHost = "sub.example.com",
			maxGeneric = 100,
			customCss = "",
			genericDisabledDomains = setOf("example.com"),
		)
		assertTrue(noGenPlan.isGenericDisabledForHost)
		assertTrue(noGenPlan.activeGenericSelectors.isEmpty())
		assertEquals(listOf(".site-banner", "#paywall-overlay"), noGenPlan.activeDomainSelectors)

		// Disable one selector on example.com and one globally, plus add a custom selector
		val finePlan = engine.cosmeticPlanForHost(
			rawHost = "sub.example.com",
			maxGeneric = 100,
			customCss = "",
			userSelectorExceptions = mapOf(
				"example.com" to setOf("#paywall-overlay"),
				"*" to setOf(".ad-global"),
			),
			userDomainSelectors = mapOf(
				"example.com" to setOf(".my-annoying-bar"),
			),
		)
		assertEquals(listOf(".site-banner"), finePlan.activeDomainSelectors)
		assertEquals(listOf(".my-annoying-bar"), finePlan.activeCustomDomainSelectors)
		assertEquals(listOf("#promo-box"), finePlan.activeGenericSelectors)
		assertTrue(finePlan.compiledCss.contains(".my-annoying-bar"))
		assertFalse(finePlan.compiledCss.contains("#paywall-overlay"))
		assertFalse(finePlan.compiledCss.contains(".ad-global"))
	}

	@Test
	fun htmlModificationStoreMatchesCandidateSelectorsAndResolvesByTargetOrHost() {
		val html = """
			<html><head><title>Test</title></head>
			<body>
				<div id="ad-hero" class="banner-top">Ad</div>
				<div data-ad-slot="12345">Sponsored</div>
				<main>Real content</main>
			</body></html>
		""".trimIndent()

		HtmlModificationStore.record(
			target = "news.example.com/article",
			host = "news.example.com",
			url = "https://news.example.com/article",
			originalHtml = html,
			domainSelectors = listOf(".site-popup"),
			genericSelectors = listOf("#ad-hero", ".banner-top", "[data-ad-slot=\"12345\"]", ".non-existent-class"),
			removedParams = listOf("utm_source"),
			isCustomCssApplied = false,
		)

		val rec = HtmlModificationStore.findForTargetOrHost("news.example.com/article", "news.example.com")
		assertNotNull(rec)
		assertEquals(listOf("#ad-hero", ".banner-top", "[data-ad-slot=\"12345\"]"), rec!!.matchedGenericSelectors)
		assertEquals(listOf("utm_source"), rec.removedParams)

		val byHost = HtmlModificationStore.findForTargetOrHost("news.example.com/other", "news.example.com")
		assertNotNull(byHost)
		assertEquals("news.example.com/article", byHost!!.target)
	}

	@Test
	fun appPrefsPersistsAndBacksUpCosmeticOverrides() = runBlocking {
		val prefs = AppPrefs(ctx)
		prefs.update {
			it.copy(
				cosmeticDisabledDomains = setOf("broken.example.com"),
				cosmeticGenericDisabledDomains = setOf("news.example.com"),
				cosmeticSelectorExceptions = mapOf(
					"news.example.com" to setOf("#main-modal"),
					"*" to setOf(".cookie-wall"),
				),
				customDomainCosmeticSelectors = mapOf(
					"news.example.com" to setOf(".floating-video"),
				),
			)
		}

		val reloaded = AppPrefs(ctx).state.value
		assertEquals(setOf("broken.example.com"), reloaded.cosmeticDisabledDomains)
		assertEquals(setOf("news.example.com"), reloaded.cosmeticGenericDisabledDomains)
		assertEquals(setOf("#main-modal"), reloaded.cosmeticSelectorExceptions["news.example.com"])
		assertEquals(setOf(".cookie-wall"), reloaded.cosmeticSelectorExceptions["*"])
		assertEquals(setOf(".floating-video"), reloaded.customDomainCosmeticSelectors["news.example.com"])

		val backupJson = prefs.exportJson(db)
		prefs.update {
			it.copy(
				cosmeticDisabledDomains = emptySet(),
				cosmeticGenericDisabledDomains = emptySet(),
				cosmeticSelectorExceptions = emptyMap(),
				customDomainCosmeticSelectors = emptyMap(),
			)
		}
		prefs.importJson(backupJson, db)
		val restored = prefs.state.value
		assertEquals(setOf("broken.example.com"), restored.cosmeticDisabledDomains)
		assertEquals(setOf("#main-modal"), restored.cosmeticSelectorExceptions["news.example.com"])
		assertEquals(setOf(".floating-video"), restored.customDomainCosmeticSelectors["news.example.com"])
	}

	@Test
	fun databaseStoresIsModifiedAndSupportsModifiedOnlyFilter() = runBlocking {
		val prefs = AppPrefs(ctx)
		val pipeline = TrafficPipeline(db.trafficDao(), db.trackerParamDao(), prefs)
		val now = System.currentTimeMillis()
		val samples = listOf(
			TrafficSample("ok.example.com/", "ok.example.com", "HTTPS", isBlocked = false, isRoute = true, appPkg = "com.chrome", matchedRule = "", ts = now, isModified = false),
			TrafficSample("mod.example.com/page", "mod.example.com", "HTTPS", isBlocked = false, isRoute = true, appPkg = "com.chrome", matchedRule = "HTML/CSS: 3 site", ts = now + 1, isModified = true),
			TrafficSample("ads.example.com/ad.js", "ads.example.com", "HTTPS", isBlocked = true, isRoute = true, appPkg = "com.chrome", matchedRule = "Blocklist", ts = now + 2, isModified = false),
		)

		// Flush directly via dao to stay deterministic in unit test
		for (s in samples) {
			db.trafficDao().upsertAgg(
				target = s.target,
				isBlocked = s.isBlocked,
				isRoute = s.isRoute,
				delta = 1L,
				blockedDelta = if (s.isBlocked) 1L else 0L,
				allowedDelta = if (s.isBlocked) 0L else 1L,
				cnameDelta = 0L,
				firstSeen = s.ts,
				lastSeen = s.ts,
				lastApp = s.appPkg,
				lastRule = s.matchedRule,
				host = s.host,
				contentType = "default",
				fileExt = "",
				isModified = s.isModified,
			)
		}
		assertNotNull(pipeline)

		val modifiedPage = db.trafficDao().pageRecent(q = "", blockFilter = 2, routeMode = 1)
			.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false))
		val rows = (modifiedPage as PagingSource.LoadResult.Page).data
		assertEquals(1, rows.size)
		assertEquals("mod.example.com/page", rows[0].target)
		assertTrue(rows[0].isModified)
		assertFalse(rows[0].isBlocked)
	}

	@Test
	fun privacySanitizerCapturesOriginalValuesAndRespectsPerSiteParamExceptions() = runBlocking {
		val url = "/search?q=cats&si=abc%20123&utm_source=promo&fbclid="
		val full = PrivacySanitizer.sanitizePathAndQuery(
			pathAndQuery = url,
			userRulesText = "utm_*, fbclid, si",
		)
		assertEquals("/search?q=cats", full.cleanedPathAndQuery)
		assertEquals(
			listOf(
				StrippedParamDetail("si", "abc 123"),
				StrippedParamDetail("utm_source", "promo"),
				StrippedParamDetail("fbclid", ""),
			),
			full.removedDetails,
		)

		val withEx = PrivacySanitizer.sanitizePathAndQuery(
			pathAndQuery = url,
			userRulesText = "utm_*, fbclid, si",
			excludedParams = setOf("si"),
		)
		assertEquals("/search?q=cats&si=abc%20123", withEx.cleanedPathAndQuery)
		assertEquals(listOf("utm_source", "fbclid"), withEx.removedParams)

		val prefs = AppPrefs(ctx)
		prefs.update {
			it.copy(
				trackParamDisabledDomains = setOf("shop.example.com"),
				trackParamExceptions = mapOf(
					"video.example.com" to setOf("si"),
					"*" to setOf("ref"),
				),
			)
		}
		val reloaded = AppPrefs(ctx).state.value
		assertTrue(reloaded.isTrackParamDisabledForHost("m.shop.example.com"))
		assertFalse(reloaded.isTrackParamDisabledForHost("video.example.com"))
		assertEquals(setOf("si", "ref"), reloaded.excludedTrackParamsForHost("cdn.video.example.com"))
		assertEquals(setOf("ref"), reloaded.excludedTrackParamsForHost("other.org"))

		val json = prefs.exportJson(db)
		prefs.update { it.copy(trackParamDisabledDomains = emptySet(), trackParamExceptions = emptyMap()) }
		prefs.importJson(json, db)
		assertTrue(prefs.state.value.isTrackParamDisabledForHost("shop.example.com"))
		assertEquals(setOf("si", "ref"), prefs.state.value.excludedTrackParamsForHost("video.example.com"))
	}

	@Test
	fun customRuleLastWriteWinsAcrossExactAndWildcardConflicts() = runBlocking {
		val engine = RuleEngine(ctx, db)
		val baseTs = 1_700_000_000_000L

		// 1. Old broad allow wildcard, then newer exact block -> Block must win
		db.ruleDao().upsert(
			CustomRule(pattern = "*.example.com", matchMode = MODE_WILDCARD, isAllow = true, isRoute = false, createdAt = baseTs)
		)
		db.ruleDao().upsert(
			CustomRule(pattern = "ads.example.com", matchMode = MODE_EXACT, isAllow = false, isRoute = false, createdAt = baseTs + 1000L)
		)
		engine.reloadCustomRulesOnly()

		assertTrue(engine.matchDns("ads.example.com").isBlocked)
		assertFalse(engine.matchDns("ok.example.com").isBlocked)
		assertTrue(engine.matchUrl("https://ads.example.com/a.js", "ads.example.com", "/a.js", false).isBlocked)
		assertTrue(engine.matchCustomOnly("ads.example.com", false)?.isBlocked == true)

		// 2. Even newer exact allow overrides the block
		db.ruleDao().upsert(
			CustomRule(pattern = "ads.example.com", matchMode = MODE_EXACT, isAllow = true, isRoute = false, createdAt = baseTs + 2000L)
		)
		engine.reloadCustomRulesOnly()
		assertFalse(engine.matchDns("ads.example.com").isBlocked)

		// 3. Even newer exact block overrides the allow
		db.ruleDao().deleteByPattern("ads.example.com", isAllow = true)
		db.ruleDao().upsert(
			CustomRule(pattern = "ads.example.com", matchMode = MODE_EXACT, isAllow = false, isRoute = false, createdAt = baseTs + 3000L)
		)
		engine.reloadCustomRulesOnly()
		assertTrue(engine.matchDns("ads.example.com").isBlocked)
	}

	@Test
	fun stripMetaCspForPreviewRemovesOnlyCspMetaTag() {
		val html = """
			<html><head>
			<meta charset="utf-8">
			<meta http-equiv="Content-Security-Policy" content="default-src 'self'; style-src 'nonce-abc'">
			<title>Page</title>
			</head><body><div class="ad">Banner</div></body></html>
		""".trimIndent()
		val cleaned = stripMetaCspForPreview(html)
		assertFalse(cleaned.contains("Content-Security-Policy"))
		assertTrue(cleaned.contains("""<meta charset="utf-8">"""))
		assertTrue(cleaned.contains("""<div class="ad">Banner</div>"""))
	}

	@Test
	fun rootDomainForCosmeticNormalizesSubdomainsAndMultiLevelTlds() {
		assertEquals("example.com", rootDomainForCosmetic("www.example.com"))
		assertEquals("example.com", rootDomainForCosmetic("m.news.example.com"))
		assertEquals("example.com", rootDomainForCosmetic("example.com"))
		assertEquals("bbc.co.uk", rootDomainForCosmetic("www.news.bbc.co.uk"))
		assertEquals("pravda.com.ua", rootDomainForCosmetic("m.pravda.com.ua"))
		assertEquals("192.168.1.1", rootDomainForCosmetic("192.168.1.1"))
	}

	@Test
	fun analyticsGlobalBreakdownQueriesFilterByPeriodAppStatusAndRuleSources() = runBlocking {
		val now = System.currentTimeMillis()
		val curHour = now / 3_600_000L
		val dao = db.trafficDao()

		dao.upsertHourlyBucket(curHour, blockedDelta = 110L, allowedDelta = 40L)
		dao.upsertAppHourlyBucket("com.zhiliaoapp.musically", curHour, blockedDelta = 100L, allowedDelta = 10L)
		dao.upsertAppHourlyBucket("org.telegram.messenger", curHour, blockedDelta = 10L, allowedDelta = 30L)
		dao.upsertAppStat("com.zhiliaoapp.musically", totalDelta = 110L, blockedDelta = 100L, lastSeen = now)
		dao.upsertAppStat("org.telegram.messenger", totalDelta = 40L, blockedDelta = 10L, lastSeen = now)

		dao.upsertAgg(
			target = "log.tiktokv.com",
			isBlocked = true,
			isRoute = false,
			delta = 100L,
			blockedDelta = 100L,
			allowedDelta = 0L,
			cnameDelta = 0L,
			firstSeen = now,
			lastSeen = now,
			lastApp = "com.zhiliaoapp.musically",
			lastRule = "HaGeZi Multi PRO • ||log.tiktokv.com^",
			host = "log.tiktokv.com",
			contentType = "",
			fileExt = "",
		)
		dao.upsertAgg(
			target = "api.telegram.org",
			isBlocked = false,
			isRoute = false,
			delta = 30L,
			blockedDelta = 0L,
			allowedDelta = 30L,
			cnameDelta = 0L,
			firstSeen = now,
			lastSeen = now,
			lastApp = "org.telegram.messenger",
			lastRule = "",
			host = "api.telegram.org",
			contentType = "",
			fileExt = "",
		)

		val since24h = now - 24L * 3_600_000L
		val periodTotals = dao.getPeriodTotals(since24h)
		assertEquals(110L, periodTotals.blockedCount)
		assertEquals(40L, periodTotals.allowedCount)

		val tiktokTotals = dao.getPeriodTotalsForApp("com.zhiliaoapp.musically", since24h)
		assertEquals(100L, tiktokTotals.blockedCount)
		assertEquals(10L, tiktokTotals.allowedCount)

		val topApps24h = dao.getTopAppsBreakdownSince(since24h, 10)
		assertEquals(2, topApps24h.size)
		assertEquals("com.zhiliaoapp.musically", topApps24h[0].appPkg)
		assertEquals(100L, topApps24h[0].blockedHits)

		val blockedDomains = dao.getTopDomainsBreakdown(appPkg = "com.zhiliaoapp.musically", sinceTs = since24h, statusFilter = 1, limit = 10)
		assertEquals(1, blockedDomains.size)
		assertEquals("log.tiktokv.com", blockedDomains[0].host)

		val ruleSources = dao.getTopRuleSourcesRaw(appPkg = "", sinceTs = since24h, limit = 10)
		assertEquals(1, ruleSources.size)
		assertEquals(100L, ruleSources[0].blockedHits)
	}

	@Test
	fun dailyTrafficStatsWorkCorrectly() = runBlocking {
		val now = System.currentTimeMillis()
		val today = now / 86_400_000L
		val dao = db.trafficDao()

		dao.upsertDailyBucket(today - 10L, "com.noisy.app", blockedDelta = 500L, allowedDelta = 50L)
		dao.upsertDailyBucket(today, "com.noisy.app", blockedDelta = 200L, allowedDelta = 20L)
		dao.upsertDailyBucket(today, "com.clean.app", blockedDelta = 5L, allowedDelta = 95L)

		val totals7d = dao.getDailyPeriodTotals(today - 6L, "")
		assertEquals(205L, totals7d.blockedCount)
		assertEquals(115L, totals7d.allowedCount)

		val totals30d = dao.getDailyPeriodTotals(today - 29L, "")
		assertEquals(705L, totals30d.blockedCount)
		assertEquals(165L, totals30d.allowedCount)

		val dailySeries = dao.getDailyActivity(today - 29L, "com.noisy.app")
		assertEquals(2, dailySeries.size)

		val topApps30d = dao.getTopAppsBreakdownDailySince(today - 29L, now - 30L * 86_400_000L, 10)
		assertEquals("com.noisy.app", topApps30d[0].appPkg)
		assertEquals(700L, topApps30d[0].blockedHits)
	}

	@Test
	fun perAppCustomRulesBlockOnlySelectedAppsAndSurviveBackupRoundTrip() = runBlocking {
		val engine = RuleEngine(ctx, db)
		val baseTs = 1_750_000_000_000L

		// Block yandex.com only for com.pinned.app and com.other.app
		val encoded = CustomRule.encodeAppPackages(setOf("com.other.app", "com.pinned.app"))
		assertEquals("com.other.app,com.pinned.app", encoded)

		db.ruleDao().upsert(
			CustomRule(
				pattern = "yandex.com",
				matchMode = MODE_EXACT,
				isAllow = false,
				isRoute = false,
				appPackages = encoded,
				createdAt = baseTs,
			)
		)
		db.ruleDao().upsert(
			CustomRule(
				pattern = "*.ads-net.test",
				matchMode = MODE_WILDCARD,
				isAllow = false,
				isRoute = false,
				appPackages = encoded,
				createdAt = baseTs + 10L,
			)
		)
		engine.reloadCustomRulesOnly()

		assertTrue(engine.hasPerAppCustomRules())
		// Blocked for targeted apps (exact DNS, wildcard subdomain, URL, customOnly)
		assertTrue(engine.matchDns("yandex.com", "com.pinned.app").isBlocked)
		assertFalse(engine.matchDns("sub.yandex.com", "com.pinned.app").isBlocked)
		assertTrue(engine.matchDns("cdn.ads-net.test", "com.other.app").isBlocked)
		assertTrue(engine.matchUrl("https://yandex.com/ads/1", "yandex.com", "/ads/1", false, appPkg = "com.pinned.app").isBlocked)
		assertTrue(engine.matchCustomOnly("yandex.com", false, "com.pinned.app")?.isBlocked == true)

		// Allowed for all other apps and untagged queries
		assertFalse(engine.matchDns("yandex.com", "com.android.chrome").isBlocked)
		assertFalse(engine.matchDns("cdn.ads-net.test", "com.android.chrome").isBlocked)
		assertFalse(engine.matchDns("yandex.com", "").isBlocked)
		assertFalse(engine.matchUrl("https://yandex.com/search?q=1", "yandex.com", "/search?q=1", false, appPkg = "com.android.chrome").isBlocked)
		assertEquals(null, engine.matchCustomOnly("yandex.com", false, "com.android.chrome"))

		// Per-app allow rule overrides global block for that app only
		db.ruleDao().upsert(
			CustomRule(
				pattern = "global-blocked.test",
				matchMode = MODE_EXACT,
				isAllow = false,
				isRoute = false,
				appPackages = "",
				createdAt = baseTs + 100L,
			)
		)
		db.ruleDao().upsert(
			CustomRule(
				pattern = "global-blocked.test",
				matchMode = MODE_EXACT,
				isAllow = true,
				isRoute = false,
				appPackages = "com.vip.app",
				createdAt = baseTs + 200L,
			)
		)
		engine.reloadCustomRulesOnly()
		assertFalse(engine.matchDns("global-blocked.test", "com.vip.app").isBlocked)
		assertTrue(engine.matchDns("global-blocked.test", "com.android.chrome").isBlocked)

		// Backup JSON round-trip preserves appPackages
		val prefs = AppPrefs(ctx)
		val json = prefs.exportJson(db)
		for (r in db.ruleDao().getAll())
			db.ruleDao().deleteById(r.id)
		engine.reloadCustomRulesOnly()
		assertFalse(engine.hasPerAppCustomRules())

		prefs.importJson(json, db)
		engine.reloadCustomRulesOnly()
		assertTrue(engine.hasPerAppCustomRules())
		assertTrue(engine.matchDns("yandex.com", "com.pinned.app").isBlocked)
		assertFalse(engine.matchDns("yandex.com", "com.android.chrome").isBlocked)
		assertFalse(engine.matchDns("global-blocked.test", "com.vip.app").isBlocked)
	}

	@Test
	fun trafficDaoTimeSliceAndTargetAppsQueriesReturnExactBuckets() = runBlocking {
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

		val senders = dao.getAppsForTarget("shared.ad.test")
		assertEquals(listOf("com.app.two", "com.app.one"), senders)

		val totalsA = dao.getHourTotals(hourA)
		assertEquals(15L, totalsA.blockedCount)
		assertEquals(5L, totalsA.allowedCount)

		val appsA = dao.getTopAppsBreakdownForHour(hourA, fromA, toA, 10)
		assertEquals(2, appsA.size)
		assertEquals("com.app.one", appsA[0].appPkg)
		assertEquals(12L, appsA[0].blockedHits)

		val domainsA = dao.getTopDomainsInRange(appPkg = "", fromTs = fromA, toTs = toA, statusFilter = 1, limit = 10)
		assertEquals(1, domainsA.size)
		assertEquals("shared.ad.test", domainsA[0].host)
		assertEquals(2L, domainsA[0].blockedHits)

		val sourcesA = dao.getTopRuleSourcesInRange(appPkg = "", fromTs = fromA, toTs = toA, limit = 10)
		assertEquals(1, sourcesA.size)
		assertEquals(2L, sourcesA[0].blockedHits)
	}

	@Test
	fun snapshotPagingQueriesFilterBlockedAllowedAndPinRawMaxId() = runBlocking {
		val dao = db.trafficDao()
		val now = System.currentTimeMillis()

		dao.upsertAgg("blocked.one.test", true, false, 3L, 3L, 0L, 0L, now - 3000L, now - 3000L, "com.app.a", "HaGeZi", "blocked.one.test", "", "")
		dao.upsertAgg("allowed.one.test", false, false, 2L, 0L, 2L, 0L, now - 2000L, now - 2000L, "com.app.a", "", "allowed.one.test", "", "")
		dao.upsertAgg("blocked.route.test/ad", true, true, 1L, 1L, 0L, 0L, now - 1000L, now - 1000L, "com.app.a", "EasyList", "blocked.route.test", "", "")

		val blockedDomains = dao.queryPageRecent(q = "", blockFilter = 1, routeMode = 0, limit = 20, offset = 0)
		assertEquals(listOf("blocked.one.test"), blockedDomains.map { it.target })

		val allowedDomains = dao.queryPageRecent(q = "", blockFilter = 0, routeMode = 0, limit = 20, offset = 0)
		assertEquals(listOf("allowed.one.test"), allowedDomains.map { it.target })

		val blockedRoutes = dao.queryPageRecent(q = "", blockFilter = 1, routeMode = 1, limit = 20, offset = 0)
		assertEquals(listOf("blocked.route.test/ad"), blockedRoutes.map { it.target })

		// Snapshot maxId prevents newly inserted raw rows from shifting existing pages
		dao.insertRawBatch(
			listOf(
				RawLog(target = "r1.test", host = "r1.test", proto = "DNS", isBlocked = true, appPkg = "com.app.a", matchedRule = "H", ts = now - 3000L),
				RawLog(target = "r2.test", host = "r2.test", proto = "DNS", isBlocked = false, appPkg = "com.app.a", matchedRule = "", ts = now - 2000L),
			)
		)
		val snapMaxId = dao.getMaxRawId()
		dao.insertRawBatch(
			listOf(
				RawLog(target = "r3.new.test", host = "r3.new.test", proto = "DNS", isBlocked = true, appPkg = "com.app.a", matchedRule = "H", ts = now),
			)
		)

		val pinnedRaw = dao.queryPageRaw(q = "", blockFilter = -1, isRoutesOnly = 0, maxId = snapMaxId, limit = 10, offset = 0)
		assertEquals(listOf("r2.test", "r1.test"), pinnedRaw.map { it.target })

		val pinnedRawBlocked = dao.queryPageRaw(q = "", blockFilter = 1, isRoutesOnly = 0, maxId = snapMaxId, limit = 10, offset = 0)
		assertEquals(listOf("r1.test"), pinnedRawBlocked.map { it.target })
	}

	@Test
	fun htmlModificationStorePreservesLargeHtmlOverEmptyParamRecordsAndPartialFragments() {
		HtmlModificationStore.clear()
		// Large SSR HTML (> 300 KB) must not be truncated before <body>
		val largeHead = "<style>" + "a".repeat(300_000) + "</style>"
		val fullHtml = "<!doctype html><html><head>$largeHead</head><body><shreddit-ad-post>Ad</shreddit-ad-post></body></html>"

		HtmlModificationStore.record(
			target = "www.reddit.com/r/OpenAI/comments/123/?tl=ru",
			host = "www.reddit.com",
			url = "https://www.reddit.com/r/OpenAI/comments/123/?tl=ru",
			originalHtml = fullHtml,
			domainSelectors = listOf("shreddit-ad-post"),
			genericSelectors = emptyList(),
			removedParams = emptyList(),
			isCustomCssApplied = false,
			ts = 1000L,
		)

		// Flood 60 empty-HTML API records with stripped tracking params — must NOT evict HTML snapshot
		for (i in 1..60) {
			HtmlModificationStore.record(
				target = "www.reddit.com/svc/shreddit/events/$i",
				host = "www.reddit.com",
				url = "https://www.reddit.com/svc/shreddit/events/$i",
				originalHtml = "",
				domainSelectors = emptyList(),
				genericSelectors = emptyList(),
				removedParams = listOf("utm_source"),
				isCustomCssApplied = false,
				ts = 2000L + i,
			)
		}

		// Record a newer partial HTML fragment (no <body>/<html>) on the same host
		HtmlModificationStore.record(
			target = "www.reddit.com/svc/shreddit/partial",
			host = "www.reddit.com",
			url = "https://www.reddit.com/svc/shreddit/partial",
			originalHtml = "<div class='partial'>snippet</div>",
			domainSelectors = emptyList(),
			genericSelectors = emptyList(),
			removedParams = emptyList(),
			isCustomCssApplied = false,
			ts = 5000L,
		)

		// Exact lookup still has the full >300 KB body intact
		val exact = HtmlModificationStore.findForTargetOrHost("www.reddit.com/r/OpenAI/comments/123/?tl=ru", "www.reddit.com")
		assertNotNull(exact)
		assertTrue(exact!!.originalHtml.contains("<shreddit-ad-post>"))

		// Host fallback prefers the full HTML document over empty records and partial fragments
		val hostFallback = HtmlModificationStore.findForTargetOrHost("www.reddit.com/r/OpenAI/other", "www.reddit.com")
		assertNotNull(hostFallback)
		assertTrue(hostFallback!!.originalHtml.contains("<shreddit-ad-post>"))

		// Exact lookup on a stripped-param API request preserves its removedParams AND attaches host full HTML
		val apiRec = HtmlModificationStore.findForTargetOrHost("www.reddit.com/svc/shreddit/events/5", "www.reddit.com")
		assertNotNull(apiRec)
		assertEquals(listOf("utm_source"), apiRec!!.removedParams)
		assertTrue(apiRec.originalHtml.contains("<shreddit-ad-post>"))
	}

	@Test
	fun inspectorApplyModeJsUnlocksDocumentScrollInAllModes() {
		for (mode in 0..3) {
			val js = com.renwixx.trueadblocker.ui.buildApplyModeJs(
				mode = mode,
				activeSelectors = listOf(".ad-modal"),
				customCss = "",
				focusedSelector = null,
				pickerSelector = "",
				isPickerHidePreview = false,
			)
			assertTrue(js.contains("tb-scroll-unlock"))
			assertTrue(js.contains("overflow-y:auto!important"))
			assertTrue(js.contains("touch-action:pan-x pan-y!important"))
		}
	}

	@Test
	fun cosmeticPlanIsolatesDomainAndCustomSelectorsAndFiltersMalformedOnes() = runBlocking {
		val engine = RuleEngine(ctx, db)
		val listContent = """
			reddit.com##shreddit-comments-page-ad
			reddit.com##.promotedlink:not([style^="height: 1px;"])
			reddit.com##[data-faceplate-tracking-context*="\"promoted\":true"]
			reddit.com##div:remove-attr(hidden)
		""".trimIndent()
		engine.importLocalListFile("reddit_cosmetic_test", "Reddit Cosmetic", listContent)

		val plan = engine.cosmeticPlanForHost(
			rawHost = "www.reddit.com",
			maxGeneric = 0,
			customCss = "",
			userDomainSelectors = mapOf(
				"reddit.com" to linkedSetOf(
					"button.px-\\[var\\(--rem10\\)\\]",
					"div:has(> shreddit-ad-post)",
					"/html/body/div[1]/button",
					"div[unclosed",
					"a;bad",
				),
			),
		)

		// Extended :remove-attr() rejected from blocklist; valid selectors with quoted ; and escaped quotes accepted
		assertEquals(
			listOf(
				"shreddit-comments-page-ad",
				".promotedlink:not([style^=\"height: 1px;\"])",
				"[data-faceplate-tracking-context*=\"\\\"promoted\\\":true\"]",
			),
			plan.activeDomainSelectors,
		)
		// XPath, unbalanced bracket, and unquoted semicolon rejected from custom; escaped Tailwind and :has() kept
		assertEquals(
			listOf("button.px-\\[var\\(--rem10\\)\\]", "div:has(> shreddit-ad-post)"),
			plan.activeCustomDomainSelectors,
		)
		// Every domain and custom selector is its own isolated CSS rule (not comma-merged into one fragile rule)
		assertTrue(plan.compiledCss.contains("shreddit-comments-page-ad{display:none!important}"))
		assertTrue(plan.compiledCss.contains("button.px-\\[var\\(--rem10\\)\\]{display:none!important}"))
		assertTrue(plan.compiledCss.contains("div:has(> shreddit-ad-post){display:none!important}"))
		assertEquals(plan.compiledCss, plan.domainAndCustomCss)
	}
}
