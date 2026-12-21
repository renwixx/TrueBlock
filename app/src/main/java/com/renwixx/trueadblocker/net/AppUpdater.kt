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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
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

	private val _http = SharedHttp.newBuilder()
		.connectTimeout(12, TimeUnit.SECONDS)
		.readTimeout(60, TimeUnit.SECONDS)
		.followRedirects(true)
		.build()

	fun updateState(next: UpdateUiState) {
		_state.value = next
	}

	fun checkForUpdate(): Result<UpdateInfo?> {
		return checkForUpdateFromFetchers(
			fetchRolling = { fetchManifest(ROLLING_MANIFEST_URL) },
			fetchStable = { fetchManifest(STABLE_MANIFEST_URL) },
			localVersionCode = BuildConfig.VERSION_CODE,
			localCommit = BuildConfig.BUILD_COMMIT,
		)
	}

	internal fun checkForUpdateFromFetchers(
		fetchRolling: () -> UpdateInfo?,
		fetchStable: () -> UpdateInfo?,
		localVersionCode: Int,
		localCommit: String,
	): Result<UpdateInfo?> {
		val rollingRes = runCatching(fetchRolling)
		val stableRes = runCatching(fetchStable)
		if (rollingRes.isFailure && stableRes.isFailure) {
			val err = rollingRes.exceptionOrNull() ?: stableRes.exceptionOrNull()
				?: IOException("Failed to reach update server")
			return Result.failure(err)
		}

		val rolling = rollingRes.getOrNull()
		val stable = stableRes.getOrNull()
		if (rolling == null && stable == null)
			return Result.success(null)

		return Result.success(
			pickBestUpdate(
				rolling = rolling,
				stable = stable,
				localVersionCode = localVersionCode,
				localCommit = localCommit,
			)
		)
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

	internal fun isTrustedApkUrl(rawUrl: String): Boolean {
		val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
		if (!parsed.isHttps)
			return false
		val host = parsed.host.lowercase()
		return when {
			host == "github.com" -> {
				val prefix = "/renwixx/TrueBlock/releases/download/"
				parsed.encodedPath.startsWith(prefix, ignoreCase = true) && parsed.encodedPath.length > prefix.length
			}
			host == "objects.githubusercontent.com" -> true
			host == "release-assets.githubusercontent.com" -> true
			else -> false
		}
	}

	internal fun isValidSha256Hex(raw: String): Boolean {
		val s = raw.trim()
		if (s.length != 64)
			return false
		return s.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' }
	}

	internal fun parseManifest(body: String): UpdateInfo? {
		val trimmed = body.trim()
		if (trimmed.isEmpty())
			return null
		val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
		val apkUrl = obj.optString("apkUrl", "").trim()
		if (!isTrustedApkUrl(apkUrl))
			return null
		val sha256 = obj.optString("sha256", "").trim().lowercase()
		if (!isValidSha256Hex(sha256))
			return null

		return UpdateInfo(
			versionCode = obj.optInt("versionCode", 0),
			versionName = obj.optString("versionName", ""),
			commit = obj.optString("commit", ""),
			notes = obj.optString("notes", ""),
			apkUrl = apkUrl,
			sha256 = sha256,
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
			if (resp.code == 404)
				return null
			if (!resp.isSuccessful)
				throw IOException("HTTP ${resp.code}")
			val body = resp.body?.string() ?: throw IOException("Empty manifest body")
			parseManifest(body) ?: throw IOException("Invalid update manifest")
		}
	}

	fun showUpdateNotification(
		ctx: Context,
		info: UpdateInfo,
	): Boolean {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
			ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
		) {
			return false
		}
		val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
		val channel = NotificationChannel(
			UPDATE_CHANNEL_ID,
			ctx.getString(R.string.notif_update_channel_name),
			NotificationManager.IMPORTANCE_DEFAULT,
		).apply {
			description = ctx.getString(R.string.notif_update_channel_desc)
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

		val title = "${ctx.getString(R.string.notif_update_title)}: v${info.versionName.removePrefix("v")}"
		val bodyPrefix = ctx.getString(R.string.notif_update_body)
		val body = if (info.notes.isNotBlank()) {
			"$bodyPrefix • ${info.notes}"
		} else {
			bodyPrefix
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
			if (!isTrustedApkUrl(info.apkUrl))
				throw SecurityException("Untrusted update APK URL")
			if (!isValidSha256Hex(info.sha256))
				throw SecurityException("Missing or invalid APK SHA-256 checksum")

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
				val finalUrl = resp.request.url
				if (!isTrustedApkUrl(finalUrl.toString()))
					throw SecurityException("Update redirected to untrusted URL: ${finalUrl.host}")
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

				val actualHex = md.digest().joinToString("") { "%02x".format(it) }
				if (!actualHex.equals(info.sha256, ignoreCase = true)) {
					partFile.delete()
					throw SecurityException("APK SHA-256 checksum mismatch")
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
