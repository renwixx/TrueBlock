package com.renwixx.trueadblocker.net

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.renwixx.trueadblocker.AppContainer
import com.renwixx.trueadblocker.MainActivity
import com.renwixx.trueadblocker.data.AppDatabase
import com.renwixx.trueadblocker.data.AppPrefs
import com.renwixx.trueadblocker.data.TrafficPipeline
import com.renwixx.trueadblocker.engine.RuleEngine
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class TestAppContainerApplication : Application(), AppContainer {
	private var _db: AppDatabase? = null
	override val db: AppDatabase
		get() = _db ?: Room.inMemoryDatabaseBuilder(this, AppDatabase::class.java)
			.allowMainThreadQueries()
			.build()
			.also { _db = it }
	override lateinit var prefs: AppPrefs
		private set
	override val traffic: TrafficPipeline by lazy { TrafficPipeline(db.trafficDao(), db.trackerParamDao(), prefs) }
	override val engine: RuleEngine by lazy { RuleEngine(this, db) }
	override val ca: CertAuthority by lazy { CertAuthority(this, isAutoLoad = false) }

	override fun onCreate() {
		super.onCreate()
		prefs = AppPrefs(this)
	}

	fun closeResources() {
		_db?.close()
		_db = null
	}
}

@RunWith(RobolectricTestRunner::class)
@Config(application = TestAppContainerApplication::class, sdk = [34])
class AdBlockVpnServiceTest {
	private lateinit var app: TestAppContainerApplication

	@Before
	fun setUp() {
		app = ApplicationProvider.getApplicationContext()
	}

	@After
	fun tearDown() {
		AdBlockVpnService.instance?.requestStop()
		setRuntimeState(VpnRuntimeState(isRunning = false))
		setServiceInstance(null)
		app.closeResources()
	}

	@Test
	fun stop_boundServiceWithOpenTunFd_tearsDownImmediatelyAndShowsStoppedNotification() {
		// Given
		val service = Robolectric.buildService(AdBlockVpnService::class.java).create().get()
		val fakeFile = File(app.cacheDir, "fake_tun_fd.tmp").apply { writeBytes(byteArrayOf(1)) }
		val fakeTun = ParcelFileDescriptor.open(fakeFile, ParcelFileDescriptor.MODE_READ_WRITE)
		setPrivateField(service, "_tunFd", fakeTun)
		setServiceInstance(service)
		setRuntimeState(VpnRuntimeState(isRunning = true, activeTransport = "Wi-Fi"))
		app.prefs.update { it.copy(isVpnDesired = true, snoozeUntilMs = 0L) }

		// When
		AdBlockVpnService.stop(app)

		// Then
		assertFalse(AdBlockVpnService.runtime.value.isRunning)
		assertFalse(app.prefs.state.value.isVpnDesired)
		assertNull(getPrivateField(service, "_tunFd"))
		assertTrue(shadowOf(service).isStoppedBySelf)
		assertFalse(runCatching { fakeTun.fileDescriptor.valid() }.getOrDefault(false))
		val nm = app.getSystemService(NotificationManager::class.java)
		val actualNotification = shadowOf(nm).getNotification(AdBlockVpnService.NOTIF_ID)
		assertNotNull(actualNotification)
		assertEquals("TrueBlock · Stopped", actualNotification.extras.getString(Notification.EXTRA_TITLE))
		assertTrue((actualNotification.flags and Notification.FLAG_ONGOING_EVENT) != 0)
		assertTrue(actualNotification.actions?.any { it.title == "Start" } == true)
		fakeFile.delete()
	}

	@Test
	fun stop_nullServiceInstanceWithStaleRunningState_resetsRuntimeAndPreferences() {
		// Given
		setServiceInstance(null)
		setRuntimeState(VpnRuntimeState(isRunning = true, activeTransport = "Mobile"))
		app.prefs.update { it.copy(isVpnDesired = true, snoozeUntilMs = 9_999_999_999_999L) }

		// When
		AdBlockVpnService.stop(app)

		// Then
		assertFalse(AdBlockVpnService.runtime.value.isRunning)
		assertFalse(app.prefs.state.value.isVpnDesired)
		assertEquals(0L, app.prefs.state.value.snoozeUntilMs)
	}

