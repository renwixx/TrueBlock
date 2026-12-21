package com.renwixx.trueadblocker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.renwixx.trueadblocker.data.BackupSections
import com.renwixx.trueadblocker.data.THEME_LIGHT
import com.renwixx.trueadblocker.net.AdBlockVpnService
import com.renwixx.trueadblocker.net.UpdateUiState
import com.renwixx.trueadblocker.ui.ActivityScreen
import com.renwixx.trueadblocker.ui.AdvancedScreen
import com.renwixx.trueadblocker.ui.AdvancedSubScreen
import com.renwixx.trueadblocker.ui.AnalyticsScreen
import com.renwixx.trueadblocker.ui.BackupSectionsDialog
import com.renwixx.trueadblocker.ui.HomeScreen
import com.renwixx.trueadblocker.ui.MainViewModel
import com.renwixx.trueadblocker.ui.SettingsScreen
import com.renwixx.trueadblocker.ui.i18n.LocalizedActivityContext
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import com.renwixx.trueadblocker.ui.theme.AppEaseOut
import com.renwixx.trueadblocker.ui.theme.TrueAdBlockerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private data class NavDestination(
	val tab: Int,
	val advancedSub: AdvancedSubScreen = AdvancedSubScreen.HUB,
)

class MainActivity : ComponentActivity() {
	private val _pendingOpenTab = mutableStateOf<Int?>(null)
	private val _pendingStartVpn = mutableStateOf(false)

