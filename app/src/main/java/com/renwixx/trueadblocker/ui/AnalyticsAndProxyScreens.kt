package com.renwixx.trueadblocker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.renwixx.trueadblocker.data.BLOCKED_DNS_NODATA
import com.renwixx.trueadblocker.data.BLOCKED_DNS_NXDOMAIN
import com.renwixx.trueadblocker.data.BLOCKED_DNS_ZERO_IP
import com.renwixx.trueadblocker.data.DailyBucket
import com.renwixx.trueadblocker.data.HourlyBucket
import com.renwixx.trueadblocker.data.L3_MODE_ALWAYS
import com.renwixx.trueadblocker.data.L3_MODE_AUTO
import com.renwixx.trueadblocker.data.L3_MODE_OFF
import com.renwixx.trueadblocker.data.ProxyProfile
import com.renwixx.trueadblocker.net.CertAuthority
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import com.renwixx.trueadblocker.ui.theme.LocalMutedTextColor
import com.renwixx.trueadblocker.ui.theme.MonoTabular
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import com.renwixx.trueadblocker.ui.theme.TabularSans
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
import androidx.compose.ui.platform.LocalContext

internal fun formatChartHourLabel(hourEpoch: Long, tz: TimeZone = TimeZone.getDefault()): String {
	val cal = Calendar.getInstance(tz)
	cal.timeInMillis = hourEpoch * 3_600_000L
	return "%02d:00".format(Locale.US, cal.get(Calendar.HOUR_OF_DAY))
}

internal fun formatChartHourRange(hourEpoch: Long, tz: TimeZone = TimeZone.getDefault()): String {
	return "${formatChartHourLabel(hourEpoch, tz)} – ${formatChartHourLabel(hourEpoch + 1L, tz)}"
}

