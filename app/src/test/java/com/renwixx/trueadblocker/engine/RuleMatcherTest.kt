package com.renwixx.trueadblocker.engine

import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.MODE_EXACT
import com.renwixx.trueadblocker.data.MODE_REGEX
import com.renwixx.trueadblocker.data.MODE_WILDCARD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleMatcherTest {
	@Test
	fun summaryText_emptyRuleAndSource_returnsEmptyString() {
		// Given-When
		val actualSummary = MatchVerdict.ALLOWED_DEFAULT.summaryText()

		// Then
		assertEquals("", actualSummary)
	}

	@Test
	fun summaryText_onlyRulePresent_returnsRule() {
		// Given
		val verdict = MatchVerdict(isBlocked = true, matchedRule = "||ads.com^", ruleSource = "")

		// When
		val actualSummary = verdict.summaryText()

		// Then
		assertEquals("||ads.com^", actualSummary)
	}

	@Test
	fun summaryText_onlySourcePresent_returnsSource() {
		// Given
		val verdict = MatchVerdict(isBlocked = true, matchedRule = "", ruleSource = "EasyList")

		// When
		val actualSummary = verdict.summaryText()

		// Then
		assertEquals("EasyList", actualSummary)
	}

	@Test
	fun summaryText_bothSourceAndRulePresent_joinsWithBullet() {
		// Given
		val verdict = MatchVerdict(isBlocked = true, matchedRule = "||ads.com^", ruleSource = "EasyList")

		// When
		val actualSummary = verdict.summaryText()

		// Then
		assertEquals("EasyList • ||ads.com^", actualSummary)
	}

	@Test
	fun normalizeHost_mixedCaseWhitespaceAndTrailingDot_normalizesToLowercaseHost() {
		// Given-When
		val actualHost = RuleEngine.normalizeHost("  EXAMPLE.COM.  ")

		// Then
		assertEquals("example.com", actualHost)
	}

	@Test
	fun normalizeHost_bracketedIpv6_stripsBrackets() {
		// Given-When
		val actualHost = RuleEngine.normalizeHost("[2606:4700:4700::1111]")

		// Then
		assertEquals("2606:4700:4700::1111", actualHost)
	}

	@Test
	fun normalizeHost_idnDomain_convertsToPunycode() {
		// Given-When
		val actualHost = RuleEngine.normalizeHost("пример.рф.")

		// Then
		assertEquals("xn--e1afmkfd.xn--p1ai", actualHost)
	}

	@Test
	fun normalizeHost_wildcardOrPathOrBlank_preservesPatternWithoutPunycode() {
		// Given-When
		val actualWildcard = RuleEngine.normalizeHost("*.ПРИМЕР.РФ")
		val actualPath = RuleEngine.normalizeHost("Example.com/Path")
		val actualBlank = RuleEngine.normalizeHost("   ")

		// Then
		assertEquals("*.пример.рф", actualWildcard)
		assertEquals("example.com/path", actualPath)
		assertEquals("", actualBlank)
	}

	@Test
	fun extractRegistrableDomain_standardSubdomainsAndApex_returnsRegistrableDomain() {
		// Given-When
		val actualDeepSub = RuleEngine.extractRegistrableDomain("a.b.c.example.com")
		val actualApex = RuleEngine.extractRegistrableDomain("example.com")
		val actualSingleLabel = RuleEngine.extractRegistrableDomain("localhost")

		// Then
		assertEquals("example.com", actualDeepSub)
		assertEquals("example.com", actualApex)
		assertEquals("localhost", actualSingleLabel)
	}

	@Test
	fun extractRegistrableDomain_multiLevelTlds_preservesThreeLabels() {
		// Given-When
		val actualUk = RuleEngine.extractRegistrableDomain("news.bbc.co.uk")
		val actualAu = RuleEngine.extractRegistrableDomain("cdn.img.shop.com.au")
		val actualJp = RuleEngine.extractRegistrableDomain("www.uni.ac.jp")
		val actualBareTld = RuleEngine.extractRegistrableDomain("co.uk")

		// Then
		assertEquals("bbc.co.uk", actualUk)
		assertEquals("shop.com.au", actualAu)
		assertEquals("uni.ac.jp", actualJp)
		assertEquals("co.uk", actualBareTld)
	}

	@Test
	fun classifyRequestTypeMask_secFetchDestAndWebSocket_mapsToExactResourceBit() {
		// Given-When-Then
		assertEquals(RuleEngine.RES_WEBSOCKET, RuleEngine.classifyRequestTypeMask("GET", "/ws", "*/*", "empty", true))
		assertEquals(RuleEngine.RES_SCRIPT, RuleEngine.classifyRequestTypeMask("GET", "/a", "*/*", "script", false))
		assertEquals(RuleEngine.RES_SCRIPT, RuleEngine.classifyRequestTypeMask("GET", "/sw.js", "*/*", "serviceworker", false))
		assertEquals(RuleEngine.RES_IMAGE, RuleEngine.classifyRequestTypeMask("GET", "/p", "*/*", "image", false))
		assertEquals(RuleEngine.RES_STYLESHEET, RuleEngine.classifyRequestTypeMask("GET", "/s", "*/*", "style", false))
		assertEquals(RuleEngine.RES_SUBDOCUMENT, RuleEngine.classifyRequestTypeMask("GET", "/f", "*/*", "iframe", false))
		assertEquals(RuleEngine.RES_DOCUMENT, RuleEngine.classifyRequestTypeMask("GET", "/", "*/*", "document", false))
		assertEquals(RuleEngine.RES_MEDIA, RuleEngine.classifyRequestTypeMask("GET", "/v", "*/*", "video", false))
		assertEquals(RuleEngine.RES_FONT, RuleEngine.classifyRequestTypeMask("GET", "/f", "*/*", "font", false))
		assertEquals(RuleEngine.RES_OTHER, RuleEngine.classifyRequestTypeMask("GET", "/o", "*/*", "object", false))
	}

	@Test
	fun classifyRequestTypeMask_postWithEmptyDest_returnsXhrAndPingMask() {
		// Given-When
		val actualMask = RuleEngine.classifyRequestTypeMask("POST", "/collect", "*/*", "empty", false)

		// Then
		assertEquals(RuleEngine.RES_XHR or RuleEngine.RES_PING, actualMask)
	}

	@Test
	fun classifyRequestTypeMask_missingDest_infersTypeFromExtensionAndAcceptHeader() {
		// Given-When-Then
		assertEquals(RuleEngine.RES_SCRIPT, RuleEngine.classifyRequestTypeMask("GET", "/sdk.mjs?v=1", "", "", false))
		assertEquals(RuleEngine.RES_SCRIPT, RuleEngine.classifyRequestTypeMask("GET", "/res", "application/javascript", "", false))
		assertEquals(RuleEngine.RES_STYLESHEET, RuleEngine.classifyRequestTypeMask("GET", "/app.css", "", "", false))
		assertEquals(RuleEngine.RES_IMAGE, RuleEngine.classifyRequestTypeMask("GET", "/pic.avif#top", "", "", false))
		assertEquals(RuleEngine.RES_IMAGE, RuleEngine.classifyRequestTypeMask("GET", "/img", "image/webp", "", false))
		assertEquals(RuleEngine.RES_FONT, RuleEngine.classifyRequestTypeMask("GET", "/font.woff2", "", "", false))
		assertEquals(RuleEngine.RES_MEDIA, RuleEngine.classifyRequestTypeMask("GET", "/live.m3u8", "", "", false))
		assertEquals(RuleEngine.RES_DOCUMENT, RuleEngine.classifyRequestTypeMask("GET", "/home", "text/html,application/xhtml+xml", "", false))
		assertEquals(RuleEngine.RES_XHR, RuleEngine.classifyRequestTypeMask("GET", "/api/data", "application/json", "", false))
		assertEquals(RuleEngine.RES_OTHER, RuleEngine.classifyRequestTypeMask("GET", "/blob", "application/octet-stream", "", false))
	}

	@Test
	fun fastRouteRuleMatchesContext_webSocketOnlyRule_matchesOnlyWebSockets() {
		// Given
		val rule = FastRouteRule(pattern = "a*", isHostAnchored = true, isWebSocketOnly = true, sourceTitle = "Src", displayRule = "r")

		// When
		val actualWsMatch = rule.matchesContext(isWebSocket = true, reqTypeMask = 0, isThirdParty = null)
		val actualHttpMatch = rule.matchesContext(isWebSocket = false, reqTypeMask = RuleEngine.RES_SCRIPT, isThirdParty = true)

		// Then
		assertTrue(actualWsMatch)
		assertFalse(actualHttpMatch)
	}

	@Test
	fun fastRouteRuleMatchesContext_partyModeConstraints_enforcesThirdAndFirstParty() {
		// Given
		val thirdOnly = FastRouteRule("a*", true, false, "Src", "r", partyMode = FastRouteRule.PARTY_THIRD_ONLY)
		val firstOnly = FastRouteRule("a*", true, false, "Src", "r", partyMode = FastRouteRule.PARTY_FIRST_ONLY)

		// When-Then
		assertTrue(thirdOnly.matchesContext(false, RuleEngine.RES_SCRIPT, isThirdParty = true))
		assertFalse(thirdOnly.matchesContext(false, RuleEngine.RES_SCRIPT, isThirdParty = false))
		assertFalse(thirdOnly.matchesContext(false, RuleEngine.RES_SCRIPT, isThirdParty = null))
		assertTrue(firstOnly.matchesContext(false, RuleEngine.RES_SCRIPT, isThirdParty = false))
		assertFalse(firstOnly.matchesContext(false, RuleEngine.RES_SCRIPT, isThirdParty = true))
		assertFalse(firstOnly.matchesContext(false, RuleEngine.RES_SCRIPT, isThirdParty = null))
	}

	@Test
	fun fastRouteRuleMatchesContext_typeMaskConstraints_matchesIntersectingBitsAndWebSocketBit() {
		// Given
		val imgOrScript = FastRouteRule("a*", true, false, "Src", "r", typeMask = RuleEngine.RES_IMAGE or RuleEngine.RES_SCRIPT)
		val wsOrScript = FastRouteRule("a*", true, false, "Src", "r", typeMask = RuleEngine.RES_WEBSOCKET or RuleEngine.RES_SCRIPT)

		// When-Then
		assertTrue(imgOrScript.matchesContext(false, RuleEngine.RES_IMAGE, true))
		assertTrue(imgOrScript.matchesContext(false, RuleEngine.RES_SCRIPT, false))
		assertFalse(imgOrScript.matchesContext(false, RuleEngine.RES_STYLESHEET, true))
		assertTrue(wsOrScript.matchesContext(isWebSocket = true, reqTypeMask = 0, isThirdParty = null))
	}

	@Test
	fun globMatch_wildcardsCaseInsensitivityAndBacktracking_matchesExpectedStrings() {
		// Given-When-Then
		assertTrue(RuleEngine.globMatch("", ""))
		assertTrue(RuleEngine.globMatch("", "***"))
		assertFalse(RuleEngine.globMatch("", "?"))
		assertTrue(RuleEngine.globMatch("AbCdEf", "a?c*f"))
		assertTrue(RuleEngine.globMatch("aaaabbbbcccc", "*a*b*c*"))
		assertFalse(RuleEngine.globMatch("aaaabbbb", "*a*c"))
		assertTrue(RuleEngine.globMatch("banner_123.js", "banner_???.js"))
		assertFalse(RuleEngine.globMatch("banner_12.js", "banner_???.js"))
	}

	@Test
	fun adblockWildcardMatch_separatorAnchor_matchesEndSlashQueryColonAndRejectsWordChars() {
		// Given-When-Then
		assertTrue(RuleEngine.adblockWildcardMatch("xxx.com/ad", "xxx.com/ad^*"))
		assertTrue(RuleEngine.adblockWildcardMatch("xxx.com/ad", "xxx.com/ad^"))
		assertTrue(RuleEngine.adblockWildcardMatch("xxx.com/ad/script.js", "xxx.com/ad^*"))
		assertTrue(RuleEngine.adblockWildcardMatch("xxx.com/ad?slot=1", "xxx.com/ad^*"))
		assertTrue(RuleEngine.adblockWildcardMatch("xxx.com/ad:8080/a", "xxx.com/ad^*"))
		assertTrue(RuleEngine.adblockWildcardMatch("a/b/c/ad?x=1", "*ad^x=1"))
		assertFalse(RuleEngine.adblockWildcardMatch("xxx.com/admin/panel", "xxx.com/ad^*"))
		assertFalse(RuleEngine.adblockWildcardMatch("xxx.com/ad_1", "xxx.com/ad^*"))
		assertFalse(RuleEngine.adblockWildcardMatch("xxx.com/ad-1", "xxx.com/ad^*"))
		assertFalse(RuleEngine.adblockWildcardMatch("xxx.com/ad.js", "xxx.com/ad^*"))
		assertFalse(RuleEngine.adblockWildcardMatch("xxx.com/ad%20", "xxx.com/ad^*"))
		assertFalse(RuleEngine.adblockWildcardMatch("xxx.com/ad", "xxx.com/ad^more"))
	}

	@Test
	fun validateRegex_validAndInvalidPatterns_returnsNullOrErrorMessage() {
		// Given-When
		val actualValid = RuleEngine.validateRegex("^https?://ads\\.example\\.com/.*$")
		val actualInvalid = RuleEngine.validateRegex("[unclosed(")

		// Then
		assertNull(actualValid)
		assertNotNull(actualInvalid)
	}

	@Test
	fun compileCustomRule_blankOrInvalidRegex_returnsNull() {
		// Given
		val blankRule = CustomRule(pattern = "   ", matchMode = MODE_EXACT, isAllow = false, isRoute = false)
		val badRegexRule = CustomRule(pattern = "[bad", matchMode = MODE_REGEX, isAllow = false, isRoute = false)

		// When
		val actualBlank = RuleEngine.compileCustomRule(blankRule)
		val actualBadRegex = RuleEngine.compileCustomRule(badRegexRule)

		// Then
		assertNull(actualBlank)
		assertNull(actualBadRegex)
	}

	@Test
	fun compileCustomRule_adblockDomainIdnWildcardAndSchemeRoute_normalizesCorrectly() {
		// Given
		val domainRule = CustomRule(pattern = "||ADS.EXAMPLE.COM^", matchMode = MODE_EXACT, isAllow = false, isRoute = false)
		val idnWildcardRule = CustomRule(pattern = "*.пример.рф", matchMode = MODE_WILDCARD, isAllow = false, isRoute = false)
		val schemeRouteRule = CustomRule(pattern = "wss://Stream.Example.com/live/*", matchMode = MODE_WILDCARD, isAllow = false, isRoute = true)

		// When
		val actualDomain = RuleEngine.compileCustomRule(domainRule)!!
		val actualIdn = RuleEngine.compileCustomRule(idnWildcardRule)!!
		val actualSchemeRoute = RuleEngine.compileCustomRule(schemeRouteRule)!!

		// Then
		assertEquals("ads.example.com", actualDomain.normPattern)
		assertFalse(actualDomain.isSchemeIncluded)
		assertEquals("*.xn--e1afmkfd.xn--p1ai", actualIdn.normPattern)
		assertTrue(actualSchemeRoute.isSchemeIncluded)
		assertEquals("wss://stream.example.com/live/*", actualSchemeRoute.normPattern)
	}

	@Test
	fun testSingleCustomRule_exactAndWildcardDomains_matchesExpectedHosts() {
		// Given
		val exactDomain = CustomRule(pattern = "ads.example.com", matchMode = MODE_EXACT, isAllow = false, isRoute = false)
		val wildDomain = CustomRule(pattern = "*.doubleclick.net", matchMode = MODE_WILDCARD, isAllow = false, isRoute = false)
		val globDomain = CustomRule(pattern = "ad?.example.com", matchMode = MODE_WILDCARD, isAllow = false, isRoute = false)

		// When-Then
		assertTrue(RuleEngine.testSingleCustomRule(exactDomain, "https://ads.example.com/pixel.gif"))
		assertFalse(RuleEngine.testSingleCustomRule(exactDomain, "https://sub.ads.example.com/pixel.gif"))
		assertFalse(RuleEngine.testSingleCustomRule(exactDomain, "   "))
		assertTrue(RuleEngine.testSingleCustomRule(wildDomain, "googleads.g.doubleclick.net"))
		assertTrue(RuleEngine.testSingleCustomRule(wildDomain, "doubleclick.net"))
		assertFalse(RuleEngine.testSingleCustomRule(wildDomain, "notdoubleclick.net"))
		assertTrue(RuleEngine.testSingleCustomRule(globDomain, "ad1.example.com"))
		assertFalse(RuleEngine.testSingleCustomRule(globDomain, "ad12.example.com"))
	}

	@Test
	fun testSingleCustomRule_exactWildcardAndRegexRoutes_matchesExpectedUrls() {
		// Given
		val exactRoute = CustomRule(pattern = "xxx.com/ad", matchMode = MODE_EXACT, isAllow = false, isRoute = true)
		val wildRoute = CustomRule(pattern = "xxx.com/ad*", matchMode = MODE_WILDCARD, isAllow = false, isRoute = true)
		val regexRoute = CustomRule(
			pattern = """^https?://([a-z0-9-]+\.)?tracker\.io/(collect|beacon).*$""",
			matchMode = MODE_REGEX,
			isAllow = false,
			isRoute = true,
		)
		val regexDomain = CustomRule(pattern = "^ad[0-9]+\\.site\\.org$", matchMode = MODE_REGEX, isAllow = false, isRoute = false)

		// When-Then
		assertTrue(RuleEngine.testSingleCustomRule(exactRoute, "https://xxx.com/ad"))
		assertTrue(RuleEngine.testSingleCustomRule(exactRoute, "https://xxx.com/ad/banner.js"))
		assertTrue(RuleEngine.testSingleCustomRule(exactRoute, "https://xxx.com/ad?id=1"))
		assertTrue(RuleEngine.testSingleCustomRule(exactRoute, "https://xxx.com/ad#top"))
		assertFalse(RuleEngine.testSingleCustomRule(exactRoute, "https://xxx.com/admin"))
		assertTrue(RuleEngine.testSingleCustomRule(wildRoute, "https://xxx.com/ad/banner.js?id=42"))
		assertFalse(RuleEngine.testSingleCustomRule(wildRoute, "https://xxx.com/content"))
		assertTrue(RuleEngine.testSingleCustomRule(regexRoute, "https://eu.tracker.io/collect?uid=99"))
		assertFalse(RuleEngine.testSingleCustomRule(regexRoute, "https://eu.tracker.io/static/logo.png"))
		assertTrue(RuleEngine.testSingleCustomRule(regexDomain, "https://ad42.site.org/x"))
		assertFalse(RuleEngine.testSingleCustomRule(regexDomain, "https://cdn.site.org/x"))
	}
}
