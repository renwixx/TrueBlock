package com.renwixx.trueadblocker.net

import android.util.Log
import okhttp3.OkHttpClient
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

object SharedHttp {
	val client: OkHttpClient by lazy {
		OkHttpClient.Builder()
			.connectTimeout(15, TimeUnit.SECONDS)
			.readTimeout(30, TimeUnit.SECONDS)
			.followRedirects(true)
			.build()
	}

	fun newBuilder(): OkHttpClient.Builder = client.newBuilder()
}

fun namedDaemonThreadFactory(prefix: String): ThreadFactory {
	val seq = AtomicInteger(1)
	return ThreadFactory { runnable ->
		Thread(runnable, "$prefix-${seq.getAndIncrement()}").apply {
			isDaemon = true
		}
	}
}

object AppLog {
	fun w(tag: String, msg: String, err: Throwable? = null) {
		try {
			if (err != null) Log.w(tag, msg, err) else Log.w(tag, msg)
		} catch (_: RuntimeException) {
			// Safe no-op under non-Robolectric JVM unit tests where android.util.Log is stubbed
		}
	}

	fun e(tag: String, msg: String, err: Throwable? = null) {
		try {
			if (err != null) Log.e(tag, msg, err) else Log.e(tag, msg)
		} catch (_: RuntimeException) {
			// Safe no-op under non-Robolectric JVM unit tests where android.util.Log is stubbed
		}
	}
}
