package com.renwixx.trueadblocker.net

import android.app.Application
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.test.core.app.ApplicationProvider
import com.renwixx.trueadblocker.ui.MainViewModel
import com.renwixx.trueadblocker.ui.formatRelativeTime
import com.renwixx.trueadblocker.ui.shortenUrlForDisplay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdaterAndUiHelpersTest {
	@Test
	fun appUpdaterIsRemoteNewerCoversVersionCodesAndCommits() {
		assertTrue(AppUpdater.isRemoteNewer(105, "abc1234", 104, "def5678"))
		assertFalse(AppUpdater.isRemoteNewer(103, "abc1234", 104, "def5678"))
		assertFalse(AppUpdater.isRemoteNewer(104, "abc1234", 104, "abc1234"))
		assertFalse(AppUpdater.isRemoteNewer(104, "ABC1234", 104, "abc1234"))
		assertTrue(AppUpdater.isRemoteNewer(104, "abc1234", 104, "def5678"))
		assertFalse(AppUpdater.isRemoteNewer(104, "abc1234", 104, "local"))
		assertFalse(AppUpdater.isRemoteNewer(104, "", 104, "def5678"))
		assertFalse(AppUpdater.isRemoteNewer(104, "abc1234", 104, ""))
	}

	@Test
	fun parseManifestParsesAlertFlagAndValidatesTrustedUrlAndSha256() {
		val validShaUpper = "DEADBEEF".repeat(8)
		val validShaLower = validShaUpper.lowercase()
		val alertJson = """
			{
			  "versionCode": 210,
			  "versionName": "1.4.0",
			  "commit": "abc1234",
			  "notes": "Stable release",
			  "apkUrl": "https://github.com/renwixx/TrueBlock/releases/download/v1.4.0/TrueBlock-v1.4.0.apk",
			  "sha256": "$validShaUpper",
			  "alert": true
			}
		""".trimIndent()
		val parsedAlert = AppUpdater.parseManifest(alertJson)
		assertNotNull(parsedAlert)
		assertEquals(210, parsedAlert!!.versionCode)
		assertEquals("1.4.0", parsedAlert.versionName)
		assertEquals(validShaLower, parsedAlert.sha256)
		assertTrue(parsedAlert.isAlert)
		assertEquals("210:abc1234", parsedAlert.identityKey())

		val testJson = """
			{
			  "versionCode": 211,
			  "versionName": "1.4.0-b211",
			  "commit": "def5678",
			  "apkUrl": "https://github.com/renwixx/TrueBlock/releases/download/latest-build/TrueBlock-latest.apk",
			  "sha256": "${"a".repeat(64)}"
			}
		""".trimIndent()
		val parsedTest = AppUpdater.parseManifest(testJson)
		assertNotNull(parsedTest)
		assertFalse(parsedTest!!.isAlert)

		assertTrue(AppUpdater.isTrustedApkUrl("https://objects.githubusercontent.com/github-production-release-asset/foo.apk"))
		assertTrue(AppUpdater.isTrustedApkUrl("https://release-assets.githubusercontent.com/github-production-release-asset/foo.apk"))
		assertFalse(AppUpdater.isTrustedApkUrl("https://github.com/otheruser/TrueBlock/releases/download/v1/a.apk"))
		assertFalse(AppUpdater.isTrustedApkUrl("https://github.com/renwixx/TrueBlock/releases/download/../../../evil/repo/releases/download/v1/a.apk"))
		assertFalse(AppUpdater.isTrustedApkUrl("https://github.com/renwixx/TrueBlock/releases/download/"))
		assertFalse(AppUpdater.isTrustedApkUrl("https://evil.example.com/a.apk"))
		assertFalse(AppUpdater.isTrustedApkUrl("http://github.com/renwixx/TrueBlock/releases/download/v1/a.apk"))

		assertFalse(AppUpdater.isValidSha256Hex(""))
		assertFalse(AppUpdater.isValidSha256Hex("deadbeef"))
		assertFalse(AppUpdater.isValidSha256Hex("z".repeat(64)))
		assertTrue(AppUpdater.isValidSha256Hex(validShaUpper))

		val untrustedHostJson = """{"versionCode": 212, "apkUrl": "https://evil.example.com/a.apk", "sha256": "$validShaLower"}"""
		val missingShaJson = """{"versionCode": 212, "apkUrl": "https://github.com/renwixx/TrueBlock/releases/download/v1/a.apk"}"""
		val shortShaJson = """{"versionCode": 212, "apkUrl": "https://github.com/renwixx/TrueBlock/releases/download/v1/a.apk", "sha256": "deadbeef"}"""
		val httpJson = """{"versionCode": 212, "apkUrl": "http://github.com/renwixx/TrueBlock/releases/download/v1/a.apk", "sha256": "$validShaLower"}"""
		assertNull(AppUpdater.parseManifest(untrustedHostJson))
		assertNull(AppUpdater.parseManifest(missingShaJson))
		assertNull(AppUpdater.parseManifest(shortShaJson))
		assertNull(AppUpdater.parseManifest(httpJson))
		assertNull(AppUpdater.parseManifest("not-json"))
	}

	@Test
	fun checkForUpdateReturnsFailureWhenBothChannelsFailAndSucceedsOtherwise() {
		val validSha = "a".repeat(64)
		val stableInfo = UpdateInfo(
			versionCode = 220,
			versionName = "1.5.0",
			commit = "abc9999",
			notes = "",
			apkUrl = "https://github.com/renwixx/TrueBlock/releases/download/v1.5.0/TrueBlock.apk",
			sha256 = validSha,
			isAlert = true,
		)

		val bothFail = AppUpdater.checkForUpdateFromFetchers(
			fetchRolling = { throw IOException("No network") },
			fetchStable = { throw IOException("DNS error") },
			localVersionCode = 200,
			localCommit = "0000000",
		)
		assertTrue(bothFail.isFailure)

		val rollingFailsStable404 = AppUpdater.checkForUpdateFromFetchers(
			fetchRolling = { throw IOException("503") },
			fetchStable = { null },
			localVersionCode = 200,
			localCommit = "0000000",
		)
		assertTrue(rollingFailsStable404.isSuccess)
		assertNull(rollingFailsStable404.getOrNull())

		val rollingFailsStableOk = AppUpdater.checkForUpdateFromFetchers(
			fetchRolling = { throw IOException("Timeout") },
			fetchStable = { stableInfo },
			localVersionCode = 200,
			localCommit = "0000000",
		)
		assertTrue(rollingFailsStableOk.isSuccess)
		assertEquals(stableInfo, rollingFailsStableOk.getOrNull())

		val both404 = AppUpdater.checkForUpdateFromFetchers(
			fetchRolling = { null },
			fetchStable = { null },
			localVersionCode = 200,
			localCommit = "0000000",
		)
		assertTrue(both404.isSuccess)
		assertNull(both404.getOrNull())
	}

	@Test
	fun downloadAndVerifyApkRejectsUntrustedUrlAndMissingSha256BeforeNetwork() {
		val ctx = ApplicationProvider.getApplicationContext<Application>()
		val badHost = UpdateInfo(220, "1.5.0", "abc", "", "https://evil.example.com/a.apk", "a".repeat(64))
		val badHostRes = AppUpdater.downloadAndVerifyApk(ctx, badHost) {}
		assertTrue(badHostRes.isFailure)
		assertTrue(badHostRes.exceptionOrNull() is SecurityException)

		val emptySha = UpdateInfo(
			220,
			"1.5.0",
			"abc",
			"",
			"https://github.com/renwixx/TrueBlock/releases/download/v1.5.0/TrueBlock.apk",
			"",
		)
		val emptyShaRes = AppUpdater.downloadAndVerifyApk(ctx, emptySha) {}
		assertTrue(emptyShaRes.isFailure)
		assertTrue(emptyShaRes.exceptionOrNull() is SecurityException)
	}

	@Test
	fun snapshotOffsetPagingSourcePrependsWithoutOverlapFromUnalignedOffset() = runBlocking {
		val dataset = (0 until 100).toList()
		val source = MainViewModel.SnapshotOffsetPagingSource { limit, offset ->
			if (offset >= dataset.size) emptyList()
			else dataset.subList(offset, (offset + limit).coerceAtMost(dataset.size))
		}

		val refresh = source.load(PagingSource.LoadParams.Refresh(key = 30, loadSize = 50, placeholdersEnabled = false))
			as PagingSource.LoadResult.Page
		assertEquals((30 until 80).toList(), refresh.data)
		assertEquals(30, refresh.prevKey)
		assertEquals(80, refresh.nextKey)

		val prepend = source.load(PagingSource.LoadParams.Prepend(key = refresh.prevKey!!, loadSize = 50, placeholdersEnabled = false))
			as PagingSource.LoadResult.Page
		assertEquals((0 until 30).toList(), prepend.data)
		assertNull(prepend.prevKey)
		assertEquals(30, prepend.nextKey)

		val append = source.load(PagingSource.LoadParams.Append(key = refresh.nextKey!!, loadSize = 50, placeholdersEnabled = false))
			as PagingSource.LoadResult.Page
		assertEquals((80 until 100).toList(), append.data)
		assertEquals(80, append.prevKey)
		assertNull(append.nextKey)

		val combined = prepend.data + refresh.data + append.data
		assertEquals(dataset, combined)
		assertEquals(dataset.size, combined.toSet().size)

		val pagingState = PagingState(
			pages = listOf(prepend, refresh, append),
			anchorPosition = 45,
			config = PagingConfig(pageSize = 50),
			leadingPlaceholderCount = 0,
		)
		assertEquals(30, source.getRefreshKey(pagingState))
	}

	@Test
	fun pickBestUpdatePrefersHigherVersionAndAlertTieBreak() {
		val rollingOld = UpdateInfo(150, "1.3.0-b150", "aaa1111", "", "https://example.com/r.apk", "", isAlert = false)
		val stableNew = UpdateInfo(160, "1.4.0", "bbb2222", "", "https://example.com/s.apk", "", isAlert = true)
		assertEquals(stableNew, AppUpdater.pickBestUpdate(rollingOld, stableNew, 140, "0000000"))

		val rollingSame = UpdateInfo(160, "1.4.0-b160", "ccc3333", "", "https://example.com/r.apk", "", isAlert = false)
		assertEquals(stableNew, AppUpdater.pickBestUpdate(rollingSame, stableNew, 140, "0000000"))

		val rollingNewer = UpdateInfo(161, "1.4.0-b161", "ddd4444", "", "https://example.com/r.apk", "", isAlert = false)
		assertEquals(rollingNewer, AppUpdater.pickBestUpdate(rollingNewer, stableNew, 140, "0000000"))

		assertNull(AppUpdater.pickBestUpdate(rollingOld, stableNew, 170, "eee5555"))
	}

	@Test
	fun shouldNotifyUpdateDeduplicatesAndRespectsAlertFlag() {
		val testBuild = UpdateInfo(200, "1.4.0-b200", "aaa1111", "", "https://example.com/a.apk", "", isAlert = false)
		val alertBuild = UpdateInfo(200, "1.4.0", "bbb2222", "", "https://example.com/b.apk", "", isAlert = true)

		assertFalse(AppUpdater.shouldNotifyUpdate(testBuild, ""))
		assertTrue(AppUpdater.shouldNotifyUpdate(alertBuild, ""))
		assertFalse(AppUpdater.shouldNotifyUpdate(alertBuild, alertBuild.identityKey()))
		assertTrue(AppUpdater.shouldNotifyUpdate(alertBuild, "199:oldsha"))
	}

	@Test
	fun shortenUrlForDisplayCompactsPathsAndQueries() {
		assertEquals("example.com", shortenUrlForDisplay("example.com"))
		assertEquals("example.com/", shortenUrlForDisplay("example.com/"))
		assertEquals("example.com/short", shortenUrlForDisplay("example.com/short"))
		assertEquals("example.com/a/b?…", shortenUrlForDisplay("example.com/a/b?k=1"))
		assertEquals(
			"cdn.example.com/api/…/items?…",
			shortenUrlForDisplay("cdn.example.com/api/v2/users/42/items?token=secret&page=3"),
		)

		val longSingleSeg = "example.com/" + "a".repeat(50)
		assertEquals("example.com/" + "a".repeat(28) + "…", shortenUrlForDisplay(longSingleSeg))

		val twoLongSegs = "example.com/" + "x".repeat(25) + "/" + "y".repeat(30)
		assertEquals("example.com/" + "x".repeat(16) + "/" + "y".repeat(24), shortenUrlForDisplay(twoLongSegs))
	}

	@Test
	fun formatRelativeTimeFormatsAllThresholdsAndClampsFuture() {
		val now = 1_700_000_000_000L
		assertEquals("just now", formatRelativeTime(now + 10_000L, now))
		assertEquals("just now", formatRelativeTime(now - 4_000L, now))
		assertEquals("5s ago", formatRelativeTime(now - 5_000L, now))
		assertEquals("59s ago", formatRelativeTime(now - 59_000L, now))
		assertEquals("1m ago", formatRelativeTime(now - 60_000L, now))
		assertEquals("59m ago", formatRelativeTime(now - 3_540_000L, now))
		assertEquals("1h ago", formatRelativeTime(now - 3_600_000L, now))
		assertEquals("23h ago", formatRelativeTime(now - 23L * 3_600_000L, now))
		assertEquals("1d ago", formatRelativeTime(now - 86_400_000L, now))
		assertEquals("5d ago", formatRelativeTime(now - 5L * 86_400_000L, now))
	}
}
