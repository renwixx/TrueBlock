package com.renwixx.trueadblocker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.renwixx.trueadblocker.data.DailyBucket
import com.renwixx.trueadblocker.data.HourlyBucket
import com.renwixx.trueadblocker.ui.theme.LocalMutedTextColor
import com.renwixx.trueadblocker.ui.theme.MonoTabular
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource


internal fun formatChartHourLabel(hourEpoch: Long, tz: TimeZone = TimeZone.getDefault()): String {
	val cal = Calendar.getInstance(tz)
	cal.timeInMillis = hourEpoch * 3_600_000L
	return "%02d:00".format(Locale.US, cal.get(Calendar.HOUR_OF_DAY))
}

internal fun formatChartHourRange(hourEpoch: Long, tz: TimeZone = TimeZone.getDefault()): String {
	return "${formatChartHourLabel(hourEpoch, tz)} – ${formatChartHourLabel(hourEpoch + 1L, tz)}"
}


@Composable
internal fun DailyStackedBarChart(
	buckets: List<DailyBucket>,
	daysCount: Int,
	blockedColor: Color,
	allowedColor: Color,
	fmt: NumberFormat,
	selectedDayEpoch: Long?,
	onSelectDayEpoch: (Long?) -> Unit,
) {
	val nowDay = remember(buckets) { System.currentTimeMillis() / 86_400_000L }
	val startDay = nowDay - (daysCount - 1).toLong()
	val byDay = remember(buckets) { buckets.associateBy { it.dayEpoch } }
	val series = remember(byDay, startDay, daysCount) {
		List(daysCount) { idx ->
			val d = startDay + idx
			byDay[d] ?: DailyBucket(d, 0L, 0L)
		}
	}
	val peak = series.maxOfOrNull { it.blockedCount + it.allowedCount }?.coerceAtLeast(1L) ?: 1L
	val emptyBarColor = MaterialTheme.colorScheme.outline
	val highlightSlotColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
	val dateFmt = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }

	val selectedIdx = remember(selectedDayEpoch, series) {
		if (selectedDayEpoch == null) null else series.indexOfFirst { it.dayEpoch == selectedDayEpoch }.takeIf { it >= 0 }
	}

	val axisTickIndices = remember(daysCount) {
		if (daysCount <= 7) listOf(0, 2, 4, 6) else listOf(0, 6, 12, 18, 24, 29)
	}
	val axisLabels = remember(series, axisTickIndices) {
		axisTickIndices.map { idx ->
			val safeIdx = idx.coerceIn(0, series.lastIndex)
			dateFmt.format(Date(series[safeIdx].dayEpoch * 86_400_000L + 43_200_000L))
		}
	}

	Column(modifier = Modifier.fillMaxWidth()) {
		Row(
			horizontalArrangement = Arrangement.SpaceBetween,
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier.fillMaxWidth(),
		) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(blockedColor))
				Spacer(Modifier.width(5.dp))
				Text(stringResource(R.string.chart_filtered_line), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
				Spacer(Modifier.width(12.dp))
				Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(allowedColor))
				Spacer(Modifier.width(5.dp))
				Text(stringResource(R.string.chart_allowed_line), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
			Text(
				"${stringResource(R.string.chart_peak_per_hr)}: ${fmt.format(peak)}/${stringResource(R.string.day_short)}",
				fontSize = 11.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}

		Spacer(Modifier.height(8.dp))

		val picked = selectedIdx?.let { series.getOrNull(it) }
		if (picked != null) {
			val total = picked.blockedCount + picked.allowedCount
			val pct = if (total > 0L) (picked.blockedCount * 100.0 / total.toDouble()) else 0.0
			val dayLabel = dateFmt.format(Date(picked.dayEpoch * 86_400_000L + 43_200_000L))
			Row(
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.SpaceBetween,
				modifier = Modifier
					.fillMaxWidth()
					.clip(RoundedCornerShape(10.dp))
					.background(MaterialTheme.colorScheme.background)
					.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
					.padding(horizontal = 10.dp, vertical = 7.dp),
			) {
				Column(modifier = Modifier.weight(1f)) {
					Text(
						text = dayLabel,
						fontSize = 11.5.sp,
						fontWeight = FontWeight.Bold,
						color = MaterialTheme.colorScheme.onSurface,
					)
					Spacer(Modifier.height(2.dp))
					Text(
						text = "${stringResource(R.string.chart_total_line)}: ${fmt.format(total)} • ${stringResource(R.string.chart_filtered_line)}: ${fmt.format(picked.blockedCount)} (%.0f%%) • ${stringResource(R.string.chart_allowed_line)}: ${fmt.format(picked.allowedCount)}".format(Locale.US, pct),
						fontSize = 11.sp,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
				}
				IconButton(
					onClick = { onSelectDayEpoch(null) },
					modifier = Modifier.size(26.dp),
				) {
					Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(15.dp))
				}
			}
			Spacer(Modifier.height(8.dp))
		} else {
			Text(
				text = stringResource(R.string.chart_tap_hint),
				fontSize = 10.5.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
			Spacer(Modifier.height(6.dp))
		}

		val gridLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
		Canvas(
			modifier = Modifier
				.fillMaxWidth()
				.height(176.dp)
				.pointerInput(series, selectedDayEpoch) {
					detectTapGestures { offset ->
						val slotW = (size.width.toFloat() / series.size.toFloat()).coerceAtLeast(1f)
						val idx = (offset.x / slotW).toInt().coerceIn(0, series.lastIndex)
						val nextEpoch = series[idx].dayEpoch
						onSelectDayEpoch(if (selectedDayEpoch == nextEpoch) null else nextEpoch)
					}
				}
				.pointerInput(series, selectedDayEpoch) {
					detectHorizontalDragGestures { change, _ ->
						val slotW = (size.width.toFloat() / series.size.toFloat()).coerceAtLeast(1f)
						val idx = (change.position.x / slotW).toInt().coerceIn(0, series.lastIndex)
						val nextEpoch = series[idx].dayEpoch
						if (selectedDayEpoch != nextEpoch)
							onSelectDayEpoch(nextEpoch)
					}
				},
		) {
			val slotW = size.width / series.size.toFloat()
			val barW = (slotW * 0.62f).coerceAtLeast(3f)
			val cornerR = CornerRadius(2.dp.toPx(), 2.dp.toPx())
			val chartH = size.height - 4.dp.toPx()

			for (step in 1..3) {
				val gy = chartH * (step / 4f)
				drawLine(gridLineColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx())
			}
			drawLine(gridLineColor, Offset(0f, chartH), Offset(size.width, chartH), strokeWidth = 1.dp.toPx())

			for (i in series.indices) {
				val b = series[i]
				val tot = b.blockedCount + b.allowedCount
				val x = i * slotW + (slotW - barW) / 2f
				val isSelected = selectedIdx == i
				val alpha = if (selectedIdx == null || isSelected) 1f else 0.34f

				if (isSelected) {
					drawRoundRect(
						color = highlightSlotColor,
						topLeft = Offset(i * slotW, 0f),
						size = Size(slotW, size.height),
						cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
					)
				}

				if (tot == 0L) {
					drawRoundRect(
						color = emptyBarColor.copy(alpha = alpha),
						topLeft = Offset(x, chartH - 2.dp.toPx()),
						size = Size(barW, 2.dp.toPx()),
						cornerRadius = cornerR,
					)
					continue
				}

				val totalH = ((tot.toFloat() / peak.toFloat()) * (chartH - 4.dp.toPx())).coerceAtLeast(3.dp.toPx())
				val blockedH = (b.blockedCount.toFloat() / tot.toFloat()) * totalH
				val allowedH = totalH - blockedH

				if (allowedH > 0.5f) {
					drawRoundRect(
						color = allowedColor.copy(alpha = 0.72f * alpha),
						topLeft = Offset(x, chartH - totalH),
						size = Size(barW, allowedH.coerceAtLeast(2.dp.toPx())),
						cornerRadius = cornerR,
					)
				}
				if (blockedH > 0.5f) {
					drawRoundRect(
						color = blockedColor.copy(alpha = alpha),
						topLeft = Offset(x, chartH - blockedH),
						size = Size(barW, blockedH.coerceAtLeast(2.dp.toPx())),
						cornerRadius = cornerR,
					)
				}
			}
		}

		Spacer(Modifier.height(6.dp))
		Row(
			horizontalArrangement = Arrangement.SpaceBetween,
			modifier = Modifier.fillMaxWidth(),
		) {
			for (lbl in axisLabels) {
				Text(lbl, style = MonoTabular, fontSize = 10.sp, color = LocalMutedTextColor.current, maxLines = 1, softWrap = false)
			}
		}
	}
}


