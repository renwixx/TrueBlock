package com.renwixx.trueadblocker.ui


import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.paging.LoadState
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.collectAsLazyPagingItems
import com.renwixx.trueadblocker.data.AggregatedLog
import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.HttpsDomainGroup
import com.renwixx.trueadblocker.data.RawLog
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import com.renwixx.trueadblocker.ui.theme.LocalMutedTextColor
import com.renwixx.trueadblocker.ui.theme.MonoTabular
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import com.renwixx.trueadblocker.ui.theme.TabularSans
import kotlin.math.cos
import kotlin.math.sin
import java.util.TimeZone
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource


data class InspectedEntry(
	val target: String,
	val isBlocked: Boolean,
	val isRoute: Boolean,
	val hitCount: Long,
	val firstSeen: Long,
	val lastSeen: Long,
	val appPkg: String,
	val matchedRule: String,
	val proto: String,
	val contentType: String = "",
	val fileExt: String = "",
	val isModified: Boolean = false,
)

fun shortenUrlForDisplay(target: String): String {
	val slashIdx = target.indexOf('/')
	if (slashIdx < 0)
		return target

	val host = target.substring(0, slashIdx)
	val rest = target.substring(slashIdx)
	val qIdx = rest.indexOf('?')
	val pathOnly = if (qIdx >= 0) rest.substring(0, qIdx) else rest
	val hasQuery = qIdx >= 0

	val segs = pathOnly.split('/').filter { it.isNotEmpty() }
	val compactPath = when {
		segs.isEmpty() -> "/"
		segs.size <= 2 && pathOnly.length <= 42 -> pathOnly
		segs.size == 1 -> "/${segs[0].take(28)}…"
		else -> {
			val first = segs.first().take(16)
			val last = segs.last().take(24)
			if (segs.size > 2) "/$first/…/$last" else "/$first/$last"
		}
	}

	return if (hasQuery) "$host$compactPath?…" else "$host$compactPath"
}

