package com.renwixx.trueadblocker.ui

import com.renwixx.trueadblocker.net.UpdateUiState

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.paging.LoadState
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.collectAsLazyPagingItems
import com.renwixx.trueadblocker.data.AggregatedLog
import com.renwixx.trueadblocker.data.CustomRule
import com.renwixx.trueadblocker.data.HttpsDomainGroup
import com.renwixx.trueadblocker.data.RawLog
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import com.renwixx.trueadblocker.ui.theme.AppEaseOut
import com.renwixx.trueadblocker.ui.theme.LocalMutedTextColor
import com.renwixx.trueadblocker.ui.theme.MonoTabular
import com.renwixx.trueadblocker.ui.theme.ShieldAmber
import com.renwixx.trueadblocker.ui.theme.ShieldGreen
import com.renwixx.trueadblocker.ui.theme.ShieldRed
import com.renwixx.trueadblocker.ui.theme.TabularSans
import kotlin.math.cos
import kotlin.math.sin
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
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

data class InspectedEntry(
	val target: String,
	val isBlocked: Boolean,
	val isRoute: Boolean,
	val hitCount: Long,
	val firstSeen: Long,
	val lastSeen: Long,
	val appPkg: String,
	val matchedRule: String,
	val proto: String,
	val contentType: String = "",
	val fileExt: String = "",
	val isModified: Boolean = false,
)

fun shortenUrlForDisplay(target: String): String {
	val slashIdx = target.indexOf('/')
	if (slashIdx < 0)
		return target

	val host = target.substring(0, slashIdx)
	val rest = target.substring(slashIdx)
	val qIdx = rest.indexOf('?')
	val pathOnly = if (qIdx >= 0) rest.substring(0, qIdx) else rest
	val hasQuery = qIdx >= 0

	val segs = pathOnly.split('/').filter { it.isNotEmpty() }
	val compactPath = when {
		segs.isEmpty() -> "/"
		segs.size <= 2 && pathOnly.length <= 42 -> pathOnly
		segs.size == 1 -> "/${segs[0].take(28)}…"
		else -> {
			val first = segs.first().take(16)
			val last = segs.last().take(24)
			if (segs.size > 2) "/$first/…/$last" else "/$first/$last"
		}
	}

	return if (hasQuery) "$host$compactPath?…" else "$host$compactPath"
}

