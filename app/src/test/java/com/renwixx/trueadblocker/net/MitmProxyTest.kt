package com.renwixx.trueadblocker.net

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.renwixx.trueadblocker.data.AppDatabase
import com.renwixx.trueadblocker.data.AppPrefs
import com.renwixx.trueadblocker.data.TrafficPipeline
import com.renwixx.trueadblocker.engine.RuleEngine
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class MitmProxyTest {
	private lateinit var ctx: Context
	private lateinit var db: AppDatabase
	private lateinit var prefs: AppPrefs
	private lateinit var engine: RuleEngine
	private lateinit var ca: CertAuthority
	private lateinit var traffic: TrafficPipeline

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
		ctx.getSharedPreferences("true_adblocker_prefs", Context.MODE_PRIVATE).edit().clear().commit()
		db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
			.allowMainThreadQueries()
			.build()
		prefs = AppPrefs(ctx)
		engine = RuleEngine(ctx, db)
		ca = CertAuthority(ctx, isAutoLoad = false)
		traffic = TrafficPipeline(db.trafficDao(), db.trackerParamDao(), prefs)
	}

	@After
	fun tearDown() {
		val field = TrafficPipeline::class.java.getDeclaredField("_scope")
		field.isAccessible = true
		(field.get(traffic) as CoroutineScope).cancel()
		db.close()
	}

	@Test
	fun handleHttpRequest_blockedScriptAndImageRoutes_returnNoopStubsWithoutContactingUpstream() = runBlocking {
		// Given
		engine.importLocalListFile(
			"mitm_test",
			"MITM Test",
			"""
				||site.example.test/ads/sdk.js
				||site.example.test/ads/pixel.png
			""".trimIndent(),
		)
		val blockedHits = AtomicInteger(0)
		val proxy = createProxy(blockedHits)
		val proxyPort = proxy.start()

		try {
			// When
			val actualJsResp = sendRawHttp(
				proxyPort,
				"GET http://site.example.test:18080/ads/sdk.js HTTP/1.1\r\nHost: site.example.test:18080\r\nConnection: close\r\n\r\n",
			)
			val actualImgResp = sendRawHttp(
				proxyPort,
				"GET http://site.example.test:18080/ads/pixel.png HTTP/1.1\r\nHost: site.example.test:18080\r\nConnection: close\r\n\r\n",
			)

			// Then
			assertTrue(actualJsResp.startsWith("HTTP/1.1 200 OK"))
			assertTrue(actualJsResp.contains("application/javascript"))
			assertTrue(actualJsResp.contains("Content-Length: 0"))
			assertTrue(actualImgResp.startsWith("HTTP/1.1 200 OK"))
			assertTrue(actualImgResp.contains("Content-Type: image/gif"))
			assertTrue(actualImgResp.contains("Content-Length: 42"))
			assertTrue(actualImgResp.contains("GIF89a"))
			assertEquals(2, blockedHits.get())
		} finally {
			proxy.stop()
		}
	}

	@Test
	fun handleHttpRequest_allowedGzipHtmlWithTrackingParams_stripsParamsAndInjectsCosmeticCss() = runBlocking {
		// Given
		engine.importLocalListFile("mitm_cos", "MITM Cos", "site.example.test##.ad-box\n")
		prefs.update { it.copy(isHttpsFiltering = false, isRemoveTrackParams = true, isCosmeticFiltering = true) }
		val capturedReqLine = StringBuilder()
		val upstreamSrv = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
		val upPort = upstreamSrv.localPort
		val upThread = Thread {
			upstreamSrv.use { srv ->
				srv.soTimeout = 4000
				srv.accept().use { sock ->
					val buf = ByteArray(4096)
					val n = sock.getInputStream().read(buf)
					val reqLine = String(buf, 0, n, Charsets.ISO_8859_1).substringBefore("\r\n")
					synchronized(capturedReqLine) { capturedReqLine.append(reqLine) }
					val html = "<html><head><title>Hi</title></head><body><div class=\"ad-box\">Ad</div></body></html>"
					val gz = ByteArrayOutputStream().use { bos ->
						GZIPOutputStream(bos).use { it.write(html.toByteArray(Charsets.UTF_8)) }
						bos.toByteArray()
					}
					val hdr = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: gzip\r\nContent-Length: ${gz.size}\r\nConnection: close\r\n\r\n"
					sock.getOutputStream().write(hdr.toByteArray(Charsets.ISO_8859_1))
					sock.getOutputStream().write(gz)
					sock.getOutputStream().flush()
				}
			}
		}.apply { isDaemon = true; start() }

		val proxy = createProxy()
		val proxyPort = proxy.start()

		try {
			// When
			val actualResp = sendRawHttp(
				proxyPort,
				"GET http://site.example.test:$upPort/page?id=7&utm_source=ads&fbclid=xyz HTTP/1.1\r\n" +
					"Host: site.example.test:$upPort\r\nAccept: text/html\r\nAccept-Encoding: gzip\r\nConnection: close\r\n\r\n",
			)

			// Then
			assertTrue(actualResp.startsWith("HTTP/1.1 200 OK"))
			assertTrue(actualResp.contains("<style id=\"tb-cosmetic\">.ad-box{display:none!important}</style></head>"))
			assertFalse(actualResp.contains("Content-Encoding: gzip"))
			assertEquals("GET /page?id=7 HTTP/1.1", synchronized(capturedReqLine) { capturedReqLine.toString() })
		} finally {
			proxy.stop()
			runCatching { upstreamSrv.close() }
			upThread.join(1500)
		}
	}

	@Test
	fun handleConnect_blockedDomainLoopbackAndAllowedTunnel_enforcesPolicyAndRelaysBytes() = runBlocking {
		// Given
		engine.importLocalListFile("mitm_connect", "MITM Connect", "||blocked.domain.test^\n")
		prefs.update { it.copy(isHttpsFiltering = false) }
		val upstreamSrv = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
		val upPort = upstreamSrv.localPort
		val upThread = Thread {
			upstreamSrv.use { srv ->
				srv.soTimeout = 4000
				srv.accept().use { sock ->
					val buf = ByteArray(64)
					val n = sock.getInputStream().read(buf)
					if (n > 0 && String(buf, 0, n, Charsets.US_ASCII).contains("TUNNEL_PING")) {
						sock.getOutputStream().write("TUNNEL_PONG".toByteArray(Charsets.US_ASCII))
						sock.getOutputStream().flush()
					}
				}
			}
		}.apply { isDaemon = true; start() }

		val proxy = createProxy()
		val proxyPort = proxy.start()

		try {
			// When
			val actualBlockedResp = sendRawHttp(proxyPort, "CONNECT blocked.domain.test:443 HTTP/1.1\r\nHost: blocked.domain.test:443\r\n\r\n")
			val actualLoopbackResp = sendRawHttp(proxyPort, "CONNECT 127.0.0.1:$upPort HTTP/1.1\r\nHost: 127.0.0.1:$upPort\r\n\r\n")
			var actualTunnelHead = ""
			var actualTunnelBody = ""
			Socket("127.0.0.1", proxyPort).use { s ->
				s.soTimeout = 3000
				val out = s.getOutputStream()
				val inp = s.getInputStream()
				out.write("CONNECT tunnel.example.test:$upPort HTTP/1.1\r\nHost: tunnel.example.test:$upPort\r\n\r\n".toByteArray())
				out.flush()
				val headBuf = ByteArray(128)
				val hn = inp.read(headBuf)
				actualTunnelHead = String(headBuf, 0, hn, Charsets.ISO_8859_1)
				out.write("TUNNEL_PING\r\n".toByteArray(Charsets.US_ASCII))
				out.flush()
				val bodyBuf = ByteArray(32)
				val rn = inp.read(bodyBuf)
				actualTunnelBody = String(bodyBuf, 0, rn, Charsets.US_ASCII)
			}

			// Then
			assertTrue(actualBlockedResp.startsWith("HTTP/1.1 403 Forbidden"))
			assertTrue(actualLoopbackResp.startsWith("HTTP/1.1 403 Forbidden"))
			assertTrue(actualTunnelHead.startsWith("HTTP/1.1 200 Connection Established"))
			assertEquals("TUNNEL_PONG", actualTunnelBody)
			assertTrue(proxy.pinnedHostsSnapshot().isEmpty())
			proxy.clearPinnedHosts()
		} finally {
			proxy.stop()
			runCatching { upstreamSrv.close() }
			upThread.join(1500)
		}
	}

	@Test
	fun handleHttpRequest_customDomainSelectorsWithStrictCspAndValidators_relaxesCspDisablesCacheAndInjectsHeadAndTail() = runBlocking {
		// Given
		prefs.update {
			it.copy(
				isHttpsFiltering = false,
				isCosmeticFiltering = true,
				customDomainCosmeticSelectors = mapOf(
					"example.test" to setOf(".open-app-pill", "shreddit-comments-page-ad"),
				),
			)
		}
		val receivedReqHeaders = StringBuilder()
		val upstreamSrv = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
		val upPort = upstreamSrv.localPort
		val upThread = Thread {
			upstreamSrv.use { srv ->
				srv.soTimeout = 4000
				srv.accept().use { sock ->
					val buf = ByteArray(4096)
					val n = sock.getInputStream().read(buf)
					synchronized(receivedReqHeaders) { receivedReqHeaders.append(String(buf, 0, n, Charsets.ISO_8859_1)) }
					val html = "<html><head><title>R</title></head><body><button class=\"open-app-pill\">Open</button><shreddit-comments-page-ad></shreddit-comments-page-ad></body></html>"
					val bodyBytes = html.toByteArray(Charsets.UTF_8)
					val hdr = "HTTP/1.1 200 OK\r\n" +
						"Content-Type: text/html; charset=utf-8\r\n" +
						"Content-Security-Policy: default-src 'self'; script-src 'nonce-s99'; style-src 'self' 'nonce-st88'\r\n" +
						"ETag: \"etag-v1\"\r\n" +
						"Cache-Control: public, max-age=3600\r\n" +
						"Content-Length: ${bodyBytes.size}\r\n" +
						"Connection: close\r\n\r\n"
					sock.getOutputStream().write(hdr.toByteArray(Charsets.ISO_8859_1))
					sock.getOutputStream().write(bodyBytes)
					sock.getOutputStream().flush()
				}
			}
		}.apply { isDaemon = true; start() }

		val proxy = createProxy()
		val proxyPort = proxy.start()

		try {
			// When
			val actualResp = sendRawHttp(
				proxyPort,
				"GET http://www.example.test:$upPort/thread HTTP/1.1\r\n" +
					"Host: www.example.test:$upPort\r\nAccept: text/html\r\n" +
					"If-None-Match: \"etag-v1\"\r\n" +
					"If-Modified-Since: Mon, 01 Jan 2026 00:00:00 GMT\r\n" +
					"Connection: close\r\n\r\n",
			)
			val actualForwarded = synchronized(receivedReqHeaders) { receivedReqHeaders.toString() }

			// Then
			assertFalse(actualForwarded.contains("If-None-Match", ignoreCase = true))
			assertFalse(actualForwarded.contains("If-Modified-Since", ignoreCase = true))
			assertTrue(actualResp.contains("script-src 'nonce-s99'"))
			assertTrue(actualResp.contains("style-src 'self' 'unsafe-inline'"))
			assertFalse(actualResp.contains("'nonce-st88'"))
			assertFalse(actualResp.contains("ETag:", ignoreCase = true))
			assertTrue(actualResp.contains("Cache-Control: no-cache, no-store, must-revalidate"))
			assertTrue(actualResp.contains("<style id=\"tb-cosmetic\">.open-app-pill{display:none!important}shreddit-comments-page-ad{display:none!important}</style></head>"))
			assertTrue(actualResp.contains("<style id=\"tb-cosmetic-end\">.open-app-pill{display:none!important}shreddit-comments-page-ad{display:none!important}</style></body>"))
		} finally {
			proxy.stop()
			runCatching { upstreamSrv.close() }
			upThread.join(1500)
		}
	}

	private fun createProxy(blockedHits: AtomicInteger = AtomicInteger(0)): MitmProxy {
		return MitmProxy(
			_engine = engine,
			_ca = ca,
			_prefs = prefs,
			_traffic = traffic,
			_cm = null,
			_pm = null,
			_protectSocket = { true },
			_onBlockedHit = { blockedHits.incrementAndGet() },
			_resolveHostIp = { InetAddress.getByName("127.0.0.1") },
		)
	}

	private fun sendRawHttp(port: Int, rawRequest: String): String {
		Socket("127.0.0.1", port).use { s ->
			s.soTimeout = 3000
			s.getOutputStream().write(rawRequest.toByteArray(Charsets.ISO_8859_1))
			s.getOutputStream().flush()
			s.shutdownOutput()
			return String(s.getInputStream().readBytes(), Charsets.ISO_8859_1)
		}
	}
}
