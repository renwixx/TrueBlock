package com.renwixx.trueadblocker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val MonoTabular = TextStyle(
	fontFamily = FontFamily.Monospace,
	fontFeatureSettings = "tnum",
)

val TabularSans = TextStyle(
	fontFamily = FontFamily.Default,
	fontFeatureSettings = "tnum",
)

val Typography = Typography(
	titleLarge = TextStyle(
		fontFamily = FontFamily.Default,
		fontWeight = FontWeight.SemiBold,
		fontSize = 20.sp,
		lineHeight = 26.sp,
	),
	titleMedium = TextStyle(
		fontFamily = FontFamily.Default,
		fontWeight = FontWeight.Medium,
		fontSize = 15.sp,
		lineHeight = 20.sp,
	),
	bodyLarge = TextStyle(
		fontFamily = FontFamily.Default,
		fontWeight = FontWeight.Normal,
		fontSize = 15.sp,
		lineHeight = 21.sp,
	),
	bodyMedium = TextStyle(
		fontFamily = FontFamily.Default,
		fontWeight = FontWeight.Normal,
		fontSize = 13.5.sp,
		lineHeight = 19.sp,
	),
	labelMedium = TextStyle(
		fontFamily = FontFamily.Default,
		fontWeight = FontWeight.Medium,
		fontSize = 12.sp,
		lineHeight = 16.sp,
	),
	labelSmall = TextStyle(
		fontFamily = FontFamily.Monospace,
		fontWeight = FontWeight.Normal,
		fontSize = 11.sp,
		lineHeight = 15.sp,
		fontFeatureSettings = "tnum",
	),
)
