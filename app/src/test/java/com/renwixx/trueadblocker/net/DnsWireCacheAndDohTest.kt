package com.renwixx.trueadblocker.net

import android.app.Application
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class DnsWireCacheAndDohTest {
	@Test
	fun getCachedDnsWire_unexpiredEntry_rewritesTxIdAndExpiresAfterAnswerTtl() {
		// Given
		val cache = LruCache<String, CachedDns>(32)
		val now = 1_700_000_000_000L
		val query = DnsWire.buildDnsQueryWire("cached.example.com", DnsWire.TYPE_A).also {
			it[0] = 0x11
			it[1] = 0x22
		}
		val okResp = DnsWire.buildSyntheticBlockedDns(query, DnsWire.parseDnsQuery(query)!!)
		DnsWire.storeDnsCacheEntry(cache, "k_ok", okResp, now = now, cacheTtlSec = 120)
		val secondQuery = query.copyOf().also { it[0] = 0x77; it[1] = 0x88.toByte() }

		// When
		val actualBeforeExpiry = DnsWire.getCachedDnsWire(cache, "k_ok", secondQuery, now = now + 59_000L)
		val actualAfterExpiry = DnsWire.getCachedDnsWire(cache, "k_ok", secondQuery, now = now + 60_001L)

		// Then
		assertNotNull(actualBeforeExpiry)
		assertEquals(0x77.toByte(), actualBeforeExpiry!![0])
		assertEquals(0x88.toByte(), actualBeforeExpiry[1])
		assertNull(actualAfterExpiry)
	}

	@Test
	fun storeDnsCacheEntry_nxDomainResponse_capsTtlAt30Seconds() {
		// Given
		val cache = LruCache<String, CachedDns>(32)
		val now = 1_700_000_000_000L
		val query = DnsWire.buildDnsQueryWire("missing.example.com", DnsWire.TYPE_A)
		val nxResp = DnsWire.buildNxDomainDns(query, DnsWire.parseDnsQuery(query)!!)

		// When
		DnsWire.storeDnsCacheEntry(cache, "k_nx", nxResp, now = now, cacheTtlSec = 300)
		val actualAt29s = DnsWire.getCachedDnsWire(cache, "k_nx", query, now = now + 29_000L)
		val actualAt30sPlus = DnsWire.getCachedDnsWire(cache, "k_nx", query, now = now + 30_001L)

		// Then
		assertNotNull(actualAt29s)
		assertNull(actualAt30sPlus)
	}

	@Test
	fun storeDnsCacheEntry_servFailResponse_doesNotCacheEntry() {
		// Given
		val cache = LruCache<String, CachedDns>(32)
		val now = 1_700_000_000_000L
		val query = DnsWire.buildDnsQueryWire("fail.example.com", DnsWire.TYPE_A)
		val servFail = DnsWire.buildSyntheticBlockedDns(query, DnsWire.parseDnsQuery(query)!!).also {
			it[3] = ((it[3].toInt() and 0xF0) or 2).toByte()
		}

		// When
		DnsWire.storeDnsCacheEntry(cache, "k_sf", servFail, now = now, cacheTtlSec = 90)
		val actualHit = DnsWire.getCachedDnsWire(cache, "k_sf", query, now = now + 1000L)

		// Then
		assertNull(actualHit)
	}

	@Test
	fun resolveHostForProxy_ipLiteral_returnsAddressWithoutNetwork() {
		// Given
		val cache = LruCache<String, CachedDns>(32)
		val client = OkHttpClient()

		// When
		val actualAddress = DnsWire.resolveHostForProxy(
			host = "1.1.1.1",
			primaryDns = "",
			secondaryDns = "",
			dohUrl = null,
			dohClient = client,
			protectDatagram = { true },
			cache = cache,
			timeoutMs = 1000,
			cacheTtlSec = 60,
		)

		// Then
		assertEquals("1.1.1.1", actualAddress?.hostAddress)
	}

	@Test
	fun resolveHostForProxy_validDoh200Response_returnsResolvedIpv4Address() {
		// Given
		val dohServer = startSingleShotDohServer(statusCode = 200, ipv4Bytes = byteArrayOf(203.toByte(), 0, 113, 77))
		val cache = LruCache<String, CachedDns>(32)
		val dohUrl = "http://127.0.0.1:${dohServer.first.localPort}/dns-query"

		// When
		val actualAddress = DnsWire.resolveHostForProxy(
			host = "doh.example.test",
			primaryDns = "",
			secondaryDns = "",
			dohUrl = dohUrl,
			dohClient = OkHttpClient(),
			protectDatagram = { true },
			cache = cache,
			timeoutMs = 2000,
			cacheTtlSec = 60,
			isStrictDoh = true,
		)

		// Then
		assertNotNull(actualAddress)
		assertArrayEquals(byteArrayOf(203.toByte(), 0, 113, 77), actualAddress!!.address)
		dohServer.first.close()
		dohServer.second.join(1500)
	}

	@Test
	fun resolveUpstream_strictDohReceivesHttp500_returnsNullWithoutFallback() {
		// Given
		val dohServer = startSingleShotDohServer(statusCode = 500, ipv4Bytes = null)
		val cache = LruCache<String, CachedDns>(32)
		val dohUrl = "http://127.0.0.1:${dohServer.first.localPort}/dns-query"
		val query = DnsWire.buildDnsQueryWire("strict-fail.test", DnsWire.TYPE_A)

		// When
		val actualReply = DnsWire.resolveUpstream(
			rawQuery = query,
			parsed = DnsWire.parseDnsQuery(query)!!,
			primaryDns = "127.0.0.1",
			secondaryDns = "",
			dohUrl = dohUrl,
			dohClient = OkHttpClient(),
			protectDatagram = { true },
			cache = cache,
			timeoutMs = 1000,
			cacheTtlSec = 60,
			isStrictDoh = true,
		)

		// Then
		assertNull(actualReply)
		dohServer.first.close()
		dohServer.second.join(1500)
	}

	private fun startSingleShotDohServer(statusCode: Int, ipv4Bytes: ByteArray?): Pair<ServerSocket, Thread> {
		val srv = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
		val thread = Thread {
			srv.use { server ->
				server.soTimeout = 3000
				server.accept().use { client ->
					val inp = client.getInputStream()
					val reqRaw = ByteArray(4096)
					val n = inp.read(reqRaw)
					if (statusCode != 200 || ipv4Bytes == null) {
						client.getOutputStream().write("HTTP/1.1 $statusCode Error\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
						client.getOutputStream().flush()
						return@use
					}
					val text = String(reqRaw, 0, n, Charsets.ISO_8859_1)
					val bodyIdx = text.indexOf("\r\n\r\n") + 4
					val cl = text.lines().firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
						?.substringAfter(':')?.trim()?.toIntOrNull() ?: (n - bodyIdx)
					val qBytes = ByteArray(cl)
					val avail = n - bodyIdx
					System.arraycopy(reqRaw, bodyIdx, qBytes, 0, minOf(avail, cl))
					var off = avail
					while (off < cl) {
						val r = inp.read(qBytes, off, cl - off)
						if (r <= 0) break
						off += r
					}
					val parsed = DnsWire.parseDnsQuery(qBytes)!!
					val qSec = qBytes.copyOfRange(12, parsed.questionEndOffset)
					val dnsReply = ByteArrayOutputStream().apply {
						write(qBytes[0].toInt())
						write(qBytes[1].toInt())
						write(0x81)
						write(0x80)
						write(byteArrayOf(0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00))
						write(qSec)
						write(byteArrayOf(0xC0.toByte(), 0x0C, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x3C, 0x00, 0x04))
						write(ipv4Bytes)
					}.toByteArray()
					val hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/dns-message\r\nContent-Length: ${dnsReply.size}\r\nConnection: close\r\n\r\n"
					client.getOutputStream().write(hdr.toByteArray(Charsets.ISO_8859_1))
					client.getOutputStream().write(dnsReply)
					client.getOutputStream().flush()
				}
			}
		}.apply { isDaemon = true; start() }
		return srv to thread
	}
}
