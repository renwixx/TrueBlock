package com.renwixx.trueadblocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import androidx.paging.compose.collectAsLazyPagingItems
import com.renwixx.trueadblocker.data.BlocklistSource
import com.renwixx.trueadblocker.engine.GitHubRepoItem
import com.renwixx.trueadblocker.ui.theme.LocalMutedTextColor
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext


enum class AdvancedSubScreen {
	HUB,
	CUSTOM_RULES,
	BLOCKLISTS,
	HTTPS_SETUP,
	PROXIES,
	APPS,
	NETWORKS,
	ENGINE_CONFIG,
}

@Composable
fun ScreenHeader(
	title: String,
	onBack: (() -> Unit)? = null,
	actions: @Composable RowScope.() -> Unit = {},
) {
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.height(56.dp)
			.padding(start = if (onBack != null) 4.dp else 16.dp, end = 8.dp),
	) {
		if (onBack != null) {
			IconButton(onClick = onBack) {
				Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
			}
		}
		Text(
			text = title,
			fontSize = 20.sp,
			fontWeight = FontWeight.SemiBold,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			modifier = Modifier.weight(1f),
		)
		actions()
	}
}

@Composable
fun AdvancedScreen(
	vm: MainViewModel,
	currentSub: AdvancedSubScreen,
	onNavigateSub: (AdvancedSubScreen) -> Unit,
	onBack: () -> Unit,
	onSaveCaFile: () -> Unit,
	onOpenSystemSecuritySettings: () -> Unit,
	onImportLocalFilterTxt: () -> Unit,
) {
	when (currentSub) {
		AdvancedSubScreen.HUB -> AdvancedHubView(vm, onNavigateSub)
		AdvancedSubScreen.CUSTOM_RULES -> CustomRulesSubView(
			vm = vm,
			onBack = onBack,
		)
		AdvancedSubScreen.BLOCKLISTS -> BlocklistsSubView(
			vm = vm,
			onBack = onBack,
			onImportLocalTxt = onImportLocalFilterTxt,
		)
		AdvancedSubScreen.HTTPS_SETUP -> HttpsSetupSubView(
			vm = vm,
			onBack = onBack,
			onSaveCaFile = onSaveCaFile,
			onOpenSystemSecuritySettings = onOpenSystemSecuritySettings,
		)
		AdvancedSubScreen.PROXIES -> ProxiesSubView(
			vm = vm,
			onBack = onBack,
		)
		AdvancedSubScreen.APPS -> AppsSubView(
			vm = vm,
			onBack = onBack,
			onOpenProxies = { onNavigateSub(AdvancedSubScreen.PROXIES) },
		)
		AdvancedSubScreen.NETWORKS -> NetworksSubView(
			vm = vm,
			onBack = onBack,
		)
		AdvancedSubScreen.ENGINE_CONFIG -> EngineConfigSubView(
			vm = vm,
			onBack = onBack,
		)
	}
}

