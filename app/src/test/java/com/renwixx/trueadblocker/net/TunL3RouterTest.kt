package com.renwixx.trueadblocker.net

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.renwixx.trueadblocker.data.AppConfig
import com.renwixx.trueadblocker.data.AppDatabase
import com.renwixx.trueadblocker.data.ProxyProfile
import com.renwixx.trueadblocker.engine.RuleEngine
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class TunL3RouterTest {
	private lateinit var ctx: Context
	private lateinit var db: AppDatabase

	@Before
	fun setUp() {
		ctx = ApplicationProvider.getApplicationContext()
		db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
			.allowMainThreadQueries()
			.build()
	}

	@After
	fun tearDown() {
		db.close()
	}

	@Test
	fun handleIpv4Packet_unknownFlowWithAck_repliesWithRstUsingAckAsSeq() {
		// Given
		val tunOut = LinkedBlockingQueue<ByteArray>()
		val router = createRouter(tunOut = tunOut)
		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val remoteIp = byteArrayOf(149.toByte(), 154.toByte(), 167.toByte(), 51)
		val staleAck = TunL3Router.buildIpv4TcpPacket(clientIp, remoteIp, 54321, 443, 900_001L, 777_123L, TunL3Router.FLAG_PSH or TunL3Router.FLAG_ACK, "PING".toByteArray())

		// When
		router.handleIpv4Packet(staleAck, staleAck.size)
		val actualRst = tunOut.poll(500, TimeUnit.MILLISECONDS)
		router.closeAll()

		// Then
		assertNotNull(actualRst)
		assertEquals(TunL3Router.FLAG_RST, actualRst!![33].toInt() and 0xFF)
		assertEquals(777_123L, TunL3Router.u32(actualRst, 24))
	}

	@Test
	fun handleIpv4Packet_unknownFlowWithoutAck_repliesWithRstAckCoveringPayloadLength() {
		// Given
		val tunOut = LinkedBlockingQueue<ByteArray>()
		val router = createRouter(tunOut = tunOut)
		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val remoteIp = byteArrayOf(149.toByte(), 154.toByte(), 167.toByte(), 51)
		val staleNoAck = TunL3Router.buildIpv4TcpPacket(clientIp, remoteIp, 54322, 443, 500L, 0L, TunL3Router.FLAG_PSH, "ABCD".toByteArray())

		// When
		router.handleIpv4Packet(staleNoAck, staleNoAck.size)
		val actualRst = tunOut.poll(500, TimeUnit.MILLISECONDS)
		router.closeAll()

		// Then
		assertNotNull(actualRst)
		assertEquals(TunL3Router.FLAG_RST or TunL3Router.FLAG_ACK, actualRst!![33].toInt() and 0xFF)
		assertEquals(504L, TunL3Router.u32(actualRst, 28))
	}

	@Test
	fun handleIpv4Packet_synToLocalMitmProxyPort_repliesWithImmediateRstAck() {
		// Given
		val tunOut = LinkedBlockingQueue<ByteArray>()
		val router = createRouter(tunOut = tunOut, localProxyPort = 18888)
		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val loopSyn = TunL3Router.buildIpv4TcpPacket(clientIp, byteArrayOf(127, 0, 0, 1), 54323, 18888, 100L, 0L, TunL3Router.FLAG_SYN, ByteArray(0))

		// When
		router.handleIpv4Packet(loopSyn, loopSyn.size)
		val actualRst = tunOut.poll(500, TimeUnit.MILLISECONDS)
		router.closeAll()

		// Then
		assertNotNull(actualRst)
		assertEquals(TunL3Router.FLAG_RST or TunL3Router.FLAG_ACK, actualRst!![33].toInt() and 0xFF)
	}

	@Test
	fun handleIpv4Packet_udpPort53_dispatchesToDnsCallback() {
		// Given
		val dnsDispatched = LinkedBlockingQueue<IpUdpFrame>()
		val router = createRouter(onDnsFrame = { dnsDispatched.offer(it) })
		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val dnsUdp = DnsWire.buildIpv4Udp(clientIp, byteArrayOf(10, 111, 222.toByte(), 1), 53000, 53, DnsWire.buildDnsQueryWire("a.b", DnsWire.TYPE_A))

		// When
		router.handleIpv4Packet(dnsUdp, dnsUdp.size)
		val actualFrame = dnsDispatched.poll(500, TimeUnit.MILLISECONDS)
		router.closeAll()

		// Then
		assertNotNull(actualFrame)
		assertEquals(53, actualFrame!!.dstPort)
	}

	@Test
	fun handleIpv4Packet_mappedBlockedDomain_resetsTcpAndDropsUdp() = runBlocking {
		// Given
		val engine = RuleEngine(ctx, db)
		engine.importLocalListFile("l3_blk", "L3 Block", "||blocked-l3.example.test^\n")
		DnsWire.recordIpHost("203.0.113.99", "blocked-l3.example.test")
		val tunOut = LinkedBlockingQueue<ByteArray>()
		val blockedHits = AtomicInteger(0)
		val router = createRouter(tunOut = tunOut, onBlockedHit = { blockedHits.incrementAndGet() }, engine = engine)
		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val blockedIp = byteArrayOf(203.toByte(), 0, 113, 99)

		// When
		val syn = TunL3Router.buildIpv4TcpPacket(clientIp, blockedIp, 52000, 443, 100L, 0L, TunL3Router.FLAG_SYN, ByteArray(0))
		router.handleIpv4Packet(syn, syn.size)
		val actualRst = tunOut.poll(500, TimeUnit.MILLISECONDS)
		val udp = DnsWire.buildIpv4Udp(clientIp, blockedIp, 52001, 443, "QUIC".toByteArray())
		router.handleIpv4Packet(udp, udp.size)
		val actualUdpOut = tunOut.poll(150, TimeUnit.MILLISECONDS)
		router.closeAll()

		// Then
		assertNotNull(actualRst)
		assertEquals(TunL3Router.FLAG_RST or TunL3Router.FLAG_ACK, actualRst!![33].toInt() and 0xFF)
		assertNull(actualUdpOut)
		assertEquals(2, blockedHits.get())
	}

	@Test
	fun handleIpv4Packet_localDnsOverTcp_framesAndReturnsSyntheticReply() {
		// Given
		val tunOut = LinkedBlockingQueue<ByteArray>()
		val router = createRouter(
			configProvider = { AppConfig(vpnDnsIp = "10.111.222.1") },
			tunOut = tunOut,
			localDnsTcpHandler = { rawQ, _ -> DnsWire.buildSyntheticBlockedDns(rawQ, DnsWire.parseDnsQuery(rawQ)!!) },
		)
		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val dnsIp = byteArrayOf(10, 111, 222.toByte(), 1)
		val cPort = 51000
		var cSeq = 1000L

		// When
		val syn = TunL3Router.buildIpv4TcpPacket(clientIp, dnsIp, cPort, 53, cSeq, 0L, TunL3Router.FLAG_SYN, ByteArray(0))
		router.handleIpv4Packet(syn, syn.size)
		cSeq++
		val synAck = tunOut.poll(2, TimeUnit.SECONDS)!!
		val sSeq = (TunL3Router.u32(synAck, 24) + 1L) and 0xFFFFFFFFL

		val rawQuery = DnsWire.buildDnsQueryWire("blocked.test", DnsWire.TYPE_A)
		val framedQuery = ByteArray(2 + rawQuery.size).also {
			it[0] = (rawQuery.size ushr 8).toByte()
			it[1] = rawQuery.size.toByte()
			System.arraycopy(rawQuery, 0, it, 2, rawQuery.size)
		}
		val dataPkt = TunL3Router.buildIpv4TcpPacket(clientIp, dnsIp, cPort, 53, cSeq, sSeq, TunL3Router.FLAG_PSH or TunL3Router.FLAG_ACK, framedQuery)
		router.handleIpv4Packet(dataPkt, dataPkt.size)
		cSeq += framedQuery.size

		var actualPayload: ByteArray? = null
		val deadline = System.currentTimeMillis() + 2500L
		while (actualPayload == null && System.currentTimeMillis() < deadline) {
			val p = tunOut.poll(200, TimeUnit.MILLISECONDS) ?: continue
			val ihl = (p[0].toInt() and 0x0F) * 4
			val dataOff = ((p[ihl + 12].toInt() ushr 4) and 0x0F) * 4
			if (p.size > ihl + dataOff)
				actualPayload = p.copyOfRange(ihl + dataOff, p.size)
		}
		val fin = TunL3Router.buildIpv4TcpPacket(clientIp, dnsIp, cPort, 53, cSeq, sSeq + (actualPayload?.size ?: 0), TunL3Router.FLAG_FIN or TunL3Router.FLAG_ACK, ByteArray(0))
		router.handleIpv4Packet(fin, fin.size)
		router.closeAll()

		// Then
		assertNotNull(actualPayload)
		val actualReplyLen = ((actualPayload!![0].toInt() and 0xFF) shl 8) or (actualPayload[1].toInt() and 0xFF)
		assertEquals(actualPayload.size - 2, actualReplyLen)
		assertEquals(rawQuery[0], actualPayload[2])
		assertEquals(rawQuery[1], actualPayload[3])
	}

	@Test
	fun handleIpv4Packet_outOfOrderTcpUploadAndLargeDownload_reassemblesAndTransfersExactBytes() {
		// Given
		val expectedServerPayload = ByteArray(120_000) { i -> ((i * 31 + 7) and 0xFF).toByte() }
		val expectedUpload = ByteArray(3072) { i -> ((i * 13 + 3) and 0xFF).toByte() }
		val actualUploaded = ByteArrayOutputStream()
		val tcpServer = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
		val srvPort = tcpServer.localPort
		val serverThread = Thread {
			tcpServer.use { srv ->
				srv.accept().use { s ->
					val inp = s.getInputStream()
					val buf = ByteArray(2048)
					while (actualUploaded.size() < expectedUpload.size) {
						val n = inp.read(buf)
						if (n <= 0) break
						actualUploaded.write(buf, 0, n)
					}
					s.getOutputStream().write(expectedServerPayload)
					s.getOutputStream().flush()
				}
			}
		}.apply { isDaemon = true; start() }

		val tunOut = LinkedBlockingQueue<ByteArray>()
		val router = createRouter(tunOut = tunOut, protectSocket = false, tunMtu = 1400)
		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val loopback = byteArrayOf(127, 0, 0, 1)
		val cPort = 51999
		var cSeq = 10_000L

		// When
		val syn = TunL3Router.buildIpv4TcpPacket(clientIp, loopback, cPort, srvPort, cSeq, 0L, TunL3Router.FLAG_SYN, ByteArray(0), 1360, 7, 512)
		router.handleIpv4Packet(syn, syn.size)
		cSeq++
		val synAck = tunOut.poll(3, TimeUnit.SECONDS)!!
		var expectedServerSeq = (TunL3Router.u32(synAck, 24) + 1L) and 0xFFFFFFFFL
		val hsAck = TunL3Router.buildIpv4TcpPacket(clientIp, loopback, cPort, srvPort, cSeq, expectedServerSeq, TunL3Router.FLAG_ACK, ByteArray(0), windowSize = 512)
		router.handleIpv4Packet(hsAck, hsAck.size)

		val p2 = TunL3Router.buildIpv4TcpPacket(clientIp, loopback, cPort, srvPort, cSeq + 1024, expectedServerSeq, TunL3Router.FLAG_PSH or TunL3Router.FLAG_ACK, expectedUpload.copyOfRange(1024, 2048), windowSize = 512)
		val p3 = TunL3Router.buildIpv4TcpPacket(clientIp, loopback, cPort, srvPort, cSeq + 2048, expectedServerSeq, TunL3Router.FLAG_PSH or TunL3Router.FLAG_ACK, expectedUpload.copyOfRange(2048, 3072), windowSize = 512)
		val p1 = TunL3Router.buildIpv4TcpPacket(clientIp, loopback, cPort, srvPort, cSeq, expectedServerSeq, TunL3Router.FLAG_PSH or TunL3Router.FLAG_ACK, expectedUpload.copyOfRange(0, 1024), windowSize = 512)
		router.handleIpv4Packet(p2, p2.size)
		router.handleIpv4Packet(p3, p3.size)
		router.handleIpv4Packet(p1, p1.size)
		router.handleIpv4Packet(p1, p1.size)
		cSeq += expectedUpload.size

		val actualDownloaded = ByteArrayOutputStream()
		val deadline = System.currentTimeMillis() + 5000L
		while (actualDownloaded.size() < expectedServerPayload.size && System.currentTimeMillis() < deadline) {
			val pkt = tunOut.poll(200, TimeUnit.MILLISECONDS) ?: continue
			if ((pkt[9].toInt() and 0xFF) != 6) continue
			val ihl = (pkt[0].toInt() and 0x0F) * 4
			val dataOff = ((pkt[ihl + 12].toInt() ushr 4) and 0x0F) * 4
			val pLen = pkt.size - ihl - dataOff
			if (pLen > 0 && TunL3Router.u32(pkt, ihl + 4) == expectedServerSeq) {
				actualDownloaded.write(pkt, ihl + dataOff, pLen)
				expectedServerSeq = (expectedServerSeq + pLen.toLong()) and 0xFFFFFFFFL
				val ack = TunL3Router.buildIpv4TcpPacket(clientIp, loopback, cPort, srvPort, cSeq, expectedServerSeq, TunL3Router.FLAG_ACK, ByteArray(0), windowSize = 512)
				router.handleIpv4Packet(ack, ack.size)
			}
		}
		serverThread.join(2000)
		router.closeAll()

		// Then
		assertArrayEquals(expectedUpload, actualUploaded.toByteArray())
		assertArrayEquals(expectedServerPayload, actualDownloaded.toByteArray())
	}

	@Test
	fun handleIpv4Packet_reverseOrderedUdpFragments_reassemblesAndEchoesPayload() {
		// Given
		val udpServer = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
		val udpPort = udpServer.localPort
		val udpThread = Thread {
			udpServer.use { ds ->
				ds.soTimeout = 3000
				val buf = ByteArray(65535)
				val dp = DatagramPacket(buf, buf.size)
				ds.receive(dp)
				ds.send(DatagramPacket(dp.data, dp.length, dp.address, dp.port))
			}
		}.apply { isDaemon = true; start() }

		val tunOut = LinkedBlockingQueue<ByteArray>()
		val router = createRouter(tunOut = tunOut, protectDatagram = false, tunMtu = 1400)
		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val loopback = byteArrayOf(127, 0, 0, 1)
		val expectedMsg = ByteArray(3000) { i -> ((i * 17 + 5) and 0xFF).toByte() }

		// When
		val outboundFrags = TunL3Router.buildIpv4UdpFrames(clientIp, loopback, 54321, udpPort, expectedMsg, 1400, AtomicInteger(777))
		for (frag in outboundFrags.reversed())
			router.handleIpv4Packet(frag, frag.size)

		val reconstructed = ByteArray(8 + expectedMsg.size)
		var gotFinal = false
		val deadline = System.currentTimeMillis() + 3000L
		while (!gotFinal && System.currentTimeMillis() < deadline) {
			val f = tunOut.poll(200, TimeUnit.MILLISECONDS) ?: continue
			if ((f[9].toInt() and 0xFF) != 17) continue
			val fragField = TunL3Router.u16(f, 6)
			val isMore = (fragField and 0x2000) != 0
			val fragOff = (fragField and 0x1FFF) * 8
			System.arraycopy(f, 20, reconstructed, fragOff, f.size - 20)
			if (!isMore) gotFinal = true
		}
		udpThread.join(2000)
		router.closeAll()

		// Then
		assertTrue(gotFinal)
		assertArrayEquals(expectedMsg, reconstructed.copyOfRange(8, reconstructed.size))
	}

	@Test
	fun handleIpv4Packet_dupSynThreeDupAcksAndInWindowRst_resendsSynAckRetransmitsAndClosesFlow() {
		// Given
		val srv = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
		val srvPort = srv.localPort
		val srvThread = Thread {
			srv.use { s ->
				s.soTimeout = 3000
				s.accept().use { c ->
					c.getOutputStream().write("FAST_RETRANSMIT_DATA".toByteArray(Charsets.US_ASCII))
					c.getOutputStream().flush()
					Thread.sleep(600)
				}
			}
		}.apply { isDaemon = true; start() }

		val tunOut = LinkedBlockingQueue<ByteArray>()
		val router = createRouter(tunOut = tunOut)
		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val loopback = byteArrayOf(127, 0, 0, 1)
		val cPort = 52100
		val initSeq = 5000L

		// When
		val syn = TunL3Router.buildIpv4TcpPacket(clientIp, loopback, cPort, srvPort, initSeq, 0L, TunL3Router.FLAG_SYN, ByteArray(0), windowSize = 4096)
		router.handleIpv4Packet(syn, syn.size)
		val synAck1 = tunOut.poll(2, TimeUnit.SECONDS)!!
		val serverDataSeq = (TunL3Router.u32(synAck1, 24) + 1L) and 0xFFFFFFFFL

		router.handleIpv4Packet(syn, syn.size)
		val actualDupSynAck = tunOut.poll(500, TimeUnit.MILLISECONDS)

		var firstDataPkt: ByteArray? = null
		val dataDeadline = System.currentTimeMillis() + 2000L
		while (firstDataPkt == null && System.currentTimeMillis() < dataDeadline) {
			val p = tunOut.poll(100, TimeUnit.MILLISECONDS) ?: continue
			val ihl = (p[0].toInt() and 0x0F) * 4
			val dOff = ((p[ihl + 12].toInt() ushr 4) and 0x0F) * 4
			if (p.size > ihl + dOff) firstDataPkt = p
		}

		val dupAck = TunL3Router.buildIpv4TcpPacket(clientIp, loopback, cPort, srvPort, initSeq + 1L, serverDataSeq, TunL3Router.FLAG_ACK, ByteArray(0), windowSize = 4096)
		repeat(4) { router.handleIpv4Packet(dupAck, dupAck.size) }

		var actualRetransmitted = false
		val rtxDeadline = System.currentTimeMillis() + 500L
		while (!actualRetransmitted && System.currentTimeMillis() < rtxDeadline) {
			val p = tunOut.poll(100, TimeUnit.MILLISECONDS) ?: continue
			val ihl = (p[0].toInt() and 0x0F) * 4
			val dOff = ((p[ihl + 12].toInt() ushr 4) and 0x0F) * 4
			if (p.size > ihl + dOff && TunL3Router.u32(p, ihl + 4) == serverDataSeq)
				actualRetransmitted = true
		}

		val rst = TunL3Router.buildIpv4TcpPacket(clientIp, loopback, cPort, srvPort, initSeq + 1L, serverDataSeq, TunL3Router.FLAG_RST, ByteArray(0))
		router.handleIpv4Packet(rst, rst.size)
		tunOut.clear()
		router.handleIpv4Packet(dupAck, dupAck.size)
		val actualAfterCloseRst = tunOut.poll(500, TimeUnit.MILLISECONDS)
		router.closeAll()
		srvThread.join(1500)

		// Then
		assertNotNull(actualDupSynAck)
		assertEquals(TunL3Router.FLAG_SYN or TunL3Router.FLAG_ACK, actualDupSynAck!![33].toInt() and 0xFF)
		assertNotNull(firstDataPkt)
		assertTrue(actualRetransmitted)
		assertNotNull(actualAfterCloseRst)
		assertTrue((actualAfterCloseRst!![33].toInt() and TunL3Router.FLAG_RST) != 0)
	}

	@Test
	fun handleIpv4Packet_socks5UdpRelayAndHttpProxyLeakGuard_relaysViaSocks5AndBlocksUdpLeak() {
		// Given
		val targetUdpHits = AtomicInteger(0)
		val targetUdpServer = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
		val targetUdpPort = targetUdpServer.localPort
		val targetThread = Thread {
			targetUdpServer.use { ds ->
				ds.soTimeout = 3000
				val buf = ByteArray(4096)
				while (!Thread.currentThread().isInterrupted) {
					val dp = DatagramPacket(buf, buf.size)
					try { ds.receive(dp) } catch (_: Throwable) { break }
					targetUdpHits.incrementAndGet()
					val echoed = "RELAY_OK:".toByteArray(Charsets.US_ASCII) + dp.data.copyOfRange(0, dp.length)
					ds.send(DatagramPacket(echoed, echoed.size, dp.address, dp.port))
				}
			}
		}.apply { isDaemon = true; start() }

		val socksUdpRelay = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
		val socksUdpPort = socksUdpRelay.localPort
		val relayThread = Thread {
			socksUdpRelay.use { relay ->
				relay.soTimeout = 3000
				val buf = ByteArray(8192)
				var clientAddr: InetAddress? = null
				var clientPort = 0
				while (!Thread.currentThread().isInterrupted) {
					val dp = DatagramPacket(buf, buf.size)
					try { relay.receive(dp) } catch (_: Throwable) { break }
					if (dp.port != targetUdpPort) {
						clientAddr = dp.address
						clientPort = dp.port
						val unwrapped = UpstreamProxy.unwrapSocks5UdpPacket(buf, dp.length) ?: continue
						relay.send(DatagramPacket(unwrapped.payload, unwrapped.payload.size, InetAddress.getByAddress(unwrapped.srcIp), unwrapped.srcPort))
					} else if (clientAddr != null && clientPort > 0) {
						val wrapped = UpstreamProxy.wrapSocks5UdpPayload(byteArrayOf(127, 0, 0, 1), targetUdpPort, buf.copyOfRange(0, dp.length))
						relay.send(DatagramPacket(wrapped, wrapped.size, clientAddr, clientPort))
					}
				}
			}
		}.apply { isDaemon = true; start() }

		val socksTcpServer = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
		val socksTcpPort = socksTcpServer.localPort
		val socksCtrlThread = Thread {
			socksTcpServer.use { srv ->
				srv.soTimeout = 3000
				repeat(2) {
					val client = runCatching { srv.accept() }.getOrNull() ?: return@repeat
					Thread {
						client.use { c ->
							val inp = DataInputStream(c.getInputStream())
							val out = DataOutputStream(c.getOutputStream())
							inp.readUnsignedByte()
							inp.readFully(ByteArray(inp.readUnsignedByte()))
							out.write(byteArrayOf(0x05, 0x00))
							out.flush()
							val cmdHead = ByteArray(4)
							inp.readFully(cmdHead)
							when (cmdHead[3].toInt() and 0xFF) {
								0x01 -> inp.readFully(ByteArray(6))
								0x03 -> inp.readFully(ByteArray(inp.readUnsignedByte() + 2))
								0x04 -> inp.readFully(ByteArray(18))
							}
							if ((cmdHead[1].toInt() and 0xFF) == 0x03) {
								out.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, ((socksUdpPort ushr 8) and 0xFF).toByte(), (socksUdpPort and 0xFF).toByte()))
								out.flush()
								runCatching { inp.read() }
							} else if ((cmdHead[1].toInt() and 0xFF) == 0x01) {
								out.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0, 53))
								out.flush()
								val rawQ = ByteArray(inp.readUnsignedShort())
								inp.readFully(rawQ)
								val parsed = DnsWire.parseDnsQuery(rawQ)!!
								val qSec = rawQ.copyOfRange(12, parsed.questionEndOffset)
								val dnsResp = ByteArrayOutputStream().apply {
									write(rawQ[0].toInt()); write(rawQ[1].toInt()); write(0x81); write(0x80)
									write(byteArrayOf(0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00))
									write(qSec)
									write(byteArrayOf(0xC0.toByte(), 0x0C, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x3C, 0x00, 0x04))
									write(byteArrayOf(198.toByte(), 51, 100, 42))
								}.toByteArray()
								out.writeShort(dnsResp.size)
								out.write(dnsResp)
								out.flush()
							}
						}
					}.apply { isDaemon = true; start() }
				}
			}
		}.apply { isDaemon = true; start() }

		val socksProfile = ProxyProfile(id = "socks_udp", name = "Full SOCKS5", isEnabled = true, type = "SOCKS5", host = "127.0.0.1", port = socksTcpPort, isRemoteDns = true, isUdpRelay = true, isBlockUdpFallback = true, isAllApps = true)
		val httpProfile = ProxyProfile(id = "http_only", name = "HTTP Proxy", isEnabled = true, type = "HTTP", host = "127.0.0.1", port = socksTcpPort, isBlockUdpFallback = true, isAllApps = true)
		val tunOut = LinkedBlockingQueue<ByteArray>()
		var liveCfg = AppConfig(proxies = listOf(socksProfile))
		val router = createRouter(configProvider = { liveCfg }, tunOut = tunOut)

		// When
		val dnsQuery = DnsWire.buildDnsQueryWire("proxied.service.test", DnsWire.TYPE_A)
		val actualDnsOverProxy = UpstreamProxy.queryDnsOverProxyTcp(socksProfile, dnsQuery, "9.9.9.9", 2500, { true })

		val clientIp = byteArrayOf(10, 111, 222.toByte(), 2)
		val dstIp = byteArrayOf(127, 0, 0, 1)
		val reqBytes = "STUN_PING".toByteArray(Charsets.US_ASCII)
		val udpPkt = DnsWire.buildIpv4Udp(clientIp, dstIp, 55111, targetUdpPort, reqBytes)
		router.handleIpv4Packet(udpPkt, udpPkt.size)
		val actualEchoFrame = tunOut.poll(3, TimeUnit.SECONDS)

		liveCfg = AppConfig(proxies = listOf(httpProfile))
		val leakAttempt = DnsWire.buildIpv4Udp(clientIp, dstIp, 55112, targetUdpPort, reqBytes)
		router.handleIpv4Packet(leakAttempt, leakAttempt.size)
		val actualLeakFrame = tunOut.poll(250, TimeUnit.MILLISECONDS)

		router.closeAll()
		runCatching { socksUdpRelay.close() }
		runCatching { targetUdpServer.close() }
		runCatching { socksTcpServer.close() }
		socksCtrlThread.join(1000)
		relayThread.join(1000)
		targetThread.join(1000)

		// Then
		assertNotNull(actualDnsOverProxy)
		assertEquals(listOf("198.51.100.42"), DnsWire.inspectDnsAnswer(actualDnsOverProxy!!, "proxied.service.test").ipv4Addresses)
		assertNotNull(actualEchoFrame)
		val parsedEcho = DnsWire.parseIpv4Udp(actualEchoFrame!!, actualEchoFrame.size)
		assertEquals("RELAY_OK:STUN_PING", String(parsedEcho!!.payload, Charsets.US_ASCII))
		assertNull(actualLeakFrame)
		assertEquals(1, targetUdpHits.get())
	}

	@Test
	fun handleIpv6Packet_tcpSynAndUdp_repliesImmediatelyWithTcpRstAndIcmpv6Unreachable() {
		// Given
		val tunOut = LinkedBlockingQueue<ByteArray>()
		val router = createRouter(tunOut = tunOut)
		val srcV6 = InetAddress.getByName("fd00:1:fd00::2").address
		val dstV6 = InetAddress.getByName("2001:67c:4e8:f002::a").address
		val synV6 = ByteArray(60).apply {
			this[0] = 0x60; this[5] = 20; this[6] = 6; this[7] = 64
			System.arraycopy(srcV6, 0, this, 8, 16)
			System.arraycopy(dstV6, 0, this, 24, 16)
			this[40] = 0xD4.toByte(); this[41] = 0x31; this[42] = 0x01; this[43] = 0xBB.toByte()
			this[47] = 100; this[52] = 0x50; this[53] = TunL3Router.FLAG_SYN.toByte()
		}
		val udpV6 = ByteArray(56).apply {
			this[0] = 0x60; this[5] = 16; this[6] = 17; this[7] = 64
			System.arraycopy(srcV6, 0, this, 8, 16)
			System.arraycopy(dstV6, 0, this, 24, 16)
		}

		// When
		router.handleIpv6Packet(synV6, synV6.size)
		val actualRstV6 = tunOut.poll(500, TimeUnit.MILLISECONDS)
		router.handleIpv6Packet(udpV6, udpV6.size)
		val actualUnreach = tunOut.poll(500, TimeUnit.MILLISECONDS)
		router.closeAll()

		// Then
		assertNotNull(actualRstV6)
		assertEquals(6, actualRstV6!![6].toInt() and 0xFF)
		assertTrue((actualRstV6[53].toInt() and TunL3Router.FLAG_RST) != 0)
		assertEquals(0, TunL3Router.ipv6UpperChecksum(dstV6, srcV6, 6, actualRstV6, 40, 20))
		assertNotNull(actualUnreach)
		assertEquals(58, actualUnreach!![6].toInt() and 0xFF)
		assertEquals(1, actualUnreach[40].toInt() and 0xFF)
		assertEquals(1, actualUnreach[41].toInt() and 0xFF)
		assertEquals(0, TunL3Router.ipv6UpperChecksum(dstV6, srcV6, 58, actualUnreach, 40, actualUnreach.size - 40))
	}

	private fun createRouter(
		configProvider: () -> AppConfig = { AppConfig() },
		tunOut: LinkedBlockingQueue<ByteArray> = LinkedBlockingQueue(),
		protectSocket: Boolean = true,
		protectDatagram: Boolean = true,
		tunMtu: Int = 1500,
		localProxyPort: Int = 0,
		onBlockedHit: () -> Unit = {},
		engine: RuleEngine? = null,
		onDnsFrame: ((IpUdpFrame) -> Unit)? = null,
		localDnsTcpHandler: ((ByteArray, String) -> ByteArray?)? = null,
	): TunL3Router {
		return TunL3Router(
			_configProvider = configProvider,
			_pushTraffic = {},
			_cm = null,
			_pm = null,
			_protectSocket = { protectSocket },
			_protectDatagram = { protectDatagram },
			_transportProvider = { true to false },
			_onBlockedHit = onBlockedHit,
			_writeTunPacket = { pkt -> tunOut.offer(pkt) },
			tunMtu = tunMtu,
			_engine = engine,
			_localProxyPortProvider = { localProxyPort },
			_onDnsFrame = onDnsFrame,
			_localDnsTcpHandler = localDnsTcpHandler,
		)
	}
}
