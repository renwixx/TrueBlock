package com.renwixx.trueadblocker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.paging.compose.collectAsLazyPagingItems
import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.DNS_PRESETS
import com.renwixx.trueadblocker.data.MODE_REGEX
import com.renwixx.trueadblocker.data.MODE_WILDCARD
import com.renwixx.trueadblocker.net.AdBlockVpnService
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext


@Composable
internal fun CustomRulesSubView(
	vm: MainViewModel,
	onBack: () -> Unit,
) {
	val ctx = LocalContext.current
	val rf by vm.ruleFilter.collectAsState()
	val installedApps by vm.installedApps.collectAsState()
	val pagedRules = vm.pagedCustomRules.collectAsLazyPagingItems()
	val accent = MaterialTheme.colorScheme.primary

	var editingRule by remember { mutableStateOf<CustomRule?>(null) }
	var isCreatingNew by remember { mutableStateOf(false) }

	Scaffold(
		containerColor = Color.Transparent,
		contentWindowInsets = WindowInsets(0, 0, 0, 0),
		floatingActionButton = {
			FloatingActionButton(
				onClick = { isCreatingNew = true },
				containerColor = accent,
				contentColor = MaterialTheme.colorScheme.onPrimary,
			) {
				Icon(Icons.Default.Add, contentDescription = stringResource(R.string.rule_new_title))
			}
		},
	) { innerPad ->
		Column(
			modifier = Modifier
				.fillMaxSize()
				.padding(innerPad),
		) {
			ScreenHeader(
				title = stringResource(R.string.adv_custom_rules),
				onBack = onBack,
			) {
				IconButton(onClick = { isCreatingNew = true }) {
					Icon(Icons.Default.Add, contentDescription = ctx.getString(R.string.rule_new_title))
				}
			}

			OutlinedTextField(
				value = rf.query,
				onValueChange = { q -> vm.updateRuleFilter { it.copy(query = q) } },
				placeholder = { Text(stringResource(R.string.rules_search_hint)) },
				singleLine = true,
				leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
				trailingIcon = {
					if (rf.query.isNotEmpty()) {
						IconButton(onClick = { vm.updateRuleFilter { it.copy(query = "") } }) {
							Icon(Icons.Default.Close, contentDescription = ctx.getString(R.string.clear_button))
						}
					}
				},
				modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
			)

			TabRow(
				selectedTabIndex = rf.tabIndex,
				containerColor = Color.Transparent,
				contentColor = accent,
				indicator = { pos ->
					TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[rf.tabIndex]), color = accent)
				},
			) {
				Tab(
					selected = rf.tabIndex == 0,
					onClick = { vm.updateRuleFilter { it.copy(tabIndex = 0) } },
					text = { Text(stringResource(R.string.rules_tab_all), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
				)
				Tab(
					selected = rf.tabIndex == 1,
					onClick = { vm.updateRuleFilter { it.copy(tabIndex = 1) } },
					text = { Text(stringResource(R.string.rules_tab_blocked), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
				)
				Tab(
					selected = rf.tabIndex == 2,
					onClick = { vm.updateRuleFilter { it.copy(tabIndex = 2) } },
					text = { Text(stringResource(R.string.rules_tab_allowed), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
				)
				Tab(
					selected = rf.tabIndex == 3,
					onClick = { vm.updateRuleFilter { it.copy(tabIndex = 3) } },
					text = { Text(stringResource(R.string.rules_tab_routes), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
				)
			}

			if (pagedRules.itemCount == 0) {
				Box(
					contentAlignment = Alignment.Center,
					modifier = Modifier.fillMaxSize().padding(32.dp),
				) {
					Text(
						text = stringResource(R.string.rules_empty),
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						fontSize = 14.sp,
					)
				}
			} else {
				LazyColumn(
					modifier = Modifier.fillMaxSize(),
					contentPadding = PaddingValues(bottom = 84.dp),
				) {
					items(
						count = pagedRules.itemCount,
						key = { idx -> pagedRules.peek(idx)?.id ?: (-idx.toLong()) },
						contentType = { "custom_rule" },
					) { idx ->
						val rule = pagedRules[idx] ?: return@items
						CustomRuleRow(
							rule = rule,
							resolveAppLabel = { pkg -> vm.appLabelFast(pkg) },
							onEdit = { editingRule = rule },
							onToggle = { vm.toggleCustomRuleEnabled(rule) },
							onDelete = { vm.deleteCustomRule(rule.id) },
						)
						HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
					}
				}
			}
		}
	}

	if (isCreatingNew) {
		RuleEditorDialog(
			initialRule = null,
			prefillPattern = if (rf.tabIndex == 3) "example.com/ad*" else "",
			prefillIsAllow = rf.tabIndex == 2,
			installedApps = installedApps,
			resolveAppLabel = { pkg -> vm.appLabelFast(pkg) },
			onDismiss = { isCreatingNew = false },
			onSave = { r ->
				vm.saveCustomRule(r)
				isCreatingNew = false
			},
		)
	}

	editingRule?.let { existing ->
		RuleEditorDialog(
			initialRule = existing,
			installedApps = installedApps,
			resolveAppLabel = { pkg -> vm.appLabelFast(pkg) },
			onDismiss = { editingRule = null },
			onSave = { updated ->
				vm.saveCustomRule(updated)
				editingRule = null
			},
		)
	}
}

@Composable
private fun CustomRuleRow(
	rule: CustomRule,
	resolveAppLabel: (String) -> String,
	onEdit: () -> Unit,
	onToggle: () -> Unit,
	onDelete: () -> Unit,
) {
	val modeLabel = when (rule.matchMode) {
		MODE_WILDCARD -> stringResource(R.string.rule_mode_wildcard).uppercase()
		MODE_REGEX -> stringResource(R.string.rule_mode_regex).uppercase()
		else -> stringResource(R.string.rule_mode_exact).uppercase()
	}

	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.clickable(onClick = onEdit)
			.padding(horizontal = 12.dp, vertical = 8.dp),
	) {
		Icon(
			imageVector = if (rule.isAllow) Icons.Default.Shield else Icons.Default.Block,
			contentDescription = null,
			tint = if (rule.isAllow) ShieldGreen else ShieldRed,
			modifier = Modifier.size(22.dp),
		)
		Spacer(Modifier.width(10.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = rule.pattern,
				fontWeight = FontWeight.Medium,
				fontSize = 13.5.sp,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			val targetApps = rule.targetAppSet()
			val sub = buildString {
				append(if (rule.isAllow) "${stringResource(R.string.rule_allow_exception).uppercase()} • " else "${stringResource(R.string.rule_block).uppercase()} • ")
				append(modeLabel)
				if (rule.isRoute)
					append(" • ").append(stringResource(R.string.rule_route_tag))
				if (targetApps.isNotEmpty()) {
					val appDesc = if (targetApps.size == 1) resolveAppLabel(targetApps.first()) else "${targetApps.size} ${stringResource(R.string.rule_apps_unit)}"
					append(" • ").append(appDesc)
				}
				if (rule.note.isNotBlank())
					append(" • ").append(rule.note)
			}
			Text(
				text = sub,
				fontSize = 11.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		IconButton(onClick = onEdit) {
			Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.btn_edit), modifier = Modifier.size(19.dp))
		}
		Switch(checked = rule.isEnabled, onCheckedChange = { onToggle() })
		IconButton(onClick = onDelete) {
			Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.btn_delete), tint = ShieldRed, modifier = Modifier.size(20.dp))
		}
	}
}

@Composable
internal fun HttpsSetupSubView(
	vm: MainViewModel,
	onBack: () -> Unit,
	onSaveCaFile: () -> Unit,
	onOpenSystemSecuritySettings: () -> Unit,
) {
	val ctx = LocalContext.current
	val cfg by vm.config.collectAsState()
	val ca by vm.caStatus.collectAsState()
	val accent = MaterialTheme.colorScheme.primary
	var pinnedHosts by remember { mutableStateOf(AdBlockVpnService.instance?.pinnedHosts() ?: emptySet()) }

	val lifecycleOwner = LocalLifecycleOwner.current
	DisposableEffect(lifecycleOwner) {
		val obs = LifecycleEventObserver { _, event ->
			if (event == Lifecycle.Event.ON_RESUME) {
				vm.ca.refreshInstallState()
				pinnedHosts = AdBlockVpnService.instance?.pinnedHosts() ?: emptySet()
			}
		}
		lifecycleOwner.lifecycle.addObserver(obs)
		onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
	}

	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(title = stringResource(R.string.https_title), onBack = onBack)
		Column(
			modifier = Modifier
				.fillMaxSize()
				.verticalScroll(rememberScrollState())
				.padding(horizontal = 16.dp, vertical = 8.dp),
		) {
			SettingSwitchCard(
				title = stringResource(R.string.https_enable_title),
				subtitle = stringResource(R.string.https_enable_sub),
				isChecked = cfg.isHttpsFiltering,
				onToggle = { enabled ->
					if (enabled && !ca.isReady)
						vm.generateCa()
					vm.prefs.update { it.copy(isHttpsFiltering = enabled) }
				},
			)

			Spacer(Modifier.height(10.dp))

			SettingSwitchCard(
				title = stringResource(R.string.https_strip_quic_title),
				subtitle = stringResource(R.string.https_strip_quic_sub),
				isChecked = cfg.isStripHttpsDnsRecord,
				onToggle = { enabled ->
					vm.prefs.update { it.copy(isStripHttpsDnsRecord = enabled) }
				},
			)

			Spacer(Modifier.height(16.dp))

			Column(
				modifier = Modifier
					.fillMaxWidth()
					.clip(RoundedCornerShape(14.dp))
					.background(MaterialTheme.colorScheme.surface)
					.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
					.padding(16.dp),
			) {
				Text(stringResource(R.string.https_ca_title), fontWeight = FontWeight.Bold, fontSize = 16.sp)
				Spacer(Modifier.height(6.dp))
				if (ca.isReady) {
					Text(
						text = if (ca.isInstalledInSystem) stringResource(R.string.https_ca_installed) else stringResource(R.string.https_ca_not_installed),
						color = if (ca.isInstalledInSystem) ShieldGreen else ShieldRed,
						fontSize = 12.5.sp,
						fontWeight = FontWeight.Bold,
					)
					val exp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ca.validUntilMillis))
					Text("${stringResource(R.string.https_valid_until)}: $exp", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
					Text("SHA-256: ${ca.sha256Fingerprint}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
				} else {
					Text(stringResource(R.string.https_ca_not_generated), color = ShieldRed, fontSize = 13.sp)
				}

				Spacer(Modifier.height(12.dp))
				Text(
					text = stringResource(R.string.https_install_guide),
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)

				Spacer(Modifier.height(14.dp))
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					OutlinedButton(onClick = { vm.generateCa() }) {
						Text(if (ca.isReady) ctx.getString(R.string.https_regen_ca) else ctx.getString(R.string.https_gen_ca), maxLines = 1, overflow = TextOverflow.Ellipsis)
					}
					if (ca.isReady) {
						Button(onClick = onSaveCaFile) {
							Text(stringResource(R.string.https_save_crt), maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}
				}
				if (ca.isReady) {
					Spacer(Modifier.height(8.dp))
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Button(onClick = onOpenSystemSecuritySettings) {
							Text(stringResource(R.string.https_open_sec), maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
						OutlinedButton(onClick = { vm.ca.refreshInstallState() }) {
							Text(ctx.getString(R.string.https_recheck), maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}
				}
			}

			Spacer(Modifier.height(16.dp))

			Column(
				modifier = Modifier
					.fillMaxWidth()
					.clip(RoundedCornerShape(14.dp))
					.background(MaterialTheme.colorScheme.surface)
					.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
					.padding(16.dp),
			) {
				Text(stringResource(R.string.https_pinned_title), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
				Text(
					text = stringResource(R.string.https_pinned_sub, pinnedHosts.size),
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				if (pinnedHosts.isNotEmpty()) {
					Spacer(Modifier.height(8.dp))
					Text(
						text = pinnedHosts.take(15).joinToString(", "),
						fontSize = 11.sp,
						color = accent,
					)
					Spacer(Modifier.height(8.dp))
					OutlinedButton(onClick = {
						AdBlockVpnService.instance?.clearPinnedHosts()
						pinnedHosts = emptySet()
					}) {
						Text(ctx.getString(R.string.https_clear_pinned))
					}
				}
			}
		}
	}
}

@Composable
internal fun AppsSubView(
	vm: MainViewModel,
	onBack: () -> Unit,
	onOpenProxies: () -> Unit,
) {
	LaunchedEffect(Unit) {
		vm.loadInstalledAppsIfNeeded()
	}

	val ctx = LocalContext.current
	val apps by vm.installedApps.collectAsState()
	val installedSet by vm.installedPkgSet.collectAsState()
	val isLoading by vm.isAppsLoading.collectAsState()
	val cfg by vm.config.collectAsState()
	val tlsRejectedApps by vm.tlsRejectedApps.collectAsState()
	val accent = MaterialTheme.colorScheme.primary

	var tabIdx by remember { mutableIntStateOf(0) }
	var query by remember { mutableStateOf("") }
	var filterMode by remember { mutableIntStateOf(0) }

	val proxiedAppSet = remember(cfg.proxies) {
		val pSet = HashSet<String>()
		for (p in cfg.proxies) {
			if (p.isEnabled && !p.isAllApps)
				pSet.addAll(p.appPackages)
		}
		pSet
	}

	val bypassedCnt = remember(cfg.bypassedApps, installedSet) {
		if (installedSet.isEmpty()) cfg.bypassedApps.size else cfg.bypassedApps.count { installedSet.contains(it) }
	}
	val httpsCnt = remember(cfg.httpsInspectedApps, installedSet) {
		if (installedSet.isEmpty()) cfg.httpsInspectedApps.size else cfg.httpsInspectedApps.count { installedSet.contains(it) }
	}
	val fwCnt = remember(cfg.firewallWifiApps, cfg.firewallMobileApps, installedSet) {
		val union = cfg.firewallWifiApps + cfg.firewallMobileApps
		if (installedSet.isEmpty()) union.size else union.count { installedSet.contains(it) }
	}
	val proxyCnt = remember(proxiedAppSet, installedSet) {
		if (installedSet.isEmpty()) proxiedAppSet.size else proxiedAppSet.count { installedSet.contains(it) }
	}

	val filtered = remember(
		apps,
		tabIdx,
		query,
		filterMode,
		cfg.bypassedApps,
		cfg.httpsInspectedApps,
		cfg.firewallWifiApps,
		cfg.firewallMobileApps,
		proxiedAppSet,
	) {
		apps.filter { a ->
			val tabMatch = if (tabIdx == 0) !a.isSystem else a.isSystem
			val qMatch = query.isBlank() ||
				a.label.contains(query, ignoreCase = true) ||
				a.packageName.contains(query, ignoreCase = true)
			val fMatch = when (filterMode) {
				1 -> cfg.bypassedApps.contains(a.packageName)
				2 -> cfg.httpsInspectedApps.contains(a.packageName)
				3 -> cfg.firewallWifiApps.contains(a.packageName) || cfg.firewallMobileApps.contains(a.packageName)
				4 -> proxiedAppSet.contains(a.packageName)
				else -> true
			}
			tabMatch && qMatch && fMatch
		}
	}

	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(
			title = stringResource(R.string.adv_apps_policy),
			onBack = onBack,
		) {
			TextButton(onClick = onOpenProxies) {
				Text(stringResource(R.string.proxies_short), fontSize = 12.5.sp)
			}
		}

		OutlinedTextField(
			value = query,
			onValueChange = { query = it },
			placeholder = { Text(stringResource(R.string.apps_search_hint)) },
			leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
			singleLine = true,
			modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
		)

		Row(
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			modifier = Modifier
				.horizontalScroll(rememberScrollState())
				.padding(horizontal = 16.dp, vertical = 4.dp),
		) {
			FilterChip(
				selected = filterMode == 0,
				onClick = { filterMode = 0 },
				label = { Text("${stringResource(R.string.filter_all)} (${apps.size})", maxLines = 1, softWrap = false) },
			)
			FilterChip(
				selected = filterMode == 1,
				onClick = { filterMode = 1 },
				label = { Text("${stringResource(R.string.apps_bypass)} ($bypassedCnt)", maxLines = 1, softWrap = false) },
			)
			FilterChip(
				selected = filterMode == 2,
				onClick = { filterMode = 2 },
				label = { Text("HTTPS ($httpsCnt)", maxLines = 1, softWrap = false) },
			)
			FilterChip(
				selected = filterMode == 3,
				onClick = { filterMode = 3 },
				label = { Text("${stringResource(R.string.firewall_off)} ($fwCnt)", maxLines = 1, softWrap = false) },
			)
			FilterChip(
				selected = filterMode == 4,
				onClick = { filterMode = 4 },
				label = { Text("${stringResource(R.string.apps_proxy)} ($proxyCnt)", maxLines = 1, softWrap = false) },
			)
		}

		TabRow(
			selectedTabIndex = tabIdx,
			containerColor = Color.Transparent,
			contentColor = accent,
			indicator = { pos ->
				TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[tabIdx]), color = accent)
			},
		) {
			Tab(selected = tabIdx == 0, onClick = { tabIdx = 0 }, text = { Text(ctx.getString(R.string.apps_tab_installed), maxLines = 1, overflow = TextOverflow.Ellipsis) })
			Tab(selected = tabIdx == 1, onClick = { tabIdx = 1 }, text = { Text(ctx.getString(R.string.apps_tab_system), maxLines = 1, overflow = TextOverflow.Ellipsis) })
		}

		if (isLoading) {
			Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
				CircularProgressIndicator()
			}
		} else {
			LazyColumn(modifier = Modifier.fillMaxSize()) {
				items(filtered, key = { it.packageName }, contentType = { "app_row" }) { appItem ->
					val isBypassed = cfg.bypassedApps.contains(appItem.packageName)
					val isHttps = cfg.httpsInspectedApps.contains(appItem.packageName)
					val isTlsRejected = isHttps && tlsRejectedApps.contains(appItem.packageName)
					val isNonBrowserHttps = isHttps && !com.renwixx.trueadblocker.data.DEFAULT_BROWSER_PACKAGES.contains(appItem.packageName)
					val isFwWifi = cfg.firewallWifiApps.contains(appItem.packageName)
					val isFwMob = cfg.firewallMobileApps.contains(appItem.packageName)
					val isProxied = proxiedAppSet.contains(appItem.packageName)
					val cachedBmp = remember(appItem.packageName) { vm.getCachedAppIcon(appItem.packageName) }
					val iconBmp by produceState(initialValue = cachedBmp, key1 = appItem.packageName) {
						if (value == null)
							value = vm.getAppIcon(appItem.packageName)
					}

					Column(
						modifier = Modifier
							.fillMaxWidth()
							.padding(horizontal = 14.dp, vertical = 8.dp),
					) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							val bmp = iconBmp
							if (bmp != null) {
								Image(
									bitmap = bmp,
									contentDescription = null,
									modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
								)
							} else {
								Box(
									modifier = Modifier
										.size(34.dp)
										.clip(RoundedCornerShape(8.dp))
										.background(MaterialTheme.colorScheme.surface),
								)
							}
							Spacer(Modifier.width(10.dp))
							Column(modifier = Modifier.weight(1f)) {
								Text(appItem.label, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
								Text(appItem.packageName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
								if (isTlsRejected) {
									Row(
										verticalAlignment = Alignment.CenterVertically,
										horizontalArrangement = Arrangement.spacedBy(4.dp),
									) {
										Icon(
											imageVector = Icons.Default.WarningAmber,
											contentDescription = null,
											tint = ShieldAmber,
											modifier = Modifier.size(14.dp),
										)
										Text(
											text = ctx.getString(R.string.apps_https_rejected),
											fontSize = 11.sp,
											color = ShieldAmber,
											fontWeight = FontWeight.Medium,
										)
									}
								} else if (isNonBrowserHttps) {
									Text(
										text = ctx.getString(R.string.apps_https_may_not_trust),
										fontSize = 10.5.sp,
										color = MaterialTheme.colorScheme.onSurfaceVariant,
									)
								}
							}
						}

						Spacer(Modifier.height(6.dp))
						Row(
							horizontalArrangement = Arrangement.spacedBy(6.dp),
							modifier = Modifier.horizontalScroll(rememberScrollState()),
						) {
							AppPolicyPill(
								label = ctx.getString(R.string.apps_bypass),
								isActive = isBypassed,
								activeColor = accent,
								onClick = { vm.toggleAppBypass(appItem.packageName) },
							)
							AppPolicyPill(
								label = "HTTPS",
								isActive = isHttps,
								activeColor = if (isTlsRejected) ShieldAmber else ShieldGreen,
								onClick = { vm.toggleAppHttpsInspect(appItem.packageName) },
							)
							AppPolicyPill(
								label = ctx.getString(R.string.apps_fw_wifi),
								isActive = isFwWifi,
								activeColor = ShieldRed,
								onClick = { vm.toggleAppFirewallWifi(appItem.packageName) },
							)
							AppPolicyPill(
								label = ctx.getString(R.string.apps_fw_mobile),
								isActive = isFwMob,
								activeColor = ShieldRed,
								onClick = { vm.toggleAppFirewallMobile(appItem.packageName) },
							)
							AppPolicyPill(
								label = ctx.getString(R.string.apps_proxy),
								isActive = isProxied,
								activeColor = accent,
								onClick = {
									if (!vm.toggleAppInPrimaryProxy(appItem.packageName))
										onOpenProxies()
								},
							)
						}
					}
					HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
				}
			}
		}
	}
}

@Composable
private fun AppPolicyPill(
	label: String,
	isActive: Boolean,
	activeColor: Color,
	onClick: () -> Unit,
) {
	val bg = if (isActive) activeColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
	val borderCol = if (isActive) activeColor else MaterialTheme.colorScheme.outline
	val txtCol = if (isActive) activeColor else MaterialTheme.colorScheme.onSurfaceVariant

	Box(
		modifier = Modifier
			.clip(RoundedCornerShape(8.dp))
			.background(bg)
			.border(1.dp, borderCol, RoundedCornerShape(8.dp))
			.clickable(onClick = onClick)
			.padding(horizontal = 10.dp, vertical = 4.dp),
	) {
		Text(
			text = label,
			fontSize = 11.sp,
			fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
			color = txtCol,
			maxLines = 1,
			softWrap = false,
		)
	}
}

@Composable
internal fun NetworksSubView(
	vm: MainViewModel,
	onBack: () -> Unit,
) {
	val cfg by vm.config.collectAsState()
	val tlsRejectedApps by vm.tlsRejectedApps.collectAsState()
	val accent = MaterialTheme.colorScheme.primary

	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(title = stringResource(R.string.adv_networks_dns), onBack = onBack)
		Column(
			modifier = Modifier
				.fillMaxSize()
				.verticalScroll(rememberScrollState())
				.padding(horizontal = 16.dp, vertical = 8.dp),
		) {
			Text(stringResource(R.string.net_upstream_title), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = accent)
			Spacer(Modifier.height(8.dp))

			for (preset in DNS_PRESETS) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier
						.fillMaxWidth()
						.padding(vertical = 4.dp)
						.clip(RoundedCornerShape(10.dp))
						.background(MaterialTheme.colorScheme.surface)
						.border(
							width = 1.dp,
							color = if (cfg.dnsPresetKey == preset.key) accent else MaterialTheme.colorScheme.outline,
							shape = RoundedCornerShape(10.dp),
						)
						.clickable { vm.prefs.update { it.copy(dnsPresetKey = preset.key) } }
						.padding(12.dp),
				) {
					Icon(Icons.Default.Dns, contentDescription = null, tint = accent)
					Spacer(Modifier.width(12.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(preset.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
						Text("${preset.primaryIp} • ${preset.dohUrl}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
					}
				}
			}

			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier
					.fillMaxWidth()
					.padding(vertical = 4.dp)
					.clip(RoundedCornerShape(10.dp))
					.background(MaterialTheme.colorScheme.surface)
					.border(
						width = 1.dp,
						color = if (cfg.dnsPresetKey == "custom") accent else MaterialTheme.colorScheme.outline,
						shape = RoundedCornerShape(10.dp),
					)
					.clickable { vm.prefs.update { it.copy(dnsPresetKey = "custom") } }
					.padding(12.dp),
			) {
				Icon(Icons.Default.Dns, contentDescription = null, tint = accent)
				Spacer(Modifier.width(12.dp))
				Text(stringResource(R.string.net_custom_dns), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
			}

			AnimatedVisibility(visible = cfg.dnsPresetKey == "custom") {
				Column {
					Spacer(Modifier.height(8.dp))
					OutlinedTextField(
						value = cfg.customDnsIp,
						onValueChange = { ip -> vm.prefs.update { it.copy(customDnsIp = ip) } },
						label = { Text(stringResource(R.string.net_primary_dns)) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)
					Spacer(Modifier.height(8.dp))
					OutlinedTextField(
						value = cfg.customSecondaryDnsIp,
						onValueChange = { ip -> vm.prefs.update { it.copy(customSecondaryDnsIp = ip) } },
						label = { Text(stringResource(R.string.net_secondary_dns)) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)
					Spacer(Modifier.height(8.dp))
					OutlinedTextField(
						value = cfg.customDohUrl,
						onValueChange = { u -> vm.prefs.update { it.copy(customDohUrl = u) } },
						label = { Text(stringResource(R.string.net_custom_doh)) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)
				}
			}

			Spacer(Modifier.height(10.dp))
			SettingSwitchCard(
				title = stringResource(R.string.net_doh_title),
				subtitle = stringResource(R.string.net_doh_sub),
				isChecked = cfg.isUseDoh,
				onToggle = { v -> vm.prefs.update { it.copy(isUseDoh = v) } },
			)

			val isAnyDohActive = cfg.isUseDoh ||
				(cfg.isWifiCustomOverride && cfg.isWifiUseDoh) ||
				(cfg.isMobileCustomOverride && cfg.isMobileUseDoh)
			AnimatedVisibility(visible = isAnyDohActive) {
				Column {
					Spacer(Modifier.height(6.dp))
					SettingSwitchCard(
						title = stringResource(R.string.net_strict_doh_title),
						subtitle = stringResource(R.string.net_strict_doh_sub),
						isChecked = cfg.isStrictDoh,
						onToggle = { v -> vm.prefs.update { it.copy(isStrictDoh = v) } },
					)
				}
			}

			Spacer(Modifier.height(18.dp))
			Text(stringResource(R.string.net_wifi_section), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = accent)
			Spacer(Modifier.height(6.dp))
			SettingSwitchCard(
				title = stringResource(R.string.net_wifi_prot_title),
				subtitle = stringResource(R.string.net_wifi_prot_sub),
				isChecked = cfg.isWifiProtection,
				onToggle = { v -> vm.prefs.update { it.copy(isWifiProtection = v) } },
			)
			Spacer(Modifier.height(6.dp))
			SettingSwitchCard(
				title = stringResource(R.string.net_wifi_override_title),
				subtitle = stringResource(R.string.net_wifi_override_sub),
				isChecked = cfg.isWifiCustomOverride,
				onToggle = { v -> vm.prefs.update { it.copy(isWifiCustomOverride = v) } },
			)
			if (cfg.isWifiCustomOverride) {
				Spacer(Modifier.height(6.dp))
				OutlinedTextField(
					value = cfg.wifiDnsIp,
					onValueChange = { ip -> vm.prefs.update { it.copy(wifiDnsIp = ip) } },
					label = { Text(stringResource(R.string.net_primary_dns)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(6.dp))
				OutlinedTextField(
					value = cfg.wifiSecondaryDnsIp,
					onValueChange = { ip -> vm.prefs.update { it.copy(wifiSecondaryDnsIp = ip) } },
					label = { Text(stringResource(R.string.net_secondary_dns)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(6.dp))
				SettingSwitchCard(
					title = stringResource(R.string.net_wifi_doh_title),
					subtitle = stringResource(R.string.net_wifi_doh_sub),
					isChecked = cfg.isWifiUseDoh,
					onToggle = { v -> vm.prefs.update { it.copy(isWifiUseDoh = v) } },
				)
				if (cfg.isWifiUseDoh) {
					Spacer(Modifier.height(6.dp))
					OutlinedTextField(
						value = cfg.wifiDohUrl,
						onValueChange = { u -> vm.prefs.update { it.copy(wifiDohUrl = u) } },
						label = { Text(stringResource(R.string.net_doh_optional)) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)
				}
			}

			Spacer(Modifier.height(18.dp))
			Text(stringResource(R.string.net_mobile_section), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = accent)
			Spacer(Modifier.height(6.dp))
			SettingSwitchCard(
				title = stringResource(R.string.net_mobile_prot_title),
				subtitle = stringResource(R.string.net_mobile_prot_sub),
				isChecked = cfg.isMobileProtection,
				onToggle = { v -> vm.prefs.update { it.copy(isMobileProtection = v) } },
			)
			Spacer(Modifier.height(6.dp))
			SettingSwitchCard(
				title = stringResource(R.string.net_mobile_override_title),
				subtitle = stringResource(R.string.net_mobile_override_sub),
				isChecked = cfg.isMobileCustomOverride,
				onToggle = { v -> vm.prefs.update { it.copy(isMobileCustomOverride = v) } },
			)
			if (cfg.isMobileCustomOverride) {
				Spacer(Modifier.height(6.dp))
				OutlinedTextField(
					value = cfg.mobileDnsIp,
					onValueChange = { ip -> vm.prefs.update { it.copy(mobileDnsIp = ip) } },
					label = { Text(stringResource(R.string.net_primary_dns)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(6.dp))
				OutlinedTextField(
					value = cfg.mobileSecondaryDnsIp,
					onValueChange = { ip -> vm.prefs.update { it.copy(mobileSecondaryDnsIp = ip) } },
					label = { Text(stringResource(R.string.net_secondary_dns)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(6.dp))
				SettingSwitchCard(
					title = stringResource(R.string.net_mobile_doh_title),
					subtitle = stringResource(R.string.net_mobile_doh_sub),
					isChecked = cfg.isMobileUseDoh,
					onToggle = { v -> vm.prefs.update { it.copy(isMobileUseDoh = v) } },
				)
				if (cfg.isMobileUseDoh) {
					Spacer(Modifier.height(6.dp))
					OutlinedTextField(
						value = cfg.mobileDohUrl,
						onValueChange = { u -> vm.prefs.update { it.copy(mobileDohUrl = u) } },
						label = { Text(stringResource(R.string.net_doh_optional)) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)
				}
			}

			Spacer(Modifier.height(24.dp))
		}
	}
}
