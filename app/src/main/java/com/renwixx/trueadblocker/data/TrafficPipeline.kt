package com.renwixx.trueadblocker.data

import com.renwixx.trueadblocker.net.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

class TrafficPipeline(
	private val _dao: TrafficDao,
	private val _paramDao: TrackerParamDao,
	private val _prefs: AppPrefs,
) {
	private val _scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val _queue = Channel<TrafficSample>(
		capacity = 8192,
		onBufferOverflow = BufferOverflow.DROP_OLDEST,
	)
	private val _paramQueue = Channel<TrackerParamSample>(
		capacity = 4096,
		onBufferOverflow = BufferOverflow.DROP_OLDEST,
	)
	private val _clearEpoch = AtomicLong(0L)
	private var _flushCounter = 0

	init {
		_scope.launch {
			val batch = ArrayList<TrafficSample>(256)
			while (isActive) {
				val first = _queue.receive()
				val epochBefore = _clearEpoch.get()
				batch.clear()
				batch.add(first)

				val cfg = _prefs.state.value
				val waitMs = cfg.logFlushIntervalMs.coerceIn(50, 5000).toLong()
				val maxBatch = cfg.logMaxBatchSize.coerceIn(32, 4096)

				delay(waitMs)
				while (batch.size < maxBatch) {
					val next = _queue.tryReceive().getOrNull() ?: break
					batch.add(next)
				}

				if (_clearEpoch.get() != epochBefore)
					continue
				persistBatch(batch, epochBefore)
			}
		}

		_scope.launch {
			val pBatch = HashMap<String, ParamBatchItem>(32)
			while (isActive) {
				val first = _paramQueue.receive()
				pBatch.clear()
				pBatch[first.paramName] = ParamBatchItem(first.paramName, 1L, first.host, first.ts)

				delay(500)
				while (true) {
					val next = _paramQueue.tryReceive().getOrNull() ?: break
					val cur = pBatch[next.paramName]
					if (cur == null) {
						pBatch[next.paramName] = ParamBatchItem(next.paramName, 1L, next.host, next.ts)
					} else {
						cur.delta += 1L
						cur.lastHost = next.host
						if (next.ts > cur.lastSeen)
							cur.lastSeen = next.ts
					}
				}

				runCatching { _paramDao.upsertBatch(pBatch.values) }
					.onFailure { err -> AppLog.w("TrafficPipeline", "Failed to persist tracker param batch", err) }
			}
		}
	}

	fun push(sample: TrafficSample) {
		if (_prefs.state.value.isAppBypassed(sample.appPkg))
			return
		_queue.trySend(sample)
	}

	fun pushRemovedParams(host: String, params: List<String>) {
		val now = System.currentTimeMillis()
		for (p in params)
			_paramQueue.trySend(TrackerParamSample(p.lowercase(), host, now))
	}

	suspend fun clearAll() {
		_clearEpoch.incrementAndGet()
		while (_queue.tryReceive().isSuccess) {
			// Drain queued samples before clearing DB tables
		}
		_dao.clearAllTraffic()
	}

	private suspend fun persistBatch(samples: List<TrafficSample>, expectedEpoch: Long) {
		val aggMap = HashMap<String, AggBatchItem>(samples.size)
		val hourlyMap = HashMap<Long, HourlyBatchItem>(4)
		val appHourlyMap = HashMap<String, AppHourlyBatchItem>(16)
		val dailyMap = HashMap<String, DailyBatchItem>(16)
		val appMap = HashMap<String, AppBatchItem>(16)
		val rawList = ArrayList<RawLog>(samples.size)
		val cfg = _prefs.state.value

		var totalReqDelta = 0L
		var totalBlockedDelta = 0L
		var totalAllowedDelta = 0L
		var totalCnameDelta = 0L

		for (s in samples) {
			if (cfg.isAppBypassed(s.appPkg))
				continue

			val bDelta = if (s.isBlocked) 1L else 0L
			val aDelta = if (s.isBlocked) 0L else 1L
			val cDelta = if (s.isCname) 1L else 0L

			totalReqDelta += 1L
			totalBlockedDelta += bDelta
			totalAllowedDelta += aDelta
			totalCnameDelta += cDelta

			val resolvedHost = s.host.ifEmpty { s.target.substringBefore('/') }
			val existing = aggMap[s.target]
			if (existing == null) {
				aggMap[s.target] = AggBatchItem(
					target = s.target,
					isBlocked = s.isBlocked,
					isRoute = s.isRoute,
					delta = 1L,
					blockedDelta = bDelta,
					allowedDelta = aDelta,
					cnameDelta = cDelta,
					firstSeen = s.ts,
					lastSeen = s.ts,
					lastApp = s.appPkg,
					lastRule = s.matchedRule,
					host = resolvedHost,
					contentType = s.contentType,
					fileExt = s.fileExt,
					isModified = s.isModified,
				)
			} else {
				existing.delta += 1L
				existing.blockedDelta += bDelta
				existing.allowedDelta += aDelta
				existing.cnameDelta += cDelta
				if (s.ts > existing.lastSeen) {
					existing.lastSeen = s.ts
					existing.isBlocked = s.isBlocked
					existing.isModified = s.isModified
					existing.lastRule = s.matchedRule
				}
				if (s.ts < existing.firstSeen)
					existing.firstSeen = s.ts
				existing.isRoute = existing.isRoute || s.isRoute
				if (s.appPkg.isNotEmpty() && s.appPkg != "System DNS")
					existing.lastApp = s.appPkg
				else if (existing.lastApp.isEmpty())
					existing.lastApp = s.appPkg
				if (resolvedHost.isNotEmpty())
					existing.host = resolvedHost
				if (s.contentType.isNotEmpty())
					existing.contentType = s.contentType
				if (s.fileExt.isNotEmpty())
					existing.fileExt = s.fileExt
			}

			val hour = s.ts / 3_600_000L
			val hb = hourlyMap[hour]
			if (hb == null) {
				hourlyMap[hour] = HourlyBatchItem(hour, bDelta, aDelta)
			} else {
				hb.blockedDelta += bDelta
				hb.allowedDelta += aDelta
			}

			val day = s.ts / 86_400_000L
			val dailyPkg = if (s.appPkg == "System DNS") "" else s.appPkg
			val dKey = "$day|$dailyPkg"
			val dbItem = dailyMap[dKey]
			if (dbItem == null) {
				dailyMap[dKey] = DailyBatchItem(day, dailyPkg, bDelta, aDelta)
			} else {
				dbItem.blockedDelta += bDelta
				dbItem.allowedDelta += aDelta
			}

			if (s.appPkg.isNotEmpty() && s.appPkg != "System DNS") {
				val ahKey = "${s.appPkg}|$hour"
				val ahb = appHourlyMap[ahKey]
				if (ahb == null) {
					appHourlyMap[ahKey] = AppHourlyBatchItem(s.appPkg, hour, bDelta, aDelta)
				} else {
					ahb.blockedDelta += bDelta
					ahb.allowedDelta += aDelta
				}

				val ab = appMap[s.appPkg]
				if (ab == null) {
					appMap[s.appPkg] = AppBatchItem(s.appPkg, 1L, bDelta, s.ts)
				} else {
					ab.totalDelta += 1L
					ab.blockedDelta += bDelta
					if (s.ts > ab.lastSeen)
						ab.lastSeen = s.ts
				}
			}

			if (cfg.isRawLoggingEnabled) {
				rawList.add(
					RawLog(
						target = s.target,
						host = resolvedHost,
						proto = s.proto,
						isBlocked = s.isBlocked,
						appPkg = s.appPkg,
						matchedRule = s.matchedRule,
						ts = s.ts,
						contentType = s.contentType,
						fileExt = s.fileExt,
						isModified = s.isModified,
					)
				)
			}
		}

		if (totalReqDelta == 0L || _clearEpoch.get() != expectedEpoch)
			return

		runCatching {
			_dao.flushSamples(
				aggItems = aggMap.values,
				hourlyItems = hourlyMap.values,
				appItems = appMap.values,
				rawItems = rawList,
				totalReqDelta = totalReqDelta,
				totalBlockedDelta = totalBlockedDelta,
				totalAllowedDelta = totalAllowedDelta,
				totalCnameDelta = totalCnameDelta,
				appHourlyItems = appHourlyMap.values,
				dailyItems = dailyMap.values,
			)
			_flushCounter++
			if (_flushCounter % 25 == 0) {
				if (cfg.isRawLoggingEnabled)
					_dao.trimRaw(cfg.maxRawEntries)
				val nowMs = System.currentTimeMillis()
				val minHour = (nowMs / 3_600_000L) - 72L
				_dao.trimHourlyBefore(minHour)
				_dao.trimAppHourlyBefore(minHour)
				_dao.trimDailyBefore((nowMs / 86_400_000L) - 35L)
				val count = _dao.countAgg()
				if (count > cfg.maxAggEntries)
					_dao.trimOldestAgg((count - cfg.maxAggEntries) + 1000)
			}
		}.onFailure { err ->
			AppLog.e("TrafficPipeline", "Failed to persist traffic batch", err)
		}
	}
}
