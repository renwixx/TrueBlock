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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import androidx.paging.compose.collectAsLazyPagingItems
import com.renwixx.trueadblocker.BuildConfig
import com.renwixx.trueadblocker.data.BackupInspection
import com.renwixx.trueadblocker.data.BackupSections
import com.renwixx.trueadblocker.data.THEME_DARK
import com.renwixx.trueadblocker.data.THEME_LIGHT
import com.renwixx.trueadblocker.data.THEME_OLED
import com.renwixx.trueadblocker.net.UpdateUiState
import com.renwixx.trueadblocker.ui.theme.LocalMutedTextColor
import com.renwixx.trueadblocker.ui.theme.MonoTabular
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext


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
