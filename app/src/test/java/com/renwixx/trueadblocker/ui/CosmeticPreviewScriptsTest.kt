package com.renwixx.trueadblocker.ui

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class CosmeticPreviewScriptsTest {
	@Test
	fun rootDomainForCosmetic_subdomainsApexMultiPartTldsAndIp_normalizesRegistrableDomain() {
		// Given / When
		val actualWww = rootDomainForCosmetic("www.example.com")
		val actualDeepSub = rootDomainForCosmetic("m.news.example.com")
		val actualApex = rootDomainForCosmetic("example.com")
		val actualCoUk = rootDomainForCosmetic("www.news.bbc.co.uk")
		val actualComUa = rootDomainForCosmetic("m.pravda.com.ua")
		val actualIpv4 = rootDomainForCosmetic("192.168.1.1")

		// Then
		assertEquals("example.com", actualWww)
		assertEquals("example.com", actualDeepSub)
		assertEquals("example.com", actualApex)
		assertEquals("bbc.co.uk", actualCoUk)
		assertEquals("pravda.com.ua", actualComUa)
		assertEquals("192.168.1.1", actualIpv4)
	}

	@Test
	fun stripMetaCspForPreview_htmlWithCspAndCharsetMeta_removesOnlyCspTag() {
		// Given
		val html = """
			<html><head>
			<meta charset="utf-8">
			<meta http-equiv="Content-Security-Policy" content="default-src 'self'; style-src 'nonce-abc'">
			<title>Page</title>
			</head><body><div class="ad">Banner</div></body></html>
		""".trimIndent()

		// When
		val actualCleaned = stripMetaCspForPreview(html)

		// Then
		assertFalse(actualCleaned.contains("Content-Security-Policy"))
		assertTrue(actualCleaned.contains("""<meta charset="utf-8">"""))
		assertTrue(actualCleaned.contains("""<div class="ad">Banner</div>"""))
	}

	@Test
	fun buildApplyModeJs_afterMode_unlocksScrollAndEmbedsSelectorsAndCustomCss() {
		// Given / When
		val actualJs = buildApplyModeJs(
			mode = PREVIEW_MODE_AFTER,
			activeSelectors = listOf(".ad-modal"),
			customCss = ".banner{display:none}",
			focusedSelector = null,
			pickerSelector = "",
			isPickerHidePreview = false,
		)

		// Then
		assertTrue(actualJs.contains("tb-scroll-unlock"))
		assertTrue(actualJs.contains("overflow-y:auto!important"))
		assertTrue(actualJs.contains("touch-action:pan-x pan-y!important"))
		assertTrue(actualJs.contains("var mode = 0;"))
		assertTrue(actualJs.contains("""[".ad-modal"]"""))
		assertTrue(actualJs.contains(".banner{display:none}"))
	}

	@Test
	fun buildApplyModeJs_highlightMode_unlocksScrollAndIncludesFocusedSelector() {
		// Given / When
		val actualJs = buildApplyModeJs(
			mode = PREVIEW_MODE_HIGHLIGHT,
			activeSelectors = listOf(".ad-modal"),
			customCss = "",
			focusedSelector = ".ad-modal",
			pickerSelector = "",
			isPickerHidePreview = false,
		)

		// Then
		assertTrue(actualJs.contains("tb-scroll-unlock"))
		assertTrue(actualJs.contains("overflow-y:auto!important"))
		assertTrue(actualJs.contains("touch-action:pan-x pan-y!important"))
		assertTrue(actualJs.contains("var mode = 1;"))
		assertTrue(actualJs.contains("""var focusSel = ".ad-modal";"""))
	}

	@Test
	fun buildApplyModeJs_beforeMode_unlocksScrollAndSetsBeforeMode() {
		// Given / When
		val actualJs = buildApplyModeJs(
			mode = PREVIEW_MODE_BEFORE,
			activeSelectors = listOf(".ad-modal"),
			customCss = "",
			focusedSelector = null,
			pickerSelector = "",
			isPickerHidePreview = false,
		)

		// Then
		assertTrue(actualJs.contains("tb-scroll-unlock"))
		assertTrue(actualJs.contains("overflow-y:auto!important"))
		assertTrue(actualJs.contains("touch-action:pan-x pan-y!important"))
		assertTrue(actualJs.contains("var mode = 2;"))
		assertTrue(actualJs.contains("window.__tbPickMode = false;"))
	}

	@Test
	fun buildApplyModeJs_pickModeWithHidePreview_unlocksScrollAndEnablesPickAndHideFlags() {
		// Given / When
		val actualJs = buildApplyModeJs(
			mode = PREVIEW_MODE_PICK,
			activeSelectors = listOf(".ad-modal"),
			customCss = "",
			focusedSelector = null,
			pickerSelector = ".sponsored-card",
			isPickerHidePreview = true,
		)

		// Then
		assertTrue(actualJs.contains("tb-scroll-unlock"))
		assertTrue(actualJs.contains("overflow-y:auto!important"))
		assertTrue(actualJs.contains("touch-action:pan-x pan-y!important"))
		assertTrue(actualJs.contains("window.__tbPickMode = true;"))
		assertTrue(actualJs.contains("var hidePrev = true;"))
		assertTrue(actualJs.contains("""var pickSel = ".sponsored-card";"""))
	}

	@Test
	fun parsePickedElementPayload_validJson_extractsMetadataAndFiltersInvalidCandidates() {
		// Given
		val rawJson = """
			{
				"label": "<div.promo>",
				"xpath": "/html/body/div[2]",
				"hasParent": true,
				"candidates": [
					{"s": ".promo", "c": 2},
					{"s": "", "c": 5},
					{"s": ".zero", "c": 0}
				]
			}
		""".trimIndent()

		// When
		val actualInfo = parsePickedElementPayload(rawJson)

		// Then
		assertNotNull(actualInfo)
		assertEquals("<div.promo>", actualInfo!!.label)
		assertEquals("/html/body/div[2]", actualInfo.xpath)
		assertTrue(actualInfo.hasParent)
		assertEquals(listOf(PickedSelectorCandidate(".promo", 2)), actualInfo.candidates)
	}

	@Test
	fun parsePickedElementPayload_malformedJson_returnsNull() {
		// Given / When
		val actualInfo = parsePickedElementPayload("{not-valid-json")

		// Then
		assertNull(actualInfo)
	}

	@Test
	fun parseDomScanResult_quotedJsonPayload_unwrapsAndParsesPositiveHitsOnly() {
		// Given
		val rawJsResult = "\"[{\\\"s\\\":\\\".ad-box\\\",\\\"c\\\":3,\\\"p\\\":\\\"<div.ad-box> Ad\\\"},{\\\"s\\\":\\\".empty\\\",\\\"c\\\":0,\\\"p\\\":\\\"\\\"}]\""

		// When
		val actualHits = parseDomScanResult(rawJsResult)

		// Then
		assertEquals(mapOf(".ad-box" to DomSelectorHit(3, "<div.ad-box> Ad")), actualHits)
	}

	@Test
	fun parseDomScanResult_nullLiteralOrBlank_returnsEmptyMap() {
		// Given / When
		val actualNull = parseDomScanResult(null)
		val actualNullLiteral = parseDomScanResult("null")
		val actualBlank = parseDomScanResult("   ")

		// Then
		assertEquals(emptyMap<String, DomSelectorHit>(), actualNull)
		assertEquals(emptyMap<String, DomSelectorHit>(), actualNullLiteral)
		assertEquals(emptyMap<String, DomSelectorHit>(), actualBlank)
	}
}