@Composable
internal fun CompactKpiCell(
	title: String,
	value: String,
	valueColor: Color,
	modifier: Modifier = Modifier,
) {
	Column(
		horizontalAlignment = Alignment.CenterHorizontally,
		modifier = modifier.padding(horizontal = 8.dp),
	) {
		Text(
			text = value,
			style = MonoTabular,
			fontSize = 15.sp,
			fontWeight = FontWeight.SemiBold,
			color = valueColor,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
		Spacer(Modifier.height(2.dp))
		Text(
			text = title,
			fontSize = 11.sp,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
}

@Composable
internal fun SectionContainer(
	title: String,
	isCollapsible: Boolean = false,
	isExpanded: Boolean = true,
	countBadge: String = "",
	onToggleExpand: (() -> Unit)? = null,
	trailing: (@Composable () -> Unit)? = null,
	content: @Composable () -> Unit,
) {
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(12.dp))
			.background(MaterialTheme.colorScheme.surface)
			.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
			.padding(16.dp),
	) {
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.then(
					if (isCollapsible && onToggleExpand != null) {
						Modifier
							.clip(RoundedCornerShape(8.dp))
							.clickable(onClick = onToggleExpand)
					} else {
						Modifier
					}
				),
		) {
			Text(
				text = title,
				fontWeight = FontWeight.SemiBold,
				fontSize = 14.sp,
				maxLines = 2,
				overflow = TextOverflow.Ellipsis,
				modifier = Modifier.weight(1f),
			)
			if (countBadge.isNotEmpty()) {
				Spacer(Modifier.width(8.dp))
				Text(
					text = countBadge,
					style = MonoTabular,
					fontSize = 12.sp,
					color = LocalMutedTextColor.current,
					maxLines = 1,
					softWrap = false,
				)
			}
			if (trailing != null && isExpanded) {
				Spacer(Modifier.width(8.dp))
				trailing.invoke()
			}
			if (isCollapsible) {
				Spacer(Modifier.width(4.dp))
				Icon(
					imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
					contentDescription = null,
					tint = LocalMutedTextColor.current,
					modifier = Modifier.size(20.dp),
				)
			}
		}
		if (isCollapsible) {
			AnimatedVisibility(visible = isExpanded) {
				Column(modifier = Modifier.fillMaxWidth()) {
					Spacer(Modifier.height(12.dp))
					content()
				}
			}
		} else {
			Spacer(Modifier.height(12.dp))
			content()
		}
	}
}

