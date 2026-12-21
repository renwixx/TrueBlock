package com.renwixx.trueadblocker.engine

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val BIN_MAGIC = 0x54424C33
private const val BIN_VERSION = 3

internal fun replaceFileAtomically(tmp: File, dst: File) {
	val moved = runCatching {
		Files.move(tmp.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING)
		true
	}.getOrDefault(false)
	if (!moved) {
		if (dst.exists())
			dst.delete()
		tmp.renameTo(dst)
	}
}

internal fun saveBinarySnapshot(cacheDir: File, binCacheFile: File, fp: String, snap: BlocklistSnapshot) {
	val tmp = File(cacheDir, "compiled_lists_v3.tmp")
	runCatching {
		val poolList = ArrayList<String>(64)
		val poolIdx = HashMap<String, Int>(64)
		fun idxOf(s: String): Int {
			return poolIdx.getOrPut(s) {
				poolList.add(s)
				poolList.size - 1
			}
		}

		for (v in snap.allowExact.values) idxOf(v)
		for (v in snap.allowZones.values) idxOf(v)
		for (v in snap.blockExact.values) idxOf(v)
		for (v in snap.blockZones.values) idxOf(v)
		for (list in snap.hostRouteAllows.values) for (r in list) idxOf(r.sourceTitle)
		for (list in snap.hostRouteBlocks.values) for (r in list) idxOf(r.sourceTitle)
		for (list in snap.tokenRouteAllows.values) for (r in list) idxOf(r.sourceTitle)
		for (list in snap.tokenRouteBlocks.values) for (r in list) idxOf(r.sourceTitle)
		for (r in snap.fallbackRouteBlocks) idxOf(r.sourceTitle)

		DataOutputStream(BufferedOutputStream(tmp.outputStream(), 64 * 1024)).use { out ->
			out.writeInt(BIN_MAGIC)
			out.writeInt(BIN_VERSION)
			writeLongString(out, fp)

			out.writeInt(poolList.size)
			for (s in poolList)
				out.writeUTF(s)

			fun writeDomainMap(m: Map<String, String>) {
				out.writeInt(m.size)
				for ((k, v) in m) {
					out.writeUTF(k)
					out.writeInt(poolIdx[v] ?: 0)
				}
			}

			fun writeRouteList(list: List<FastRouteRule>) {
				out.writeInt(list.size)
				for (r in list) {
					out.writeUTF(r.pattern)
					out.writeBoolean(r.isHostAnchored)
					out.writeBoolean(r.isWebSocketOnly)
					out.writeInt(poolIdx[r.sourceTitle] ?: 0)
					out.writeUTF(r.displayRule)
					out.writeInt(r.typeMask)
					out.writeByte(r.partyMode)
				}
			}

			fun writeRouteMap(m: Map<String, List<FastRouteRule>>) {
				out.writeInt(m.size)
				for ((k, list) in m) {
					out.writeUTF(k)
					writeRouteList(list)
				}
			}

			writeDomainMap(snap.allowExact)
			writeDomainMap(snap.allowZones)
			writeDomainMap(snap.blockExact)
			writeDomainMap(snap.blockZones)
			writeRouteMap(snap.hostRouteAllows)
			writeRouteMap(snap.hostRouteBlocks)
			writeRouteMap(snap.tokenRouteAllows)
			writeRouteMap(snap.tokenRouteBlocks)
			writeRouteList(snap.fallbackRouteBlocks)

			out.writeInt(snap.genericCosmeticSelectors.size)
			for (sel in snap.genericCosmeticSelectors)
				out.writeUTF(sel)

			out.writeInt(snap.domainCosmeticMap.size)
			for ((dom, sels) in snap.domainCosmeticMap) {
				out.writeUTF(dom)
				out.writeInt(sels.size)
				for (sel in sels)
					out.writeUTF(sel)
			}

			out.writeInt(snap.domainCosmeticExceptions.size)
			for ((dom, sels) in snap.domainCosmeticExceptions) {
				out.writeUTF(dom)
				out.writeInt(sels.size)
				for (sel in sels)
					out.writeUTF(sel)
			}

			out.writeInt(snap.removeParams.size)
			for (rp in snap.removeParams)
				out.writeUTF(rp)

			out.writeInt(snap.domainCount)
			out.writeInt(snap.routeCount)
			out.writeInt(snap.cosmeticCount)
		}

		replaceFileAtomically(tmp, binCacheFile)
	}.onFailure {
		tmp.delete()
	}
}

