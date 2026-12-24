package com.renwixx.trueadblocker.net

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AppUpdaterTest {
	@Test
	fun isRemoteNewer_higherVersionCode_returnsTrue() {
		// Given-When
		val actualNewer = AppUpdater.isRemoteNewer(105, "abc1234", 104, "def5678")

		// Then
		assertTrue(actualNewer)
	}

	@Test
	fun isRemoteNewer_lowerVersionCode_returnsFalse() {
		// Given-When
		val actualNewer = AppUpdater.isRemoteNewer(103, "abc1234", 104, "def5678")

		// Then
		assertFalse(actualNewer)
	}

	@Test
	fun isRemoteNewer_sameVersionAndDifferentCommit_returnsTrue() {
		// Given-When
		val actualNewer = AppUpdater.isRemoteNewer(104, "abc1234", 104, "def5678")

		// Then
		assertTrue(actualNewer)
	}

	@Test
	fun isRemoteNewer_sameVersionAndCaseInsensitiveSameCommit_returnsFalse() {
		// Given-When
		val actualSame = AppUpdater.isRemoteNewer(104, "abc1234", 104, "abc1234")
		val actualUpper = AppUpdater.isRemoteNewer(104, "ABC1234", 104, "abc1234")

		// Then
		assertFalse(actualSame)
		assertFalse(actualUpper)
	}

	@Test
	fun isRemoteNewer_sameVersionWithLocalOrEmptyCommit_returnsFalse() {
		// Given-When
		val actualLocal = AppUpdater.isRemoteNewer(104, "abc1234", 104, "local")
		val actualEmptyRemote = AppUpdater.isRemoteNewer(104, "", 104, "def5678")
		val actualEmptyLocal = AppUpdater.isRemoteNewer(104, "abc1234", 104, "")

		// Then
		assertFalse(actualLocal)
		assertFalse(actualEmptyRemote)
		assertFalse(actualEmptyLocal)
	}

	@Test
	fun parseManifest_validAlertManifest_parsesLowercaseShaAndAlertFlag() {
		// Given
		val manifestJson = """
			{
			  "versionCode": 210,
			  "versionName": "1.4.0",
			  "commit": "abc1234",
			  "notes": "Stable release",
			  "apkUrl": "https://github.com/renwixx/TrueBlock/releases/download/v1.4.0/TrueBlock-v1.4.0.apk",
			  "sha256": "DEADBEEFDEADBEEFDEADBEEFDEADBEEFDEADBEEFDEADBEEFDEADBEEFDEADBEEF",
			  "alert": true
			}
		""".trimIndent()

		// When
		val actualInfo = AppUpdater.parseManifest(manifestJson)

		// Then
		assertNotNull(actualInfo)
		assertEquals(210, actualInfo!!.versionCode)
		assertEquals("1.4.0", actualInfo.versionName)
		assertEquals("deadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeef", actualInfo.sha256)
		assertTrue(actualInfo.isAlert)
		assertEquals("210:abc1234", actualInfo.identityKey())
	}

	@Test
	fun parseManifest_validManifestWithoutAlertField_defaultsIsAlertToFalse() {
		// Given
		val manifestJson = """
			{
			  "versionCode": 211,
			  "versionName": "1.4.0-b211",
			  "commit": "def5678",
			  "apkUrl": "https://github.com/renwixx/TrueBlock/releases/download/latest-build/TrueBlock-latest.apk",
			  "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
			}
		""".trimIndent()

		// When
		val actualInfo = AppUpdater.parseManifest(manifestJson)

		// Then
		assertNotNull(actualInfo)
		assertFalse(actualInfo!!.isAlert)
	}

	@Test
	fun parseManifest_untrustedHostHttpOrInvalidSha256_returnsNull() {
		// Given
		val untrustedHost = """{"versionCode": 212, "apkUrl": "https://evil.example.com/a.apk", "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}"""
		val httpScheme = """{"versionCode": 212, "apkUrl": "http://github.com/renwixx/TrueBlock/releases/download/v1/a.apk", "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}"""
		val missingSha = """{"versionCode": 212, "apkUrl": "https://github.com/renwixx/TrueBlock/releases/download/v1/a.apk"}"""
		val shortSha = """{"versionCode": 212, "apkUrl": "https://github.com/renwixx/TrueBlock/releases/download/v1/a.apk", "sha256": "deadbeef"}"""

		// When-Then
		assertNull(AppUpdater.parseManifest(untrustedHost))
		assertNull(AppUpdater.parseManifest(httpScheme))
		assertNull(AppUpdater.parseManifest(missingSha))
		assertNull(AppUpdater.parseManifest(shortSha))
		assertNull(AppUpdater.parseManifest("not-json"))
	}

	@Test
	fun isTrustedApkUrl_allowedGithubHostsAndRejectedUrls_validatesStrictly() {
		// Given-When-Then
		assertTrue(AppUpdater.isTrustedApkUrl("https://github.com/renwixx/TrueBlock/releases/download/v1.4.0/app.apk"))
		assertTrue(AppUpdater.isTrustedApkUrl("https://objects.githubusercontent.com/github-production-release-asset/foo.apk"))
		assertTrue(AppUpdater.isTrustedApkUrl("https://release-assets.githubusercontent.com/github-production-release-asset/foo.apk"))
		assertFalse(AppUpdater.isTrustedApkUrl("https://github.com/otheruser/TrueBlock/releases/download/v1/a.apk"))
		assertFalse(AppUpdater.isTrustedApkUrl("https://github.com/renwixx/TrueBlock/releases/download/../../../evil/repo/releases/download/v1/a.apk"))
		assertFalse(AppUpdater.isTrustedApkUrl("https://github.com/renwixx/TrueBlock/releases/download/"))
		assertFalse(AppUpdater.isTrustedApkUrl("https://evil.example.com/a.apk"))
		assertFalse(AppUpdater.isTrustedApkUrl("http://github.com/renwixx/TrueBlock/releases/download/v1/a.apk"))
	}

	@Test
	fun isValidSha256Hex_validAndMalformedChecksums_validates64HexChars() {
		// Given-When-Then
		assertTrue(AppUpdater.isValidSha256Hex("DEADBEEFDEADBEEFDEADBEEFDEADBEEFDEADBEEFDEADBEEFDEADBEEFDEADBEEF"))
		assertFalse(AppUpdater.isValidSha256Hex(""))
		assertFalse(AppUpdater.isValidSha256Hex("deadbeef"))
		assertFalse(AppUpdater.isValidSha256Hex("zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"))
	}

	@Test
	fun pickBestUpdate_higherVersionOrAlertTieBreak_selectsPreferredRelease() {
		// Given
		val rollingOld = createUpdateInfo(versionCode = 150, commit = "aaa1111", isAlert = false)
		val stableAlert = createUpdateInfo(versionCode = 160, commit = "bbb2222", isAlert = true)
		val rollingSame = createUpdateInfo(versionCode = 160, commit = "ccc3333", isAlert = false)
		val rollingNewer = createUpdateInfo(versionCode = 161, commit = "ddd4444", isAlert = false)

		// When-Then
		assertEquals(stableAlert, AppUpdater.pickBestUpdate(rollingOld, stableAlert, 140, "0000000"))
		assertEquals(stableAlert, AppUpdater.pickBestUpdate(rollingSame, stableAlert, 140, "0000000"))
		assertEquals(rollingNewer, AppUpdater.pickBestUpdate(rollingNewer, stableAlert, 140, "0000000"))
		assertNull(AppUpdater.pickBestUpdate(rollingOld, stableAlert, 170, "eee5555"))
	}

	@Test
	fun shouldNotifyUpdate_alertFlagAndLastNotifiedKey_notifiesOncePerAlertRelease() {
		// Given
		val nonAlert = createUpdateInfo(versionCode = 200, commit = "aaa1111", isAlert = false)
		val alert = createUpdateInfo(versionCode = 200, commit = "bbb2222", isAlert = true)

		// When-Then
		assertFalse(AppUpdater.shouldNotifyUpdate(nonAlert, ""))
		assertTrue(AppUpdater.shouldNotifyUpdate(alert, ""))
		assertFalse(AppUpdater.shouldNotifyUpdate(alert, alert.identityKey()))
		assertTrue(AppUpdater.shouldNotifyUpdate(alert, "199:oldsha"))
	}

	@Test
	fun checkForUpdateFromFetchers_bothChannelsThrow_returnsFailure() {
		// Given-When
		val actualResult = AppUpdater.checkForUpdateFromFetchers(
			fetchRolling = { throw IOException("No network") },
			fetchStable = { throw IOException("DNS error") },
			localVersionCode = 200,
			localCommit = "0000000",
		)

		// Then
		assertTrue(actualResult.isFailure)
	}

	@Test
	fun checkForUpdateFromFetchers_oneChannelFailsAndOtherReturns404_returnsSuccessNull() {
		// Given-When
		val actualResult = AppUpdater.checkForUpdateFromFetchers(
			fetchRolling = { throw IOException("HTTP 503") },
			fetchStable = { null },
			localVersionCode = 200,
			localCommit = "0000000",
		)

		// Then
		assertTrue(actualResult.isSuccess)
		assertNull(actualResult.getOrNull())
	}

	@Test
	fun checkForUpdateFromFetchers_oneChannelFailsAndOtherReturnsNewerInfo_returnsNewerInfo() {
		// Given
		val expectedInfo = createUpdateInfo(versionCode = 220, commit = "abc9999", isAlert = true)

		// When
		val actualResult = AppUpdater.checkForUpdateFromFetchers(
			fetchRolling = { throw IOException("Timeout") },
			fetchStable = { expectedInfo },
			localVersionCode = 200,
			localCommit = "0000000",
		)

		// Then
		assertTrue(actualResult.isSuccess)
		assertEquals(expectedInfo, actualResult.getOrNull())
	}

	@Test
	fun checkForUpdateFromFetchers_bothChannelsReturn404_returnsSuccessNull() {
		// Given-When
		val actualResult = AppUpdater.checkForUpdateFromFetchers(
			fetchRolling = { null },
			fetchStable = { null },
			localVersionCode = 200,
			localCommit = "0000000",
		)

		// Then
		assertTrue(actualResult.isSuccess)
		assertNull(actualResult.getOrNull())
	}

	@Test
	fun downloadAndVerifyApk_untrustedUrl_failsImmediatelyWithSecurityException() {
		// Given
		val ctx = ApplicationProvider.getApplicationContext<Application>()
		val untrusted = createUpdateInfo(apkUrl = "https://evil.example.com/a.apk")

		// When
		val actualResult = AppUpdater.downloadAndVerifyApk(ctx, untrusted) {}

		// Then
		assertTrue(actualResult.isFailure)
		assertTrue(actualResult.exceptionOrNull() is SecurityException)
	}

	@Test
	fun downloadAndVerifyApk_emptySha256_failsImmediatelyWithSecurityException() {
		// Given
		val ctx = ApplicationProvider.getApplicationContext<Application>()
		val missingSha = createUpdateInfo(sha256 = "")

		// When
		val actualResult = AppUpdater.downloadAndVerifyApk(ctx, missingSha) {}

		// Then
		assertTrue(actualResult.isFailure)
		assertTrue(actualResult.exceptionOrNull() is SecurityException)
	}

	private fun createUpdateInfo(
		versionCode: Int = 220,
		commit: String = "abc1234",
		apkUrl: String = "https://github.com/renwixx/TrueBlock/releases/download/v1.5.0/TrueBlock.apk",
		sha256: String = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
		isAlert: Boolean = false,
	): UpdateInfo {
		return UpdateInfo(
			versionCode = versionCode,
			versionName = "1.5.0",
			commit = commit,
			notes = "",
			apkUrl = apkUrl,
			sha256 = sha256,
			isAlert = isAlert,
		)
	}
}
