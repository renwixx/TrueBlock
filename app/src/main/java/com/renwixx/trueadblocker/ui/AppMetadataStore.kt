package com.renwixx.trueadblocker.ui

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

data class InstalledAppItem(
	val packageName: String,
	val label: String,
	val isSystem: Boolean,
)

class AppMetadataStore(
	private val _app: Application,
	private val _scope: CoroutineScope,
) {
	private val _labelSp = _app.getSharedPreferences("trueblock_pkg_labels", Context.MODE_PRIVATE)
	private val _iconCache = LruCache<String, ImageBitmap>(400)
	private val _iconCacheDir = File(_app.cacheDir, "app_icons")
	private val _fastLabels = ConcurrentHashMap<String, String>(128)
	private val _pendingLookups: MutableSet<String> = Collections.synchronizedSet(HashSet())

	private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
	val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

	private val _installedPkgSet = MutableStateFlow<Set<String>>(emptySet())
	val installedPkgSet: StateFlow<Set<String>> = _installedPkgSet.asStateFlow()

	private val _isAppsLoading = MutableStateFlow(false)
	val isAppsLoading: StateFlow<Boolean> = _isAppsLoading.asStateFlow()

	private val _labelRevision = MutableStateFlow(0)
	val labelRevision: StateFlow<Int> = _labelRevision.asStateFlow()

	fun warmLabelCacheAsync() {
		_scope.launch(Dispatchers.IO) {
			_iconCacheDir.mkdirs()
			var loadedAny = false
			for ((k, v) in _labelSp.all) {
				if (v is String && _fastLabels.putIfAbsent(k, v) == null)
					loadedAny = true
			}
			if (loadedAny)
				_labelRevision.value = _labelRevision.value + 1
		}
	}

	fun appLabelFast(pkg: String): String {
		if (pkg.isEmpty() || pkg == "System DNS")
			return pkg
		_fastLabels[pkg]?.let { return it }

		if (_pendingLookups.add(pkg)) {
			_scope.launch(Dispatchers.IO) {
				val pm = _app.packageManager
				val label = runCatching {
					val ai = pm.getApplicationInfo(pkg, 0)
					pm.getApplicationLabel(ai).toString()
				}.getOrDefault(pkg)
				val formatted = if (label == pkg) pkg else "$label ($pkg)"
				_fastLabels[pkg] = formatted
				_labelSp.edit().putString(pkg, formatted).apply()
				_pendingLookups.remove(pkg)
				_labelRevision.value = _labelRevision.value + 1
			}
		}

		return pkg
	}

	fun appNameOnlyFast(pkg: String): String {
		if (pkg.isEmpty() || pkg == "System DNS")
			return pkg
		val full = appLabelFast(pkg)
		val suffix = " ($pkg)"
		return if (full.endsWith(suffix) && full.length > suffix.length) {
			full.substring(0, full.length - suffix.length)
		} else {
			full
		}
	}

	fun loadInstalledAppsIfNeeded() {
		if (_installedApps.value.isNotEmpty() || _isAppsLoading.value)
			return

		_isAppsLoading.value = true
		_scope.launch(Dispatchers.IO) {
			val pm = _app.packageManager
			val pkgs = pm.getInstalledApplications(PackageManager.GET_META_DATA)
			val ownPkg = _app.packageName
			val list = ArrayList<InstalledAppItem>(pkgs.size)
			val pkgSet = HashSet<String>(pkgs.size)
			val spEditor = _labelSp.edit()

			for (ai in pkgs) {
				if (ai.packageName == ownPkg)
					continue
				pkgSet.add(ai.packageName)
				val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(ai.packageName)
				val formatted = if (label == ai.packageName) label else "$label (${ai.packageName})"
				_fastLabels[ai.packageName] = formatted
				spEditor.putString(ai.packageName, formatted)
				val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
					(ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
				list.add(
					InstalledAppItem(
						packageName = ai.packageName,
						label = label,
						isSystem = isSys,
					)
				)
			}
			spEditor.apply()

			list.sortBy { it.label.lowercase() }
			_installedPkgSet.value = pkgSet
			_installedApps.value = list
			_labelRevision.value = _labelRevision.value + 1
			_isAppsLoading.value = false

			for (item in list) {
				if (!item.isSystem && _iconCache.get(item.packageName) == null)
					loadAndCacheIconSync(item.packageName)
			}
		}
	}

	fun getCachedAppIcon(packageName: String): ImageBitmap? = _iconCache.get(packageName)

	suspend fun getAppIcon(packageName: String): ImageBitmap? {
		_iconCache.get(packageName)?.let { return it }

		return withContext(Dispatchers.IO) {
			loadAndCacheIconSync(packageName)
		}
	}

	private fun loadAndCacheIconSync(packageName: String): ImageBitmap? {
		_iconCache.get(packageName)?.let { return it }
		if (packageName.isEmpty() || packageName == "System DNS")
			return null

		val safeName = packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
		val diskFile = File(_iconCacheDir, "$safeName.png")
		if (diskFile.exists()) {
			val decoded = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap() }.getOrNull()
			if (decoded != null) {
				_iconCache.put(packageName, decoded)
				return decoded
			}
		}

		return runCatching {
			val d = _app.packageManager.getApplicationIcon(packageName)
			val w = d.intrinsicWidth.coerceIn(48, 96)
			val h = d.intrinsicHeight.coerceIn(48, 96)
			val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
			val canvas = Canvas(bmp)
			d.setBounds(0, 0, w, h)
			d.draw(canvas)
			runCatching {
				_iconCacheDir.mkdirs()
				FileOutputStream(diskFile).use { fos ->
					bmp.compress(Bitmap.CompressFormat.PNG, 90, fos)
				}
			}
			bmp.asImageBitmap().also { _iconCache.put(packageName, it) }
		}.getOrNull()
	}
}
