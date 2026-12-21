package com.renwixx.trueadblocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.MODE_EXACT
import com.renwixx.trueadblocker.data.MODE_REGEX
import com.renwixx.trueadblocker.data.MODE_WILDCARD
import com.renwixx.trueadblocker.engine.RuleEngine
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuleEditorDialog(
	initialRule: CustomRule?,
	prefillPattern: String = "",
	prefillIsAllow: Boolean = false,
	prefillAppPackages: Set<String> = emptySet(),
	installedApps: List<InstalledAppItem> = emptyList(),
	resolveAppLabel: (String) -> String = { it },
	onDismiss: () -> Unit,
	onSave: (CustomRule) -> Unit,
) {
	val startPattern = initialRule?.pattern ?: prefillPattern
	val startApps = remember(initialRule, prefillAppPackages) {
		if (initialRule != null) initialRule.targetAppSet() else prefillAppPackages
	}
	var pattern by remember { mutableStateOf(startPattern) }
	var matchMode by remember {
		mutableIntStateOf(
			initialRule?.matchMode ?: if (startPattern.contains('*') || startPattern.contains('?')) MODE_WILDCARD else MODE_EXACT
		)
	}
	var isAllow by remember { mutableStateOf(initialRule?.isAllow ?: prefillIsAllow) }
	var isRoute by remember { mutableStateOf(initialRule?.isRoute ?: startPattern.contains('/')) }
	var isPerAppScope by remember { mutableStateOf(startApps.isNotEmpty()) }
	var selectedApps by remember { mutableStateOf(startApps) }
	var appQuery by remember { mutableStateOf("") }
	var note by remember { mutableStateOf(initialRule?.note ?: "") }
	var testSample by remember {
		mutableStateOf(
			if (startPattern.isNotBlank() && !startPattern.contains('*')) "https://$startPattern" else "https://example.com/ad/banner.js"
		)
	}

	val regexError = if (matchMode == MODE_REGEX && pattern.isNotBlank()) {
		RuleEngine.validateRegex(pattern)
	} else {
		null
	}

	val encodedApps = if (isPerAppScope) CustomRule.encodeAppPackages(selectedApps) else ""
	val previewRule = CustomRule(
		id = initialRule?.id ?: 0L,
		pattern = pattern.trim(),
		matchMode = matchMode,
		isAllow = isAllow,
		isRoute = isRoute,
		isEnabled = initialRule?.isEnabled ?: true,
		note = note.trim(),
		appPackages = encodedApps,
	)

	val allSelectableApps = remember(installedApps, selectedApps) {
		val byPkg = LinkedHashMap<String, String>(installedApps.size + selectedApps.size)
		for (app in installedApps)
			byPkg[app.packageName] = app.label
		for (pkg in selectedApps) {
			if (!byPkg.containsKey(pkg))
				byPkg[pkg] = resolveAppLabel(pkg)
		}
		byPkg.entries
			.map { it.key to it.value }
			.sortedWith(compareByDescending<Pair<String, String>> { selectedApps.contains(it.first) }.thenBy { it.second.lowercase() })
	}

	val filteredApps = remember(allSelectableApps, appQuery) {
		val q = appQuery.trim().lowercase()
		if (q.isEmpty()) {
			allSelectableApps
		} else {
			allSelectableApps.filter { (pkg, label) ->
				label.lowercase().contains(q) || pkg.lowercase().contains(q)
			}
		}
	}

	val isTestMatched = if (pattern.isNotBlank() && regexError == null && testSample.isNotBlank()) {
		RuleEngine.testSingleCustomRule(previewRule, testSample)
	} else {
		false
	}

	val accent = MaterialTheme.colorScheme.primary

	Dialog(
		onDismissRequest = onDismiss,
		properties = DialogProperties(usePlatformDefaultWidth = false),
	) {
		Surface(
			shape = RoundedCornerShape(16.dp),
			color = MaterialTheme.colorScheme.surface,
			tonalElevation = 4.dp,
			modifier = Modifier
				.fillMaxWidth(0.94f)
				.padding(vertical = 16.dp),
		) {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.verticalScroll(rememberScrollState())
					.padding(horizontal = 20.dp, vertical = 16.dp),
			) {
				Text(
					text = if (initialRule != null) stringResource(R.string.rule_edit_title) else stringResource(R.string.rule_new_title),
					fontSize = 18.sp,
					fontWeight = FontWeight.SemiBold,
				)

				Spacer(Modifier.height(12.dp))
				Text(stringResource(R.string.rule_action), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
				FlowRow(
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					verticalArrangement = Arrangement.spacedBy(4.dp),
				) {
					FilterChip(
						selected = !isAllow,
						onClick = { isAllow = false },
						label = { Text(stringResource(R.string.rule_block), maxLines = 1, softWrap = false, fontSize = 13.sp) },
						colors = FilterChipDefaults.filterChipColors(
							selectedContainerColor = ShieldRed.copy(alpha = 0.22f),
							selectedLabelColor = ShieldRed,
						),
					)
					FilterChip(
						selected = isAllow,
						onClick = { isAllow = true },
						label = { Text(stringResource(R.string.rule_allow_exception), maxLines = 1, softWrap = false, fontSize = 13.sp) },
						colors = FilterChipDefaults.filterChipColors(
							selectedContainerColor = ShieldGreen.copy(alpha = 0.22f),
							selectedLabelColor = ShieldGreen,
						),
					)
				}

				Spacer(Modifier.height(8.dp))
				Text(stringResource(R.string.rule_scope), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
				FlowRow(
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					verticalArrangement = Arrangement.spacedBy(4.dp),
				) {
					FilterChip(
						selected = !isRoute,
						onClick = { isRoute = false },
						label = { Text(stringResource(R.string.rule_domain), maxLines = 1, softWrap = false, fontSize = 13.sp) },
						colors = FilterChipDefaults.filterChipColors(
							selectedContainerColor = accent.copy(alpha = 0.22f),
							selectedLabelColor = accent,
						),
					)
					FilterChip(
						selected = isRoute,
						onClick = { isRoute = true },
						label = { Text(stringResource(R.string.rule_url_route), maxLines = 1, softWrap = false, fontSize = 13.sp) },
						colors = FilterChipDefaults.filterChipColors(
							selectedContainerColor = accent.copy(alpha = 0.22f),
							selectedLabelColor = accent,
						),
					)
				}

				Spacer(Modifier.height(8.dp))
				Text(stringResource(R.string.rule_match_mode), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
				FlowRow(
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					verticalArrangement = Arrangement.spacedBy(4.dp),
				) {
					FilterChip(
						selected = matchMode == MODE_EXACT,
						onClick = { matchMode = MODE_EXACT },
						label = { Text(stringResource(R.string.rule_mode_exact), maxLines = 1, softWrap = false, fontSize = 13.sp) },
					)
					FilterChip(
						selected = matchMode == MODE_WILDCARD,
						onClick = { matchMode = MODE_WILDCARD },
						label = { Text("${stringResource(R.string.rule_mode_wildcard)} (*, ?)", maxLines = 1, softWrap = false, fontSize = 13.sp) },
					)
					FilterChip(
						selected = matchMode == MODE_REGEX,
						onClick = { matchMode = MODE_REGEX },
						label = { Text(stringResource(R.string.rule_mode_regex), maxLines = 1, softWrap = false, fontSize = 13.sp) },
					)
				}

				Spacer(Modifier.height(8.dp))
				Text(stringResource(R.string.rule_apps_scope), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
				FlowRow(
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					verticalArrangement = Arrangement.spacedBy(4.dp),
				) {
					FilterChip(
						selected = !isPerAppScope,
						onClick = { isPerAppScope = false },
						label = { Text(stringResource(R.string.rule_all_apps), maxLines = 1, softWrap = false, fontSize = 13.sp) },
						colors = FilterChipDefaults.filterChipColors(
							selectedContainerColor = accent.copy(alpha = 0.22f),
							selectedLabelColor = accent,
						),
					)
					FilterChip(
						selected = isPerAppScope,
						onClick = { isPerAppScope = true },
						label = {
							val lbl = if (selectedApps.isEmpty()) stringResource(R.string.rule_selected_apps) else "${stringResource(R.string.rule_selected_apps)} (${selectedApps.size})"
							Text(lbl, maxLines = 1, softWrap = false, fontSize = 13.sp)
						},
						colors = FilterChipDefaults.filterChipColors(
							selectedContainerColor = accent.copy(alpha = 0.22f),
							selectedLabelColor = accent,
						),
					)
				}

				if (isPerAppScope) {
					Spacer(Modifier.height(6.dp))
					Column(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.background(MaterialTheme.colorScheme.surfaceVariant)
							.padding(10.dp),
					) {
						OutlinedTextField(
							value = appQuery,
							onValueChange = { appQuery = it },
							textStyle = TextStyle(fontSize = 12.5.sp),
							placeholder = { Text(stringResource(R.string.search_placeholder), fontSize = 12.sp) },
							singleLine = true,
							modifier = Modifier.fillMaxWidth(),
						)
						Spacer(Modifier.height(6.dp))
						LazyColumn(
							modifier = Modifier
								.fillMaxWidth()
								.height(180.dp),
						) {
							items(filteredApps, key = { it.first }) { (pkg, label) ->
								val isChecked = selectedApps.contains(pkg)
								Row(
									verticalAlignment = Alignment.CenterVertically,
									modifier = Modifier
										.fillMaxWidth()
										.clip(RoundedCornerShape(8.dp))
										.clickable {
											selectedApps = if (isChecked) selectedApps - pkg else selectedApps + pkg
										}
										.padding(horizontal = 4.dp, vertical = 2.dp),
								) {
									Checkbox(
										checked = isChecked,
										onCheckedChange = { checked ->
											selectedApps = if (checked) selectedApps + pkg else selectedApps - pkg
										},
									)
									Spacer(Modifier.width(4.dp))
									Column(modifier = Modifier.weight(1f)) {
										Text(
											text = label,
											fontSize = 12.5.sp,
											fontWeight = FontWeight.Medium,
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
								}
							}
						}
					}
				}

				Spacer(Modifier.height(10.dp))
				OutlinedTextField(
					value = pattern,
					onValueChange = { txt ->
						pattern = txt
						if (txt.contains('/') && matchMode != MODE_REGEX)
							isRoute = true
					},
					textStyle = TextStyle(fontSize = 13.sp),
					label = {
						val hint = when {
							matchMode == MODE_REGEX -> stringResource(R.string.rule_hint_regex)
							isRoute && matchMode == MODE_WILDCARD -> stringResource(R.string.rule_hint_route_wild)
							isRoute -> stringResource(R.string.rule_hint_route_exact)
							matchMode == MODE_WILDCARD -> stringResource(R.string.rule_hint_host_wild)
							else -> stringResource(R.string.rule_hint_host_exact)
						}
						Text(hint, fontSize = 12.sp, maxLines = 1)
					},
					isError = regexError != null,
					supportingText = {
						if (regexError != null) {
							Text(regexError, color = ShieldRed, fontSize = 11.sp)
						} else if (isRoute) {
							Text(stringResource(R.string.rule_route_note), fontSize = 11.sp)
						}
					},
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)

				Spacer(Modifier.height(4.dp))
				OutlinedTextField(
					value = note,
					onValueChange = { note = it },
					textStyle = TextStyle(fontSize = 13.sp),
					label = { Text(stringResource(R.string.rule_note_label), fontSize = 12.sp) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)

				Spacer(Modifier.height(12.dp))
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(12.dp))
						.background(MaterialTheme.colorScheme.surfaceVariant)
						.padding(12.dp),
				) {
					Text(stringResource(R.string.rule_tester_title), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
					Spacer(Modifier.height(6.dp))
					OutlinedTextField(
						value = testSample,
						onValueChange = { testSample = it },
						textStyle = TextStyle(fontSize = 13.sp),
						label = { Text(stringResource(R.string.rule_test_input), fontSize = 11.sp) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)
					Spacer(Modifier.height(6.dp))
					val statusText = when {
						pattern.isBlank() -> stringResource(R.string.rule_test_enter)
						regexError != null -> stringResource(R.string.rule_test_invalid_regex)
						isTestMatched && isAllow -> stringResource(R.string.rule_test_match_allow)
						isTestMatched -> stringResource(R.string.rule_test_match_block)
						else -> stringResource(R.string.rule_test_no_match)
					}
					val statusCol = when {
						!isTestMatched -> MaterialTheme.colorScheme.onSurfaceVariant
						isAllow -> ShieldGreen
						else -> ShieldRed
					}
					Text(statusText, color = statusCol, fontSize = 12.sp, fontWeight = FontWeight.Medium)
				}

				Spacer(Modifier.height(12.dp))
				Row(
					horizontalArrangement = Arrangement.End,
					modifier = Modifier.fillMaxWidth(),
				) {
					TextButton(onClick = onDismiss) {
						Text(stringResource(R.string.cancel))
					}
					TextButton(
						enabled = pattern.isNotBlank() && regexError == null && (!isPerAppScope || selectedApps.isNotEmpty()),
						onClick = { onSave(previewRule) },
					) {
						Text(stringResource(R.string.save), color = accent, fontWeight = FontWeight.Bold)
					}
				}
			}
		}
	}
}