private fun formatResponseTypeBadge(contentType: String, fileExt: String): String {
	if (fileExt.isNotEmpty() && contentType == "file")
		return ".${fileExt.uppercase()}"

	return when (contentType) {
		"image" -> if (fileExt.isNotEmpty()) "IMG.${fileExt.uppercase()}" else "IMG"
		"video" -> if (fileExt.isNotEmpty()) "VID.${fileExt.uppercase()}" else "VID"
		"audio" -> if (fileExt.isNotEmpty()) "AUD.${fileExt.uppercase()}" else "AUD"
		"file" -> "FILE"
		"default" -> "TEXT/API"
		else -> ""
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(vm: MainViewModel) {
	val filter by vm.activityFilter.collectAsState()
	val rulesRev by vm.rulesRevision.collectAsState()
	val labelRev by vm.labelRevision.collectAsState()
	val totalReq by vm.totalRequests.collectAsState()
	val loggedApps by vm.loggedApps.collectAsState()
	val installedApps by vm.installedApps.collectAsState()
	val aggItems = vm.pagedAggregated.collectAsLazyPagingItems()
	val domainItems = vm.pagedHttpsDomains.collectAsLazyPagingItems()
	val rawItems = vm.pagedRaw.collectAsLazyPagingItems()
	val accent = MaterialTheme.colorScheme.primary
	val ctx = LocalContext.current
	val haptics = LocalHapticFeedback.current
	val lifecycleOwner = LocalLifecycleOwner.current

	val rawListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
	val domainListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
	val aggListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

	var isResumed by remember {
		mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
	}
	var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
	LaunchedEffect(isResumed, filter) {
		if (!isResumed)
			return@LaunchedEffect
		nowMs = System.currentTimeMillis()
		while (true) {
			delay(30_000L)
			nowMs = System.currentTimeMillis()
		}
	}
	DisposableEffect(lifecycleOwner) {
		val obs = LifecycleEventObserver { _, event ->
			when (event) {
				Lifecycle.Event.ON_RESUME -> isResumed = true
				Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
				else -> {}
			}
		}
		lifecycleOwner.lifecycle.addObserver(obs)
		onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
	}

	fun copyTargetToClipboard(value: String) {
		haptics.performHapticFeedback(HapticFeedbackType.LongPress)
		val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
		cb.setPrimaryClip(ClipData.newPlainText("url", value))
		vm.postMessage("${ctx.getString(R.string.msg_copied)}: $value")
	}

	var isSearchVisible by remember { mutableStateOf(filter.query.isNotEmpty()) }
	var isFilterMenuOpen by remember { mutableStateOf(false) }
	var isAppFilterDialogOpen by remember { mutableStateOf(false) }
	var isTypeFilterDialogOpen by remember { mutableStateOf(false) }
	var selectedEntry by remember { mutableStateOf<InspectedEntry?>(null) }
	var inspectedModEntry by remember { mutableStateOf<InspectedEntry?>(null) }
	var ruleEditorTarget by remember { mutableStateOf<Triple<String, Boolean, Set<String>>?>(null) }

	val isShowingRawList = filter.viewMode == ACTIVITY_MODE_LIVE_RAW ||
		(filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.isHttpsLiveStream)
	val isShowingHttpsDomainList = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS &&
		!isShowingRawList &&
		filter.isGroupHttpsByDomain &&
		filter.selectedHttpsDomain.isEmpty()

	val activeListState = when {
		isShowingRawList -> rawListState
		isShowingHttpsDomainList -> domainListState
		else -> aggListState
	}
	val filterScrollKey = "${filter.viewMode}|${filter.blockFilter}|${filter.appPkgFilter}|${filter.query}|${filter.isTopSort}|${filter.responseTypeFilter}|${filter.customFileExt}|${filter.selectedHttpsDomain}|${filter.isGroupHttpsByDomain}|${filter.isHttpsLiveStream}"
	var lastFilterScrollKey by rememberSaveable { mutableStateOf(filterScrollKey) }
	LaunchedEffect(filterScrollKey) {
		if (lastFilterScrollKey != filterScrollKey) {
			lastFilterScrollKey = filterScrollKey
			activeListState.scrollToItem(0)
		}
	}
	val isAtTop by remember(activeListState) {
		derivedStateOf {
			activeListState.firstVisibleItemIndex == 0 && activeListState.firstVisibleItemScrollOffset == 0
		}
	}
	var lastSyncedReq by remember { mutableStateOf(totalReq) }
	// Refresh live traffic ONLY while resumed and pinned to the top so scrolled lists never jump
	LaunchedEffect(totalReq, isResumed, isAtTop, isShowingRawList, isShowingHttpsDomainList) {
		if (!isResumed || !isAtTop || totalReq == lastSyncedReq)
			return@LaunchedEffect
		delay(1200L)
		if (!isResumed || !isAtTop)
			return@LaunchedEffect
		lastSyncedReq = totalReq
		when {
			isShowingRawList -> rawItems.refresh()
			isShowingHttpsDomainList -> domainItems.refresh()
			else -> aggItems.refresh()
		}
	}

	BackHandler(enabled = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.selectedHttpsDomain.isNotEmpty()) {
		vm.updateActivityFilter { it.copy(selectedHttpsDomain = "") }
	}

	Box(modifier = Modifier.fillMaxSize()) {
	Column(modifier = Modifier.fillMaxSize()) {
		ScreenHeader(title = stringResource(R.string.activity_title)) {
			if (filter.viewMode == ACTIVITY_MODE_HTTPS_URLS) {
				FilterChip(
					selected = filter.isHttpsLiveStream,
					onClick = { vm.updateActivityFilter { it.copy(isHttpsLiveStream = !it.isHttpsLiveStream) } },
					label = { Text(if (filter.isHttpsLiveStream) stringResource(R.string.act_live) else stringResource(R.string.act_grouped), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
				Spacer(Modifier.width(2.dp))
			}

			IconButton(onClick = {
				isSearchVisible = !isSearchVisible
				if (!isSearchVisible && filter.query.isNotEmpty())
					vm.updateActivityFilter { it.copy(query = "") }
			}) {
				Icon(Icons.Default.Search, contentDescription = ctx.getString(R.string.search_placeholder))
			}

			Box {
				IconButton(onClick = { isFilterMenuOpen = true }) {
					Icon(
						Icons.Default.FilterList,
						contentDescription = null,
						tint = if (filter.blockFilter != -1) accent else MaterialTheme.colorScheme.onSurface,
					)
				}
				DropdownMenu(
					expanded = isFilterMenuOpen,
					onDismissRequest = { isFilterMenuOpen = false },
				) {
					DropdownMenuItem(
						text = { Text(stringResource(R.string.act_all_requests)) },
						onClick = {
							isFilterMenuOpen = false
							vm.updateActivityFilter { it.copy(blockFilter = -1) }
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.act_blocked_only)) },
						onClick = {
							isFilterMenuOpen = false
							vm.updateActivityFilter { it.copy(blockFilter = 1) }
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.act_modified_only), color = ShieldAmber) },
						onClick = {
							isFilterMenuOpen = false
							vm.updateActivityFilter { it.copy(blockFilter = 2) }
						},
					)
					DropdownMenuItem(
						text = { Text(stringResource(R.string.act_allowed_only)) },
						onClick = {
							isFilterMenuOpen = false
							vm.updateActivityFilter { it.copy(blockFilter = 0) }
						},
					)
				}
			}

			IconButton(onClick = { vm.clearTrafficLogs() }) {
				Icon(Icons.Default.DeleteOutline, contentDescription = ctx.getString(R.string.clear_button))
			}
		}

		TabRow(
			selectedTabIndex = filter.viewMode.coerceIn(0, 2),
			containerColor = Color.Transparent,
			contentColor = accent,
			indicator = { positions ->
				TabRowDefaults.SecondaryIndicator(
					Modifier.tabIndicatorOffset(positions[filter.viewMode.coerceIn(0, 2)]),
					color = accent,
				)
			},
		) {
			Tab(
				selected = filter.viewMode == ACTIVITY_MODE_GROUPED,
				onClick = { vm.updateActivityFilter { it.copy(viewMode = ACTIVITY_MODE_GROUPED, selectedHttpsDomain = "") } },
				text = { Text(stringResource(R.string.tab_grouped), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
			)
			Tab(
				selected = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS,
				onClick = { vm.updateActivityFilter { it.copy(viewMode = ACTIVITY_MODE_HTTPS_URLS) } },
				text = { Text(stringResource(R.string.tab_https_urls), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
			)
			Tab(
				selected = filter.viewMode == ACTIVITY_MODE_LIVE_RAW,
				onClick = { vm.updateActivityFilter { it.copy(viewMode = ACTIVITY_MODE_LIVE_RAW, selectedHttpsDomain = "") } },
				text = { Text(stringResource(R.string.tab_live_raw), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
			)
		}

		AnimatedVisibility(visible = isSearchVisible) {
			OutlinedTextField(
				value = filter.query,
				onValueChange = { q -> vm.updateActivityFilter { it.copy(query = q) } },
				placeholder = { Text(stringResource(R.string.act_search_hint)) },
				singleLine = true,
				trailingIcon = {
					if (filter.query.isNotEmpty()) {
						IconButton(onClick = { vm.updateActivityFilter { it.copy(query = "") } }) {
							Icon(Icons.Default.Close, contentDescription = ctx.getString(R.string.clear_button))
						}
					}
				},
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 16.dp, vertical = 4.dp),
			)
		}

		Row(
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.horizontalScroll(rememberScrollState())
				.padding(horizontal = 14.dp, vertical = 4.dp),
		) {
			val activeAppLabel = remember(filter.appPkgFilter, labelRev, ctx.getString(R.string.all_apps)) {
				if (filter.appPkgFilter.isEmpty()) {
					ctx.getString(R.string.all_apps)
				} else {
					vm.appLabelFast(filter.appPkgFilter).substringBefore(" (")
				}
			}
			FilterChip(
				selected = filter.appPkgFilter.isNotEmpty(),
				onClick = { isAppFilterDialogOpen = true },
				leadingIcon = { Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(16.dp)) },
				trailingIcon = if (filter.appPkgFilter.isNotEmpty()) {
					{
						Icon(
							Icons.Default.Close,
							contentDescription = stringResource(R.string.clear_button),
							modifier = Modifier
								.size(16.dp)
								.clickable { vm.updateActivityFilter { it.copy(appPkgFilter = "") } },
						)
					}
				} else {
					null
				},
				label = { Text(activeAppLabel, fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
			)

			FilterChip(
				selected = filter.blockFilter == 1,
				onClick = { vm.updateActivityFilter { it.copy(blockFilter = if (it.blockFilter == 1) -1 else 1) } },
				label = { Text(stringResource(R.string.filter_blocked), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				colors = FilterChipDefaults.filterChipColors(
					selectedContainerColor = ShieldRed.copy(alpha = 0.22f),
					selectedLabelColor = ShieldRed,
				),
			)
			FilterChip(
				selected = filter.blockFilter == 0,
				onClick = { vm.updateActivityFilter { it.copy(blockFilter = if (it.blockFilter == 0) -1 else 0) } },
				label = { Text(stringResource(R.string.filter_allowed), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				colors = FilterChipDefaults.filterChipColors(
					selectedContainerColor = ShieldGreen.copy(alpha = 0.22f),
					selectedLabelColor = ShieldGreen,
				),
			)

			if (!isShowingRawList) {
				FilterChip(
					selected = !filter.isTopSort,
					onClick = { vm.updateActivityFilter { it.copy(isTopSort = false) } },
					label = { Text(stringResource(R.string.act_recent), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
				FilterChip(
					selected = filter.isTopSort,
					onClick = { vm.updateActivityFilter { it.copy(isTopSort = true) } },
					label = { Text(stringResource(R.string.act_top_hits), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
			}

			if (filter.viewMode == ACTIVITY_MODE_HTTPS_URLS) {
				FilterChip(
					selected = filter.isShortenUrls,
					onClick = { vm.updateActivityFilter { it.copy(isShortenUrls = !it.isShortenUrls) } },
					label = { Text(stringResource(R.string.act_short_urls), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
				if (!isShowingRawList) {
					FilterChip(
						selected = filter.isGroupHttpsByDomain,
						onClick = {
							vm.updateActivityFilter {
								it.copy(isGroupHttpsByDomain = !it.isGroupHttpsByDomain, selectedHttpsDomain = "")
							}
						},
						label = { Text(stringResource(R.string.act_by_domain), fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
					)
				}
				val typeLabel = when (filter.responseTypeFilter) {
					"image" -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_images)}"
					"video" -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_video)}"
					"audio" -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_audio)}"
					"default" -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_default)}"
					"file" -> if (filter.customFileExt.isNotBlank()) "${stringResource(R.string.act_type_files)}: .${filter.customFileExt.trim().removePrefix(".")}" else "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.act_type_files)}"
					else -> "${stringResource(R.string.act_type_prefix)}: ${stringResource(R.string.filter_all)}"
				}
				FilterChip(
					selected = filter.responseTypeFilter.isNotEmpty(),
					onClick = { isTypeFilterDialogOpen = true },
					trailingIcon = if (filter.responseTypeFilter.isNotEmpty()) {
						{
							Icon(
								Icons.Default.Close,
								contentDescription = stringResource(R.string.clear_button),
								modifier = Modifier
									.size(16.dp)
									.clickable { vm.updateActivityFilter { it.copy(responseTypeFilter = "", customFileExt = "") } },
							)
						}
					} else {
						null
					},
					label = { Text(typeLabel, fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
				)
			}
		}

		AnimatedVisibility(visible = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.selectedHttpsDomain.isNotEmpty()) {
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier
					.fillMaxWidth()
					.background(MaterialTheme.colorScheme.surface)
					.clickable { vm.updateActivityFilter { it.copy(selectedHttpsDomain = "") } }
					.padding(horizontal = 12.dp, vertical = 8.dp),
			) {
				Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.act_all_domains), tint = accent, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(8.dp))
				Text(
					text = "${stringResource(R.string.act_paths_on)} ${filter.selectedHttpsDomain}",
					fontWeight = FontWeight.SemiBold,
					fontSize = 13.sp,
					color = accent,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier.weight(1f),
				)
				Text(stringResource(R.string.act_all_domains), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
		}

		val listModeKey = when {
			isShowingRawList -> "raw"
			isShowingHttpsDomainList -> "domains"
			else -> "agg_${filter.selectedHttpsDomain}"
		}
		AnimatedContent(
			targetState = listModeKey,
			transitionSpec = { fadeIn(tween(150)).togetherWith(fadeOut(tween(100))) },
			label = "activity_list_mode",
			modifier = Modifier.weight(1f),
		) { modeKey ->
			when {
				modeKey == "raw" -> {
					Box(modifier = Modifier.fillMaxSize()) {
						LazyColumn(
							state = rawListState,
							modifier = Modifier.fillMaxSize(),
							contentPadding = PaddingValues(vertical = 2.dp),
						) {
							items(
								count = rawItems.itemCount,
								key = { idx -> rawItems.peek(idx)?.id ?: (-idx.toLong()) },
								contentType = { "raw_row" },
							) { idx ->
								val item = rawItems[idx] ?: return@items
								val isRouteItem = item.target.indexOf('/') >= 0
								val customOverride = remember(item.target, isRouteItem, item.appPkg, rulesRev) {
									vm.matchCustomFast(item.target, isRouteItem, item.appPkg)
								}
								val appLabel = remember(item.appPkg, labelRev) { vm.appLabelFast(item.appPkg) }
								val displayText = if (filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.isShortenUrls) {
									shortenUrlForDisplay(item.target)
								} else {
									item.target
								}
								RawTrafficRow(
									item = item,
									displayTarget = displayText,
									isOverrideBlocked = customOverride?.isBlocked,
									overrideRule = customOverride?.summaryText() ?: "",
									appLabel = appLabel,
									onClick = {
										selectedEntry = InspectedEntry(
											target = item.target,
											isBlocked = item.isBlocked,
											isRoute = isRouteItem,
											hitCount = 1L,
											firstSeen = item.ts,
											lastSeen = item.ts,
											appPkg = item.appPkg,
											matchedRule = item.matchedRule,
											proto = item.proto,
											contentType = item.contentType,
											fileExt = item.fileExt,
											isModified = item.isModified,
										)
									},
									onLongCopy = { copyTargetToClipboard(item.target) },
								)
								HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
							}
						}
						if (rawItems.itemCount == 0 && rawItems.loadState.refresh is LoadState.NotLoading)
							EmptyTrafficPlaceholder(isHttpsTab = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS)
					}
				}
				modeKey == "domains" -> {
					Box(modifier = Modifier.fillMaxSize()) {
						LazyColumn(
							state = domainListState,
							modifier = Modifier.fillMaxSize(),
							contentPadding = PaddingValues(vertical = 2.dp),
						) {
							items(
								count = domainItems.itemCount,
								key = { idx -> domainItems.peek(idx)?.host ?: "dom_$idx" },
								contentType = { "https_domain_row" },
							) { idx ->
								val grp = domainItems[idx] ?: return@items
								val appLabel = remember(grp.lastApp, labelRev) { vm.appLabelFast(grp.lastApp) }
								HttpsDomainGroupRow(
									group = grp,
									nowMs = nowMs,
									appLabel = appLabel,
									onClick = { vm.updateActivityFilter { it.copy(selectedHttpsDomain = grp.host) } },
									onLongCopy = { copyTargetToClipboard(grp.host) },
								)
								HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
							}
						}
						if (domainItems.itemCount == 0 && domainItems.loadState.refresh is LoadState.NotLoading)
							EmptyTrafficPlaceholder(isHttpsTab = true)
					}
				}
				else -> {
					Box(modifier = Modifier.fillMaxSize()) {
						LazyColumn(
							state = aggListState,
							modifier = Modifier.fillMaxSize(),
							contentPadding = PaddingValues(vertical = 2.dp),
						) {
							items(
								count = aggItems.itemCount,
								key = { idx -> aggItems.peek(idx)?.target ?: "agg_$idx" },
								contentType = { "agg_row" },
							) { idx ->
								val item = aggItems[idx] ?: return@items
								val customOverride = remember(item.target, item.isRoute, item.lastApp, rulesRev) {
									vm.matchCustomFast(item.target, item.isRoute, item.lastApp)
								}
								val appLabel = remember(item.lastApp, labelRev) { vm.appLabelFast(item.lastApp) }
								val displayText = if (filter.viewMode == ACTIVITY_MODE_HTTPS_URLS && filter.isShortenUrls) {
									shortenUrlForDisplay(item.target)
								} else {
									item.target
								}
								AggregatedTrafficRow(
									item = item,
									displayTarget = displayText,
									nowMs = nowMs,
									isOverrideBlocked = customOverride?.isBlocked,
									overrideRule = customOverride?.summaryText() ?: "",
									appLabel = appLabel,
									onClick = {
										selectedEntry = InspectedEntry(
											target = item.target,
											isBlocked = item.isBlocked,
											isRoute = item.isRoute,
											hitCount = item.hitCount,
											firstSeen = item.firstSeen,
											lastSeen = item.lastSeen,
											appPkg = item.lastApp,
											matchedRule = item.lastRule,
											proto = if (item.isRoute) "HTTP/S" else "DNS",
											contentType = item.contentType,
											fileExt = item.fileExt,
											isModified = item.isModified,
										)
									},
									onLongCopy = { copyTargetToClipboard(item.target) },
								)
								HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
							}
						}
						if (aggItems.itemCount == 0 && aggItems.loadState.refresh is LoadState.NotLoading)
							EmptyTrafficPlaceholder(isHttpsTab = filter.viewMode == ACTIVITY_MODE_HTTPS_URLS)
					}
				}
			}
		}
	}

	if (isAppFilterDialogOpen) {
		ActivityAppFilterDialog(
			loggedPackages = loggedApps,
			installedApps = installedApps,
			selectedPkg = filter.appPkgFilter,
			resolveLabel = { pkg -> vm.appLabelFast(pkg) },
			getCachedIcon = { pkg -> vm.getCachedAppIcon(pkg) },
			getIcon = { pkg -> vm.getAppIcon(pkg) },
			onDismiss = { isAppFilterDialogOpen = false },
			onSelect = { pkg ->
				vm.updateActivityFilter { it.copy(appPkgFilter = pkg) }
				isAppFilterDialogOpen = false
			},
		)
	}

	if (isTypeFilterDialogOpen) {
		ResponseTypeFilterDialog(
			currentType = filter.responseTypeFilter,
			currentExt = filter.customFileExt,
			onDismiss = { isTypeFilterDialogOpen = false },
			onApply = { typeVal, extVal ->
				vm.updateActivityFilter { it.copy(responseTypeFilter = typeVal, customFileExt = extVal) }
				isTypeFilterDialogOpen = false
			},
		)
	}

	selectedEntry?.let { entry ->
		ModalBottomSheet(
			onDismissRequest = { selectedEntry = null },
			containerColor = MaterialTheme.colorScheme.surface,
		) {
			ActivityDetailSheet(
				vm = vm,
				entry = entry,
				rulesRev = rulesRev,
				onQuickBlock = {
					vm.quickToggleDomainRule(entry.target, isMakeBlocked = true)
					selectedEntry = null
				},
				onQuickAllow = {
					vm.quickToggleDomainRule(entry.target, isMakeBlocked = false)
					selectedEntry = null
				},
				onOpenCustomEditor = { isAllowRule ->
					val prefill = entry.target
					selectedEntry = null
					ruleEditorTarget = Triple(prefill, isAllowRule, emptySet())
				},
				onOpenPerAppBlock = {
					val prefill = entry.target
					val prefillApps = if (entry.appPkg.isNotEmpty() && entry.appPkg != "System DNS") setOf(entry.appPkg) else emptySet()
					selectedEntry = null
					ruleEditorTarget = Triple(prefill, false, prefillApps)
				},
				onOpenElementInspector = {
					val targetEntry = entry
					selectedEntry = null
					inspectedModEntry = targetEntry
				},
				onCopy = {
					val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
					cb.setPrimaryClip(ClipData.newPlainText("url", entry.target))
					vm.postMessage(ctx.getString(R.string.msg_copied_to_clipboard))
				},
			)
		}
	}

	inspectedModEntry?.let { modEntry ->
		HttpsModificationInspectorDialog(
			vm = vm,
			entry = modEntry,
			onDismiss = { inspectedModEntry = null },
		)
	}
	}

	ruleEditorTarget?.let { (prefill, isAllowPrefill, prefillApps) ->
		RuleEditorDialog(
			initialRule = null,
			prefillPattern = prefill,
			prefillIsAllow = isAllowPrefill,
			prefillAppPackages = prefillApps,
			installedApps = installedApps,
			resolveAppLabel = { pkg -> vm.appLabelFast(pkg) },
			onDismiss = { ruleEditorTarget = null },
			onSave = { rule: CustomRule ->
				vm.saveCustomRule(rule)
				ruleEditorTarget = null
			},
		)
	}
}

@Composable
private fun EmptyTrafficPlaceholder(isHttpsTab: Boolean = false) {
	Box(
		contentAlignment = Alignment.Center,
		modifier = Modifier.fillMaxSize().padding(32.dp),
	) {
		Text(
			text = if (isHttpsTab) stringResource(R.string.act_empty_https) else stringResource(R.string.act_empty_default),
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			fontSize = 14.sp,
		)
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HttpsDomainGroupRow(
	group: HttpsDomainGroup,
	nowMs: Long,
	appLabel: String,
	onClick: () -> Unit,
	onLongCopy: () -> Unit,
) {
	val ctx = LocalContext.current
	val accent = MaterialTheme.colorScheme.primary
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.combinedClickable(onClick = onClick, onLongClick = onLongCopy)
			.padding(horizontal = 16.dp, vertical = 10.dp),
	) {
		Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
			Icon(
				imageVector = Icons.Default.Language,
				contentDescription = null,
				tint = if (group.blockedHits > 0L) ShieldRed else MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier.size(18.dp),
			)
		}
		Spacer(Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = group.host,
				fontSize = 14.sp,
				fontWeight = FontWeight.Medium,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			Spacer(Modifier.height(2.dp))
			val meta = buildString(96) {
				append("${group.routeCount} ${stringResource(R.string.act_paths_unit)}")
				append(" · ${group.totalHits}x")
				if (group.blockedHits > 0L)
					append(" · ${group.blockedHits} ${stringResource(R.string.blocked_label)}")
				append(" · ").append(formatRelativeTime(group.lastSeen, nowMs, ctx))
				if (appLabel.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, appLabel))
			}
			Text(
				text = meta,
				style = TabularSans,
				fontSize = 11.5.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		Icon(Icons.Default.ChevronRight, contentDescription = null, tint = LocalMutedTextColor.current, modifier = Modifier.size(18.dp))
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AggregatedTrafficRow(
	item: AggregatedLog,
	displayTarget: String,
	nowMs: Long,
	isOverrideBlocked: Boolean?,
	overrideRule: String,
	appLabel: String,
	onClick: () -> Unit,
	onLongCopy: () -> Unit,
) {
	val ctx = LocalContext.current
	val isVisuallyBlocked = isOverrideBlocked ?: item.isBlocked
	val isVisuallyModified = !isVisuallyBlocked && item.isModified
	val typeBadge = formatResponseTypeBadge(item.contentType, item.fileExt)

	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.combinedClickable(
				onClick = onClick,
				onLongClick = onLongCopy,
			)
			.padding(horizontal = 16.dp, vertical = 10.dp),
	) {
		Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
			Icon(
				imageVector = when {
					isVisuallyBlocked -> Icons.Default.Block
					isVisuallyModified -> Icons.Default.Code
					else -> Icons.Default.Shield
				},
				contentDescription = null,
				tint = when {
					isVisuallyBlocked -> ShieldRed
					isVisuallyModified -> ShieldAmber
					else -> ShieldGreen
				},
				modifier = Modifier.size(18.dp),
			)
		}
		Spacer(Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = displayTarget,
				fontSize = 13.5.sp,
				fontWeight = FontWeight.Medium,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			Spacer(Modifier.height(2.dp))
			val meta = buildString(96) {
				append(formatRelativeTime(item.lastSeen, nowMs, ctx))
				append(" · ")
				append(
					when {
						item.isBlocked -> "${stringResource(R.string.blocked_label)} "
						item.isModified -> "${stringResource(R.string.badge_modified)} "
						else -> "${stringResource(R.string.kpi_allowed)} "
					}
				)
				append(item.hitCount).append('x')
				if (typeBadge.isNotEmpty())
					append(" · ").append(typeBadge)
				if (appLabel.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, appLabel))
				val ruleInfo = overrideRule.ifEmpty { item.lastRule }
				if (ruleInfo.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, ruleInfo))
			}
			Text(
				text = meta,
				style = TabularSans,
				fontSize = 11.5.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		if (isOverrideBlocked != null) {
			val badgeCol = if (isOverrideBlocked) ShieldRed else ShieldGreen
			Spacer(Modifier.width(8.dp))
			Box(
				modifier = Modifier
					.clip(RoundedCornerShape(4.dp))
					.background(badgeCol.copy(alpha = 0.12f))
					.border(1.dp, badgeCol.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
					.padding(horizontal = 6.dp, vertical = 2.dp),
			) {
				Text(
					text = if (isOverrideBlocked) stringResource(R.string.badge_blocked) else stringResource(R.string.badge_allowed),
					style = MonoTabular,
					fontSize = 9.5.sp,
					color = badgeCol,
					fontWeight = FontWeight.Medium,
				)
			}
		}
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RawTrafficRow(
	item: RawLog,
	displayTarget: String,
	isOverrideBlocked: Boolean?,
	overrideRule: String,
	appLabel: String,
	onClick: () -> Unit,
	onLongCopy: () -> Unit,
) {
	val ctx = LocalContext.current
	val isVisuallyBlocked = isOverrideBlocked ?: item.isBlocked
	val isVisuallyModified = !isVisuallyBlocked && item.isModified
	val typeBadge = formatResponseTypeBadge(item.contentType, item.fileExt)

	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.combinedClickable(
				onClick = onClick,
				onLongClick = onLongCopy,
			)
			.padding(horizontal = 16.dp, vertical = 10.dp),
	) {
		Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
			Icon(
				imageVector = when {
					isVisuallyBlocked -> Icons.Default.Block
					isVisuallyModified -> Icons.Default.Code
					else -> Icons.Default.Shield
				},
				contentDescription = null,
				tint = when {
					isVisuallyBlocked -> ShieldRed
					isVisuallyModified -> ShieldAmber
					else -> ShieldGreen
				},
				modifier = Modifier.size(18.dp),
			)
		}
		Spacer(Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = displayTarget,
				fontSize = 13.5.sp,
				fontWeight = FontWeight.Medium,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			Spacer(Modifier.height(2.dp))
			val meta = buildString(96) {
				append(formatShortClockFast(item.ts))
				append(" · ").append(item.proto)
				if (typeBadge.isNotEmpty())
					append(" · ").append(typeBadge)
				if (appLabel.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, appLabel))
				val ruleInfo = overrideRule.ifEmpty { item.matchedRule }
				if (ruleInfo.isNotEmpty())
					append(" · ").append(TranslationManager.localizeRuleSource(ctx, ruleInfo))
			}
			Text(
				text = meta,
				style = TabularSans,
				fontSize = 11.5.sp,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		if (isOverrideBlocked != null) {
			val badgeCol = if (isOverrideBlocked) ShieldRed else ShieldGreen
			Spacer(Modifier.width(8.dp))
			Box(
				modifier = Modifier
					.clip(RoundedCornerShape(4.dp))
					.background(badgeCol.copy(alpha = 0.12f))
					.border(1.dp, badgeCol.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
					.padding(horizontal = 6.dp, vertical = 2.dp),
			) {
				Text(
					text = if (isOverrideBlocked) stringResource(R.string.badge_blocked) else stringResource(R.string.badge_allowed),
					style = MonoTabular,
					fontSize = 9.5.sp,
					color = badgeCol,
					fontWeight = FontWeight.Medium,
				)
			}
		}
	}
}

@Composable
private fun ActivityAppFilterDialog(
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
private fun ResponseTypeFilterDialog(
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
private fun ActivityDetailSheet(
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

fun formatRelativeTime(
	tsMillis: Long,
	nowMs: Long = System.currentTimeMillis(),
	ctx: Context? = null,
): String {
	val diffSec = ((nowMs - tsMillis) / 1000L).coerceAtLeast(0L)
	return when {
		diffSec < 5L -> ctx?.getString(R.string.time_just_now) ?: "just now"
		diffSec < 60L -> ctx?.getString(R.string.time_sec_ago, diffSec) ?: "${diffSec}s ago"
		diffSec < 3600L -> ctx?.getString(R.string.time_min_ago, diffSec / 60L) ?: "${diffSec / 60L}m ago"
		diffSec < 86_400L -> ctx?.getString(R.string.time_hr_ago, diffSec / 3600L) ?: "${diffSec / 3600L}h ago"
		else -> ctx?.getString(R.string.time_day_ago, diffSec / 86_400L) ?: "${diffSec / 86_400L}d ago"
	}
}

private fun formatShortClockFast(tsMillis: Long): String {
	val tzOffset = TimeZone.getDefault().getOffset(tsMillis)
	val localSec = ((tsMillis + tzOffset) / 1000L).mod(86_400L)
	val hh = (localSec / 3600L).toInt()
	val mm = ((localSec % 3600L) / 60L).toInt()
	val ss = (localSec % 60L).toInt()
	val c = CharArray(8)
	c[0] = ('0'.code + hh / 10).toChar()
	c[1] = ('0'.code + hh % 10).toChar()
	c[2] = ':'
	c[3] = ('0'.code + mm / 10).toChar()
	c[4] = ('0'.code + mm % 10).toChar()
	c[5] = ':'
	c[6] = ('0'.code + ss / 10).toChar()
	c[7] = ('0'.code + ss % 10).toChar()

	return String(c)
}

private fun formatFullDate(tsMillis: Long, neverLabel: String = "Never"): String {
	if (tsMillis <= 0L)
		return neverLabel

	return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(tsMillis))
}
