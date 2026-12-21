package com.renwixx.trueadblocker.ui


import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.collectAsLazyPagingItems
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import kotlin.math.cos
import kotlin.math.sin
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource


@Composable
internal fun ActivityAppFilterDialog(
	loggedPackages: List<String>,
	installedApps: List<InstalledAppItem>,
	selectedPkg: String,
	resolveLabel: (String) -> String,
	getCachedIcon: (String) -> ImageBitmap?,
	getIcon: suspend (String) -> ImageBitmap?,
	onDismiss: () -> Unit,
	onSelect: (String) -> Unit,
) {
	var query by remember { mutableStateOf("") }
	val accent = MaterialTheme.colorScheme.primary

	val candidates = remember(loggedPackages, installedApps, query) {
		val seen = LinkedHashSet<String>()
		val ordered = ArrayList<Pair<String, String>>(loggedPackages.size + installedApps.size)
		for (pkg in loggedPackages) {
			if (pkg.isNotEmpty() && seen.add(pkg))
				ordered.add(pkg to resolveLabel(pkg))
		}
		for (app in installedApps) {
			if (seen.add(app.packageName))
				ordered.add(app.packageName to "${app.label} (${app.packageName})")
		}
		if (query.isBlank()) {
			ordered
		} else {
			ordered.filter { (pkg, lbl) ->
				lbl.contains(query, ignoreCase = true) || pkg.contains(query, ignoreCase = true)
			}
		}
	}

	AlertDialog(
		onDismissRequest = onDismiss,
		containerColor = MaterialTheme.colorScheme.surface,
		title = { Text(stringResource(R.string.act_filter_by_app), fontWeight = FontWeight.Bold) },
		text = {
			Column {
				OutlinedTextField(
					value = query,
					onValueChange = { query = it },
					placeholder = { Text(stringResource(R.string.act_search_app_hint)) },
					leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(8.dp))
				Row(
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(8.dp))
						.background(if (selectedPkg.isEmpty()) accent.copy(alpha = 0.14f) else Color.Transparent)
						.clickable { onSelect("") }
						.padding(horizontal = 8.dp, vertical = 10.dp),
				) {
					Icon(Icons.Default.Apps, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
					Spacer(Modifier.width(10.dp))
					Text(stringResource(R.string.all_apps), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
				}
				HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
				LazyColumn(modifier = Modifier.height(300.dp)) {
					items(candidates, key = { it.first }) { (pkg, label) ->
						val isSelected = pkg == selectedPkg
						val cachedBmp = remember(pkg) { getCachedIcon(pkg) }
						val bmp by produceState(initialValue = cachedBmp, key1 = pkg) {
							if (value == null)
								value = getIcon(pkg)
						}
						Row(
							verticalAlignment = Alignment.CenterVertically,
							modifier = Modifier
								.fillMaxWidth()
								.clip(RoundedCornerShape(8.dp))
								.background(if (isSelected) accent.copy(alpha = 0.14f) else Color.Transparent)
								.clickable { onSelect(pkg) }
								.padding(horizontal = 8.dp, vertical = 7.dp),
						) {
							val icon = bmp
							if (icon != null) {
								Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)))
							} else {
								Box(Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
							}
							Spacer(Modifier.width(10.dp))
							Column(modifier = Modifier.weight(1f)) {
								Text(label.substringBefore(" ("), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
								Text(pkg, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
							}
						}
					}
				}
			}
		},
		confirmButton = {
			TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
		},
	)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ResponseTypeFilterDialog(
	currentType: String,
	currentExt: String,
	onDismiss: () -> Unit,
	onApply: (String, String) -> Unit,
) {
	val ctx = LocalContext.current
	var selectedType by remember { mutableStateOf(currentType) }
	var extText by remember { mutableStateOf(currentExt) }

	AlertDialog(
		onDismissRequest = onDismiss,
		containerColor = MaterialTheme.colorScheme.surface,
		title = { Text(stringResource(R.string.act_resp_type_title), fontWeight = FontWeight.Bold) },
		text = {
			Column {
				FlowRow(
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					verticalArrangement = Arrangement.spacedBy(6.dp),
				) {
					for ((key, label) in listOf(
						"" to stringResource(R.string.filter_all),
						"image" to stringResource(R.string.act_type_images),
						"video" to stringResource(R.string.act_type_video),
						"audio" to stringResource(R.string.act_type_audio),
						"file" to stringResource(R.string.act_type_file_ext),
						"default" to stringResource(R.string.act_type_default_full),
					)) {
						FilterChip(
							selected = selectedType == key,
							onClick = { selectedType = key },
							label = { Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false) },
						)
					}
				}

				AnimatedVisibility(visible = selectedType == "file") {
					Column {
						Spacer(Modifier.height(10.dp))
						OutlinedTextField(
							value = extText,
							onValueChange = { extText = it.trim().lowercase().removePrefix(".").take(10) },
							label = { Text(stringResource(R.string.act_ext_label), maxLines = 1) },
							placeholder = { Text(stringResource(R.string.act_ext_placeholder), maxLines = 1) },
							singleLine = true,
							modifier = Modifier.fillMaxWidth(),
						)
						Spacer(Modifier.height(8.dp))
						FlowRow(
							horizontalArrangement = Arrangement.spacedBy(6.dp),
							verticalArrangement = Arrangement.spacedBy(4.dp),
						) {
							for (presetExt in listOf("apk", "pdf", "zip", "js", "json", "m3u8")) {
								FilterChip(
									selected = extText == presetExt,
									onClick = { extText = if (extText == presetExt) "" else presetExt },
									label = { Text(".$presetExt", fontSize = 11.5.sp, maxLines = 1) },
								)
							}
						}
					}
				}
			}
		},
		confirmButton = {
			Button(onClick = {
				val cleanExt = if (selectedType == "file") extText.trim().lowercase().removePrefix(".") else ""
				onApply(selectedType, cleanExt)
			}) {
				Text(ctx.getString(R.string.apply))
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
		},
	)
}

@Composable
internal fun ActivityDetailSheet(
	vm: MainViewModel,
	entry: InspectedEntry,
	rulesRev: Long,
	onQuickBlock: () -> Unit,
	onQuickAllow: () -> Unit,
	onOpenCustomEditor: (Boolean) -> Unit,
	onOpenPerAppBlock: () -> Unit,
	onOpenElementInspector: () -> Unit,
	onCopy: () -> Unit,
) {
	val ctx = LocalContext.current
	val accent = MaterialTheme.colorScheme.primary
	val cfg by vm.config.collectAsState()
	val labelRev by vm.labelRevision.collectAsState()
	val liveVerdict = remember(entry.target, entry.isRoute, entry.appPkg, rulesRev) {
		vm.evaluateLive(entry.target, entry.isRoute, entry.appPkg)
	}
	val isNowBlocked = liveVerdict.isBlocked || (liveVerdict.matchedRule.isEmpty() && entry.isBlocked)
	val isCustomNow = liveVerdict.ruleSource.startsWith("Custom Rule")
	val senderApps by produceState(
		initialValue = listOfNotNull(entry.appPkg.takeIf { it.isNotBlank() }),
		entry.target,
		entry.appPkg,
	) {
		value = vm.getAppsForTarget(entry.target, entry.appPkg)
	}
	val sourceDisplay = remember(senderApps, labelRev, ctx) {
		senderApps
			.map { pkg -> TranslationManager.localizeRuleSource(ctx, vm.appNameOnlyFast(pkg)) }
			.filter { it.isNotBlank() }
			.distinct()
			.joinToString(", ")
	}
	val isHttpsDecryptedApp = cfg.isHttpsFiltering && (
		(entry.appPkg.isNotEmpty() && cfg.httpsInspectedApps.contains(entry.appPkg)) ||
			senderApps.any { cfg.httpsInspectedApps.contains(it) }
		)

	val parsedStoredSource = if (entry.matchedRule.contains(" • ")) {
		entry.matchedRule.substringBefore(" • ")
	} else if (entry.matchedRule.startsWith("custom:")) {
		"Custom Rule"
	} else if (entry.matchedRule.contains(':')) {
		entry.matchedRule.substringBefore(':')
	} else {
		""
	}

	val parsedStoredPattern = if (entry.matchedRule.contains(" • ")) {
		entry.matchedRule.substringAfter(" • ")
	} else {
		entry.matchedRule
	}

	val effectiveRuleSource = when {
		liveVerdict.ruleSource.isNotEmpty() -> TranslationManager.localizeRuleSource(ctx, liveVerdict.ruleSource)
		parsedStoredSource.isNotEmpty() -> TranslationManager.localizeRuleSource(ctx, parsedStoredSource)
		isNowBlocked -> stringResource(R.string.rule_source_blocklist)
		else -> stringResource(R.string.rule_source_default)
	}

	val effectiveRulePattern = liveVerdict.matchedRule.ifEmpty { parsedStoredPattern }

	Column(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 20.dp, vertical = 12.dp),
	) {
		val isNowModified = !isNowBlocked && entry.isModified
		Row(verticalAlignment = Alignment.CenterVertically) {
			Box(
				contentAlignment = Alignment.Center,
				modifier = Modifier
					.size(40.dp)
					.clip(RoundedCornerShape(10.dp))
					.background(MaterialTheme.colorScheme.surfaceVariant),
			) {
				Icon(
					imageVector = when {
						isNowBlocked -> Icons.Default.Block
						isNowModified -> Icons.Default.Code
						else -> Icons.Default.Shield
					},
					contentDescription = null,
					tint = when {
						isNowBlocked -> ShieldRed
						isNowModified -> ShieldAmber
						else -> ShieldGreen
					},
					modifier = Modifier.size(20.dp),
				)
			}
			Spacer(Modifier.width(12.dp))
			Column(modifier = Modifier.weight(1f)) {
				Text(entry.target, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
				Spacer(Modifier.height(2.dp))
				Text(
					text = when {
						isNowBlocked -> "${stringResource(R.string.filter_blocked)} — $effectiveRuleSource"
						isNowModified -> "${stringResource(R.string.badge_modified)} — $effectiveRuleSource"
						else -> "${stringResource(R.string.filter_allowed)} — $effectiveRuleSource"
					},
					color = when {
						isNowBlocked -> ShieldRed
						isNowModified -> ShieldAmber
						else -> ShieldGreen
					},
					fontSize = 12.sp,
					fontWeight = FontWeight.Medium,
				)
			}
		}

		Spacer(Modifier.height(16.dp))
		HorizontalDivider(color = MaterialTheme.colorScheme.outline)
		Spacer(Modifier.height(12.dp))

		Text(stringResource(R.string.detail_actions), fontWeight = FontWeight.Medium, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Spacer(Modifier.height(4.dp))

		if (isHttpsDecryptedApp) {
			ActionRowItem(
				icon = Icons.Default.Code,
				tint = ShieldAmber,
				label = stringResource(R.string.detail_inspect_elements),
				onClick = onOpenElementInspector,
			)
		}

		if (!isNowBlocked) {
			ActionRowItem(
				icon = Icons.Default.Block,
				tint = ShieldRed,
				label = stringResource(R.string.detail_add_blocked),
				onClick = onQuickBlock,
			)
			ActionRowItem(
				icon = Icons.Default.Apps,
				tint = ShieldRed,
				label = stringResource(R.string.detail_block_for_apps),
				onClick = onOpenPerAppBlock,
			)
		} else {
			ActionRowItem(
				icon = Icons.Default.Shield,
				tint = ShieldGreen,
				label = stringResource(R.string.detail_add_allowed),
				onClick = onQuickAllow,
			)
		}
		ActionRowItem(
			icon = Icons.Default.Edit,
			tint = accent,
			label = stringResource(R.string.detail_edit_custom_rule),
			onClick = { onOpenCustomEditor(false) },
		)
		ActionRowItem(
			icon = Icons.Default.ContentCopy,
			tint = MaterialTheme.colorScheme.onSurfaceVariant,
			label = stringResource(R.string.detail_copy_clipboard),
			onClick = onCopy,
		)

		Spacer(Modifier.height(10.dp))
		HorizontalDivider(color = MaterialTheme.colorScheme.outline)
		Spacer(Modifier.height(10.dp))

		Text(stringResource(R.string.detail_info), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
		Spacer(Modifier.height(6.dp))
		InfoField(stringResource(R.string.detail_target), entry.target)
		val respTypeLabel = formatResponseTypeBadge(entry.contentType, entry.fileExt)
		if (respTypeLabel.isNotEmpty())
			InfoField(stringResource(R.string.detail_resp_type), respTypeLabel)
		InfoField(stringResource(R.string.detail_rule_source), effectiveRuleSource)
		if (effectiveRulePattern.isNotEmpty())
			InfoField(stringResource(R.string.detail_matched_rule), effectiveRulePattern)
		if (sourceDisplay.isNotEmpty())
			InfoField(stringResource(R.string.detail_source_app), sourceDisplay)
		InfoField(stringResource(R.string.detail_hits), entry.hitCount.toString())
		InfoField(stringResource(R.string.detail_first_seen), formatFullDate(entry.firstSeen, stringResource(R.string.never)))
		InfoField(stringResource(R.string.detail_last_seen), formatFullDate(entry.lastSeen, stringResource(R.string.never)))

		Spacer(Modifier.height(22.dp))
	}
}

@Composable
private fun ActionRowItem(
	icon: androidx.compose.ui.graphics.vector.ImageVector,
	tint: Color,
	label: String,
	onClick: () -> Unit,
) {
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(8.dp))
			.clickable(onClick = onClick)
			.padding(vertical = 9.dp, horizontal = 6.dp),
	) {
		Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
		Spacer(Modifier.width(12.dp))
		Text(label, fontSize = 13.5.sp, color = tint, fontWeight = FontWeight.Medium)
	}
}

@Composable
private fun InfoField(label: String, value: String) {
	Column(modifier = Modifier.padding(vertical = 3.dp)) {
		Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Text(value, fontSize = 13.5.sp)
	}
}


private fun formatFullDate(tsMillis: Long, neverLabel: String = "Never"): String {
	if (tsMillis <= 0L)
		return neverLabel

	return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(tsMillis))
}