internal fun loadBinarySnapshotIfValid(binCacheFile: File, expectedFp: String): BlocklistSnapshot? {
	if (!binCacheFile.exists())
		return null

	return runCatching {
		DataInputStream(BufferedInputStream(binCacheFile.inputStream(), 64 * 1024)).use { inp ->
			if (inp.readInt() != BIN_MAGIC)
				return null
			if (inp.readInt() != BIN_VERSION)
				return null
			if (readLongString(inp) != expectedFp)
				return null

			val poolSize = inp.readInt()
			val pool = Array(poolSize) { inp.readUTF() }

			fun readDomainMap(): Map<String, String> {
				val sz = inp.readInt()
				if (sz == 0)
					return emptyMap()
				val map = HashMap<String, String>((sz * 4 / 3) + 4)
				repeat(sz) {
					val k = inp.readUTF()
					val idx = inp.readInt()
					map[k] = pool.getOrElse(idx) { "" }
				}
				return map
			}

			fun readRouteList(): List<FastRouteRule> {
				val sz = inp.readInt()
				if (sz == 0)
					return emptyList()
				val list = ArrayList<FastRouteRule>(sz)
				repeat(sz) {
					val pat = inp.readUTF()
					val isHost = inp.readBoolean()
					val isWs = inp.readBoolean()
					val srcIdx = inp.readInt()
					val disp = inp.readUTF()
					val tMask = inp.readInt()
					val pMode = inp.readByte().toInt()
					list.add(FastRouteRule(pat, isHost, isWs, pool.getOrElse(srcIdx) { "" }, disp, tMask, pMode))
				}
				return list
			}

			fun readRouteMap(): Map<String, List<FastRouteRule>> {
				val sz = inp.readInt()
				if (sz == 0)
					return emptyMap()
				val map = HashMap<String, List<FastRouteRule>>((sz * 4 / 3) + 4)
				repeat(sz) {
					val k = inp.readUTF()
					map[k] = readRouteList()
				}
				return map
			}

			val allowExact = readDomainMap()
			val allowZones = readDomainMap()
			val blockExact = readDomainMap()
			val blockZones = readDomainMap()
			val hostRouteAllows = readRouteMap()
			val hostRouteBlocks = readRouteMap()
			val tokenRouteAllows = readRouteMap()
			val tokenRouteBlocks = readRouteMap()
			val fallbackRoutes = readRouteList()

			val genCosSz = inp.readInt()
			val genCos = if (genCosSz == 0) emptyList() else List(genCosSz) { inp.readUTF() }

			val domCosSz = inp.readInt()
			val domCos = if (domCosSz == 0) {
				emptyMap()
			} else {
				val map = HashMap<String, List<String>>((domCosSz * 4 / 3) + 4)
				repeat(domCosSz) {
					val dom = inp.readUTF()
					val cnt = inp.readInt()
					map[dom] = List(cnt) { inp.readUTF() }
				}
				map
			}

			val domExSz = inp.readInt()
			val domEx = if (domExSz == 0) {
				emptyMap()
			} else {
				val map = HashMap<String, Set<String>>((domExSz * 4 / 3) + 4)
				repeat(domExSz) {
					val dom = inp.readUTF()
					val cnt = inp.readInt()
					val set = HashSet<String>((cnt * 4 / 3) + 2)
					repeat(cnt) { set.add(inp.readUTF()) }
					map[dom] = set
				}
				map
			}

			val rpSz = inp.readInt()
			val rps = if (rpSz == 0) {
				emptySet()
			} else {
				val set = HashSet<String>((rpSz * 4 / 3) + 4)
				repeat(rpSz) { set.add(inp.readUTF()) }
				set
			}

			val domCnt = inp.readInt()
			val rtCnt = inp.readInt()
			val cosCnt = inp.readInt()

			BlocklistSnapshot(
				allowExact = allowExact,
				allowZones = allowZones,
				blockExact = blockExact,
				blockZones = blockZones,
				hostRouteAllows = hostRouteAllows,
				hostRouteBlocks = hostRouteBlocks,
				tokenRouteAllows = tokenRouteAllows,
				tokenRouteBlocks = tokenRouteBlocks,
				fallbackRouteBlocks = fallbackRoutes,
				genericCosmeticSelectors = genCos,
				domainCosmeticMap = domCos,
				domainCosmeticExceptions = domEx,
				removeParams = rps,
				domainCount = domCnt,
				routeCount = rtCnt,
				cosmeticCount = cosCnt,
			)
		}
	}.getOrNull()
}

private fun writeLongString(out: DataOutputStream, s: String) {
	val bytes = s.toByteArray(Charsets.UTF_8)
	out.writeInt(bytes.size)
	out.write(bytes)
}

private fun readLongString(inp: DataInputStream): String {
	val len = inp.readInt()
	if (len <= 0)
		return ""
	if (len > 4 * 1024 * 1024)
		throw IllegalStateException("Corrupt header length")
	val bytes = ByteArray(len)
	inp.readFully(bytes)

	return String(bytes, Charsets.UTF_8)
}
