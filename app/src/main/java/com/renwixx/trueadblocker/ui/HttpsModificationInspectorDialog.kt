package com.renwixx.trueadblocker.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.renwixx.trueadblocker.net.HtmlModificationStore
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicBoolean
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext

private const val PREVIEW_MODE_AFTER = 0
private const val PREVIEW_MODE_HIGHLIGHT = 1
private const val PREVIEW_MODE_BEFORE = 2
private const val PREVIEW_MODE_PICK = 3

private data class DomSelectorHit(
	val count: Int,
	val preview: String,
)

private data class PickedSelectorCandidate(
	val selector: String,
	val count: Int,
)

private data class PickedElementInfo(
	val label: String,
	val xpath: String,
	val hasParent: Boolean,
	val candidates: List<PickedSelectorCandidate>,
)

private data class InspectorSelectorRow(
	val selector: String,
	val isCustom: Boolean,
	val isDomainRule: Boolean,
	val isExcludedOnSite: Boolean,
	val isExcludedGlobally: Boolean,
	val domHit: DomSelectorHit?,
)

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun HttpsModificationInspectorDialog(
	vm: MainViewModel,
	entry: InspectedEntry,
	onDismiss: () -> Unit,
) {
	val ctx = LocalContext.current
	val cfg by vm.config.collectAsState()
	val accent = MaterialTheme.colorScheme.primary
	val host = remember(entry.target) {
		entry.target.substringBefore('/').trim().lowercase().trimEnd('.')
	}
	val ruleDomain = remember(host) {
		rootDomainForCosmetic(host)
	}
	val record = remember(entry.target, host) {
		HtmlModificationStore.findForTargetOrHost(entry.target, host)
	}
	val previewHtml = remember(record) {
		record?.originalHtml?.let { stripMetaCspForPreview(it) }.orEmpty()
	}
	val hasUsableHtmlSnapshot = remember(previewHtml) {
		previewHtml.isNotBlank() && HtmlModificationStore.looksLikeFullHtmlDocument(previewHtml)
	}
	val fallbackPageUrl = remember(record, entry.target, host) {
		val recUrl = record?.url.orEmpty().trim()
		when {
			recUrl.startsWith("http://", ignoreCase = true) || recUrl.startsWith("https://", ignoreCase = true) -> recUrl
			entry.target.startsWith("http://", ignoreCase = true) || entry.target.startsWith("https://", ignoreCase = true) -> entry.target.trim()
			entry.target.isNotBlank() -> "https://${entry.target.trim()}"
			host.isNotBlank() -> "https://$host/"
			else -> ""
		}
	}
	val canPreviewPage = hasUsableHtmlSnapshot || fallbackPageUrl.isNotBlank()

	val plan = remember(
		host,
		cfg.maxGenericCosmeticSelectors,
		cfg.customCosmeticCss,
		cfg.cosmeticDisabledDomains,
		cfg.cosmeticGenericDisabledDomains,
		cfg.cosmeticSelectorExceptions,
		cfg.customDomainCosmeticSelectors,
	) {
		vm.engine.cosmeticPlanForHost(
			rawHost = host,
			maxGeneric = cfg.maxGenericCosmeticSelectors,
			customCss = cfg.customCosmeticCss,
			disabledDomains = cfg.cosmeticDisabledDomains,
			genericDisabledDomains = cfg.cosmeticGenericDisabledDomains,
			userSelectorExceptions = cfg.cosmeticSelectorExceptions,
			userDomainSelectors = cfg.customDomainCosmeticSelectors,
		)
	}

	var activeTab by remember { mutableIntStateOf(0) }
	var hasVisitedPreviewTab by remember { mutableStateOf(false) }
	var isUseLiveUrl by remember(hasUsableHtmlSnapshot) { mutableStateOf(!hasUsableHtmlSnapshot) }
	var previewReloadTick by remember { mutableIntStateOf(0) }
	var previewMode by remember { mutableIntStateOf(PREVIEW_MODE_HIGHLIGHT) }
	var focusedSelector by remember { mutableStateOf<String?>(null) }
	var searchQuery by remember { mutableStateOf("") }
	var newSelectorInput by remember { mutableStateOf("") }
	var domHits by remember { mutableStateOf<Map<String, DomSelectorHit>>(emptyMap()) }
	var webViewRef by remember { mutableStateOf<WebView?>(null) }
	var isWebLoaded by remember { mutableStateOf(false) }
	val isNetworkFilterOn = remember { AtomicBoolean(false) }
	val isPickModeActive = remember { AtomicBoolean(false) }
	val isDisposed = remember { AtomicBoolean(false) }
	var loadedWithNetworkFilter by remember { mutableStateOf(false) }
	var loadedWithLiveUrl by remember { mutableStateOf(!hasUsableHtmlSnapshot) }
	var loadedTick by remember { mutableIntStateOf(0) }

	// uBlock-style element picker state
	var pickedInfo by remember { mutableStateOf<PickedElementInfo?>(null) }
	var pickerSelectorText by remember { mutableStateOf("") }
	var isPickerPreviewHide by remember { mutableStateOf(false) }

	val candidateSelectorsForScan = remember(plan, record, cfg.customDomainCosmeticSelectors, cfg.cosmeticSelectorExceptions, host, ruleDomain) {
		val ordered = LinkedHashSet<String>()
		ordered.addAll(plan.listDomainSelectorsAll)
		cfg.customDomainCosmeticSelectors[host]?.let { ordered.addAll(it) }
		cfg.customDomainCosmeticSelectors[ruleDomain]?.let { ordered.addAll(it) }
		record?.domainSelectors?.let { ordered.addAll(it) }
		record?.matchedGenericSelectors?.let { ordered.addAll(it) }
		cfg.cosmeticSelectorExceptions[host]?.let { ordered.addAll(it) }
		cfg.cosmeticSelectorExceptions[ruleDomain]?.let { ordered.addAll(it) }
		ordered.take(240)
	}

	val selectorRows = remember(
		candidateSelectorsForScan,
		plan,
		cfg.customDomainCosmeticSelectors,
		cfg.cosmeticSelectorExceptions,
		domHits,
		searchQuery,
		host,
		ruleDomain,
	) {
		val customSet = cfg.customDomainCosmeticSelectors[host].orEmpty() + cfg.customDomainCosmeticSelectors[ruleDomain].orEmpty()
		val siteEx = cfg.cosmeticSelectorExceptions[host].orEmpty() + cfg.cosmeticSelectorExceptions[ruleDomain].orEmpty()
		val globalEx = cfg.cosmeticSelectorExceptions["*"].orEmpty()
		val domainSet = plan.listDomainSelectorsAll.toHashSet()
		val q = searchQuery.trim().lowercase()

		candidateSelectorsForScan
			.asSequence()
			.filter { q.isEmpty() || it.lowercase().contains(q) }
			.map { sel ->
				InspectorSelectorRow(
					selector = sel,
					isCustom = customSet.contains(sel),
					isDomainRule = domainSet.contains(sel),
					isExcludedOnSite = siteEx.contains(sel),
					isExcludedGlobally = globalEx.contains(sel),
					domHit = domHits[sel],
				)
			}
			.sortedWith(
				compareByDescending<InspectorSelectorRow> { (it.domHit?.count ?: 0) > 0 }
					.thenByDescending { it.domHit?.count ?: 0 }
					.thenByDescending { it.isCustom }
					.thenByDescending { it.isDomainRule }
					.thenBy { it.selector }
			)
			.toList()
	}

	val paramRows = remember(record, entry.matchedRule, cfg.trackParamExceptions, host) {
		val map = LinkedHashMap<String, String?>()
		record?.removedParamDetails?.forEach { d ->
			map[d.name.lowercase()] = d.originalValue
		}
		record?.removedParams?.forEach { p ->
			val k = p.lowercase()
			if (!map.containsKey(k))
				map[k] = null
		}
		val strippedIdx = entry.matchedRule.indexOf("Stripped:")
		if (strippedIdx >= 0) {
			entry.matchedRule.substring(strippedIdx + 9)
				.substringBefore(" • ")
				.split(',')
				.map { it.trim().lowercase() }
				.filter { it.isNotEmpty() }
				.forEach { k ->
					if (!map.containsKey(k))
						map[k] = null
				}
		}
		cfg.trackParamExceptions[host]?.forEach { p ->
			val k = p.lowercase()
			if (!map.containsKey(k))
				map[k] = null
		}
		map.entries.toList()
	}

	val activeSelectorsForPreview = remember(plan, record, domHits) {
		if (plan.isDisabledForHost) {
			emptyList()
		} else {
			val set = LinkedHashSet<String>()
			set.addAll(plan.activeDomainSelectors)
			set.addAll(plan.activeCustomDomainSelectors)
			if (!plan.isGenericDisabledForHost) {
				record?.matchedGenericSelectors?.forEach { sel ->
					if (!plan.excludedSelectors.contains(sel))
						set.add(sel)
				}
			}
			domHits.keys.forEach { sel ->
				if (!plan.excludedSelectors.contains(sel)) {
					val isDomOrCustom = plan.activeDomainSelectors.contains(sel) || plan.activeCustomDomainSelectors.contains(sel)
					if (isDomOrCustom || !plan.isGenericDisabledForHost)
						set.add(sel)
				}
			}
			set.toList()
		}
	}

	val matchedRulesOnPage = remember(domHits) {
		domHits.entries.filter { it.value.count > 0 }.map { it.key }
	}
	val totalMatchedElements = remember(domHits) {
		domHits.values.sumOf { it.count }
	}
	val anyMatchedRuleActive = remember(matchedRulesOnPage, plan, cfg.cosmeticSelectorExceptions, host) {
		if (plan.isDisabledForHost)
			return@remember false
		val siteEx = cfg.cosmeticSelectorExceptions[host].orEmpty()
		val globalEx = cfg.cosmeticSelectorExceptions["*"].orEmpty()
		matchedRulesOnPage.any { !siteEx.contains(it) && !globalEx.contains(it) }
	}

	val latestPreviewMode by rememberUpdatedState(previewMode)
	val latestActiveSelectors by rememberUpdatedState(activeSelectorsForPreview)
	val latestCustomCss by rememberUpdatedState(if (plan.isDisabledForHost) "" else plan.customCss)
	val latestFocusedSelector by rememberUpdatedState(focusedSelector)
	val latestPickerSelector by rememberUpdatedState(pickerSelectorText)
	val latestPickerHidePreview by rememberUpdatedState(isPickerPreviewHide)
	val latestCandidates by rememberUpdatedState(candidateSelectorsForScan)
	val latestUseLiveUrl by rememberUpdatedState(isUseLiveUrl)

	fun loadPreviewIntoWebView(wv: WebView, useLive: Boolean) {
		isWebLoaded = false
		if (!useLive && hasUsableHtmlSnapshot) {
			val baseUrl = fallbackPageUrl.ifBlank { "https://$host/" }
			wv.loadDataWithBaseURL(baseUrl, previewHtml, "text/html", "utf-8", baseUrl)
		} else if (fallbackPageUrl.isNotBlank()) {
			wv.loadUrl(fallbackPageUrl)
		}
	}

	LaunchedEffect(activeTab, webViewRef) {
		if (activeTab == 1) {
			hasVisitedPreviewTab = true
			webViewRef?.let { wv ->
				wv.visibility = View.VISIBLE
				wv.onResume()
				wv.requestFocus()
				wv.requestLayout()
				wv.invalidate()
			}
		} else {
			webViewRef?.let { wv ->
				wv.visibility = View.INVISIBLE
				wv.onPause()
			}
		}
	}

	LaunchedEffect(previewMode, webViewRef, canPreviewPage, isUseLiveUrl, previewReloadTick) {
		val wantNetFilter = previewMode == PREVIEW_MODE_AFTER
		isNetworkFilterOn.set(wantNetFilter)
		isPickModeActive.set(previewMode == PREVIEW_MODE_PICK)
		val wv = webViewRef ?: return@LaunchedEffect
		val needReload = wantNetFilter != loadedWithNetworkFilter ||
			isUseLiveUrl != loadedWithLiveUrl ||
			previewReloadTick != loadedTick
		if (canPreviewPage && needReload) {
			loadedWithNetworkFilter = wantNetFilter
			loadedWithLiveUrl = isUseLiveUrl
			loadedTick = previewReloadTick
			loadPreviewIntoWebView(wv, isUseLiveUrl)
		}
	}

	LaunchedEffect(
		isWebLoaded,
		previewMode,
		activeSelectorsForPreview,
		plan.customCss,
		focusedSelector,
		pickerSelectorText,
		isPickerPreviewHide,
		webViewRef,
	) {
		val wv = webViewRef ?: return@LaunchedEffect
		if (!isWebLoaded)
			return@LaunchedEffect
		val js = buildApplyModeJs(
			mode = previewMode,
			activeSelectors = activeSelectorsForPreview,
			customCss = if (plan.isDisabledForHost) "" else plan.customCss,
			focusedSelector = focusedSelector,
			pickerSelector = pickerSelectorText.trim(),
			isPickerHidePreview = isPickerPreviewHide,
		)
		wv.evaluateJavascript(js, null)
	}

	LaunchedEffect(isWebLoaded, candidateSelectorsForScan, webViewRef) {
		val wv = webViewRef ?: return@LaunchedEffect
		if (!isWebLoaded)
			return@LaunchedEffect
		val scanJs = buildDomScanJs(candidateSelectorsForScan)
		wv.evaluateJavascript(scanJs) { rawJson ->
			domHits = parseDomScanResult(rawJson)
		}
		delay(1200L)
		wv.evaluateJavascript(buildPickerBootstrapJs(), null)
		wv.evaluateJavascript(
			buildApplyModeJs(
				mode = latestPreviewMode,
				activeSelectors = latestActiveSelectors,
				customCss = latestCustomCss,
				focusedSelector = latestFocusedSelector,
				pickerSelector = latestPickerSelector.trim(),
				isPickerHidePreview = latestPickerHidePreview,
			),
			null,
		)
		wv.evaluateJavascript(scanJs) { rawJson ->
			domHits = parseDomScanResult(rawJson)
		}
	}

	DisposableEffect(Unit) {
		onDispose {
			isDisposed.set(true)
			runCatching {
				webViewRef?.removeJavascriptInterface("TbPicker")
				webViewRef?.stopLoading()
				webViewRef?.destroy()
			}
			webViewRef = null
		}
	}

	BackHandler(onBack = onDismiss)

	Surface(
		color = MaterialTheme.colorScheme.background,
		modifier = Modifier
			.fillMaxSize()
			.imePadding(),
	) {
			Column(modifier = Modifier.fillMaxSize()) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 16.dp, vertical = 12.dp),
				) {
					Box(
						contentAlignment = Alignment.Center,
						modifier = Modifier
							.size(36.dp)
							.clip(RoundedCornerShape(8.dp))
							.background(MaterialTheme.colorScheme.surfaceVariant),
					) {
						Icon(
							imageVector = Icons.Default.Code,
							contentDescription = null,
							tint = ShieldAmber,
							modifier = Modifier.size(18.dp),
						)
					}
					Spacer(Modifier.width(12.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(
							text = stringResource(R.string.inspector_title),
							fontWeight = FontWeight.SemiBold,
							fontSize = 16.sp,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
						)
						Text(
							text = host.ifEmpty { entry.target },
							fontSize = 12.sp,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
						)
					}
					IconButton(onClick = onDismiss) {
						Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(20.dp))
					}
				}

				TabRow(
					selectedTabIndex = activeTab,
					containerColor = Color.Transparent,
					contentColor = accent,
					indicator = { positions ->
						TabRowDefaults.SecondaryIndicator(
							Modifier.tabIndicatorOffset(positions[activeTab]),
							color = accent,
						)
					},
				) {
					Tab(
						selected = activeTab == 0,
						onClick = { activeTab = 0 },
						text = { Text(stringResource(R.string.inspector_tab_elements), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
					)
					Tab(
						selected = activeTab == 1,
						onClick = {
							hasVisitedPreviewTab = true
							activeTab = 1
						},
						text = { Text(stringResource(R.string.inspector_tab_preview), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
					)
				}

				Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
					if (canPreviewPage && hasVisitedPreviewTab) {
						Column(
							modifier = Modifier.fillMaxSize(),
						) {
							Row(
								horizontalArrangement = Arrangement.spacedBy(6.dp),
								verticalAlignment = Alignment.CenterVertically,
								modifier = Modifier
									.fillMaxWidth()
									.horizontalScroll(rememberScrollState())
									.padding(horizontal = 12.dp, vertical = 6.dp),
							) {
								FilterChip(
									selected = previewMode == PREVIEW_MODE_AFTER && focusedSelector == null,
									onClick = {
										focusedSelector = null
										pickedInfo = null
										isPickerPreviewHide = false
										previewMode = PREVIEW_MODE_AFTER
									},
									label = { Text(stringResource(R.string.inspector_mode_after), fontSize = 12.sp, maxLines = 1, softWrap = false) },
									colors = FilterChipDefaults.filterChipColors(
										selectedContainerColor = ShieldGreen.copy(alpha = 0.2f),
										selectedLabelColor = ShieldGreen,
									),
								)
								FilterChip(
									selected = previewMode == PREVIEW_MODE_HIGHLIGHT,
									onClick = {
										pickedInfo = null
										isPickerPreviewHide = false
										previewMode = PREVIEW_MODE_HIGHLIGHT
									},
									label = { Text(stringResource(R.string.inspector_mode_highlight), fontSize = 12.sp, maxLines = 1, softWrap = false) },
									colors = FilterChipDefaults.filterChipColors(
										selectedContainerColor = ShieldAmber.copy(alpha = 0.22f),
										selectedLabelColor = ShieldAmber,
									),
								)
								FilterChip(
									selected = previewMode == PREVIEW_MODE_BEFORE,
									onClick = {
										focusedSelector = null
										pickedInfo = null
										isPickerPreviewHide = false
										previewMode = PREVIEW_MODE_BEFORE
									},
									label = { Text(stringResource(R.string.inspector_mode_before), fontSize = 12.sp, maxLines = 1, softWrap = false) },
								)
								FilterChip(
									selected = previewMode == PREVIEW_MODE_PICK,
									onClick = {
										focusedSelector = null
										previewMode = PREVIEW_MODE_PICK
									},
									leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(15.dp)) },
									label = { Text(stringResource(R.string.inspector_mode_pick), fontSize = 12.sp, maxLines = 1, softWrap = false) },
									colors = FilterChipDefaults.filterChipColors(
										selectedContainerColor = accent.copy(alpha = 0.22f),
										selectedLabelColor = accent,
									),
								)
								if (fallbackPageUrl.isNotBlank()) {
									IconButton(
										onClick = {
											isUseLiveUrl = true
											previewReloadTick++
										},
										modifier = Modifier.size(32.dp),
									) {
										Icon(
											imageVector = Icons.Default.Refresh,
											contentDescription = null,
											tint = if (isUseLiveUrl) accent else MaterialTheme.colorScheme.onSurfaceVariant,
											modifier = Modifier.size(18.dp),
										)
									}
								}
							}

							// Bulk block / unblock bar in preview
							Row(
								verticalAlignment = Alignment.CenterVertically,
								horizontalArrangement = Arrangement.spacedBy(8.dp),
								modifier = Modifier
									.fillMaxWidth()
									.background(MaterialTheme.colorScheme.surface)
									.padding(horizontal = 12.dp, vertical = 5.dp),
							) {
								Text(
									text = if (previewMode == PREVIEW_MODE_PICK) {
										stringResource(R.string.inspector_pick_hint)
									} else {
										"${matchedRulesOnPage.size} • $totalMatchedElements ${stringResource(R.string.inspector_elements_unit)}"
									},
									fontSize = 11.5.sp,
									color = if (previewMode == PREVIEW_MODE_PICK) accent else MaterialTheme.colorScheme.onSurfaceVariant,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
									modifier = Modifier.weight(1f),
								)
								if (previewMode != PREVIEW_MODE_PICK && matchedRulesOnPage.isNotEmpty()) {
									if (anyMatchedRuleActive) {
										OutlinedButton(
											onClick = {
												vm.setCosmeticSelectorsExceptionBulk(host, matchedRulesOnPage, isExcluded = true)
											},
											modifier = Modifier.height(30.dp),
										) {
											Text(stringResource(R.string.inspector_unblock_all), fontSize = 11.sp, maxLines = 1, softWrap = false)
										}
									} else {
										Button(
											onClick = {
												if (plan.isDisabledForHost)
													vm.setCosmeticDisabledForHost(host, false)
												vm.setCosmeticSelectorsExceptionBulk(host, matchedRulesOnPage, isExcluded = false)
											},
											modifier = Modifier.height(30.dp),
										) {
											Text(stringResource(R.string.inspector_block_all), fontSize = 11.sp, maxLines = 1, softWrap = false)
										}
									}
								}
							}

							focusedSelector?.let { sel ->
								val isEx = cfg.cosmeticSelectorExceptions[host]?.contains(sel) == true
								Row(
									verticalAlignment = Alignment.CenterVertically,
									modifier = Modifier
										.fillMaxWidth()
										.background(ShieldAmber.copy(alpha = 0.14f))
										.padding(horizontal = 12.dp, vertical = 6.dp),
								) {
									Text(
										text = sel,
										fontSize = 11.5.sp,
										fontFamily = FontFamily.Monospace,
										color = ShieldAmber,
										maxLines = 1,
										overflow = TextOverflow.Ellipsis,
										modifier = Modifier.weight(1f),
									)
									TextButton(
										onClick = { vm.setCosmeticSelectorException(host, sel, !isEx) },
									) {
										Text(if (isEx) stringResource(R.string.inspector_enable_rule) else stringResource(R.string.inspector_disable_site), fontSize = 11.5.sp)
									}
									IconButton(onClick = { focusedSelector = null }, modifier = Modifier.size(28.dp)) {
										Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
									}
								}
							}

							AndroidView(
								modifier = Modifier.weight(1f).fillMaxWidth(),
								update = { wv ->
									val targetVis = if (activeTab == 1) View.VISIBLE else View.INVISIBLE
									if (wv.visibility != targetVis)
										wv.visibility = targetVis
								},
								factory = { ctx ->
									val mainHandler = Handler(Looper.getMainLooper())
									WebView(ctx).apply {
										layoutParams = ViewGroup.LayoutParams(
											ViewGroup.LayoutParams.MATCH_PARENT,
											ViewGroup.LayoutParams.MATCH_PARENT,
										)
										isFocusable = true
										isFocusableInTouchMode = true
										isVerticalScrollBarEnabled = true
										isHorizontalScrollBarEnabled = false
										overScrollMode = View.OVER_SCROLL_ALWAYS
										// Prevent Compose ancestor containers from stealing vertical drag gestures from WebView
										setOnTouchListener { v, event ->
											when (event.actionMasked) {
												MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
													v.parent?.requestDisallowInterceptTouchEvent(true)
												}
												MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
													v.parent?.requestDisallowInterceptTouchEvent(false)
												}
											}
											false
										}
										settings.javaScriptEnabled = true
										settings.allowFileAccess = false
										settings.allowContentAccess = false
										settings.domStorageEnabled = true
										settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
										settings.userAgentString = settings.userAgentString.replace("; wv)", ")")
										settings.setGeolocationEnabled(false)
										settings.javaScriptCanOpenWindowsAutomatically = false
										settings.setSupportMultipleWindows(false)
										settings.loadWithOverviewMode = true
										settings.useWideViewPort = true
										settings.builtInZoomControls = true
										settings.displayZoomControls = false

										addJavascriptInterface(
											object {
												@JavascriptInterface
												fun onElementPicked(payloadJson: String) {
													if (!isPickModeActive.get() || isDisposed.get() || payloadJson.length > 16_384)
														return
													val parsed = parsePickedElementPayload(payloadJson) ?: return
													mainHandler.post {
														if (isDisposed.get() || !isPickModeActive.get())
															return@post
														pickedInfo = parsed
														pickerSelectorText = parsed.candidates.firstOrNull()?.selector.orEmpty()
														isPickerPreviewHide = false
													}
												}
											},
											"TbPicker",
										)

										webViewClient = object : WebViewClient() {
											override fun shouldInterceptRequest(
												view: WebView?,
												request: WebResourceRequest?,
											): WebResourceResponse? {
												if (request == null)
													return null
												val uri = request.url ?: return null
												val scheme = uri.scheme?.lowercase().orEmpty()
												if (scheme == "file" || scheme == "content") {
													return WebResourceResponse(
														"text/plain",
														"utf-8",
														403,
														"Forbidden",
														emptyMap(),
														ByteArrayInputStream(ByteArray(0)),
													)
												}
												if (!isNetworkFilterOn.get())
													return super.shouldInterceptRequest(view, request)
												val reqHost = uri.host?.lowercase() ?: return null
												val fullUrl = uri.toString()
												val rawPath = uri.encodedPath.orEmpty().ifEmpty { "/" }
												val rawQuery = uri.encodedQuery
												val pathAndQuery = if (rawQuery != null) "$rawPath?$rawQuery" else rawPath
												val isThirdParty = !reqHost.equals(host, ignoreCase = true) &&
													!reqHost.endsWith(".$ruleDomain", ignoreCase = true)
												val isBlocked = vm.engine.matchUrl(
													fullUrl = fullUrl,
													rawHost = reqHost,
													pathAndQuery = pathAndQuery,
													isWebSocket = false,
													isThirdParty = isThirdParty,
												).isBlocked
												if (isBlocked) {
													return WebResourceResponse(
														"text/plain",
														"utf-8",
														200,
														"OK",
														emptyMap(),
														ByteArrayInputStream(ByteArray(0)),
													)
												}
												return super.shouldInterceptRequest(view, request)
											}

											override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
												if (isPickModeActive.get())
													return true
												val reqHost = request?.url?.host?.lowercase().orEmpty()
												val isSameSite = reqHost.isNotEmpty() && (reqHost == host || reqHost.endsWith(".$ruleDomain"))
												return !(isSameSite && (request?.isRedirect == true || latestUseLiveUrl))
											}

											override fun onPageFinished(view: WebView?, url: String?) {
												isWebLoaded = true
												view?.evaluateJavascript(buildPickerBootstrapJs(), null)
												val scanJs = buildDomScanJs(latestCandidates)
												view?.evaluateJavascript(scanJs) { rawJson ->
													domHits = parseDomScanResult(rawJson)
												}
												val applyJs = buildApplyModeJs(
													mode = latestPreviewMode,
													activeSelectors = latestActiveSelectors,
													customCss = latestCustomCss,
													focusedSelector = latestFocusedSelector,
													pickerSelector = latestPickerSelector.trim(),
													isPickerHidePreview = latestPickerHidePreview,
												)
												view?.evaluateJavascript(applyJs, null)
											}
										}
										webViewRef = this
										loadedWithNetworkFilter = isNetworkFilterOn.get()
										loadedWithLiveUrl = isUseLiveUrl
										loadedTick = previewReloadTick
										loadPreviewIntoWebView(this, isUseLiveUrl)
									}
								},
							)

							// uBlock-style Picker Drawer below WebView (Save button pinned in top header so keyboard never hides it)
							if (previewMode == PREVIEW_MODE_PICK && pickedInfo != null) {
								val info = pickedInfo!!
								Column(
									modifier = Modifier
										.fillMaxWidth()
										.heightIn(max = 260.dp)
										.background(MaterialTheme.colorScheme.surface)
										.border(1.dp, accent.copy(alpha = 0.5f))
										.verticalScroll(rememberScrollState())
										.padding(horizontal = 10.dp, vertical = 6.dp),
									verticalArrangement = Arrangement.spacedBy(6.dp),
								) {
									Row(
										verticalAlignment = Alignment.CenterVertically,
										horizontalArrangement = Arrangement.spacedBy(4.dp),
									) {
										Column(modifier = Modifier.weight(1f)) {
											Text(
												text = info.label,
												fontSize = 11.5.sp,
												fontFamily = FontFamily.Monospace,
												fontWeight = FontWeight.SemiBold,
												color = accent,
												maxLines = 1,
												overflow = TextOverflow.Ellipsis,
											)
											Text(
												text = "*.$ruleDomain",
												fontSize = 10.sp,
												fontFamily = FontFamily.Monospace,
												color = MaterialTheme.colorScheme.onSurfaceVariant,
												maxLines = 1,
												overflow = TextOverflow.Ellipsis,
											)
										}
										if (info.hasParent) {
											IconButton(
												onClick = {
													webViewRef?.evaluateJavascript("window.__tbPickParent && window.__tbPickParent();", null)
												},
												modifier = Modifier.size(32.dp),
											) {
												Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.inspector_pick_parent), tint = accent, modifier = Modifier.size(18.dp))
											}
										}
										Button(
											enabled = pickerSelectorText.trim().isNotEmpty(),
											contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
											modifier = Modifier.height(32.dp),
											onClick = {
												val sel = pickerSelectorText.trim()
												if (sel.isNotEmpty()) {
													vm.addCustomDomainCosmeticSelector(ruleDomain, sel)
													vm.postMessage("${ctx.getString(R.string.inspector_rule_added)} ($ruleDomain): $sel")
													pickedInfo = null
													pickerSelectorText = ""
													isPickerPreviewHide = false
													previewMode = PREVIEW_MODE_AFTER
												}
											},
										) {
											Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
											Spacer(Modifier.width(4.dp))
											Text(stringResource(R.string.inspector_pick_save), fontSize = 11.5.sp, maxLines = 1, softWrap = false)
										}
										IconButton(
											onClick = {
												pickedInfo = null
												pickerSelectorText = ""
												isPickerPreviewHide = false
											},
											modifier = Modifier.size(30.dp),
										) {
											Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
										}
									}

									if (info.xpath.isNotEmpty()) {
										Text(
											text = "XPath: ${info.xpath}",
											fontSize = 10.5.sp,
											fontFamily = FontFamily.Monospace,
											color = MaterialTheme.colorScheme.onSurfaceVariant,
											maxLines = 2,
											overflow = TextOverflow.Ellipsis,
											modifier = Modifier
												.fillMaxWidth()
												.clip(RoundedCornerShape(6.dp))
												.background(MaterialTheme.colorScheme.background)
												.padding(horizontal = 8.dp, vertical = 4.dp),
										)
									}

									Row(
										horizontalArrangement = Arrangement.spacedBy(6.dp),
										verticalAlignment = Alignment.CenterVertically,
										modifier = Modifier
											.fillMaxWidth()
											.horizontalScroll(rememberScrollState()),
									) {
										FilterChip(
											selected = isPickerPreviewHide,
											onClick = { isPickerPreviewHide = !isPickerPreviewHide },
											label = { Text(stringResource(R.string.inspector_pick_preview_hide), fontSize = 11.sp, maxLines = 1, softWrap = false) },
										)
										for (cand in info.candidates) {
											FilterChip(
												selected = pickerSelectorText == cand.selector,
												onClick = { pickerSelectorText = cand.selector },
												label = {
													Text(
														text = "${cand.selector} (${cand.count})",
														fontSize = 11.sp,
														fontFamily = FontFamily.Monospace,
														maxLines = 1,
														softWrap = false,
													)
												},
											)
										}
									}

									OutlinedTextField(
										value = pickerSelectorText,
										onValueChange = { pickerSelectorText = it },
										singleLine = true,
										placeholder = { Text(stringResource(R.string.inspector_add_selector_hint), fontSize = 12.sp) },
										modifier = Modifier.fillMaxWidth(),
									)
								}
							}
						}
					} else if (!canPreviewPage && activeTab == 1) {
						Box(
							contentAlignment = Alignment.Center,
							modifier = Modifier.fillMaxSize().padding(28.dp),
						) {
							Text(
								text = stringResource(R.string.inspector_no_snapshot),
								fontSize = 13.5.sp,
								color = MaterialTheme.colorScheme.onSurfaceVariant,
							)
						}
					}

					if (activeTab == 0) {
						LazyColumn(
							modifier = Modifier
								.fillMaxSize()
								.background(MaterialTheme.colorScheme.background)
								.padding(horizontal = 14.dp),
							verticalArrangement = Arrangement.spacedBy(8.dp),
						) {
							item {
								Spacer(Modifier.height(4.dp))
								Column(
									modifier = Modifier
										.fillMaxWidth()
										.clip(RoundedCornerShape(12.dp))
										.background(MaterialTheme.colorScheme.surface)
										.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
										.padding(12.dp),
									verticalArrangement = Arrangement.spacedBy(8.dp),
								) {
									Row(verticalAlignment = Alignment.CenterVertically) {
										Column(modifier = Modifier.weight(1f)) {
											Text(stringResource(R.string.inspector_site_cosmetic), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
											Text(stringResource(R.string.inspector_site_cosmetic_sub), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
										}
										Spacer(Modifier.width(10.dp))
										Switch(
											checked = !plan.isDisabledForHost,
											onCheckedChange = { enabled -> vm.setCosmeticDisabledForHost(host, !enabled) },
										)
									}
									HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
									Row(verticalAlignment = Alignment.CenterVertically) {
										Column(modifier = Modifier.weight(1f)) {
											Text(stringResource(R.string.inspector_site_generic), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
											Text(stringResource(R.string.inspector_site_generic_sub), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
										}
										Spacer(Modifier.width(10.dp))
										Switch(
											checked = !plan.isGenericDisabledForHost,
											enabled = !plan.isDisabledForHost,
											onCheckedChange = { enabled -> vm.setCosmeticGenericDisabledForHost(host, !enabled) },
										)
									}
									HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
									Row(verticalAlignment = Alignment.CenterVertically) {
										Column(modifier = Modifier.weight(1f)) {
											Text(stringResource(R.string.inspector_site_track_params), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
											Text(stringResource(R.string.inspector_site_track_params_sub), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
										}
										Spacer(Modifier.width(10.dp))
										Switch(
											checked = !cfg.isTrackParamDisabledForHost(host),
											onCheckedChange = { enabled -> vm.setTrackParamDisabledForHost(host, !enabled) },
										)
									}
								}
							}

							if (paramRows.isNotEmpty()) {
								item {
									val siteParamEx = cfg.trackParamExceptions[host].orEmpty()
									val globalParamEx = cfg.trackParamExceptions["*"].orEmpty()
									val isTrackDisabledSite = cfg.isTrackParamDisabledForHost(host)
									Column(
										modifier = Modifier
											.fillMaxWidth()
											.clip(RoundedCornerShape(12.dp))
											.background(ShieldAmber.copy(alpha = 0.08f))
											.border(1.dp, ShieldAmber.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
											.padding(12.dp),
										verticalArrangement = Arrangement.spacedBy(8.dp),
									) {
										Text(stringResource(R.string.inspector_removed_params), fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = ShieldAmber)
										for ((idx, pair) in paramRows.withIndex()) {
											val paramName = pair.key
											val origVal = pair.value
											val isExSite = siteParamEx.contains(paramName)
											val isExGlobal = globalParamEx.contains(paramName)
											if (idx > 0)
												HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
											Column(modifier = Modifier.fillMaxWidth()) {
												Row(verticalAlignment = Alignment.CenterVertically) {
													Column(modifier = Modifier.weight(1f)) {
														Text(
															text = paramName,
															fontSize = 13.sp,
															fontFamily = FontFamily.Monospace,
															fontWeight = FontWeight.SemiBold,
															color = if (!isTrackDisabledSite && !isExSite && !isExGlobal) {
																MaterialTheme.colorScheme.onSurface
															} else {
																MaterialTheme.colorScheme.onSurfaceVariant
															},
														)
														if (origVal != null) {
															Text(
																text = "${stringResource(R.string.inspector_original_value)}: ${origVal.ifEmpty { stringResource(R.string.inspector_empty_value) }}",
																fontSize = 11.5.sp,
																fontFamily = FontFamily.Monospace,
																color = MaterialTheme.colorScheme.onSurfaceVariant,
																maxLines = 2,
																overflow = TextOverflow.Ellipsis,
															)
														}
														if (isExGlobal || isExSite) {
															Text(
																text = if (isExGlobal) stringResource(R.string.inspector_disabled_global) else stringResource(R.string.inspector_disabled_site),
																fontSize = 10.5.sp,
																color = ShieldGreen,
															)
														}
													}
													Spacer(Modifier.width(8.dp))
													Switch(
														checked = !isExSite && !isExGlobal,
														enabled = !isTrackDisabledSite,
														onCheckedChange = { wantStrip ->
															if (wantStrip) {
																if (isExSite)
																	vm.setTrackParamException(host, paramName, false)
																if (isExGlobal)
																	vm.setTrackParamException("*", paramName, false)
															} else {
																vm.setTrackParamException(host, paramName, true)
															}
														},
													)
												}
												Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
													TextButton(
														onClick = { vm.setTrackParamException("*", paramName, !isExGlobal) },
													) {
														Text(
															text = if (isExGlobal) stringResource(R.string.inspector_enable_global) else stringResource(R.string.inspector_disable_global),
															fontSize = 11.sp,
														)
													}
												}
											}
										}
									}
								}
							}

							item {
								Row(
									verticalAlignment = Alignment.CenterVertically,
									horizontalArrangement = Arrangement.spacedBy(8.dp),
									modifier = Modifier.fillMaxWidth(),
								) {
									OutlinedTextField(
										value = newSelectorInput,
										onValueChange = { newSelectorInput = it },
										placeholder = { Text(stringResource(R.string.inspector_add_selector_hint), fontSize = 12.5.sp) },
										singleLine = true,
										modifier = Modifier.weight(1f),
									)
									IconButton(
										onClick = {
											val clean = newSelectorInput.trim()
											if (clean.isNotEmpty()) {
												vm.addCustomDomainCosmeticSelector(ruleDomain, clean)
												vm.postMessage("${ctx.getString(R.string.inspector_rule_added)} ($ruleDomain): $clean")
												newSelectorInput = ""
											}
										},
									) {
										Icon(Icons.Default.Add, contentDescription = null, tint = accent)
									}
								}
							}

							if (matchedRulesOnPage.isNotEmpty()) {
								item {
									Row(
										horizontalArrangement = Arrangement.spacedBy(8.dp),
										modifier = Modifier.fillMaxWidth(),
									) {
										OutlinedButton(
											onClick = { vm.setCosmeticSelectorsExceptionBulk(host, matchedRulesOnPage, isExcluded = true) },
											modifier = Modifier.weight(1f),
										) {
											Text(stringResource(R.string.inspector_unblock_all), fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
										}
										Button(
											onClick = {
												if (plan.isDisabledForHost)
													vm.setCosmeticDisabledForHost(host, false)
												vm.setCosmeticSelectorsExceptionBulk(host, matchedRulesOnPage, isExcluded = false)
											},
											modifier = Modifier.weight(1f),
										) {
											Text(stringResource(R.string.inspector_block_all), fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
										}
									}
								}
							}

							if (candidateSelectorsForScan.size > 6) {
								item {
									OutlinedTextField(
										value = searchQuery,
										onValueChange = { searchQuery = it },
										placeholder = { Text(stringResource(R.string.inspector_search_hint), fontSize = 12.5.sp) },
										singleLine = true,
										modifier = Modifier.fillMaxWidth(),
									)
								}
							}

							if (selectorRows.isEmpty()) {
								item {
									Text(
										text = stringResource(R.string.inspector_empty_selectors),
										fontSize = 13.sp,
										color = MaterialTheme.colorScheme.onSurfaceVariant,
										modifier = Modifier.padding(vertical = 16.dp),
									)
								}
							} else {
								items(selectorRows, key = { it.selector }) { row ->
									val isRuleActive = !plan.isDisabledForHost &&
										!row.isExcludedOnSite &&
										!row.isExcludedGlobally &&
										(row.isDomainRule || row.isCustom || !plan.isGenericDisabledForHost)
									Column(
										modifier = Modifier
											.fillMaxWidth()
											.clip(RoundedCornerShape(10.dp))
											.background(MaterialTheme.colorScheme.surface)
											.border(
												1.dp,
												if (row.domHit != null && row.domHit.count > 0 && isRuleActive) {
													ShieldAmber.copy(alpha = 0.55f)
												} else {
													MaterialTheme.colorScheme.outline
												},
												RoundedCornerShape(10.dp),
											)
											.padding(10.dp),
									) {
										Row(verticalAlignment = Alignment.CenterVertically) {
											Column(modifier = Modifier.weight(1f)) {
												Text(
													text = row.selector,
													fontSize = 12.5.sp,
													fontFamily = FontFamily.Monospace,
													fontWeight = FontWeight.Medium,
													color = if (isRuleActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
													maxLines = 2,
													overflow = TextOverflow.Ellipsis,
												)
												val meta = buildString {
													append(
														when {
															row.isCustom -> ctx.getString(R.string.inspector_tag_custom)
															row.isDomainRule -> ctx.getString(R.string.inspector_tag_site)
															else -> ctx.getString(R.string.inspector_tag_generic)
														}
													)
													if (row.domHit != null && row.domHit.count > 0)
														append(" • ${row.domHit.count} ${ctx.getString(R.string.inspector_elements_unit)}")
													if (row.isExcludedGlobally)
														append(" • ${ctx.getString(R.string.inspector_disabled_global)}")
													else if (row.isExcludedOnSite)
														append(" • ${ctx.getString(R.string.inspector_disabled_site)}")
												}
												Text(
													text = meta,
													fontSize = 11.sp,
													color = if (row.domHit != null && row.domHit.count > 0) ShieldAmber else MaterialTheme.colorScheme.onSurfaceVariant,
												)
												if (!row.domHit?.preview.isNullOrBlank()) {
													Text(
														text = row.domHit!!.preview,
														fontSize = 10.5.sp,
														fontFamily = FontFamily.Monospace,
														color = MaterialTheme.colorScheme.onSurfaceVariant,
														maxLines = 1,
														overflow = TextOverflow.Ellipsis,
													)
												}
											}
											if (canPreviewPage) {
												IconButton(
													onClick = {
														focusedSelector = row.selector
														previewMode = PREVIEW_MODE_HIGHLIGHT
														activeTab = 1
													},
												) {
													Icon(
														Icons.Default.Visibility,
														contentDescription = ctx.getString(R.string.inspector_mode_highlight),
														tint = ShieldAmber,
														modifier = Modifier.size(19.dp),
													)
												}
											}
											if (row.isCustom) {
												IconButton(
													onClick = {
														vm.removeCustomDomainCosmeticSelector(host, row.selector)
														if (ruleDomain != host)
															vm.removeCustomDomainCosmeticSelector(ruleDomain, row.selector)
													},
												) {
													Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = ShieldRed, modifier = Modifier.size(19.dp))
												}
											} else {
												Switch(
													checked = !row.isExcludedOnSite && !row.isExcludedGlobally,
													onCheckedChange = { wantEnabled ->
														if (wantEnabled) {
															if (row.isExcludedOnSite)
																vm.setCosmeticSelectorException(host, row.selector, false)
															if (row.isExcludedGlobally)
																vm.setCosmeticSelectorException("*", row.selector, false)
														} else {
															vm.setCosmeticSelectorException(host, row.selector, true)
														}
													},
												)
											}
										}
										if (!row.isCustom) {
											Row(
												horizontalArrangement = Arrangement.spacedBy(8.dp),
												modifier = Modifier.padding(top = 4.dp),
											) {
												TextButton(
													onClick = { vm.setCosmeticSelectorException("*", row.selector, !row.isExcludedGlobally) },
												) {
													Text(
														text = if (row.isExcludedGlobally) ctx.getString(R.string.inspector_enable_global) else ctx.getString(R.string.inspector_disable_global),
														fontSize = 11.sp,
													)
												}
											}
										}
									}
								}
							}

							item { Spacer(Modifier.height(16.dp)) }
						}
					}
				}
			}
		}
}

internal fun rootDomainForCosmetic(rawHost: String): String {
	val host = rawHost.trim().lowercase().trimEnd('.')
	if (host.isEmpty() || !host.contains('.'))
		return host
	if (host.all { it.isDigit() || it == '.' } || host.contains(':'))
		return host

	val parts = host.split('.').filter { it.isNotEmpty() }
	if (parts.size <= 2)
		return host

	val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
	val multiLevelTlds = setOf(
		"co.uk", "org.uk", "ac.uk", "gov.uk",
		"com.ua", "org.ua", "net.ua", "in.ua", "kiev.ua",
		"com.au", "net.au", "org.au",
		"com.br", "net.br", "org.br",
		"co.jp", "ne.jp", "or.jp",
		"co.kr", "or.kr",
		"com.cn", "net.cn", "org.cn",
		"com.tr", "gen.tr", "org.tr",
		"co.il", "co.in", "co.nz", "co.za",
		"com.mx", "com.ar", "com.pl", "com.sg", "com.hk", "com.tw",
	)
	return if (multiLevelTlds.contains(lastTwo) && parts.size >= 3) {
		"${parts[parts.size - 3]}.$lastTwo"
	} else {
		lastTwo
	}
}

internal fun stripMetaCspForPreview(html: String): String {
	return html.replace(
		Regex("""<meta[^>]*http-equiv\s*=\s*["']?Content-Security-Policy["']?[^>]*>""", RegexOption.IGNORE_CASE),
		"",
	)
}

internal fun buildApplyModeJs(
	mode: Int,
	activeSelectors: List<String>,
	customCss: String,
	focusedSelector: String?,
	pickerSelector: String,
	isPickerHidePreview: Boolean,
): String {
	val selsJson = JSONArray(activeSelectors).toString()
	val customJson = JSONObject.quote(customCss)
	val focusJson = JSONObject.quote(focusedSelector.orEmpty())
	val pickSelJson = JSONObject.quote(pickerSelector)
	val isPickMode = mode == PREVIEW_MODE_PICK
	val isHidePrev = isPickerHidePreview

	return """
		(function(){
			window.__tbPickMode = $isPickMode;
			// Unlock scroll-lock traps left by hidden modals/cookie-walls or truncated SSR snapshots
			try {
				var unlockStyle = document.getElementById('tb-scroll-unlock');
				if (!unlockStyle) {
					unlockStyle = document.createElement('style');
					unlockStyle.id = 'tb-scroll-unlock';
					unlockStyle.textContent = 'html,body{overflow-y:auto!important;overscroll-behavior-y:auto!important;touch-action:pan-x pan-y!important;}';
					(document.head || document.documentElement).appendChild(unlockStyle);
				}
				var roots = [document.documentElement, document.body];
				for (var r = 0; r < roots.length; r++) {
					var elRoot = roots[r];
					if (!elRoot) continue;
					var cs = window.getComputedStyle(elRoot);
					if (cs && (cs.overflowY === 'hidden' || cs.overflow === 'hidden' || cs.overflowY === 'clip')) {
						elRoot.style.setProperty('overflow-y', 'auto', 'important');
						elRoot.style.setProperty('overflow', 'visible auto', 'important');
					}
					if (elRoot === document.body && cs && cs.position === 'fixed') {
						elRoot.style.setProperty('position', 'static', 'important');
					}
					if (cs && cs.touchAction === 'none') {
						elRoot.style.setProperty('touch-action', 'pan-x pan-y', 'important');
					}
				}
			} catch(e) {}
			var s = document.getElementById('tb-preview-style');
			if (!s) {
				s = document.createElement('style');
				s.id = 'tb-preview-style';
				(document.head || document.documentElement).appendChild(s);
			}
			var mode = $mode;
			var sels = $selsJson;
			var customCss = $customJson;
			var focusSel = $focusJson;
			var pickSel = $pickSelJson;
			var hidePrev = $isHidePrev;
			var rules = [];

			if (mode === $PREVIEW_MODE_BEFORE) {
				s.textContent = '';
				return;
			}

			if (mode === $PREVIEW_MODE_AFTER) {
				for (var i = 0; i < sels.length; i++) {
					try {
						document.querySelector(sels[i]);
						rules.push(sels[i] + '{display:none!important;visibility:hidden!important;}');
					} catch(e) {}
				}
				if (customCss) rules.push(customCss);
				s.textContent = rules.join('\n');
				return;
			}

			if (mode === $PREVIEW_MODE_HIGHLIGHT) {
				if (focusSel) {
					try {
						var el = document.querySelector(focusSel);
						if (el) el.scrollIntoView({behavior:'smooth', block:'center'});
						rules.push(focusSel + '{display:block!important;visibility:visible!important;opacity:1!important;outline:3px solid #FF4757!important;outline-offset:-2px!important;box-shadow:inset 0 0 0 9999px rgba(255,71,87,0.28)!important;}');
					} catch(e) {}
				} else {
					for (var j = 0; j < sels.length; j++) {
						try {
							document.querySelector(sels[j]);
							rules.push(sels[j] + '{outline:3px solid #FF4757!important;outline-offset:-2px!important;box-shadow:inset 0 0 0 9999px rgba(245,166,35,0.34)!important;}');
						} catch(e) {}
					}
				}
				s.textContent = rules.join('\n');
				return;
			}

			if (mode === $PREVIEW_MODE_PICK) {
				if (pickSel) {
					try {
						if (hidePrev) {
							rules.push(pickSel + '{display:none!important;visibility:hidden!important;}');
						} else {
							rules.push(pickSel + '{outline:3px solid #2979FF!important;outline-offset:-2px!important;box-shadow:inset 0 0 0 9999px rgba(41,121,255,0.26)!important;}');
						}
					} catch(e) {}
				}
				s.textContent = rules.join('\n');
			}
		})();
	""".trimIndent()
}

private fun buildPickerBootstrapJs(): String {
	return """
		(function(){
			if (window.__tbPickerReady) return;
			window.__tbPickerReady = true;
			window.__tbPickMode = false;
			window.__tbPickedEl = null;

			function cssEsc(v) {
				var s = String(v);
				if (window.CSS && typeof window.CSS.escape === 'function') return window.CSS.escape(s);
				return s.replace(/([^\w-])/g, '\\$1').replace(/^(\d)/, '\\3$1 ').replace(/^-(\d)/, '-\\3$1 ');
			}

			function buildFullXPath(el) {
				var segs = [];
				var cur = el;
				while (cur && cur.nodeType === 1) {
					var tag = (cur.tagName || '').toLowerCase();
					var idx = 1;
					var sib = cur.previousElementSibling;
					while (sib) {
						if ((sib.tagName || '').toLowerCase() === tag) idx++;
						sib = sib.previousElementSibling;
					}
					var sameTagCount = idx;
					var nextSib = cur.nextElementSibling;
					while (nextSib) {
						if ((nextSib.tagName || '').toLowerCase() === tag) sameTagCount++;
						nextSib = nextSib.nextElementSibling;
					}
					segs.unshift(sameTagCount > 1 ? (tag + '[' + idx + ']') : tag);
					cur = cur.parentElement;
				}
				return '/' + segs.join('/');
			}

			function buildStructuralCssPath(el) {
				var segs = [];
				var cur = el;
				var depth = 0;
				while (cur && cur.nodeType === 1 && depth < 12) {
					var tag = (cur.tagName || '').toLowerCase();
					if (tag === 'html') break;
					if (tag === 'body') {
						segs.unshift('body');
						break;
					}
					var idx = 1;
					var sib = cur.previousElementSibling;
					while (sib) {
						if ((sib.tagName || '').toLowerCase() === tag) idx++;
						sib = sib.previousElementSibling;
					}
					var hasSame = idx > 1;
					if (!hasSame) {
						var ns = cur.nextElementSibling;
						while (ns) {
							if ((ns.tagName || '').toLowerCase() === tag) { hasSame = true; break; }
							ns = ns.nextElementSibling;
						}
					}
					segs.unshift(hasSame ? (tag + ':nth-of-type(' + idx + ')') : tag);
					cur = cur.parentElement;
					depth++;
				}
				return segs.join(' > ');
			}

			function buildCandidates(el) {
				var out = [];
				var seen = {};
				function add(sel) {
					if (!sel || seen[sel]) return;
					try {
						var cnt = document.querySelectorAll(sel).length;
						if (cnt > 0) {
							seen[sel] = true;
							out.push({s: sel, c: cnt});
						}
					} catch(e) {}
				}
				var tag = (el.tagName || '').toLowerCase();
				if (el.id && el.id.trim()) {
					add('#' + cssEsc(el.id.trim()));
				}
				if (typeof el.className === 'string' && el.className.trim()) {
					var cls = el.className.trim().split(/\s+/).filter(function(c){ return c && c.length < 48; });
					if (cls.length >= 2) add(tag + '.' + cssEsc(cls[0]) + '.' + cssEsc(cls[1]));
					for (var i = 0; i < Math.min(cls.length, 3); i++) {
						add('.' + cssEsc(cls[i]));
						add(tag + '.' + cssEsc(cls[i]));
					}
				}
				var attrs = ['data-ad-slot', 'data-ad', 'data-testid', 'data-component', 'aria-label', 'name', 'role'];
				for (var a = 0; a < attrs.length; a++) {
					var val = el.getAttribute && el.getAttribute(attrs[a]);
					if (val && val.length <= 48 && val.indexOf('\n') < 0 && val.indexOf('\r') < 0) {
						add(tag + '[' + attrs[a] + '="' + val.replace(/\\/g, '\\\\').replace(/"/g, '\\"') + '"]');
					}
				}
				var structural = buildStructuralCssPath(el);
				if (structural) add(structural);
				if (el.parentElement) {
					var p = el.parentElement;
					var pTag = (p.tagName || '').toLowerCase();
					var pPrefix = p.id ? ('#' + cssEsc(p.id)) : (typeof p.className === 'string' && p.className.trim() ? ('.' + cssEsc(p.className.trim().split(/\s+/)[0])) : pTag);
					if (pPrefix) add(pPrefix + ' > ' + tag);
				}
				add(tag);
				return out.slice(0, 9);
			}

			function emitElement(el) {
				if (!el || el === document.documentElement || el === document.body) return;
				window.__tbPickedEl = el;
				var tag = (el.tagName || '').toLowerCase();
				var id = el.id ? ('#' + el.id) : '';
				var cls = (typeof el.className === 'string' && el.className.trim()) ? ('.' + el.className.trim().split(/\s+/).slice(0,2).join('.')) : '';
				var hasParent = !!(el.parentElement && el.parentElement !== document.body && el.parentElement !== document.documentElement);
				var payload = {
					label: '<' + tag + id + cls + '>',
					xpath: buildFullXPath(el),
					hasParent: hasParent,
					candidates: buildCandidates(el)
				};
				if (window.TbPicker && window.TbPicker.onElementPicked) {
					window.TbPicker.onElementPicked(JSON.stringify(payload));
				}
			}

			window.__tbPickParent = function() {
				if (window.__tbPickedEl && window.__tbPickedEl.parentElement) {
					emitElement(window.__tbPickedEl.parentElement);
				}
			};

			var __tbTouchX = 0, __tbTouchY = 0, __tbDragged = false;
			document.addEventListener('touchstart', function(e) {
				if (e.touches && e.touches.length > 0) {
					__tbTouchX = e.touches[0].clientX;
					__tbTouchY = e.touches[0].clientY;
					__tbDragged = false;
				}
			}, { capture: true, passive: true });
			document.addEventListener('touchmove', function(e) {
				if (e.touches && e.touches.length > 0) {
					var dx = Math.abs(e.touches[0].clientX - __tbTouchX);
					var dy = Math.abs(e.touches[0].clientY - __tbTouchY);
					if (dx > 12 || dy > 12) __tbDragged = true;
				}
			}, { capture: true, passive: true });

			document.addEventListener('click', function(e) {
				if (!window.__tbPickMode) return;
				if (__tbDragged) {
					__tbDragged = false;
					return;
				}
				e.preventDefault();
				e.stopPropagation();
				emitElement(e.target);
			}, true);
		})();
	""".trimIndent()
}

private fun parsePickedElementPayload(raw: String): PickedElementInfo? {
	return runCatching {
		val obj = JSONObject(raw)
		val label = obj.optString("label", "")
		val xpath = obj.optString("xpath", "")
		val hasParent = obj.optBoolean("hasParent", false)
		val arr = obj.optJSONArray("candidates") ?: JSONArray()
		val cands = ArrayList<PickedSelectorCandidate>(arr.length())
		for (i in 0 until arr.length()) {
			val item = arr.optJSONObject(i) ?: continue
			val sel = item.optString("s", "").trim()
			val cnt = item.optInt("c", 0)
			if (sel.isNotEmpty() && cnt > 0)
				cands.add(PickedSelectorCandidate(sel, cnt))
		}
		PickedElementInfo(label, xpath, hasParent, cands)
	}.getOrNull()
}

private fun buildDomScanJs(selectors: List<String>): String {
	val arr = JSONArray(selectors)
	return """
		(function(){
			var sels = $arr;
			var out = [];
			for (var i = 0; i < sels.length; i++) {
				var sel = sels[i];
				try {
					var nodes = document.querySelectorAll(sel);
					if (nodes && nodes.length > 0) {
						var first = nodes[0];
						var tag = (first.tagName || '').toLowerCase();
						var id = first.id ? ('#' + first.id) : '';
						var cls = (typeof first.className === 'string' && first.className.trim()) ? ('.' + first.className.trim().split(/\s+/).slice(0,2).join('.')) : '';
						var txt = (first.innerText || '').replace(/\s+/g, ' ').trim().slice(0, 36);
						out.push({s: sel, c: nodes.length, p: '<' + tag + id + cls + '>' + (txt ? ' ' + txt : '')});
					}
				} catch(e) {}
			}
			return JSON.stringify(out);
		})();
	""".trimIndent()
}

private fun parseDomScanResult(rawJsResult: String?): Map<String, DomSelectorHit> {
	if (rawJsResult.isNullOrBlank() || rawJsResult == "null")
		return emptyMap()
	return runCatching {
		val unwrapped = if (rawJsResult.startsWith("\"") && rawJsResult.endsWith("\"")) {
			org.json.JSONTokener(rawJsResult).nextValue() as? String ?: return emptyMap()
		} else {
			rawJsResult
		}
		val arr = JSONArray(unwrapped)
		val out = HashMap<String, DomSelectorHit>(arr.length())
		for (i in 0 until arr.length()) {
			val o = arr.optJSONObject(i) ?: continue
			val sel = o.optString("s", "")
			val cnt = o.optInt("c", 0)
			val prev = o.optString("p", "")
			if (sel.isNotEmpty() && cnt > 0)
				out[sel] = DomSelectorHit(cnt, prev)
		}
		out
	}.getOrDefault(emptyMap())
}