@Composable
fun AnalyticsScreen(
	vm: MainViewModel,
	onOpenAppActivity: (String) -> Unit = {},
	onOpenDomainActivity: (String) -> Unit = {},
) {
	val ctx = LocalContext.current
	val totalReq by vm.totalRequests.collectAsState()
	val totalBlocked by vm.totalBlocked.collectAsState()
	val totalCname by vm.totalCnameUncloaked.collectAsState()
	val totalParams by vm.totalTrackerParamsRemoved.collectAsState()
	val topParams by vm.topTrackerParams.collectAsState()
	val hourly by vm.hourlyBuckets.collectAsState()
	val daily by vm.dailyBuckets.collectAsState()
	val aFilter by vm.analyticsFilter.collectAsState()
	val scopeSummary by vm.analyticsScopeSummary.collectAsState()
	val loggedApps by vm.loggedApps.collectAsState()
	val topApps by vm.topAppsBreakdown.collectAsState()
	val topDomains by vm.topDomainsBreakdown.collectAsState()
	val topRuleSources by vm.topRuleSources.collectAsState()
	val collapsedSections by vm.collapsedAnalyticsSections.collectAsState()
	val cfg by vm.config.collectAsState()
	val labelRev by vm.labelRevision.collectAsState()
	val accent = MaterialTheme.colorScheme.primary

	val allCollapsibleKeys = remember {
		setOf("chart", "top_apps", "top_domains", "rule_sources", "stripped_params")
	}
	val areAllCollapsed = allCollapsibleKeys.all { collapsedSections.contains(it) }

	var isParamEditorOpen by remember { mutableStateOf(false) }
	var isChartAppPickerOpen by remember { mutableStateOf(false) }
	var isExcludeAppsOpen by remember { mutableStateOf(false) }
	var appSearchQuery by remember { mutableStateOf("") }
	var isInitialLoaded by remember { mutableStateOf(false) }

	LaunchedEffect(totalReq) {
		if (!isInitialLoaded) {
			isInitialLoaded = true
			vm.refreshAnalytics()
		} else {
			delay(2500L)
			vm.refreshAnalytics()
		}
	}

	val isDailyMode = aFilter.periodHours >= ANALYTICS_PERIOD_7D
	val selDay = aFilter.selectedDayEpoch
	val selHour = aFilter.selectedHourEpoch
	val isTimeSliceActive = if (isDailyMode) selDay != null else selHour != null
	val sliceDateFmt = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }
	val activeSliceLabel = remember(isDailyMode, selHour, selDay) {
		when {
			isDailyMode && selDay != null -> sliceDateFmt.format(Date(selDay * 86_400_000L + 43_200_000L))
			!isDailyMode && selHour != null -> formatChartHourRange(selHour)
			else -> ""
		}
	}
	val isUnfilteredAllTime = aFilter.periodHours == ANALYTICS_PERIOD_ALL && aFilter.appPkg.isEmpty() && aFilter.excludedApps.isEmpty() && !isTimeSliceActive
	val dispReq = if (isUnfilteredAllTime) totalReq else scopeSummary.totalRequests
	val dispBlocked = if (isUnfilteredAllTime) totalBlocked else scopeSummary.totalBlocked
	val dispAllowed = (dispReq - dispBlocked).coerceAtLeast(0L)
	val globalBlockedForShare = if (aFilter.periodHours == ANALYTICS_PERIOD_ALL && !isTimeSliceActive) {
		totalBlocked.coerceAtLeast(1L)
	} else {
		scopeSummary.globalTotalBlocked.coerceAtLeast(1L)
	}
	val blockRatio = if (dispReq > 0L) (dispBlocked.toDouble() * 100.0 / dispReq.toDouble()) else 0.0
	val rawGlobalRatio = if (scopeSummary.globalTotalRequests > 0L) {
		(scopeSummary.globalTotalBlocked.toDouble() * 100.0 / scopeSummary.globalTotalRequests.toDouble())
	} else {
		0.0
	}
	val fmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
	val chartFilterLabel = remember(aFilter.appPkg, labelRev, ctx.getString(R.string.all_apps)) {
		if (aFilter.appPkg.isEmpty()) ctx.getString(R.string.all_apps) else vm.appLabelFast(aFilter.appPkg)
	}

	val sortedTopApps = remember(topApps, aFilter.appSortMode, appSearchQuery, labelRev) {
		val q = appSearchQuery.trim().lowercase()
		val filtered = if (q.isEmpty()) {
			topApps
		} else {
			topApps.filter { row ->
				row.appPkg.lowercase().contains(q) || vm.appLabelFast(row.appPkg).lowercase().contains(q)
			}
		}
		when (aFilter.appSortMode) {
			ANALYTICS_SORT_RATE -> filtered.sortedWith(
				compareByDescending<com.renwixx.trueadblocker.data.AppTrafficRow> { it.totalHits >= 10L }
					.thenByDescending { if (it.totalHits > 0L) it.blockedHits.toDouble() / it.totalHits.toDouble() else 0.0 }
					.thenByDescending { it.blockedHits }
			)
			ANALYTICS_SORT_TOTAL -> filtered.sortedByDescending { it.totalHits }
			ANALYTICS_SORT_ALLOWED -> filtered.sortedByDescending { (it.totalHits - it.blockedHits).coerceAtLeast(0L) }
			else -> filtered.sortedWith(
				compareByDescending<com.renwixx.trueadblocker.data.AppTrafficRow> { it.blockedHits }
					.thenByDescending { it.totalHits }
			)
		}
	}

	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(title = stringResource(R.string.analytics_title)) {
			IconButton(
				onClick = { vm.setAllAnalyticsSectionsCollapsed(allCollapsibleKeys, !areAllCollapsed) },
			) {
				Icon(
					imageVector = if (areAllCollapsed) Icons.Default.UnfoldMore else Icons.Default.UnfoldLess,
					contentDescription = null,
					modifier = Modifier.size(20.dp),
				)
			}
			IconButton(onClick = { vm.refreshAnalytics() }) {
				Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
			}
		}

		// Global Analytics Filter Bar (Period + App Scope)
		Row(
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.horizontalScroll(rememberScrollState())
				.padding(horizontal = 16.dp, vertical = 4.dp),
		) {
			FilterChip(
				selected = aFilter.periodHours == ANALYTICS_PERIOD_ALL,
				onClick = { vm.updateAnalyticsFilter { it.copy(periodHours = ANALYTICS_PERIOD_ALL, selectedHourEpoch = null, selectedDayEpoch = null) } },
				label = { Text(stringResource(R.string.period_all), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
			)
			FilterChip(
				selected = aFilter.periodHours == ANALYTICS_PERIOD_24H,
				onClick = { vm.updateAnalyticsFilter { it.copy(periodHours = ANALYTICS_PERIOD_24H, selectedHourEpoch = null, selectedDayEpoch = null) } },
				label = { Text("24${stringResource(R.string.hr_short)}", fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
			)
			FilterChip(
				selected = aFilter.periodHours == ANALYTICS_PERIOD_72H,
				onClick = { vm.updateAnalyticsFilter { it.copy(periodHours = ANALYTICS_PERIOD_72H, selectedHourEpoch = null, selectedDayEpoch = null) } },
				label = { Text("72${stringResource(R.string.hr_short)}", fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
			)
			FilterChip(
				selected = aFilter.periodHours == ANALYTICS_PERIOD_7D,
				onClick = { vm.updateAnalyticsFilter { it.copy(periodHours = ANALYTICS_PERIOD_7D, selectedHourEpoch = null, selectedDayEpoch = null) } },
				label = { Text("7${stringResource(R.string.day_short)}", fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
			)
			FilterChip(
				selected = aFilter.periodHours == ANALYTICS_PERIOD_30D,
				onClick = { vm.updateAnalyticsFilter { it.copy(periodHours = ANALYTICS_PERIOD_30D, selectedHourEpoch = null, selectedDayEpoch = null) } },
				label = { Text("30${stringResource(R.string.day_short)}", fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
			)
			FilterChip(
				selected = aFilter.appPkg.isNotEmpty(),
				onClick = { isChartAppPickerOpen = true },
				leadingIcon = {
					Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(14.dp))
				},
				label = {
					Text(
						text = chartFilterLabel,
						fontSize = 11.5.sp,
						maxLines = 1,
						softWrap = false,
						overflow = TextOverflow.Ellipsis,
						modifier = Modifier.widthIn(max = 140.dp),
					)
				},
			)
			if (aFilter.appPkg.isNotEmpty()) {
				FilterChip(
					selected = false,
					onClick = { vm.setAnalyticsAppFilter("") },
					label = { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_button), modifier = Modifier.size(14.dp)) },
				)
			} else {
				FilterChip(
					selected = aFilter.excludedApps.isNotEmpty(),
					onClick = { isExcludeAppsOpen = true },
					leadingIcon = {
						Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(14.dp))
					},
					label = {
						Text(
							text = if (aFilter.excludedApps.isEmpty()) stringResource(R.string.exclude_apps_chip) else "${stringResource(R.string.exclude_apps_chip)} (${aFilter.excludedApps.size})",
							fontSize = 11.5.sp,
							maxLines = 1,
							softWrap = false,
						)
					},
				)
			}
		}

		Column(
			modifier = Modifier
				.fillMaxSize()
				.verticalScroll(rememberScrollState())
				.padding(horizontal = 16.dp, vertical = 4.dp),
		) {
		if (aFilter.appPkg.isEmpty() && aFilter.excludedApps.isNotEmpty()) {
			val excludedNames = remember(aFilter.excludedApps, labelRev) {
				aFilter.excludedApps.take(3).joinToString(", ") { vm.appLabelFast(it) } +
					if (aFilter.excludedApps.size > 3) " +${aFilter.excludedApps.size - 3}" else ""
			}
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier
					.fillMaxWidth()
					.clip(RoundedCornerShape(12.dp))
					.background(accent.copy(alpha = 0.12f))
					.border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
					.padding(horizontal = 12.dp, vertical = 8.dp),
			) {
				Column(modifier = Modifier.weight(1f)) {
					Text(
						text = "${stringResource(R.string.what_if_rate_label)}: %.1f%% → %.1f%%".format(Locale.US, rawGlobalRatio, blockRatio),
						fontWeight = FontWeight.Bold,
						fontSize = 12.5.sp,
						color = accent,
					)
					Text(
						text = "${stringResource(R.string.excluded_prefix)}: $excludedNames (-${fmt.format(scopeSummary.excludedBlocked)} ${stringResource(R.string.blocked_label)})",
						fontSize = 11.sp,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						maxLines = 2,
						overflow = TextOverflow.Ellipsis,
					)
				}
				TextButton(onClick = { vm.clearAnalyticsExcludedApps() }) {
					Text(ctx.getString(R.string.clear_button), fontSize = 11.5.sp)
				}
			}
			Spacer(Modifier.height(10.dp))
		}
		if (aFilter.appPkg.isNotEmpty()) {
			val shareOfBlocks = if (scopeSummary.globalTotalBlocked > 0L) {
				(dispBlocked.toDouble() * 100.0 / scopeSummary.globalTotalBlocked.toDouble()).coerceIn(0.0, 100.0)
			} else {
				0.0
			}
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier
					.fillMaxWidth()
					.clip(RoundedCornerShape(12.dp))
					.background(ShieldAmber.copy(alpha = 0.12f))
					.border(1.dp, ShieldAmber.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
					.padding(horizontal = 12.dp, vertical = 8.dp),
			) {
				Column(modifier = Modifier.weight(1f)) {
					Text(
						text = "$chartFilterLabel • %.1f%% ${stringResource(R.string.share_of_all_blocks)}".format(Locale.US, shareOfBlocks),
						fontWeight = FontWeight.SemiBold,
						fontSize = 12.5.sp,
						color = ShieldAmber,
					)
					Text(
						text = "${fmt.format(dispBlocked)} / ${fmt.format(scopeSummary.globalTotalBlocked)} ${stringResource(R.string.blocked_label)}",
						fontSize = 11.sp,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
				}
				TextButton(onClick = { onOpenAppActivity(aFilter.appPkg) }) {
					Text(ctx.getString(R.string.nav_activity), fontSize = 11.5.sp)
				}
			}
			Spacer(Modifier.height(10.dp))
		}

		// Asymmetric instrumented KPI module: primary ratio card + 3-column secondary strip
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
				horizontalArrangement = Arrangement.SpaceBetween,
				modifier = Modifier.fillMaxWidth(),
			) {
				Text(
					text = stringResource(R.string.kpi_block_ratio),
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				Text(
					text = "${fmt.format(dispBlocked)} / ${fmt.format(dispReq)}",
					style = MonoTabular,
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			}
			Spacer(Modifier.height(6.dp))
			Row(
				verticalAlignment = Alignment.Bottom,
				horizontalArrangement = Arrangement.SpaceBetween,
				modifier = Modifier.fillMaxWidth(),
			) {
				Text(
					text = "%.1f%%".format(Locale.US, blockRatio),
					style = MonoTabular,
					fontSize = 28.sp,
					fontWeight = FontWeight.SemiBold,
					color = if (dispBlocked > 0L) ShieldRed else MaterialTheme.colorScheme.onSurface,
					maxLines = 1,
				)
				Column(horizontalAlignment = Alignment.End) {
					Text(
						text = fmt.format(dispReq),
						style = MonoTabular,
						fontSize = 16.sp,
						fontWeight = FontWeight.Medium,
						color = MaterialTheme.colorScheme.onSurface,
						maxLines = 1,
					)
					Text(
						text = stringResource(R.string.kpi_total_requests),
						fontSize = 11.sp,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						maxLines = 1,
					)
				}
			}
			Spacer(Modifier.height(10.dp))
			LinearProgressIndicator(
				progress = { (blockRatio / 100.0).toFloat().coerceIn(0f, 1f) },
				color = ShieldRed,
				trackColor = MaterialTheme.colorScheme.surfaceVariant,
				modifier = Modifier
					.fillMaxWidth()
					.height(4.dp)
					.clip(RoundedCornerShape(2.dp)),
			)
		}

		Spacer(Modifier.height(8.dp))

		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(12.dp))
				.background(MaterialTheme.colorScheme.surface)
				.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
				.padding(vertical = 12.dp),
		) {
			CompactKpiCell(
				title = stringResource(R.string.kpi_allowed),
				value = fmt.format(dispAllowed),
				valueColor = MaterialTheme.colorScheme.onSurface,
				modifier = Modifier.weight(1f),
			)
			Box(
				modifier = Modifier
					.width(1.dp)
					.height(28.dp)
					.background(MaterialTheme.colorScheme.outline),
			)
			CompactKpiCell(
				title = stringResource(R.string.kpi_tracker_params),
				value = fmt.format(totalParams),
				valueColor = if (cfg.isRemoveTrackParams) ShieldGreen else MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier
					.weight(1f)
					.clickable { isParamEditorOpen = true },
			)
			Box(
				modifier = Modifier
					.width(1.dp)
					.height(28.dp)
					.background(MaterialTheme.colorScheme.outline),
			)
			CompactKpiCell(
				title = stringResource(R.string.kpi_cname_uncloaked),
				value = fmt.format(totalCname),
				valueColor = if (cfg.isCnameUncloaking) accent else MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier.weight(1f),
			)
		}

		Spacer(Modifier.height(16.dp))

		SectionContainer(
			title = if (isDailyMode) {
				if (aFilter.periodHours == ANALYTICS_PERIOD_30D) stringResource(R.string.chart_title30d) else stringResource(R.string.chart_title7d)
			} else {
				stringResource(R.string.chart_title24h)
			},
			isCollapsible = true,
			isExpanded = !collapsedSections.contains("chart"),
			onToggleExpand = { vm.toggleAnalyticsSection("chart") },
			trailing = {
				FilterChip(
					selected = aFilter.appPkg.isNotEmpty(),
					onClick = { isChartAppPickerOpen = true },
					leadingIcon = {
						Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(14.dp))
					},
					label = {
						Text(
							text = chartFilterLabel,
							fontSize = 11.sp,
							maxLines = 1,
							softWrap = false,
							overflow = TextOverflow.Ellipsis,
							modifier = Modifier.widthIn(max = 136.dp),
						)
					},
				)
			},
		) {
			if (isDailyMode) {
				DailyStackedBarChart(
					buckets = daily,
					daysCount = if (aFilter.periodHours == ANALYTICS_PERIOD_30D) 30 else 7,
					blockedColor = ShieldRed,
					allowedColor = accent,
					fmt = fmt,
					selectedDayEpoch = aFilter.selectedDayEpoch,
					onSelectDayEpoch = { dayEpoch ->
						vm.updateAnalyticsFilter { it.copy(selectedDayEpoch = dayEpoch, selectedHourEpoch = null) }
					},
				)
			} else {
				HourlyStackedBarChart(
					buckets = hourly,
					blockedColor = ShieldRed,
					allowedColor = accent,
					fmt = fmt,
					selectedHourEpoch = aFilter.selectedHourEpoch,
					onSelectHourEpoch = { hourEpoch ->
						vm.updateAnalyticsFilter { it.copy(selectedHourEpoch = hourEpoch, selectedDayEpoch = null) }
					},
				)
			}
		}

		Spacer(Modifier.height(16.dp))

		SectionContainer(
			title = if (activeSliceLabel.isNotEmpty()) "${stringResource(R.string.top_apps_title)} • $activeSliceLabel" else stringResource(R.string.top_apps_title),
			isCollapsible = true,
			isExpanded = !collapsedSections.contains("top_apps"),
			countBadge = if (sortedTopApps.isNotEmpty()) sortedTopApps.size.toString() else "",
			onToggleExpand = { vm.toggleAnalyticsSection("top_apps") },
			trailing = if (isTimeSliceActive) {
				{
					IconButton(
						onClick = { vm.updateAnalyticsFilter { it.copy(selectedHourEpoch = null, selectedDayEpoch = null) } },
						modifier = Modifier.size(28.dp),
					) {
						Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_button), modifier = Modifier.size(16.dp))
					}
				}
			} else {
				null
			},
		) {
			if (topApps.isEmpty()) {
				Text(
					text = stringResource(R.string.top_apps_empty),
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			} else {
				Row(
					horizontalArrangement = Arrangement.spacedBy(6.dp),
					modifier = Modifier
						.fillMaxWidth()
						.horizontalScroll(rememberScrollState()),
				) {
					FilterChip(
						selected = aFilter.appSortMode == ANALYTICS_SORT_BLOCKED,
						onClick = { vm.updateAnalyticsFilter { it.copy(appSortMode = ANALYTICS_SORT_BLOCKED) } },
						label = { Text(stringResource(R.string.sort_most_blocked), fontSize = 11.sp, maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = aFilter.appSortMode == ANALYTICS_SORT_RATE,
						onClick = { vm.updateAnalyticsFilter { it.copy(appSortMode = ANALYTICS_SORT_RATE) } },
						label = { Text(stringResource(R.string.sort_block_rate), fontSize = 11.sp, maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = aFilter.appSortMode == ANALYTICS_SORT_TOTAL,
						onClick = { vm.updateAnalyticsFilter { it.copy(appSortMode = ANALYTICS_SORT_TOTAL) } },
						label = { Text(stringResource(R.string.sort_total), fontSize = 11.sp, maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = aFilter.appSortMode == ANALYTICS_SORT_ALLOWED,
						onClick = { vm.updateAnalyticsFilter { it.copy(appSortMode = ANALYTICS_SORT_ALLOWED) } },
						label = { Text(stringResource(R.string.sort_allowed), fontSize = 11.sp, maxLines = 1, softWrap = false) },
					)
				}
				if (topApps.size > 5) {
					Spacer(Modifier.height(6.dp))
					OutlinedTextField(
						value = appSearchQuery,
						onValueChange = { appSearchQuery = it },
						placeholder = { Text(stringResource(R.string.apps_search_hint), fontSize = 12.sp) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)
				}
				Spacer(Modifier.height(6.dp))
				Text(
					text = stringResource(R.string.top_apps_tap_hint),
					fontSize = 11.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				Spacer(Modifier.height(6.dp))
				for (row in sortedTopApps.take(25)) {
					val label = remember(row.appPkg, labelRev) { vm.appLabelFast(row.appPkg) }
					val isFw = cfg.firewallWifiApps.contains(row.appPkg) || cfg.firewallMobileApps.contains(row.appPkg)
					val isSelectedFilter = aFilter.appPkg == row.appPkg
					val isExcludedFromGlobal = aFilter.appPkg.isEmpty() && aFilter.excludedApps.contains(row.appPkg)
					val ratio = if (row.totalHits > 0L) (row.blockedHits.toFloat() / row.totalHits.toFloat()).coerceIn(0f, 1f) else 0f
					val appBlockPct = ratio * 100f
					val globalSharePct = if (globalBlockedForShare > 0L) {
						(row.blockedHits.toDouble() * 100.0 / globalBlockedForShare.toDouble()).coerceIn(0.0, 100.0)
					} else {
						0.0
					}

					Row(
						verticalAlignment = Alignment.CenterVertically,
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(8.dp))
							.background(
								when {
									isSelectedFilter -> accent.copy(alpha = 0.08f)
									isExcludedFromGlobal -> MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
									else -> Color.Transparent
								}
							)
							.clickable { onOpenAppActivity(row.appPkg) }
							.padding(vertical = 6.dp, horizontal = 4.dp),
					) {
						Column(modifier = Modifier.weight(1f)) {
							Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
								Text(
									text = label,
									fontWeight = FontWeight.Medium,
									fontSize = 13.sp,
									color = if (isExcludedFromGlobal) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
									modifier = Modifier.weight(1f, fill = false),
								)
								if (isExcludedFromGlobal) {
									Box(
										modifier = Modifier
											.clip(RoundedCornerShape(5.dp))
											.background(accent.copy(alpha = 0.16f))
											.padding(horizontal = 5.dp, vertical = 1.dp),
									) {
										Text(
											text = stringResource(R.string.excluded_tag),
											fontSize = 9.5.sp,
											fontWeight = FontWeight.Bold,
											color = accent,
											maxLines = 1,
											softWrap = false,
										)
									}
								} else if (row.blockedHits > 0L) {
									Box(
										modifier = Modifier
											.clip(RoundedCornerShape(5.dp))
											.background(ShieldRed.copy(alpha = 0.14f))
											.padding(horizontal = 5.dp, vertical = 1.dp),
									) {
										Text(
											text = "%.1f%% ${stringResource(R.string.share_short)}".format(Locale.US, globalSharePct),
											fontSize = 9.5.sp,
											fontWeight = FontWeight.Bold,
											color = ShieldRed,
											maxLines = 1,
											softWrap = false,
										)
									}
								}
							}
							Text(
								text = "${fmt.format(row.blockedHits)} (%.0f%%) / ${fmt.format(row.totalHits)} • ${row.uniqueDomains} ${stringResource(R.string.targets_label)}".format(Locale.US, appBlockPct),
								fontSize = 11.sp,
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
							Spacer(Modifier.height(4.dp))
							LinearProgressIndicator(
								progress = { ratio },
								color = if (isExcludedFromGlobal) MaterialTheme.colorScheme.outline else ShieldRed,
								trackColor = accent.copy(alpha = 0.28f),
								modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
							)
						}
						Spacer(Modifier.width(4.dp))
						if (aFilter.appPkg.isEmpty()) {
							IconButton(
								onClick = { vm.toggleAnalyticsExcludedApp(row.appPkg) },
								modifier = Modifier.size(30.dp),
							) {
								Icon(
									imageVector = if (isExcludedFromGlobal) Icons.Default.Visibility else Icons.Default.VisibilityOff,
									contentDescription = stringResource(R.string.exclude_apps_chip),
									tint = if (isExcludedFromGlobal) accent else MaterialTheme.colorScheme.onSurfaceVariant,
									modifier = Modifier.size(17.dp),
								)
							}
						}
						IconButton(
							onClick = {
								vm.setAnalyticsAppFilter(if (isSelectedFilter) "" else row.appPkg)
							},
							modifier = Modifier.size(30.dp),
						) {
							Icon(
								Icons.Default.FilterList,
								contentDescription = null,
								tint = if (isSelectedFilter) accent else MaterialTheme.colorScheme.onSurfaceVariant,
								modifier = Modifier.size(17.dp),
							)
						}
						FilterChip(
							selected = isFw,
							onClick = { vm.toggleAppFirewallBoth(row.appPkg) },
							label = { Text(if (isFw) stringResource(R.string.firewall_on) else stringResource(R.string.firewall_off), fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
						)
					}
					HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
				}
			}
		}

		Spacer(Modifier.height(16.dp))

		SectionContainer(
			title = if (activeSliceLabel.isNotEmpty()) "${stringResource(R.string.top_domains_title)} • $activeSliceLabel" else stringResource(R.string.top_domains_title),
			isCollapsible = true,
			isExpanded = !collapsedSections.contains("top_domains"),
			countBadge = if (topDomains.isNotEmpty()) topDomains.size.toString() else "",
			onToggleExpand = { vm.toggleAnalyticsSection("top_domains") },
			trailing = {
				Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					FilterChip(
						selected = aFilter.domainStatusFilter == 1,
						onClick = { vm.updateAnalyticsFilter { it.copy(domainStatusFilter = 1) } },
						label = { Text(stringResource(R.string.chart_filtered_line), fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = aFilter.domainStatusFilter == -1,
						onClick = { vm.updateAnalyticsFilter { it.copy(domainStatusFilter = -1) } },
						label = { Text(stringResource(R.string.period_all), fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = aFilter.domainStatusFilter == 0,
						onClick = { vm.updateAnalyticsFilter { it.copy(domainStatusFilter = 0) } },
						label = { Text(stringResource(R.string.chart_allowed_line), fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
					)
				}
			},
		) {
			if (topDomains.isEmpty()) {
				Text(
					text = stringResource(R.string.top_domains_empty),
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			} else {
				val maxDomainHits = topDomains.maxOf {
					when (aFilter.domainStatusFilter) {
						1 -> it.blockedHits
						0 -> it.allowedHits
						else -> it.totalHits
					}
				}.coerceAtLeast(1L)
				for (d in topDomains.take(15)) {
					val metric = when (aFilter.domainStatusFilter) {
						1 -> d.blockedHits
						0 -> d.allowedHits
						else -> d.totalHits
					}
					val barColor = when (aFilter.domainStatusFilter) {
						1 -> ShieldRed
						0 -> ShieldGreen
						else -> if (d.blockedHits >= d.allowedHits) ShieldRed else accent
					}
					val sharePct = if (aFilter.domainStatusFilter == 1 && dispBlocked > 0L) {
						(d.blockedHits.toDouble() * 100.0 / dispBlocked.toDouble()).coerceIn(0.0, 100.0)
					} else if (dispReq > 0L) {
						(metric.toDouble() * 100.0 / dispReq.toDouble()).coerceIn(0.0, 100.0)
					} else {
						0.0
					}
					val appLabel = remember(d.lastApp, labelRev) {
						if (d.lastApp.isEmpty()) "" else vm.appLabelFast(d.lastApp)
					}
					Column(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(8.dp))
							.clickable { onOpenDomainActivity(d.host) }
							.padding(vertical = 5.dp, horizontal = 2.dp),
					) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Text(
								text = d.host,
								fontWeight = FontWeight.Medium,
								fontSize = 13.sp,
								color = MaterialTheme.colorScheme.onSurface,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
								modifier = Modifier.weight(1f),
							)
							Spacer(Modifier.width(8.dp))
							Text(
								text = "${fmt.format(metric)}x (%.1f%%)".format(Locale.US, sharePct),
								style = MonoTabular,
								fontWeight = FontWeight.Medium,
								fontSize = 11.5.sp,
								color = barColor,
								maxLines = 1,
								softWrap = false,
							)
						}
						val sub = buildString {
							if (appLabel.isNotEmpty())
								append(appLabel)
							if (d.lastRule.isNotEmpty()) {
								if (isNotEmpty()) append(" • ")
								append(TranslationManager.localizeRuleSource(ctx, d.lastRule))
							}
						}
						if (sub.isNotEmpty()) {
							Text(
								text = sub,
								fontSize = 10.5.sp,
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
						}
						Spacer(Modifier.height(3.dp))
						LinearProgressIndicator(
							progress = { (metric.toFloat() / maxDomainHits.toFloat()).coerceIn(0.02f, 1f) },
							color = barColor,
							trackColor = MaterialTheme.colorScheme.outline,
							modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
						)
					}
				}
			}
		}

		Spacer(Modifier.height(16.dp))

		SectionContainer(
			title = stringResource(R.string.top_rule_sources_title),
			isCollapsible = true,
			isExpanded = !collapsedSections.contains("rule_sources"),
			countBadge = if (topRuleSources.isNotEmpty()) topRuleSources.size.toString() else "",
			onToggleExpand = { vm.toggleAnalyticsSection("rule_sources") },
		) {
			if (topRuleSources.isEmpty()) {
				Text(
					text = stringResource(R.string.top_rule_sources_empty),
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			} else {
				val maxSrc = topRuleSources.maxOf { it.blockedHits }.coerceAtLeast(1L)
				val totalSrcHits = topRuleSources.sumOf { it.blockedHits }.coerceAtLeast(1L)
				for (src in topRuleSources) {
					val pct = (src.blockedHits.toDouble() * 100.0 / totalSrcHits.toDouble()).coerceIn(0.0, 100.0)
					Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Text(
								text = TranslationManager.localizeRuleSource(ctx, src.ruleSource),
								fontWeight = FontWeight.Medium,
								fontSize = 12.5.sp,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
								modifier = Modifier.weight(1f),
							)
							Spacer(Modifier.width(8.dp))
							Text(
								text = "${fmt.format(src.blockedHits)} (%.1f%%)".format(Locale.US, pct),
								fontWeight = FontWeight.SemiBold,
								fontSize = 11.5.sp,
								color = ShieldAmber,
								maxLines = 1,
								softWrap = false,
							)
						}
						Spacer(Modifier.height(3.dp))
						LinearProgressIndicator(
							progress = { (src.blockedHits.toFloat() / maxSrc.toFloat()).coerceIn(0.02f, 1f) },
							color = ShieldAmber,
							trackColor = MaterialTheme.colorScheme.outline,
							modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
						)
					}
				}
			}
		}

		Spacer(Modifier.height(16.dp))

		SectionContainer(
			title = stringResource(R.string.stripped_params_title),
			isCollapsible = true,
			isExpanded = !collapsedSections.contains("stripped_params"),
			countBadge = if (topParams.isNotEmpty()) topParams.size.toString() else "",
			onToggleExpand = { vm.toggleAnalyticsSection("stripped_params") },
			trailing = {
				Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					TextButton(onClick = { isParamEditorOpen = true }) {
						Text(ctx.getString(R.string.rules_button), fontSize = 12.sp)
					}
					if (topParams.isNotEmpty()) {
						TextButton(onClick = { vm.clearTrackerParamStats() }) {
							Text(ctx.getString(R.string.clear_button), fontSize = 12.sp, color = ShieldRed)
						}
					}
				}
			},
		) {
			if (topParams.isEmpty()) {
				Text(
					text = stringResource(R.string.stripped_params_empty),
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			} else {
				val maxCnt = topParams.maxOf { it.removedCount }.coerceAtLeast(1L)
				for (p in topParams.take(15)) {
					Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Text(
								text = "?${p.paramName}=",
								fontWeight = FontWeight.SemiBold,
								fontSize = 13.sp,
								color = ShieldGreen,
								modifier = Modifier.weight(1f),
							)
							Text(
								text = "${fmt.format(p.removedCount)}x",
								fontWeight = FontWeight.Bold,
								fontSize = 12.5.sp,
							)
						}
						Text(
							text = "${p.lastHost} • ${formatRelativeTime(p.lastSeen, ctx = ctx)}",
							fontSize = 11.sp,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
						)
						Spacer(Modifier.height(3.dp))
						LinearProgressIndicator(
							progress = { (p.removedCount.toFloat() / maxCnt.toFloat()).coerceIn(0.02f, 1f) },
							color = ShieldGreen,
							trackColor = MaterialTheme.colorScheme.outline,
							modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
						)
					}
				}
			}
		}

		Spacer(Modifier.height(24.dp))
		}
	}

	if (isChartAppPickerOpen) {
		val allCandidatePkgs = remember(topApps, loggedApps) {
			(topApps.map { it.appPkg } + loggedApps).distinct()
		}
		AnalyticsAppFilterDialog(
			vm = vm,
			candidatePkgs = allCandidatePkgs,
			selectedPkg = aFilter.appPkg,
			onSelect = { pkg ->
				vm.setAnalyticsAppFilter(pkg)
				isChartAppPickerOpen = false
			},
			onDismiss = { isChartAppPickerOpen = false },
		)
	}

	if (isExcludeAppsOpen) {
		val allCandidatePkgs = remember(topApps, loggedApps, aFilter.excludedApps) {
			(topApps.map { it.appPkg } + loggedApps + aFilter.excludedApps).distinct()
		}
		AnalyticsExcludeAppsDialog(
			vm = vm,
			candidatePkgs = allCandidatePkgs,
			excludedApps = aFilter.excludedApps,
			onToggleApp = { pkg -> vm.toggleAnalyticsExcludedApp(pkg) },
			onClearAll = { vm.clearAnalyticsExcludedApps() },
			onDismiss = { isExcludeAppsOpen = false },
		)
	}

	if (isParamEditorOpen) {
		TrackingParamRulesDialog(
			isCleanerEnabled = cfg.isRemoveTrackParams,
			initialRules = cfg.trackedParamRules,
			blocklistParamCount = vm.engineStats.collectAsState().value.totalRemoveParamRules,
			onDismiss = { isParamEditorOpen = false },
			onSave = { enabled, rulesText ->
				vm.prefs.update { it.copy(isRemoveTrackParams = enabled, trackedParamRules = rulesText) }
				isParamEditorOpen = false
				vm.postMessage(ctx.getString(R.string.msg_track_rules_updated))
			},
		)
	}
}

@Composable
private fun DailyStackedBarChart(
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
private fun AnalyticsExcludeAppsDialog(
	vm: MainViewModel,
	candidatePkgs: List<String>,
	excludedApps: Set<String>,
	onToggleApp: (String) -> Unit,
	onClearAll: () -> Unit,
	onDismiss: () -> Unit,
) {
	var query by remember { mutableStateOf("") }
	val filtered = remember(candidatePkgs, query) {
		val q = query.trim().lowercase()
		if (q.isEmpty()) {
			candidatePkgs
		} else {
			candidatePkgs.filter { pkg ->
				pkg.lowercase().contains(q) || vm.appLabelFast(pkg).lowercase().contains(q)
			}
		}
	}

	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(stringResource(R.string.exclude_apps_title), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
		text = {
			Column(modifier = Modifier.fillMaxWidth()) {
				Text(
					text = stringResource(R.string.exclude_apps_desc),
					fontSize = 11.5.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				Spacer(Modifier.height(8.dp))
				OutlinedTextField(
					value = query,
					onValueChange = { query = it },
					placeholder = { Text(stringResource(R.string.apps_search_hint), fontSize = 12.sp) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(8.dp))
				LazyColumn(modifier = Modifier.height(280.dp)) {
					items(filtered, key = { it }) { pkg ->
						val checked = excludedApps.contains(pkg)
						Row(
							verticalAlignment = Alignment.CenterVertically,
							modifier = Modifier
								.fillMaxWidth()
								.clickable { onToggleApp(pkg) }
								.padding(vertical = 4.dp),
						) {
							Checkbox(checked = checked, onCheckedChange = { onToggleApp(pkg) })
							Spacer(Modifier.width(6.dp))
							Column(modifier = Modifier.weight(1f)) {
								Text(vm.appLabelFast(pkg), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
								Text(pkg, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
							}
						}
					}
				}
			}
		},
		confirmButton = {
			Button(onClick = onDismiss) { Text(stringResource(R.string.close)) }
		},
		dismissButton = {
			if (excludedApps.isNotEmpty()) {
				TextButton(onClick = onClearAll) { Text(stringResource(R.string.clear_button)) }
			}
		},
	)
}

@Composable
private fun CompactKpiCell(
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
private fun SectionContainer(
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
private fun HourlyStackedBarChart(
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

@Composable
private fun AnalyticsAppFilterDialog(
	vm: MainViewModel,
	candidatePkgs: List<String>,
	selectedPkg: String,
	onSelect: (String) -> Unit,
	onDismiss: () -> Unit,
) {
	val labelRev by vm.labelRevision.collectAsState()
	val accent = MaterialTheme.colorScheme.primary
	var search by remember { mutableStateOf("") }

	val filtered = remember(candidatePkgs, search, labelRev) {
		val q = search.trim().lowercase()
		if (q.isEmpty()) {
			candidatePkgs
		} else {
			candidatePkgs.filter { pkg ->
				pkg.lowercase().contains(q) || vm.appLabelFast(pkg).lowercase().contains(q)
			}
		}
	}

	Dialog(
		onDismissRequest = onDismiss,
		properties = DialogProperties(usePlatformDefaultWidth = false),
	) {
		Surface(
			shape = RoundedCornerShape(16.dp),
			color = MaterialTheme.colorScheme.surface,
			modifier = Modifier
				.fillMaxWidth(0.92f)
				.padding(vertical = 24.dp),
		) {
			Column(modifier = Modifier.padding(16.dp)) {
				Text(stringResource(R.string.chart_title24h), fontWeight = FontWeight.Bold, fontSize = 16.sp)
				Spacer(Modifier.height(8.dp))
				OutlinedTextField(
					value = search,
					onValueChange = { search = it },
					singleLine = true,
					placeholder = { Text(stringResource(R.string.search_placeholder)) },
					leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(8.dp))
				LazyColumn(modifier = Modifier.height(320.dp)) {
					item {
						Row(
							verticalAlignment = Alignment.CenterVertically,
							modifier = Modifier
								.fillMaxWidth()
								.clip(RoundedCornerShape(8.dp))
								.clickable { onSelect("") }
								.padding(vertical = 10.dp, horizontal = 8.dp),
						) {
							Text(
								text = stringResource(R.string.all_apps),
								fontWeight = if (selectedPkg.isEmpty()) FontWeight.Bold else FontWeight.Medium,
								color = if (selectedPkg.isEmpty()) accent else MaterialTheme.colorScheme.onSurface,
								modifier = Modifier.weight(1f),
							)
							if (selectedPkg.isEmpty())
								Icon(Icons.Default.Check, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
						}
						HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
					}
					items(filtered, key = { it }) { pkg ->
						val label = remember(pkg, labelRev) { vm.appLabelFast(pkg) }
						val isSelected = pkg == selectedPkg
						Row(
							verticalAlignment = Alignment.CenterVertically,
							modifier = Modifier
								.fillMaxWidth()
								.clip(RoundedCornerShape(8.dp))
								.clickable { onSelect(pkg) }
								.padding(vertical = 9.dp, horizontal = 8.dp),
						) {
							Column(modifier = Modifier.weight(1f)) {
								Text(
									text = label,
									fontSize = 13.5.sp,
									fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
									color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
								Text(
									text = pkg,
									fontSize = 10.5.sp,
									color = MaterialTheme.colorScheme.onSurfaceVariant,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
							}
							if (isSelected)
								Icon(Icons.Default.Check, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
						}
					}
				}
				Spacer(Modifier.height(8.dp))
				Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
					TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
				}
			}
		}
	}
}

@Composable
private fun TrackingParamRulesDialog(
	isCleanerEnabled: Boolean,
	initialRules: String,
	blocklistParamCount: Int,
	onDismiss: () -> Unit,
	onSave: (Boolean, String) -> Unit,
) {
	val ctx = LocalContext.current
	var isEnabled by remember { mutableStateOf(isCleanerEnabled) }
	var rulesText by remember { mutableStateOf(initialRules) }

	AlertDialog(
		onDismissRequest = onDismiss,
		containerColor = MaterialTheme.colorScheme.surface,
		title = { Text(stringResource(R.string.track_cleaner_title)) },
		text = {
			Column {
				Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
					Text(stringResource(R.string.track_strip_toggle), modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
					Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
				}
				Spacer(Modifier.height(6.dp))
				Text(
					text = stringResource(R.string.track_rules_desc, blocklistParamCount),
					fontSize = 11.5.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				Spacer(Modifier.height(10.dp))
				OutlinedTextField(
					value = rulesText,
					onValueChange = { rulesText = it },
					label = { Text(stringResource(R.string.track_patterns_label)) },
					minLines = 4,
					maxLines = 7,
					modifier = Modifier.fillMaxWidth(),
				)
			}
		},
		confirmButton = {
			Button(onClick = { onSave(isEnabled, rulesText) }) {
				Text(ctx.getString(R.string.save))
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
		},
	)
}

@Composable
fun ProxiesSubView(
	vm: MainViewModel,
	onBack: () -> Unit,
) {
	LaunchedEffect(Unit) {
		vm.loadInstalledAppsIfNeeded()
	}

	val ctx = LocalContext.current
	val cfg by vm.config.collectAsState()
	val apps by vm.installedApps.collectAsState()
	val installedSet by vm.installedPkgSet.collectAsState()
	val testingId by vm.testingProxyId.collectAsState()
	val accent = MaterialTheme.colorScheme.primary

	var editingProfile by remember { mutableStateOf<ProxyProfile?>(null) }
	var isAddingNew by remember { mutableStateOf(false) }

	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(
			title = stringResource(R.string.adv_proxies),
			onBack = onBack,
		) {
			Button(
				onClick = { isAddingNew = true },
				contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
			) {
				Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(4.dp))
				Text(stringResource(R.string.proxies_add), fontSize = 12.5.sp, maxLines = 1, softWrap = false)
			}
		}

		Text(
			text = stringResource(R.string.proxies_desc),
			fontSize = 12.sp,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
		)

		if (cfg.proxies.isEmpty()) {
			Box(
				contentAlignment = Alignment.Center,
				modifier = Modifier.fillMaxSize().padding(32.dp),
			) {
				Text(
					text = stringResource(R.string.proxies_empty),
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					fontSize = 14.sp,
				)
			}
		} else {
			LazyColumn(
				modifier = Modifier.fillMaxSize(),
				contentPadding = PaddingValues(16.dp),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				items(cfg.proxies, key = { it.id }) { p ->
					val matchedInstalledCount = if (installedSet.isEmpty()) p.appPackages.size else p.appPackages.count { installedSet.contains(it) }
					val scopeLabel = if (p.isAllApps) ctx.getString(R.string.proxies_all_apps) else "$matchedInstalledCount ${ctx.getString(R.string.proxies_selected_apps)}"
					val isTestingThis = testingId == p.id

					Column(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(14.dp))
							.background(MaterialTheme.colorScheme.surface)
							.border(
								width = 1.dp,
								color = if (p.isEnabled) accent.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline,
								shape = RoundedCornerShape(14.dp),
							)
							.clickable { editingProfile = p }
							.padding(14.dp),
					) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Column(modifier = Modifier.weight(1f)) {
								Row(verticalAlignment = Alignment.CenterVertically) {
									Text(p.name, fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
									Spacer(Modifier.width(8.dp))
									Box(
										modifier = Modifier
											.clip(RoundedCornerShape(4.dp))
											.background(accent.copy(alpha = 0.16f))
											.padding(horizontal = 6.dp, vertical = 2.dp),
									) {
										Text(p.type.uppercase(), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = accent)
									}
								}
								Text(
									text = "${p.host}:${p.port}" +
										(if (p.username.isNotEmpty()) " • ${ctx.getString(R.string.proxy_tag_auth)}" else "") +
										(if (p.isRemoteDns) " • ${ctx.getString(R.string.proxy_tag_remote_dns)}" else "") +
										(if (p.type.equals("SOCKS5", true) && p.isUdpRelay) " • ${ctx.getString(R.string.proxy_tag_udp_relay)}" else "") +
										(if (p.isBlockUdpFallback) " • ${ctx.getString(R.string.proxy_tag_no_udp_leak)}" else ""),
									fontSize = 12.5.sp,
									color = MaterialTheme.colorScheme.onSurfaceVariant,
								)
								Text(
									text = "$scopeLabel • ${ctx.getString(R.string.proxies_hosts)}: ${p.hostFilter} • ${ctx.getString(R.string.proxies_ports)}: ${p.portFilter}",
									fontSize = 11.5.sp,
									color = MaterialTheme.colorScheme.onSurfaceVariant,
								)
							}
							Spacer(Modifier.width(10.dp))
							Switch(
								checked = p.isEnabled,
								onCheckedChange = { vm.toggleProxyProfileEnabled(p.id) },
							)
						}

						Spacer(Modifier.height(8.dp))
						Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							OutlinedButton(
								enabled = !isTestingThis,
								onClick = { vm.testProxyProfile(p) },
							) {
								if (isTestingThis) {
									CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
								} else {
									Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
								}
								Spacer(Modifier.width(6.dp))
								Text(ctx.getString(R.string.btn_test), fontSize = 12.sp, maxLines = 1, softWrap = false)
							}
							OutlinedButton(onClick = { editingProfile = p }) {
								Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
								Spacer(Modifier.width(6.dp))
								Text(ctx.getString(R.string.btn_edit), fontSize = 12.sp, maxLines = 1, softWrap = false)
							}
							OutlinedButton(onClick = { vm.deleteProxyProfile(p.id) }) {
								Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = ShieldRed, modifier = Modifier.size(16.dp))
								Spacer(Modifier.width(4.dp))
								Text(ctx.getString(R.string.btn_delete), fontSize = 12.sp, color = ShieldRed, maxLines = 1, softWrap = false)
							}
						}
					}
				}
			}
		}
	}

	if (isAddingNew) {
		ProxyEditorDialog(
			initial = null,
			installedApps = apps,
			getCachedIcon = { pkg -> vm.getCachedAppIcon(pkg) },
			getIcon = { pkg -> vm.getAppIcon(pkg) },
			onDismiss = { isAddingNew = false },
			onSave = { created ->
				vm.saveProxyProfile(created)
				isAddingNew = false
			},
		)
	}

	editingProfile?.let { existing ->
		ProxyEditorDialog(
			initial = existing,
			installedApps = apps,
			getCachedIcon = { pkg -> vm.getCachedAppIcon(pkg) },
			getIcon = { pkg -> vm.getAppIcon(pkg) },
			onDismiss = { editingProfile = null },
			onSave = { updated ->
				vm.saveProxyProfile(updated)
				editingProfile = null
			},
		)
	}
}

@Composable
private fun ProxyEditorDialog(
	initial: ProxyProfile?,
	installedApps: List<InstalledAppItem>,
	getCachedIcon: (String) -> ImageBitmap?,
	getIcon: suspend (String) -> ImageBitmap?,
	onDismiss: () -> Unit,
	onSave: (ProxyProfile) -> Unit,
) {
	var name by remember { mutableStateOf(initial?.name ?: "SOCKS5 Proxy") }
	var type by remember { mutableStateOf(initial?.type ?: "SOCKS5") }
	var host by remember { mutableStateOf(initial?.host ?: "") }
	var portText by remember { mutableStateOf((initial?.port ?: 1080).toString()) }
	var username by remember { mutableStateOf(initial?.username ?: "") }
	var password by remember { mutableStateOf(initial?.password ?: "") }
	var isRemoteDns by remember { mutableStateOf(initial?.isRemoteDns ?: true) }
	var isUdpRelay by remember { mutableStateOf(initial?.isUdpRelay ?: true) }
	var isBlockUdpFallback by remember { mutableStateOf(initial?.isBlockUdpFallback ?: true) }
	var isAllApps by remember { mutableStateOf(initial?.isAllApps ?: false) }
	var selectedPkgs by remember { mutableStateOf(initial?.appPackages ?: emptySet()) }
	var hostFilter by remember { mutableStateOf(initial?.hostFilter ?: "*") }
	var portFilter by remember { mutableStateOf(initial?.portFilter ?: "*") }
	var isPickingApps by remember { mutableStateOf(false) }

	val portNum = portText.toIntOrNull() ?: 0
	val isValid = host.trim().isNotEmpty() && portNum in 1..65535

	if (isPickingApps) {
		AppMultiSelectDialog(
			allApps = installedApps,
			selected = selectedPkgs,
			getCachedIcon = getCachedIcon,
			getIcon = getIcon,
			onDismiss = { isPickingApps = false },
			onConfirm = { picked ->
				selectedPkgs = picked
				isPickingApps = false
			},
		)
		return
	}

	Dialog(
		onDismissRequest = onDismiss,
		properties = DialogProperties(usePlatformDefaultWidth = false),
	) {
		Surface(
			shape = RoundedCornerShape(20.dp),
			color = MaterialTheme.colorScheme.surface,
			tonalElevation = 6.dp,
			modifier = Modifier
				.fillMaxWidth(0.94f)
				.padding(vertical = 16.dp),
		) {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 18.dp, vertical = 16.dp),
			) {
				Text(
					text = if (initial == null) stringResource(R.string.proxy_new_title) else stringResource(R.string.proxy_edit_title),
					fontSize = 19.sp,
					fontWeight = FontWeight.Bold,
				)
				Spacer(Modifier.height(10.dp))

				Column(
					modifier = Modifier
						.fillMaxWidth()
						.weight(1f, fill = false)
						.verticalScroll(rememberScrollState())
						.padding(top = 4.dp),
				) {
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						FilterChip(
							selected = type.equals("SOCKS5", ignoreCase = true),
							onClick = { type = "SOCKS5" },
							label = { Text("SOCKS5", maxLines = 1, softWrap = false) },
						)
						FilterChip(
							selected = type.equals("HTTP", ignoreCase = true),
							onClick = { type = "HTTP" },
							label = { Text("HTTP CONNECT", maxLines = 1, softWrap = false) },
						)
					}

					Spacer(Modifier.height(8.dp))
					OutlinedTextField(
						value = name,
						onValueChange = { name = it },
						label = { Text(stringResource(R.string.proxy_profile_name), maxLines = 1) },
						placeholder = { Text(stringResource(R.string.proxy_name_hint), maxLines = 1) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)

					Spacer(Modifier.height(8.dp))
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						OutlinedTextField(
							value = host,
							onValueChange = { host = it },
							label = { Text(stringResource(R.string.proxy_host_ip), maxLines = 1) },
							singleLine = true,
							modifier = Modifier.weight(1.9f),
						)
						OutlinedTextField(
							value = portText,
							onValueChange = { portText = it.filter { c -> c.isDigit() }.take(5) },
							label = { Text(stringResource(R.string.proxy_port), maxLines = 1) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
					}

					Spacer(Modifier.height(8.dp))
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						OutlinedTextField(
							value = username,
							onValueChange = { username = it },
							label = { Text(stringResource(R.string.proxy_username), maxLines = 1) },
							placeholder = { Text(stringResource(R.string.optional), maxLines = 1) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
						OutlinedTextField(
							value = password,
							onValueChange = { password = it },
							label = { Text(stringResource(R.string.proxy_password), maxLines = 1) },
							placeholder = { Text(stringResource(R.string.optional), maxLines = 1) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
					}

					Spacer(Modifier.height(10.dp))
					Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
						Column(modifier = Modifier.weight(1f)) {
							Text(stringResource(R.string.proxy_remote_dns_title), fontSize = 13.sp, fontWeight = FontWeight.Medium)
							Text(stringResource(R.string.proxy_remote_dns_sub), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
						}
						Spacer(Modifier.width(10.dp))
						Switch(checked = isRemoteDns, onCheckedChange = { isRemoteDns = it })
					}

					if (type.equals("SOCKS5", ignoreCase = true)) {
						Spacer(Modifier.height(8.dp))
						Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
							Column(modifier = Modifier.weight(1f)) {
								Text(stringResource(R.string.proxy_udp_relay_title), fontSize = 13.sp, fontWeight = FontWeight.Medium)
								Text(stringResource(R.string.proxy_udp_relay_sub), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
							}
							Spacer(Modifier.width(10.dp))
							Switch(checked = isUdpRelay, onCheckedChange = { isUdpRelay = it })
						}
					}

					Spacer(Modifier.height(8.dp))
					Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
						Column(modifier = Modifier.weight(1f)) {
							Text(stringResource(R.string.proxy_block_udp_title), fontSize = 13.sp, fontWeight = FontWeight.Medium)
							Text(stringResource(R.string.proxy_block_udp_sub), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
						}
						Spacer(Modifier.width(10.dp))
						Switch(checked = isBlockUdpFallback, onCheckedChange = { isBlockUdpFallback = it })
					}

					Spacer(Modifier.height(12.dp))
					Text(stringResource(R.string.proxy_app_routing), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
					Spacer(Modifier.height(4.dp))
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						FilterChip(
							selected = !isAllApps,
							onClick = { isAllApps = false },
							label = { Text("${stringResource(R.string.proxy_selected_apps_btn)} (${selectedPkgs.size})", maxLines = 1, softWrap = false) },
						)
						FilterChip(
							selected = isAllApps,
							onClick = { isAllApps = true },
							label = { Text(stringResource(R.string.all_apps), maxLines = 1, softWrap = false) },
						)
					}

					if (!isAllApps) {
						Spacer(Modifier.height(6.dp))
						OutlinedButton(
							onClick = { isPickingApps = true },
							modifier = Modifier.fillMaxWidth(),
						) {
							Text("${stringResource(R.string.proxy_choose_apps)} (${selectedPkgs.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}

					Spacer(Modifier.height(8.dp))
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						OutlinedTextField(
							value = hostFilter,
							onValueChange = { hostFilter = it },
							label = { Text(stringResource(R.string.proxy_host_filter), maxLines = 1) },
							placeholder = { Text("* , *.org", maxLines = 1) },
							singleLine = true,
							modifier = Modifier.weight(1.3f),
						)
						OutlinedTextField(
							value = portFilter,
							onValueChange = { portFilter = it },
							label = { Text(stringResource(R.string.proxies_ports), maxLines = 1) },
							placeholder = { Text("* , 443,5222", maxLines = 1) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
					}
				}

				Spacer(Modifier.height(14.dp))
				Row(
					horizontalArrangement = Arrangement.End,
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier.fillMaxWidth(),
				) {
					TextButton(onClick = onDismiss) {
						Text(stringResource(R.string.cancel))
					}
					Spacer(Modifier.width(8.dp))
					Button(
						enabled = isValid,
						onClick = {
							onSave(
								ProxyProfile(
									id = initial?.id ?: "proxy_${System.currentTimeMillis()}",
									name = name.trim().ifEmpty { "$type Proxy" },
									isEnabled = initial?.isEnabled ?: true,
									type = type,
									host = host.trim(),
									port = portNum,
									username = username.trim(),
									password = password,
									isRemoteDns = isRemoteDns,
									isUdpRelay = isUdpRelay,
									isBlockUdpFallback = isBlockUdpFallback,
									isAllApps = isAllApps,
									appPackages = selectedPkgs,
									hostFilter = hostFilter.trim().ifEmpty { "*" },
									portFilter = portFilter.trim().ifEmpty { "*" },
								)
							)
						},
					) {
						Text(stringResource(R.string.save))
					}
				}
			}
		}
	}
}

@Composable
private fun AppMultiSelectDialog(
	allApps: List<InstalledAppItem>,
	selected: Set<String>,
	getCachedIcon: (String) -> ImageBitmap?,
	getIcon: suspend (String) -> ImageBitmap?,
	onDismiss: () -> Unit,
	onConfirm: (Set<String>) -> Unit,
) {
	val ctx = LocalContext.current
	var query by remember { mutableStateOf("") }
	var includeSystem by remember { mutableStateOf(false) }
	var currentSet by remember { mutableStateOf(selected) }

	val shown = remember(allApps, query, includeSystem, currentSet) {
		allApps
			.filter { a ->
				(includeSystem || !a.isSystem || currentSet.contains(a.packageName)) &&
					(query.isBlank() || a.label.contains(query, true) || a.packageName.contains(query, true))
			}
			.sortedWith(compareByDescending<InstalledAppItem> { currentSet.contains(it.packageName) }.thenBy { it.label.lowercase() })
	}

	AlertDialog(
		onDismissRequest = onDismiss,
		containerColor = MaterialTheme.colorScheme.surface,
		title = { Text("${stringResource(R.string.proxy_select_apps_title)} (${currentSet.size})") },
		text = {
			Column {
				OutlinedTextField(
					value = query,
					onValueChange = { query = it },
					placeholder = { Text(stringResource(R.string.apps_search_hint)) },
					leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Row(verticalAlignment = Alignment.CenterVertically) {
					Checkbox(checked = includeSystem, onCheckedChange = { includeSystem = it })
					Text(stringResource(R.string.show_system_apps), fontSize = 12.sp)
				}
				LazyColumn(modifier = Modifier.height(320.dp)) {
					items(shown, key = { it.packageName }) { app ->
						val isChecked = currentSet.contains(app.packageName)
						val cachedBmp = remember(app.packageName) { getCachedIcon(app.packageName) }
						val bmp by produceState(initialValue = cachedBmp, key1 = app.packageName) {
							if (value == null)
								value = getIcon(app.packageName)
						}
						Row(
							verticalAlignment = Alignment.CenterVertically,
							modifier = Modifier
								.fillMaxWidth()
								.clickable {
									val mSet = currentSet.toMutableSet()
									if (!mSet.add(app.packageName))
										mSet.remove(app.packageName)
									currentSet = mSet
								}
								.padding(vertical = 6.dp),
						) {
							val icon = bmp
							if (icon != null) {
								Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)))
							} else {
								Box(Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surface))
							}
							Spacer(Modifier.width(10.dp))
							Column(modifier = Modifier.weight(1f)) {
								Text(app.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
								Text(app.packageName, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
							}
							Checkbox(
								checked = isChecked,
								onCheckedChange = {
									val mSet = currentSet.toMutableSet()
									if (!mSet.add(app.packageName))
										mSet.remove(app.packageName)
									currentSet = mSet
								},
							)
						}
					}
				}
			}
		},
		confirmButton = {
			Button(onClick = { onConfirm(currentSet) }) {
				Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
				Spacer(Modifier.width(4.dp))
				Text(ctx.getString(R.string.done))
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
		},
	)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EngineConfigSubView(
	vm: MainViewModel,
	onBack: () -> Unit,
) {
	val ctx = LocalContext.current
	val cfg by vm.config.collectAsState()
	val stats by vm.engineStats.collectAsState()
	val vpn by vm.vpnState.collectAsState()
	val accent = MaterialTheme.colorScheme.primary

	var clientIpText by remember(cfg.vpnClientIp) { mutableStateOf(cfg.vpnClientIp) }
	var dnsIpText by remember(cfg.vpnDnsIp) { mutableStateOf(cfg.vpnDnsIp) }
	var mtuText by remember(cfg.vpnMtu) { mutableStateOf(cfg.vpnMtu.toString()) }
	var workersText by remember(cfg.dnsWorkerThreads) { mutableStateOf(cfg.dnsWorkerThreads.toString()) }
	var cacheSizeText by remember(cfg.dnsCacheSize) { mutableStateOf(cfg.dnsCacheSize.toString()) }
	var cacheTtlText by remember(cfg.dnsCacheTtlSec) { mutableStateOf(cfg.dnsCacheTtlSec.toString()) }
	var dnsTimeoutText by remember(cfg.upstreamDnsTimeoutMs) { mutableStateOf(cfg.upstreamDnsTimeoutMs.toString()) }
	var cnameDepthText by remember(cfg.maxCnameDepth) { mutableStateOf(cfg.maxCnameDepth.toString()) }
	var maxCosmeticText by remember(cfg.maxGenericCosmeticSelectors) { mutableStateOf(cfg.maxGenericCosmeticSelectors.toString()) }
	var connectTimeoutText by remember(cfg.proxyConnectTimeoutMs) { mutableStateOf(cfg.proxyConnectTimeoutMs.toString()) }
	var readTimeoutText by remember(cfg.proxyReadTimeoutMs) { mutableStateOf(cfg.proxyReadTimeoutMs.toString()) }
	var certDaysText by remember(cfg.leafCertValidityDays) { mutableStateOf(cfg.leafCertValidityDays.toString()) }
	var flushMsText by remember(cfg.logFlushIntervalMs) { mutableStateOf(cfg.logFlushIntervalMs.toString()) }
	var batchSizeText by remember(cfg.logMaxBatchSize) { mutableStateOf(cfg.logMaxBatchSize.toString()) }
	var maxRawText by remember(cfg.maxRawEntries) { mutableStateOf(cfg.maxRawEntries.toString()) }

	LaunchedEffect(
		clientIpText,
		dnsIpText,
		mtuText,
		workersText,
		cacheSizeText,
		cacheTtlText,
		dnsTimeoutText,
		cnameDepthText,
		maxCosmeticText,
		connectTimeoutText,
		readTimeoutText,
		certDaysText,
		flushMsText,
		batchSizeText,
		maxRawText,
	) {
		delay(550L)
		vm.prefs.update { cur ->
			val nextClientIp = clientIpText.trim().let { if (CertAuthority.isIpv4Literal(it)) it else cur.vpnClientIp }
			val nextDnsIp = dnsIpText.trim().let { if (CertAuthority.isIpv4Literal(it) && it != nextClientIp) it else cur.vpnDnsIp }
			cur.copy(
				vpnClientIp = nextClientIp,
				vpnDnsIp = nextDnsIp,
				vpnMtu = mtuText.toIntOrNull()?.takeIf { it in 1280..9000 } ?: cur.vpnMtu,
				dnsWorkerThreads = workersText.toIntOrNull()?.takeIf { it in 2..32 } ?: cur.dnsWorkerThreads,
				dnsCacheSize = cacheSizeText.toIntOrNull()?.takeIf { it in 64..16384 } ?: cur.dnsCacheSize,
				dnsCacheTtlSec = cacheTtlText.toIntOrNull()?.takeIf { it in 5..3600 } ?: cur.dnsCacheTtlSec,
				upstreamDnsTimeoutMs = dnsTimeoutText.toIntOrNull()?.takeIf { it in 500..15000 } ?: cur.upstreamDnsTimeoutMs,
				maxCnameDepth = cnameDepthText.toIntOrNull()?.takeIf { it in 1..16 } ?: cur.maxCnameDepth,
				maxGenericCosmeticSelectors = maxCosmeticText.toIntOrNull()?.takeIf { it in 50..5000 } ?: cur.maxGenericCosmeticSelectors,
				proxyConnectTimeoutMs = connectTimeoutText.toIntOrNull()?.takeIf { it in 1000..30000 } ?: cur.proxyConnectTimeoutMs,
				proxyReadTimeoutMs = readTimeoutText.toIntOrNull()?.takeIf { it in 2000..60000 } ?: cur.proxyReadTimeoutMs,
				leafCertValidityDays = certDaysText.toIntOrNull()?.takeIf { it in 1..397 } ?: cur.leafCertValidityDays,
				logFlushIntervalMs = flushMsText.toIntOrNull()?.takeIf { it in 50..5000 } ?: cur.logFlushIntervalMs,
				logMaxBatchSize = batchSizeText.toIntOrNull()?.takeIf { it in 32..4096 } ?: cur.logMaxBatchSize,
				maxRawEntries = maxRawText.toIntOrNull()?.takeIf { it in 1000..500000 } ?: cur.maxRawEntries,
			)
		}
	}

	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(
			title = stringResource(R.string.adv_engine_config),
			onBack = onBack,
		) {
			TextButton(onClick = { vm.resetEngineTuning() }) {
				Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(4.dp))
				Text(ctx.getString(R.string.btn_defaults))
			}
		}

		Column(
			verticalArrangement = Arrangement.spacedBy(14.dp),
			modifier = Modifier
				.fillMaxSize()
				.verticalScroll(rememberScrollState())
				.padding(horizontal = 16.dp, vertical = 8.dp),
		) {
			Text(
				text = stringResource(R.string.eng_live_note, vpn.proxyPort, if (vpn.isL3CaptureActive) stringResource(R.string.status_active) else stringResource(R.string.status_standby)),
				fontSize = 12.sp,
				color = accent,
			)

			SectionContainer(title = stringResource(R.string.eng_sec_tunnel)) {
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					OutlinedTextField(
						value = clientIpText,
						onValueChange = { v -> clientIpText = v },
						isError = clientIpText.isNotBlank() && !CertAuthority.isIpv4Literal(clientIpText.trim()),
						label = { Text(stringResource(R.string.eng_client_ip)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
					OutlinedTextField(
						value = dnsIpText,
						onValueChange = { v -> dnsIpText = v },
						isError = dnsIpText.isNotBlank() && (!CertAuthority.isIpv4Literal(dnsIpText.trim()) || dnsIpText.trim() == clientIpText.trim()),
						label = { Text(stringResource(R.string.eng_dns_ip)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
				}

				Spacer(Modifier.height(8.dp))
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					OutlinedTextField(
						value = mtuText,
						onValueChange = { v -> mtuText = v.filter { it.isDigit() }.take(4) },
						label = { Text(stringResource(R.string.eng_mtu)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
					OutlinedTextField(
						value = workersText,
						onValueChange = { v -> workersText = v.filter { it.isDigit() }.take(2) },
						label = { Text(stringResource(R.string.eng_dns_threads)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
				}

				Spacer(Modifier.height(10.dp))
				Text(stringResource(R.string.eng_l3_mode), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
				Spacer(Modifier.height(4.dp))
				FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					FilterChip(
						selected = cfg.l3RoutingMode == L3_MODE_AUTO,
						onClick = { vm.prefs.update { it.copy(l3RoutingMode = L3_MODE_AUTO) } },
						label = { Text(stringResource(R.string.eng_l3_auto), maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = cfg.l3RoutingMode == L3_MODE_ALWAYS,
						onClick = { vm.prefs.update { it.copy(l3RoutingMode = L3_MODE_ALWAYS) } },
						label = { Text(stringResource(R.string.eng_l3_always), maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = cfg.l3RoutingMode == L3_MODE_OFF,
						onClick = { vm.prefs.update { it.copy(l3RoutingMode = L3_MODE_OFF) } },
						label = { Text(stringResource(R.string.eng_l3_off), maxLines = 1, softWrap = false) },
					)
				}

				Spacer(Modifier.height(8.dp))
				SettingSwitchCard(
					title = stringResource(R.string.eng_ipv6_title),
					subtitle = stringResource(R.string.eng_ipv6_sub),
					isChecked = cfg.isBlockIpv6,
					onToggle = { v -> vm.prefs.update { it.copy(isBlockIpv6 = v) } },
				)
			}

			SectionContainer(title = stringResource(R.string.eng_sec_dns)) {
				Text(stringResource(R.string.eng_blocked_dns_type), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
				Spacer(Modifier.height(4.dp))
				FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					FilterChip(
						selected = cfg.blockedDnsMode == BLOCKED_DNS_ZERO_IP,
						onClick = { vm.prefs.update { it.copy(blockedDnsMode = BLOCKED_DNS_ZERO_IP) } },
						label = { Text("0.0.0.0 / ::", maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = cfg.blockedDnsMode == BLOCKED_DNS_NXDOMAIN,
						onClick = { vm.prefs.update { it.copy(blockedDnsMode = BLOCKED_DNS_NXDOMAIN) } },
						label = { Text("NXDOMAIN", maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = cfg.blockedDnsMode == BLOCKED_DNS_NODATA,
						onClick = { vm.prefs.update { it.copy(blockedDnsMode = BLOCKED_DNS_NODATA) } },
						label = { Text(stringResource(R.string.eng_dns_no_data), maxLines = 1, softWrap = false) },
					)
				}

				Spacer(Modifier.height(8.dp))
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					OutlinedTextField(
						value = cacheSizeText,
						onValueChange = { v -> cacheSizeText = v.filter { it.isDigit() }.take(5) },
						label = { Text(stringResource(R.string.eng_dns_cache_entries)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
					OutlinedTextField(
						value = cacheTtlText,
						onValueChange = { v -> cacheTtlText = v.filter { it.isDigit() }.take(4) },
						label = { Text(stringResource(R.string.eng_dns_cache_ttl)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
				}

				Spacer(Modifier.height(8.dp))
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					OutlinedTextField(
						value = dnsTimeoutText,
						onValueChange = { v -> dnsTimeoutText = v.filter { it.isDigit() }.take(5) },
						label = { Text(stringResource(R.string.eng_dns_timeout)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
					OutlinedTextField(
						value = cnameDepthText,
						onValueChange = { v -> cnameDepthText = v.filter { it.isDigit() }.take(2) },
						label = { Text(stringResource(R.string.eng_cname_depth)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
				}

				Spacer(Modifier.height(8.dp))
				SettingSwitchCard(
					title = stringResource(R.string.eng_cname_title),
					subtitle = stringResource(R.string.eng_cname_sub),
					isChecked = cfg.isCnameUncloaking,
					onToggle = { v -> vm.prefs.update { it.copy(isCnameUncloaking = v) } },
				)
			}

			SectionContainer(title = stringResource(R.string.eng_sec_params)) {
				SettingSwitchCard(
					title = stringResource(R.string.eng_strip_params_title),
					subtitle = stringResource(R.string.eng_strip_params_sub, stats.totalRemoveParamRules),
					isChecked = cfg.isRemoveTrackParams,
					onToggle = { v -> vm.prefs.update { it.copy(isRemoveTrackParams = v) } },
				)
				Spacer(Modifier.height(8.dp))
				OutlinedTextField(
					value = cfg.trackedParamRules,
					onValueChange = { txt -> vm.prefs.update { it.copy(trackedParamRules = txt) } },
					label = { Text(stringResource(R.string.track_patterns_label)) },
					minLines = 3,
					maxLines = 6,
					modifier = Modifier.fillMaxWidth(),
				)
			}

			SectionContainer(title = stringResource(R.string.eng_sec_cosmetic)) {
				SettingSwitchCard(
					title = stringResource(R.string.eng_cosmetic_title),
					subtitle = stringResource(R.string.eng_cosmetic_sub, stats.totalCosmeticRules),
					isChecked = cfg.isCosmeticFiltering,
					onToggle = { v -> vm.prefs.update { it.copy(isCosmeticFiltering = v) } },
				)
				Spacer(Modifier.height(8.dp))
				OutlinedTextField(
					value = maxCosmeticText,
					onValueChange = { v -> maxCosmeticText = v.filter { it.isDigit() }.take(4) },
					label = { Text(stringResource(R.string.eng_max_css_label)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(8.dp))
				OutlinedTextField(
					value = cfg.customCosmeticCss,
					onValueChange = { css -> vm.prefs.update { it.copy(customCosmeticCss = css) } },
					label = { Text(stringResource(R.string.eng_custom_css_label)) },
					minLines = 2,
					maxLines = 5,
					modifier = Modifier.fillMaxWidth(),
				)
			}

			SectionContainer(title = stringResource(R.string.eng_sec_timeouts)) {
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					OutlinedTextField(
						value = connectTimeoutText,
						onValueChange = { v -> connectTimeoutText = v.filter { it.isDigit() }.take(5) },
						label = { Text(stringResource(R.string.eng_connect_timeout)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
					OutlinedTextField(
						value = readTimeoutText,
						onValueChange = { v -> readTimeoutText = v.filter { it.isDigit() }.take(5) },
						label = { Text(stringResource(R.string.eng_read_timeout)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
				}
				Spacer(Modifier.height(8.dp))
				OutlinedTextField(
					value = certDaysText,
					onValueChange = { v -> certDaysText = v.filter { it.isDigit() }.take(3) },
					label = { Text(stringResource(R.string.eng_cert_days)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
			}

			SectionContainer(title = stringResource(R.string.eng_sec_db)) {
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					OutlinedTextField(
						value = flushMsText,
						onValueChange = { v -> flushMsText = v.filter { it.isDigit() }.take(4) },
						label = { Text(stringResource(R.string.eng_flush_delay)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
					OutlinedTextField(
						value = batchSizeText,
						onValueChange = { v -> batchSizeText = v.filter { it.isDigit() }.take(4) },
						label = { Text(stringResource(R.string.eng_max_batch)) },
						singleLine = true,
						modifier = Modifier.weight(1f),
					)
				}
				Spacer(Modifier.height(8.dp))
				OutlinedTextField(
					value = maxRawText,
					onValueChange = { v -> maxRawText = v.filter { it.isDigit() }.take(6) },
					label = { Text(stringResource(R.string.eng_max_raw)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
			}

			Spacer(Modifier.height(24.dp))
		}
	}
}
