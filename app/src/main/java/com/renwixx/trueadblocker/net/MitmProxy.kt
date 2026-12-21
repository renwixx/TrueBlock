package com.renwixx.trueadblocker.net

import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.system.OsConstants
import com.renwixx.trueadblocker.data.AppConfig
import com.renwixx.trueadblocker.data.AppPrefs
import com.renwixx.trueadblocker.data.ProxyProfile
import com.renwixx.trueadblocker.data.TrafficPipeline
import com.renwixx.trueadblocker.data.TrafficSample
import com.renwixx.trueadblocker.engine.PrivacySanitizer
import com.renwixx.trueadblocker.engine.RuleEngine
import com.renwixx.trueadblocker.engine.StrippedParamDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory


private class PinnedHostEntry(
	val host: String,
	var failCount: Int,
	var bypassUntilMs: Long,
)

class MitmProxy(
	private val _engine: RuleEngine,
	private val _ca: CertAuthority,
	private val _prefs: AppPrefs,
	private val _traffic: TrafficPipeline,
	private val _cm: ConnectivityManager?,
	private val _pm: PackageManager?,
	private val _protectSocket: (Socket) -> Boolean,
	private val _transportProvider: () -> Pair<Boolean, Boolean> = { false to false },
	private val _onBlockedHit: () -> Unit = {},
	private val _resolveHostIp: ((String) -> InetAddress?)? = null,
) {
	@Volatile
	private var _serverSocket: ServerSocket? = null

	@Volatile
	private var _isRunning = false

	private var _pool: ExecutorService? = null
	private val _pinnedBypassMap: MutableMap<String, PinnedHostEntry> = Collections.synchronizedMap(
		object : LinkedHashMap<String, PinnedHostEntry>(64, 0.75f, true) {
			override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PinnedHostEntry>?): Boolean = size > 1024
		}
	)

	val port: Int
		get() = _serverSocket?.localPort ?: 0

	fun pinnedHostsSnapshot(): Set<String> {
		val now = System.currentTimeMillis()
		val out = LinkedHashSet<String>()
		synchronized(_pinnedBypassMap) {
			val it = _pinnedBypassMap.values.iterator()
			while (it.hasNext()) {
				val entry = it.next()
				if (entry.bypassUntilMs > now)
					out.add(entry.host)
				else if (entry.bypassUntilMs > 0L)
					it.remove()
			}
		}

		return out
	}

	fun clearPinnedHosts() {
		_pinnedBypassMap.clear()
		_tlsRejectedApps.value = emptySet()
	}

	private fun isHostPinnedForApp(appPkg: String, host: String): Boolean {
		val key = "$appPkg|$host"
		val now = System.currentTimeMillis()
		synchronized(_pinnedBypassMap) {
			val entry = _pinnedBypassMap[key] ?: return false
			if (entry.bypassUntilMs > now)
				return true
			if (entry.bypassUntilMs > 0L)
				_pinnedBypassMap.remove(key)
		}

		return false
	}

	private fun recordTlsHandshakeFailure(appPkg: String, host: String, err: SSLException) {
		if (!_ca.status.value.isInstalledInSystem)
			return
		val msg = (err.message ?: "").lowercase()
		val isTransientIo = msg.contains("closed") ||
			msg.contains("broken pipe") ||
			msg.contains("reset") ||
			msg.contains("timed out") ||
			msg.contains("eof")
		if (isTransientIo && err !is SSLHandshakeException)
			return

		val key = "$appPkg|$host"
		val now = System.currentTimeMillis()
		synchronized(_pinnedBypassMap) {
			val entry = _pinnedBypassMap.getOrPut(key) { PinnedHostEntry(host, 0, 0L) }
			entry.failCount++
			if (entry.failCount >= 2) {
				entry.bypassUntilMs = now + PINNED_BYPASS_TTL_MS
				if (appPkg.isNotEmpty() && !_tlsRejectedApps.value.contains(appPkg))
					_tlsRejectedApps.value = _tlsRejectedApps.value + appPkg
			}
		}
	}

	private fun clearTlsHandshakeFailures(appPkg: String, host: String) {
		_pinnedBypassMap.remove("$appPkg|$host")
	}

	@Synchronized
	fun start(): Int {
		if (_isRunning && _serverSocket != null)
			return port

		val srv = ServerSocket(0, 256, InetAddress.getByName("127.0.0.1"))
		_serverSocket = srv
		_isRunning = true

		val exec = ThreadPoolExecutor(
			4,
			MAX_WORKER_THREADS,
			60L,
			TimeUnit.SECONDS,
			SynchronousQueue(),
			namedDaemonThreadFactory("tb-mitm"),
		)
		_pool = exec
		exec.execute {
			while (_isRunning) {
				val client = runCatching { srv.accept() }.getOrNull() ?: break
				val isSubmitted = runCatching {
					exec.execute {
						try {
							handleClient(client)
						} catch (e: Throwable) {
							if (e !is java.io.IOException)
								AppLog.w(TAG, "Unexpected error in MITM client handler", e)
						}
						runCatching { client.close() }
					}
					true
				}.onFailure { err ->
					AppLog.w(TAG, "MITM pool saturated: rejected connection", err)
				}.getOrDefault(false)
				if (!isSubmitted)
					runCatching { client.close() }
			}
		}

		return srv.localPort
	}

	@Synchronized
	fun stop() {
		_isRunning = false
		runCatching { _serverSocket?.close() }
		_serverSocket = null
		_pool?.shutdownNow()
		_pool = null
	}

	private fun resolveOwnerPkg(client: Socket, bypassedApps: Set<String>): String {
		val cm = _cm ?: return ""
		val pm = _pm ?: return ""
		val localPort = _serverSocket?.localPort ?: return ""
		return runCatching {
			val clientSide = InetSocketAddress("127.0.0.1", client.port)
			val serverSide = InetSocketAddress("127.0.0.1", localPort)
			val uid = cm.getConnectionOwnerUid(OsConstants.IPPROTO_TCP, clientSide, serverSide)
			if (uid <= 0)
				return ""
			val pkgs = pm.getPackagesForUid(uid) ?: return ""
			pkgs.firstOrNull { bypassedApps.contains(it) } ?: pkgs.firstOrNull() ?: ""
		}.getOrDefault("")
	}

	private fun isForbiddenTarget(host: String, targetPort: Int, cfg: AppConfig): Boolean {
		if (host.isEmpty() || targetPort !in 1..65535)
			return true
		if (host == "localhost" || host == "0.0.0.0" || host == "::1" || host == "::" || host.startsWith("127."))
			return true
		if (host == cfg.vpnClientIp.trim() || host == cfg.vpnDnsIp.trim())
			return true
		val ownPort = port
		if (ownPort > 0 && targetPort == ownPort && (host == "127.0.0.1" || host == "localhost"))
			return true

		return false
	}

	private fun handleClient(client: Socket) {
		val cfg = _prefs.state.value
		client.soTimeout = cfg.proxyReadTimeoutMs
		client.tcpNoDelay = true
		client.keepAlive = true
		val appPkg = resolveOwnerPkg(client, cfg.bypassedApps)
		val input = client.getInputStream()
		val output = BufferedOutputStream(client.getOutputStream(), 16 * 1024)

		val firstHead = readHttpHeaderBlock(input) ?: return
		if (cfg.isAppBypassed(appPkg)) {
			handleBypassedClient(client, firstHead, BufferedInputStream(input, 16 * 1024), output, cfg)
			return
		}

		if (firstHead.method.equals("CONNECT", ignoreCase = true)) {
			handleConnect(client, firstHead, appPkg, output)
		} else {
			handleHttpSession(
				clientSocket = client,
				firstReq = firstHead,
				clientIn = BufferedInputStream(input, 16 * 1024),
				clientOut = output,
				isTls = false,
				fixedHost = "",
				fixedPort = 80,
				appPkg = appPkg,
			)
		}
	}

	private fun handleBypassedClient(
		client: Socket,
		firstHead: ParsedHttpHead,
		clientIn: InputStream,
		clientOut: BufferedOutputStream,
		cfg: AppConfig,
	) {
		if (firstHead.method.equals("CONNECT", ignoreCase = true)) {
			val hp = parseHostPort(firstHead.target, 443)
			val host = RuleEngine.normalizeHost(hp.first)
			if (isForbiddenTarget(host, hp.second, cfg))
				return
			val upstream = openOutboundSocket(null, host, hp.second, cfg) ?: return
			upstream.use { up ->
				clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
				clientOut.flush()
				pipeBidirectional(client, up)
			}
			return
		}

		var currentReq: ParsedHttpHead? = firstHead
		var upstreamSock: Socket? = null
		var upIn: InputStream? = null
		var upOut: BufferedOutputStream? = null
		var upstreamKey = ""
		try {
			while (currentReq != null) {
				val req = currentReq
				val parsedTarget = extractHostAndPath(req.target, req.header("host"), "", 80, false)
				val host = parsedTarget.host
				val dstPort = parsedTarget.port
				if (isForbiddenTarget(host, dstPort, cfg))
					break

				val nextKey = "$host:$dstPort"
				if (upstreamSock == null || upstreamSock.isClosed || !upstreamSock.isConnected || upstreamKey != nextKey) {
					runCatching { upstreamSock?.close() }
					upstreamSock = openOutboundSocket(null, host, dstPort, cfg)
					upIn = upstreamSock?.getInputStream()?.let { BufferedInputStream(it, 16 * 1024) }
					upOut = upstreamSock?.getOutputStream()?.let { BufferedOutputStream(it, 16 * 1024) }
					upstreamKey = nextKey
				}

				val up = upstreamSock ?: break
				val curUpIn = upIn ?: break
				val curUpOut = upOut ?: break

				writeForwardedRequestHead(
					req = req,
					pathAndQuery = parsedTarget.pathAndQuery,
					host = host,
					port = dstPort,
					isTls = false,
					isForceGzipOnly = false,
					isForwardHttpProxy = false,
					proxyAuthHeader = "",
					upOut = curUpOut,
				)
				if (!forwardRequestBody(req, clientIn, curUpOut))
					break
				curUpOut.flush()

				var respHead = readHttpHeaderBlock(curUpIn) ?: break
				while (respHead.statusCode in 100..199 && respHead.statusCode != 101) {
					clientOut.write(respHead.rawBytes)
					clientOut.flush()
					respHead = readHttpHeaderBlock(curUpIn) ?: return
				}

				if (req.header("upgrade").equals("websocket", ignoreCase = true) && respHead.statusCode == 101) {
					clientOut.write(respHead.rawBytes)
					clientOut.flush()
					runCatching {
						client.soTimeout = 0
						up.soTimeout = 0
					}
					pipeStreamsBidirectional(clientIn, clientOut, curUpIn, curUpOut)
					break
				}

				clientOut.write(respHead.rawBytes)
				clientOut.flush()
				val isRespKeepAlive = forwardResponseBody(req.method, respHead, curUpIn, clientOut)
				clientOut.flush()

				if (!isRespKeepAlive || req.header("connection").contains("close", ignoreCase = true))
					break

				currentReq = readHttpHeaderBlock(clientIn)
			}
		} finally {
			runCatching { upstreamSock?.close() }
		}
	}

	private fun handleConnect(
		client: Socket,
		connectReq: ParsedHttpHead,
		appPkg: String,
		clientOut: BufferedOutputStream,
	) {
		val hostPort = parseHostPort(connectReq.target, 443)
		val host = RuleEngine.normalizeHost(hostPort.first)
		val dstPort = hostPort.second
		val cfg = _prefs.state.value
		if (isForbiddenTarget(host, dstPort, cfg)) {
			clientOut.write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray())
			clientOut.flush()
			return
		}

		val (isWifi, isMobile) = _transportProvider()
		if (cfg.isAppFirewalled(appPkg, isWifi, isMobile)) {
			_onBlockedHit()
			_traffic.push(
				TrafficSample(
					target = host,
					host = host,
					proto = "HTTPS",
					isBlocked = true,
					isRoute = false,
					appPkg = appPkg,
					matchedRule = "Per-App Firewall",
				)
			)
			clientOut.write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray())
			clientOut.flush()
			return
		}

		val domainVerdict = _engine.matchDns(host, appPkg)
		if (domainVerdict.isBlocked) {
			_onBlockedHit()
			_traffic.push(
				TrafficSample(
					target = host,
					host = host,
					proto = "HTTPS",
					isBlocked = true,
					isRoute = false,
					appPkg = appPkg,
					matchedRule = domainVerdict.summaryText(),
				)
			)
			clientOut.write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray())
			clientOut.flush()
			return
		}

		val isAppSelected = appPkg.isNotEmpty() && cfg.httpsInspectedApps.contains(appPkg)
		val isShouldMitm = cfg.isHttpsFiltering &&
			_ca.isReady &&
			dstPort == 443 &&
			isAppSelected &&
			!isHostPinnedForApp(appPkg, host)

		if (!isShouldMitm) {
			val matchedProxy = UpstreamProxy.selectProxy(cfg.proxies, appPkg, host, dstPort, cfg.bypassedApps)
			val ruleLabel = if (matchedProxy != null) "Proxy: ${matchedProxy.name}" else domainVerdict.summaryText()
			_traffic.push(
				TrafficSample(
					target = host,
					host = host,
					proto = "HTTPS",
					isBlocked = false,
					isRoute = false,
					appPkg = appPkg,
					matchedRule = ruleLabel,
				)
			)
			val upstream = openOutboundSocket(matchedProxy, host, dstPort, cfg) ?: return
			upstream.use { up ->
				clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
				clientOut.flush()
				pipeBidirectional(client, up)
			}
			return
		}

		clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
		clientOut.flush()

		val sslCtx = runCatching { _ca.sslContextForHost(host, cfg.leafCertValidityDays) }
			.onFailure { err -> AppLog.w(TAG, "Failed to build TLS context for $host", err) }
			.getOrNull() ?: return
		val tlsServer = sslCtx.socketFactory.createSocket(
			client,
			host,
			client.port,
			true,
		) as SSLSocket

		tlsServer.useClientMode = false
		tlsServer.sslParameters = tlsServer.sslParameters.apply {
			applicationProtocols = arrayOf("http/1.1")
		}

		try {
			tlsServer.startHandshake()
			clearTlsHandshakeFailures(appPkg, host)
		} catch (sslErr: SSLException) {
			recordTlsHandshakeFailure(appPkg, host, sslErr)
			return
		}

		val tlsIn = BufferedInputStream(tlsServer.inputStream, 16 * 1024)
		val tlsOut = BufferedOutputStream(tlsServer.outputStream, 16 * 1024)
		val firstInner = readHttpHeaderBlock(tlsIn) ?: return

		handleHttpSession(
			clientSocket = tlsServer,
			firstReq = firstInner,
			clientIn = tlsIn,
			clientOut = tlsOut,
			isTls = true,
			fixedHost = host,
			fixedPort = dstPort,
			appPkg = appPkg,
		)
	}

	private fun handleHttpSession(
		clientSocket: Socket,
		firstReq: ParsedHttpHead,
		clientIn: InputStream,
		clientOut: BufferedOutputStream,
		isTls: Boolean,
		fixedHost: String,
		fixedPort: Int,
		appPkg: String,
	) {
		var currentReq: ParsedHttpHead? = firstReq
		var upstreamSock: Socket? = null
		var upIn: InputStream? = null
		var upOut: BufferedOutputStream? = null
		var upstreamKey = ""
		var isUpstreamForwardHttpProxy = false

		try {
			while (currentReq != null) {
				val req = currentReq
				val hostHeader = req.header("host")
				val parsedTarget = extractHostAndPath(req.target, hostHeader, fixedHost, fixedPort, isTls)
				val host = parsedTarget.host
				val dstPort = parsedTarget.port
				val rawPathAndQuery = parsedTarget.pathAndQuery
				val cfg = _prefs.state.value
				if (isForbiddenTarget(host, dstPort, cfg))
					break

				val (isWifi, isMobile) = _transportProvider()
				val isWs = req.header("upgrade").equals("websocket", ignoreCase = true)
				val scheme = when {
					isWs && isTls -> "wss"
					isWs -> "ws"
					isTls -> "https"
					else -> "http"
				}
				val protoLabel = scheme.uppercase()

				if (cfg.isAppFirewalled(appPkg, isWifi, isMobile)) {
					_onBlockedHit()
					_traffic.push(
						TrafficSample(
							target = host,
							host = host,
							proto = protoLabel,
							isBlocked = true,
							isRoute = false,
							appPkg = appPkg,
							matchedRule = "Per-App Firewall",
						)
					)
					clientOut.write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray())
					clientOut.flush()
					break
				}

				val fullUrl = "$scheme://$host$rawPathAndQuery"
				val reqTypeMask = RuleEngine.classifyRequestTypeMask(
					method = req.method,
					pathAndQuery = rawPathAndQuery,
					acceptHeader = req.header("accept"),
					secDest = req.header("sec-fetch-dest"),
					isWebSocket = isWs,
				)
				val isThirdParty = detectIsThirdParty(req, host)
				val verdict = _engine.matchUrl(fullUrl, host, rawPathAndQuery, isWs, reqTypeMask, isThirdParty, appPkg = appPkg)

				var effectivePath = rawPathAndQuery
				var sanitizedNote = ""
				var removedParams: List<String> = emptyList()
				var removedParamDetails: List<StrippedParamDetail> = emptyList()
				if (
					!verdict.isBlocked &&
					!isWs &&
					cfg.isRemoveTrackParams &&
					!cfg.isTrackParamDisabledForHost(host) &&
					rawPathAndQuery.contains('?')
				) {
					val san = PrivacySanitizer.sanitizePathAndQuery(
						pathAndQuery = rawPathAndQuery,
						userRulesText = cfg.trackedParamRules,
						extraExactParams = _engine.listRemoveParams(),
						excludedParams = cfg.excludedTrackParamsForHost(host),
					)
					if (san.removedParams.isNotEmpty()) {
						effectivePath = san.cleanedPathAndQuery
						removedParams = san.removedParams
						removedParamDetails = san.removedDetails
						_traffic.pushRemovedParams(host, san.removedParams)
						sanitizedNote = "Stripped: ${san.removedParams.joinToString(", ")}"
					}
				}

				val matchedProxy = if (!verdict.isBlocked) UpstreamProxy.selectProxy(cfg.proxies, appPkg, host, dstPort, cfg.bypassedApps) else null
				val ruleInfo = when {
					verdict.summaryText().isNotEmpty() -> verdict.summaryText()
					matchedProxy != null && sanitizedNote.isNotEmpty() -> "Proxy: ${matchedProxy.name} • $sanitizedNote"
					matchedProxy != null -> "Proxy: ${matchedProxy.name}"
					else -> sanitizedNote
				}

				val logTarget = if (effectivePath == "/" || effectivePath.isEmpty()) host else "$host${effectivePath.take(320)}"
				val isRouteTarget = effectivePath.length > 1 || rawPathAndQuery.length > 1
				if (verdict.isBlocked) {
					_onBlockedHit()
					val (blkCat, blkExt) = classifyResponseType(
						pathAndQuery = effectivePath,
						contentTypeHeader = "",
						contentDisposition = "",
						secDest = req.header("sec-fetch-dest"),
						acceptHeader = req.header("accept"),
					)
					_traffic.push(
						TrafficSample(
							target = logTarget,
							host = host,
							proto = protoLabel,
							isBlocked = true,
							isRoute = isRouteTarget,
							appPkg = appPkg,
							matchedRule = ruleInfo,
							contentType = blkCat,
							fileExt = blkExt,
						)
					)
					if (isWs) {
						writeNoopWebSocketTermination(req, clientOut)
						break
					}
					val isDrained = drainSmallRequestBodyIfPresent(req, clientIn)
					writeNoopHttpStub(req, rawPathAndQuery, isKeepAlive = isDrained, out = clientOut)
					if (!isDrained)
						break
					currentReq = readHttpHeaderBlock(clientIn)
					continue
				}

				val nextKey = if (!isTls && matchedProxy != null && matchedProxy.type.equals("HTTP", ignoreCase = true) && isUpstreamForwardHttpProxy) {
					"fwd_http:${matchedProxy.id}"
				} else {
					"$host:$dstPort:${matchedProxy?.id ?: "direct"}"
				}

				var isReusedSocket = true
				if (upstreamSock == null || upstreamSock.isClosed || !upstreamSock.isConnected || upstreamKey != nextKey) {
					runCatching { upstreamSock?.close() }
					isUpstreamForwardHttpProxy = false
					upstreamSock = if (isTls) {
						openUpstreamTlsSocket(matchedProxy, host, dstPort, cfg)
					} else {
						val tunneled = openOutboundSocket(matchedProxy, host, dstPort, cfg)
						if (tunneled != null) {
							tunneled
						} else if (matchedProxy != null && matchedProxy.type.equals("HTTP", ignoreCase = true) && !isWs) {
							isUpstreamForwardHttpProxy = true
							UpstreamProxy.openRawHttpProxyServerSocket(
								profile = matchedProxy,
								connectTimeoutMs = cfg.proxyConnectTimeoutMs,
								readTimeoutMs = cfg.proxyReadTimeoutMs,
								protectSocket = _protectSocket,
								resolveHost = _resolveHostIp,
							)
						} else {
							null
						}
					}
					upIn = upstreamSock?.getInputStream()?.let { BufferedInputStream(it, 16 * 1024) }
					upOut = upstreamSock?.getOutputStream()?.let { BufferedOutputStream(it, 16 * 1024) }
					upstreamKey = if (isUpstreamForwardHttpProxy && matchedProxy != null) "fwd_http:${matchedProxy.id}" else "$host:$dstPort:${matchedProxy?.id ?: "direct"}"
					isReusedSocket = false
				}

				var up = upstreamSock ?: break
				var curUpIn = upIn ?: break
				var curUpOut = upOut ?: break

				val cosmeticPlan = if (
					cfg.isCosmeticFiltering &&
					!isWs &&
					req.method.equals("GET", ignoreCase = true) &&
					isLikelyHtmlNavigation(req)
				) {
					_engine.cosmeticPlanForHost(
						rawHost = host,
						maxGeneric = cfg.maxGenericCosmeticSelectors,
						customCss = cfg.customCosmeticCss,
						disabledDomains = cfg.cosmeticDisabledDomains,
						genericDisabledDomains = cfg.cosmeticGenericDisabledDomains,
						userSelectorExceptions = cfg.cosmeticSelectorExceptions,
						userDomainSelectors = cfg.customDomainCosmeticSelectors,
					)
				} else {
					null
				}
				val cosmeticCss = cosmeticPlan?.compiledCss.orEmpty()
				val cosmeticTailCss = cosmeticPlan?.domainAndCustomCss.orEmpty()

				val isForceGzip = cosmeticCss.isNotEmpty() && clientAcceptsGzip(req)
				val isStripAeForCosmetic = cosmeticCss.isNotEmpty() && !isForceGzip
				val isStripCondCache = cosmeticCss.isNotEmpty()
				val proxyAuthVal = if (isUpstreamForwardHttpProxy && matchedProxy != null) UpstreamProxy.buildBasicProxyAuthHeader(matchedProxy) else ""

				writeForwardedRequestHead(
					req = req,
					pathAndQuery = effectivePath,
					host = host,
					port = dstPort,
					isTls = isTls,
					isForceGzipOnly = isForceGzip,
					isStripAcceptEncoding = isStripAeForCosmetic,
					isStripConditionalCache = isStripCondCache,
					isForwardHttpProxy = isUpstreamForwardHttpProxy,
					proxyAuthHeader = proxyAuthVal,
					upOut = curUpOut,
				)
				if (!forwardRequestBody(req, clientIn, curUpOut))
					break
				curUpOut.flush()

				var respHead = readHttpHeaderBlock(curUpIn)
				val isRetryableNoBody = isReusedSocket &&
					respHead == null &&
					(req.method.equals("GET", ignoreCase = true) || req.method.equals("HEAD", ignoreCase = true)) &&
					(req.header("content-length").toLongOrNull() ?: 0L) == 0L &&
					!req.header("transfer-encoding").contains("chunked", ignoreCase = true)

				if (isRetryableNoBody) {
					runCatching { upstreamSock?.close() }
					isUpstreamForwardHttpProxy = false
					upstreamSock = if (isTls) {
						openUpstreamTlsSocket(matchedProxy, host, dstPort, cfg)
					} else {
						val tunneled = openOutboundSocket(matchedProxy, host, dstPort, cfg)
						if (tunneled != null) {
							tunneled
						} else if (matchedProxy != null && matchedProxy.type.equals("HTTP", ignoreCase = true) && !isWs) {
							isUpstreamForwardHttpProxy = true
							UpstreamProxy.openRawHttpProxyServerSocket(
								profile = matchedProxy,
								connectTimeoutMs = cfg.proxyConnectTimeoutMs,
								readTimeoutMs = cfg.proxyReadTimeoutMs,
								protectSocket = _protectSocket,
								resolveHost = _resolveHostIp,
							)
						} else {
							null
						}
					}
					up = upstreamSock ?: break
					curUpIn = up.getInputStream().let { BufferedInputStream(it, 16 * 1024) }.also { upIn = it }
					curUpOut = up.getOutputStream().let { BufferedOutputStream(it, 16 * 1024) }.also { upOut = it }
					val retryProxyAuth = if (isUpstreamForwardHttpProxy && matchedProxy != null) UpstreamProxy.buildBasicProxyAuthHeader(matchedProxy) else ""
					writeForwardedRequestHead(
						req = req,
						pathAndQuery = effectivePath,
						host = host,
						port = dstPort,
						isTls = isTls,
						isForceGzipOnly = isForceGzip,
						isStripAcceptEncoding = isStripAeForCosmetic,
						isStripConditionalCache = isStripCondCache,
						isForwardHttpProxy = isUpstreamForwardHttpProxy,
						proxyAuthHeader = retryProxyAuth,
						upOut = curUpOut,
					)
					curUpOut.flush()
					respHead = readHttpHeaderBlock(curUpIn)
				}

				while (respHead != null && respHead.statusCode in 100..199 && respHead.statusCode != 101) {
					clientOut.write(respHead.rawBytes)
					clientOut.flush()
					respHead = readHttpHeaderBlock(curUpIn)
				}

				val finalResp = respHead
				if (finalResp == null) {
					val (fallbackCat, fallbackExt) = classifyResponseType(
						pathAndQuery = effectivePath,
						contentTypeHeader = "",
						contentDisposition = "",
						secDest = req.header("sec-fetch-dest"),
						acceptHeader = req.header("accept"),
					)
					_traffic.push(
						TrafficSample(
							target = logTarget,
							host = host,
							proto = protoLabel,
							isBlocked = false,
							isRoute = isRouteTarget,
							appPkg = appPkg,
							matchedRule = ruleInfo,
							contentType = fallbackCat,
							fileExt = fallbackExt,
						)
					)
					break
				}

				val (respCat, respExt) = classifyResponseType(
					pathAndQuery = effectivePath,
					contentTypeHeader = finalResp.header("content-type"),
					contentDisposition = finalResp.header("content-disposition"),
					secDest = req.header("sec-fetch-dest"),
					acceptHeader = req.header("accept"),
				)

				if (isWs && finalResp.statusCode == 101) {
					_traffic.push(
						TrafficSample(
							target = logTarget,
							host = host,
							proto = protoLabel,
							isBlocked = false,
							isRoute = isRouteTarget,
							appPkg = appPkg,
							matchedRule = ruleInfo,
							contentType = respCat,
							fileExt = respExt,
							isModified = removedParams.isNotEmpty(),
						)
					)
					clientOut.write(finalResp.rawBytes)
					clientOut.flush()
					runCatching {
						clientSocket.soTimeout = 0
						up.soTimeout = 0
					}
					pipeStreamsBidirectional(clientIn, clientOut, curUpIn, curUpOut)
					break
				}

				val injectOutcome = if (cosmeticCss.isNotEmpty() && isEligibleHtmlResponse(finalResp)) {
					forwardAndInjectHtmlResponse(finalResp, cosmeticCss, cosmeticTailCss, curUpIn, clientOut)
				} else {
					clientOut.write(finalResp.rawBytes)
					clientOut.flush()
					HtmlForwardOutcome(
						isKeepAlive = forwardResponseBody(req.method, finalResp, curUpIn, clientOut),
						isInjected = false,
						originalHtml = "",
					)
				}
				clientOut.flush()

				val isModifiedReq = injectOutcome.isInjected || removedParams.isNotEmpty()
				val finalRuleInfo = if (injectOutcome.isInjected && cosmeticPlan != null) {
					val domSelCount = cosmeticPlan.activeDomainSelectors.size + cosmeticPlan.activeCustomDomainSelectors.size
					val cssSummary = buildString {
						append("HTML/CSS: ")
						if (domSelCount > 0)
							append(domSelCount).append(" site")
						if (cosmeticPlan.activeGenericSelectors.isNotEmpty()) {
							if (domSelCount > 0) append(" + ")
							append(cosmeticPlan.activeGenericSelectors.size).append(" generic")
						}
						if (cosmeticPlan.customCss.isNotEmpty()) {
							if (domSelCount > 0 || cosmeticPlan.activeGenericSelectors.isNotEmpty()) append(" + ")
							append("custom CSS")
						}
					}
					if (ruleInfo.isNotEmpty()) "$cssSummary • $ruleInfo" else cssSummary
				} else {
					ruleInfo
				}

				if (isModifiedReq) {
					HtmlModificationStore.record(
						target = logTarget,
						host = host,
						url = fullUrl,
						originalHtml = injectOutcome.originalHtml,
						domainSelectors = cosmeticPlan?.let { it.activeDomainSelectors + it.activeCustomDomainSelectors }.orEmpty(),
						genericSelectors = cosmeticPlan?.activeGenericSelectors.orEmpty(),
						removedParams = removedParams,
						removedParamDetails = removedParamDetails,
						isCustomCssApplied = cosmeticPlan?.customCss?.isNotEmpty() == true,
					)
				}

				_traffic.push(
					TrafficSample(
						target = logTarget,
						host = host,
						proto = protoLabel,
						isBlocked = false,
						isRoute = isRouteTarget,
						appPkg = appPkg,
						matchedRule = finalRuleInfo,
						contentType = respCat,
						fileExt = respExt,
						isModified = isModifiedReq,
					)
				)

				val isRespKeepAlive = injectOutcome.isKeepAlive

				val clientConn = req.header("connection")
				val isClientClose = clientConn.contains("close", ignoreCase = true)
				if (!isRespKeepAlive || isClientClose)
					break

				currentReq = readHttpHeaderBlock(clientIn)
			}
		} finally {
			runCatching { upstreamSock?.close() }
		}
	}

	private fun openOutboundSocket(
		proxy: ProxyProfile?,
		host: String,
		port: Int,
		cfg: AppConfig,
	): Socket? {
		return UpstreamProxy.connectSocket(
			profile = proxy,
			targetHost = host,
			targetPort = port,
			connectTimeoutMs = cfg.proxyConnectTimeoutMs,
			readTimeoutMs = cfg.proxyReadTimeoutMs,
			protectSocket = _protectSocket,
			resolveHost = _resolveHostIp,
		)
	}

	private fun openUpstreamTlsSocket(
		proxy: ProxyProfile?,
		host: String,
		port: Int,
		cfg: AppConfig,
	): SSLSocket? {
		val plain = openOutboundSocket(proxy, host, port, cfg) ?: return null
		return try {
			val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
			val ssl = factory.createSocket(plain, host, port, true) as SSLSocket
			ssl.sslParameters = ssl.sslParameters.apply {
				endpointIdentificationAlgorithm = "HTTPS"
				if (!CertAuthority.isIpLiteral(host)) {
					runCatching { SNIHostName(host) }.getOrNull()?.let { sni ->
						serverNames = listOf(sni)
					}
				}
				applicationProtocols = arrayOf("http/1.1")
			}
			ssl.startHandshake()
			ssl
		} catch (_: Throwable) {
			runCatching { plain.close() }
			null
		}
	}

	private fun pipeBidirectional(a: Socket, b: Socket) {
		val pool = _pool ?: return
		runCatching {
			a.soTimeout = TUNNEL_IDLE_TIMEOUT_MS
			a.keepAlive = true
			b.soTimeout = TUNNEL_IDLE_TIMEOUT_MS
			b.keepAlive = true
		}
		val future = runCatching {
			pool.submit {
				runCatching {
					a.getInputStream().copyTo(b.getOutputStream(), 16 * 1024)
					b.shutdownOutput()
				}
			}
		}.getOrNull() ?: return

		runCatching {
			b.getInputStream().copyTo(a.getOutputStream(), 16 * 1024)
			a.shutdownOutput()
		}
		runCatching { future.get() }
	}

	private fun pipeStreamsBidirectional(
		clientIn: InputStream,
		clientOut: OutputStream,
		upIn: InputStream,
		upOut: OutputStream,
	) {
		val pool = _pool ?: return
		val f = runCatching {
			pool.submit {
				runCatching {
					val buf = ByteArray(8192)
					while (true) {
						val n = clientIn.read(buf)
						if (n <= 0)
							break
						upOut.write(buf, 0, n)
						upOut.flush()
					}
				}
			}
		}.getOrNull() ?: return

		runCatching {
			val buf = ByteArray(8192)
			while (true) {
				val n = upIn.read(buf)
				if (n <= 0)
					break
				clientOut.write(buf, 0, n)
				clientOut.flush()
			}
		}
		runCatching { f.cancel(true) }
	}

	companion object {
		private const val TAG = "MitmProxy"
		private const val MAX_WORKER_THREADS = 256
		private val _tlsRejectedApps = MutableStateFlow<Set<String>>(emptySet())
		val tlsRejectedApps: StateFlow<Set<String>> = _tlsRejectedApps.asStateFlow()


		private const val TUNNEL_IDLE_TIMEOUT_MS = 300_000
		private const val PINNED_BYPASS_TTL_MS = 6L * 3_600_000L


		fun classifyResponseType(
			pathAndQuery: String,
			contentTypeHeader: String,
			contentDisposition: String = "",
			secDest: String = "",
			acceptHeader: String = "",
		): Pair<String, String> = com.renwixx.trueadblocker.net.classifyResponseType(
			pathAndQuery, contentTypeHeader, contentDisposition, secDest, acceptHeader
		)

		fun computeWebSocketAccept(secWebSocketKey: String): String =
			com.renwixx.trueadblocker.net.computeWebSocketAccept(secWebSocketKey)

		fun selectNoopStub(method: String, pathAndQuery: String, acceptHeader: String, secDest: String): Pair<String, ByteArray>? =
			com.renwixx.trueadblocker.net.selectNoopStub(method, pathAndQuery, acceptHeader, secDest)
	}
}
