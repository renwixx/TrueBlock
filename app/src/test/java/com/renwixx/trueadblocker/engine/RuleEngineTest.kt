package com.renwixx.trueadblocker.engine

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.renwixx.trueadblocker.data.AppDatabase
import com.renwixx.trueadblocker.data.BlocklistSource
import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.MODE_EXACT
import com.renwixx.trueadblocker.data.MODE_REGEX
import com.renwixx.trueadblocker.data.MODE_WILDCARD
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class RuleEngineTest {
	private lateinit var ctx: Context
	private lateinit var db: AppDatabase
	private lateinit var cacheDir: File

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
		cacheDir = File(ctx.filesDir, "blocklists")
		cacheDir.deleteRecursively()
		db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
			.allowMainThreadQueries()
			.build()
	}

	@After
	fun tearDown() {
		db.close()
		cacheDir.deleteRecursively()
	}

	@Test
	fun ensureCatalogSeeded_legacyCacheAndRemovedListPresent_cleansLegacyAndSeedsBuiltins() = runBlocking {
		// Given
		cacheDir.mkdirs()
		val v1 = File(cacheDir, "compiled_lists_v1.bin").apply { writeText("old") }
		val v2 = File(cacheDir, "compiled_lists_v2.bin").apply { writeText("old") }
		val removedListFile = File(cacheDir, "urlhaus.txt").apply { writeText("0.0.0.0 bad.test") }
		db.blocklistDao().upsert(BlocklistSource("urlhaus", "Old", "https://example.com/u", "Sec", "", false, true))
		val engine = RuleEngine(ctx, db)

		// When
		engine.ensureCatalogSeeded()

		// Then
		assertFalse(v1.exists())
		assertFalse(v2.exists())
		assertFalse(removedListFile.exists())
		val actualSources = db.blocklistDao().getAll()
		assertTrue(actualSources.size >= BUILTIN_BLOCKLISTS.size)
		assertFalse(actualSources.any { it.id == "urlhaus" })
	}

	@Test
	fun reloadFromDiskAndDb_savedBinaryCache_preservesDnsUrlAndCosmeticMatching() = runBlocking {
		// Given
		val initialEngine = RuleEngine(ctx, db)
		initialEngine.importLocalListFile("local_test", "Local Test", createRichBlocklist())
		db.ruleDao().upsertAll(
			listOf(
				CustomRule(pattern = "override.blockedzone.test", matchMode = MODE_EXACT, isAllow = true, isRoute = false, note = "VIP"),
				CustomRule(pattern = "*.customblock.test", matchMode = MODE_WILDCARD, isAllow = false, isRoute = false),
				CustomRule(pattern = "custom.route.test/secret/*", matchMode = MODE_WILDCARD, isAllow = false, isRoute = true),
				CustomRule(pattern = "^https://regex\\.test/bad/[0-9]+$", matchMode = MODE_REGEX, isAllow = false, isRoute = true),
			)
		)
		initialEngine.reloadCustomRulesOnly()
		val binCache = File(cacheDir, "compiled_lists_v3.bin")
		assertTrue(binCache.exists() && binCache.length() > 0L)

		// When
		val reloadedEngine = RuleEngine(ctx, db)
		reloadedEngine.reloadFromDiskAndDb()

		// Then: DNS priority
		assertFalse(reloadedEngine.matchDns("override.blockedzone.test").isBlocked)
		assertTrue(reloadedEngine.matchDns("override.blockedzone.test").ruleSource.contains("Custom Rule"))
		assertTrue(reloadedEngine.matchDns("sub.customblock.test").isBlocked)
		assertFalse(reloadedEngine.matchDns("allow.blockedzone.test").isBlocked)
		assertTrue(reloadedEngine.matchDns("sub.blockedzone.test").isBlocked)
		assertTrue(reloadedEngine.matchDns("exacthost.test").isBlocked)
		assertFalse(reloadedEngine.matchDns("clean.example.org").isBlocked)

		// Then: URL route & context matching
		assertTrue(reloadedEngine.matchUrl("https://custom.route.test/secret/a", "custom.route.test", "/secret/a", false).isBlocked)
		assertTrue(reloadedEngine.matchUrl("https://regex.test/bad/42", "regex.test", "/bad/42", false).isBlocked)
		assertTrue(reloadedEngine.matchUrl("https://portal.test/ads/banner?x=1", "portal.test", "/ads/banner?x=1", false).isBlocked)
		assertFalse(reloadedEngine.matchUrl("https://portal.test/ads/banner/safe", "portal.test", "/ads/banner/safe", false).isBlocked)
		assertTrue(reloadedEngine.matchUrl("https://any.site/tracker_pixel/collect.js", "any.site", "/tracker_pixel/collect.js", false).isBlocked)
		assertTrue(reloadedEngine.matchUrl("wss://ws.tracker.test/live", "ws.tracker.test", "/live", isWebSocket = true).isBlocked)
		assertFalse(reloadedEngine.matchUrl("https://ws.tracker.test/live", "ws.tracker.test", "/live", isWebSocket = false).isBlocked)
		assertTrue(reloadedEngine.matchUrl("https://third.only.test/a.js", "third.only.test", "/a.js", false, RuleEngine.RES_SCRIPT, isThirdParty = true).isBlocked)
		assertFalse(reloadedEngine.matchUrl("https://third.only.test/a.js", "third.only.test", "/a.js", false, RuleEngine.RES_SCRIPT, isThirdParty = false).isBlocked)

		// Then: Custom-only, live evaluation, removeParams & stats
		assertNull(reloadedEngine.matchCustomOnly("exacthost.test", isRoute = false))
		assertTrue(reloadedEngine.matchCustomOnly("sub.customblock.test", isRoute = false)?.isBlocked == true)
		assertTrue(reloadedEngine.evaluateTargetLive("portal.test/ads/banner", isRoute = true).isBlocked)
		assertTrue(reloadedEngine.evaluateTargetLive("exacthost.test", isRoute = false).isBlocked)
		assertTrue(reloadedEngine.listRemoveParams().contains("custom_trk"))
		assertTrue(reloadedEngine.stats.value.totalDomainRules > 0)
		assertTrue(reloadedEngine.stats.value.totalRouteRules > 0)
	}

	@Test
	fun deleteCachedList_existingLocalSource_marksEnabledListsNotAllCached() = runBlocking {
		// Given
		val engine = RuleEngine(ctx, db)
		engine.importLocalListFile("local_test", "Local Test", createRichBlocklist())

		// When
		engine.deleteCachedList("local_test")
		val actualAllCached = engine.areAllEnabledCached()

		// Then
		assertFalse(actualAllCached)
	}

	@Test
	fun cosmeticCssForHost_exceptionsAndGenericCap_appliesDomainExclusionsAndLimit() = runBlocking {
		// Given
		val engine = RuleEngine(ctx, db)
		engine.importLocalListFile("local_test", "Local Test", createRichBlocklist())

		// When
		val actualExemptCss = engine.cosmeticCssForHost("sub.exempt.test", maxGeneric = 10, customCss = ".mine{opacity:0}")
		val actualCappedNewsCss = engine.cosmeticCssForHost("news.test", maxGeneric = 1, customCss = "")
		val actualSubNewsCss = engine.cosmeticCssForHost("sub.news.test", maxGeneric = 0, customCss = "")

		// Then
		assertFalse(actualExemptCss.contains(".global-ad"))
		assertTrue(actualExemptCss.contains(".global-popup"))
		assertTrue(actualExemptCss.contains(".mine{opacity:0}"))
		assertTrue(actualCappedNewsCss.contains(".global-ad"))
		assertFalse(actualCappedNewsCss.contains(".global-popup"))
		assertTrue(actualCappedNewsCss.contains(".news-sponsor"))
		assertFalse(actualSubNewsCss.contains(".news-sponsor"))
	}

	@Test
	fun cosmeticPlanForHost_defaultSettings_returnsAllMatchingDomainAndGenericSelectors() = runBlocking {
		// Given
		val engine = createEngineWithCosmeticList()

		// When
		val actualPlan = engine.cosmeticPlanForHost("sub.example.com", maxGeneric = 100, customCss = "")

		// Then
		assertFalse(actualPlan.isDisabledForHost)
		assertEquals(listOf(".site-banner", "#paywall-overlay"), actualPlan.activeDomainSelectors)
		assertEquals(listOf(".ad-global", "#promo-box"), actualPlan.activeGenericSelectors)
		assertTrue(actualPlan.compiledCss.contains(".site-banner"))
		assertTrue(actualPlan.compiledCss.contains(".ad-global"))
	}

	@Test
	fun cosmeticPlanForHost_parentDomainDisabled_returnsEmptyCss() = runBlocking {
		// Given
		val engine = createEngineWithCosmeticList()

		// When
		val actualPlan = engine.cosmeticPlanForHost(
			rawHost = "sub.example.com",
			maxGeneric = 100,
			customCss = ".x{display:none}",
			disabledDomains = setOf("example.com"),
		)

		// Then
		assertTrue(actualPlan.isDisabledForHost)
		assertEquals("", actualPlan.compiledCss)
	}

	@Test
	fun cosmeticPlanForHost_genericDisabledForParentDomain_keepsOnlyDomainSelectors() = runBlocking {
		// Given
		val engine = createEngineWithCosmeticList()

		// When
		val actualPlan = engine.cosmeticPlanForHost(
			rawHost = "sub.example.com",
			maxGeneric = 100,
			customCss = "",
			genericDisabledDomains = setOf("example.com"),
		)

		// Then
		assertTrue(actualPlan.isGenericDisabledForHost)
		assertTrue(actualPlan.activeGenericSelectors.isEmpty())
		assertEquals(listOf(".site-banner", "#paywall-overlay"), actualPlan.activeDomainSelectors)
	}

	@Test
	fun cosmeticPlanForHost_userExceptionsAndCustomDomainSelectors_filtersExcludedAndAddsCustom() = runBlocking {
		// Given
		val engine = createEngineWithCosmeticList()

		// When
		val actualPlan = engine.cosmeticPlanForHost(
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

		// Then
		assertEquals(listOf(".site-banner"), actualPlan.activeDomainSelectors)
		assertEquals(listOf(".my-annoying-bar"), actualPlan.activeCustomDomainSelectors)
		assertEquals(listOf("#promo-box"), actualPlan.activeGenericSelectors)
		assertTrue(actualPlan.compiledCss.contains(".my-annoying-bar"))
		assertFalse(actualPlan.compiledCss.contains("#paywall-overlay"))
		assertFalse(actualPlan.compiledCss.contains(".ad-global"))
	}

	@Test
	fun cosmeticPlanForHost_complexAndMalformedSelectors_isolatesValidRulesAndDropsInvalidOnes() = runBlocking {
		// Given
		val engine = RuleEngine(ctx, db)
		val listContent = """
			reddit.com##shreddit-comments-page-ad
			reddit.com##.promotedlink:not([style^="height: 1px;"])
			reddit.com##[data-faceplate-tracking-context*="\"promoted\":true"]
			reddit.com##div:remove-attr(hidden)
		""".trimIndent()
		engine.importLocalListFile("reddit_cosmetic_test", "Reddit Cosmetic", listContent)

		// When
		val actualPlan = engine.cosmeticPlanForHost(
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

		// Then
		assertEquals(
			listOf(
				"shreddit-comments-page-ad",
				".promotedlink:not([style^=\"height: 1px;\"])",
				"[data-faceplate-tracking-context*=\"\\\"promoted\\\":true\"]",
			),
			actualPlan.activeDomainSelectors,
		)
		assertEquals(
			listOf("button.px-\\[var\\(--rem10\\)\\]", "div:has(> shreddit-ad-post)"),
			actualPlan.activeCustomDomainSelectors,
		)
		assertTrue(actualPlan.compiledCss.contains("shreddit-comments-page-ad{display:none!important}"))
		assertTrue(actualPlan.compiledCss.contains("button.px-\\[var\\(--rem10\\)\\]{display:none!important}"))
		assertTrue(actualPlan.compiledCss.contains("div:has(> shreddit-ad-post){display:none!important}"))
		assertEquals(actualPlan.compiledCss, actualPlan.domainAndCustomCss)
	}

	@Test
	fun matchDns_conflictingExactAndWildcardCustomRules_newestRuleWins() = runBlocking {
		// Given
		val engine = RuleEngine(ctx, db)
		val baseTs = 1_700_000_000_000L
		db.ruleDao().upsert(CustomRule(pattern = "*.example.com", matchMode = MODE_WILDCARD, isAllow = true, isRoute = false, createdAt = baseTs))
		db.ruleDao().upsert(CustomRule(pattern = "ads.example.com", matchMode = MODE_EXACT, isAllow = false, isRoute = false, createdAt = baseTs + 1000L))
		engine.reloadCustomRulesOnly()

		// When: newer exact block overrides older wildcard allow
		val actualBlocked = engine.matchDns("ads.example.com").isBlocked
		val actualOtherSub = engine.matchDns("ok.example.com").isBlocked

		// When: even newer exact allow overrides the block
		db.ruleDao().upsert(CustomRule(pattern = "ads.example.com", matchMode = MODE_EXACT, isAllow = true, isRoute = false, createdAt = baseTs + 2000L))
		engine.reloadCustomRulesOnly()
		val actualAfterAllow = engine.matchDns("ads.example.com").isBlocked

		// When: removing allow and re-adding newer block restores block
		db.ruleDao().deleteByPatternAndApps("ads.example.com", isAllow = true)
		db.ruleDao().upsert(CustomRule(pattern = "ads.example.com", matchMode = MODE_EXACT, isAllow = false, isRoute = false, createdAt = baseTs + 3000L))
		engine.reloadCustomRulesOnly()
		val actualAfterReblock = engine.matchDns("ads.example.com").isBlocked

		// Then
		assertTrue(actualBlocked)
		assertFalse(actualOtherSub)
		assertFalse(actualAfterAllow)
		assertTrue(actualAfterReblock)
	}

	@Test
	fun matchDnsAndUrl_perAppBlockRule_blocksOnlySelectedApps() = runBlocking {
		// Given
		val engine = RuleEngine(ctx, db)
		val encodedApps = CustomRule.encodeAppPackages(setOf("com.other.app", "com.pinned.app"))
		db.ruleDao().upsert(CustomRule(pattern = "yandex.com", matchMode = MODE_EXACT, isAllow = false, isRoute = false, appPackages = encodedApps, createdAt = 1000L))
		db.ruleDao().upsert(CustomRule(pattern = "*.ads-net.test", matchMode = MODE_WILDCARD, isAllow = false, isRoute = false, appPackages = encodedApps, createdAt = 1010L))
		engine.reloadCustomRulesOnly()

		// When-Then
		assertTrue(engine.hasPerAppCustomRules())
		assertTrue(engine.matchDns("yandex.com", "com.pinned.app").isBlocked)
		assertFalse(engine.matchDns("sub.yandex.com", "com.pinned.app").isBlocked)
		assertTrue(engine.matchDns("cdn.ads-net.test", "com.other.app").isBlocked)
		assertTrue(engine.matchUrl("https://yandex.com/ads/1", "yandex.com", "/ads/1", false, appPkg = "com.pinned.app").isBlocked)
		assertFalse(engine.matchDns("yandex.com", "com.android.chrome").isBlocked)
		assertFalse(engine.matchDns("cdn.ads-net.test", "com.android.chrome").isBlocked)
		assertFalse(engine.matchDns("yandex.com", "").isBlocked)
		assertNull(engine.matchCustomOnly("yandex.com", false, "com.android.chrome"))
	}

	@Test
	fun matchDns_perAppAllowOverGlobalBlock_allowsOnlyTargetedApp() = runBlocking {
		// Given
		val engine = RuleEngine(ctx, db)
		db.ruleDao().upsert(CustomRule(pattern = "global-blocked.test", matchMode = MODE_EXACT, isAllow = false, isRoute = false, appPackages = "", createdAt = 1000L))
		db.ruleDao().upsert(CustomRule(pattern = "global-blocked.test", matchMode = MODE_EXACT, isAllow = true, isRoute = false, appPackages = "com.vip.app", createdAt = 2000L))
		engine.reloadCustomRulesOnly()

		// When
		val actualVipBlocked = engine.matchDns("global-blocked.test", "com.vip.app").isBlocked
		val actualOtherBlocked = engine.matchDns("global-blocked.test", "com.android.chrome").isBlocked

		// Then
		assertFalse(actualVipBlocked)
		assertTrue(actualOtherBlocked)
	}

	@Test
	fun syncBlocklist_http200Http500FileSchemeAndCancel_handlesAllOutcomes() = runBlocking {
		// Given
		val srv = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
		val srvThread = Thread {
			srv.use { s ->
				s.soTimeout = 3000
				s.accept().use { c ->
					c.getInputStream().read(ByteArray(1024))
					val body = "||synced-ad.test^\n||synced-site.test/ad/banner^\n"
					val resp = "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
					c.getOutputStream().write(resp.toByteArray(Charsets.UTF_8))
					c.getOutputStream().flush()
				}
				s.accept().use { c ->
					c.getInputStream().read(ByteArray(1024))
					c.getOutputStream().write("HTTP/1.1 500 Error\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
					c.getOutputStream().flush()
				}
			}
		}.apply { isDaemon = true; start() }

		val engine = RuleEngine(ctx, db)
		val okSrc = BlocklistSource("http_ok", "HTTP OK", "http://127.0.0.1:${srv.localPort}/list.txt", "Test", "", false, true)
		val errSrc = BlocklistSource("http_err", "HTTP ERR", "http://127.0.0.1:${srv.localPort}/fail.txt", "Test", "", false, true)
		val fileSrc = BlocklistSource("trav", "Trav", "file:///etc/hosts", "Test", "", false, true)
		db.blocklistDao().upsert(okSrc)
		db.blocklistDao().upsert(errSrc)
		db.blocklistDao().upsert(fileSrc)

		// When
		val actualOk = engine.syncBlocklist(okSrc, isReloadAfter = true)
		val actualErr = engine.syncBlocklist(errSrc, isReloadAfter = false)
		val actualFileScheme = engine.syncBlocklist(fileSrc, isReloadAfter = false)
		engine.cancelActiveSync()
		val actualCancelled = engine.syncBlocklist(okSrc, isReloadAfter = false)
		engine.resetCancelFlag()

		// Then
		assertTrue(actualOk.isSuccess)
		assertEquals(1 to 1, actualOk.getOrNull())
		assertTrue(engine.matchDns("synced-ad.test").isBlocked)
		assertTrue(actualErr.isFailure)
		assertTrue(db.blocklistDao().getAll().first { it.id == "http_err" }.lastError.contains("500"))
		assertTrue(actualFileScheme.isFailure)
		assertTrue(actualCancelled.isFailure)
		assertFalse(engine.isCancelRequested)
		srvThread.join(1500)
	}

	@Test
	fun checkBlocklistUpdates_etag304ThenChangedEtagAndResync_togglesUpdateAvailableFlag() = runBlocking {
		// Given
		val srv = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
		val srvThread = Thread {
			srv.use { s ->
				s.soTimeout = 4000
				s.accept().use { c ->
					c.getInputStream().read(ByteArray(1024))
					val body = "||v1-ad.test^\n"
					c.getOutputStream().write("HTTP/1.1 200 OK\r\nETag: \"rev-1\"\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
					c.getOutputStream().flush()
				}
				s.accept().use { c ->
					c.getInputStream().read(ByteArray(1024))
					c.getOutputStream().write("HTTP/1.1 304 Not Modified\r\nETag: \"rev-1\"\r\nConnection: close\r\n\r\n".toByteArray())
					c.getOutputStream().flush()
				}
				s.accept().use { c ->
					c.getInputStream().read(ByteArray(1024))
					c.getOutputStream().write("HTTP/1.1 200 OK\r\nETag: \"rev-2\"\r\nContent-Length: 28\r\nConnection: close\r\n\r\n".toByteArray())
					c.getOutputStream().flush()
				}
				s.accept().use { c ->
					c.getInputStream().read(ByteArray(1024))
					val body = "||v1-ad.test^\n||v2-ad.test^\n"
					c.getOutputStream().write("HTTP/1.1 200 OK\r\nETag: \"rev-2\"\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
					c.getOutputStream().flush()
				}
			}
		}.apply { isDaemon = true; start() }

		val engine = RuleEngine(ctx, db)
		val src = BlocklistSource("etag_list", "ETag List", "http://127.0.0.1:${srv.localPort}/list.txt", "Test", "", false, true)
		db.blocklistDao().upsert(src)

		// When
		assertTrue(engine.syncBlocklist(src, isReloadAfter = true).isSuccess)
		val actualEtagAfterInitial = db.blocklistDao().getAll().single().remoteEtag
		val actualCountOn304 = engine.checkBlocklistUpdates()
		val actualFlagOn304 = db.blocklistDao().getAll().single().hasUpdateAvailable
		val actualCountOnRev2 = engine.checkBlocklistUpdates()
		val actualFlagOnRev2 = db.blocklistDao().getAll().single().hasUpdateAvailable
		val latestSrc = db.blocklistDao().getAll().single()
		assertTrue(engine.syncBlocklist(latestSrc, isReloadAfter = true).isSuccess)
		val actualAfterResync = db.blocklistDao().getAll().single()

		// Then
		assertEquals("\"rev-1\"", actualEtagAfterInitial)
		assertEquals(0, actualCountOn304)
		assertFalse(actualFlagOn304)
		assertEquals(1, actualCountOnRev2)
		assertTrue(actualFlagOnRev2)
		assertEquals("\"rev-2\"", actualAfterResync.remoteEtag)
		assertFalse(actualAfterResync.hasUpdateAvailable)
		assertTrue(engine.matchDns("v2-ad.test").isBlocked)
		srvThread.join(2000)
	}

	private suspend fun createEngineWithCosmeticList(): RuleEngine {
		val engine = RuleEngine(ctx, db)
		val listContent = """
			##.ad-global
			###promo-box
			example.com##.site-banner
			example.com###paywall-overlay
		""".trimIndent()
		engine.importLocalListFile("cosmetic_test", "Cosmetic Test", listContent)
		return engine
	}

	private fun createRichBlocklist(): String {
		return """
			! Local test list
			||blockedzone.test^
			@@||allow.blockedzone.test^
			0.0.0.0 exacthost.test
			||portal.test/ads/banner^
			@@||portal.test/ads/banner/safe^
			/tracker_pixel/collect.js
			||ws.tracker.test/live^${'$'}websocket
			||third.only.test^${'$'}third-party
			##.global-ad
			##.global-popup
			~exempt.test##.global-ad
			news.test##.news-sponsor
			sub.news.test#@#.news-sponsor
			*${'$'}removeparam=custom_trk
		""".trimIndent()
	}
}
