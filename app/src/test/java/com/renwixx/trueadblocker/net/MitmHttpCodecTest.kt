package com.renwixx.trueadblocker.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MitmHttpCodecTest {
	@Test
	fun header_duplicateCaseInsensitiveAndMissingHeaders_mergesValuesOrReturnsEmpty() {
		// Given
		val head = ParsedHttpHead(
			method = "GET",
			target = "/index.html",
			version = "HTTP/1.1",
			statusCode = 0,
			headers = listOf(
				"Host" to "example.com",
				"X-Custom" to "one",
				"x-custom" to "two",
			),
			rawBytes = ByteArray(0),
		)

		// When
		val actualHost = head.header("HOST")
		val actualMerged = head.header("X-Custom")
		val actualMissing = head.header("Missing-Header")

		// Then
		assertEquals("example.com", actualHost)
		assertEquals("one, two", actualMerged)
		assertEquals("", actualMissing)
	}

	@Test
	fun computeWebSocketAccept_rfc6455VectorWithAndWithoutWhitespace_returnsExpectedHash() {
		// Given
		val expectedAccept = "s3pPLMBiTxaQ9kYGzzhZRbK+xOo="

		// When
		val actualExact = MitmProxy.computeWebSocketAccept("dGhlIHNhbXBsZSBub25jZQ==")
		val actualTrimmed = MitmProxy.computeWebSocketAccept("  dGhlIHNhbXBsZSBub25jZQ==  ")

		// Then
		assertEquals(expectedAccept, actualExact)
		assertEquals(expectedAccept, actualTrimmed)
	}

	@Test
	fun selectNoopStub_optionsAndScriptAndStylesheet_returnsEmptyTypedBody() {
		// Given-When
		val actualOptions = MitmProxy.selectNoopStub("OPTIONS", "/api", "*/*", "")!!
		val actualJs = MitmProxy.selectNoopStub("GET", "/ads/sdk.js?v=2", "*/*", "script")!!
		val actualCss = MitmProxy.selectNoopStub("GET", "/ads/theme.css", "*/*", "style")!!

		// Then
		assertEquals("text/plain", actualOptions.first)
		assertEquals(0, actualOptions.second.size)
		assertTrue(actualJs.first.startsWith("application/javascript"))
		assertEquals(0, actualJs.second.size)
		assertTrue(actualCss.first.startsWith("text/css"))
		assertEquals(0, actualCss.second.size)
	}

	@Test
	fun selectNoopStub_imageJsonHtmlVast_returnsValidSyntheticPayload() {
		// Given-When
		val actualImg = MitmProxy.selectNoopStub("GET", "/pixel.png", "image/webp,*/*", "image")!!
		val actualJson = MitmProxy.selectNoopStub("GET", "/config.json", "application/json", "empty")!!
		val actualHtml = MitmProxy.selectNoopStub("GET", "/frame.html", "*/*", "iframe")!!
		val actualVast = MitmProxy.selectNoopStub("GET", "/ads/preroll.vast", "*/*", "")!!

		// Then
		assertEquals("image/gif", actualImg.first)
		assertEquals(42, actualImg.second.size)
		assertEquals("GIF89a", String(actualImg.second, 0, 6, Charsets.US_ASCII))
		assertTrue(actualJson.first.startsWith("application/json"))
		assertEquals("{}", String(actualJson.second, Charsets.UTF_8))
		assertTrue(actualHtml.first.startsWith("text/html"))
		assertTrue(String(actualHtml.second, Charsets.UTF_8).contains("<!DOCTYPE html>"))
		assertTrue(actualVast.first.startsWith("application/xml"))
		assertTrue(String(actualVast.second, Charsets.UTF_8).contains("<VAST"))
	}

	@Test
	fun selectNoopStub_postTelemetryRequest_returnsNull() {
		// Given-When
		val actualStub = MitmProxy.selectNoopStub("POST", "/telemetry/collect", "*/*", "empty")

		// Then
		assertNull(actualStub)
	}

	@Test
	fun classifyResponseType_mimeAndDispositionHeaders_returnsCategoryAndExtension() {
		// Given-When-Then
		assertEquals("image" to "webp", MitmProxy.classifyResponseType("/cdn/photo", "image/webp"))
		assertEquals("image" to "svg", MitmProxy.classifyResponseType("/icon", "image/svg+xml; charset=utf-8"))
		assertEquals("video" to "mp4", MitmProxy.classifyResponseType("/stream/clip.mp4?t=1", "video/mp4"))
		assertEquals("video" to "m3u8", MitmProxy.classifyResponseType("/live/index", "application/vnd.apple.mpegurl"))
		assertEquals("video" to "", MitmProxy.classifyResponseType("/live/manifest", "application/dash+xml"))
		assertEquals("audio" to "mp3", MitmProxy.classifyResponseType("/track.mp3", "audio/mpeg"))
		assertEquals("audio" to "flac", MitmProxy.classifyResponseType("/lossless", "audio/flac"))
		assertEquals("file" to "apk", MitmProxy.classifyResponseType("/dl/get", "application/octet-stream", "attachment; filename=\"app-release.apk\""))
		assertEquals("file" to "pdf", MitmProxy.classifyResponseType("/doc", "application/pdf"))
		assertEquals("file" to "woff2", MitmProxy.classifyResponseType("/f", "font/woff2"))
		assertEquals("default" to "", MitmProxy.classifyResponseType("/api/v2/feed", "application/json; charset=utf-8"))
		assertEquals("default" to "", MitmProxy.classifyResponseType("/api/feed", "application/problem+json"))
	}

	@Test
	fun classifyResponseType_emptyMime_fallsBackToUrlExtensionThenSecDestThenAccept() {
		// Given-When-Then
		assertEquals("image" to "avif", MitmProxy.classifyResponseType("/img/hero.avif", ""))
		assertEquals("video" to "mkv", MitmProxy.classifyResponseType("/vid/movie.mkv", ""))
		assertEquals("audio" to "opus", MitmProxy.classifyResponseType("/aud/voice.opus", ""))
		assertEquals("file" to "zip", MitmProxy.classifyResponseType("/dl/archive.zip", ""))
		assertEquals("image" to "", MitmProxy.classifyResponseType("/img/raw", "", secDest = "image"))
		assertEquals("video" to "", MitmProxy.classifyResponseType("/vid/raw", "", secDest = "video"))
		assertEquals("audio" to "", MitmProxy.classifyResponseType("/aud/raw", "", secDest = "audio"))
		assertEquals("image" to "", MitmProxy.classifyResponseType("/img/raw", "", acceptHeader = "image/webp,*/*"))
		assertEquals("default" to "", MitmProxy.classifyResponseType("/page", "", acceptHeader = "image/webp,text/html"))
	}
}