internal fun formatResponseTypeBadge(contentType: String, fileExt: String): String {
	if (fileExt.isNotEmpty() && contentType == "file")
		return ".${fileExt.uppercase()}"

	return when (contentType) {
		"image" -> if (fileExt.isNotEmpty()) "IMG.${fileExt.uppercase()}" else "IMG"
		"video" -> if (fileExt.isNotEmpty()) "VID.${fileExt.uppercase()}" else "VID"
		"audio" -> if (fileExt.isNotEmpty()) "AUD.${fileExt.uppercase()}" else "AUD"
		"file" -> "FILE"
		"default" -> "TEXT/API"
		else -> ""
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(vm: MainViewModel) {
	val filter by vm.activityFilter.collectAsState()
	val rulesRev by vm.rulesRevision.collectAsState()
	val labelRev by vm.labelRevision.collectAsState()
	val totalReq by vm.totalRequests.collectAsState()
	val loggedApps by vm.loggedApps.collectAsState()
	val installedApps by vm.installedApps.collectAsState()
	val aggItems = vm.pagedAggregated.collectAsLazyPagingItems()
	val domainItems = vm.pagedHttpsDomains.collectAsLazyPagingItems()
	val rawItems = vm.pagedRaw.collectAsLazyPagingItems()
	val accent = MaterialTheme.colorScheme.primary
	val ctx = LocalContext.current
	val haptics = LocalHapticFeedback.current
	val lifecycleOwner = LocalLifecycleOwner.current

	val rawListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
	val domainListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
	val aggListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

	var isResumed by remember {
		mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
	}
	var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
	LaunchedEffect(isResumed, filter) {
		if (!isResumed)
			return@LaunchedEffect
		nowMs = System.currentTimeMillis()
		while (true) {
			delay(30_000L)
			nowMs = System.currentTimeMillis()
		}
	}
	DisposableEffect(lifecycleOwner) {
		val obs = LifecycleEventObserver { _, event ->
			when (event) {
				Lifecycle.Event.ON_RESUME -> isResumed = true
				Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
				else -> {}
			}
		}
		lifecycleOwner.lifecycle.addObserver(obs)
		onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
	}

	fun copyTargetToClipboard(value: String) {
		haptics.performHapticFeedback(HapticFeedbackType.LongPress)
		val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
		cb.setPrimaryClip(ClipData.newPlainText("url", value))
		vm.postMessage("${ctx.getString(R.string.msg_copied)}: $value")
	}

	var isSearchVisible by remember { mutableStateOf(filter.query.isNotEmpty()) }
	var isFilterMenuOpen by remember { mutableStateOf(false) }
	var isAppFilterDialogOpen by remember { mutableStateOf(false) }
	var isTypeFilterDialogOpen by remember { mutableStateOf(false) }
	var selectedEntry by remember { mutableStateOf<InspectedEntry?>(null) }
	var inspectedModEntry by remember { mutableStateOf<InspectedEntry?>(null) }
	var ruleEditorTarget by remember { mutableStateOf<Triple<String, Boolean, Set<String>>?>(null) }

	val isShowingRawList = filter.viewMode == ACTIVITY_MODE_LIVE_RAW ||
		(filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.isHttpsLiveStream)
	val isShowingHttpsDomainList = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS &&
		!isShowingRawList &&
		filter.isGroupHttpsByDomain &&
		filter.selectedHttpsDomain.isEmpty()

	val activeListState = when {
		isShowingRawList -> rawListState
		isShowingHttpsDomainList -> domainListState
		else -> aggListState
	}
	val filterScrollKey = "${filter.viewMode}|${filter.blockFilter}|${filter.appPkgFilter}|${filter.query}|${filter.isTopSort}|${filter.responseTypeFilter}|${filter.customFileExt}|${filter.selectedHttpsDomain}|${filter.isGroupHttpsByDomain}|${filter.isHttpsLiveStream}"
	var lastFilterScrollKey by rememberSaveable { mutableStateOf(filterScrollKey) }
	LaunchedEffect(filterScrollKey) {
		if (lastFilterScrollKey != filterScrollKey) {
			lastFilterScrollKey = filterScrollKey
			activeListState.scrollToItem(0)
		}
	}
	val isAtTop by remember(activeListState) {
		derivedStateOf {
			activeListState.firstVisibleItemIndex == 0 && activeListState.firstVisibleItemScrollOffset == 0
		}
	}
	var lastSyncedReq by remember { mutableStateOf(totalReq) }
	// Refresh live traffic ONLY while resumed and pinned to the top so scrolled lists never jump
	LaunchedEffect(totalReq, isResumed, isAtTop, isShowingRawList, isShowingHttpsDomainList) {
		if (!isResumed || !isAtTop || totalReq == lastSyncedReq)
			return@LaunchedEffect
		delay(1200L)
		if (!isResumed || !isAtTop)
			return@LaunchedEffect
		lastSyncedReq = totalReq
		when {
			isShowingRawList -> rawItems.refresh()
			isShowingHttpsDomainList -> domainItems.refresh()
			else -> aggItems.refresh()
		}
	}

	BackHandler(enabled = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.selectedHttpsDomain.isNotEmpty()) {
		vm.updateActivityFilter { it.copy(selectedHttpsDomain = "") }
	}

	Box(modifier = Modifier.fillMaxSize()) {
	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(title = stringResource(R.string.activity_title)) {
			if (filter.viewMode == ACTIVITY_MODE_HTTPS_URLS) {
				FilterChip(
					selected = filter.isHttpsLiveStream,
					onClick = { vm.updateActivityFilter { it.copy(isHttpsLiveStream = !it.isHttpsLiveStream) } },
					label = { Text(if (filter.isHttpsLiveStream) stringResource(R.string.act_live) else stringResource(R.string.act_grouped), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
				Spacer(Modifier.width(2.dp))
			}

			IconButton(onClick = {
				isSearchVisible = !isSearchVisible
				if (!isSearchVisible && filter.query.isNotEmpty())
					vm.updateActivityFilter { it.copy(query = "") }
			}) {
				Icon(Icons.Default.Search, contentDescription = ctx.getString(R.string.search_placeholder))
			}

			Box {
				IconButton(onClick = { isFilterMenuOpen = true }) {
					Icon(
						Icons.Default.FilterList,
						contentDescription = null,
						tint = if (filter.blockFilter != -1) accent else MaterialTheme.colorScheme.onSurface,
					)
				}
				DropdownMenu(
					expanded = isFilterMenuOpen,
					onDismissRequest = { isFilterMenuOpen = false },
				) {
					DropdownMenuItem(
						text = { Text(stringResource(R.string.act_all_requests)) },
						onClick = {
							isFilterMenuOpen = false
							vm.updateActivityFilter { it.copy(blockFilter = -1) }
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.act_blocked_only)) },
						onClick = {
							isFilterMenuOpen = false
							vm.updateActivityFilter { it.copy(blockFilter = 1) }
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.act_modified_only), color = ShieldAmber) },
						onClick = {
							isFilterMenuOpen = false
							vm.updateActivityFilter { it.copy(blockFilter = 2) }
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.act_allowed_only)) },
						onClick = {
							isFilterMenuOpen = false
							vm.updateActivityFilter { it.copy(blockFilter = 0) }
						},
					)
				}
			}

			IconButton(onClick = { vm.clearTrafficLogs() }) {
				Icon(Icons.Default.DeleteOutline, contentDescription = ctx.getString(R.string.clear_button))
			}
		}

		TabRow(
			selectedTabIndex = filter.viewMode.coerceIn(0, 2),
			containerColor = Color.Transparent,
			contentColor = accent,
			indicator = { positions ->
				TabRowDefaults.SecondaryIndicator(
					Modifier.tabIndicatorOffset(positions[filter.viewMode.coerceIn(0, 2)]),
					color = accent,
				)
			},
		) {
			Tab(
				selected = filter.viewMode == ACTIVITY_MODE_GROUPED,
				onClick = { vm.updateActivityFilter { it.copy(viewMode = ACTIVITY_MODE_GROUPED, selectedHttpsDomain = "") } },
				text = { Text(stringResource(R.string.tab_grouped), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
			)
			Tab(
				selected = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS,
				onClick = { vm.updateActivityFilter { it.copy(viewMode = ACTIVITY_MODE_HTTPS_URLS) } },
				text = { Text(stringResource(R.string.tab_https_urls), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
			)
			Tab(
				selected = filter.viewMode == ACTIVITY_MODE_LIVE_RAW,
				onClick = { vm.updateActivityFilter { it.copy(viewMode = ACTIVITY_MODE_LIVE_RAW, selectedHttpsDomain = "") } },
				text = { Text(stringResource(R.string.tab_live_raw), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
			)
		}

		AnimatedVisibility(visible = isSearchVisible) {
			OutlinedTextField(
				value = filter.query,
				onValueChange = { q -> vm.updateActivityFilter { it.copy(query = q) } },
				placeholder = { Text(stringResource(R.string.act_search_hint)) },
				singleLine = true,
				trailingIcon = {
					if (filter.query.isNotEmpty()) {
						IconButton(onClick = { vm.updateActivityFilter { it.copy(query = "") } }) {
							Icon(Icons.Default.Close, contentDescription = ctx.getString(R.string.clear_button))
						}
					}
				},
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 16.dp, vertical = 4.dp),
			)
		}

		Row(
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.horizontalScroll(rememberScrollState())
				.padding(horizontal = 14.dp, vertical = 4.dp),
		) {
			val activeAppLabel = remember(filter.appPkgFilter, labelRev, ctx.getString(R.string.all_apps)) {
				if (filter.appPkgFilter.isEmpty()) {
					ctx.getString(R.string.all_apps)
				} else {
					vm.appLabelFast(filter.appPkgFilter).substringBefore(" (")
				}
			}
			FilterChip(
				selected = filter.appPkgFilter.isNotEmpty(),
				onClick = { isAppFilterDialogOpen = true },
				leadingIcon = { Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(16.dp)) },
				trailingIcon = if (filter.appPkgFilter.isNotEmpty()) {
					{
						Icon(
							Icons.Default.Close,
							contentDescription = stringResource(R.string.clear_button),
							modifier = Modifier
								.size(16.dp)
								.clickable { vm.updateActivityFilter { it.copy(appPkgFilter = "") } },
						)
					}
				} else {
					null
				},
				label = { Text(activeAppLabel, fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
			)

			FilterChip(
				selected = filter.blockFilter == 1,
				onClick = { vm.updateActivityFilter { it.copy(blockFilter = if (it.blockFilter == 1) -1 else 1) } },
				label = { Text(stringResource(R.string.filter_blocked), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				colors = FilterChipDefaults.filterChipColors(
					selectedContainerColor = ShieldRed.copy(alpha = 0.22f),
					selectedLabelColor = ShieldRed,
				),
			)
			FilterChip(
				selected = filter.blockFilter == 0,
				onClick = { vm.updateActivityFilter { it.copy(blockFilter = if (it.blockFilter == 0) -1 else 0) } },
				label = { Text(stringResource(R.string.filter_allowed), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				colors = FilterChipDefaults.filterChipColors(
					selectedContainerColor = ShieldGreen.copy(alpha = 0.22f),
					selectedLabelColor = ShieldGreen,
				),
			)

			if (!isShowingRawList) {
				FilterChip(
					selected = !filter.isTopSort,
					onClick = { vm.updateActivityFilter { it.copy(isTopSort = false) } },
					label = { Text(stringResource(R.string.act_recent), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
				FilterChip(
					selected = filter.isTopSort,
					onClick = { vm.updateActivityFilter { it.copy(isTopSort = true) } },
					label = { Text(stringResource(R.string.act_top_hits), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
			}

			if (filter.viewMode == ACTIVITY_MODE_HTTPS_URLS) {
				FilterChip(
					selected = filter.isShortenUrls,
					onClick = { vm.updateActivityFilter { it.copy(isShortenUrls = !it.isShortenUrls) } },
					label = { Text(stringResource(R.string.act_short_urls), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
				if (!isShowingRawList) {
					FilterChip(
						selected = filter.isGroupHttpsByDomain,
						onClick = {
							vm.updateActivityFilter {
								it.copy(isGroupHttpsByDomain = !it.isGroupHttpsByDomain, selectedHttpsDomain = "")
							}
						},
						label = { Text(stringResource(R.string.act_by_domain), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
					)
				}
				val typeLabel = when (filter.responseTypeFilter) {
					"image" -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_images)}"
					"video" -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_video)}"
					"audio" -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_audio)}"
					"default" -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_default)}"
					"file" -> if (filter.customFileExt.isNotBlank()) "${stringResource(R.string.act_type_files)}: .${filter.customFileExt.trim().removePrefix(".")}" else "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_files)}"
					else -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.filter_all)}"
				}
				FilterChip(
					selected = filter.responseTypeFilter.isNotEmpty(),
					onClick = { isTypeFilterDialogOpen = true },
					trailingIcon = if (filter.responseTypeFilter.isNotEmpty()) {
						{
							Icon(
								Icons.Default.Close,
								contentDescription = stringResource(R.string.clear_button),
								modifier = Modifier
									.size(16.dp)
									.clickable { vm.updateActivityFilter { it.copy(responseTypeFilter = "", customFileExt = "") } },
							)
						}
					} else {
						null
					},
					label = { Text(typeLabel, fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
			}
		}

		AnimatedVisibility(visible = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.selectedHttpsDomain.isNotEmpty()) {
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier
					.fillMaxWidth()
					.background(MaterialTheme.colorScheme.surface)
					.clickable { vm.updateActivityFilter { it.copy(selectedHttpsDomain = "") } }
					.padding(horizontal = 12.dp, vertical = 8.dp),
			) {
				Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.act_all_domains), tint = accent, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(8.dp))
				Text(
					text = "${stringResource(R.string.act_paths_on)} ${filter.selectedHttpsDomain}",
					fontWeight = FontWeight.SemiBold,
					fontSize = 13.sp,
					color = accent,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier.weight(1f),
				)
				Text(stringResource(R.string.act_all_domains), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
		}

		val listModeKey = when {
			isShowingRawList -> "raw"
			isShowingHttpsDomainList -> "domains"
			else -> "agg_${filter.selectedHttpsDomain}"
		}
		AnimatedContent(
			targetState = listModeKey,
			transitionSpec = { fadeIn(tween(150)).togetherWith(fadeOut(tween(100))) },
			label = "activity_list_mode",
			modifier = Modifier.weight(1f),
		) { modeKey ->
			when {
				modeKey == "raw" -> {
					Box(modifier = Modifier.fillMaxSize()) {
						LazyColumn(
							state = rawListState,
							modifier = Modifier.fillMaxSize(),
							contentPadding = PaddingValues(vertical = 2.dp),
						) {
							items(
								count = rawItems.itemCount,
								key = { idx -> rawItems.peek(idx)?.id ?: (-idx.toLong()) },
								contentType = { "raw_row" },
							) { idx ->
								val item = rawItems[idx] ?: return@items
								val isRouteItem = item.target.indexOf('/') >= 0
								val customOverride = remember(item.target, isRouteItem, item.appPkg, rulesRev) {
									vm.matchCustomFast(item.target, isRouteItem, item.appPkg)
								}
								val appLabel = remember(item.appPkg, labelRev) { vm.appLabelFast(item.appPkg) }
								val displayText = if (filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.isShortenUrls) {
									shortenUrlForDisplay(item.target)
								} else {
									item.target
								}
								RawTrafficRow(
									item = item,
									displayTarget = displayText,
									isOverrideBlocked = customOverride?.isBlocked,
									overrideRule = customOverride?.summaryText() ?: "",
									appLabel = appLabel,
									onClick = {
										selectedEntry = InspectedEntry(
											target = item.target,
											isBlocked = item.isBlocked,
											isRoute = isRouteItem,
											hitCount = 1L,
											firstSeen = item.ts,
											lastSeen = item.ts,
											appPkg = item.appPkg,
											matchedRule = item.matchedRule,
											proto = item.proto,
											contentType = item.contentType,
											fileExt = item.fileExt,
											isModified = item.isModified,
										)
									},
									onLongCopy = { copyTargetToClipboard(item.target) },
								)
								HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
							}
						}
						if (rawItems.itemCount == 0 && rawItems.loadState.refresh is LoadState.NotLoading)
							EmptyTrafficPlaceholder(isHttpsTab = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS)
					}
				}
				modeKey == "domains" -> {
					Box(modifier = Modifier.fillMaxSize()) {
						LazyColumn(
							state = domainListState,
							modifier = Modifier.fillMaxSize(),
							contentPadding = PaddingValues(vertical = 2.dp),
						) {
							items(
								count = domainItems.itemCount,
								key = { idx -> domainItems.peek(idx)?.host ?: "dom_$idx" },
								contentType = { "https_domain_row" },
							) { idx ->
								val grp = domainItems[idx] ?: return@items
								val appLabel = remember(grp.lastApp, labelRev) { vm.appLabelFast(grp.lastApp) }
								HttpsDomainGroupRow(
									group = grp,
									nowMs = nowMs,
									appLabel = appLabel,
									onClick = { vm.updateActivityFilter { it.copy(selectedHttpsDomain = grp.host) } },
									onLongCopy = { copyTargetToClipboard(grp.host) },
								)
								HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
							}
						}
						if (domainItems.itemCount == 0 && domainItems.loadState.refresh is LoadState.NotLoading)
							EmptyTrafficPlaceholder(isHttpsTab = true)
					}
				}
				else -> {
					Box(modifier = Modifier.fillMaxSize()) {
						LazyColumn(
							state = aggListState,
							modifier = Modifier.fillMaxSize(),
							contentPadding = PaddingValues(vertical = 2.dp),
						) {
							items(
								count = aggItems.itemCount,
								key = { idx -> aggItems.peek(idx)?.target ?: "agg_$idx" },
								contentType = { "agg_row" },
							) { idx ->
								val item = aggItems[idx] ?: return@items
								val customOverride = remember(item.target, item.isRoute, item.lastApp, rulesRev) {
									vm.matchCustomFast(item.target, item.isRoute, item.lastApp)
								}
								val appLabel = remember(item.lastApp, labelRev) { vm.appLabelFast(item.lastApp) }
								val displayText = if (filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.isShortenUrls) {
									shortenUrlForDisplay(item.target)
								} else {
									item.target
								}
								AggregatedTrafficRow(
									item = item,
									displayTarget = displayText,
									nowMs = nowMs,
									isOverrideBlocked = customOverride?.isBlocked,
									overrideRule = customOverride?.summaryText() ?: "",
									appLabel = appLabel,
									onClick = {
										selectedEntry = InspectedEntry(
											target = item.target,
											isBlocked = item.isBlocked,
											isRoute = item.isRoute,
											hitCount = item.hitCount,
											firstSeen = item.firstSeen,
											lastSeen = item.lastSeen,
											appPkg = item.lastApp,
											matchedRule = item.lastRule,
											proto = if (item.isRoute) "HTTP/S" else "DNS",
											contentType = item.contentType,
											fileExt = item.fileExt,
											isModified = item.isModified,
										)
									},
									onLongCopy = { copyTargetToClipboard(item.target) },
								)
								HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
							}
						}
						if (aggItems.itemCount == 0 && aggItems.loadState.refresh is LoadState.NotLoading)
							EmptyTrafficPlaceholder(isHttpsTab = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS)
					}
				}
			}
		}
	}

	if (isAppFilterDialogOpen) {
		ActivityAppFilterDialog(
			loggedPackages = loggedApps,
			installedApps = installedApps,
			selectedPkg = filter.appPkgFilter,
			resolveLabel = { pkg -> vm.appLabelFast(pkg) },
			getCachedIcon = { pkg -> vm.getCachedAppIcon(pkg) },
			getIcon = { pkg -> vm.getAppIcon(pkg) },
			onDismiss = { isAppFilterDialogOpen = false },
			onSelect = { pkg ->
				vm.updateActivityFilter { it.copy(appPkgFilter = pkg) }
				isAppFilterDialogOpen = false
			},
		)
	}

	if (isTypeFilterDialogOpen) {
		ResponseTypeFilterDialog(
			currentType = filter.responseTypeFilter,
			currentExt = filter.customFileExt,
			onDismiss = { isTypeFilterDialogOpen = false },
			onApply = { typeVal, extVal ->
				vm.updateActivityFilter { it.copy(responseTypeFilter = typeVal, customFileExt = extVal) }
				isTypeFilterDialogOpen = false
			},
		)
	}

	selectedEntry?.let { entry ->
		ModalBottomSheet(
			onDismissRequest = { selectedEntry = null },
			containerColor = MaterialTheme.colorScheme.surface,
		) {
			ActivityDetailSheet(
				vm = vm,
				entry = entry,
				rulesRev = rulesRev,
				onQuickBlock = {
					vm.quickToggleDomainRule(entry.target, isMakeBlocked = true)
					selectedEntry = null
				},
				onQuickAllow = {
					vm.quickToggleDomainRule(entry.target, isMakeBlocked = false)
					selectedEntry = null
				},
				onOpenCustomEditor = { isAllowRule ->
					val prefill = entry.target
					selectedEntry = null
					ruleEditorTarget = Triple(prefill, isAllowRule, emptySet())
				},
				onOpenPerAppBlock = {
					val prefill = entry.target
					val prefillApps = if (entry.appPkg.isNotEmpty() && entry.appPkg != "System DNS") setOf(entry.appPkg) else emptySet()
					selectedEntry = null
					ruleEditorTarget = Triple(prefill, false, prefillApps)
				},
				onOpenElementInspector = {
					val targetEntry = entry
					selectedEntry = null
					inspectedModEntry = targetEntry
				},
				onCopy = {
					val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
					cb.setPrimaryClip(ClipData.newPlainText("url", entry.target))
					vm.postMessage(ctx.getString(R.string.msg_copied_to_clipboard))
				},
			)
		}
	}

	inspectedModEntry?.let { modEntry ->
		HttpsModificationInspectorDialog(
			vm = vm,
			entry = modEntry,
			onDismiss = { inspectedModEntry = null },
		)
	}
	}

	ruleEditorTarget?.let { (prefill, isAllowPrefill, prefillApps) ->
		RuleEditorDialog(
			initialRule = null,
			prefillPattern = prefill,
			prefillIsAllow = isAllowPrefill,
			prefillAppPackages = prefillApps,
			installedApps = installedApps,
			resolveAppLabel = { pkg -> vm.appLabelFast(pkg) },
			onDismiss = { ruleEditorTarget = null },
			onSave = { rule: CustomRule ->
				vm.saveCustomRule(rule)
				ruleEditorTarget = null
			},
		)
	}
}

@Composable
private fun EmptyTrafficPlaceholder(isHttpsTab: Boolean = false) {
	Box(
		contentAlignment = Alignment.Center,
		modifier = Modifier.fillMaxSize().padding(32.dp),
	) {
		Text(
			text = if (isHttpsTab) stringResource(R.string.act_empty_https) else stringResource(R.string.act_empty_default),
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			fontSize = 14.sp,
		)
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HttpsDomainGroupRow(
	group: HttpsDomainGroup,
	nowMs: Long,
	appLabel: String,
	onClick: () -> Unit,
	onLongCopy: () -> Unit,
) {
	val ctx = LocalContext.current
	val accent = MaterialTheme.colorScheme.primary
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.combinedClickable(onClick = onClick, onLongClick = onLongCopy)
			.padding(horizontal = 16.dp, vertical = 10.dp),
	) {
		Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
			Icon(
				imageVector = Icons.Default.Language,
				contentDescription = null,
				tint = if (group.blockedHits > 0L) ShieldRed else MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier.size(18.dp),
			)
		}
		Spacer(Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = group.host,
				fontSize = 14.sp,
				fontWeight = FontWeight.Medium,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			Spacer(Modifier.height(2.dp))
			val meta = buildString(96) {
				append("${group.routeCount} ${stringResource(R.string.act_paths_unit)}")
				append(" · ${group.totalHits}x")
				if (group.blockedHits > 0L)
					append(" · ${group.blockedHits} ${stringResource(R.string.blocked_label)}")
				append(" · ").append(formatRelativeTime(group.lastSeen, nowMs, ctx))
				if (appLabel.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, appLabel))
			}
			Text(
				text = meta,
				style = TabularSans,
				fontSize = 11.5.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		Icon(Icons.Default.ChevronRight, contentDescription = null, tint = LocalMutedTextColor.current, modifier = Modifier.size(18.dp))
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AggregatedTrafficRow(
	item: AggregatedLog,
	displayTarget: String,
	nowMs: Long,
	isOverrideBlocked: Boolean?,
	overrideRule: String,
	appLabel: String,
	onClick: () -> Unit,
	onLongCopy: () -> Unit,
) {
	val ctx = LocalContext.current
	val isVisuallyBlocked = isOverrideBlocked ?: item.isBlocked
	val isVisuallyModified = !isVisuallyBlocked && item.isModified
	val typeBadge = formatResponseTypeBadge(item.contentType, item.fileExt)

	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.combinedClickable(
				onClick = onClick,
				onLongClick = onLongCopy,
			)
			.padding(horizontal = 16.dp, vertical = 10.dp),
	) {
		Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
			Icon(
				imageVector = when {
					isVisuallyBlocked -> Icons.Default.Block
					isVisuallyModified -> Icons.Default.Code
					else -> Icons.Default.Shield
				},
				contentDescription = null,
				tint = when {
					isVisuallyBlocked -> ShieldRed
					isVisuallyModified -> ShieldAmber
					else -> ShieldGreen
				},
				modifier = Modifier.size(18.dp),
			)
		}
		Spacer(Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = displayTarget,
				fontSize = 13.5.sp,
				fontWeight = FontWeight.Medium,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			Spacer(Modifier.height(2.dp))
			val meta = buildString(96) {
				append(formatRelativeTime(item.lastSeen, nowMs, ctx))
				append(" · ")
				append(
					when {
						item.isBlocked -> "${stringResource(R.string.blocked_label)} "
						item.isModified -> "${stringResource(R.string.badge_modified)} "
						else -> "${stringResource(R.string.kpi_allowed)} "
					}
				)
				append(item.hitCount).append('x')
				if (typeBadge.isNotEmpty())
					append(" · ").append(typeBadge)
				if (appLabel.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, appLabel))
				val ruleInfo = overrideRule.ifEmpty { item.lastRule }
				if (ruleInfo.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, ruleInfo))
			}
			Text(
				text = meta,
				style = TabularSans,
				fontSize = 11.5.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		if (isOverrideBlocked != null) {
			val badgeCol = if (isOverrideBlocked) ShieldRed else ShieldGreen
			Spacer(Modifier.width(8.dp))
			Box(
				modifier = Modifier
					.clip(RoundedCornerShape(4.dp))
					.background(badgeCol.copy(alpha = 0.12f))
					.border(1.dp, badgeCol.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
					.padding(horizontal = 6.dp, vertical = 2.dp),
			) {
				Text(
					text = if (isOverrideBlocked) stringResource(R.string.badge_blocked) else stringResource(R.string.badge_allowed),
					style = MonoTabular,
					fontSize = 9.5.sp,
					color = badgeCol,
					fontWeight = FontWeight.Medium,
				)
			}
		}
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RawTrafficRow(
	item: RawLog,
	displayTarget: String,
	isOverrideBlocked: Boolean?,
	overrideRule: String,
	appLabel: String,
	onClick: () -> Unit,
	onLongCopy: () -> Unit,
) {
	val ctx = LocalContext.current
	val isVisuallyBlocked = isOverrideBlocked ?: item.isBlocked
	val isVisuallyModified = !isVisuallyBlocked && item.isModified
	val typeBadge = formatResponseTypeBadge(item.contentType, item.fileExt)

	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.combinedClickable(
				onClick = onClick,
				onLongClick = onLongCopy,
			)
			.padding(horizontal = 16.dp, vertical = 10.dp),
	) {
		Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
			Icon(
				imageVector = when {
					isVisuallyBlocked -> Icons.Default.Block
					isVisuallyModified -> Icons.Default.Code
					else -> Icons.Default.Shield
				},
				contentDescription = null,
				tint = when {
					isVisuallyBlocked -> ShieldRed
					isVisuallyModified -> ShieldAmber
					else -> ShieldGreen
				},
				modifier = Modifier.size(18.dp),
			)
		}
		Spacer(Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = displayTarget,
				fontSize = 13.5.sp,
				fontWeight = FontWeight.Medium,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			Spacer(Modifier.height(2.dp))
			val meta = buildString(96) {
				append(formatShortClockFast(item.ts))
				append(" · ").append(item.proto)
				if (typeBadge.isNotEmpty())
					append(" · ").append(typeBadge)
				if (appLabel.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, appLabel))
				val ruleInfo = overrideRule.ifEmpty { item.matchedRule }
				if (ruleInfo.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, ruleInfo))
			}
			Text(
				text = meta,
				style = TabularSans,
				fontSize = 11.5.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		if (isOverrideBlocked != null) {
			val badgeCol = if (isOverrideBlocked) ShieldRed else ShieldGreen
			Spacer(Modifier.width(8.dp))
			Box(
				modifier = Modifier
					.clip(RoundedCornerShape(4.dp))
					.background(badgeCol.copy(alpha = 0.12f))
					.border(1.dp, badgeCol.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
					.padding(horizontal = 6.dp, vertical = 2.dp),
			) {
				Text(
					text = if (isOverrideBlocked) stringResource(R.string.badge_blocked) else stringResource(R.string.badge_allowed),
					style = MonoTabular,
					fontSize = 9.5.sp,
					color = badgeCol,
					fontWeight = FontWeight.Medium,
				)
			}
		}
	}
}


fun formatRelativeTime(
	tsMillis: Long,
	nowMs: Long = System.currentTimeMillis(),
	ctx: Context? = null,
): String {
	val diffSec = ((nowMs - tsMillis) / 1000L).coerceAtLeast(0L)
	return when {
		diffSec < 5L -> ctx?.getString(R.string.time_just_now) ?: "just now"
		diffSec < 60L -> ctx?.getString(R.string.time_sec_ago, diffSec) ?: "${diffSec}s ago"
		diffSec < 3600L -> ctx?.getString(R.string.time_min_ago, diffSec / 60L) ?: "${diffSec / 60L}m ago"
		diffSec < 86_400L -> ctx?.getString(R.string.time_hr_ago, diffSec / 3600L) ?: "${diffSec / 3600L}h ago"
		else -> ctx?.getString(R.string.time_day_ago, diffSec / 86_400L) ?: "${diffSec / 86_400L}d ago"
	}
}

internal fun formatShortClockFast(tsMillis: Long): String {
	val tzOffset = TimeZone.getDefault().getOffset(tsMillis)
	val localSec = ((tsMillis + tzOffset) / 1000L).mod(86_400L)
	val hh = (localSec / 3600L).toInt()
	val mm = ((localSec % 3600L) / 60L).toInt()
	val ss = (localSec % 60L).toInt()
	val c = CharArray(8)
	c[0] = ('0'.code + hh / 10).toChar()
	c[1] = ('0'.code + hh % 10).toChar()
	c[2] = ':'
	c[3] = ('0'.code + mm / 10).toChar()
	c[4] = ('0'.code + mm % 10).toChar()
	c[5] = ':'
	c[6] = ('0'.code + ss / 10).toChar()
	c[7] = ('0'.code + ss % 10).toChar()

	return String(c)
}
