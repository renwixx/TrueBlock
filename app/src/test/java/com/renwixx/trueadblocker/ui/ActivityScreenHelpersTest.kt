package com.renwixx.trueadblocker.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityScreenHelpersTest {
	@Test
	fun shortenUrlForDisplay_hostWithoutSlash_returnsHostUnchanged() {
		// Given / When
		val actual = shortenUrlForDisplay("example.com")

		// Then
		assertEquals("example.com", actual)
	}

	@Test
	fun shortenUrlForDisplay_rootPath_returnsHostWithTrailingSlash() {
		// Given / When
		val actual = shortenUrlForDisplay("example.com/")

		// Then
		assertEquals("example.com/", actual)
	}

	@Test
	fun shortenUrlForDisplay_shortPathWithoutQuery_returnsUnchanged() {
		// Given / When
		val actual = shortenUrlForDisplay("example.com/short")

		// Then
		assertEquals("example.com/short", actual)
	}

	@Test
	fun shortenUrlForDisplay_shortTwoSegmentPathWithQuery_replacesQueryWithEllipsis() {
		// Given / When
		val actual = shortenUrlForDisplay("example.com/a/b?k=1")

		// Then
		assertEquals("example.com/a/b?…", actual)
	}

	@Test
	fun shortenUrlForDisplay_deepPathWithQuery_collapsesMiddleSegmentsAndQuery() {
		// Given
		val url = "cdn.example.com/api/v2/users/42/items?token=secret&page=3"

		// When
		val actual = shortenUrlForDisplay(url)

		// Then
		assertEquals("cdn.example.com/api/…/items?…", actual)
	}

	@Test
	fun shortenUrlForDisplay_longSingleSegment_truncatesAt28Characters() {
		// Given
		val url = "example.com/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"

		// When
		val actual = shortenUrlForDisplay(url)

		// Then
		assertEquals("example.com/aaaaaaaaaaaaaaaaaaaaaaaaaaaa…", actual)
	}

	@Test
	fun shortenUrlForDisplay_twoLongSegments_truncatesFirstAt16AndLastAt24Characters() {
		// Given
		val url = "example.com/xxxxxxxxxxxxxxxxxxxxxxxxx/yyyyyyyyyyyyyyyyyyyyyyyyyyyyyy"

		// When
		val actual = shortenUrlForDisplay(url)

		// Then
		assertEquals("example.com/xxxxxxxxxxxxxxxx/yyyyyyyyyyyyyyyyyyyyyyyy", actual)
	}

	@Test
	fun formatResponseTypeBadge_fileWithExtension_returnsUppercaseExtension() {
		// Given / When
		val actual = formatResponseTypeBadge("file", "pdf")

		// Then
		assertEquals(".PDF", actual)
	}

	@Test
	fun formatResponseTypeBadge_mediaFileDefaultAndEmpty_returnsExpectedBadges() {
		// Given / When
		val actualImageWithExt = formatResponseTypeBadge("image", "webp")
		val actualVideoNoExt = formatResponseTypeBadge("video", "")
		val actualAudioWithExt = formatResponseTypeBadge("audio", "mp3")
		val actualFileNoExt = formatResponseTypeBadge("file", "")
		val actualDefault = formatResponseTypeBadge("default", "")
		val actualEmpty = formatResponseTypeBadge("", "")

		// Then
		assertEquals("IMG.WEBP", actualImageWithExt)
		assertEquals("VID", actualVideoNoExt)
		assertEquals("AUD.MP3", actualAudioWithExt)
		assertEquals("FILE", actualFileNoExt)
		assertEquals("TEXT/API", actualDefault)
		assertEquals("", actualEmpty)
	}

	@Test
	fun formatRelativeTime_futureOrUnder5Seconds_returnsJustNow() {
		// Given
		val nowMs = 1_700_000_000_000L

		// When
		val actualFuture = formatRelativeTime(nowMs + 10_000L, nowMs)
		val actualRecent = formatRelativeTime(nowMs - 4_000L, nowMs)

		// Then
		assertEquals("just now", actualFuture)
		assertEquals("just now", actualRecent)
	}

	@Test
	fun formatRelativeTime_secondsRange_returnsSecondsAgo() {
		// Given
		val nowMs = 1_700_000_000_000L

		// When
		val actualLowerBound = formatRelativeTime(nowMs - 5_000L, nowMs)
		val actualUpperBound = formatRelativeTime(nowMs - 59_000L, nowMs)

		// Then
		assertEquals("5s ago", actualLowerBound)
		assertEquals("59s ago", actualUpperBound)
	}

	@Test
	fun formatRelativeTime_minutesRange_returnsMinutesAgo() {
		// Given
		val nowMs = 1_700_000_000_000L

		// When
		val actualLowerBound = formatRelativeTime(nowMs - 60_000L, nowMs)
		val actualUpperBound = formatRelativeTime(nowMs - 3_540_000L, nowMs)

		// Then
		assertEquals("1m ago", actualLowerBound)
		assertEquals("59m ago", actualUpperBound)
	}

	@Test
	fun formatRelativeTime_hoursRange_returnsHoursAgo() {
		// Given
		val nowMs = 1_700_000_000_000L

		// When
		val actualLowerBound = formatRelativeTime(nowMs - 3_600_000L, nowMs)
		val actualUpperBound = formatRelativeTime(nowMs - 82_800_000L, nowMs)

		// Then
		assertEquals("1h ago", actualLowerBound)
		assertEquals("23h ago", actualUpperBound)
	}

	@Test
	fun formatRelativeTime_daysRange_returnsDaysAgo() {
		// Given
		val nowMs = 1_700_000_000_000L

		// When
		val actualLowerBound = formatRelativeTime(nowMs - 86_400_000L, nowMs)
		val actualMultipleDays = formatRelativeTime(nowMs - 432_000_000L, nowMs)

		// Then
		assertEquals("1d ago", actualLowerBound)
		assertEquals("5d ago", actualMultipleDays)
	}
}
