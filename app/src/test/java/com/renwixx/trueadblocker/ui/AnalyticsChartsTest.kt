package com.renwixx.trueadblocker.ui

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalyticsChartsTest {
	@Test
	fun formatChartHourLabel_utcAndOffsetTimeZones_formatsLocalHour() {
		// Given
		val utc = TimeZone.getTimeZone("UTC")
		val msk = TimeZone.getTimeZone("GMT+03:00")

		// When
		val actualUtc = formatChartHourLabel(13L, utc)
		val actualMsk = formatChartHourLabel(13L, msk)

		// Then
		assertEquals("13:00", actualUtc)
		assertEquals("16:00", actualMsk)
	}

	@Test
	fun formatChartHourRange_middayHour_returnsOneHourRange() {
		// Given
		val utc = TimeZone.getTimeZone("UTC")

		// When
		val actualRange = formatChartHourRange(13L, utc)

		// Then
		assertEquals("13:00 – 14:00", actualRange)
	}

	@Test
	fun formatChartHourRange_lastHourOfDay_wrapsMidnight() {
		// Given
		val utc = TimeZone.getTimeZone("UTC")

		// When
		val actualRange = formatChartHourRange(23L, utc)

		// Then
		assertEquals("23:00 – 00:00", actualRange)
	}
}
