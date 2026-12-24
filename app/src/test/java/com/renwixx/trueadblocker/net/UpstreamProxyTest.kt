package com.renwixx.trueadblocker.net

import com.renwixx.trueadblocker.data.ProxyProfile
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpstreamProxyTest {
	@Test
	fun selectProxy_appScopedAndGlobalProxies_prefersMatchingAppScopedOverGlobalAndRespectsBypass() {
		// Given
		val disabled = ProxyProfile(id = "d", name = "Disabled", isEnabled = false, host = "127.0.0.1", port = 1080, isAllApps = true)
		val invalidPort = ProxyProfile(id = "ip", name = "BadPort", isEnabled = true, host = "127.0.0.1", port = 0, isAllApps = true)
		val whatsapp = ProxyProfile(
			id = "wa",
			name = "WhatsApp SOCKS5",
			isEnabled = true,
			type = "SOCKS5",
			host = "127.0.0.1",
			port = 1080,
			isAllApps = false,
			appPackages = setOf("com.whatsapp"),
			hostFilter = "*.whatsapp.net, g.whatsapp.com",
			portFilter = "443,5222-5228",
		)
		val global = ProxyProfile(id = "all", name = "Global", isEnabled = true, type = "HTTP", host = "127.0.0.1", port = 8080, isAllApps = true)
		val profiles = listOf(disabled, invalidPort, whatsapp, global)

		// When-Then
		assertEquals("wa", UpstreamProxy.selectProxy(profiles, "com.whatsapp", "e1.whatsapp.net", 5224)?.id)
		assertEquals("all", UpstreamProxy.selectProxy(profiles, "com.whatsapp", "e1.whatsapp.net", 80)?.id)
		assertEquals("all", UpstreamProxy.selectProxy(profiles, "com.chrome", "example.com", 443)?.id)
		assertNull(UpstreamProxy.selectProxy(profiles, "com.whatsapp", "e1.whatsapp.net", 443, bypassedApps = setOf("com.whatsapp")))
		assertNull(UpstreamProxy.selectProxy(emptyList(), "com.whatsapp", "e1.whatsapp.net", 443))
	}

	@Test
	fun matchesHostFilter_emptyWildcardAndSemicolonList_matchesExpectedHosts() {
		// Given-When-Then
		assertTrue(UpstreamProxy.matchesHostFilter("any.host", ""))
		assertTrue(UpstreamProxy.matchesHostFilter("any.host", "*"))
		assertTrue(UpstreamProxy.matchesHostFilter("api.example.com", "foo.com; *.example.com"))
		assertFalse(UpstreamProxy.matchesHostFilter("other.org", "*.example.com"))
	}

	@Test
	fun matchesPortFilter_emptyWildcardRangesAndMalformedInput_matchesExpectedPorts() {
		// Given-When-Then
		assertTrue(UpstreamProxy.matchesPortFilter(443, ""))
		assertTrue(UpstreamProxy.matchesPortFilter(443, "*"))
		assertTrue(UpstreamProxy.matchesPortFilter(8080, "80, 443, 8000-8100"))
		assertFalse(UpstreamProxy.matchesPortFilter(8101, "80, 443, 8000-8100"))
		assertFalse(UpstreamProxy.matchesPortFilter(443, "bad-range, abc"))
	}

	@Test
	fun buildBasicProxyAuthHeader_emptyAndProvidedCredentials_returnsEmptyOrBase64Header() {
		// Given
		val noAuth = ProxyProfile(id = "1", name = "p", host = "127.0.0.1", port = 8080)
		val withAuth = noAuth.copy(username = "user", password = "pass")

		// When
		val actualEmpty = UpstreamProxy.buildBasicProxyAuthHeader(noAuth)
		val actualHeader = UpstreamProxy.buildBasicProxyAuthHeader(withAuth)

		// Then
		assertEquals("", actualEmpty)
		assertEquals("Basic dXNlcjpwYXNz", actualHeader)
	}

	@Test
	fun wrapAndUnwrapSocks5Udp_ipv4DomainLiteralFragmentedAndInvalid_handlesValidAndRejectsInvalidFrames() {
		// Given
		val ip = byteArrayOf(198.toByte(), 51, 100, 7)
		val payload = "PING".toByteArray(Charsets.US_ASCII)
		val wrapped = UpstreamProxy.wrapSocks5UdpPayload(ip, 5353, payload)
		val fragmented = wrapped.copyOf().also { it[2] = 1 }
		val domainIpPkt = buildSocks5UdpDomainFrame("127.0.0.1", 53, payload)
		val domainHostPkt = buildSocks5UdpDomainFrame("example.com", 53, payload)

		// When
		val actualUnwrapped = UpstreamProxy.unwrapSocks5UdpPacket(wrapped, wrapped.size)
		val actualDomainIp = UpstreamProxy.unwrapSocks5UdpPacket(domainIpPkt, domainIpPkt.size)

		// Then
		assertNotNull(actualUnwrapped)
		assertArrayEquals(ip, actualUnwrapped!!.srcIp)
		assertEquals(5353, actualUnwrapped.srcPort)
		assertArrayEquals(payload, actualUnwrapped.payload)
		assertNotNull(actualDomainIp)
		assertArrayEquals(byteArrayOf(127, 0, 0, 1), actualDomainIp!!.srcIp)
		assertEquals(53, actualDomainIp.srcPort)
		assertNull(UpstreamProxy.unwrapSocks5UdpPacket(fragmented, fragmented.size))
		assertNull(UpstreamProxy.unwrapSocks5UdpPacket(ByteArray(10), 10))
		assertNull(UpstreamProxy.unwrapSocks5UdpPacket(domainHostPkt, domainHostPkt.size))
	}

	@Test
	fun connectSocket_httpConnect200And407_sendsBracketedIpv6AuthAndRejects407() {
		// Given
		val httpSrv = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
		val receivedAuth = StringBuilder()
		val httpThread = Thread {
			httpSrv.use { srv ->
				srv.soTimeout = 3000
				srv.accept().use { c ->
					val buf = ByteArray(1024)
					val n = c.getInputStream().read(buf)
					if (n > 0) receivedAuth.append(String(buf, 0, n, Charsets.ISO_8859_1))
					c.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\nOK".toByteArray(Charsets.ISO_8859_1))
					c.getOutputStream().flush()
				}
				srv.accept().use { c ->
					c.getInputStream().read(ByteArray(1024))
					c.getOutputStream().write("HTTP/1.1 407 Proxy Authentication Required\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
					c.getOutputStream().flush()
				}
			}
		}.apply { isDaemon = true; start() }
		val profile = ProxyProfile(id = "http1", name = "HTTP", type = "HTTP", host = "127.0.0.1", port = httpSrv.localPort, username = "alice", password = "secret")

		// When
		val actualOkSock = UpstreamProxy.connectSocket(profile, "2606:4700:4700::1111", 443, 2000, 2000, { true })
		val bodyBuf = ByteArray(2)
		val actualRead = actualOkSock!!.getInputStream().read(bodyBuf)
		actualOkSock.close()
		val actual407Sock = UpstreamProxy.connectSocket(profile, "example.com", 443, 2000, 2000, { true })
		httpThread.join(1500)

		// Then
		assertEquals(2, actualRead)
		assertEquals("OK", String(bodyBuf, Charsets.ISO_8859_1))
		assertTrue(receivedAuth.toString().contains("CONNECT [2606:4700:4700::1111]:443 HTTP/1.1"))
		assertTrue(receivedAuth.toString().contains("Proxy-Authorization: Basic "))
		assertNull(actual407Sock)
	}

	@Test
	fun connectSocket_socks5Rfc1929AuthSuccessAndFailure_connectsOnValidCredentialsOnly() {
		// Given
		val socksSrv = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
		val socksThread = Thread {
			socksSrv.use { srv ->
				srv.soTimeout = 3000
				srv.accept().use { c ->
					val inp = DataInputStream(c.getInputStream())
					val out = DataOutputStream(c.getOutputStream())
					inp.readUnsignedByte()
					inp.readFully(ByteArray(inp.readUnsignedByte()))
					out.write(byteArrayOf(0x05, 0x02))
					out.flush()
					inp.readUnsignedByte()
					val user = String(ByteArray(inp.readUnsignedByte()).also { inp.readFully(it) }, Charsets.UTF_8)
					val pass = String(ByteArray(inp.readUnsignedByte()).also { inp.readFully(it) }, Charsets.UTF_8)
					out.write(byteArrayOf(0x01, if (user == "bob" && pass == "pw123") 0x00 else 0x01))
					out.flush()
					val head = ByteArray(4)
					inp.readFully(head)
					inp.readFully(ByteArray(inp.readUnsignedByte() + 2))
					out.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0x1F, 0x90.toByte()))
					out.flush()
				}
				srv.accept().use { c ->
					val inp = DataInputStream(c.getInputStream())
					val out = DataOutputStream(c.getOutputStream())
					inp.readUnsignedByte()
					inp.readFully(ByteArray(inp.readUnsignedByte()))
					out.write(byteArrayOf(0x05, 0x02))
					out.flush()
					inp.readUnsignedByte()
					inp.readFully(ByteArray(inp.readUnsignedByte()))
					inp.readFully(ByteArray(inp.readUnsignedByte()))
					out.write(byteArrayOf(0x01, 0xFF.toByte()))
					out.flush()
				}
			}
		}.apply { isDaemon = true; start() }
		val goodProfile = ProxyProfile(id = "s1", name = "S1", type = "SOCKS5", host = "127.0.0.1", port = socksSrv.localPort, username = "bob", password = "pw123")

		// When
		val actualGoodSock = UpstreamProxy.connectSocket(goodProfile, "remote.example.com", 443, 2000, 2000, { true })
		actualGoodSock?.close()
		val actualBadSock = UpstreamProxy.connectSocket(goodProfile.copy(password = "wrong"), "remote.example.com", 443, 2000, 2000, { true })
		socksThread.join(1500)

		// Then
		assertNotNull(actualGoodSock)
		assertNull(actualBadSock)
	}

	@Test
	fun proxyHelperGuards_invalidConfigsOrInputs_failSafely() {
		// Given
		val invalidProxy = ProxyProfile(id = "bad", name = "bad", host = "", port = 0)
		val httpProxy = ProxyProfile(id = "http", name = "HTTP", type = "HTTP", host = "127.0.0.1", port = 8080)
		val socksProxy = ProxyProfile(id = "s1", name = "S1", type = "SOCKS5", host = "127.0.0.1", port = 1080)

		// When-Then
		assertTrue(UpstreamProxy.testProxyLatency(invalidProxy).isFailure)
		assertNull(UpstreamProxy.openSocks5UdpAssociate(httpProxy, 1000, 1000, { true }, { true }))
		assertNull(UpstreamProxy.queryDnsOverProxyTcp(socksProxy, ByteArray(4), "1.1.1.1", 1000, { true }))
		assertNull(UpstreamProxy.queryDnsOverProxyTcp(socksProxy, ByteArray(20), "", 1000, { true }))
	}

	private fun buildSocks5UdpDomainFrame(host: String, port: Int, payload: ByteArray): ByteArray {
		val hostBytes = host.toByteArray(Charsets.ISO_8859_1)
		return ByteArrayOutputStream().apply {
			write(byteArrayOf(0, 0, 0, 0x03, hostBytes.size.toByte()))
			write(hostBytes)
			write(byteArrayOf((port ushr 8).toByte(), (port and 0xFF).toByte()))
			write(payload)
		}.toByteArray()
	}
}
