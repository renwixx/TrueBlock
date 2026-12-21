package com.renwixx.trueadblocker.net

import com.renwixx.trueadblocker.net.TunL3Router.Companion.FLAG_ACK
import com.renwixx.trueadblocker.net.TunL3Router.Companion.FLAG_FIN
import com.renwixx.trueadblocker.net.TunL3Router.Companion.FLAG_PSH
import com.renwixx.trueadblocker.net.TunL3Router.Companion.FLAG_RST
import com.renwixx.trueadblocker.net.TunL3Router.Companion.FLAG_SYN
import java.util.concurrent.atomic.AtomicInteger

internal fun buildIpv6TcpRst(
	srcIp: ByteArray,
	dstIp: ByteArray,
	srcPort: Int,
	dstPort: Int,
	seqNum: Long,
	ackNum: Long,
	flags: Int,
): ByteArray {
	val out = ByteArray(60)
	out[0] = 0x60
	out[4] = 0x00
	out[5] = 20
	out[6] = 6
	out[7] = 64
	System.arraycopy(srcIp, 0, out, 8, 16)
	System.arraycopy(dstIp, 0, out, 24, 16)

	out[40] = ((srcPort ushr 8) and 0xFF).toByte()
	out[41] = (srcPort and 0xFF).toByte()
	out[42] = ((dstPort ushr 8) and 0xFF).toByte()
	out[43] = (dstPort and 0xFF).toByte()
	writeU32(out, 44, seqNum)
	writeU32(out, 48, ackNum)
	out[52] = 0x50
	out[53] = (flags and 0xFF).toByte()

	val csum = ipv6UpperChecksum(srcIp, dstIp, 6, out, 40, 20)
	out[56] = ((csum ushr 8) and 0xFF).toByte()
	out[57] = (csum and 0xFF).toByte()

	return out
}

// RFC 4443 section 3.1 ICMPv6 Destination Unreachable (Type 1, Code 1: Communication Administratively Prohibited)
internal fun buildIpv6Unreachable(
	srcIp: ByteArray,
	dstIp: ByteArray,
	origPkt: ByteArray,
	origLen: Int,
): ByteArray {
	val quotedLen = origLen.coerceAtMost(1232)
	val icmpLen = 8 + quotedLen
	val out = ByteArray(40 + icmpLen)
	out[0] = 0x60
	out[4] = ((icmpLen ushr 8) and 0xFF).toByte()
	out[5] = (icmpLen and 0xFF).toByte()
	out[6] = 58
	out[7] = 64
	System.arraycopy(srcIp, 0, out, 8, 16)
	System.arraycopy(dstIp, 0, out, 24, 16)

	out[40] = 1
	out[41] = 1
	System.arraycopy(origPkt, 0, out, 48, quotedLen)

	val csum = ipv6UpperChecksum(srcIp, dstIp, 58, out, 40, icmpLen)
	out[42] = ((csum ushr 8) and 0xFF).toByte()
	out[43] = (csum and 0xFF).toByte()

	return out
}

internal fun ipv6UpperChecksum(
	srcIp: ByteArray,
	dstIp: ByteArray,
	nextHeader: Int,
	buf: ByteArray,
	offset: Int,
	len: Int,
): Int {
	var sum = 0
	for (i in 0 until 16 step 2) {
		sum += ((srcIp[i].toInt() and 0xFF) shl 8) or (srcIp[i + 1].toInt() and 0xFF)
		sum += ((dstIp[i].toInt() and 0xFF) shl 8) or (dstIp[i + 1].toInt() and 0xFF)
	}
	sum += (len ushr 16) and 0xFFFF
	sum += len and 0xFFFF
	sum += nextHeader and 0xFF

	var i = offset
	val end = offset + len
	while (i < end - 1) {
		sum += ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
		i += 2
	}
	if (i < end)
		sum += (buf[i].toInt() and 0xFF) shl 8

	while ((sum ushr 16) != 0)
		sum = (sum and 0xFFFF) + (sum ushr 16)

	return sum.inv() and 0xFFFF
}