@Composable
private fun AdvancedHubView(
	vm: MainViewModel,
	onSelect: (AdvancedSubScreen) -> Unit,
) {
	val lists by vm.blocklists.collectAsState()
	val rulesSummary by vm.customRulesSummary.collectAsState()
	val cfg by vm.config.collectAsState()
	val ca by vm.caStatus.collectAsState()
	val installedSet by vm.installedPkgSet.collectAsState()
	val accent = MaterialTheme.colorScheme.primary

	val activeLists = lists.count { it.isEnabled }
	val autoText = if (cfg.isAutoUpdateLists) "${stringResource(R.string.adv_auto_sync_every)} ${cfg.autoUpdateIntervalHours}${stringResource(R.string.hr_short)}" else stringResource(R.string.adv_auto_sync_off)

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
	val enabledProxies = cfg.proxies.count { it.isEnabled }

	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(title = stringResource(R.string.advanced_title))
		Column(
			modifier = Modifier
				.fillMaxSize()
				.verticalScroll(rememberScrollState())
				.padding(horizontal = 16.dp, vertical = 4.dp),
		) {

		HubCardRow(
			icon = Icons.Default.Edit,
			accent = accent,
			title = stringResource(R.string.adv_custom_rules),
			subtitle = "${rulesSummary.first} ${stringResource(R.string.blocked_label)} • ${rulesSummary.second} ${stringResource(R.string.kpi_allowed)} — ${stringResource(R.string.rule_mode_exact)} / ${stringResource(R.string.rule_mode_wildcard)} / ${stringResource(R.string.rule_mode_regex)}",
			onClick = { onSelect(AdvancedSubScreen.CUSTOM_RULES) },
		)
		HubCardRow(
			icon = Icons.Default.Shield,
			accent = accent,
			title = stringResource(R.string.adv_blocklists),
			subtitle = "$activeLists/${lists.size} • $autoText",
			onClick = { onSelect(AdvancedSubScreen.BLOCKLISTS) },
		)
		HubCardRow(
			icon = Icons.Default.Lock,
			accent = accent,
			title = stringResource(R.string.adv_https_filtering),
			subtitle = when {
				cfg.isHttpsFiltering && ca.isInstalledInSystem -> "${stringResource(R.string.adv_https_active_short)} ($httpsCnt ${stringResource(R.string.apps_count_unit)})"
				cfg.isHttpsFiltering && ca.isReady -> stringResource(R.string.adv_https_install_short)
				else -> stringResource(R.string.adv_https_config_short)
			},
			onClick = { onSelect(AdvancedSubScreen.HTTPS_SETUP) },
		)
		HubCardRow(
			icon = Icons.Default.SwapHoriz,
			accent = accent,
			title = stringResource(R.string.adv_proxies),
			subtitle = "$enabledProxies/${cfg.proxies.size} — SOCKS5 / HTTP CONNECT",
			onClick = { onSelect(AdvancedSubScreen.PROXIES) },
		)
		HubCardRow(
			icon = Icons.Default.Apps,
			accent = accent,
			title = stringResource(R.string.adv_apps_policy),
			subtitle = "$bypassedCnt ${stringResource(R.string.adv_bypassed)} • $httpsCnt HTTPS • $fwCnt ${stringResource(R.string.firewall_off)}",
			onClick = { onSelect(AdvancedSubScreen.APPS) },
		)
		HubCardRow(
			icon = Icons.Default.Wifi,
			accent = accent,
			title = stringResource(R.string.adv_networks_dns),
			subtitle = stringResource(R.string.adv_networks_sub),
			onClick = { onSelect(AdvancedSubScreen.NETWORKS) },
		)
		HubCardRow(
			icon = Icons.Default.Tune,
			accent = accent,
			title = stringResource(R.string.adv_engine_config),
			subtitle = "MTU, VPN IP, L3, CNAME, \$removeparam, CSS",
			onClick = { onSelect(AdvancedSubScreen.ENGINE_CONFIG) },
		)
			Spacer(Modifier.height(12.dp))
		}
	}
}

