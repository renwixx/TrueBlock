package com.renwixx.trueadblocker.ui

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.renwixx.trueadblocker.data.L3_MODE_ALWAYS
import com.renwixx.trueadblocker.data.L3_MODE_AUTO
import com.renwixx.trueadblocker.data.L3_MODE_OFF
import com.renwixx.trueadblocker.data.ProxyProfile
import com.renwixx.trueadblocker.net.CertAuthority
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext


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
