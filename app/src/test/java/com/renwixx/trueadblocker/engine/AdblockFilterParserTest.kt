package com.renwixx.trueadblocker.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdblockFilterParserTest {
	@Test
	fun parseLineIntoSets_hostsAndDomainFormats_populatesExactAndZoneMapsAndSkipsIgnoredHosts() {
		// Given
		val bucket = createParserBucket()
		val lines = listOf(
			"",
			"! Comment header",
			"[Adblock Plus 2.0]",
			"# Hash comment",
			"0.0.0.0 localhost broadcasthost telemetry.vendor.com ad2.vendor.com # trailing",
			"::1 ipv6host.vendor.com",
			"*.wildtracker.org",
			"address=/dnsmasq-ad.net/",
			"plaindomain.org",
			"notadomain",
			"bad..domain.com",
			"||doubleclick.net^",
			"@@||safe.doubleclick.net^",
			"||adserver.net^\$important",
		)

		// When
		parseLines(bucket, lines)

		// Then
		assertEquals("TestList", bucket.blockExact["telemetry.vendor.com"])
		assertEquals("TestList", bucket.blockExact["ad2.vendor.com"])
		assertEquals("TestList", bucket.blockExact["ipv6host.vendor.com"])
		assertFalse(bucket.blockExact.containsKey("localhost"))
		assertFalse(bucket.blockExact.containsKey("broadcasthost"))
		assertEquals("TestList", bucket.blockZones["wildtracker.org"])
		assertEquals("TestList", bucket.blockZones["dnsmasq-ad.net"])
		assertEquals("TestList", bucket.blockZones["plaindomain.org"])
		assertEquals("TestList", bucket.blockZones["doubleclick.net"])
		assertEquals("TestList", bucket.blockZones["adserver.net"])
		assertEquals("TestList", bucket.allowZones["safe.doubleclick.net"])
	}

	@Test
	fun parseLineIntoSets_routePatternsAndModifiers_buildsHostAndTokenRoutesAndRejectsUnsupportedModifiers() {
		// Given
		val bucket = createParserBucket()
		val lines = listOf(
			"||news.site.com/ads/banner^",
			"||cdn.site.com^*.gif",
			"||static.site.com/sdk/ad.js|",
			"/pagead/show_ads.js",
			"|https://tracking.example.net/pixel|",
			"||stream.ad.io/socket^\$websocket",
			"||embed.widget.com^\$third-party",
			"||first.only.com^\$1p,script",
			"||neg.types.com^\$~image,~stylesheet",
			"||contradict.com^\$script,~script",
			"||unknownmod.com^\$unknownmodifier",
			"||badf.com^\$badfilter",
			"||popup.com^\$popup",
			"||domscoped.com^\$domain=example.com",
			"@@||cdn.tracker.com^\$image",
			"/regex-skipped/",
			"ab",
		)

		// When
		parseLines(bucket, lines)

		// Then
		assertFalse(bucket.blockZones.containsKey("embed.widget.com"))
		assertFalse(bucket.blockZones.containsKey("contradict.com"))
		assertFalse(bucket.blockZones.containsKey("unknownmod.com"))
		assertFalse(bucket.blockZones.containsKey("badf.com"))
		assertFalse(bucket.blockZones.containsKey("popup.com"))
		assertFalse(bucket.blockZones.containsKey("domscoped.com"))
		assertFalse(bucket.allowZones.containsKey("cdn.tracker.com"))

		val bannerPat = bucket.hostBlocks["news.site.com"]!!.single().pattern
		assertTrue(RuleEngine.adblockWildcardMatch("news.site.com/ads/banner", bannerPat))
		assertFalse(RuleEngine.adblockWildcardMatch("news.site.com/ads/banner2", bannerPat))

		val gifPat = bucket.hostBlocks["cdn.site.com"]!!.single().pattern
		assertTrue(RuleEngine.adblockWildcardMatch("cdn.site.com/img/pixel.gif", gifPat))
		assertFalse(RuleEngine.adblockWildcardMatch("cdn.site.com/img/pixel.png", gifPat))

		val exactEndPat = bucket.hostBlocks["static.site.com"]!!.single().pattern
		assertTrue(RuleEngine.adblockWildcardMatch("static.site.com/sdk/ad.js", exactEndPat))
		assertFalse(RuleEngine.adblockWildcardMatch("static.site.com/sdk/ad.js?v=2", exactEndPat))

		assertTrue(bucket.hostBlocks["stream.ad.io"]!!.single().isWebSocketOnly)
		val firstOnlyRule = bucket.hostBlocks["first.only.com"]!!.single()
		assertEquals(FastRouteRule.PARTY_FIRST_ONLY, firstOnlyRule.partyMode)
		assertEquals(RuleEngine.RES_SCRIPT, firstOnlyRule.typeMask)

		val negRule = bucket.hostBlocks["neg.types.com"]!!.single()
		assertFalse(negRule.matchesContext(false, RuleEngine.RES_IMAGE, true))
		assertFalse(negRule.matchesContext(false, RuleEngine.RES_STYLESHEET, true))
		assertTrue(negRule.matchesContext(false, RuleEngine.RES_SCRIPT, true))

		assertTrue(bucket.hostAllows["cdn.tracker.com"]!!.single().matchesContext(false, RuleEngine.RES_IMAGE, true))
		assertTrue(bucket.tokenBlocks.containsKey("pagead"))
		assertTrue(bucket.tokenBlocks.containsKey("tracking"))
	}

	@Test
	fun parseLineIntoSets_cosmeticAndRemoveParamRules_extractsSafeSelectorsExceptionsAndGlobalParams() {
		// Given
		val bucket = createParserBucket()
		val lines = listOf(
			"##.banner-ad",
			"*##.star-banner",
			"~google.com##.global-sponsor",
			"news.example.com,blog.example.com,~sub.news.example.com##div > .sponsored-box",
			"blog.com#@#.global-sponsor",
			"example.com##div:has(.procedural)",
			"example.com##+js(set-constant, a, b)",
			"example.com##.bad{display:none}",
			"example.com#?#.extended",
			"*\$removeparam=ttclid",
			"\$removeparam=igshid",
			"||site.example.com^\$removeparam=id",
			"*\$removeparam=/regex/",
			"@@*\$removeparam=ttclid",
		)

		// When
		parseLines(bucket, lines)

		// Then
		assertTrue(bucket.genericCos.contains(".banner-ad"))
		assertTrue(bucket.genericCos.contains(".star-banner"))
		assertTrue(bucket.genericCos.contains(".global-sponsor"))
		assertEquals(listOf("div > .sponsored-box"), bucket.domainCos["news.example.com"])
		assertEquals(listOf("div > .sponsored-box"), bucket.domainCos["blog.example.com"])
		assertFalse(bucket.domainCos.containsKey("example.com"))
		assertTrue(bucket.domainEx["google.com"]?.contains(".global-sponsor") == true)
		assertTrue(bucket.domainEx["sub.news.example.com"]?.contains("div > .sponsored-box") == true)
		assertTrue(bucket.domainEx["blog.com"]?.contains(".global-sponsor") == true)
		assertEquals(setOf("ttclid", "igshid"), bucket.removeParams)
	}

	@Test
	fun compactRuleSets_redundantSubdomainsAndDuplicateRoutes_deduplicatesAndPreservesAllowExceptions() {
		// Given
		val bucket = createParserBucket()
		bucket.allowZones["cdn.allowed.org"] = "Unbreak"
		val seenRoutes = HashSet<String>()
		val pool = HashMap<String, String>()
		val entries = listOf(
			"List1" to "0.0.0.0 doubleclick.net",
			"List1" to "127.0.0.1 googleads.g.doubleclick.net",
			"List2" to "*.doubleclick.net",
			"List3" to "||doubleclick.net^",
			"List4" to "||doubleclick.net^",
			"List5" to "||doubleclick.net^",
			"List2" to "||sub.doubleclick.net^",
			"List2" to "||doubleclick.net/pagead/ads^",
			"List2" to "||allowed.org^",
			"List2" to "||allowed.org/ads/banner^",
			"List2" to "/pagead/show_ads.js",
			"List3" to "/pagead/show_ads.js",
		)
		for ((src, line) in entries) {
			RuleEngine.parseLineIntoSets(
				rawLine = line,
				listTitle = src,
				allowExact = bucket.allowExact,
				allowZones = bucket.allowZones,
				blockExact = bucket.blockExact,
				blockZones = bucket.blockZones,
				hostRouteAllows = bucket.hostAllows,
				hostRouteBlocks = bucket.hostBlocks,
				tokenRouteAllows = bucket.tokenAllows,
				tokenRouteBlocks = bucket.tokenBlocks,
				fallbackRouteBlocks = bucket.fallback,
				seenRouteKeys = seenRoutes,
				sourcePool = pool,
			)
		}

		// When
		RuleEngine.compactRuleSets(
			allowExact = bucket.allowExact,
			allowZones = bucket.allowZones,
			blockExact = bucket.blockExact,
			blockZones = bucket.blockZones,
			hostRouteBlocks = bucket.hostBlocks,
			sourcePool = pool,
		)

		// Then
		assertEquals(0, bucket.blockExact.size)
		assertEquals(setOf("doubleclick.net", "allowed.org"), bucket.blockZones.keys)
		assertEquals("List2, List3, List4, ...", bucket.blockZones["doubleclick.net"])
		assertFalse(bucket.hostBlocks.containsKey("doubleclick.net"))
		assertTrue(bucket.hostBlocks.containsKey("allowed.org"))
		assertEquals(1, bucket.tokenBlocks.values.sumOf { it.size })
	}

	private class ParserBucket {
		val allowExact = HashMap<String, String>()
		val allowZones = HashMap<String, String>()
		val blockExact = HashMap<String, String>()
		val blockZones = HashMap<String, String>()
		val hostAllows = HashMap<String, MutableList<FastRouteRule>>()
		val hostBlocks = HashMap<String, MutableList<FastRouteRule>>()
		val tokenAllows = HashMap<String, MutableList<FastRouteRule>>()
		val tokenBlocks = HashMap<String, MutableList<FastRouteRule>>()
		val fallback = ArrayList<FastRouteRule>()
		val genericCos = LinkedHashSet<String>()
		val domainCos = HashMap<String, MutableList<String>>()
		val domainEx = HashMap<String, MutableSet<String>>()
		val removeParams = HashSet<String>()
	}

	private fun createParserBucket() = ParserBucket()

	private fun parseLines(bucket: ParserBucket, lines: List<String>) {
		for (line in lines) {
			RuleEngine.parseLineIntoSets(
				rawLine = line,
				listTitle = "TestList",
				allowExact = bucket.allowExact,
				allowZones = bucket.allowZones,
				blockExact = bucket.blockExact,
				blockZones = bucket.blockZones,
				hostRouteAllows = bucket.hostAllows,
				hostRouteBlocks = bucket.hostBlocks,
				tokenRouteAllows = bucket.tokenAllows,
				tokenRouteBlocks = bucket.tokenBlocks,
				fallbackRouteBlocks = bucket.fallback,
				genericCosmetics = bucket.genericCos,
				domainCosmetics = bucket.domainCos,
				domainCosmeticExceptions = bucket.domainEx,
				removeParams = bucket.removeParams,
			)
		}
	}
}
