package com.renwixx.trueadblocker.net

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.renwixx.trueadblocker.BuildConfig
import com.renwixx.trueadblocker.MainActivity
import com.renwixx.trueadblocker.R
import com.renwixx.trueadblocker.ui.i18n.AppStrings
import com.renwixx.trueadblocker.ui.i18n.ENGLISH_STRINGS
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
	val versionCode: Int,
	val versionName: String,
	val commit: String,
	val notes: String,
	val apkUrl: String,
	val sha256: String,
	val isAlert: Boolean = false,
) {
	fun identityKey(): String {
		val suffix = commit.ifBlank { versionName }.lowercase()
		return "$versionCode:$suffix"
	}
}

sealed interface UpdateUiState {
	data object Idle : UpdateUiState
	data object Checking : UpdateUiState
	data object UpToDate : UpdateUiState
	data class Available(val info: UpdateInfo) : UpdateUiState
	data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateUiState
	data class ReadyToInstall(val info: UpdateInfo, val file: File) : UpdateUiState
	data class Error(val message: String) : UpdateUiState
}

object AppUpdater {
	private const val REPO_BASE = "https://github.com/renwixx/TrueBlock/releases"
	private const val ROLLING_MANIFEST_URL = "$REPO_BASE/download/latest-build/update.json"
	private const val STABLE_MANIFEST_URL = "$REPO_BASE/latest/download/update.json"

	const val UPDATE_CHANNEL_ID = "trueblock_updates"
	const val UPDATE_NOTIF_ID = 4202
	const val AUTO_CHECK_INTERVAL_MS = 3_600_000L

	private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
	val state: StateFlow<UpdateUiState> = _state.asStateFlow()

	private val _http = OkHttpClient.Builder()
		.connectTimeout(12, TimeUnit.SECONDS)
		.readTimeout(60, TimeUnit.SECONDS)
		.followRedirects(true)
		.build()

	fun updateState(next: UpdateUiState) {
		_state.value = next
	}

	fun checkForUpdate(): Result<UpdateInfo?> {
		return runCatching {
			val rolling = runCatching { fetchManifest(ROLLING_MANIFEST_URL) }.getOrNull()
			val stable = runCatching { fetchManifest(STABLE_MANIFEST_URL) }.getOrNull()
			if (rolling == null && stable == null)
				return@runCatching null

			pickBestUpdate(
				rolling = rolling,
				stable = stable,
				localVersionCode = BuildConfig.VERSION_CODE,
				localCommit = BuildConfig.BUILD_COMMIT,
			)
		}
	}

	internal fun pickBestUpdate(
		rolling: UpdateInfo?,
		stable: UpdateInfo?,
		localVersionCode: Int,
		localCommit: String,
	): UpdateInfo? {
		val candidates = listOfNotNull(rolling, stable).filter { info ->
			isRemoteNewer(
				remoteVersionCode = info.versionCode,
				remoteCommit = info.commit,
				localVersionCode = localVersionCode,
				localCommit = localCommit,
			)
		}
		if (candidates.isEmpty())
			return null

		return candidates.maxWith(
			compareBy<UpdateInfo> { it.versionCode }
				.thenBy { if (it.isAlert) 1 else 0 }
		)
	}

	internal fun shouldNotifyUpdate(info: UpdateInfo, lastNotifiedKey: String): Boolean {
		return info.isAlert && info.identityKey() != lastNotifiedKey
	}

	internal fun isRemoteNewer(
		remoteVersionCode: Int,
		remoteCommit: String,
		localVersionCode: Int,
		localCommit: String,
	): Boolean {
		if (remoteVersionCode > localVersionCode)
			return true
		if (remoteVersionCode == localVersionCode && remoteCommit.isNotEmpty() && localCommit.isNotEmpty() && localCommit != "local")
			return !remoteCommit.equals(localCommit, ignoreCase = true)

		return false
	}

	internal fun parseManifest(body: String): UpdateInfo? {
		val trimmed = body.trim()
		if (trimmed.isEmpty())
			return null
		val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
		val apkUrl = obj.optString("apkUrl", "").trim()
		if (!apkUrl.startsWith("https://"))
			return null

		return UpdateInfo(
			versionCode = obj.optInt("versionCode", 0),
			versionName = obj.optString("versionName", ""),
			commit = obj.optString("commit", ""),
			notes = obj.optString("notes", ""),
			apkUrl = apkUrl,
			sha256 = obj.optString("sha256", "").trim().lowercase(),
			isAlert = obj.optBoolean("alert", false),
		)
	}

