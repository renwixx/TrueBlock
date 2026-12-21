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
	fun sanitizePathAndQueryHandlesNoQueryTrailingQuestionAndFragment() {
		assertEquals(SanitizeOutcome("/path/only", emptyList()), PrivacySanitizer.sanitizePathAndQuery("/path/only", DEFAULT_TRACKING_PARAM_RULES))
		assertEquals(SanitizeOutcome("/path?", emptyList()), PrivacySanitizer.sanitizePathAndQuery("/path?", DEFAULT_TRACKING_PARAM_RULES))
		assertEquals(SanitizeOutcome("/path?#frag", emptyList()), PrivacySanitizer.sanitizePathAndQuery("/path?#frag", DEFAULT_TRACKING_PARAM_RULES))

		val allStripped = PrivacySanitizer.sanitizePathAndQuery(
			"/article?utm_source=x&fbclid=y#section2",
			DEFAULT_TRACKING_PARAM_RULES,
		)
		assertEquals("/article#section2", allStripped.cleanedPathAndQuery)
		assertEquals(listOf("utm_source", "fbclid"), allStripped.removedParams)
	}

	@Test
	fun sanitizePathAndQuerySupportsExactPrefixWildcardExtraAndPercentEncodedKeys() {
		val outcome = PrivacySanitizer.sanitizePathAndQuery(
			pathAndQuery = "/watch?v=abc&%75tm_medium=social&custom_flag&tr1=9&extra_key=1&%ZZ=keep&ok=2#top",
			userRulesText = "utm_*, tr?, custom_flag",
			extraExactParams = setOf("extra_key"),
		)
		assertEquals("/watch?v=abc&%ZZ=keep&ok=2#top", outcome.cleanedPathAndQuery)
		assertEquals(listOf("utm_medium", "custom_flag", "tr1", "extra_key"), outcome.removedParams)
	}

	@Test
	fun sanitizePathAndQueryPreservesAllCryptographicallySignedUrls() {
		val signedUrls = listOf(
			"/bucket/doc.pdf?utm_source=keep&X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Signature=deadbeef",
			"/legacy/doc.pdf?fbclid=1&AWSAccessKeyId=AKIA123&Signature=abc",
			"/gcs/file.bin?utm_campaign=a&X-Goog-Signature=hex",
			"/gcs/v2.bin?utm_campaign=a&GoogleAccessId=svc@proj",
			"/azure/blob.zip?utm_source=a&sv=2022-11-02&sig=HmacVal",
			"/azure/blob.zip?utm_source=a&se=2026-01-01&sig=HmacVal",
			"/azure/blob.zip?utm_source=a&sp=r&sig=HmacVal",
			"/cf/vid.mp4?utm_source=a&Signature=abc&Key-Pair-Id=K123",
			"/cf/vid.mp4?utm_source=a&Signature=abc&Expires=999999",
		)
		for (u in signedUrls) {
			val res = PrivacySanitizer.sanitizePathAndQuery(u, DEFAULT_TRACKING_PARAM_RULES)
			assertEquals("Signed URL must remain untouched: $u", u, res.cleanedPathAndQuery)
			assertTrue(res.removedParams.isEmpty())
		}

		// Plain sig= without Azure SAS companion params must still be sanitized
		val notSigned = PrivacySanitizer.sanitizePathAndQuery("/item?sig=foo&utm_source=mail", DEFAULT_TRACKING_PARAM_RULES)
		assertEquals("/item?sig=foo", notSigned.cleanedPathAndQuery)
		assertEquals(listOf("utm_source"), notSigned.removedParams)
	}

	@Test
	fun injectCosmeticCssHandlesHeadBodyGzipCharsetAndSecurityGuards() {
		assertNull(PrivacySanitizer.injectCosmeticCssIntoHtml(ByteArray(0), false, ".ad{display:none}"))
		assertNull(PrivacySanitizer.injectCosmeticCssIntoHtml("<head></head>".toByteArray(), false, "   "))
		assertNull(PrivacySanitizer.injectCosmeticCssIntoHtml("<div>no head or body</div>".toByteArray(), false, ".ad{display:none}"))

		val headHtml = "<!DOCTYPE html><html><HEAD><title>T</title></HEAD><body>ok</body></html>"
		val gzBytes = ByteArrayOutputStream().use { bos ->
			GZIPOutputStream(bos).use { gz -> gz.write(headHtml.toByteArray(Charsets.UTF_8)) }
			bos.toByteArray()
		}
		val fromGzip = PrivacySanitizer.injectCosmeticCssIntoHtml(gzBytes, true, ".ad{display:none}")
		assertNotNull(fromGzip)
		assertTrue(String(fromGzip!!, Charsets.UTF_8).contains("<style id=\"tb-cosmetic\">.ad{display:none}</style></HEAD>"))

		val bodyOnly = "<html><body><p>hi</p></body></html>"
		val intoBody = PrivacySanitizer.injectCosmeticCssIntoHtml(bodyOnly.toByteArray(Charsets.UTF_8), false, ".ad{display:none}")
		assertNotNull(intoBody)
		assertTrue(String(intoBody!!, Charsets.UTF_8).contains("<style id=\"tb-cosmetic\">.ad{display:none}</style></body>"))

		val win1251 = Charset.forName("Windows-1251")
		val cyrHtml = "<html><head></head><body>Привет</body></html>".toByteArray(win1251)
		val injectedCyr = PrivacySanitizer.injectCosmeticCssIntoHtml(cyrHtml, false, ".ad{display:none}", win1251)
		assertNotNull(injectedCyr)
		assertTrue(String(injectedCyr!!, win1251).contains("Привет"))

		// Corrupt gzip returns null
		assertNull(PrivacySanitizer.injectCosmeticCssIntoHtml(byteArrayOf(1, 2, 3, 4), true, ".ad{display:none}"))

		// Plain HTML > 1.5 MiB returns null
		val oversizedPlain = ByteArray(1_600_000) { 'A'.code.toByte() }
		assertNull(PrivacySanitizer.injectCosmeticCssIntoHtml(oversizedPlain, false, ".ad{display:none}"))

		// Gzip bomb guard
		val hugeHtml = "<html><head></head><body>" + "A".repeat(2_100_000) + "</body></html>"
		val gzBomb = ByteArrayOutputStream().use { bos ->
			GZIPOutputStream(bos).use { gz -> gz.write(hugeHtml.toByteArray(Charsets.UTF_8)) }
			bos.toByteArray()
		}
		assertTrue(gzBomb.size < 32_768)
		assertNull(PrivacySanitizer.injectCosmeticCssIntoHtml(gzBomb, true, ".ad{display:none}"))

		// XSS / style breakout sanitization
		val xssInjected = PrivacySanitizer.injectCosmeticCssIntoHtml(
			"<html><head></head><body>ok</body></html>".toByteArray(Charsets.UTF_8),
			false,
			".ad{display:none}</style><script>evil()</script><!--comment",
		)
		assertNotNull(xssInjected)
		val xssStr = String(xssInjected!!, Charsets.UTF_8)
		assertFalse(xssStr.contains("</style><script>"))
		assertFalse(xssStr.contains("<!--"))
	}

	@Test
	fun relaxCspForInlineStyleAllowsStyleOnlyWithoutWeakeningScriptSrc() {
		// Nonce in style-src must be removed so 'unsafe-inline' takes effect; script-src nonce stays intact
		val withNonces = "default-src 'self'; script-src 'self' 'nonce-script123'; style-src 'self' 'nonce-style456' https://cdn.example.com"
		val relaxedNonces = PrivacySanitizer.relaxCspForInlineStyle(withNonces)
		assertTrue(relaxedNonces.contains("script-src 'self' 'nonce-script123'"))
		assertTrue(relaxedNonces.contains("style-src 'self' https://cdn.example.com 'unsafe-inline'"))
		assertFalse(relaxedNonces.contains("'nonce-style456'"))

		// Hash alongside 'unsafe-inline' causes browsers to ignore 'unsafe-inline', so hash must be stripped from style-src
		val withHash = "style-src 'self' 'sha256-abcdef==' 'unsafe-inline'"
		val relaxedHash = PrivacySanitizer.relaxCspForInlineStyle(withHash)
		assertEquals("style-src 'self' 'unsafe-inline'", relaxedHash)

		// CSP3 style-src-elem must also be relaxed
		val withElem = "style-src 'self' 'unsafe-inline'; style-src-elem 'self' 'nonce-e1'"
		val relaxedElem = PrivacySanitizer.relaxCspForInlineStyle(withElem)
		assertTrue(relaxedElem.contains("style-src-elem 'self' 'unsafe-inline'"))
		assertFalse(relaxedElem.contains("'nonce-e1'"))

		// default-src fallback without style-src: keep default-src intact and append style-src
		val defaultOnly = "default-src 'self' 'nonce-d1'; script-src 'strict-dynamic' 'nonce-d1'"
		val relaxedDefault = PrivacySanitizer.relaxCspForInlineStyle(defaultOnly)
		assertTrue(relaxedDefault.startsWith("default-src 'self' 'nonce-d1'; script-src 'strict-dynamic' 'nonce-d1'"))
		assertTrue(relaxedDefault.endsWith("; style-src 'self' 'unsafe-inline'"))

		// default-src 'none' without style-src must not carry 'none' into appended style-src
		val defaultNone = "default-src 'none'; script-src 'nonce-s1'"
		val relaxedNone = PrivacySanitizer.relaxCspForInlineStyle(defaultNone)
		assertTrue(relaxedNone.endsWith("; style-src 'unsafe-inline'"))

		// Unrelated CSP remains untouched
		val unrelated = "frame-ancestors 'self'; upgrade-insecure-requests"
		assertEquals(unrelated, PrivacySanitizer.relaxCspForInlineStyle(unrelated))

		// Multiple comma-separated policies in one header
		val multi = "default-src 'self', style-src 'self' 'nonce-m2'"
		val relaxedMulti = PrivacySanitizer.relaxCspForInlineStyle(multi)
		assertEquals("default-src 'self'; style-src 'self' 'unsafe-inline', style-src 'self' 'unsafe-inline'", relaxedMulti)
	}

	@Test
	fun injectCosmeticCssSkipsFakeHeadInScriptRelaxesMetaCspInjectsTailAndHandlesDeflate() {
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

		val deflateBytes = ByteArrayOutputStream().use { bos ->
			DeflaterOutputStream(bos).use { it.write(html.toByteArray(Charsets.UTF_8)) }
			bos.toByteArray()
		}
		val res = PrivacySanitizer.injectCosmeticCssIntoHtmlWithOriginal(
			rawBody = deflateBytes,
			isGzipEncoded = false,
			cssContent = ".g{display:none!important}.ad{display:none!important}",
			isDeflateEncoded = true,
			tailCssContent = ".ad{display:none!important}",
		)
		assertNotNull(res)
		val outHtml = String(res!!.injectedBytes, Charsets.UTF_8)

		// Must NOT inject inside the comment or <script> string
		assertTrue(outHtml.contains("<!-- </head> -->"))
		assertTrue(outHtml.contains("""var tpl = "</head><body>";"""))
		assertTrue(outHtml.contains("<title>Test</title>\n<style id=\"tb-cosmetic\">.g{display:none!important}.ad{display:none!important}</style></head>"))
		assertTrue(outHtml.contains("<style id=\"tb-cosmetic-end\">.ad{display:none!important}</style></body>"))

		// <meta> CSP style-src relaxed in injected bytes while originalHtml remains untouched
		assertTrue(outHtml.contains("script-src 'nonce-s1'; style-src 'self' 'unsafe-inline'"))
		assertFalse(outHtml.contains("'nonce-m1'"))
		assertTrue(res.originalHtml.contains("'nonce-m1'"))
	}
}