@Composable
internal fun HubCardRow(
	icon: ImageVector,
	accent: Color,
	title: String,
	subtitle: String,
	onClick: () -> Unit,
) {
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.padding(vertical = 4.dp)
			.clip(RoundedCornerShape(12.dp))
			.background(MaterialTheme.colorScheme.surface)
			.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
			.clickable(onClick = onClick)
			.padding(horizontal = 16.dp, vertical = 12.dp),
	) {
		Box(
			contentAlignment = Alignment.Center,
			modifier = Modifier
				.size(40.dp)
				.clip(RoundedCornerShape(8.dp))
				.background(MaterialTheme.colorScheme.surfaceVariant),
		) {
			Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
		}
		Spacer(Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(title, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
			Spacer(Modifier.height(2.dp))
			Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
		}
		Icon(Icons.Default.ChevronRight, contentDescription = null, tint = LocalMutedTextColor.current, modifier = Modifier.size(18.dp))
	}
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlocklistsSubView(
	vm: MainViewModel,
	onBack: () -> Unit,
	onImportLocalTxt: () -> Unit,
) {
	val ctx = LocalContext.current
	val allLists by vm.blocklists.collectAsState()
	val stats by vm.engineStats.collectAsState()
	val isCheckingUpdates by vm.isCheckingBlocklistUpdates.collectAsState()
	val cfg by vm.config.collectAsState()
	val ghRepos by vm.githubRepos.collectAsState()
	val isGhLoading by vm.isGithubLoading.collectAsState()
	val repoFiles by vm.repoFiles.collectAsState()
	val isRepoFilesLoading by vm.isRepoFilesLoading.collectAsState()
	val accent = MaterialTheme.colorScheme.primary

	var tabIdx by remember { mutableIntStateOf(0) }
	var isAddDialogOpen by remember { mutableStateOf(false) }
	var catalogSearch by remember { mutableStateOf("") }
	var ghQuery by remember { mutableStateOf("") }
	var selectedRepo by remember { mutableStateOf<GitHubRepoItem?>(null) }
	var customHoursText by remember(cfg.autoUpdateIntervalHours) {
		mutableStateOf(cfg.autoUpdateIntervalHours.toString())
	}

	LaunchedEffect(Unit) {
		vm.checkBlocklistUpdatesIfNeeded(isForce = false)
	}

	LaunchedEffect(tabIdx) {
		if (tabIdx == 2 && ghRepos.isEmpty())
			vm.searchGitHubLists("")
	}

	val hasAnyUpdateAvailable = remember(allLists) {
		allLists.any { it.isEnabled && (it.hasUpdateAvailable || it.lastUpdated == 0L || it.lastError.isNotEmpty()) }
	}

	val shownCatalog = remember(allLists, tabIdx, catalogSearch) {
		val base = if (tabIdx == 0) allLists.filter { it.isEnabled } else allLists
		if (catalogSearch.isBlank()) {
			base
		} else {
			base.filter {
				it.title.contains(catalogSearch, ignoreCase = true) ||
					it.category.contains(catalogSearch, ignoreCase = true) ||
					it.desc.contains(catalogSearch, ignoreCase = true)
			}
		}
	}

	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(
			title = stringResource(R.string.adv_blocklists),
			onBack = onBack,
		) {
			IconButton(onClick = { isAddDialogOpen = true }) {
				Icon(Icons.Default.Link, contentDescription = ctx.getString(R.string.bl_add_url_title))
			}
			IconButton(onClick = onImportLocalTxt) {
				Icon(Icons.Default.FileUpload, contentDescription = stringResource(R.string.import_backup))
			}
			if (stats.isSyncing) {
				IconButton(onClick = { vm.cancelSync() }) {
					Icon(Icons.Default.Stop, contentDescription = ctx.getString(R.string.btn_stop), tint = ShieldRed)
				}
			} else if (isCheckingUpdates) {
				Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp)) {
					CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
				}
			} else if (hasAnyUpdateAvailable) {
				IconButton(onClick = { vm.refreshAllBlocklists() }) {
					Icon(Icons.Default.Refresh, contentDescription = ctx.getString(R.string.bl_sync_now), tint = accent)
				}
			}
		}

		TabRow(
			selectedTabIndex = tabIdx,
			containerColor = Color.Transparent,
			contentColor = accent,
			indicator = { pos ->
				TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[tabIdx]), color = accent)
			},
		) {
			Tab(selected = tabIdx == 0, onClick = { tabIdx = 0 }, text = { Text(ctx.getString(R.string.bl_tab_active), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) })
			Tab(selected = tabIdx == 1, onClick = { tabIdx = 1 }, text = { Text("${ctx.getString(R.string.bl_tab_catalog)} (${allLists.size})", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) })
			Tab(selected = tabIdx == 2, onClick = { tabIdx = 2 }, text = { Text("GITHUB", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) })
			Tab(selected = tabIdx == 3, onClick = { tabIdx = 3 }, text = { Text(ctx.getString(R.string.bl_tab_auto_sync), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) })
		}

		when (tabIdx) {
			0, 1 -> {
				Row(
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
				) {
					OutlinedTextField(
						value = catalogSearch,
						onValueChange = { catalogSearch = it },
						placeholder = { Text(stringResource(R.string.bl_search_hint), fontSize = 13.sp) },
						singleLine = true,
						leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
						modifier = Modifier.weight(1f),
					)
					Button(onClick = { isAddDialogOpen = true }) {
						Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
						Spacer(Modifier.width(4.dp))
						Text("URL", maxLines = 1)
					}
				}

				LazyColumn(
					modifier = Modifier.fillMaxSize(),
					contentPadding = PaddingValues(bottom = 20.dp),
				) {
					items(shownCatalog, key = { it.id }) { item ->
						BlocklistRow(
							item = item,
							isSyncingThis = stats.isSyncing && stats.syncingListId == item.id,
							onToggle = { vm.toggleBlocklist(item) },
							onRefresh = { vm.refreshSingleBlocklist(item) },
							onDelete = if (item.category.startsWith("Custom")) ({ vm.deleteCustomBlocklist(item) }) else null,
						)
						HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
					}
				}
			}

			2 -> {
				Column(modifier = Modifier.fillMaxSize()) {
					Row(
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
						modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
					) {
						OutlinedTextField(
							value = ghQuery,
							onValueChange = { ghQuery = it },
							placeholder = { Text(stringResource(R.string.bl_gh_search_hint), fontSize = 12.5.sp) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
						Button(
							enabled = !isGhLoading,
							onClick = { vm.searchGitHubLists(ghQuery) },
						) {
							Text(stringResource(R.string.btn_search), maxLines = 1)
						}
					}

					if (isGhLoading) {
						Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
							CircularProgressIndicator()
						}
					} else {
						LazyColumn(
							modifier = Modifier.fillMaxSize(),
							contentPadding = PaddingValues(bottom = 20.dp),
						) {
							items(ghRepos, key = { it.fullName }) { repo ->
								Row(
									verticalAlignment = Alignment.CenterVertically,
									modifier = Modifier
										.fillMaxWidth()
										.clickable {
											selectedRepo = repo
											vm.inspectGitHubRepoFiles(repo)
										}
										.padding(horizontal = 16.dp, vertical = 12.dp),
								) {
									Column(modifier = Modifier.weight(1f)) {
										Text(repo.fullName, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = accent)
										if (repo.description.isNotEmpty()) {
											Text(
												text = repo.description,
												fontSize = 12.sp,
												color = MaterialTheme.colorScheme.onSurfaceVariant,
												maxLines = 2,
												overflow = TextOverflow.Ellipsis,
											)
										}
										Text(
											text = "★ ${repo.stars} • ${repo.defaultBranch} • ${ctx.getString(R.string.bl_tap_browse)}",
											fontSize = 11.sp,
											color = MaterialTheme.colorScheme.onSurfaceVariant,
										)
									}
									Icon(Icons.Default.ChevronRight, contentDescription = null)
								}
								HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
							}
						}
					}
				}
			}

			3 -> {
				Column(
					modifier = Modifier
						.fillMaxSize()
						.verticalScroll(rememberScrollState())
						.padding(16.dp),
				) {
					SettingSwitchCard(
						title = stringResource(R.string.bl_auto_title),
						subtitle = stringResource(R.string.bl_auto_sub),
						isChecked = cfg.isAutoUpdateLists,
						onToggle = { v -> vm.prefs.update { it.copy(isAutoUpdateLists = v) } },
					)

					Spacer(Modifier.height(14.dp))
					Text(stringResource(R.string.bl_interval_title), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = accent)
					Spacer(Modifier.height(8.dp))

					FlowRow(
						horizontalArrangement = Arrangement.spacedBy(8.dp),
						verticalArrangement = Arrangement.spacedBy(6.dp),
					) {
						for ((hrs, label) in listOf(
							6 to stringResource(R.string.bl_interval_every, 6),
							12 to stringResource(R.string.bl_interval_every, 12),
							24 to "${stringResource(R.string.bl_interval_daily)} (24${stringResource(R.string.hr_short)})",
							48 to stringResource(R.string.bl_interval_every, 48),
							168 to stringResource(R.string.bl_interval_weekly),
						)) {
							FilterChip(
								selected = cfg.autoUpdateIntervalHours == hrs,
								onClick = {
									customHoursText = hrs.toString()
									vm.prefs.update { it.copy(autoUpdateIntervalHours = hrs) }
								},
								label = { Text(label, maxLines = 1, softWrap = false) },
							)
						}
					}

					Spacer(Modifier.height(10.dp))
					Row(
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						OutlinedTextField(
							value = customHoursText,
							onValueChange = { txt ->
								val digits = txt.filter { it.isDigit() }.take(3)
								customHoursText = digits
								val parsed = digits.toIntOrNull()
								if (parsed != null && parsed in 1..720)
									vm.prefs.update { it.copy(autoUpdateIntervalHours = parsed) }
							},
							label = { Text(stringResource(R.string.bl_custom_hours_label)) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
						Button(
							onClick = {
								if (stats.isSyncing)
									vm.cancelSync()
								else
									vm.refreshAllBlocklists()
							},
						) {
							Icon(
								imageVector = if (stats.isSyncing) Icons.Default.Stop else Icons.Default.Schedule,
								contentDescription = null,
								modifier = Modifier.size(18.dp),
							)
							Spacer(Modifier.width(6.dp))
							Text(if (stats.isSyncing) stringResource(R.string.btn_stop) else stringResource(R.string.bl_sync_now))
						}
					}

					Spacer(Modifier.height(14.dp))
					val lastStr = if (cfg.lastAutoSyncMs > 0L) {
						SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(cfg.lastAutoSyncMs))
					} else {
						stringResource(R.string.bl_pending_sync)
					}
					Text(
						text = "${stringResource(R.string.bl_last_sync)}: $lastStr • ${stringResource(R.string.adv_auto_sync_every)} ${cfg.autoUpdateIntervalHours}${stringResource(R.string.hr_short)}",
						fontSize = 12.sp,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
				}
			}
		}
	}

	if (isAddDialogOpen) {
		AddBlocklistUrlDialog(
			onDismiss = { isAddDialogOpen = false },
			onAdd = { title, url ->
				vm.addCustomUrlBlocklist(title, url)
				isAddDialogOpen = false
			},
		)
	}

	selectedRepo?.let { repo ->
		AlertDialog(
			onDismissRequest = {
				selectedRepo = null
				vm.clearInspectedRepoFiles()
			},
			containerColor = MaterialTheme.colorScheme.surface,
			title = { Text(repo.fullName, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
			text = {
				if (isRepoFilesLoading) {
					Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(140.dp)) {
						CircularProgressIndicator()
					}
				} else if (repoFiles.isEmpty()) {
					Text(stringResource(R.string.bl_no_files), fontSize = 13.sp)
				} else {
					LazyColumn(modifier = Modifier.height(320.dp)) {
						items(repoFiles, key = { it.path }) { f ->
							Row(
								verticalAlignment = Alignment.CenterVertically,
								modifier = Modifier
									.fillMaxWidth()
									.clickable {
										vm.addCustomUrlBlocklist("${repo.fullName.substringAfter('/')}/${f.name}", f.rawUrl)
										selectedRepo = null
										vm.clearInspectedRepoFiles()
										tabIdx = 0
									}
									.padding(vertical = 8.dp),
							) {
								Column(modifier = Modifier.weight(1f)) {
									Text(f.path, fontSize = 13.sp, fontWeight = FontWeight.Medium)
									Text("${f.sizeBytes / 1024} KB • ${ctx.getString(R.string.bl_tap_download)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
								}
								Icon(Icons.Default.Add, contentDescription = ctx.getString(R.string.proxies_add), tint = accent)
							}
							HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
						}
					}
				}
			},
			confirmButton = {
				TextButton(onClick = {
					selectedRepo = null
					vm.clearInspectedRepoFiles()
				}) {
					Text(ctx.getString(R.string.close))
				}
			},
		)
	}
}

@Composable
private fun BlocklistRow(
	item: BlocklistSource,
	isSyncingThis: Boolean,
	onToggle: () -> Unit,
	onRefresh: () -> Unit,
	onDelete: (() -> Unit)?,
) {
	val ctx = LocalContext.current
	val accent = MaterialTheme.colorScheme.primary
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.clickable(onClick = onToggle)
			.padding(horizontal = 14.dp, vertical = 10.dp),
	) {
		Box(
			contentAlignment = Alignment.Center,
			modifier = Modifier
				.size(40.dp)
				.clip(RoundedCornerShape(10.dp))
				.background(accent.copy(alpha = 0.16f)),
		) {
			if (isSyncingThis) {
				CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
			} else {
				Text(
					text = item.title.take(2).uppercase(),
					fontWeight = FontWeight.Bold,
					fontSize = 13.sp,
					color = accent,
				)
			}
		}
		Spacer(Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
				Spacer(Modifier.width(6.dp))
				Text(
					text = TranslationManager.localizeBlocklistCategory(ctx, item.category),
					fontSize = 10.sp,
					color = accent,
					maxLines = 1,
					modifier = Modifier
						.clip(RoundedCornerShape(4.dp))
						.background(accent.copy(alpha = 0.14f))
						.padding(horizontal = 5.dp, vertical = 1.dp),
				)
			}
			Text(
				text = item.desc,
				fontSize = 11.5.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				maxLines = 2,
				overflow = TextOverflow.Ellipsis,
			)
			val meta = when {
				item.lastError.isNotEmpty() -> "${stringResource(R.string.error_prefix)}: ${item.lastError}"
				item.lastUpdated > 0L -> {
					val domCnt = NumberFormat.getIntegerInstance(Locale.US).format(item.ruleCount)
					val rtCnt = NumberFormat.getIntegerInstance(Locale.US).format(item.routeRuleCount)
					"$domCnt ${stringResource(R.string.home_domains)} • $rtCnt ${stringResource(R.string.home_routes)} • ${formatRelativeTime(item.lastUpdated, ctx = ctx)}"
				}
				else -> stringResource(R.string.bl_tap_enable)
			}
			Text(
				text = meta,
				fontSize = 11.sp,
				color = if (item.lastError.isNotEmpty()) ShieldRed else MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
		val needsUpdate = item.hasUpdateAvailable || item.lastUpdated == 0L || item.lastError.isNotEmpty()
		if (item.isEnabled && !isSyncingThis && needsUpdate && item.url.startsWith("https://", ignoreCase = true)) {
			IconButton(onClick = onRefresh) {
				Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.bl_sync_now), tint = accent, modifier = Modifier.size(20.dp))
			}
		}
		if (onDelete != null) {
			IconButton(onClick = onDelete) {
				Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.btn_delete), tint = ShieldRed)
			}
		}
		Switch(checked = item.isEnabled, onCheckedChange = { onToggle() })
	}
}

