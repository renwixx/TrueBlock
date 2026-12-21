package com.renwixx.trueadblocker.ui

import com.renwixx.trueadblocker.net.UpdateUiState

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.collectAsLazyPagingItems
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import com.renwixx.trueadblocker.ui.theme.AppEaseOut
import com.renwixx.trueadblocker.ui.theme.LocalMutedTextColor
import com.renwixx.trueadblocker.ui.theme.MonoTabular
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.TabularSans
import kotlin.math.cos
import kotlin.math.sin
import java.text.NumberFormat
import java.util.Locale
import com.renwixx.trueadblocker.R
import androidx.compose.ui.res.stringResource


@Composable
fun HomeScreen(
	vm: MainViewModel,
	onToggleVpn: () -> Unit,
	onOpenHttpsSetup: () -> Unit,
	onOpenActivity: () -> Unit,
	onOpenSettings: () -> Unit,
	onOpenEngineConfig: () -> Unit = {},
) {
	val vpn by vm.vpnState.collectAsState()
	val cfg by vm.config.collectAsState()
	val stats by vm.engineStats.collectAsState()
	val ca by vm.caStatus.collectAsState()
	val totalRequests by vm.totalRequests.collectAsState()
	val totalBlocked by vm.totalBlocked.collectAsState()
	val totalParamsRemoved by vm.totalTrackerParamsRemoved.collectAsState()
	val totalCname by vm.totalCnameUncloaked.collectAsState()
	val installedSet by vm.installedPkgSet.collectAsState()
	val updateState by vm.updateState.collectAsState()
	val accent = MaterialTheme.colorScheme.primary

	var isMenuOpen by remember { mutableStateOf(false) }

	val isActive = vpn.isRunning && !vpn.isPausedByNetworkRule && !vpn.isSnoozed
	val mutedColor = LocalMutedTextColor.current
	val ctx = LocalContext.current
	val locTransport = TranslationManager.localizeTransport(ctx, vpn.activeTransport)
	val statusDotColor by animateColorAsState(
		targetValue = when {
			isActive -> ShieldGreen
			vpn.isSnoozed || vpn.isPausedByNetworkRule -> ShieldAmber
			else -> mutedColor
		},
		animationSpec = tween(180, easing = AppEaseOut),
		label = "status_dot",
	)
	val statusHeadline = when {
		vpn.isRunning && vpn.isSnoozed -> {
			val mm = vpn.snoozeRemainingSec / 60
			val ss = vpn.snoozeRemainingSec % 60
			"${stringResource(R.string.status_snoozed)} · %d:%02d".format(mm, ss)
		}
		vpn.isRunning && vpn.isPausedByNetworkRule -> "${stringResource(R.string.status_paused)} · $locTransport"
		vpn.isRunning -> stringResource(R.string.status_active)
		else -> stringResource(R.string.status_deactivated)
	}

	Column(
		modifier = Modifier
			.fillMaxSize()
			.padding(horizontal = 20.dp, vertical = 12.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
	) {
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.height(48.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			Column(modifier = Modifier.weight(1f)) {
				Text(
					text = "TrueBlock",
					fontSize = 18.sp,
					fontWeight = FontWeight.SemiBold,
					color = MaterialTheme.colorScheme.onBackground,
				)
				Spacer(Modifier.height(2.dp))
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Box(
						modifier = Modifier
							.size(6.dp)
							.clip(CircleShape)
							.background(statusDotColor),
					)
					Text(
						text = statusHeadline,
						style = TabularSans,
						fontSize = 12.sp,
						fontWeight = FontWeight.Medium,
						color = when {
							isActive -> MaterialTheme.colorScheme.onSurface
							vpn.isSnoozed || vpn.isPausedByNetworkRule -> ShieldAmber
							else -> MaterialTheme.colorScheme.onSurfaceVariant
						},
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
			}
			Box {
				IconButton(onClick = { isMenuOpen = true }) {
					Icon(
						Icons.Default.MoreVert,
						contentDescription = null,
						tint = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.size(20.dp),
					)
				}
				DropdownMenu(
					expanded = isMenuOpen,
					onDismissRequest = { isMenuOpen = false },
				) {
					DropdownMenuItem(
						text = { Text(stringResource(R.string.menu_activity_logs)) },
						onClick = {
							isMenuOpen = false
							onOpenActivity()
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.menu_https_setup)) },
						onClick = {
							isMenuOpen = false
							onOpenHttpsSetup()
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.menu_engine_config)) },
						onClick = {
							isMenuOpen = false
							onOpenEngineConfig()
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.menu_sync_blocklists)) },
						onClick = {
							isMenuOpen = false
							vm.refreshAllBlocklists()
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.nav_settings)) },
						onClick = {
							isMenuOpen = false
							onOpenSettings()
						},
					)
				}
			}
		}

		Spacer(Modifier.weight(1f))

		val dialInteraction = remember { MutableInteractionSource() }
		val isDialPressed by dialInteraction.collectIsPressedAsState()
		val dialScale by animateFloatAsState(
			targetValue = if (isDialPressed) 0.975f else 1f,
			animationSpec = tween(140, easing = AppEaseOut),
			label = "dial_press",
		)
		val dialRingColor by animateColorAsState(
			targetValue = when {
				isActive -> accent
				vpn.isSnoozed || vpn.isPausedByNetworkRule -> ShieldAmber
				else -> MaterialTheme.colorScheme.outline
			},
			animationSpec = tween(220, easing = AppEaseOut),
			label = "dial_ring",
		)
		val powerIconTint by animateColorAsState(
			targetValue = when {
				isActive -> accent
				vpn.isSnoozed || vpn.isPausedByNetworkRule -> ShieldAmber
				else -> MaterialTheme.colorScheme.onSurfaceVariant
			},
			animationSpec = tween(200, easing = AppEaseOut),
			label = "power_tint",
		)

		// Moment #1: Instrumented Protection Dial (precision ticks, solid status ring, zero glow)
		Box(
			contentAlignment = Alignment.Center,
			modifier = Modifier
				.size(216.dp)
				.scale(dialScale)
				.clickable(
					interactionSource = dialInteraction,
					indication = null,
					onClick = onToggleVpn,
				),
		) {
			val innerDiskColor = MaterialTheme.colorScheme.surface
			val hairlineColor = MaterialTheme.colorScheme.outline
			val tickMajorColor = if (isActive) accent.copy(alpha = 0.55f) else hairlineColor
			val tickMinorColor = if (isActive) accent.copy(alpha = 0.24f) else hairlineColor.copy(alpha = 0.55f)

			Canvas(modifier = Modifier.fillMaxSize()) {
				val center = Offset(size.width / 2f, size.height / 2f)
				val outerTickR = (size.minDimension / 2f) - 2.dp.toPx()
				val tickCount = 36
				for (i in 0 until tickCount) {
					val angleRad = Math.toRadians((i * (360.0 / tickCount)) - 90.0)
					val isMajor = i % 3 == 0
					val tickLen = if (isMajor) 7.dp.toPx() else 4.dp.toPx()
					val cosA = cos(angleRad).toFloat()
					val sinA = sin(angleRad).toFloat()
					val start = Offset(center.x + (outerTickR - tickLen) * cosA, center.y + (outerTickR - tickLen) * sinA)
					val end = Offset(center.x + outerTickR * cosA, center.y + outerTickR * sinA)
					drawLine(
						color = if (isMajor) tickMajorColor else tickMinorColor,
						start = start,
						end = end,
						strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
						cap = StrokeCap.Round,
					)
				}

				val ringRadius = outerTickR - 14.dp.toPx()
				drawCircle(
					color = innerDiskColor,
					radius = ringRadius - 6.dp.toPx(),
					center = center,
				)
				drawCircle(
					color = hairlineColor,
					radius = ringRadius - 6.dp.toPx(),
					center = center,
					style = Stroke(width = 1.dp.toPx()),
				)
				drawCircle(
					color = dialRingColor,
					radius = ringRadius,
					center = center,
					style = Stroke(width = if (isActive) 4.dp.toPx() else 2.dp.toPx()),
				)
			}

			Column(horizontalAlignment = Alignment.CenterHorizontally) {
				Icon(
					imageVector = Icons.Default.PowerSettingsNew,
					contentDescription = if (vpn.isRunning) stringResource(R.string.btn_stop) else stringResource(R.string.btn_start),
					tint = powerIconTint,
					modifier = Modifier.size(48.dp),
				)
				if (vpn.isRunning) {
					Spacer(Modifier.height(6.dp))
					Text(
						text = if (vpn.isL3CaptureActive) "$locTransport · L3" else "$locTransport · DNS",
						style = MonoTabular,
						fontSize = 11.sp,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						maxLines = 1,
					)
				}
			}
		}

		Spacer(Modifier.weight(1f))

		val formattedBlocked = remember(totalBlocked) {
			NumberFormat.getIntegerInstance(Locale.US).format(totalBlocked)
		}
		val formattedTotal = remember(totalRequests, totalBlocked) {
			NumberFormat.getIntegerInstance(Locale.US).format(totalRequests.coerceAtLeast(totalBlocked))
		}
		val formattedParams = remember(totalParamsRemoved) {
			NumberFormat.getIntegerInstance(Locale.US).format(totalParamsRemoved)
		}

		Text(
			text = buildAnnotatedString {
				withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.SemiBold)) {
					append(formattedBlocked)
				}
				withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Normal)) {
					append(" / $formattedTotal")
				}
			},
			style = MonoTabular,
			fontSize = 24.sp,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)

		Spacer(Modifier.height(4.dp))

		Text(
			text = buildAnnotatedString {
				append("${ctx.getString(R.string.home_blocked_prefix)} ${ctx.getString(R.string.home_requests_suffix)}")
				if (totalParamsRemoved > 0L) {
					append(" · ")
					withStyle(SpanStyle(color = ShieldGreen, fontWeight = FontWeight.Medium)) {
						append("+$formattedParams")
					}
					append(" ${ctx.getString(R.string.home_params_removed)}")
				}
				if (totalCname > 0L) {
					append(" · ")
					withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)) {
						append("$totalCname")
					}
					append(" CNAME")
				}
			},
			style = TabularSans,
			fontSize = 12.sp,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)

		Spacer(Modifier.height(16.dp))

		// Instrumented Telemetry Strip (replaces floating pills)
		val domFmt = remember(stats.totalDomainRules) {
			NumberFormat.getIntegerInstance(Locale.US).format(stats.totalDomainRules)
		}
		val routeFmt = remember(stats.totalRouteRules) {
			NumberFormat.getIntegerInstance(Locale.US).format(stats.totalRouteRules)
		}
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(12.dp))
				.background(MaterialTheme.colorScheme.surface)
				.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
				.padding(horizontal = 12.dp, vertical = 10.dp),
		) {
			TelemetryCell(
				value = if (stats.isSyncing) stringResource(R.string.home_syncing) else domFmt,
				label = stringResource(R.string.home_domains),
				modifier = Modifier.weight(1f),
			)
			Box(
				modifier = Modifier
					.width(1.dp)
					.height(24.dp)
					.background(MaterialTheme.colorScheme.outline),
			)
			TelemetryCell(
				value = routeFmt,
				label = stringResource(R.string.home_routes),
				modifier = Modifier.weight(1f),
			)
			if (vpn.isRunning) {
				Box(
					modifier = Modifier
						.width(1.dp)
						.height(24.dp)
						.background(MaterialTheme.colorScheme.outline),
				)
				TelemetryCell(
					value = if (vpn.isL3CaptureActive) "L3" else "DNS",
					label = locTransport,
					modifier = Modifier.weight(0.8f),
				)
			}
		}

		AnimatedVisibility(visible = vpn.isRunning) {
			Column(horizontalAlignment = Alignment.CenterHorizontally) {
				Spacer(Modifier.height(12.dp))
				if (vpn.isSnoozed) {
					Row(
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(10.dp))
							.background(ShieldAmber.copy(alpha = 0.12f))
							.border(1.dp, ShieldAmber.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
							.clickable { vm.resumeProtection() }
							.padding(horizontal = 16.dp, vertical = 10.dp),
					) {
						Box(
							modifier = Modifier
								.size(6.dp)
								.clip(CircleShape)
								.background(ShieldAmber),
						)
						Text(
							text = stringResource(R.string.home_snoozed_banner),
							fontSize = 13.sp,
							fontWeight = FontWeight.Medium,
							color = ShieldAmber,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
						)
					}
				} else {
					Row(
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						Text(stringResource(R.string.snooze), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
						for (mins in listOf(1, 5, 15)) {
							Box(
								modifier = Modifier
									.clip(RoundedCornerShape(8.dp))
									.background(MaterialTheme.colorScheme.surface)
									.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
									.clickable { vm.snoozeProtection(mins) }
									.padding(horizontal = 12.dp, vertical = 6.dp),
							) {
								Text(
									text = "${mins}${stringResource(R.string.min_short)}",
									style = MonoTabular,
									fontSize = 12.sp,
									fontWeight = FontWeight.Medium,
									color = MaterialTheme.colorScheme.onSurface,
								)
							}
						}
					}
				}
			}
		}

		val isUpdateBannerVisible = (updateState is UpdateUiState.Available && (updateState as UpdateUiState.Available).info.isAlert) ||
			updateState is UpdateUiState.Downloading ||
			updateState is UpdateUiState.ReadyToInstall
		AnimatedVisibility(visible = isUpdateBannerVisible) {
			Column {
				Spacer(Modifier.height(12.dp))
				val uState = updateState
				val info = when (uState) {
					is UpdateUiState.Available -> uState.info
					is UpdateUiState.Downloading -> uState.info
					is UpdateUiState.ReadyToInstall -> uState.info
					else -> null
				}
				if (info != null) {
					Column(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.background(MaterialTheme.colorScheme.surface)
							.border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
							.padding(horizontal = 16.dp, vertical = 12.dp),
					) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Icon(Icons.Default.FileDownload, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
							Spacer(Modifier.width(12.dp))
							Column(modifier = Modifier.weight(1f)) {
								Text(
									text = "${stringResource(R.string.home_update_available)}: ${info.versionName}",
									fontWeight = FontWeight.Medium,
									fontSize = 13.5.sp,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
								if (info.notes.isNotEmpty()) {
									Text(
										text = info.notes,
										fontSize = 12.sp,
										color = MaterialTheme.colorScheme.onSurfaceVariant,
										maxLines = 1,
										overflow = TextOverflow.Ellipsis,
									)
								}
							}
							Spacer(Modifier.width(8.dp))
							if (uState is UpdateUiState.Downloading) {
								Text(
									text = "${(uState.progress * 100).toInt()}%",
									style = MonoTabular,
									fontWeight = FontWeight.Medium,
									fontSize = 12.sp,
									color = accent,
								)
							} else {
								Button(
									onClick = { vm.downloadAndInstallUpdate() },
									shape = RoundedCornerShape(8.dp),
									contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
								) {
									Text(
										text = if (uState is UpdateUiState.ReadyToInstall) stringResource(R.string.home_install) else stringResource(R.string.home_update),
										fontSize = 12.sp,
										maxLines = 1,
									)
								}
							}
						}
						if (uState is UpdateUiState.Downloading) {
							Spacer(Modifier.height(8.dp))
							LinearProgressIndicator(
								progress = { uState.progress.coerceIn(0f, 1f) },
								color = accent,
								trackColor = MaterialTheme.colorScheme.outline,
								modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
							)
						}
					}
				}
			}
		}

		Spacer(Modifier.height(12.dp))

		val isHttpsTrusted = cfg.isHttpsFiltering && ca.isReady && ca.isInstalledInSystem
		val installedHttpsCount = remember(cfg.httpsInspectedApps, installedSet) {
			if (installedSet.isEmpty()) cfg.httpsInspectedApps.size else cfg.httpsInspectedApps.count { installedSet.contains(it) }
		}
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(12.dp))
				.background(MaterialTheme.colorScheme.surface)
				.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
				.clickable(onClick = onOpenHttpsSetup)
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
					imageVector = Icons.Default.Lock,
					contentDescription = null,
					tint = if (isHttpsTrusted) ShieldGreen else MaterialTheme.colorScheme.onSurfaceVariant,
					modifier = Modifier.size(18.dp),
				)
			}
			Spacer(Modifier.width(12.dp))
			Column(modifier = Modifier.weight(1f)) {
				Text(
					text = when {
						isHttpsTrusted -> stringResource(R.string.home_https_active_title)
						cfg.isHttpsFiltering && ca.isReady -> stringResource(R.string.home_https_install_title)
						else -> stringResource(R.string.home_https_configure_title)
					},
					fontWeight = FontWeight.Medium,
					fontSize = 14.sp,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				Spacer(Modifier.height(2.dp))
				Text(
					text = when {
						isHttpsTrusted -> "${stringResource(R.string.home_https_active_sub)} ($installedHttpsCount ${stringResource(R.string.apps_count_unit)})"
						cfg.isHttpsFiltering && ca.isReady -> stringResource(R.string.home_https_install_sub)
						else -> stringResource(R.string.home_https_configure_sub)
					},
					fontSize = 12.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
			Box(
				modifier = Modifier
					.size(6.dp)
					.clip(CircleShape)
					.background(
						when {
							isHttpsTrusted -> ShieldGreen
							cfg.isHttpsFiltering && ca.isReady -> ShieldAmber
							else -> mutedColor
						}
					),
			)
			Spacer(Modifier.width(8.dp))
			Icon(
				imageVector = Icons.Default.ChevronRight,
				contentDescription = null,
				tint = mutedColor,
				modifier = Modifier.size(18.dp),
			)
		}

		Spacer(Modifier.height(4.dp))
	}
}

@Composable
private fun TelemetryCell(
	value: String,
	label: String,
	modifier: Modifier = Modifier,
) {
	Column(
		horizontalAlignment = Alignment.CenterHorizontally,
		modifier = modifier.padding(horizontal = 4.dp),
	) {
		Text(
			text = value,
			style = MonoTabular,
			fontSize = 13.sp,
			fontWeight = FontWeight.Medium,
			color = MaterialTheme.colorScheme.onSurface,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
		Spacer(Modifier.height(2.dp))
		Text(
			text = label,
			fontSize = 11.sp,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
}
