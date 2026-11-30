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
}
