package com.renwixx.trueadblocker.net

import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.system.OsConstants
import com.renwixx.trueadblocker.data.AppConfig
import com.renwixx.trueadblocker.data.ProxyProfile
import com.renwixx.trueadblocker.data.TrafficSample
import com.renwixx.trueadblocker.engine.RuleEngine
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.LinkedHashMap
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

class TunL3Router(
	private val _configProvider: () -> AppConfig,
	private val _pushTraffic: (TrafficSample) -> Unit,
	private val _cm: ConnectivityManager?,
	private val _pm: PackageManager?,
	private val _protectSocket: (Socket) -> Boolean,
	private val _protectDatagram: (DatagramSocket) -> Boolean,
	private val _transportProvider: () -> Pair<Boolean, Boolean>,
	private val _onBlockedHit: () -> Unit,
	private val _writeTunPacket: (ByteArray) -> Unit,
	tunMtu: Int = 1500,
	private val _engine: RuleEngine? = null,
	private val _isCaReady: () -> Boolean = { false },
	private val _localProxyPortProvider: () -> Int = { 0 },
	private val _resolveHostIp: ((String) -> InetAddress?)? = null,
	private val _onDnsFrame: ((IpUdpFrame) -> Unit)? = null,
	private val _localDnsTcpHandler: ((ByteArray, String) -> ByteArray?)? = null,
) {
	@Volatile
	private var _isRunning = true

	private val _tunMtu = tunMtu.coerceIn(1280, 9000)
	private val _tcpMss = (_tunMtu - 40).coerceIn(536, DEFAULT_TCP_MSS)
	private val _pool: ExecutorService = ThreadPoolExecutor(
		8,
		MAX_WORKER_THREADS,
		60L,
		TimeUnit.SECONDS,
		SynchronousQueue(),
		namedDaemonThreadFactory("tb-l3"),
	)
	private val _tcpSessions = ConcurrentHashMap<String, TcpFlowSession>(256)
	private val _udpSessions = ConcurrentHashMap<String, UdpNatSession>(128)
	private val _pendingSocks5Udp = ConcurrentHashMap<String, PendingSocks5Udp>(64)
	private val _uidPkgCache = boundedMap<String, CachedFlowOwner>(1024)
	private val _blockLogDedup = boundedMap<String, Long>(512)
	private val _proxyUdpUnsupportedUntil = boundedMap<String, Long>(128)
	private val _fragLock = Any()
	private val _fragBuckets = LinkedHashMap<String, Ipv4FragBucket>(32, 0.75f, true)
	private val _ipIdSeq = AtomicInteger(1)
	private val _pktCounter = AtomicInteger(0)

	fun closeAll() {
		_isRunning = false
		for (s in _tcpSessions.values)
			s.closeQuietly()
		_tcpSessions.clear()

		for (u in _udpSessions.values)
			u.closeQuietly()
		_udpSessions.clear()
		_pendingSocks5Udp.clear()

		synchronized(_fragLock) {
			_fragBuckets.clear()
		}
		_pool.shutdownNow()
	}

	fun handleIpv4Packet(pkt: ByteArray, length: Int) {
		if (!_isRunning || length < 20)
			return

		val ver = (pkt[0].toInt() ushr 4) and 0x0F
		if (ver != 4)
			return

		val ihl = (pkt[0].toInt() and 0x0F) * 4
		val totalLen = u16(pkt, 2)
		val pktEnd = minOf(length, totalLen)
		if (ihl < 20 || pktEnd <= ihl)
			return

		if (_pktCounter.incrementAndGet() % 1024 == 0)
			evictIdleFlows()

		val fragField = u16(pkt, 6)
		val isMoreFrags = (fragField and 0x2000) != 0
		val fragOffBytes = (fragField and 0x1FFF) * 8

		if (!isMoreFrags && fragOffBytes == 0) {
			dispatchCompleteIpv4(pkt, ihl, pktEnd)
			return
		}

		val reassembled = reassembleIpv4Fragment(pkt, ihl, pktEnd, isMoreFrags, fragOffBytes) ?: return
		dispatchCompleteIpv4(reassembled, 20, reassembled.size)
	}

	// Reject IPv6 immediately with TCPv6 RST / ICMPv6 Administratively Prohibited so dual-stack apps (e.g. Telegram libtgnet) fall back to IPv4 in <1ms
	fun handleIpv6Packet(pkt: ByteArray, length: Int) {
		if (!_isRunning || length < 40)
			return
		val ver = (pkt[0].toInt() ushr 4) and 0x0F
		if (ver != 6)
			return

		val nextHeader = pkt[6].toInt() and 0xFF
		val srcIp = pkt.copyOfRange(8, 24)
		val dstIp = pkt.copyOfRange(24, 40)

		if (nextHeader == 6 && length >= 60) {
			val flags = pkt[53].toInt() and 0xFF
			if ((flags and FLAG_RST) != 0)
				return
			val srcPort = u16(pkt, 40)
			val dstPort = u16(pkt, 42)
			val seqNum = u32(pkt, 44)
			val ackNum = u32(pkt, 48)
			val dataOff = ((pkt[52].toInt() ushr 4) and 0x0F) * 4
			val payloadLen = (length - 40 - dataOff).coerceAtLeast(0)
			val isSyn = (flags and FLAG_SYN) != 0
			val isFin = (flags and FLAG_FIN) != 0
			val isAck = (flags and FLAG_ACK) != 0
			val rstSeq = if (isAck) ackNum else 0L
			val rstAck = if (isAck) 0L else ((seqNum + payloadLen.toLong() + (if (isSyn) 1L else 0L) + (if (isFin) 1L else 0L)) and 0xFFFFFFFFL)
			val rstFlags = if (isAck) FLAG_RST else (FLAG_RST or FLAG_ACK)
			_writeTunPacket(buildIpv6TcpRst(dstIp, srcIp, dstPort, srcPort, rstSeq, rstAck, rstFlags))
			return
		}

		// Do not generate ICMPv6 errors in response to ICMPv6 error messages (type < 128)
		if (nextHeader == 58 && length >= 41 && (pkt[40].toInt() and 0xFF) < 128)
			return

		_writeTunPacket(buildIpv6Unreachable(dstIp, srcIp, pkt, length))
	}

	private fun dispatchCompleteIpv4(pkt: ByteArray, ihl: Int, pktEnd: Int) {
		if (pktEnd < ihl + 8)
			return

		val proto = pkt[9].toInt() and 0xFF
		if (proto == 6) {
			handleTcpPacket(pkt, ihl, pktEnd)
		} else if (proto == 17) {
			handleUdpPacket(pkt, ihl, pktEnd)
		}
	}

	private fun reassembleIpv4Fragment(
		pkt: ByteArray,
		ihl: Int,
		pktEnd: Int,
		isMoreFrags: Boolean,
		fragOffBytes: Int,
	): ByteArray? {
		val sliceLen = pktEnd - ihl
		if (sliceLen <= 0 || fragOffBytes + sliceLen > 65_515)
			return null

		val key = "${u32(pkt, 12)}:${u32(pkt, 16)}:${pkt[9].toInt() and 0xFF}:${u16(pkt, 4)}"
		val slice = pkt.copyOfRange(ihl, pktEnd)
		val now = System.currentTimeMillis()

		synchronized(_fragLock) {
			if (_fragBuckets.size >= 64) {
				val it = _fragBuckets.entries.iterator()
				while (it.hasNext()) {
					val entry = it.next()
					if (now - entry.value.createdAtMs > 5000L || _fragBuckets.size >= 64)
						it.remove()
					else
						break
				}
			}

			val bucket = _fragBuckets.getOrPut(key) { Ipv4FragBucket(now) }
			if (fragOffBytes == 0 && bucket.header20 == null)
				bucket.header20 = pkt.copyOfRange(0, 20)

			bucket.parts[fragOffBytes] = slice
			if (!isMoreFrags)
				bucket.totalPayloadLen = fragOffBytes + sliceLen

			val expected = bucket.totalPayloadLen
			val hdr = bucket.header20
			if (expected <= 0 || hdr == null)
				return null

			var cursor = 0
			for ((off, part) in bucket.parts) {
				if (off > cursor)
					return null
				val end = off + part.size
				if (end > cursor)
					cursor = end
			}
			if (cursor < expected)
				return null

			_fragBuckets.remove(key)
			val fullLen = 20 + expected
			val full = ByteArray(fullLen)
			System.arraycopy(hdr, 0, full, 0, 20)
			full[0] = 0x45
			full[2] = ((fullLen ushr 8) and 0xFF).toByte()
			full[3] = (fullLen and 0xFF).toByte()
			full[6] = 0x00
			full[7] = 0x00
			full[10] = 0x00
			full[11] = 0x00

			var writtenCursor = 0
			for ((off, part) in bucket.parts) {
				val end = minOf(off + part.size, expected)
				if (end <= writtenCursor)
					continue
				val srcSkip = (writtenCursor - off).coerceAtLeast(0)
				val dstStart = maxOf(off, writtenCursor)
				val copyLen = end - dstStart
				if (copyLen > 0) {
					System.arraycopy(part, srcSkip, full, 20 + dstStart, copyLen)
					writtenCursor = dstStart + copyLen
				}
			}

			val csum = DnsWire.ipv4Checksum(full, 0, 20)
			full[10] = ((csum ushr 8) and 0xFF).toByte()
			full[11] = (csum and 0xFF).toByte()

			return full
		}
	}

	private fun isForbiddenRoutedEndpoint(dstIpStr: String, dstPort: Int, cfg: AppConfig): Boolean {
		if (dstIpStr == "0.0.0.0" || dstIpStr == cfg.vpnClientIp.trim() || dstIpStr == cfg.vpnDnsIp.trim())
			return true
		val ownProxyPort = _localProxyPortProvider()
		if (ownProxyPort > 0 && dstPort == ownProxyPort && dstIpStr.startsWith("127."))
			return true

		return false
	}

	private fun handleUdpPacket(pkt: ByteArray, ihl: Int, pktEnd: Int) {
		val srcIp = pkt.copyOfRange(12, 16)
		val dstIp = pkt.copyOfRange(16, 20)
		val srcPort = u16(pkt, ihl)
		val dstPort = u16(pkt, ihl + 2)
		val udpLen = u16(pkt, ihl + 4)
		val payloadLen = (udpLen - 8).coerceAtMost(pktEnd - ihl - 8)
		if (payloadLen <= 0)
			return

		val payload = pkt.copyOfRange(ihl + 8, ihl + 8 + payloadLen)
		if (dstPort == 53) {
			_onDnsFrame?.invoke(IpUdpFrame(srcIp, dstIp, srcPort, dstPort, payload))
			return
		}

		val cfg = _configProvider()
		val srcIpStr = formatIpv4(srcIp)
		val dstIpStr = formatIpv4(dstIp)
		if (isForbiddenRoutedEndpoint(dstIpStr, dstPort, cfg))
			return

		val natKey = "$srcIpStr:$srcPort"
		val appPkg = resolveFlowOwner(OsConstants.IPPROTO_UDP, natKey, srcIp, srcPort, dstIp, dstPort, cfg.bypassedApps)
		val isBypassed = cfg.isAppBypassed(appPkg)
		val host = DnsWire.lookupHostByIp(dstIpStr, appPkg) ?: dstIpStr

		if (!isBypassed) {
			val (isWifi, isMobile) = _transportProvider()
			if (cfg.isAppFirewalled(appPkg, isWifi, isMobile)) {
				logBlockedThrottled("$appPkg|$host|UDP_FW", host, "UDP", appPkg, "Per-App Firewall")
				return
			}

			if (_engine != null && host != dstIpStr) {
				val dv = _engine.matchDns(host, appPkg)
				if (dv.isBlocked) {
					logBlockedThrottled("$appPkg|$host|UDP_DNS", host, "UDP", appPkg, dv.summaryText())
					return
				}
			}

			val isMitmInspected = dstPort == 443 && cfg.isHttpsFiltering && _isCaReady() && appPkg.isNotEmpty() && cfg.httpsInspectedApps.contains(appPkg)
			if (isMitmInspected)
				return

			val matchedProxy = UpstreamProxy.selectProxy(cfg.proxies, appPkg, host, dstPort, cfg.bypassedApps)
			if (matchedProxy != null) {
				if (matchedProxy.type.equals("SOCKS5", ignoreCase = true) && matchedProxy.isUdpRelay) {
					val sessionKey = "$natKey|proxy:${matchedProxy.id}"
					val existingProxy = _udpSessions[sessionKey]
					if (existingProxy != null && !existingProxy.isClosed) {
						val socks5 = existingProxy.socks5 ?: return
						existingProxy.lastActiveMs = System.currentTimeMillis()
						logProxyUdpSampleThrottled(appPkg, host, matchedProxy.name)
						runCatching {
							val wrapped = UpstreamProxy.wrapSocks5UdpPayload(dstIp, dstPort, payload)
							socks5.udpSocket.send(DatagramPacket(wrapped, wrapped.size, socks5.relayAddress, socks5.relayPort))
						}
						return
					}

					val capKey = "${matchedProxy.id}|${matchedProxy.host.trim()}:${matchedProxy.port}"
					val unsupportedUntil = _proxyUdpUnsupportedUntil[capKey] ?: 0L
					if (unsupportedUntil <= System.currentTimeMillis()) {
						enqueueAsyncSocks5Udp(
							sessionKey = sessionKey,
							capKey = capKey,
							profile = matchedProxy,
							clientIp = srcIp,
							clientPort = srcPort,
							dstIp = dstIp,
							dstPort = dstPort,
							payload = payload,
							appPkg = appPkg,
							host = host,
							connectTimeoutMs = cfg.proxyConnectTimeoutMs,
						)
						return
					}
				}

				if (dstPort == 443 || matchedProxy.isBlockUdpFallback)
					return
			}
		}

		var session = _udpSessions[natKey]
		if (session == null || session.isClosed)
			session = createFullConeUdpSession(natKey, srcIp, srcPort) ?: return

		session.lastActiveMs = System.currentTimeMillis()
		runCatching {
			val dstAddr = InetAddress.getByAddress(dstIp)
			session.sock.send(DatagramPacket(payload, payload.size, dstAddr, dstPort))
		}
	}

	private fun logProxyUdpSampleThrottled(appPkg: String, host: String, proxyName: String) {
		val dedupKey = "$appPkg|$host|UDP_PROXY|$proxyName"
		val now = System.currentTimeMillis()
		val last = _blockLogDedup[dedupKey] ?: 0L
		if (now - last < 10_000L)
			return
		_blockLogDedup[dedupKey] = now
		_pushTraffic(
			TrafficSample(
				target = host,
				host = host,
				proto = "SOCKS5-UDP",
				isBlocked = false,
				isRoute = false,
				appPkg = appPkg,
				matchedRule = "Proxy: $proxyName",
			)
		)
	}

	private fun enqueueAsyncSocks5Udp(
		sessionKey: String,
		capKey: String,
		profile: ProxyProfile,
		clientIp: ByteArray,
		clientPort: Int,
		dstIp: ByteArray,
		dstPort: Int,
		payload: ByteArray,
		appPkg: String,
		host: String,
		connectTimeoutMs: Int,
	) {
		val createdPending = PendingSocks5Udp()
		val pending = _pendingSocks5Udp.putIfAbsent(sessionKey, createdPending) ?: createdPending
		synchronized(pending) {
			if (pending.queued.size < 16)
				pending.queued.add(QueuedUdpDatagram(dstIp, dstPort, payload))
		}
		if (pending !== createdPending)
			return

		val isDispatched = runCatching {
			_pool.execute {
				try {
					val session = createSocks5UdpSessionBlocking(sessionKey, capKey, profile, clientIp, clientPort, connectTimeoutMs)
					val drained = synchronized(pending) {
						val copy = ArrayList(pending.queued)
						pending.queued.clear()
						copy
					}
					if (session != null) {
						val socks5 = session.socks5 ?: return@execute
						session.lastActiveMs = System.currentTimeMillis()
						logProxyUdpSampleThrottled(appPkg, host, profile.name)
						for (dg in drained) {
							runCatching {
								val wrapped = UpstreamProxy.wrapSocks5UdpPayload(dg.dstIp, dg.dstPort, dg.payload)
								socks5.udpSocket.send(DatagramPacket(wrapped, wrapped.size, socks5.relayAddress, socks5.relayPort))
							}
						}
					} else if (!profile.isBlockUdpFallback) {
						val natKey = "${formatIpv4(clientIp)}:$clientPort"
						val direct = createFullConeUdpSession(natKey, clientIp, clientPort) ?: return@execute
						for (dg in drained) {
							if (dg.dstPort == 443)
								continue
							runCatching {
								direct.sock.send(DatagramPacket(dg.payload, dg.payload.size, InetAddress.getByAddress(dg.dstIp), dg.dstPort))
							}
						}
					}
				} finally {
					_pendingSocks5Udp.remove(sessionKey, pending)
				}
			}
			true
		}.onFailure { err ->
			AppLog.w(TAG, "L3 pool saturated: failed to dispatch SOCKS5 UDP session $sessionKey", err)
		}.getOrDefault(false)

		if (!isDispatched)
			_pendingSocks5Udp.remove(sessionKey, pending)
	}

	private fun createSocks5UdpSessionBlocking(
		sessionKey: String,
		capKey: String,
		profile: ProxyProfile,
		clientIp: ByteArray,
		clientPort: Int,
		connectTimeoutMs: Int,
	): UdpNatSession? {
		val fast = _udpSessions[sessionKey]
		if (fast != null && !fast.isClosed)
			return fast

		val now = System.currentTimeMillis()
		val unsupportedUntil = _proxyUdpUnsupportedUntil[capKey] ?: 0L
		if (unsupportedUntil > now)
			return null

		if (_udpSessions.size >= MAX_UDP_SESSIONS)
			ensureUdpCapacity()

		val socks5 = UpstreamProxy.openSocks5UdpAssociate(
			profile = profile,
			connectTimeoutMs = connectTimeoutMs,
			idleTimeoutMs = UDP_IDLE_TIMEOUT_MS.toInt(),
			protectSocket = _protectSocket,
			protectDatagram = _protectDatagram,
			resolveHost = _resolveHostIp,
		)
		if (socks5 == null) {
			_proxyUdpUnsupportedUntil[capKey] = System.currentTimeMillis() + 30_000L
			return null
		}

		val created = UdpNatSession(socks5.udpSocket, System.currentTimeMillis(), socks5)
		val prev = _udpSessions.putIfAbsent(sessionKey, created)
		if (prev != null && !prev.isClosed) {
			created.closeQuietly()
			return prev
		}
		if (prev != null)
			_udpSessions[sessionKey] = created

		val isStarted = runCatching {
			_pool.execute {
				val recvBuf = ByteArray(65_535)
				try {
					while (_isRunning && !created.isClosed) {
						val dp = DatagramPacket(recvBuf, recvBuf.size)
						try {
							socks5.udpSocket.receive(dp)
						} catch (_: SocketTimeoutException) {
							if (System.currentTimeMillis() - created.lastActiveMs >= UDP_IDLE_TIMEOUT_MS)
								break
							continue
						}
						if (dp.length <= 10)
							continue

						val unwrapped = UpstreamProxy.unwrapSocks5UdpPacket(recvBuf, dp.length) ?: continue
						created.lastActiveMs = System.currentTimeMillis()
						writeUdpToTun(unwrapped.srcIp, clientIp, unwrapped.srcPort, clientPort, unwrapped.payload)
					}
				} catch (_: Throwable) {
				} finally {
					_udpSessions.remove(sessionKey, created)
					created.closeQuietly()
				}
			}
			true
		}.getOrDefault(false)

		if (!isStarted) {
			_udpSessions.remove(sessionKey, created)
			created.closeQuietly()
			return null
		}

		return created
	}

	private fun createFullConeUdpSession(
		natKey: String,
		clientIp: ByteArray,
		clientPort: Int,
	): UdpNatSession? {
		if (_udpSessions.size >= MAX_UDP_SESSIONS)
			ensureUdpCapacity()

		synchronized(_udpSessions) {
			val existing = _udpSessions[natKey]
			if (existing != null && !existing.isClosed)
				return existing

			val dg = runCatching {
				val s = DatagramSocket()
				_protectDatagram(s)
				s.reuseAddress = true
				runCatching {
					s.receiveBufferSize = 512 * 1024
					s.sendBufferSize = 512 * 1024
				}
				s.soTimeout = UDP_IDLE_TIMEOUT_MS.toInt()
				s
			}.getOrNull() ?: return null

			val created = UdpNatSession(dg, System.currentTimeMillis())
			_udpSessions[natKey] = created

			val isStarted = runCatching {
				_pool.execute {
					val recvBuf = ByteArray(65_535)
					try {
						while (_isRunning && !dg.isClosed) {
							val dp = DatagramPacket(recvBuf, recvBuf.size)
							try {
								dg.receive(dp)
							} catch (_: SocketTimeoutException) {
								if (System.currentTimeMillis() - created.lastActiveMs >= UDP_IDLE_TIMEOUT_MS)
									break
								continue
							}
							if (dp.length <= 0)
								continue

							val peerIp = dp.address?.address ?: continue
							if (peerIp.size != 4)
								continue

							created.lastActiveMs = System.currentTimeMillis()
							val respPayload = recvBuf.copyOf(dp.length)
							writeUdpToTun(peerIp, clientIp, dp.port, clientPort, respPayload)
						}
					} catch (_: Throwable) {
					} finally {
						_udpSessions.remove(natKey, created)
						created.closeQuietly()
					}
				}
				true
			}.getOrDefault(false)

			if (!isStarted) {
				_udpSessions.remove(natKey, created)
				created.closeQuietly()
				return null
			}

			return created
		}
	}

	private fun writeUdpToTun(
		srcIp: ByteArray,
		dstIp: ByteArray,
		srcPort: Int,
		dstPort: Int,
		payload: ByteArray,
	) {
		for (frame in buildIpv4UdpFrames(srcIp, dstIp, srcPort, dstPort, payload, _tunMtu, _ipIdSeq))
			_writeTunPacket(frame)
	}

	private fun handleTcpPacket(pkt: ByteArray, ihl: Int, pktEnd: Int) {
		if (pktEnd < ihl + 20)
			return

		val srcIp = pkt.copyOfRange(12, 16)
		val dstIp = pkt.copyOfRange(16, 20)
		val srcPort = u16(pkt, ihl)
		val dstPort = u16(pkt, ihl + 2)
		val seqNum = u32(pkt, ihl + 4)
		val ackNum = u32(pkt, ihl + 8)
		val dataOff = ((pkt[ihl + 12].toInt() ushr 4) and 0x0F) * 4
		if (dataOff < 20 || pktEnd < ihl + dataOff)
			return

		val flags = pkt[ihl + 13].toInt() and 0xFF
		val rawWin = u16(pkt, ihl + 14)
		val isSyn = (flags and FLAG_SYN) != 0
		val isAck = (flags and FLAG_ACK) != 0
		val isFin = (flags and FLAG_FIN) != 0
		val isRst = (flags and FLAG_RST) != 0

		val srcIpStr = formatIpv4(srcIp)
		val dstIpStr = formatIpv4(dstIp)
		val flowKey = "$srcIpStr:$srcPort->$dstIpStr:$dstPort"

		if (isRst) {
			val existing = _tcpSessions[flowKey] ?: return
			val isSeqInWindow = synchronized(existing) {
				abs(seqDiff(seqNum, existing.clientNextSeq)) <= MAX_IN_FLIGHT_BYTES * 2
			}
			if (isSeqInWindow)
				_tcpSessions.remove(flowKey, existing).also { if (it) existing.closeQuietly() }
			return
		}

		if (isSyn && !isAck) {
			val cur = _tcpSessions[flowKey]
			if (cur != null && !cur.isClosed) {
				if (cur.initialClientSeq == seqNum) {
					val resendSynAck = synchronized(cur) { cur.synAckPacket }
					if (resendSynAck != null)
						_writeTunPacket(resendSynAck)
					return
				}
				_tcpSessions.remove(flowKey, cur)
				cur.closeQuietly()
			}

			val cfg = _configProvider()
			val isLocalDnsTcp = dstPort == 53 && dstIpStr == cfg.vpnDnsIp.trim() && _localDnsTcpHandler != null
			if (!isLocalDnsTcp && isForbiddenRoutedEndpoint(dstIpStr, dstPort, cfg)) {
				val rst = buildIpv4TcpPacket(dstIp, srcIp, dstPort, srcPort, 0L, (seqNum + 1L) and 0xFFFFFFFFL, FLAG_RST or FLAG_ACK, ByteArray(0))
				_writeTunPacket(rst)
				return
			}

			val appPkg = resolveFlowOwner(OsConstants.IPPROTO_TCP, flowKey, srcIp, srcPort, dstIp, dstPort, cfg.bypassedApps)
			val isBypassed = cfg.isAppBypassed(appPkg)
			val host = DnsWire.lookupHostByIp(dstIpStr, appPkg) ?: dstIpStr

			if (!isBypassed && !isLocalDnsTcp) {
				val (isWifi, isMobile) = _transportProvider()
				if (cfg.isAppFirewalled(appPkg, isWifi, isMobile)) {
					logBlockedThrottled("$appPkg|$host|TCP_FW", host, "TCP", appPkg, "Per-App Firewall")
					val rst = buildIpv4TcpPacket(dstIp, srcIp, dstPort, srcPort, 0L, (seqNum + 1L) and 0xFFFFFFFFL, FLAG_RST or FLAG_ACK, ByteArray(0))
					_writeTunPacket(rst)
					return
				}

				if (_engine != null && host != dstIpStr) {
					val dv = _engine.matchDns(host, appPkg)
					if (dv.isBlocked) {
						logBlockedThrottled("$appPkg|$host|TCP_DNS", host, "TCP", appPkg, dv.summaryText())
						val rst = buildIpv4TcpPacket(dstIp, srcIp, dstPort, srcPort, 0L, (seqNum + 1L) and 0xFFFFFFFFL, FLAG_RST or FLAG_ACK, ByteArray(0))
						_writeTunPacket(rst)
						return
					}
				}
			}

			if (_tcpSessions.size >= MAX_TCP_SESSIONS)
				ensureTcpCapacity()

			val matchedProxy = if (isBypassed || isLocalDnsTcp) {
				null
			} else {
				UpstreamProxy.selectProxy(cfg.proxies, appPkg, host, dstPort, cfg.bypassedApps)
			}

			if (matchedProxy != null) {
				_pushTraffic(
					TrafficSample(
						target = host,
						host = host,
						proto = matchedProxy.type.uppercase(),
						isBlocked = false,
						isRoute = false,
						appPkg = appPkg,
						matchedRule = "Proxy: ${matchedProxy.name}",
					)
				)
			}

			val parsedWinShift = parseSynWindowScale(pkt, ihl, dataOff)
			val clientShift = if (parsedWinShift >= 0) parsedWinShift else 0
			val serverShift = if (parsedWinShift >= 0) SERVER_WIN_SCALE else -1
			val initServerSeq = (System.nanoTime() xor flowKey.hashCode().toLong()) and 0x7FFFFFFFL

			val session = TcpFlowSession(
				key = flowKey,
				clientIp = srcIp,
				serverIp = dstIp,
				clientPort = srcPort,
				serverPort = dstPort,
				initialClientSeq = seqNum,
				clientNextSeq = (seqNum + 1L) and 0xFFFFFFFFL,
				serverNextSeq = initServerSeq,
				clientLastAck = (initServerSeq + 1L) and 0xFFFFFFFFL,
				clientWinShift = clientShift,
				serverWinShift = if (serverShift >= 0) serverShift else 0,
				clientWindow = rawWin.coerceAtLeast(_tcpMss * 4),
			)
			_tcpSessions[flowKey] = session

			val isDispatched = runCatching {
				_pool.execute {
					if (isLocalDnsTcp) {
						runLocalDnsTcpSession(session, appPkg, dstIp, dstPort, srcIp, srcPort, serverShift)
					} else {
						runTcpSession(
							session = session,
							matchedProxy = matchedProxy,
							host = host,
							dstIp = dstIp,
							dstIpStr = dstIpStr,
							dstPort = dstPort,
							srcIp = srcIp,
							srcPort = srcPort,
							serverWinShift = serverShift,
							connectTimeoutMs = cfg.proxyConnectTimeoutMs,
							readTimeoutMs = cfg.proxyReadTimeoutMs,
						)
					}
				}
				true
			}.getOrDefault(false)

			if (!isDispatched) {
				AppLog.w(TAG, "L3 pool saturated: dropped TCP session $flowKey")
				_tcpSessions.remove(flowKey, session)
				session.closeQuietly()
				val rst = buildIpv4TcpPacket(dstIp, srcIp, dstPort, srcPort, 0L, (seqNum + 1L) and 0xFFFFFFFFL, FLAG_RST or FLAG_ACK, ByteArray(0))
				_writeTunPacket(rst)
			}
			return
		}

		val payloadOff = ihl + dataOff
		val payloadLen = pktEnd - payloadOff
		val session = _tcpSessions[flowKey]
		if (session == null || session.isClosed) {
			// RFC 9293 section 3.5.2: send RST for segments targeting closed/evicted flows so client reconnects immediately
			val rstSeq = if (isAck) ackNum else 0L
			val rstFlags = if (isAck) FLAG_RST else (FLAG_RST or FLAG_ACK)
			val rstAck = if (isAck) 0L else ((seqNum + payloadLen.toLong() + (if (isFin) 1L else 0L)) and 0xFFFFFFFFL)
			val rst = buildIpv4TcpPacket(dstIp, srcIp, dstPort, srcPort, rstSeq, rstAck, rstFlags, ByteArray(0))
			_writeTunPacket(rst)
			return
		}
		val payload = if (payloadLen > 0) pkt.copyOfRange(payloadOff, pktEnd) else ByteArray(0)

		var ackReplyPkt: ByteArray? = null
		var fastRetransmitPkt: ByteArray? = null

		synchronized(session) {
			if (session.isClosed)
				return
			session.lastActiveMs = System.currentTimeMillis()

			if (isAck) {
				val prevWin = session.clientWindow
				val newWin = (rawWin shl session.clientWinShift).coerceAtLeast(0)
				session.clientWindow = newWin
				if (session.isConnected) {
					val adv = seqDiff(ackNum, session.clientLastAck)
					if (adv > 0) {
						session.clientLastAck = ackNum
						session.dupAckCount = 0
						val it = session.unacked.entries.iterator()
						while (it.hasNext()) {
							val seg = it.next().value
							val segEnd = (seg.seq + seg.data.size.toLong()) and 0xFFFFFFFFL
							if (seqDiff(segEnd, ackNum) <= 0)
								it.remove()
							else
								break
						}
					} else if (adv == 0 && newWin == prevWin && payload.isEmpty() && !isFin && !isSyn && session.unacked.isNotEmpty()) {
						session.dupAckCount++
						if (session.dupAckCount == 3) {
							val missing = session.unacked.values.firstOrNull()
							if (missing != null) {
								missing.sentAtMs = System.currentTimeMillis()
								fastRetransmitPkt = buildIpv4TcpPacket(
									session.serverIp,
									session.clientIp,
									session.serverPort,
									session.clientPort,
									missing.seq,
									session.clientNextSeq,
									FLAG_PSH or FLAG_ACK,
									missing.data,
								)
							}
						}
					}
					if (adv > 0 || newWin > prevWin)
						(session as Object).notifyAll()
				}
			}

			if (payload.isNotEmpty()) {
				val diff = seqDiff(seqNum, session.clientNextSeq)
				if (diff <= 0) {
					val overlap = -diff
					if (overlap < payload.size) {
						val fresh = if (overlap == 0) payload else payload.copyOfRange(overlap, payload.size)
						session.clientNextSeq = (session.clientNextSeq + fresh.size.toLong()) and 0xFFFFFFFFL
						val combined = drainOutOfOrder(session, fresh)
						session.queuedOutBytes += combined.size
						session.outQueue.offer(TcpOutItem.Data(combined))
					}
					val advWinField = computeServerWinField(session)
					session.lastAdvertisedServerWin = advWinField
					ackReplyPkt = buildIpv4TcpPacket(
						session.serverIp,
						session.clientIp,
						session.serverPort,
						session.clientPort,
						session.serverNextSeq,
						session.clientNextSeq,
						FLAG_ACK,
						ByteArray(0),
						windowSize = advWinField,
					)
				} else if (diff <= 524_288 && session.outOfOrder.size < 64) {
					session.outOfOrder[seqNum] = payload
					val advWinField = computeServerWinField(session)
					session.lastAdvertisedServerWin = advWinField
					ackReplyPkt = buildIpv4TcpPacket(
						session.serverIp,
						session.clientIp,
						session.serverPort,
						session.clientPort,
						session.serverNextSeq,
						session.clientNextSeq,
						FLAG_ACK,
						ByteArray(0),
						windowSize = advWinField,
					)
				}
			}

			if (isFin) {
				if (!session.isClientFinReceived) {
					session.isClientFinReceived = true
					session.clientNextSeq = (session.clientNextSeq + 1L) and 0xFFFFFFFFL
					session.outQueue.offer(TcpOutItem.Fin)
					(session as Object).notifyAll()
				}
				val advWinField = computeServerWinField(session)
				session.lastAdvertisedServerWin = advWinField
				ackReplyPkt = buildIpv4TcpPacket(
					session.serverIp,
					session.clientIp,
					session.serverPort,
					session.clientPort,
					session.serverNextSeq,
					session.clientNextSeq,
					FLAG_ACK,
					ByteArray(0),
					windowSize = advWinField,
				)
			}
		}

		if (ackReplyPkt != null)
			_writeTunPacket(ackReplyPkt!!)
		if (fastRetransmitPkt != null)
			_writeTunPacket(fastRetransmitPkt!!)
	}

	private fun runLocalDnsTcpSession(
		session: TcpFlowSession,
		appPkg: String,
		dstIp: ByteArray,
		dstPort: Int,
		srcIp: ByteArray,
		srcPort: Int,
		serverWinShift: Int,
	) {
		val handler = _localDnsTcpHandler ?: return
		try {
			val synAck: ByteArray
			synchronized(session) {
				val sSeq = session.serverNextSeq
				session.serverNextSeq = (sSeq + 1L) and 0xFFFFFFFFL
				session.clientLastAck = session.serverNextSeq
				session.isConnected = true
				session.lastActiveMs = System.currentTimeMillis()
				synAck = buildIpv4TcpPacket(
					dstIp,
					srcIp,
					dstPort,
					srcPort,
					sSeq,
					session.clientNextSeq,
					FLAG_SYN or FLAG_ACK,
					ByteArray(0),
					tcpMss = _tcpMss,
					winScale = serverWinShift,
					windowSize = 0xFFFF,
				)
				session.synAckPacket = synAck
			}
			_writeTunPacket(synAck)

			val acc = ByteArrayOutputStream(512)
			while (_isRunning && !session.isClosed) {
				val item = session.outQueue.poll(4000, TimeUnit.MILLISECONDS) ?: break
				when (item) {
					is TcpOutItem.Data -> {
						acc.write(item.bytes)
						val raw = acc.toByteArray()
						var off = 0
						while (off + 2 <= raw.size) {
							val msgLen = ((raw[off].toInt() and 0xFF) shl 8) or (raw[off + 1].toInt() and 0xFF)
							if (msgLen <= 0 || msgLen > 65_535)
								return
							if (off + 2 + msgLen > raw.size)
								break
							val queryPayload = raw.copyOfRange(off + 2, off + 2 + msgLen)
							off += 2 + msgLen
							val replyPayload = handler(queryPayload, appPkg) ?: continue
							val framed = ByteArray(2 + replyPayload.size)
							framed[0] = ((replyPayload.size ushr 8) and 0xFF).toByte()
							framed[1] = (replyPayload.size and 0xFF).toByte()
							System.arraycopy(replyPayload, 0, framed, 2, replyPayload.size)
							sendSegmentChunksToTun(session, dstIp, srcIp, dstPort, srcPort, framed)
						}
						if (off > 0) {
							acc.reset()
							if (off < raw.size)
								acc.write(raw, off, raw.size - off)
						}
					}
					TcpOutItem.Fin, TcpOutItem.Close -> break
				}
			}

			finishServerFinHandshake(session, dstIp, srcIp, dstPort, srcPort)
		} catch (_: Throwable) {
			if (!session.isClosed)
				sendSessionRst(session)
		} finally {
			_tcpSessions.remove(session.key, session)
			session.closeQuietly()
		}
	}

	private fun sendSegmentChunksToTun(
		session: TcpFlowSession,
		dstIp: ByteArray,
		srcIp: ByteArray,
		dstPort: Int,
		srcPort: Int,
		bytes: ByteArray,
	) {
		var pos = 0
		while (pos < bytes.size && _isRunning && !session.isClosed) {
			val slice = bytes.copyOfRange(pos, minOf(pos + _tcpMss, bytes.size))
			val pkt: ByteArray
			synchronized(session) {
				val now = System.currentTimeMillis()
				session.lastActiveMs = now
				val sSeq = session.serverNextSeq
				session.serverNextSeq = (sSeq + slice.size.toLong()) and 0xFFFFFFFFL
				session.unacked[sSeq] = SentTcpSegment(sSeq, slice, now)
				pkt = buildIpv4TcpPacket(dstIp, srcIp, dstPort, srcPort, sSeq, session.clientNextSeq, FLAG_PSH or FLAG_ACK, slice)
			}
			_writeTunPacket(pkt)
			pos += slice.size
		}
	}

	private fun runTcpSession(
		session: TcpFlowSession,
		matchedProxy: ProxyProfile?,
		host: String,
		dstIp: ByteArray,
		dstIpStr: String,
		dstPort: Int,
		srcIp: ByteArray,
		srcPort: Int,
		serverWinShift: Int,
		connectTimeoutMs: Int,
		readTimeoutMs: Int,
	) {
		val up = if (matchedProxy == null) {
			connectDirectByIp(dstIp, dstPort, connectTimeoutMs)
		} else {
			val proxyTarget = if (matchedProxy.isRemoteDns) host else dstIpStr
			UpstreamProxy.connectSocket(
				profile = matchedProxy,
				targetHost = proxyTarget,
				targetPort = dstPort,
				connectTimeoutMs = connectTimeoutMs,
				readTimeoutMs = readTimeoutMs,
				protectSocket = _protectSocket,
				resolveHost = _resolveHostIp,
			)
		}

		if (up == null || !_isRunning || session.isClosed) {
			up?.let { runCatching { it.close() } }
			_tcpSessions.remove(session.key, session)
			val rst = buildIpv4TcpPacket(dstIp, srcIp, dstPort, srcPort, 0L, session.clientNextSeq, FLAG_RST or FLAG_ACK, ByteArray(0))
			_writeTunPacket(rst)
			session.closeQuietly()
			return
		}

		val synAck: ByteArray
		synchronized(session) {
			runCatching {
				up.tcpNoDelay = true
				up.keepAlive = true
				up.soTimeout = TCP_READ_TICK_MS
			}
			session.upstream = up
			val sSeq = session.serverNextSeq
			session.serverNextSeq = (sSeq + 1L) and 0xFFFFFFFFL
			session.clientLastAck = session.serverNextSeq
			session.isConnected = true
			session.lastActiveMs = System.currentTimeMillis()
			synAck = buildIpv4TcpPacket(
				dstIp,
				srcIp,
				dstPort,
				srcPort,
				sSeq,
				session.clientNextSeq,
				FLAG_SYN or FLAG_ACK,
				ByteArray(0),
				tcpMss = _tcpMss,
				winScale = serverWinShift,
				windowSize = 0xFFFF,
			)
			session.synAckPacket = synAck
		}
		_writeTunPacket(synAck)

		// Dedicated per-session FIFO writer guarantees strict TCP segment ordering to upstream socket
		val isWriterStarted = runCatching {
			_pool.execute {
				try {
					val out = up.getOutputStream()
					while (_isRunning && !session.isClosed) {
						val item = session.outQueue.take()
						when (item) {
							is TcpOutItem.Data -> {
								out.write(item.bytes)
								if (session.outQueue.isEmpty())
									out.flush()
								var winUpdatePkt: ByteArray? = null
								synchronized(session) {
									session.lastActiveMs = System.currentTimeMillis()
									session.queuedOutBytes = (session.queuedOutBytes - item.bytes.size).coerceAtLeast(0)
									val prevWinBytes = session.lastAdvertisedServerWin shl session.serverWinShift
									val nextWinField = computeServerWinField(session)
									val nextWinBytes = nextWinField shl session.serverWinShift
									if (!session.isClosed && prevWinBytes < MAX_UPLOAD_BUF_BYTES / 2 && nextWinBytes - prevWinBytes >= 65_536) {
										session.lastAdvertisedServerWin = nextWinField
										winUpdatePkt = buildIpv4TcpPacket(
											session.serverIp,
											session.clientIp,
											session.serverPort,
											session.clientPort,
											session.serverNextSeq,
											session.clientNextSeq,
											FLAG_ACK,
											ByteArray(0),
											windowSize = nextWinField,
										)
									}
								}
								if (winUpdatePkt != null)
									_writeTunPacket(winUpdatePkt!!)
							}
							TcpOutItem.Fin -> {
								runCatching { out.flush() }
								runCatching { up.shutdownOutput() }
								break
							}
							TcpOutItem.Close -> break
						}
					}
				} catch (_: Throwable) {
					if (_tcpSessions.remove(session.key, session))
						sendSessionRst(session)
					session.closeQuietly()
				}
			}
			true
		}.getOrDefault(false)

		if (!isWriterStarted) {
			if (_tcpSessions.remove(session.key, session))
				sendSessionRst(session)
			session.closeQuietly()
			return
		}

		try {
			val inp = up.getInputStream()
			val readBuf = ByteArray(_tcpMss)
			var lastZeroWinProbeMs = 0L

			while (_isRunning && !session.isClosed) {
				var rtoPkt: ByteArray? = null
				var maxToRead = _tcpMss
				var isZeroWindowProbe = false

				synchronized(session) {
					while (_isRunning && !session.isClosed) {
						val inFlight = seqDiff(session.serverNextSeq, session.clientLastAck).coerceAtLeast(0)
						val advWin = session.clientWindow.coerceIn(0, MAX_IN_FLIGHT_BYTES)
						val avail = advWin - inFlight
						if (avail > 0) {
							maxToRead = minOf(_tcpMss, avail)
							break
						}

						val now = System.currentTimeMillis()
						val oldest = session.unacked.values.firstOrNull()
						if (oldest != null && now - oldest.sentAtMs >= TCP_RTO_MS) {
							oldest.sentAtMs = now
							rtoPkt = buildIpv4TcpPacket(
								dstIp,
								srcIp,
								dstPort,
								srcPort,
								oldest.seq,
								session.clientNextSeq,
								FLAG_PSH or FLAG_ACK,
								oldest.data,
							)
							break
						}

						// RFC 9293 section 3.8.6.1 1-byte Zero-Window Probe when peer advertises win == 0
						if (advWin == 0 && inFlight == 0 && now - lastZeroWinProbeMs >= TCP_RTO_MS) {
							lastZeroWinProbeMs = now
							maxToRead = 1
							isZeroWindowProbe = true
							break
						}

						runCatching { (session as Object).wait(40L) }
					}
				}
				if (rtoPkt != null) {
					_writeTunPacket(rtoPkt!!)
					continue
				}
				if (!_isRunning || session.isClosed)
					break

				val n = try {
					inp.read(readBuf, 0, if (isZeroWindowProbe) 1 else maxToRead)
				} catch (_: SocketTimeoutException) {
					var idleRto: ByteArray? = null
					synchronized(session) {
						val now = System.currentTimeMillis()
						val oldest = session.unacked.values.firstOrNull()
						if (oldest != null && now - oldest.sentAtMs >= TCP_RTO_MS) {
							oldest.sentAtMs = now
							idleRto = buildIpv4TcpPacket(
								dstIp,
								srcIp,
								dstPort,
								srcPort,
								oldest.seq,
								session.clientNextSeq,
								FLAG_PSH or FLAG_ACK,
								oldest.data,
							)
						}
					}
					if (idleRto != null)
						_writeTunPacket(idleRto!!)
					continue
				}

				if (n < 0)
					break
				if (n == 0)
					continue

				val chunk = readBuf.copyOf(n)
				val dataPkt: ByteArray
				synchronized(session) {
					val now = System.currentTimeMillis()
					session.lastActiveMs = now
					val sSeq = session.serverNextSeq
					session.serverNextSeq = (sSeq + n.toLong()) and 0xFFFFFFFFL
					session.unacked[sSeq] = SentTcpSegment(sSeq, chunk, now)
					val advWinField = computeServerWinField(session)
					session.lastAdvertisedServerWin = advWinField
					dataPkt = buildIpv4TcpPacket(
						dstIp,
						srcIp,
						dstPort,
						srcPort,
						sSeq,
						session.clientNextSeq,
						FLAG_PSH or FLAG_ACK,
						chunk,
						windowSize = advWinField,
					)
				}
				_writeTunPacket(dataPkt)
			}

			val drainDeadline = System.currentTimeMillis() + 1500L
			while (_isRunning && !session.isClosed && System.currentTimeMillis() < drainDeadline) {
				var isDrained = false
				var tailRetransmit: ByteArray? = null
				synchronized(session) {
					if (session.unacked.isEmpty()) {
						isDrained = true
					} else {
						val now = System.currentTimeMillis()
						val oldest = session.unacked.values.firstOrNull()
						if (oldest != null && now - oldest.sentAtMs >= TCP_RTO_MS) {
							oldest.sentAtMs = now
							tailRetransmit = buildIpv4TcpPacket(
								dstIp,
								srcIp,
								dstPort,
								srcPort,
								oldest.seq,
								session.clientNextSeq,
								FLAG_PSH or FLAG_ACK,
								oldest.data,
							)
						} else {
							runCatching { (session as Object).wait(50L) }
						}
					}
				}
				if (isDrained)
					break
				if (tailRetransmit != null)
					_writeTunPacket(tailRetransmit!!)
			}

			finishServerFinHandshake(session, dstIp, srcIp, dstPort, srcPort)
		} catch (_: Throwable) {
			if (!session.isClosed)
				sendSessionRst(session)
		} finally {
			_tcpSessions.remove(session.key, session)
			session.closeQuietly()
		}
	}

	private fun sendSessionRst(session: TcpFlowSession) {
		val sSeq: Long
		val cSeq: Long
		synchronized(session) {
			sSeq = session.serverNextSeq
			cSeq = session.clientNextSeq
		}
		val rst = buildIpv4TcpPacket(
			session.serverIp,
			session.clientIp,
			session.serverPort,
			session.clientPort,
			sSeq,
			cSeq,
			FLAG_RST or FLAG_ACK,
			ByteArray(0),
		)
		_writeTunPacket(rst)
	}

	private fun finishServerFinHandshake(
		session: TcpFlowSession,
		dstIp: ByteArray,
		srcIp: ByteArray,
		dstPort: Int,
		srcPort: Int,
	) {
		if (session.isClosed)
			return

		val finSeq: Long
		val expectedFinAck: Long
		var finPkt: ByteArray
		var lastFinSentMs = System.currentTimeMillis()

		synchronized(session) {
			finSeq = session.serverNextSeq
			expectedFinAck = (finSeq + 1L) and 0xFFFFFFFFL
			session.serverNextSeq = expectedFinAck
			finPkt = buildIpv4TcpPacket(dstIp, srcIp, dstPort, srcPort, finSeq, session.clientNextSeq, FLAG_FIN or FLAG_ACK, ByteArray(0))
		}
		_writeTunPacket(finPkt)

		val finWaitDeadline = System.currentTimeMillis() + 1200L
		while (_isRunning && !session.isClosed && System.currentTimeMillis() < finWaitDeadline) {
			var retransmitFin: ByteArray? = null
			var isDone = false
			synchronized(session) {
				val isFinAcked = seqDiff(session.clientLastAck, expectedFinAck) >= 0
				if (session.isClientFinReceived && isFinAcked) {
					isDone = true
				} else {
					val now = System.currentTimeMillis()
					if (!isFinAcked && now - lastFinSentMs >= TCP_RTO_MS) {
						lastFinSentMs = now
						retransmitFin = buildIpv4TcpPacket(dstIp, srcIp, dstPort, srcPort, finSeq, session.clientNextSeq, FLAG_FIN or FLAG_ACK, ByteArray(0))
					} else {
						val rem = (finWaitDeadline - now).coerceIn(1L, 80L)
						runCatching { (session as Object).wait(rem) }
					}
				}
			}
			if (isDone)
				break
			if (retransmitFin != null)
				_writeTunPacket(retransmitFin!!)
		}
	}

	private fun connectDirectByIp(dstIp: ByteArray, dstPort: Int, connectTimeoutMs: Int): Socket? {
		return runCatching {
			val raw = Socket()
			_protectSocket(raw)
			raw.tcpNoDelay = true
			raw.keepAlive = true
			runCatching {
				raw.receiveBufferSize = 256 * 1024
				raw.sendBufferSize = 256 * 1024
			}
			raw.connect(InetSocketAddress(InetAddress.getByAddress(dstIp), dstPort), connectTimeoutMs)
			raw
		}.getOrNull()
	}

	private fun drainOutOfOrder(session: TcpFlowSession, firstChunk: ByteArray): ByteArray {
		if (session.outOfOrder.isEmpty())
			return firstChunk

		val chunks = ArrayList<ByteArray>(4)
		chunks.add(firstChunk)
		while (session.outOfOrder.isNotEmpty()) {
			val nextBytes = session.outOfOrder.remove(session.clientNextSeq) ?: break
			chunks.add(nextBytes)
			session.clientNextSeq = (session.clientNextSeq + nextBytes.size.toLong()) and 0xFFFFFFFFL
		}
		if (chunks.size == 1)
			return firstChunk

		val merged = ByteArray(chunks.sumOf { it.size })
		var off = 0
		for (c in chunks) {
			System.arraycopy(c, 0, merged, off, c.size)
			off += c.size
		}

		return merged
	}

	private fun resolveFlowOwner(
		proto: Int,
		cacheKey: String,
		srcIp: ByteArray,
		srcPort: Int,
		dstIp: ByteArray,
		dstPort: Int,
		bypassedApps: Set<String>,
	): String {
		val now = System.currentTimeMillis()
		_uidPkgCache.get(cacheKey)?.let { hit ->
			if (hit.expiresAt > now)
				return hit.pkg
		}

		val cm = _cm ?: return ""
		val pm = _pm ?: return ""
		val pkg = runCatching {
			val srcAddr = InetSocketAddress(InetAddress.getByAddress(srcIp), srcPort)
			val dstAddr = InetSocketAddress(InetAddress.getByAddress(dstIp), dstPort)
			val uid = cm.getConnectionOwnerUid(proto, srcAddr, dstAddr)
			if (uid <= 0) {
				""
			} else {
				val pkgs = pm.getPackagesForUid(uid)
				pkgs?.firstOrNull { bypassedApps.contains(it) } ?: pkgs?.firstOrNull() ?: ""
			}
		}.getOrDefault("")

		val ttl = if (pkg.isNotEmpty()) 30_000L else 250L
		_uidPkgCache[cacheKey] = CachedFlowOwner(pkg, now + ttl)

		return pkg
	}

	private fun logBlockedThrottled(
		dedupKey: String,
		host: String,
		proto: String,
		appPkg: String,
		ruleText: String,
	) {
		val now = System.currentTimeMillis()
		val last = _blockLogDedup[dedupKey] ?: 0L
		if (now - last < 2500L)
			return

		_blockLogDedup[dedupKey] = now
		_onBlockedHit()
		_pushTraffic(
			TrafficSample(
				target = host,
				host = host,
				proto = proto,
				isBlocked = true,
				isRoute = false,
				appPkg = appPkg,
				matchedRule = ruleText,
			)
		)
	}

	private fun ensureTcpCapacity() {
		evictIdleFlows()
		if (_tcpSessions.size < MAX_TCP_SESSIONS)
			return
		val oldest = _tcpSessions.entries.minByOrNull { it.value.lastActiveMs } ?: return
		if (_tcpSessions.remove(oldest.key, oldest.value)) {
			sendSessionRst(oldest.value)
			oldest.value.closeQuietly()
		}
	}

	private fun ensureUdpCapacity() {
		evictIdleFlows()
		if (_udpSessions.size < MAX_UDP_SESSIONS)
			return
		val oldest = _udpSessions.entries.minByOrNull { it.value.lastActiveMs } ?: return
		if (_udpSessions.remove(oldest.key, oldest.value))
			oldest.value.closeQuietly()
	}

	private fun evictIdleFlows() {
		val now = System.currentTimeMillis()
		val tcpIt = _tcpSessions.entries.iterator()
		while (tcpIt.hasNext()) {
			val s = tcpIt.next().value
			val limitMs = if (s.isClientFinReceived) TCP_HALF_CLOSED_TIMEOUT_MS else TCP_IDLE_TIMEOUT_MS
			if (s.isClosed || now - s.lastActiveMs > limitMs) {
				tcpIt.remove()
				if (!s.isClosed)
					sendSessionRst(s)
				s.closeQuietly()
			}
		}

		val udpIt = _udpSessions.entries.iterator()
		while (udpIt.hasNext()) {
			val u = udpIt.next().value
			if (u.isClosed || now - u.lastActiveMs > UDP_IDLE_TIMEOUT_MS) {
				udpIt.remove()
				u.closeQuietly()
			}
		}
	}

	companion object {
		private const val TAG = "TunL3Router"
		private const val MAX_WORKER_THREADS = 384
		const val FLAG_FIN = 0x01
		const val FLAG_SYN = 0x02
		const val FLAG_RST = 0x04
		const val FLAG_PSH = 0x08
		const val FLAG_ACK = 0x10

		private const val DEFAULT_TCP_MSS = 1360
		private const val SERVER_WIN_SCALE = 7
		private const val MAX_IN_FLIGHT_BYTES = 262_144
		private const val MAX_UPLOAD_BUF_BYTES = 262_144
		private const val TCP_READ_TICK_MS = 250
		private const val TCP_RTO_MS = 300L
		private const val TCP_HALF_CLOSED_TIMEOUT_MS = 15_000L
		private const val TCP_IDLE_TIMEOUT_MS = 900_000L
		private const val UDP_IDLE_TIMEOUT_MS = 180_000L
		private const val MAX_TCP_SESSIONS = 768
		private const val MAX_UDP_SESSIONS = 384

		private fun computeServerWinField(session: TcpFlowSession): Int {
			val avail = (MAX_UPLOAD_BUF_BYTES - session.queuedOutBytes).coerceAtLeast(0)

			return (avail ushr session.serverWinShift).coerceIn(0, 0xFFFF)
		}


		internal fun buildIpv6TcpRst(srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int, seqNum: Long, ackNum: Long, flags: Int): ByteArray =
			com.renwixx.trueadblocker.net.buildIpv6TcpRst(srcIp, dstIp, srcPort, dstPort, seqNum, ackNum, flags)

		internal fun buildIpv6Unreachable(srcIp: ByteArray, dstIp: ByteArray, origPkt: ByteArray, origLen: Int): ByteArray =
			com.renwixx.trueadblocker.net.buildIpv6Unreachable(srcIp, dstIp, origPkt, origLen)

		internal fun ipv6UpperChecksum(srcIp: ByteArray, dstIp: ByteArray, nextHeader: Int, payload: ByteArray, payloadOff: Int, payloadLen: Int): Int =
			com.renwixx.trueadblocker.net.ipv6UpperChecksum(srcIp, dstIp, nextHeader, payload, payloadOff, payloadLen)

		internal fun parseSynWindowScale(pkt: ByteArray, ihl: Int, tcpHeaderLen: Int): Int =
			com.renwixx.trueadblocker.net.parseSynWindowScale(pkt, ihl, tcpHeaderLen)

		internal fun buildIpv4UdpFrames(srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray, mtu: Int, ipIdSeq: AtomicInteger): List<ByteArray> =
			com.renwixx.trueadblocker.net.buildIpv4UdpFrames(srcIp, dstIp, srcPort, dstPort, payload, mtu, ipIdSeq)

		internal fun buildIpv4TcpPacket(
			srcIp: ByteArray,
			dstIp: ByteArray,
			srcPort: Int,
			dstPort: Int,
			seqNum: Long,
			ackNum: Long,
			flags: Int,
			payload: ByteArray,
			tcpMss: Int = DEFAULT_TCP_MSS,
			winScale: Int = -1,
			windowSize: Int = 0xFFFF,
		): ByteArray = com.renwixx.trueadblocker.net.buildIpv4TcpPacket(
			srcIp, dstIp, srcPort, dstPort, seqNum, ackNum, flags, payload, tcpMss, winScale, windowSize
		)

		internal fun tcpChecksum(srcIp: ByteArray, dstIp: ByteArray, tcpSegment: ByteArray, offset: Int, length: Int): Int =
			com.renwixx.trueadblocker.net.tcpChecksum(srcIp, dstIp, tcpSegment, offset, length)

		internal fun u16(b: ByteArray, off: Int): Int = com.renwixx.trueadblocker.net.u16(b, off)
		internal fun u32(b: ByteArray, off: Int): Long = com.renwixx.trueadblocker.net.u32(b, off)
		internal fun seqDiff(a: Long, b: Long): Int = com.renwixx.trueadblocker.net.seqDiff(a, b)
	}
}

