package com.renwixx.trueadblocker.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import com.renwixx.trueadblocker.ui.theme.MonoTabular
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext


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
