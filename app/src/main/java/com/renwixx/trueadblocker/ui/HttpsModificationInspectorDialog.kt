package com.renwixx.trueadblocker.ui

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.renwixx.trueadblocker.net.HtmlModificationStore
import com.renwixx.trueadblocker.ui.i18n.tr
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import org.json.JSONArray

private const val PREVIEW_MODE_AFTER = 0
private const val PREVIEW_MODE_HIGHLIGHT = 1
private const val PREVIEW_MODE_BEFORE = 2

private data class DomSelectorHit(
	val count: Int,
	val preview: String,
)

private data class InspectorSelectorRow(
	val selector: String,
	val isCustom: Boolean,
	val isDomainRule: Boolean,
	val isExcludedOnSite: Boolean,
	val isExcludedGlobally: Boolean,
	val domHit: DomSelectorHit?,
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HttpsModificationInspectorDialog(
	vm: MainViewModel,
	entry: InspectedEntry,
	onDismiss: () -> Unit,
) {
	val s = tr()
	val m = s.main
	val cfg by vm.config.collectAsState()
	val accent = MaterialTheme.colorScheme.primary
	val host = remember(entry.target) {
		entry.target.substringBefore('/').trim().lowercase().trimEnd('.')
	}
	val record = remember(entry.target, host) {
		HtmlModificationStore.findForTargetOrHost(entry.target, host)
	}
	val hasHtmlSnapshot = !record?.originalHtml.isNullOrBlank()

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
	var previewMode by remember { mutableIntStateOf(PREVIEW_MODE_HIGHLIGHT) }
	var focusedSelector by remember { mutableStateOf<String?>(null) }
	var searchQuery by remember { mutableStateOf("") }
	var newSelectorInput by remember { mutableStateOf("") }
	var domHits by remember { mutableStateOf<Map<String, DomSelectorHit>>(emptyMap()) }
	var webViewRef by remember { mutableStateOf<WebView?>(null) }
	var isWebLoaded by remember { mutableStateOf(false) }

	val candidateSelectorsForScan = remember(plan, record, cfg.customDomainCosmeticSelectors, cfg.cosmeticSelectorExceptions) {
		val ordered = LinkedHashSet<String>()
		ordered.addAll(plan.listDomainSelectorsAll)
		cfg.customDomainCosmeticSelectors[host]?.let { ordered.addAll(it) }
		record?.domainSelectors?.let { ordered.addAll(it) }
		record?.matchedGenericSelectors?.let { ordered.addAll(it) }
		cfg.cosmeticSelectorExceptions[host]?.let { ordered.addAll(it) }
		ordered.take(180)
	}

	val selectorRows = remember(
		candidateSelectorsForScan,
		plan,
		cfg.customDomainCosmeticSelectors,
		cfg.cosmeticSelectorExceptions,
		domHits,
		searchQuery,
	) {
		val customSet = cfg.customDomainCosmeticSelectors[host].orEmpty()
		val siteEx = cfg.cosmeticSelectorExceptions[host].orEmpty()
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

	val effectivePreviewCss = remember(previewMode, focusedSelector, plan, candidateSelectorsForScan, domHits) {
		buildPreviewOverlayCss(
			mode = previewMode,
			focusedSelector = focusedSelector,
			compiledActiveCss = plan.compiledCss,
			activeSelectors = (plan.activeDomainSelectors + plan.activeCustomDomainSelectors +
				(record?.matchedGenericSelectors?.filterNot { plan.excludedSelectors.contains(it) }.orEmpty()))
				.distinct()
				.ifEmpty { domHits.keys.filterNot { plan.excludedSelectors.contains(it) } },
		)
	}

	LaunchedEffect(isWebLoaded, effectivePreviewCss, webViewRef) {
		val wv = webViewRef ?: return@LaunchedEffect
		if (!isWebLoaded)
			return@LaunchedEffect
		val js = buildApplyStyleJs(effectivePreviewCss, focusedSelector)
		wv.evaluateJavascript(js, null)
	}

	DisposableEffect(Unit) {
		onDispose {
			runCatching {
				webViewRef?.stopLoading()
				webViewRef?.destroy()
			}
			webViewRef = null
		}
	}

	Dialog(
		onDismissRequest = onDismiss,
		properties = DialogProperties(usePlatformDefaultWidth = false),
	) {
		Surface(
			color = MaterialTheme.colorScheme.background,
			modifier = Modifier.fillMaxSize(),
		) {
			Column(modifier = Modifier.fillMaxSize()) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 14.dp, vertical = 10.dp),
				) {
					Icon(
						imageVector = Icons.Default.AutoFixHigh,
						contentDescription = null,
						tint = ShieldAmber,
						modifier = Modifier.size(22.dp),
					)
					Spacer(Modifier.width(10.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(
							text = m.inspectorTitle,
							fontWeight = FontWeight.Bold,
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
						Icon(Icons.Default.Close, contentDescription = m.close)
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
						text = { Text(m.inspectorTabElements, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
					)
					Tab(
						selected = activeTab == 1,
						onClick = { activeTab = 1 },
						text = { Text(m.inspectorTabPreview, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
					)
				}

				Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
					if (hasHtmlSnapshot) {
						Column(
							modifier = Modifier
								.fillMaxSize()
								.then(if (activeTab == 1) Modifier else Modifier.height(0.dp)),
						) {
							Row(
								horizontalArrangement = Arrangement.spacedBy(8.dp),
								verticalAlignment = Alignment.CenterVertically,
								modifier = Modifier
									.fillMaxWidth()
									.padding(horizontal = 12.dp, vertical = 8.dp),
							) {
								FilterChip(
									selected = previewMode == PREVIEW_MODE_AFTER && focusedSelector == null,
									onClick = {
										focusedSelector = null
										previewMode = PREVIEW_MODE_AFTER
									},
									label = { Text(m.inspectorModeAfter, fontSize = 12.sp, maxLines = 1, softWrap = false) },
									colors = FilterChipDefaults.filterChipColors(
										selectedContainerColor = ShieldGreen.copy(alpha = 0.2f),
										selectedLabelColor = ShieldGreen,
									),
								)
								FilterChip(
									selected = previewMode == PREVIEW_MODE_HIGHLIGHT,
									onClick = { previewMode = PREVIEW_MODE_HIGHLIGHT },
									label = { Text(m.inspectorModeHighlight, fontSize = 12.sp, maxLines = 1, softWrap = false) },
									colors = FilterChipDefaults.filterChipColors(
										selectedContainerColor = ShieldAmber.copy(alpha = 0.22f),
										selectedLabelColor = ShieldAmber,
									),
								)
								FilterChip(
									selected = previewMode == PREVIEW_MODE_BEFORE,
									onClick = {
										focusedSelector = null
										previewMode = PREVIEW_MODE_BEFORE
									},
									label = { Text(m.inspectorModeBefore, fontSize = 12.sp, maxLines = 1, softWrap = false) },
								)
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
										Text(if (isEx) m.inspectorEnableRule else m.inspectorDisableSite, fontSize = 11.5.sp)
									}
									IconButton(onClick = { focusedSelector = null }, modifier = Modifier.size(28.dp)) {
										Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
									}
								}
							}

							AndroidView(
								modifier = Modifier.weight(1f).fillMaxWidth(),
								factory = { ctx ->
									WebView(ctx).apply {
										layoutParams = ViewGroup.LayoutParams(
											ViewGroup.LayoutParams.MATCH_PARENT,
											ViewGroup.LayoutParams.MATCH_PARENT,
										)
										settings.javaScriptEnabled = true
										settings.allowFileAccess = false
										settings.allowContentAccess = false
										settings.domStorageEnabled = false
										settings.loadWithOverviewMode = true
										settings.useWideViewPort = true
										settings.builtInZoomControls = true
										settings.displayZoomControls = false
										webViewClient = object : WebViewClient() {
											override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
												return true
											}

											override fun onPageFinished(view: WebView?, url: String?) {
												isWebLoaded = true
												val scanJs = buildDomScanJs(candidateSelectorsForScan)
												view?.evaluateJavascript(scanJs) { rawJson ->
													domHits = parseDomScanResult(rawJson)
												}
												val applyJs = buildApplyStyleJs(effectivePreviewCss, focusedSelector)
												view?.evaluateJavascript(applyJs, null)
											}
										}
										webViewRef = this
										loadDataWithBaseURL(
											record!!.url,
											record.originalHtml,
											"text/html",
											"utf-8",
											null,
										)
									}
								},
							)
						}
					} else if (activeTab == 1) {
						Box(
							contentAlignment = Alignment.Center,
							modifier = Modifier.fillMaxSize().padding(28.dp),
						) {
							Text(
								text = m.inspectorNoSnapshot,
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
											Text(m.inspectorSiteCosmetic, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
											Text(m.inspectorSiteCosmeticSub, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
											Text(m.inspectorSiteGeneric, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
											Text(m.inspectorSiteGenericSub, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
											Text(m.inspectorSiteTrackParams, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
											Text(m.inspectorSiteTrackParamsSub, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
										Text(m.inspectorRemovedParams, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = ShieldAmber)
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
																text = "${m.inspectorOriginalValue}: ${origVal.ifEmpty { m.inspectorEmptyValue }}",
																fontSize = 11.5.sp,
																fontFamily = FontFamily.Monospace,
																color = MaterialTheme.colorScheme.onSurfaceVariant,
																maxLines = 2,
																overflow = TextOverflow.Ellipsis,
															)
														}
														if (isExGlobal || isExSite) {
															Text(
																text = if (isExGlobal) m.inspectorDisabledGlobal else m.inspectorDisabledSite,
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
															text = if (isExGlobal) m.inspectorEnableGlobal else m.inspectorDisableGlobal,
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
										placeholder = { Text(m.inspectorAddSelectorHint, fontSize = 12.5.sp) },
										singleLine = true,
										modifier = Modifier.weight(1f),
									)
									IconButton(
										onClick = {
											val clean = newSelectorInput.trim()
											if (clean.isNotEmpty()) {
												vm.addCustomDomainCosmeticSelector(host, clean)
												newSelectorInput = ""
											}
										},
									) {
										Icon(Icons.Default.Add, contentDescription = null, tint = accent)
									}
								}
							}

							if (candidateSelectorsForScan.size > 6) {
								item {
									OutlinedTextField(
										value = searchQuery,
										onValueChange = { searchQuery = it },
										placeholder = { Text(m.inspectorSearchHint, fontSize = 12.5.sp) },
										singleLine = true,
										modifier = Modifier.fillMaxWidth(),
									)
								}
							}

							if (selectorRows.isEmpty()) {
								item {
									Text(
										text = m.inspectorEmptySelectors,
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
															row.isCustom -> m.inspectorTagCustom
															row.isDomainRule -> m.inspectorTagSite
															else -> m.inspectorTagGeneric
														}
													)
													if (row.domHit != null && row.domHit.count > 0)
														append(" • ${row.domHit.count} ${m.inspectorElementsUnit}")
													if (row.isExcludedGlobally)
														append(" • ${m.inspectorDisabledGlobal}")
													else if (row.isExcludedOnSite)
														append(" • ${m.inspectorDisabledSite}")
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
											if (hasHtmlSnapshot) {
												IconButton(
													onClick = {
														focusedSelector = row.selector
														previewMode = PREVIEW_MODE_HIGHLIGHT
														activeTab = 1
													},
												) {
													Icon(
														Icons.Default.Visibility,
														contentDescription = m.inspectorModeHighlight,
														tint = ShieldAmber,
														modifier = Modifier.size(19.dp),
													)
												}
											}
											if (row.isCustom) {
												IconButton(onClick = { vm.removeCustomDomainCosmeticSelector(host, row.selector) }) {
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
														text = if (row.isExcludedGlobally) m.inspectorEnableGlobal else m.inspectorDisableGlobal,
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
}

private fun buildPreviewOverlayCss(
	mode: Int,
	focusedSelector: String?,
	compiledActiveCss: String,
	activeSelectors: List<String>,
): String {
	if (mode == PREVIEW_MODE_BEFORE)
		return ""
	if (mode == PREVIEW_MODE_AFTER)
		return compiledActiveCss

	val focus = focusedSelector?.trim().orEmpty()
	if (focus.isNotEmpty()) {
		return "$focus{display:block!important;visibility:visible!important;opacity:1!important;outline:3px solid #FF4757!important;outline-offset:-2px!important;background:rgba(255,71,87,0.22)!important;}"
	}
	if (activeSelectors.isEmpty())
		return ""
	return "${activeSelectors.joinToString(",")}{outline:2px dashed #F5A623!important;outline-offset:-2px!important;background:rgba(245,166,35,0.18)!important;}"
}

private fun buildApplyStyleJs(css: String, focusedSelector: String?): String {
	val escapedCss = css
		.replace("\\", "\\\\")
		.replace("'", "\\'")
		.replace("\n", "\\n")
		.replace("\r", "")
	val scrollSnippet = if (!focusedSelector.isNullOrBlank()) {
		val escapedSel = focusedSelector.replace("\\", "\\\\").replace("'", "\\'")
		"try{var el=document.querySelector('$escapedSel');if(el){el.scrollIntoView({behavior:'smooth',block:'center'});}}catch(e){}"
	} else {
		""
	}
	return "(function(){var s=document.getElementById('tb-preview-style');if(!s){s=document.createElement('style');s.id='tb-preview-style';(document.head||document.documentElement).appendChild(s);}s.textContent='$escapedCss';$scrollSnippet})();"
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