	@Test
	fun onStartCommand_actionStop_stopsServiceAndClearsDesiredFlag() {
		// Given
		val stopIntent = Intent(app, AdBlockVpnService::class.java).apply {
			action = AdBlockVpnService.ACTION_STOP
		}
		val controller = Robolectric.buildService(AdBlockVpnService::class.java, stopIntent).create()
		val service = controller.get()
		setServiceInstance(service)
		setRuntimeState(VpnRuntimeState(isRunning = true))
		app.prefs.update { it.copy(isVpnDesired = true) }

		// When
		controller.startCommand(0, 1)

		// Then
		assertFalse(AdBlockVpnService.runtime.value.isRunning)
		assertFalse(app.prefs.state.value.isVpnDesired)
		assertTrue(shadowOf(service).isStoppedBySelf)
	}

	@Test
	fun onStartCommand_actionStartWithRevokedOrNullEstablish_stopsCleanlyAndLaunchesConsentActivity() {
		// Given
		val startIntent = Intent(app, AdBlockVpnService::class.java).apply {
			action = AdBlockVpnService.ACTION_START
		}
		val controller = Robolectric.buildService(AdBlockVpnService::class.java, startIntent).create()
		val service = controller.get()

		// When
		controller.startCommand(0, 1)

		// Then
		assertFalse(AdBlockVpnService.runtime.value.isRunning)
		assertFalse(app.prefs.state.value.isVpnDesired)
		assertTrue(shadowOf(service).isStoppedBySelf)

		val nm = app.getSystemService(NotificationManager::class.java)
		val actualNotification = shadowOf(nm).getNotification(AdBlockVpnService.NOTIF_ID)
		assertNotNull(actualNotification)
		assertEquals("TrueBlock · Stopped", actualNotification.extras.getString(Notification.EXTRA_TITLE))

		val startAction = actualNotification.actions?.firstOrNull { it.title == "Start" }
		assertNotNull(startAction)
		val actualPendingShadow = shadowOf(startAction!!.actionIntent)
		assertTrue(actualPendingShadow.isActivity)
		assertTrue(actualPendingShadow.savedIntent.getBooleanExtra(MainActivity.EXTRA_START_VPN, false))

		val actualStartedActivity = shadowOf(service).nextStartedActivity
		assertNotNull(actualStartedActivity)
		assertTrue(actualStartedActivity.getBooleanExtra(MainActivity.EXTRA_START_VPN, false))
	}

	@Test
	fun formatActiveNotificationText_nonZeroStats_formatsSummaryWithPercentParamsAndCname() {
		// Given
		val stats = NotificationStats(
			totalRequests = 8_400L,
			totalBlocked = 1_260L,
			totalCname = 5L,
			totalTrackerParams = 18L,
		)

		// When
		val actualText = AdBlockVpnService.formatActiveNotificationText(stats, sessionBlocked = 42L)

		// Then
		val expectedText = "Blocked 1.3K / 8.4K (15%) · Session 42 · Params 18 · CNAME 5"
		assertEquals(expectedText, actualText)
	}

	@Test
	fun formatCompactCount_boundaryValues_formatsPlainThousandsAndMillions() {
		// Given-When-Then
		assertEquals("999", AdBlockVpnService.formatCompactCount(999L))
		assertEquals("1.2K", AdBlockVpnService.formatCompactCount(1_240L))
		assertEquals("12K", AdBlockVpnService.formatCompactCount(12_900L))
		assertEquals("1.5M", AdBlockVpnService.formatCompactCount(1_500_000L))
	}

	@Suppress("UNCHECKED_CAST")
	private fun setRuntimeState(state: VpnRuntimeState) {
		val field = AdBlockVpnService::class.java.getDeclaredField("_runtime")
		field.isAccessible = true
		(field.get(null) as MutableStateFlow<VpnRuntimeState>).value = state
	}

	private fun setServiceInstance(service: AdBlockVpnService?) {
		val field = AdBlockVpnService::class.java.getDeclaredField("instance")
		field.isAccessible = true
		field.set(null, service)
	}

	private fun setPrivateField(target: Any, name: String, value: Any?) {
		val field = target.javaClass.getDeclaredField(name)
		field.isAccessible = true
		field.set(target, value)
	}

	private fun getPrivateField(target: Any, name: String): Any? {
		val field = target.javaClass.getDeclaredField(name)
		field.isAccessible = true
		return field.get(target)
	}
}
