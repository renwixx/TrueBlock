package com.renwixx.trueadblocker.net

import com.renwixx.trueadblocker.data.BLOCKED_DNS_NODATA
import com.renwixx.trueadblocker.data.BLOCKED_DNS_NXDOMAIN
import com.renwixx.trueadblocker.data.BLOCKED_DNS_ZERO_IP
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsWireTest {
	@Test
	fun recordIpHost_globalOnlyMapping_returnsGlobalHostForUnmappedApps() {
		// Given
		DnsWire.recordIpHost("198.51.100.10", "global.example.com")

		// When
		val actualGlobal = DnsWire.lookupHostByIp("198.51.100.10")
		val actualOtherApp = DnsWire.lookupHostByIp("198.51.100.10", "com.other.app")

		// Then
		assertEquals("global.example.com", actualGlobal)
		assertEquals("global.example.com", actualOtherApp)
	}

	@Test
	fun recordIpHost_perAppMappingFollowedByGlobalUpdate_preservesAppOverride() {
		// Given
		DnsWire.recordIpHost("198.51.100.13", "app.example.com", "com.target.app")
		DnsWire.recordIpHost("198.51.100.13", "global.example.com")

		// When
		val actualTargetApp = DnsWire.lookupHostByIp("198.51.100.13", "com.target.app")
		val actualGlobal = DnsWire.lookupHostByIp("198.51.100.13")
		val actualOtherApp = DnsWire.lookupHostByIp("198.51.100.13", "com.other.app")

		// Then
		assertEquals("app.example.com", actualTargetApp)
		assertEquals("global.example.com", actualGlobal)
		assertEquals("global.example.com", actualOtherApp)
	}

	@Test
	fun recordIpHost_systemDnsAndBlankInputs_ignoresSystemDnsScopeAndBlankEntries() {
		// Given
		DnsWire.recordIpHost("198.51.100.11", "sys.example.com", "System DNS")
		DnsWire.recordIpHost("198.51.100.11", "newer.example.com")
		DnsWire.recordIpHost("", "ignored.com")
		DnsWire.recordIpHost("198.51.100.12", "")

		// When
		val actualSystemDns = DnsWire.lookupHostByIp("198.51.100.11", "System DNS")
		val actualBlankHost = DnsWire.lookupHostByIp("198.51.100.12")

		// Then
		assertEquals("newer.example.com", actualSystemDns)
		assertNull(actualBlankHost)
	}

	@Test
	fun parseIpv4Udp_validPacket_extractsHeadersPortsPayloadAndValidChecksum() {
		// Given
		val srcIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val dstIp = byteArrayOf(10, 111, 222.toByte(), 1)
		val payload = "HELLO_DNS".toByteArray(Charsets.US_ASCII)
		val validPacket = DnsWire.buildIpv4Udp(srcIp, dstIp, 54321, 53, payload)

		// When
		val actualChecksum = DnsWire.ipv4Checksum(validPacket, 0, 20)
		val actualFrame = DnsWire.parseIpv4Udp(validPacket, validPacket.size)

		// Then
		assertEquals(0, actualChecksum)
		assertNotNull(actualFrame)
		assertArrayEquals(srcIp, actualFrame!!.srcIp)
		assertArrayEquals(dstIp, actualFrame.dstIp)
		assertEquals(54321, actualFrame.srcPort)
		assertEquals(53, actualFrame.dstPort)
		assertArrayEquals(payload, actualFrame.payload)
	}

	@Test
	fun parseIpv4Udp_invalidOrFragmentedOrNonUdpOrEmptyPackets_returnsNull() {
		// Given
		val base = DnsWire.buildIpv4Udp(
			byteArrayOf(10, 111, 222.toByte(), 2),
			byteArrayOf(10, 111, 222.toByte(), 1),
			54321,
			53,
			"HELLO_DNS".toByteArray(Charsets.US_ASCII),
		)
		val ipv6Version = base.copyOf().also { it[0] = 0x60 }
		val moreFragments = base.copyOf().also { it[6] = 0x20 }
		val nonZeroFragOffset = base.copyOf().also { it[7] = 0x08 }
		val tcpProtocol = base.copyOf().also { it[9] = 6 }
		val emptyUdpPayload = base.copyOf().also { it[24] = 0; it[25] = 8 }

		// When-Then
		assertNull(DnsWire.parseIpv4Udp(base, 20))
		assertNull(DnsWire.parseIpv4Udp(ipv6Version, ipv6Version.size))
		assertNull(DnsWire.parseIpv4Udp(moreFragments, moreFragments.size))
		assertNull(DnsWire.parseIpv4Udp(nonZeroFragOffset, nonZeroFragOffset.size))
		assertNull(DnsWire.parseIpv4Udp(tcpProtocol, tcpProtocol.size))
		assertNull(DnsWire.parseIpv4Udp(emptyUdpPayload, emptyUdpPayload.size))
	}

	@Test
	fun parseIpv4Udp_ipv4HeaderWith4ByteOptions_parsesPayloadAtIhl24() {
		// Given
		val srcIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val dstIp = byteArrayOf(10, 111, 222.toByte(), 1)
		val payload = "HELLO_DNS".toByteArray(Charsets.US_ASCII)
		val packetWithOpts = ByteArray(24 + 8 + payload.size).apply {
			this[0] = 0x46
			this[9] = 17
			System.arraycopy(srcIp, 0, this, 12, 4)
			System.arraycopy(dstIp, 0, this, 16, 4)
			this[24] = 0x10
			this[27] = 53
			val uLen = 8 + payload.size
			this[28] = (uLen ushr 8).toByte()
			this[29] = uLen.toByte()
			System.arraycopy(payload, 0, this, 32, payload.size)
		}

		// When
		val actualFrame = DnsWire.parseIpv4Udp(packetWithOpts, packetWithOpts.size)

		// Then
		assertNotNull(actualFrame)
		assertArrayEquals(payload, actualFrame!!.payload)
	}

	@Test
	fun ipv4Checksum_oddLengthBuffer_returns16BitChecksum() {
		// Given
		val oddBuffer = byteArrayOf(0x45, 0x00, 0x01)

		// When
		val actualChecksum = DnsWire.ipv4Checksum(oddBuffer, 0, oddBuffer.size)

		// Then
		assertTrue(actualChecksum in 0..0xFFFF)
	}

	@Test
	fun parseDnsQuery_malformedResponsePointerLoopOrTruncatedLabel_returnsNull() {
		// Given
		val tooShort = ByteArray(11)
		val responseFlagSet = ByteArray(20).also { it[2] = 0x80.toByte(); it[5] = 1 }
		val zeroQuestions = ByteArray(20)
		val pointerLoop = ByteArray(20).also { it[5] = 1; it[12] = 0xC0.toByte(); it[13] = 0x0C }
		val truncatedLabel = ByteArray(16).also { it[5] = 1; it[12] = 10 }

		// When-Then
		assertNull(DnsWire.parseDnsQuery(tooShort))
		assertNull(DnsWire.parseDnsQuery(responseFlagSet))
		assertNull(DnsWire.parseDnsQuery(zeroQuestions))
		assertNull(DnsWire.parseDnsQuery(pointerLoop))
		assertNull(DnsWire.parseDnsQuery(truncatedLabel))
	}

	@Test
	fun parseDnsQuery_idnAaaaQuery_parsesPunycodeQnameAndType() {
		// Given
		val wire = DnsWire.buildDnsQueryWire("Пример.РФ", DnsWire.TYPE_AAAA)

		// When
		val actualParsed = DnsWire.parseDnsQuery(wire)

		// Then
		assertNotNull(actualParsed)
		assertEquals("xn--e1afmkfd.xn--p1ai", actualParsed!!.qname)
		assertEquals(DnsWire.TYPE_AAAA, actualParsed.qtype)
		assertEquals(1, actualParsed.qclass)
	}

	@Test
	fun buildBlockedDnsReply_zeroIpModeForA_returns0000AndNeverRecordsIpMapping() {
		// Given
		val query = DnsWire.buildDnsQueryWire("ads.example.com", DnsWire.TYPE_A).also {
			it[0] = 0x12
			it[1] = 0x34
			it[2] = 0x01
			it[3] = 0x10
		}
		val parsed = DnsWire.parseDnsQuery(query)!!

		// When
		val actualReply = DnsWire.buildBlockedDnsReply(query, parsed, BLOCKED_DNS_ZERO_IP)
		val actualInspection = DnsWire.inspectDnsAnswer(actualReply, "ads.example.com", isRecordIpMapping = true)

		// Then
		assertEquals(0x12.toByte(), actualReply[0])
		assertEquals(0x34.toByte(), actualReply[1])
		assertEquals(0x81.toByte(), actualReply[2])
		assertEquals(0x90.toByte(), actualReply[3])
		assertEquals(1, readU16(actualReply, 6))
		assertEquals(listOf("0.0.0.0"), actualInspection.ipv4Addresses)
		assertNull(DnsWire.lookupHostByIp("0.0.0.0"))
	}

	@Test
	fun buildBlockedDnsReply_zeroIpModeForAaaaAndHttps_returnsAllZeroIpv6OrNoAnswers() {
		// Given
		val queryAaaa = DnsWire.buildDnsQueryWire("ads.example.com", DnsWire.TYPE_AAAA)
		val queryHttps = DnsWire.buildDnsQueryWire("ads.example.com", DnsWire.TYPE_HTTPS)

		// When
		val actualAaaa = DnsWire.buildBlockedDnsReply(queryAaaa, DnsWire.parseDnsQuery(queryAaaa)!!, BLOCKED_DNS_ZERO_IP)
		val actualHttps = DnsWire.buildBlockedDnsReply(queryHttps, DnsWire.parseDnsQuery(queryHttps)!!, BLOCKED_DNS_ZERO_IP)

		// Then
		assertEquals(1, readU16(actualAaaa, 6))
		assertArrayEquals(ByteArray(16), actualAaaa.copyOfRange(actualAaaa.size - 16, actualAaaa.size))
		assertEquals(0, readU16(actualHttps, 6))
	}

	@Test
	fun buildBlockedDnsReply_nxDomainAndNoDataModes_setsExpectedRcodeAndZeroAnswers() {
		// Given
		val query = DnsWire.buildDnsQueryWire("ads.example.com", DnsWire.TYPE_A)
		val parsed = DnsWire.parseDnsQuery(query)!!

		// When
		val actualNx = DnsWire.buildBlockedDnsReply(query, parsed, BLOCKED_DNS_NXDOMAIN)
		val actualNoData = DnsWire.buildBlockedDnsReply(query, parsed, BLOCKED_DNS_NODATA)

		// Then
		assertEquals(3, actualNx[3].toInt() and 0x0F)
		assertEquals(0, readU16(actualNx, 6))
		assertEquals(0, actualNoData[3].toInt() and 0x0F)
		assertEquals(0, readU16(actualNoData, 6))
	}

	@Test
	fun inspectDnsAnswer_truncatedInput_returnsEmptyInspection() {
		// Given-When
		val actualInspection = DnsWire.inspectDnsAnswer(ByteArray(5))

		// Then
		assertEquals(DnsAnswerInspection(emptyList(), emptyList(), 0), actualInspection)
	}

	@Test
	fun inspectDnsAnswer_duplicateCnamesAndARecord_deduplicatesCnameTracksMinTtlAndRecordsIp() {
		// Given
		val responseWire = buildCnameAndAResponseWire()

		// When
		val actualInspection = DnsWire.inspectDnsAnswer(responseWire, queryHost = "metrics.firstparty.com", maxCnames = 8, appPkg = "com.demo")

		// Then
		assertEquals(listOf("tracker.3rdparty.io"), actualInspection.cnameChain)
		assertEquals(listOf("198.51.100.55"), actualInspection.ipv4Addresses)
		assertEquals(45, actualInspection.minTtlSec)
		assertEquals("metrics.firstparty.com", DnsWire.lookupHostByIp("198.51.100.55", "com.demo"))
	}

	@Test
	fun createProtectedHttpClient_bootstrapDohHostsAndIpLiterals_resolvesWithoutSystemDns() {
		// Given
		val client = DnsWire.createProtectedHttpClient(protectSocket = { true }, protectDatagram = { true })

		// When-Then
		assertTrue(client.dns.lookup("cloudflare-dns.com").map { it.hostAddress }.contains("1.1.1.1"))
		assertTrue(client.dns.lookup("dns.google").map { it.hostAddress }.contains("8.8.8.8"))
		assertTrue(client.dns.lookup("dns.quad9.net").map { it.hostAddress }.contains("9.9.9.9"))
		assertTrue(client.dns.lookup("dns.mullvad.net").map { it.hostAddress }.contains("194.242.2.2"))
		assertEquals(listOf("127.0.0.1"), client.dns.lookup("127.0.0.1").map { it.hostAddress })
		assertFalse(client.dns.lookup("unfiltered.adguard-dns.com").isEmpty())
	}

	private fun readU16(buf: ByteArray, offset: Int): Int {
		return ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)
	}

	private fun buildCnameAndAResponseWire(): ByteArray {
		return ByteArrayOutputStream().apply {
			write(byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 0x81.toByte(), 0x80.toByte()))
			write(byteArrayOf(0x00, 0x01, 0x00, 0x03, 0x00, 0x00, 0x00, 0x00))
			for (lbl in listOf("metrics", "firstparty", "com")) {
				write(lbl.length)
				write(lbl.toByteArray())
			}
			write(0)
			write(byteArrayOf(0x00, 0x01, 0x00, 0x01))

			val cnameWire = ByteArrayOutputStream().apply {
				for (lbl in listOf("tracker", "3rdparty", "io")) {
					write(lbl.length)
					write(lbl.toByteArray())
				}
				write(0)
			}.toByteArray()

			// Answer 1: CNAME TTL 120
			write(byteArrayOf(0xC0.toByte(), 0x0C, 0x00, 0x05, 0x00, 0x01, 0x00, 0x00, 0x00, 0x78))
			write(0)
			write(cnameWire.size)
			write(cnameWire)

			// Answer 2: duplicate CNAME TTL 45
			write(byteArrayOf(0xC0.toByte(), 0x0C, 0x00, 0x05, 0x00, 0x01, 0x00, 0x00, 0x00, 0x2D))
			write(0)
			write(cnameWire.size)
			write(cnameWire)

			// Answer 3: A record 198.51.100.55 TTL 300
			write(byteArrayOf(0xC0.toByte(), 0x0C, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x01, 0x2C, 0x00, 0x04))
			write(byteArrayOf(198.toByte(), 51, 100, 55))
		}.toByteArray()
	}
}