@Composable
internal fun HourlyStackedBarChart(
	buckets: List<HourlyBucket>,
	blockedColor: Color,
	allowedColor: Color,
	fmt: NumberFormat,
	selectedHourEpoch: Long?,
	onSelectHourEpoch: (Long?) -> Unit,
) {
	val nowHour = remember(buckets) { System.currentTimeMillis() / 3_600_000L }
	val startHour = nowHour - 23L
	val byHour = remember(buckets) { buckets.associateBy { it.hourEpoch } }
	val series = remember(byHour, startHour) {
		List(24) { idx ->
			val h = startHour + idx
			byHour[h] ?: HourlyBucket(h, 0L, 0L)
		}
	}
	val peak = series.maxOfOrNull { it.blockedCount + it.allowedCount }?.coerceAtLeast(1L) ?: 1L
	val emptyBarColor = MaterialTheme.colorScheme.outline
	val highlightSlotColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

	val selectedIdx = remember(selectedHourEpoch, series) {
		if (selectedHourEpoch == null) null else series.indexOfFirst { it.hourEpoch == selectedHourEpoch }.takeIf { it >= 0 }
	}

	val axisTickIndices = remember { listOf(0, 4, 8, 12, 16, 20, 23) }
	val axisLabels = remember(series) {
		axisTickIndices.map { idx -> formatChartHourLabel(series[idx].hourEpoch) }
	}

	Column(modifier = Modifier.fillMaxWidth()) {
		Row(
			horizontalArrangement = Arrangement.SpaceBetween,
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier.fillMaxWidth(),
		) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(blockedColor))
				Spacer(Modifier.width(5.dp))
				Text(stringResource(R.string.chart_filtered_line), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
				Spacer(Modifier.width(12.dp))
				Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(allowedColor))
				Spacer(Modifier.width(5.dp))
				Text(stringResource(R.string.chart_allowed_line), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
			Text(
				"${stringResource(R.string.chart_peak_per_hr)}: ${fmt.format(peak)} ${stringResource(R.string.chart_per_hr_suffix)}",
				fontSize = 11.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}

		Spacer(Modifier.height(8.dp))

		val sel = selectedIdx?.let { series.getOrNull(it) }
		if (sel != null) {
			val selTot = sel.blockedCount + sel.allowedCount
			val selPct = if (selTot > 0L) (sel.blockedCount * 100.0 / selTot.toDouble()) else 0.0
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier
					.fillMaxWidth()
					.clip(RoundedCornerShape(8.dp))
					.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
					.padding(horizontal = 10.dp, vertical = 6.dp),
			) {
				Text(
					text = formatChartHourRange(sel.hourEpoch),
					fontSize = 11.5.sp,
					fontWeight = FontWeight.Bold,
				)
				Spacer(Modifier.width(10.dp))
				Text(
					text = "${stringResource(R.string.chart_total_line)}: ${fmt.format(selTot)}",
					fontSize = 11.5.sp,
					fontWeight = FontWeight.SemiBold,
					color = allowedColor,
				)
				Spacer(Modifier.width(10.dp))
				Text(
					text = "${stringResource(R.string.chart_filtered_line)}: ${fmt.format(sel.blockedCount)} (%.0f%%)".format(Locale.US, selPct),
					fontSize = 11.5.sp,
					fontWeight = FontWeight.SemiBold,
					color = blockedColor,
					modifier = Modifier.weight(1f),
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				Icon(
					imageVector = Icons.Default.Close,
					contentDescription = stringResource(R.string.close),
					modifier = Modifier
						.size(16.dp)
						.clickable { onSelectHourEpoch(null) },
					tint = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			}
		} else {
			Text(
				text = stringResource(R.string.chart_tap_hint),
				fontSize = 10.5.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
			)
		}

		Spacer(Modifier.height(8.dp))

		val gridLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
		Canvas(
			modifier = Modifier
				.fillMaxWidth()
				.height(176.dp)
				.pointerInput(series, selectedHourEpoch) {
					fun xToIndex(x: Float): Int {
						val slotW = (size.width / series.size.toFloat()).coerceAtLeast(1f)
						return (x / slotW).toInt().coerceIn(0, series.lastIndex)
					}
					detectTapGestures { offset ->
						val idx = xToIndex(offset.x)
						val nextEpoch = series[idx].hourEpoch
						onSelectHourEpoch(if (selectedHourEpoch == nextEpoch) null else nextEpoch)
					}
				}
				.pointerInput(series, selectedHourEpoch) {
					fun xToIndex(x: Float): Int {
						val slotW = (size.width / series.size.toFloat()).coerceAtLeast(1f)
						return (x / slotW).toInt().coerceIn(0, series.lastIndex)
					}
					detectHorizontalDragGestures { change, _ ->
						change.consume()
						val idx = xToIndex(change.position.x)
						val nextEpoch = series[idx].hourEpoch
						if (selectedHourEpoch != nextEpoch)
							onSelectHourEpoch(nextEpoch)
					}
				},
		) {
			val count = series.size
			val slotW = size.width / count.toFloat()
			val barW = (slotW * 0.64f).coerceAtLeast(3f)
			val padX = (slotW - barW) / 2f
			val maxH = size.height - 4.dp.toPx()
			val barCorner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
			val curSel = selectedIdx

			for (step in 1..3) {
				val gy = maxH * (step / 4f)
				drawLine(gridLineColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx())
			}
			drawLine(gridLineColor, Offset(0f, maxH), Offset(size.width, maxH), strokeWidth = 1.dp.toPx())

			for (i in 0 until count) {
				val isSelected = curSel == i
				val alphaScale = if (curSel == null || isSelected) 1f else 0.36f
				val slotX = i * slotW
				if (isSelected) {
					drawRoundRect(
						color = highlightSlotColor,
						topLeft = Offset(slotX, 0f),
						size = Size(slotW, size.height),
						cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
					)
				}

				val b = series[i]
				val tot = b.blockedCount + b.allowedCount
				val x = slotX + padX
				if (tot <= 0L) {
					drawRoundRect(
						color = emptyBarColor.copy(alpha = alphaScale),
						topLeft = Offset(x, maxH - 2.dp.toPx()),
						size = Size(barW, 2.dp.toPx()),
						cornerRadius = barCorner,
					)
					continue
				}

				val totalBarH = ((tot.toFloat() / peak.toFloat()) * (maxH - 4.dp.toPx())).coerceAtLeast(3.dp.toPx())
				val blockedH = (b.blockedCount.toFloat() / tot.toFloat()) * totalBarH
				val allowedH = totalBarH - blockedH

				if (allowedH > 0.5f) {
					drawRoundRect(
						color = allowedColor.copy(alpha = 0.72f * alphaScale),
						topLeft = Offset(x, maxH - totalBarH),
						size = Size(barW, allowedH),
						cornerRadius = barCorner,
					)
				}
				if (blockedH > 0.5f) {
					drawRoundRect(
						color = blockedColor.copy(alpha = alphaScale),
						topLeft = Offset(x, maxH - blockedH),
						size = Size(barW, blockedH),
						cornerRadius = barCorner,
					)
				}
			}
		}

		Spacer(Modifier.height(6.dp))
		Row(
			horizontalArrangement = Arrangement.SpaceBetween,
			modifier = Modifier.fillMaxWidth(),
		) {
			for (lbl in axisLabels) {
				Text(lbl, style = MonoTabular, fontSize = 10.sp, color = LocalMutedTextColor.current, maxLines = 1)
			}
		}
	}
}