internal fun parseSynWindowScale(pkt: ByteArray, ihl: Int, tcpHeaderLen: Int): Int {
	var pos = ihl + 20
	val end = ihl + tcpHeaderLen
	while (pos < end) {
		val kind = pkt[pos].toInt() and 0xFF
		if (kind == 0)
			break
		if (kind == 1) {
			pos++
			continue
		}
		if (pos + 1 >= end)
			break
		val optLen = pkt[pos + 1].toInt() and 0xFF
		if (optLen < 2 || pos + optLen > end)
			break
		if (kind == 3 && optLen == 3)
			return (pkt[pos + 2].toInt() and 0xFF).coerceIn(0, 14)
		pos += optLen
	}

	return -1
}

internal fun buildIpv4UdpFrames(
	srcIp: ByteArray,
	dstIp: ByteArray,
	srcPort: Int,
	dstPort: Int,
	payload: ByteArray,
	mtu: Int,
	ipIdGen: AtomicInteger,
): List<ByteArray> {
	val udpTotal = 8 + payload.size
	if (20 + udpTotal <= mtu)
		return listOf(DnsWire.buildIpv4Udp(srcIp, dstIp, srcPort, dstPort, payload))

	val udpSegment = ByteArray(udpTotal)
	udpSegment[0] = ((srcPort ushr 8) and 0xFF).toByte()
	udpSegment[1] = (srcPort and 0xFF).toByte()
	udpSegment[2] = ((dstPort ushr 8) and 0xFF).toByte()
	udpSegment[3] = (dstPort and 0xFF).toByte()
	udpSegment[4] = ((udpTotal ushr 8) and 0xFF).toByte()
	udpSegment[5] = (udpTotal and 0xFF).toByte()
	udpSegment[6] = 0x00
	udpSegment[7] = 0x00
	System.arraycopy(payload, 0, udpSegment, 8, payload.size)

	// RFC 791 fragment payload sizes before the final fragment must be multiples of 8 octets
	val maxChunk = ((mtu - 20) and 0xFFF8).coerceAtLeast(64)
	val ipId = ipIdGen.incrementAndGet() and 0xFFFF
	val frames = ArrayList<ByteArray>((udpTotal / maxChunk) + 1)
	var off = 0

	while (off < udpTotal) {
		val rem = udpTotal - off
		val isLast = rem <= maxChunk
		val chunkLen = if (isLast) rem else maxChunk
		val totalLen = 20 + chunkLen
		val frame = ByteArray(totalLen)

		frame[0] = 0x45
		frame[1] = 0x00
		frame[2] = ((totalLen ushr 8) and 0xFF).toByte()
		frame[3] = (totalLen and 0xFF).toByte()
		frame[4] = ((ipId ushr 8) and 0xFF).toByte()
		frame[5] = (ipId and 0xFF).toByte()

		val fragField = (if (isLast) 0 else 0x2000) or ((off / 8) and 0x1FFF)
		frame[6] = ((fragField ushr 8) and 0xFF).toByte()
		frame[7] = (fragField and 0xFF).toByte()
		frame[8] = 64
		frame[9] = 17
		System.arraycopy(srcIp, 0, frame, 12, 4)
		System.arraycopy(dstIp, 0, frame, 16, 4)

		val ipCsum = DnsWire.ipv4Checksum(frame, 0, 20)
		frame[10] = ((ipCsum ushr 8) and 0xFF).toByte()
		frame[11] = (ipCsum and 0xFF).toByte()

		System.arraycopy(udpSegment, off, frame, 20, chunkLen)
		frames.add(frame)
		off += chunkLen
	}

	return frames
}

