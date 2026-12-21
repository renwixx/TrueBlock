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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.paging.compose.collectAsLazyPagingItems
import com.renwixx.trueadblocker.BuildConfig
import com.renwixx.trueadblocker.data.BackupInspection
import com.renwixx.trueadblocker.data.BackupSections
import com.renwixx.trueadblocker.data.BlocklistSource
import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.DNS_PRESETS
import com.renwixx.trueadblocker.data.MODE_REGEX
import com.renwixx.trueadblocker.data.MODE_WILDCARD
import com.renwixx.trueadblocker.data.THEME_DARK
import com.renwixx.trueadblocker.data.THEME_LIGHT
import com.renwixx.trueadblocker.data.THEME_OLED
import com.renwixx.trueadblocker.engine.GitHubRepoItem
import com.renwixx.trueadblocker.net.AdBlockVpnService
import com.renwixx.trueadblocker.net.UpdateUiState
import com.renwixx.trueadblocker.ui.theme.LocalMutedTextColor
import com.renwixx.trueadblocker.ui.theme.MonoTabular
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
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
private fun HubCardRow(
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

@Composable
private fun CustomRulesSubView(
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
private fun HttpsSetupSubView(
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
private fun AppsSubView(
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
private fun NetworksSubView(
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

@Composable
fun SettingsScreen(
	vm: MainViewModel,
	onExportBackup: () -> Unit,
	onImportBackup: () -> Unit,
	onOpenEngineConfig: () -> Unit = {},
) {
	val ctx = LocalContext.current
	val cfg by vm.config.collectAsState()
	val stats by vm.engineStats.collectAsState()
	val updateState by vm.updateState.collectAsState()
	val accent = MaterialTheme.colorScheme.primary

	var isColorPickerOpen by remember { mutableStateOf(false) }
	var isLanguagePickerOpen by remember { mutableStateOf(false) }

	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(title = stringResource(R.string.settings_title))
		Column(
			modifier = Modifier
				.fillMaxSize()
				.verticalScroll(rememberScrollState())
				.padding(horizontal = 16.dp, vertical = 4.dp),
		) {
			Text(stringResource(R.string.sec_appearance), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			Spacer(Modifier.height(8.dp))

		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(12.dp))
				.background(MaterialTheme.colorScheme.surface)
				.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
				.clickable { isLanguagePickerOpen = true }
				.padding(horizontal = 16.dp, vertical = 12.dp),
		) {
			Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
				Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
			}
			Spacer(Modifier.width(12.dp))
			Column(modifier = Modifier.weight(1f)) {
				Text(stringResource(R.string.language_title), fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
				Text(
					TranslationManager.displayNameFor(ctx, cfg.languageCode),
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			}
			Icon(Icons.Default.ChevronRight, contentDescription = null, tint = LocalMutedTextColor.current, modifier = Modifier.size(18.dp))
		}

		Spacer(Modifier.height(8.dp))
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(12.dp))
				.background(MaterialTheme.colorScheme.surface)
				.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
				.clickable { isColorPickerOpen = true }
				.padding(horizontal = 16.dp, vertical = 12.dp),
		) {
			Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
				Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
			}
			Spacer(Modifier.width(12.dp))
			Column(modifier = Modifier.weight(1f)) {
				Text(stringResource(R.string.accent_color), fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
				Text("#%06X".format(cfg.accentArgb and 0xFFFFFF), style = MonoTabular, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
			Box(
				modifier = Modifier
					.size(24.dp)
					.clip(CircleShape)
					.background(Color(cfg.accentArgb))
					.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
			)
		}

		Spacer(Modifier.height(8.dp))
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(12.dp))
				.background(MaterialTheme.colorScheme.surface)
				.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
				.padding(horizontal = 16.dp, vertical = 12.dp),
		) {
			Text(stringResource(R.string.theme_mode), fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
			Text(
				text = stringResource(R.string.theme_mode_desc),
				fontSize = 12.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
			Spacer(Modifier.height(8.dp))
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				FilterChip(
					selected = cfg.themeMode == THEME_OLED,
					onClick = { vm.prefs.update { it.copy(themeMode = THEME_OLED) } },
					label = { Text(stringResource(R.string.theme_oled), fontSize = 12.sp, maxLines = 1, softWrap = false) },
				)
				FilterChip(
					selected = cfg.themeMode == THEME_DARK,
					onClick = { vm.prefs.update { it.copy(themeMode = THEME_DARK) } },
					label = { Text(stringResource(R.string.theme_dark), fontSize = 12.sp, maxLines = 1, softWrap = false) },
				)
				FilterChip(
					selected = cfg.themeMode == THEME_LIGHT,
					onClick = { vm.prefs.update { it.copy(themeMode = THEME_LIGHT) } },
					label = { Text(stringResource(R.string.theme_light), fontSize = 12.sp, maxLines = 1, softWrap = false) },
				)
			}
		}

		Spacer(Modifier.height(20.dp))
		Text(stringResource(R.string.sec_automation), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Spacer(Modifier.height(8.dp))

		SettingSwitchCard(
			title = stringResource(R.string.start_on_boot),
			subtitle = stringResource(R.string.start_on_boot_sub),
			isChecked = cfg.isStartOnBoot,
			onToggle = { v -> vm.prefs.update { it.copy(isStartOnBoot = v) } },
		)
		Spacer(Modifier.height(8.dp))
		SettingSwitchCard(
			title = "${stringResource(R.string.auto_update_lists)} (${cfg.autoUpdateIntervalHours}${stringResource(R.string.hr_short)})",
			subtitle = "${stringResource(R.string.nav_advanced)} → ${stringResource(R.string.adv_blocklists)} → ${stringResource(R.string.bl_tab_auto_sync)}",
			isChecked = cfg.isAutoUpdateLists,
			onToggle = { v -> vm.prefs.update { it.copy(isAutoUpdateLists = v) } },
		)
		Spacer(Modifier.height(8.dp))
		SettingSwitchCard(
			title = stringResource(R.string.record_raw_stream),
			subtitle = stringResource(R.string.record_raw_stream_sub),
			isChecked = cfg.isRawLoggingEnabled,
			onToggle = { v -> vm.prefs.update { it.copy(isRawLoggingEnabled = v) } },
		)

		Spacer(Modifier.height(10.dp))
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(12.dp))
				.background(MaterialTheme.colorScheme.surface)
				.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
				.padding(14.dp),
		) {
			Text(stringResource(R.string.db_retention_limit), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
			Text(
				text = stringResource(R.string.db_retention_desc),
				fontSize = 12.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
			Spacer(Modifier.height(8.dp))
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				for (cap in listOf(100_000, 250_000, 500_000, 1_000_000)) {
					FilterChip(
						selected = cfg.maxAggEntries == cap,
						onClick = { vm.prefs.update { it.copy(maxAggEntries = cap) } },
						label = { Text("${cap / 1000}K", fontSize = 12.sp) },
					)
				}
			}
		}

		Spacer(Modifier.height(10.dp))
		HubCardRow(
			icon = Icons.Default.Tune,
			accent = accent,
			title = stringResource(R.string.open_engine_config),
			subtitle = "VPN IP, MTU, L3, CNAME, \$removeparam, CSS",
			onClick = onOpenEngineConfig,
		)

		Spacer(Modifier.height(20.dp))
		Text(stringResource(R.string.sec_backup), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Spacer(Modifier.height(8.dp))

		Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
			OutlinedButton(
				onClick = onExportBackup,
				shape = RoundedCornerShape(8.dp),
				modifier = Modifier.weight(1f),
			) {
				Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(8.dp))
				Text(stringResource(R.string.export_backup), maxLines = 1, overflow = TextOverflow.Ellipsis)
			}
			OutlinedButton(
				onClick = onImportBackup,
				shape = RoundedCornerShape(8.dp),
				modifier = Modifier.weight(1f),
			) {
				Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(8.dp))
				Text(stringResource(R.string.import_backup), maxLines = 1, overflow = TextOverflow.Ellipsis)
			}
		}

		Spacer(Modifier.height(20.dp))
		Text(stringResource(R.string.sec_about), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Spacer(Modifier.height(8.dp))

		Column(
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(12.dp))
				.background(MaterialTheme.colorScheme.surface)
				.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
				.padding(16.dp),
		) {
			Text("TrueBlock v${BuildConfig.VERSION_NAME} (${stringResource(R.string.about_build)} ${BuildConfig.VERSION_CODE})", style = MonoTabular, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
			Spacer(Modifier.height(4.dp))
			Text(
				text = stringResource(R.string.about_desc),
				fontSize = 12.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
			Spacer(Modifier.height(6.dp))
			Text(
				text = "${stringResource(R.string.about_loaded_ram)}: ${stats.totalDomainRules} ${stringResource(R.string.home_domains)} • ${stats.totalRouteRules} ${stringResource(R.string.home_routes)} • ${stats.totalCosmeticRules} CSS • ${stats.totalRemoveParamRules} ${stringResource(R.string.about_params_unit)}",
				fontSize = 12.sp,
				color = accent,
			)
			Spacer(Modifier.height(10.dp))
			HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
			Spacer(Modifier.height(8.dp))
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier.fillMaxWidth(),
			) {
				Column(modifier = Modifier.weight(1f)) {
					Text(stringResource(R.string.update_auto_check), fontWeight = FontWeight.Medium, fontSize = 13.sp)
					Text(stringResource(R.string.update_auto_check_sub), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
				}
				Spacer(Modifier.width(10.dp))
				Switch(
					checked = cfg.isAutoCheckUpdates,
					onCheckedChange = { on -> vm.prefs.update { it.copy(isAutoCheckUpdates = on) } },
				)
			}
			Spacer(Modifier.height(10.dp))
			when (val u = updateState) {
				is UpdateUiState.Checking -> {
					Row(verticalAlignment = Alignment.CenterVertically) {
						CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
						Spacer(Modifier.width(8.dp))
						Text(stringResource(R.string.update_checking), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
					}
				}
				is UpdateUiState.Downloading -> {
					Text(
						text = "${stringResource(R.string.update_downloading)} ${u.info.versionName}... ${(u.progress * 100).toInt()}%",
						fontSize = 12.sp,
						fontWeight = FontWeight.Medium,
						color = accent,
					)
					Spacer(Modifier.height(6.dp))
					LinearProgressIndicator(
						progress = { u.progress.coerceIn(0f, 1f) },
						color = accent,
						trackColor = MaterialTheme.colorScheme.outline,
						modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
					)
				}
				is UpdateUiState.Available -> {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Text(
							text = "${stringResource(R.string.home_update_available)}: ${u.info.versionName} (${u.info.commit})",
							fontSize = 12.sp,
							fontWeight = FontWeight.SemiBold,
							color = if (u.info.isAlert) ShieldGreen else accent,
							modifier = Modifier.weight(1f, fill = false),
						)
						if (!u.info.isAlert) {
							Box(
								modifier = Modifier
									.clip(RoundedCornerShape(6.dp))
									.background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
									.padding(horizontal = 6.dp, vertical = 2.dp),
							) {
								Text(
									text = stringResource(R.string.update_test_build),
									fontSize = 10.sp,
									fontWeight = FontWeight.SemiBold,
									color = MaterialTheme.colorScheme.onSurfaceVariant,
									maxLines = 1,
									softWrap = false,
								)
							}
						}
					}
					if (u.info.notes.isNotEmpty()) {
						Text(u.info.notes, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
					}
					Spacer(Modifier.height(8.dp))
					Button(onClick = { vm.downloadAndInstallUpdate() }) {
						Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
						Spacer(Modifier.width(6.dp))
						Text(ctx.getString(R.string.update_download_install))
					}
				}
				is UpdateUiState.ReadyToInstall -> {
					Button(onClick = { vm.downloadAndInstallUpdate() }) {
						Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
						Spacer(Modifier.width(6.dp))
						Text("${ctx.getString(R.string.home_install)} ${u.info.versionName}")
					}
				}
				else -> {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						OutlinedButton(onClick = { vm.checkForUpdates(isSilent = false) }) {
							Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
							Spacer(Modifier.width(6.dp))
							Text(ctx.getString(R.string.check_updates))
						}
						if (u is UpdateUiState.UpToDate) {
							Text(stringResource(R.string.up_to_date), fontSize = 12.sp, color = ShieldGreen)
						} else if (u is UpdateUiState.Error) {
							Text(u.message, fontSize = 11.5.sp, color = ShieldRed, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}
				}
			}
		}

		Spacer(Modifier.height(24.dp))
		}
	}

	if (isColorPickerOpen) {
		ColorPickerDialog(
			initialArgb = cfg.accentArgb,
			onDismiss = { isColorPickerOpen = false },
			onConfirm = { picked ->
				vm.prefs.update { it.copy(accentArgb = picked) }
				isColorPickerOpen = false
			},
		)
	}

	if (isLanguagePickerOpen) {
		LanguagePickerDialog(
			selectedCode = cfg.languageCode,
			onSelect = { code ->
				vm.setLanguage(code)
				isLanguagePickerOpen = false
			},
			onDismiss = { isLanguagePickerOpen = false },
		)
	}
}

@Composable
private fun LanguagePickerDialog(
	selectedCode: String,
	onSelect: (String) -> Unit,
	onDismiss: () -> Unit,
) {
	val ctx = LocalContext.current
	val accent = MaterialTheme.colorScheme.primary
	var query by remember { mutableStateOf("") }

	val filtered = remember(query) {
		val q = query.trim().lowercase()
		if (q.isEmpty()) {
			TranslationManager.supportedLanguages
		} else {
			TranslationManager.supportedLanguages.filter {
				it.nativeName.lowercase().contains(q) ||
					it.englishName.lowercase().contains(q) ||
					it.code.lowercase().contains(q)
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
				Text(stringResource(R.string.language_title), fontWeight = FontWeight.Bold, fontSize = 17.sp)
				Spacer(Modifier.height(8.dp))
				OutlinedTextField(
					value = query,
					onValueChange = { query = it },
					singleLine = true,
					placeholder = { Text(stringResource(R.string.search_placeholder)) },
					leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(8.dp))
				LazyColumn(modifier = Modifier.height(380.dp)) {
					items(filtered, key = { it.code }) { opt ->
						val isSel = if (opt.isSystem) {
							selectedCode.equals(opt.code, ignoreCase = true) || selectedCode.isBlank()
						} else {
							selectedCode.equals(opt.code, ignoreCase = true)
						}
						Row(
							verticalAlignment = Alignment.CenterVertically,
							modifier = Modifier
								.fillMaxWidth()
								.clip(RoundedCornerShape(8.dp))
								.clickable { onSelect(opt.code) }
								.padding(vertical = 10.dp, horizontal = 8.dp),
						) {
							Column(modifier = Modifier.weight(1f)) {
								Text(
									text = if (opt.isSystem) TranslationManager.displayNameFor(ctx, opt.code) else opt.nativeName,
									fontSize = 14.sp,
									fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
									color = if (isSel) accent else MaterialTheme.colorScheme.onSurface,
								)
								if (!opt.isSystem) {
									Text(opt.englishName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
								}
							}
							if (isSel)
								Icon(Icons.Default.Check, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
						}
						if (opt.isSystem) {
							HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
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
fun SettingSwitchCard(
	title: String,
	subtitle: String,
	isChecked: Boolean,
	onToggle: (Boolean) -> Unit,
) {
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(12.dp))
			.background(MaterialTheme.colorScheme.surface)
			.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
			.clickable { onToggle(!isChecked) }
			.padding(horizontal = 16.dp, vertical = 12.dp),
	) {
		Column(modifier = Modifier.weight(1f)) {
			Text(title, fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
			Spacer(Modifier.height(2.dp))
			Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
		Spacer(Modifier.width(12.dp))
		Switch(checked = isChecked, onCheckedChange = onToggle)
	}
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupSectionsDialog(
	isImportMode: Boolean,
	inspection: BackupInspection?,
	onDismiss: () -> Unit,
	onConfirm: (BackupSections) -> Unit,
) {
	val isHasGeneral = inspection?.hasGeneralConfig ?: true
	val isHasDns = inspection?.hasDnsAndNetworks ?: true
	val isHasApps = inspection?.hasAppsAndProxies ?: true
	val isHasRules = if (inspection != null) inspection.customRulesCount > 0 else true
	val isHasLists = if (inspection != null) inspection.blocklistsCount > 0 else true

	var isLists by remember(inspection) { mutableStateOf(isHasLists) }
	var isRules by remember(inspection) { mutableStateOf(isHasRules) }
	var isGeneral by remember(inspection) { mutableStateOf(isHasGeneral) }
	var isDns by remember(inspection) { mutableStateOf(isHasDns) }
	var isApps by remember(inspection) { mutableStateOf(isHasApps) }

	val current = BackupSections(
		isGeneralConfig = isGeneral && isHasGeneral,
		isDnsAndNetworks = isDns && isHasDns,
		isAppsAndProxies = isApps && isHasApps,
		isCustomRules = isRules && isHasRules,
		isBlocklists = isLists && isHasLists,
	)

	AlertDialog(
		onDismissRequest = onDismiss,
		containerColor = MaterialTheme.colorScheme.surface,
		title = {
			Text(
				text = if (isImportMode) stringResource(R.string.backup_import_title) else stringResource(R.string.backup_export_title),
				fontWeight = FontWeight.Bold,
			)
		},
		text = {
			Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
				Text(
					text = if (isImportMode) stringResource(R.string.backup_import_desc) else stringResource(R.string.backup_export_desc),
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				Spacer(Modifier.height(8.dp))

				FlowRow(
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					verticalArrangement = Arrangement.spacedBy(4.dp),
				) {
					FilterChip(
						selected = isLists && isRules && isGeneral && isDns && isApps,
						onClick = {
							isLists = isHasLists
							isRules = isHasRules
							isGeneral = isHasGeneral
							isDns = isHasDns
							isApps = isHasApps
						},
						label = { Text(stringResource(R.string.filter_all), fontSize = 12.sp, maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = (isLists || isRules) && !isGeneral && !isDns && !isApps,
						onClick = {
							isLists = isHasLists
							isRules = isHasRules
							isGeneral = false
							isDns = false
							isApps = false
						},
						label = { Text(stringResource(R.string.backup_lists_rules_only), fontSize = 12.sp, maxLines = 1, softWrap = false) },
					)
					FilterChip(
						selected = !isLists && !isRules && (isGeneral || isDns || isApps),
						onClick = {
							isLists = false
							isRules = false
							isGeneral = isHasGeneral
							isDns = isHasDns
							isApps = isHasApps
						},
						label = { Text(stringResource(R.string.backup_config_only), fontSize = 12.sp, maxLines = 1, softWrap = false) },
					)
				}

				Spacer(Modifier.height(8.dp))
				HorizontalDivider(color = MaterialTheme.colorScheme.outline)
				Spacer(Modifier.height(4.dp))

				BackupSectionCheckRow(
					title = if (inspection != null) "${stringResource(R.string.adv_blocklists)} (${inspection.blocklistsCount})" else stringResource(R.string.adv_blocklists),
					subtitle = stringResource(R.string.backup_lists_sub),
					isChecked = isLists && isHasLists,
					isEnabled = isHasLists,
					onToggle = { isLists = it },
				)
				BackupSectionCheckRow(
					title = if (inspection != null) "${stringResource(R.string.adv_custom_rules)} (${inspection.customRulesCount})" else stringResource(R.string.adv_custom_rules),
					subtitle = stringResource(R.string.backup_rules_sub),
					isChecked = isRules && isHasRules,
					isEnabled = isHasRules,
					onToggle = { isRules = it },
				)
				BackupSectionCheckRow(
					title = stringResource(R.string.backup_general_title),
					subtitle = stringResource(R.string.backup_general_sub),
					isChecked = isGeneral && isHasGeneral,
					isEnabled = isHasGeneral,
					onToggle = { isGeneral = it },
				)
				BackupSectionCheckRow(
					title = stringResource(R.string.backup_dns_title),
					subtitle = stringResource(R.string.backup_dns_sub),
					isChecked = isDns && isHasDns,
					isEnabled = isHasDns,
					onToggle = { isDns = it },
				)
				BackupSectionCheckRow(
					title = if (inspection != null && inspection.proxyCount > 0) {
						"${stringResource(R.string.backup_apps_title)} (${inspection.proxyCount})"
					} else {
						stringResource(R.string.backup_apps_title)
					},
					subtitle = stringResource(R.string.backup_apps_sub),
					isChecked = isApps && isHasApps,
					isEnabled = isHasApps,
					onToggle = { isApps = it },
				)
			}
		},
		confirmButton = {
			Button(
				enabled = current.hasAnySelected,
				onClick = { onConfirm(current) },
			) {
				Text(if (isImportMode) stringResource(R.string.backup_import_confirm) else stringResource(R.string.backup_export_confirm))
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) {
				Text(stringResource(R.string.cancel))
			}
		},
	)
}

@Composable
private fun BackupSectionCheckRow(
	title: String,
	subtitle: String,
	isChecked: Boolean,
	isEnabled: Boolean,
	onToggle: (Boolean) -> Unit,
) {
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(8.dp))
			.clickable(enabled = isEnabled) { onToggle(!isChecked) }
			.padding(vertical = 6.dp),
	) {
		Checkbox(
			checked = isChecked,
			enabled = isEnabled,
			onCheckedChange = onToggle,
		)
		Spacer(Modifier.width(6.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = title,
				fontWeight = FontWeight.SemiBold,
				fontSize = 13.5.sp,
				color = if (isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
			)
			Text(
				text = if (isEnabled) subtitle else stringResource(R.string.backup_not_in_file),
				fontSize = 11.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isEnabled) 1f else 0.5f),
			)
		}
	}
}