private fun <K, V> boundedMap(maxEntries: Int): MutableMap<K, V> {
	return Collections.synchronizedMap(
		object : LinkedHashMap<K, V>(64, 0.75f, true) {
			override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxEntries
		}
	)
}

private class Ipv4FragBucket(
	val createdAtMs: Long,
) {
	var header20: ByteArray? = null
	var totalPayloadLen: Int = -1
	val parts = TreeMap<Int, ByteArray>()
}

private class CachedFlowOwner(
	val pkg: String,
	val expiresAt: Long,
)

private class QueuedUdpDatagram(
	val dstIp: ByteArray,
	val dstPort: Int,
	val payload: ByteArray,
)

private class PendingSocks5Udp {
	val queued = ArrayList<QueuedUdpDatagram>(4)
}

private class UdpNatSession(
	val sock: DatagramSocket,
	@Volatile var lastActiveMs: Long,
	val socks5: Socks5UdpSession? = null,
) {
	val isClosed: Boolean
		get() = sock.isClosed || (socks5?.isClosed == true)

	fun closeQuietly() {
		socks5?.closeQuietly()
		runCatching { sock.close() }
	}
}

private sealed interface TcpOutItem {
	class Data(val bytes: ByteArray) : TcpOutItem
	data object Fin : TcpOutItem
	data object Close : TcpOutItem
}

