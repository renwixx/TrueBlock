package com.renwixx.trueadblocker.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedNetTest {
	@Test
	fun sharedHttpNewBuilder_multipleDerivedClients_sharesConnectionPoolAndDispatcher() {
		// Given-When
		val actualFirst = SharedHttp.newBuilder().build()
		val actualSecond = SharedHttp.newBuilder().build()

		// Then
		assertSame(actualFirst.connectionPool, actualSecond.connectionPool)
		assertSame(actualFirst.dispatcher, actualSecond.dispatcher)
	}

	@Test
	fun namedDaemonThreadFactory_newThreads_assignsSequentialNamesAndDaemonFlag() {
		// Given
		val factory = namedDaemonThreadFactory("tb-test")

		// When
		val actualFirst = factory.newThread {}
		val actualSecond = factory.newThread {}

		// Then
		assertTrue(actualFirst.isDaemon)
		assertEquals("tb-test-1", actualFirst.name)
		assertEquals("tb-test-2", actualSecond.name)
	}

	@Test
	fun appLog_calledUnderPureJvm_doesNotThrow() {
		// Given-When-Then
		AppLog.w("SharedNetTest", "jvm-safe warning", IllegalStateException("test"))
		AppLog.e("SharedNetTest", "jvm-safe error")
	}
}
