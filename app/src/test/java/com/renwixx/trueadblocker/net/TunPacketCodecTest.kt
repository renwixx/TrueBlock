package com.renwixx.trueadblocker.net

import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TunPacketCodecTest {
	@Test
	fun seqDiff_normalAnd32BitWraparound_computesSignedDifference() {
		// Given-When-Then
		assertEquals(10, TunL3Router.seqDiff(110L, 100L))
		assertEquals(-10, TunL3Router.seqDiff(100L, 110L))
		assertEquals(5, TunL3Router.seqDiff(2L, 0xFFFFFFFDL))
		assertEquals(-5, TunL3Router.seqDiff(0xFFFFFFFDL, 2L))
	}

	@Test
	fun parseSynWindowScale_synWithoutWscaleOption_returnsMinusOne() {
		// Given
		val srcIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val dstIp = byteArrayOf(157.toByte(), 240.toByte(), 1, 52)
		val syn = TunL3Router.buildIpv4TcpPacket(srcIp, dstIp, 50000, 443, 1L, 0L, TunL3Router.FLAG_SYN, ByteArray(0), winScale = -1)

		// When
		val actualScale = TunL3Router.parseSynWindowScale(syn, 20, 24)

		// Then
		assertEquals(44, syn.size)
		assertEquals(-1, actualScale)
	}

	@Test
	fun parseSynWindowScale_synWithWscaleAbove14_clampsTo14AndProducesValidChecksums() {
		// Given
		val srcIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val dstIp = byteArrayOf(157.toByte(), 240.toByte(), 1, 52)
		val syn = TunL3Router.buildIpv4TcpPacket(srcIp, dstIp, 50000, 443, 1L, 0L, TunL3Router.FLAG_SYN, ByteArray(0), winScale = 20)

		// When
		val actualScale = TunL3Router.parseSynWindowScale(syn, 20, 28)

		// Then
		assertEquals(48, syn.size)
		assertEquals(14, actualScale)
		assertEquals(0, DnsWire.ipv4Checksum(syn, 0, 20))
		assertEquals(0, TunL3Router.tcpChecksum(srcIp, dstIp, syn, 20, 28))
	}

	@Test
	fun buildIpv4TcpPacket_oddLengthPayload_producesZeroIpAndTcpChecksums() {
		// Given
		val srcIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val dstIp = byteArrayOf(157.toByte(), 240.toByte(), 1, 52)

		// When
		val actualPacket = TunL3Router.buildIpv4TcpPacket(srcIp, dstIp, 50000, 443, 10L, 20L, TunL3Router.FLAG_PSH or TunL3Router.FLAG_ACK, byteArrayOf(1, 2, 3))

		// Then
		assertEquals(0, DnsWire.ipv4Checksum(actualPacket, 0, 20))
		assertEquals(0, TunL3Router.tcpChecksum(srcIp, dstIp, actualPacket, 20, actualPacket.size - 20))
	}

	@Test
	fun buildIpv4UdpFrames_smallPayload_returnsSingleUnfragmentedFrame() {
		// Given
		val srcIp = byteArrayOf(203.toByte(), 0, 113, 10)
		val dstIp = byteArrayOf(10, 111, 222.toByte(), 2)

		// When
		val actualFrames = TunL3Router.buildIpv4UdpFrames(srcIp, dstIp, 1234, 5678, ByteArray(100), 1400, AtomicInteger(1))

		// Then
		assertEquals(1, actualFrames.size)
	}

	@Test
	fun buildIpv4UdpFrames_payloadExceedingMtu_fragmentsOn8ByteBoundariesAndReconstructsPayload() {
		// Given
		val srcIp = byteArrayOf(203.toByte(), 0, 113, 10)
		val dstIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val largePayload = ByteArray(3200) { i -> (i and 0xFF).toByte() }

		// When
		val actualFrames = TunL3Router.buildIpv4UdpFrames(srcIp, dstIp, 21116, 54321, largePayload, 1400, AtomicInteger(100))

		// Then
		assertEquals(3, actualFrames.size)
		val reconstructed = ByteArray(8 + largePayload.size)
		for ((idx, frame) in actualFrames.withIndex()) {
			assertTrue(frame.size <= 1400)
			assertEquals(0, DnsWire.ipv4Checksum(frame, 0, 20))
			assertNull(DnsWire.parseIpv4Udp(frame, frame.size))
			val fragField = TunL3Router.u16(frame, 6)
			val isMore = (fragField and 0x2000) != 0
			val offBytes = (fragField and 0x1FFF) * 8
			assertEquals(idx < actualFrames.lastIndex, isMore)
			if (idx < actualFrames.lastIndex)
				assertEquals(0, (frame.size - 20) % 8)
			System.arraycopy(frame, 20, reconstructed, offBytes, frame.size - 20)
		}
		assertArrayEquals(largePayload, reconstructed.copyOfRange(8, reconstructed.size))
	}
}