@Composable
private fun AddBlocklistUrlDialog(
	onDismiss: () -> Unit,
	onAdd: (String, String) -> Unit,
) {
	var title by remember { mutableStateOf("") }
	var url by remember { mutableStateOf("https://") }
	val trimmedUrl = url.trim()
	val isHttpCleartext = trimmedUrl.startsWith("http://", ignoreCase = true)
	val isValidHttps = trimmedUrl.startsWith("https://", ignoreCase = true) && trimmedUrl.length > 10

	AlertDialog(
		onDismissRequest = onDismiss,
		containerColor = MaterialTheme.colorScheme.surface,
		title = { Text(stringResource(R.string.bl_add_url_title)) },
		text = {
			Column {
				OutlinedTextField(
					value = title,
					onValueChange = { title = it },
					label = { Text(stringResource(R.string.bl_custom_name_label)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(10.dp))
				OutlinedTextField(
					value = url,
					onValueChange = { url = it },
					isError = isHttpCleartext,
					supportingText = if (isHttpCleartext) {
						{ Text(stringResource(R.string.bl_https_only_err), color = ShieldRed, fontSize = 11.sp) }
					} else {
						null
					},
					label = { Text(stringResource(R.string.bl_direct_url_label)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
			}
		},
		confirmButton = {
			TextButton(
				enabled = isValidHttps,
				onClick = { onAdd(title, trimmedUrl) },
			) {
				Text(stringResource(R.string.bl_download_enable))
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
		},
	)
}
