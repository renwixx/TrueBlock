package com.renwixx.trueadblocker.net

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HtmlModificationStoreTest {
	@Before
	fun setUp() {
		HtmlModificationStore.clear()
	}

	@After
	fun tearDown() {
		HtmlModificationStore.clear()
	}

	@Test
	fun record_htmlWithCandidateSelectors_retainsOnlySelectorsPresentInHtml() {
		// Given
		val html = """
			<html><head><title>Test</title></head>
			<body>
				<div id="ad-hero" class="banner-top">Ad</div>
				<div data-ad-slot="12345">Sponsored</div>
				<main>Real content</main>
			</body></html>
		""".trimIndent()

		// When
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
		val actualRecord = HtmlModificationStore.findForTargetOrHost("news.example.com/article", "news.example.com")

		// Then
		assertNotNull(actualRecord)
		assertEquals(listOf("#ad-hero", ".banner-top", "[data-ad-slot=\"12345\"]"), actualRecord!!.matchedGenericSelectors)
		assertEquals(listOf("utm_source"), actualRecord.removedParams)
	}

	@Test
	fun findForTargetOrHost_unmatchedPathOnSameHost_fallsBackToHostDocument() {
		// Given
		HtmlModificationStore.record(
			target = "news.example.com/article",
			host = "news.example.com",
			url = "https://news.example.com/article",
			originalHtml = "<html><head></head><body><main>Content</main></body></html>",
			domainSelectors = emptyList(),
			genericSelectors = emptyList(),
			removedParams = emptyList(),
			isCustomCssApplied = false,
		)

		// When
		val actualFallback = HtmlModificationStore.findForTargetOrHost("news.example.com/other", "news.example.com")

		// Then
		assertNotNull(actualFallback)
		assertEquals("news.example.com/article", actualFallback!!.target)
	}

	@Test
	fun findForTargetOrHost_largeSsrHtmlFollowedByEmptyApiFloodAndPartialFragment_preservesFullDocument() {
		// Given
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
		repeat(60) { idx ->
			HtmlModificationStore.record(
				target = "www.reddit.com/svc/shreddit/events/${idx + 1}",
				host = "www.reddit.com",
				url = "https://www.reddit.com/svc/shreddit/events/${idx + 1}",
				originalHtml = "",
				domainSelectors = emptyList(),
				genericSelectors = emptyList(),
				removedParams = listOf("utm_source"),
				isCustomCssApplied = false,
				ts = 2000L + idx,
			)
		}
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

		// When
		val actualExact = HtmlModificationStore.findForTargetOrHost("www.reddit.com/r/OpenAI/comments/123/?tl=ru", "www.reddit.com")
		val actualHostFallback = HtmlModificationStore.findForTargetOrHost("www.reddit.com/r/OpenAI/other", "www.reddit.com")
		val actualApiWithHtml = HtmlModificationStore.findForTargetOrHost("www.reddit.com/svc/shreddit/events/5", "www.reddit.com")

		// Then
		assertNotNull(actualExact)
		assertTrue(actualExact!!.originalHtml.contains("<shreddit-ad-post>"))
		assertNotNull(actualHostFallback)
		assertTrue(actualHostFallback!!.originalHtml.contains("<shreddit-ad-post>"))
		assertNotNull(actualApiWithHtml)
		assertEquals(listOf("utm_source"), actualApiWithHtml!!.removedParams)
		assertTrue(actualApiWithHtml.originalHtml.contains("<shreddit-ad-post>"))
	}
}