	override fun onResume() {
		super.onResume()
		val prefs = BlockerApp.instance.prefs
		TranslationManager.syncSystemLocaleOnStartupOrResume(
			ctx = this,
			currentPrefCode = prefs.state.value.languageCode,
			isStartup = false,
			onAdoptExternalCode = { code -> prefs.update { it.copy(languageCode = code) } },
		)
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
		val requested = intent.getIntExtra(EXTRA_OPEN_TAB, -1)
		if (requested in 0..4)
			_pendingOpenTab.value = requested
		if (intent.getBooleanExtra(EXTRA_START_VPN, false))
			_pendingStartVpn.value = true
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		enableEdgeToEdge(
			statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
			navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
		)
		super.onCreate(savedInstanceState)

		val initialTab = intent?.getIntExtra(EXTRA_OPEN_TAB, -1) ?: -1
		if (initialTab in 0..4)
			_pendingOpenTab.value = initialTab
		if (intent?.getBooleanExtra(EXTRA_START_VPN, false) == true)
			_pendingStartVpn.value = true

		setContent {
			val vm: MainViewModel = viewModel()
			val cfg by vm.config.collectAsState()
			val vpn by vm.vpnState.collectAsState()
			val updateState by vm.updateState.collectAsState()
			val stagedImport by vm.stagedImport.collectAsState()
			val scope = rememberCoroutineScope()

			var selectedTab by rememberSaveable { mutableIntStateOf(if (initialTab in 0..4) initialTab else 0) }
			var advancedSub by rememberSaveable { mutableStateOf(AdvancedSubScreen.HUB) }
			val navHistory = remember { mutableStateListOf<NavDestination>() }
			var isBackTransition by remember { mutableStateOf(false) }
			var isPendingVpnStart by remember { mutableStateOf(false) }
			var isExportDialogOpen by remember { mutableStateOf(false) }
			var pendingExportSections by remember { mutableStateOf(BackupSections()) }

			fun navigateTo(
				targetTab: Int,
				targetSub: AdvancedSubScreen = if (targetTab == 3) AdvancedSubScreen.HUB else advancedSub,
			) {
				if (targetTab == selectedTab && (targetTab != 3 || targetSub == advancedSub))
					return
				navHistory.add(NavDestination(selectedTab, advancedSub))
				if (navHistory.size > 20)
					navHistory.removeAt(0)
				isBackTransition = false
				selectedTab = targetTab
				if (targetTab == 3)
					advancedSub = targetSub
			}

			fun navigateBack() {
				if (navHistory.isNotEmpty()) {
					val prev = navHistory.removeAt(navHistory.lastIndex)
					isBackTransition = true
					selectedTab = prev.tab
					advancedSub = prev.advancedSub
				} else if (selectedTab == 3 && advancedSub != AdvancedSubScreen.HUB) {
					isBackTransition = true
					advancedSub = AdvancedSubScreen.HUB
				}
			}

			BackHandler(enabled = navHistory.isNotEmpty() || (selectedTab == 3 && advancedSub != AdvancedSubScreen.HUB)) {
				navigateBack()
			}

			val pendingTab = _pendingOpenTab.value
			LaunchedEffect(pendingTab) {
				if (pendingTab != null && pendingTab in 0..4) {
					navigateTo(pendingTab)
					_pendingOpenTab.value = null
				}
			}

			LaunchedEffect(vm) {
				vm.toastEvents.collect { msg ->
					if (msg.isNotEmpty())
						Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
				}
			}

			val vpnPrepareLauncher = rememberLauncherForActivityResult(
				ActivityResultContracts.StartActivityForResult()
			) { res ->
				if (res.resultCode == RESULT_OK)
					AdBlockVpnService.start(this@MainActivity)
				else
					vm.postMessage(vm.str(R.string.msg_vpn_denied))
			}

			fun launchVpnConsentOrStart() {
				val prepIntent = VpnService.prepare(this@MainActivity)
				if (prepIntent != null)
					vpnPrepareLauncher.launch(prepIntent)
				else
					AdBlockVpnService.start(this@MainActivity)
			}

			val pendingStart = _pendingStartVpn.value
			LaunchedEffect(pendingStart) {
				if (pendingStart) {
					_pendingStartVpn.value = false
					launchVpnConsentOrStart()
				}
			}

			val notifLauncher = rememberLauncherForActivityResult(
				ActivityResultContracts.RequestPermission()
			) { _ ->
				if (isPendingVpnStart) {
					isPendingVpnStart = false
					launchVpnConsentOrStart()
				}
			}

			val saveCaLauncher = rememberLauncherForActivityResult(
				ActivityResultContracts.CreateDocument("application/x-x509-ca-cert")
			) { uri ->
				if (uri != null) {
					scope.launch(Dispatchers.IO) {
						val locCtx = vm.localizedContext()
						runCatching {
							val bytes = vm.ca.getPemBytes() ?: throw IllegalStateException(locCtx.getString(R.string.msg_ca_not_gen))
							val out = contentResolver.openOutputStream(uri) ?: throw IllegalStateException(locCtx.getString(R.string.msg_file_open_failed))
							out.use { it.write(bytes) }
							vm.postMessage(locCtx.getString(R.string.msg_ca_saved))
						}.onFailure { e ->
							vm.postMessage("${locCtx.getString(R.string.msg_save_failed)}: ${e.message}")
						}
					}
				}
			}

			val exportJsonLauncher = rememberLauncherForActivityResult(
				ActivityResultContracts.CreateDocument("application/json")
			) { uri ->
				if (uri != null) {
					val chosen = pendingExportSections
					scope.launch(Dispatchers.IO) {
						val locCtx = vm.localizedContext()
						runCatching {
							val json = vm.buildBackupJson(chosen)
							val out = contentResolver.openOutputStream(uri) ?: throw IllegalStateException(locCtx.getString(R.string.msg_file_open_failed))
							out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
							vm.postMessage(locCtx.getString(R.string.msg_backup_exported))
						}.onFailure { e ->
							vm.postMessage("${locCtx.getString(R.string.msg_export_failed)}: ${e.message}")
						}
					}
				}
			}

			val importBackupLauncher = rememberLauncherForActivityResult(
				ActivityResultContracts.OpenDocument()
			) { uri ->
				if (uri != null) {
					scope.launch(Dispatchers.IO) {
						val locCtx = vm.localizedContext()
						runCatching {
							val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
							if (!text.isNullOrBlank())
								vm.stageBackupImport(text)
							else
								vm.postMessage(locCtx.getString(R.string.msg_file_empty))
						}.onFailure { e ->
							vm.postMessage("${locCtx.getString(R.string.msg_import_error)}: ${e.message}")
						}
					}
				}
			}

			val importTxtListLauncher = rememberLauncherForActivityResult(
				ActivityResultContracts.OpenDocument()
			) { uri ->
				if (uri != null) {
					val displayName = resolveDocumentDisplayName(uri)
					vm.importLocalBlocklistStream(displayName) {
						contentResolver.openInputStream(uri)
					}
				}
			}

			fun handleToggleVpn() {
				if (vpn.isRunning) {
					AdBlockVpnService.stop(this@MainActivity)
					return
				}

				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
					ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
				) {
					isPendingVpnStart = true
					notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
					return
				}

				launchVpnConsentOrStart()
			}

			val baseConfig = LocalConfiguration.current
			val localizedResources = remember(cfg.languageCode, baseConfig) {
				TranslationManager.localizedContext(this@MainActivity, cfg.languageCode).resources
			}
			val localizedCtx = remember(this@MainActivity, localizedResources) {
				LocalizedActivityContext(this@MainActivity, localizedResources)
			}
			val layoutDir = remember(cfg.languageCode, baseConfig) {
				TranslationManager.layoutDirectionForCode(
					cfg.languageCode,
					TranslationManager.currentSystemLocale(this@MainActivity),
				)
			}
			CompositionLocalProvider(
				LocalContext provides localizedCtx,
				LocalConfiguration provides localizedResources.configuration,
				LocalLayoutDirection provides layoutDir,
			) {
			TrueAdBlockerTheme(
				accentArgb = cfg.accentArgb,
				themeMode = cfg.themeMode,
			) {
				val isLightTheme = cfg.themeMode == THEME_LIGHT
				val navBarBg = if (isLightTheme) MaterialTheme.colorScheme.surface else Color(0xFF07090D)
				val view = LocalView.current
				if (!view.isInEditMode) {
					SideEffect {
						val insetsCtrl = WindowCompat.getInsetsController(window, view)
						insetsCtrl.isAppearanceLightStatusBars = isLightTheme
						insetsCtrl.isAppearanceLightNavigationBars = isLightTheme
						@Suppress("DEPRECATION")
						window.navigationBarColor = navBarBg.toArgb()
					}
				}

				val accent = MaterialTheme.colorScheme.primary

				Scaffold(
					containerColor = MaterialTheme.colorScheme.background,
					bottomBar = {
						Column {
							HorizontalDivider(color = MaterialTheme.colorScheme.outline)
							NavigationBar(
								containerColor = navBarBg,
							) {
								val unselectedNavCol = MaterialTheme.colorScheme.onSurfaceVariant
								val navColors = NavigationBarItemDefaults.colors(
									selectedIconColor = accent,
									selectedTextColor = accent,
									indicatorColor = accent.copy(alpha = 0.14f),
									unselectedIconColor = unselectedNavCol,
									unselectedTextColor = unselectedNavCol,
								)

								val navHomeLabel = stringResource(R.string.nav_home)
								val navActivityLabel = stringResource(R.string.nav_activity)
								val navAnalyticsLabel = stringResource(R.string.nav_analytics)
								val navAdvancedLabel = stringResource(R.string.nav_advanced)
								val navSettingsLabel = stringResource(R.string.nav_settings)

								NavigationBarItem(
									selected = selectedTab == 0,
									onClick = { navigateTo(0) },
									icon = { Icon(Icons.Default.Shield, contentDescription = navHomeLabel) },
									label = { Text(navHomeLabel, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
									colors = navColors,
								)
								NavigationBarItem(
									selected = selectedTab == 1,
									onClick = { navigateTo(1) },
									icon = { Icon(Icons.Default.BarChart, contentDescription = navActivityLabel) },
									label = { Text(navActivityLabel, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
									colors = navColors,
								)
								NavigationBarItem(
									selected = selectedTab == 2,
									onClick = { navigateTo(2) },
									icon = { Icon(Icons.Default.PieChart, contentDescription = navAnalyticsLabel) },
									label = { Text(navAnalyticsLabel, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
									colors = navColors,
								)
								NavigationBarItem(
									selected = selectedTab == 3,
									onClick = { navigateTo(3, AdvancedSubScreen.HUB) },
									icon = { Icon(Icons.Default.Tune, contentDescription = navAdvancedLabel) },
									label = { Text(navAdvancedLabel, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
									colors = navColors,
								)
								val hasUpdateBadge = updateState is UpdateUiState.Available || updateState is UpdateUiState.ReadyToInstall
								NavigationBarItem(
									selected = selectedTab == 4,
									onClick = { navigateTo(4) },
									icon = {
										if (hasUpdateBadge) {
											BadgedBox(badge = { Badge(containerColor = accent) }) {
												Icon(Icons.Default.Settings, contentDescription = navSettingsLabel)
											}
										} else {
											Icon(Icons.Default.Settings, contentDescription = navSettingsLabel)
										}
									},
									label = { Text(navSettingsLabel, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
									colors = navColors,
								)
							}
						}
					},
				) { innerPadding ->
					val currentDest = NavDestination(selectedTab, if (selectedTab == 3) advancedSub else AdvancedSubScreen.HUB)
					Box(
						modifier = Modifier
							.fillMaxSize()
							.padding(innerPadding),
					) {
						AnimatedContent(
							targetState = currentDest,
							transitionSpec = {
								val isSubSlide = targetState.tab == 3 && initialState.tab == 3 && targetState.advancedSub != initialState.advancedSub
								if (isSubSlide) {
									val dir = if (isBackTransition || targetState.advancedSub == AdvancedSubScreen.HUB) -1 else 1
									(slideInHorizontally(tween(220, easing = AppEaseOut)) { it / 8 * dir } + fadeIn(tween(180, easing = AppEaseOut)))
										.togetherWith(slideOutHorizontally(tween(180, easing = AppEaseOut)) { -it / 10 * dir } + fadeOut(tween(140, easing = AppEaseOut)))
								} else {
									fadeIn(tween(160, easing = AppEaseOut)).togetherWith(fadeOut(tween(120, easing = AppEaseOut)))
								}
							},
							label = "main_nav_transition",
						) { dest ->
							when (dest.tab) {
								0 -> HomeScreen(
									vm = vm,
									onToggleVpn = { handleToggleVpn() },
									onOpenHttpsSetup = { navigateTo(3, AdvancedSubScreen.HTTPS_SETUP) },
									onOpenActivity = { navigateTo(1) },
									onOpenSettings = { navigateTo(4) },
									onOpenEngineConfig = { navigateTo(3, AdvancedSubScreen.ENGINE_CONFIG) },
								)
								1 -> ActivityScreen(vm = vm)
								2 -> AnalyticsScreen(
									vm = vm,
									onOpenAppActivity = { pkg ->
										vm.updateActivityFilter {
											it.copy(
												appPkgFilter = pkg,
												query = "",
												selectedHttpsDomain = "",
											)
										}
										navigateTo(1)
									},
									onOpenDomainActivity = { domain ->
										vm.updateActivityFilter {
											it.copy(
												query = domain,
												selectedHttpsDomain = "",
											)
										}
										navigateTo(1)
									},
								)
								3 -> AdvancedScreen(
									vm = vm,
									currentSub = dest.advancedSub,
									onNavigateSub = { nextSub -> navigateTo(3, nextSub) },
									onBack = { navigateBack() },
									onSaveCaFile = {
										saveCaLauncher.launch("TrueBlock-Root-CA.crt")
									},
									onOpenSystemSecuritySettings = {
										val isOpened = runCatching {
											startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
											true
										}.getOrDefault(false)
										if (!isOpened)
											runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
									},
									onImportLocalFilterTxt = {
										importTxtListLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
									},
								)
								4 -> SettingsScreen(
									vm = vm,
									onExportBackup = { isExportDialogOpen = true },
									onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
									onOpenEngineConfig = { navigateTo(3, AdvancedSubScreen.ENGINE_CONFIG) },
								)
							}
						}
					}
				}

				if (isExportDialogOpen) {
					BackupSectionsDialog(
						isImportMode = false,
						inspection = null,
						onDismiss = { isExportDialogOpen = false },
						onConfirm = { sections ->
							isExportDialogOpen = false
							pendingExportSections = sections
							val isListsOnly = !sections.isGeneralConfig && !sections.isDnsAndNetworks && !sections.isAppsAndProxies
							val isConfigOnly = !sections.isCustomRules && !sections.isBlocklists
							val fileName = when {
								isListsOnly -> "trueblock-lists-rules.json"
								isConfigOnly -> "trueblock-config.json"
								else -> "trueblock-backup.json"
							}
							exportJsonLauncher.launch(fileName)
						},
					)
				}

				stagedImport?.let { (_, inspection) ->
					BackupSectionsDialog(
						isImportMode = true,
						inspection = inspection,
						onDismiss = { vm.dismissStagedImport() },
						onConfirm = { sections -> vm.confirmStagedImport(sections) },
					)
				}
			}
			}
		}
	}

	private fun resolveDocumentDisplayName(uri: Uri): String {
		runCatching {
			contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
				if (cursor.moveToFirst()) {
					val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
					if (idx >= 0) {
						val name = cursor.getString(idx)
						if (!name.isNullOrBlank())
							return name
					}
				}
			}
		}

		return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.ifBlank { "Local_Blocklist" }
			?: "Local_Blocklist"
	}

	companion object {
		const val EXTRA_OPEN_TAB = "extra_open_tab"
		const val EXTRA_START_VPN = "extra_start_vpn"
	}
}
