package com.renwixx.trueadblocker.engine

import com.renwixx.trueadblocker.data.DEFAULT_TRACKING_PARAM_RULES
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.zip.DeflaterOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacySanitizerTest {
	@Test
	fun sanitizePathAndQuery_noQueryString_returnsUnchangedPath() {
		// Given-When
		val actualOutcome = PrivacySanitizer.sanitizePathAndQuery("/path/only", DEFAULT_TRACKING_PARAM_RULES)

		// Then
		assertEquals(SanitizeOutcome("/path/only", emptyList()), actualOutcome)
	}

	@Test
	fun sanitizePathAndQuery_emptyQueryAndFragment_returnsUnchangedPath() {
		// Given-When
		val actualTrailingQuestion = PrivacySanitizer.sanitizePathAndQuery("/path?", DEFAULT_TRACKING_PARAM_RULES)
		val actualEmptyQueryWithFrag = PrivacySanitizer.sanitizePathAndQuery("/path?#frag", DEFAULT_TRACKING_PARAM_RULES)

		// Then
		assertEquals(SanitizeOutcome("/path?", emptyList()), actualTrailingQuestion)
		assertEquals(SanitizeOutcome("/path?#frag", emptyList()), actualEmptyQueryWithFrag)
	}

	@Test
	fun sanitizePathAndQuery_allParamsMatchedWithFragment_dropsQuestionMarkAndKeepsFragment() {
		// Given
		val path = "/article?utm_source=x&fbclid=y#section2"

		// When
		val actualOutcome = PrivacySanitizer.sanitizePathAndQuery(path, DEFAULT_TRACKING_PARAM_RULES)

		// Then
		assertEquals("/article#section2", actualOutcome.cleanedPathAndQuery)
		assertEquals(listOf("utm_source", "fbclid"), actualOutcome.removedParams)
	}

	@Test
	fun sanitizePathAndQuery_prefixWildcardExactExtraAndPercentEncodedKeys_stripsOnlyMatchedParams() {
		// Given
		val path = "/watch?v=abc&%75tm_medium=social&custom_flag&tr1=9&extra_key=1&%ZZ=keep&ok=2#top"

		// When
		val actualOutcome = PrivacySanitizer.sanitizePathAndQuery(
			pathAndQuery = path,
			userRulesText = "utm_*, tr?, custom_flag",
			extraExactParams = setOf("extra_key"),
		)

		// Then
		assertEquals("/watch?v=abc&%ZZ=keep&ok=2#top", actualOutcome.cleanedPathAndQuery)
		assertEquals(listOf("utm_medium", "custom_flag", "tr1", "extra_key"), actualOutcome.removedParams)
	}

	@Test
	fun sanitizePathAndQuery_matchingParamsWithValues_capturesDecodedOriginalValues() {
		// Given
		val path = "/search?q=cats&si=abc%20123&utm_source=promo&fbclid="

		// When
		val actualOutcome = PrivacySanitizer.sanitizePathAndQuery(path, "utm_*, fbclid, si")

		// Then
		val expectedDetails = listOf(
			StrippedParamDetail("si", "abc 123"),
			StrippedParamDetail("utm_source", "promo"),
			StrippedParamDetail("fbclid", ""),
		)
		assertEquals("/search?q=cats", actualOutcome.cleanedPathAndQuery)
		assertEquals(expectedDetails, actualOutcome.removedDetails)
	}

	@Test
	fun sanitizePathAndQuery_excludedParamForSite_preservesExcludedParamAndStripsOthers() {
		// Given
		val path = "/search?q=cats&si=abc%20123&utm_source=promo&fbclid="

		// When
		val actualOutcome = PrivacySanitizer.sanitizePathAndQuery(
			pathAndQuery = path,
			userRulesText = "utm_*, fbclid, si",
			excludedParams = setOf("si"),
		)

		// Then
		assertEquals("/search?q=cats&si=abc%20123", actualOutcome.cleanedPathAndQuery)
		assertEquals(listOf("utm_source", "fbclid"), actualOutcome.removedParams)
	}

	@Test
	fun sanitizePathAndQuery_awsSigV4SignedUrl_preservesUrlUntouched() {
		// Given
		val signedUrl = "/bucket/doc.pdf?utm_source=keep&X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Signature=deadbeef"

		// When
		val actualOutcome = PrivacySanitizer.sanitizePathAndQuery(signedUrl, DEFAULT_TRACKING_PARAM_RULES)

		// Then
		assertEquals(signedUrl, actualOutcome.cleanedPathAndQuery)
		assertTrue(actualOutcome.removedParams.isEmpty())
	}

	@Test
	fun sanitizePathAndQuery_awsLegacySignedUrl_preservesUrlUntouched() {
		// Given
		val signedUrl = "/legacy/doc.pdf?fbclid=1&AWSAccessKeyId=AKIA123&Signature=abc"

		// When
		val actualOutcome = PrivacySanitizer.sanitizePathAndQuery(signedUrl, DEFAULT_TRACKING_PARAM_RULES)

		// Then
		assertEquals(signedUrl, actualOutcome.cleanedPathAndQuery)
		assertTrue(actualOutcome.removedParams.isEmpty())
	}

	@Test
	fun sanitizePathAndQuery_gcsSignedUrl_preservesUrlUntouched() {
		// Given
		val v4Url = "/gcs/file.bin?utm_campaign=a&X-Goog-Signature=hex"
		val v2Url = "/gcs/v2.bin?utm_campaign=a&GoogleAccessId=svc@proj"

		// When
		val actualV4 = PrivacySanitizer.sanitizePathAndQuery(v4Url, DEFAULT_TRACKING_PARAM_RULES)
		val actualV2 = PrivacySanitizer.sanitizePathAndQuery(v2Url, DEFAULT_TRACKING_PARAM_RULES)

		// Then
		assertEquals(v4Url, actualV4.cleanedPathAndQuery)
		assertEquals(v2Url, actualV2.cleanedPathAndQuery)
	}

	@Test
	fun sanitizePathAndQuery_azureSasSignedUrl_preservesUrlUntouched() {
		// Given
		val svUrl = "/azure/blob.zip?utm_source=a&sv=2022-11-02&sig=HmacVal"
		val seUrl = "/azure/blob.zip?utm_source=a&se=2026-01-01&sig=HmacVal"
		val spUrl = "/azure/blob.zip?utm_source=a&sp=r&sig=HmacVal"

		// When
		val actualSv = PrivacySanitizer.sanitizePathAndQuery(svUrl, DEFAULT_TRACKING_PARAM_RULES)
		val actualSe = PrivacySanitizer.sanitizePathAndQuery(seUrl, DEFAULT_TRACKING_PARAM_RULES)
		val actualSp = PrivacySanitizer.sanitizePathAndQuery(spUrl, DEFAULT_TRACKING_PARAM_RULES)

		// Then
		assertEquals(svUrl, actualSv.cleanedPathAndQuery)
		assertEquals(seUrl, actualSe.cleanedPathAndQuery)
		assertEquals(spUrl, actualSp.cleanedPathAndQuery)
	}

	@Test
	fun sanitizePathAndQuery_cloudFrontSignedUrl_preservesUrlUntouched() {
		// Given
		val keyPairUrl = "/cf/vid.mp4?utm_source=a&Signature=abc&Key-Pair-Id=K123"
		val expiresUrl = "/cf/vid.mp4?utm_source=a&Signature=abc&Expires=999999"

		// When
		val actualKeyPair = PrivacySanitizer.sanitizePathAndQuery(keyPairUrl, DEFAULT_TRACKING_PARAM_RULES)
		val actualExpires = PrivacySanitizer.sanitizePathAndQuery(expiresUrl, DEFAULT_TRACKING_PARAM_RULES)

		// Then
		assertEquals(keyPairUrl, actualKeyPair.cleanedPathAndQuery)
		assertEquals(expiresUrl, actualExpires.cleanedPathAndQuery)
	}

	@Test
	fun sanitizePathAndQuery_plainSigWithoutAzureCompanionParams_stillStripsTrackers() {
		// Given
		val url = "/item?sig=foo&utm_source=mail"

		// When
		val actualOutcome = PrivacySanitizer.sanitizePathAndQuery(url, DEFAULT_TRACKING_PARAM_RULES)

		// Then
		assertEquals("/item?sig=foo", actualOutcome.cleanedPathAndQuery)
		assertEquals(listOf("utm_source"), actualOutcome.removedParams)
	}

	@Test
	fun injectCosmeticCssIntoHtml_emptyBodyBlankCssOrMissingHeadAndBody_returnsNull() {
		// Given-When
		val actualEmptyBody = PrivacySanitizer.injectCosmeticCssIntoHtml(ByteArray(0), false, ".ad{display:none}")
		val actualBlankCss = PrivacySanitizer.injectCosmeticCssIntoHtml("<head></head>".toByteArray(), false, "   ")
		val actualNoTargetTags = PrivacySanitizer.injectCosmeticCssIntoHtml("<div>plain</div>".toByteArray(), false, ".ad{display:none}")

		// Then
		assertNull(actualEmptyBody)
		assertNull(actualBlankCss)
		assertNull(actualNoTargetTags)
	}

	@Test
	fun injectCosmeticCssIntoHtml_gzippedHtmlWithHead_decompressesAndInjectsBeforeHeadClose() {
		// Given
		val html = "<!DOCTYPE html><html><HEAD><title>T</title></HEAD><body>ok</body></html>"
		val gzBytes = gzipBytes(html.toByteArray(Charsets.UTF_8))

		// When
		val actualBytes = PrivacySanitizer.injectCosmeticCssIntoHtml(gzBytes, true, ".ad{display:none}")

		// Then
		assertNotNull(actualBytes)
		val actualHtml = String(actualBytes!!, Charsets.UTF_8)
		assertTrue(actualHtml.contains("<style id=\"tb-cosmetic\">.ad{display:none}</style></HEAD>"))
	}

	@Test
	fun injectCosmeticCssIntoHtml_bodyOnlyHtml_injectsBeforeBodyClose() {
		// Given
		val bodyOnly = "<html><body><p>hi</p></body></html>".toByteArray(Charsets.UTF_8)

		// When
		val actualBytes = PrivacySanitizer.injectCosmeticCssIntoHtml(bodyOnly, false, ".ad{display:none}")

		// Then
		assertNotNull(actualBytes)
		val actualHtml = String(actualBytes!!, Charsets.UTF_8)
		assertTrue(actualHtml.contains("<style id=\"tb-cosmetic\">.ad{display:none}</style></body>"))
	}

	@Test
	fun injectCosmeticCssIntoHtml_windows1251Charset_preservesNonUtf8Text() {
		// Given
		val win1251 = Charset.forName("Windows-1251")
		val cyrHtml = "<html><head></head><body>Привет</body></html>".toByteArray(win1251)

		// When
		val actualBytes = PrivacySanitizer.injectCosmeticCssIntoHtml(cyrHtml, false, ".ad{display:none}", win1251)

		// Then
		assertNotNull(actualBytes)
		assertTrue(String(actualBytes!!, win1251).contains("Привет"))
	}

	@Test
	fun injectCosmeticCssIntoHtml_corruptGzipPayload_returnsNull() {
		// Given
		val corrupt = byteArrayOf(1, 2, 3, 4)

		// When
		val actualBytes = PrivacySanitizer.injectCosmeticCssIntoHtml(corrupt, true, ".ad{display:none}")

		// Then
		assertNull(actualBytes)
	}

	@Test
	fun injectCosmeticCssIntoHtml_oversizedPlainPayload_returnsNull() {
		// Given
		val oversizedPlain = ByteArray(1_600_000) { 'A'.code.toByte() }

		// When
		val actualBytes = PrivacySanitizer.injectCosmeticCssIntoHtml(oversizedPlain, false, ".ad{display:none}")

		// Then
		assertNull(actualBytes)
	}

	@Test
	fun injectCosmeticCssIntoHtml_gzipBombExceedingDecompressedLimit_returnsNull() {
		// Given
		val hugeHtml = "<html><head></head><body>" + "A".repeat(2_100_000) + "</body></html>"
		val gzBomb = gzipBytes(hugeHtml.toByteArray(Charsets.UTF_8))

		// When
		val actualBytes = PrivacySanitizer.injectCosmeticCssIntoHtml(gzBomb, true, ".ad{display:none}")

		// Then
		assertTrue(gzBomb.size < 32_768)
		assertNull(actualBytes)
	}

	@Test
	fun injectCosmeticCssIntoHtml_cssContainingStyleBreakoutAndComment_sanitizesXssPayloads() {
		// Given
		val html = "<html><head></head><body>ok</body></html>".toByteArray(Charsets.UTF_8)
		val maliciousCss = ".ad{display:none}</style><script>evil()</script><!--comment"

		// When
		val actualBytes = PrivacySanitizer.injectCosmeticCssIntoHtml(html, false, maliciousCss)

		// Then
		assertNotNull(actualBytes)
		val actualHtml = String(actualBytes!!, Charsets.UTF_8)
		assertFalse(actualHtml.contains("</style><script>"))
		assertFalse(actualHtml.contains("<!--"))
	}

	@Test
	fun injectCosmeticCssIntoHtmlWithOriginal_deflateHtmlWithFakeTagsAndMetaCsp_injectsRealTagsAndRelaxesMetaCsp() {
		// Given
		val html = """
			<!DOCTYPE html>
			<html>
			<head>
				<meta http-equiv="Content-Security-Policy" content="default-src 'self'; script-src 'nonce-s1'; style-src 'self' 'nonce-m1'">
				<!-- </head> -->
				<script>var tpl = "</head><body>";</script>
				<title>Test</title>
			</head>
			<body>
				<style>.late{display:block}</style>
				<div class="ad">Ad</div>
			</body>
			</html>
		""".trimIndent()
		val deflateBytes = deflateBytes(html.toByteArray(Charsets.UTF_8))

		// When
		val actualResult = PrivacySanitizer.injectCosmeticCssIntoHtmlWithOriginal(
			rawBody = deflateBytes,
			isGzipEncoded = false,
			cssContent = ".g{display:none!important}.ad{display:none!important}",
			isDeflateEncoded = true,
			tailCssContent = ".ad{display:none!important}",
		)

		// Then
		assertNotNull(actualResult)
		val actualOutHtml = String(actualResult!!.injectedBytes, Charsets.UTF_8)
		assertTrue(actualOutHtml.contains("<!-- </head> -->"))
		assertTrue(actualOutHtml.contains("""var tpl = "</head><body>";"""))
		assertTrue(actualOutHtml.contains("<title>Test</title>\n<style id=\"tb-cosmetic\">.g{display:none!important}.ad{display:none!important}</style></head>"))
		assertTrue(actualOutHtml.contains("<style id=\"tb-cosmetic-end\">.ad{display:none!important}</style></body>"))
		assertTrue(actualOutHtml.contains("script-src 'nonce-s1'; style-src 'self' 'unsafe-inline'"))
		assertFalse(actualOutHtml.contains("'nonce-m1'"))
		assertTrue(actualResult.originalHtml.contains("'nonce-m1'"))
	}

	@Test
	fun relaxCspForInlineStyle_styleSrcNoncePresent_removesStyleNonceAndPreservesScriptNonce() {
		// Given
		val csp = "default-src 'self'; script-src 'self' 'nonce-script123'; style-src 'self' 'nonce-style456' https://cdn.example.com"

		// When
		val actualCsp = PrivacySanitizer.relaxCspForInlineStyle(csp)

		// Then
		assertTrue(actualCsp.contains("script-src 'self' 'nonce-script123'"))
		assertTrue(actualCsp.contains("style-src 'self' https://cdn.example.com 'unsafe-inline'"))
		assertFalse(actualCsp.contains("'nonce-style456'"))
	}

	@Test
	fun relaxCspForInlineStyle_styleSrcHashWithUnsafeInline_stripsHashToken() {
		// Given
		val csp = "style-src 'self' 'sha256-abcdef==' 'unsafe-inline'"

		// When
		val actualCsp = PrivacySanitizer.relaxCspForInlineStyle(csp)

		// Then
		assertEquals("style-src 'self' 'unsafe-inline'", actualCsp)
	}

	@Test
	fun relaxCspForInlineStyle_styleSrcElemDirective_relaxesStyleSrcElemToo() {
		// Given
		val csp = "style-src 'self' 'unsafe-inline'; style-src-elem 'self' 'nonce-e1'"

		// When
		val actualCsp = PrivacySanitizer.relaxCspForInlineStyle(csp)

		// Then
		assertTrue(actualCsp.contains("style-src-elem 'self' 'unsafe-inline'"))
		assertFalse(actualCsp.contains("'nonce-e1'"))
	}

	@Test
	fun relaxCspForInlineStyle_defaultSrcWithoutStyleSrc_appendsStyleSrcPreservingDefaultSrc() {
		// Given
		val csp = "default-src 'self' 'nonce-d1'; script-src 'strict-dynamic' 'nonce-d1'"

		// When
		val actualCsp = PrivacySanitizer.relaxCspForInlineStyle(csp)

		// Then
		assertTrue(actualCsp.startsWith("default-src 'self' 'nonce-d1'; script-src 'strict-dynamic' 'nonce-d1'"))
		assertTrue(actualCsp.endsWith("; style-src 'self' 'unsafe-inline'"))
	}

	@Test
	fun relaxCspForInlineStyle_defaultSrcNoneWithoutStyleSrc_appendsStyleSrcWithoutNone() {
		// Given
		val csp = "default-src 'none'; script-src 'nonce-s1'"

		// When
		val actualCsp = PrivacySanitizer.relaxCspForInlineStyle(csp)

		// Then
		assertTrue(actualCsp.endsWith("; style-src 'unsafe-inline'"))
	}

	@Test
	fun relaxCspForInlineStyle_unrelatedDirectives_returnsHeaderUntouched() {
		// Given
		val csp = "frame-ancestors 'self'; upgrade-insecure-requests"

		// When
		val actualCsp = PrivacySanitizer.relaxCspForInlineStyle(csp)

		// Then
		assertEquals(csp, actualCsp)
	}

	@Test
	fun relaxCspForInlineStyle_multipleCommaSeparatedPolicies_relaxesEachPolicy() {
		// Given
		val csp = "default-src 'self', style-src 'self' 'nonce-m2'"

		// When
		val actualCsp = PrivacySanitizer.relaxCspForInlineStyle(csp)

		// Then
		assertEquals("default-src 'self'; style-src 'self' 'unsafe-inline', style-src 'self' 'unsafe-inline'", actualCsp)
	}

	private fun gzipBytes(input: ByteArray): ByteArray {
		return ByteArrayOutputStream().use { bos ->
			GZIPOutputStream(bos).use { it.write(input) }
			bos.toByteArray()
		}
	}

	private fun deflateBytes(input: ByteArray): ByteArray {
		return ByteArrayOutputStream().use { bos ->
			DeflaterOutputStream(bos).use { it.write(input) }
			bos.toByteArray()
		}
	}
}
