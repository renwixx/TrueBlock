package com.renwixx.trueadblocker

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.renwixx.trueadblocker.data.AppDatabase
import com.renwixx.trueadblocker.data.AppPrefs
import com.renwixx.trueadblocker.data.TrafficPipeline
import com.renwixx.trueadblocker.engine.RuleEngine
import com.renwixx.trueadblocker.net.AdBlockVpnService
import com.renwixx.trueadblocker.net.AppUpdater
import com.renwixx.trueadblocker.net.CertAuthority
import com.renwixx.trueadblocker.net.UpdateUiState
import com.renwixx.trueadblocker.ui.i18n.TranslationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

interface AppContainer {
	val db: AppDatabase
	val prefs: AppPrefs
	val traffic: TrafficPipeline
	val engine: RuleEngine
	val ca: CertAuthority
}

fun Context.appContainer(): AppContainer = applicationContext as AppContainer

class BlockerApp : Application(), AppContainer {
	override lateinit var db: AppDatabase
		private set
	override lateinit var prefs: AppPrefs
		private set
	override lateinit var traffic: TrafficPipeline
		private set
	override lateinit var engine: RuleEngine
		private set
	override lateinit var ca: CertAuthority
		private set

	private val _appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

	override fun onCreate() {
		super.onCreate()

		db = AppDatabase.get(this)
		prefs = AppPrefs(this)
		TranslationManager.syncSystemLocaleOnStartupOrResume(
			ctx = this,
			currentPrefCode = prefs.state.value.languageCode,
			isStartup = true,
			onAdoptExternalCode = { code -> prefs.update { it.copy(languageCode = code) } },
		)
		traffic = TrafficPipeline(db.trafficDao(), db.trackerParamDao(), prefs)
		engine = RuleEngine(this, db)
		ca = CertAuthority(this, isAutoLoad = false)
		if (!AdBlockVpnService.runtime.value.isRunning)
			AdBlockVpnService.showStoppedNotification(this)

		_appScope.launch {
			ca.loadExistingIfPresent()
			engine.reloadCustomRulesOnly()
			engine.ensureCatalogSeeded()
			engine.reloadBlocklists()
			if (hasValidatedInternet()) {
				val isDone = engine.syncAllEnabled(isForce = false)
				if (isDone && prefs.state.value.lastAutoSyncMs == 0L && engine.areAllEnabledCached())
					prefs.update { it.copy(lastAutoSyncMs = System.currentTimeMillis()) }
			}
		}

		_appScope.launch {
			delay(5_000L)
			maybeCheckAppUpdate()
			while (isActive) {
				delay(60_000L)
				val cfg = prefs.state.value
				if (!hasValidatedInternet())
					continue

				maybeCheckAppUpdate()

				if (engine.stats.value.isSyncing)
					continue
				if (!engine.areAllEnabledCached()) {
					val isSeeded = engine.syncAllEnabled(isForce = false)
					if (isSeeded && engine.areAllEnabledCached() && cfg.lastAutoSyncMs == 0L)
						prefs.update { it.copy(lastAutoSyncMs = System.currentTimeMillis()) }
					continue
				}
				if (!cfg.isAutoUpdateLists)
					continue
				val intervalMs = cfg.autoUpdateIntervalHours.coerceAtLeast(1) * 3_600_000L
				val now = System.currentTimeMillis()
				if (now - cfg.lastAutoSyncMs >= intervalMs) {
					val isCompleted = engine.syncAllEnabled(isForce = true)
					if (isCompleted)
						prefs.update { it.copy(lastAutoSyncMs = System.currentTimeMillis()) }
				}
			}
		}
	}

	private fun maybeCheckAppUpdate() {
		val cfg = prefs.state.value
		if (!cfg.isAutoCheckUpdates || !hasValidatedInternet())
			return
		val now = System.currentTimeMillis()
		if (now - cfg.lastUpdateCheckMs < AppUpdater.AUTO_CHECK_INTERVAL_MS)
			return
		val cur = AppUpdater.state.value
		if (cur is UpdateUiState.Checking || cur is UpdateUiState.Downloading)
			return

		AppUpdater.checkForUpdate().onSuccess { info ->
			prefs.update { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
			if (info != null) {
				val existing = AppUpdater.state.value
				val isSameReady = existing is UpdateUiState.ReadyToInstall &&
					existing.info.identityKey() == info.identityKey() &&
					existing.file.exists()
				if (!isSameReady)
					AppUpdater.updateState(UpdateUiState.Available(info))

				val latestCfg = prefs.state.value
				if (AppUpdater.shouldNotifyUpdate(info, latestCfg.lastNotifiedUpdateKey)) {
					val locCtx = TranslationManager.localizedContext(this, latestCfg.languageCode)
					if (AppUpdater.showUpdateNotification(locCtx, info))
						prefs.update { it.copy(lastNotifiedUpdateKey = info.identityKey()) }
				}
			} else if (AppUpdater.state.value !is UpdateUiState.ReadyToInstall) {
				AppUpdater.updateState(UpdateUiState.UpToDate)
			}
		}
	}

	private fun hasValidatedInternet(): Boolean {
		val cm = getSystemService(ConnectivityManager::class.java) ?: return true
		val active = cm.activeNetwork ?: return false
		val caps = cm.getNetworkCapabilities(active) ?: return false

		return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
			caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
	}
}