private class SentTcpSegment(
	val seq: Long,
	val data: ByteArray,
	var sentAtMs: Long,
)

private class TcpFlowSession(
	val key: String,
	val clientIp: ByteArray,
	val serverIp: ByteArray,
	val clientPort: Int,
	val serverPort: Int,
	val initialClientSeq: Long,
	var clientNextSeq: Long,
	var serverNextSeq: Long,
	var clientLastAck: Long,
	val clientWinShift: Int,
	val serverWinShift: Int,
	var clientWindow: Int,
) {
	@Volatile
	var isClosed: Boolean = false

	@Volatile
	var isConnected: Boolean = false

	@Volatile
	var isClientFinReceived: Boolean = false

	@Volatile
	var lastActiveMs: Long = System.currentTimeMillis()

	var queuedOutBytes: Int = 0
	var lastAdvertisedServerWin: Int = 0xFFFF
	var dupAckCount: Int = 0
	var synAckPacket: ByteArray? = null
	var upstream: Socket? = null
	val outQueue = LinkedBlockingQueue<TcpOutItem>()
	val outOfOrder = HashMap<Long, ByteArray>()
	val unacked = LinkedHashMap<Long, SentTcpSegment>(64)

	fun closeQuietly() {
		if (isClosed)
			return
		isClosed = true
		outQueue.clear()
		outQueue.offer(TcpOutItem.Close)
		runCatching { upstream?.close() }
		upstream = null
		synchronized(this) {
			outOfOrder.clear()
			unacked.clear()
			runCatching { (this as Object).notifyAll() }
		}
	}
}