internal fun buildIpv4TcpPacket(
	srcIp: ByteArray,
	dstIp: ByteArray,
	srcPort: Int,
	dstPort: Int,
	seqNum: Long,
	ackNum: Long,
	flags: Int,
	payload: ByteArray,
	tcpMss: Int = 1360,
	winScale: Int = -1,
	windowSize: Int = 0xFFFF,
): ByteArray {
	val isSyn = (flags and FLAG_SYN) != 0
	val tcpHeaderLen = when {
		isSyn && winScale >= 0 -> 28
		isSyn -> 24
		else -> 20
	}
	val tcpTotalLen = tcpHeaderLen + payload.size
	val totalLen = 20 + tcpTotalLen
	val out = ByteArray(totalLen)

	out[0] = 0x45
	out[1] = 0x00
	out[2] = ((totalLen ushr 8) and 0xFF).toByte()
	out[3] = (totalLen and 0xFF).toByte()
	out[4] = 0x00
	out[5] = 0x00
	out[6] = 0x40
	out[7] = 0x00
	out[8] = 64
	out[9] = 6
	System.arraycopy(srcIp, 0, out, 12, 4)
	System.arraycopy(dstIp, 0, out, 16, 4)

	val ipCsum = DnsWire.ipv4Checksum(out, 0, 20)
	out[10] = ((ipCsum ushr 8) and 0xFF).toByte()
	out[11] = (ipCsum and 0xFF).toByte()

	out[20] = ((srcPort ushr 8) and 0xFF).toByte()
	out[21] = (srcPort and 0xFF).toByte()
	out[22] = ((dstPort ushr 8) and 0xFF).toByte()
	out[23] = (dstPort and 0xFF).toByte()

	writeU32(out, 24, seqNum)
	writeU32(out, 28, ackNum)

	out[32] = ((tcpHeaderLen / 4) shl 4).toByte()
	out[33] = (flags and 0xFF).toByte()
	out[34] = ((windowSize ushr 8) and 0xFF).toByte()
	out[35] = (windowSize and 0xFF).toByte()
	out[36] = 0x00
	out[37] = 0x00
	out[38] = 0x00
	out[39] = 0x00

	if (isSyn) {
		out[40] = 0x02
		out[41] = 0x04
		out[42] = ((tcpMss ushr 8) and 0xFF).toByte()
		out[43] = (tcpMss and 0xFF).toByte()
		if (winScale >= 0) {
			out[44] = 0x01
			out[45] = 0x03
			out[46] = 0x03
			out[47] = (winScale and 0xFF).toByte()
		}
	}

	if (payload.isNotEmpty())
		System.arraycopy(payload, 0, out, 20 + tcpHeaderLen, payload.size)

	val tcpCsum = tcpChecksum(srcIp, dstIp, out, 20, tcpTotalLen)
	out[36] = ((tcpCsum ushr 8) and 0xFF).toByte()
	out[37] = (tcpCsum and 0xFF).toByte()

	return out
}

// RFC 793 one's complement sum over 12-byte IPv4 pseudo-header + TCP segment
internal fun tcpChecksum(
	srcIp: ByteArray,
	dstIp: ByteArray,
	buf: ByteArray,
	tcpOffset: Int,
	tcpLen: Int,
): Int {
	var sum = 0
	sum += ((srcIp[0].toInt() and 0xFF) shl 8) or (srcIp[1].toInt() and 0xFF)
	sum += ((srcIp[2].toInt() and 0xFF) shl 8) or (srcIp[3].toInt() and 0xFF)
	sum += ((dstIp[0].toInt() and 0xFF) shl 8) or (dstIp[1].toInt() and 0xFF)
	sum += ((dstIp[2].toInt() and 0xFF) shl 8) or (dstIp[3].toInt() and 0xFF)
	sum += 6
	sum += tcpLen

	var i = tcpOffset
	val end = tcpOffset + tcpLen
	while (i < end - 1) {
		sum += ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
		i += 2
	}
	if (i < end)
		sum += (buf[i].toInt() and 0xFF) shl 8

	while ((sum ushr 16) != 0)
		sum = (sum and 0xFFFF) + (sum ushr 16)

	return sum.inv() and 0xFFFF
}

internal fun u16(b: ByteArray, off: Int): Int {
	return ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)
}

internal fun u32(b: ByteArray, off: Int): Long {
	return ((b[off].toLong() and 0xFFL) shl 24) or
		((b[off + 1].toLong() and 0xFFL) shl 16) or
		((b[off + 2].toLong() and 0xFFL) shl 8) or
		(b[off + 3].toLong() and 0xFFL)
}

internal fun writeU32(b: ByteArray, off: Int, v: Long) {
	b[off] = ((v ushr 24) and 0xFFL).toByte()
	b[off + 1] = ((v ushr 16) and 0xFFL).toByte()
	b[off + 2] = ((v ushr 8) and 0xFFL).toByte()
	b[off + 3] = (v and 0xFFL).toByte()
}

internal fun seqDiff(a: Long, b: Long): Int = a.toInt() - b.toInt()

internal fun formatIpv4(ip: ByteArray): String {
	return "${ip[0].toInt() and 0xFF}.${ip[1].toInt() and 0xFF}.${ip[2].toInt() and 0xFF}.${ip[3].toInt() and 0xFF}"
}