	private fun fetchManifest(url: String): UpdateInfo? {
		val req = Request.Builder()
			.url(url)
			.header("User-Agent", "TrueBlock-Updater/${BuildConfig.VERSION_NAME}")
			.header("Cache-Control", "no-cache")
			.build()

		return _http.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful)
				return null
			val body = resp.body?.string() ?: return null
			parseManifest(body)
		}
	}

	fun showUpdateNotification(
		ctx: Context,
		info: UpdateInfo,
		strings: AppStrings = ENGLISH_STRINGS,
	): Boolean {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
			ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
		) {
			return false
		}
		val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
		val channel = NotificationChannel(
			UPDATE_CHANNEL_ID,
			strings.sys.notifUpdateChannelName,
			NotificationManager.IMPORTANCE_DEFAULT,
		).apply {
			description = strings.sys.notifUpdateChannelDesc
			setShowBadge(true)
		}
		nm.createNotificationChannel(channel)

		val openIntent = PendingIntent.getActivity(
			ctx,
			UPDATE_NOTIF_ID,
			Intent(ctx, MainActivity::class.java).apply {
				flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
				putExtra(MainActivity.EXTRA_OPEN_TAB, 4)
			},
			PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
		)

		val title = "${strings.sys.notifUpdateTitle}: v${info.versionName.removePrefix("v")}"
		val body = if (info.notes.isNotBlank()) {
			"${strings.sys.notifUpdateBody} • ${info.notes}"
		} else {
			strings.sys.notifUpdateBody
		}

		val notif = NotificationCompat.Builder(ctx, UPDATE_CHANNEL_ID)
			.setSmallIcon(R.drawable.ic_shield_tile)
			.setContentTitle(title)
			.setContentText(body)
			.setStyle(NotificationCompat.BigTextStyle().bigText(body))
			.setAutoCancel(true)
			.setPriority(NotificationCompat.PRIORITY_DEFAULT)
			.setContentIntent(openIntent)
			.build()

		return runCatching {
			nm.notify(UPDATE_NOTIF_ID, notif)
			true
		}.getOrDefault(false)
	}

	fun downloadAndVerifyApk(
		ctx: Context,
		info: UpdateInfo,
		onProgress: (Float) -> Unit,
	): Result<File> {
		return runCatching {
			if (!info.apkUrl.startsWith("https://"))
				throw IllegalArgumentException("Only HTTPS update URLs are allowed")

			val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
			val partFile = File(dir, "TrueBlock-update.apk.part")
			val targetFile = File(dir, "TrueBlock-update.apk")

			val req = Request.Builder()
				.url(info.apkUrl)
				.header("User-Agent", "TrueBlock-Updater/${BuildConfig.VERSION_NAME}")
				.build()

			_http.newCall(req).execute().use { resp ->
				if (!resp.isSuccessful)
					throw IllegalStateException("HTTP ${resp.code}")
				val body = resp.body ?: throw IllegalStateException("Empty APK response")
				val total = body.contentLength()
				val md = MessageDigest.getInstance("SHA-256")
				val buf = ByteArray(16 * 1024)
				var readTotal = 0L

				FileOutputStream(partFile).use { fos ->
					body.byteStream().use { inp ->
						while (true) {
							val n = inp.read(buf)
							if (n <= 0)
								break
							fos.write(buf, 0, n)
							md.update(buf, 0, n)
							readTotal += n
							if (total > 0L)
								onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
						}
					}
				}

				if (info.sha256.isNotEmpty()) {
					val actualHex = md.digest().joinToString("") { "%02x".format(it) }
					if (!actualHex.equals(info.sha256, ignoreCase = true)) {
						partFile.delete()
						throw SecurityException("APK SHA-256 checksum mismatch")
					}
				}
			}

			if (targetFile.exists())
				targetFile.delete()
			if (!partFile.renameTo(targetFile))
				throw IllegalStateException("Failed to finalize downloaded APK")

			targetFile
		}
	}

	fun canInstallPackages(ctx: Context): Boolean {
		return ctx.packageManager.canRequestPackageInstalls()
	}

	fun openUnknownSourcesSettings(ctx: Context) {
		val intent = Intent(
			Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
			Uri.parse("package:${ctx.packageName}"),
		).apply {
			flags = Intent.FLAG_ACTIVITY_NEW_TASK
		}
		ctx.startActivity(intent)
	}

	fun launchApkInstaller(ctx: Context, apkFile: File) {
		val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apkFile)
		val intent = Intent(Intent.ACTION_VIEW).apply {
			setDataAndType(uri, "application/vnd.android.package-archive")
			flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
		}
		ctx.startActivity(intent)
	}
}
