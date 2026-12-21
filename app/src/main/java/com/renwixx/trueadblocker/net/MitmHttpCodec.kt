package com.renwixx.trueadblocker.net

import com.renwixx.trueadblocker.engine.PrivacySanitizer
import com.renwixx.trueadblocker.engine.RuleEngine
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.Base64


internal data class HtmlForwardOutcome(
	val isKeepAlive: Boolean,
	val isInjected: Boolean,
	val originalHtml: String,
)

private const val MAX_COSMETIC_HTML_BYTES = 1_572_864

// Valid 42-byte 1x1 transparent GIF (uBlock noopimg resource)
private val TRANSPARENT_GIF_1X1: ByteArray = Base64.getDecoder().decode(
	"R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7"
)

private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "avif", "bmp", "heic", "heif")
private val VIDEO_EXTS = setOf("mp4", "webm", "m3u8", "ts", "mkv", "mov", "avi", "m4v", "flv", "3gp", "mpd")
private val AUDIO_EXTS = setOf("mp3", "ogg", "wav", "flac", "m4a", "aac", "opus", "weba", "wma", "mid")
private val FILE_EXTS = setOf(
	"apk", "aab", "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "pdf", "doc", "docx",
	"xls", "xlsx", "ppt", "pptx", "epub", "exe", "msi", "dmg", "iso", "bin", "deb", "rpm",
	"wasm", "ttf", "otf", "woff", "woff2", "csv", "rtf",
)

fun classifyResponseType(
	pathAndQuery: String,
	contentTypeHeader: String,
	contentDisposition: String = "",
	secDest: String = "",
	acceptHeader: String = "",
): Pair<String, String> {
	val mime = contentTypeHeader.substringBefore(';').trim().lowercase()
	val dispExt = extractDispositionExt(contentDisposition)
	val pathExt = extractUrlExt(pathAndQuery)
	val mimeExt = mimeToExt(mime)
	val ext = dispExt.ifEmpty { pathExt }.ifEmpty { mimeExt }

	val isAttachment = contentDisposition.contains("attachment", ignoreCase = true)
	val category = when {
		mime.startsWith("image/") -> "image"
		mime.startsWith("video/") || mime == "application/vnd.apple.mpegurl" || mime == "application/dash+xml" -> "video"
		mime.startsWith("audio/") -> "audio"
		isAttachment || mime == "application/octet-stream" || mime == "application/pdf" ||
			mime == "application/zip" || mime == "application/x-zip-compressed" ||
			mime == "application/gzip" || mime == "application/x-7z-compressed" ||
			mime == "application/x-rar-compressed" || mime == "application/vnd.android.package-archive" ||
			mime.startsWith("font/") -> "file"
		mime.startsWith("text/") || mime == "application/json" || mime == "application/javascript" ||
			mime == "application/x-javascript" || mime == "application/xml" ||
			mime.endsWith("+json") || mime.endsWith("+xml") || mime == "application/x-www-form-urlencoded" -> "default"
		ext in IMAGE_EXTS -> "image"
		ext in VIDEO_EXTS -> "video"
		ext in AUDIO_EXTS -> "audio"
		ext in FILE_EXTS -> "file"
		secDest.equals("image", ignoreCase = true) -> "image"
		secDest.equals("video", ignoreCase = true) -> "video"
		secDest.equals("audio", ignoreCase = true) -> "audio"
		acceptHeader.startsWith("image/", ignoreCase = true) && !acceptHeader.contains("text/html", ignoreCase = true) -> "image"
		else -> "default"
	}

	return category to ext
}

private fun extractDispositionExt(cd: String): String {
	if (cd.isEmpty())
		return ""
	val idx = cd.indexOf("filename=", ignoreCase = true)
	if (idx < 0)
		return ""
	val raw = cd.substring(idx + 9).trim().substringBefore(';').trim('"', '\'', ' ')
	val dot = raw.lastIndexOf('.')
	if (dot < 0 || dot >= raw.lastIndex)
		return ""
	val candidate = raw.substring(dot + 1).lowercase()

	return if (candidate.length in 1..8 && candidate.all { it.isLetterOrDigit() }) candidate else ""
}

private fun extractUrlExt(pathAndQuery: String): String {
	val cleanPath = pathAndQuery.substringBefore('?').substringBefore('#')
	val lastSeg = cleanPath.substringAfterLast('/')
	val dot = lastSeg.lastIndexOf('.')
	if (dot <= 0 || dot >= lastSeg.lastIndex)
		return ""
	val candidate = lastSeg.substring(dot + 1).lowercase()

	return if (candidate.length in 1..8 && candidate.all { it.isLetterOrDigit() }) candidate else ""
}

private fun mimeToExt(mime: String): String {
	return when (mime) {
		"image/png" -> "png"
		"image/jpeg" -> "jpg"
		"image/webp" -> "webp"
		"image/gif" -> "gif"
		"image/svg+xml" -> "svg"
		"image/avif" -> "avif"
		"image/x-icon", "image/vnd.microsoft.icon" -> "ico"
		"video/mp4" -> "mp4"
		"video/webm" -> "webm"
		"video/mp2t" -> "ts"
		"application/vnd.apple.mpegurl" -> "m3u8"
		"audio/mpeg" -> "mp3"
		"audio/ogg" -> "ogg"
		"audio/wav", "audio/x-wav" -> "wav"
		"audio/aac" -> "aac"
		"audio/mp4" -> "m4a"
		"audio/flac" -> "flac"
		"application/pdf" -> "pdf"
		"application/zip", "application/x-zip-compressed" -> "zip"
		"application/gzip" -> "gz"
		"application/vnd.android.package-archive" -> "apk"
		"application/wasm" -> "wasm"
		"font/woff2" -> "woff2"
		"font/woff" -> "woff"
		"font/ttf" -> "ttf"
		else -> ""
	}
}

internal fun detectIsThirdParty(req: ParsedHttpHead, reqHost: String): Boolean? {
	val secSite = req.header("sec-fetch-site").trim().lowercase()
	if (secSite == "cross-site")
		return true
	if (secSite == "same-origin" || secSite == "same-site" || secSite == "none")
		return false

	val refUrl = req.header("origin").ifEmpty { req.header("referer") }.trim()
	if (refUrl.isEmpty() || refUrl == "null")
		return null
	val schemeIdx = refUrl.indexOf("://")
	val afterScheme = if (schemeIdx >= 0) refUrl.substring(schemeIdx + 3) else refUrl
	val refHost = parseHostPort(afterScheme.substringBefore('/'), 443).first
	if (refHost.isEmpty())
		return null

	val reqBase = RuleEngine.extractRegistrableDomain(reqHost)
	val refBase = RuleEngine.extractRegistrableDomain(refHost)
	if (reqBase.isEmpty() || refBase.isEmpty())
		return null

	return reqBase != refBase
}

internal fun clientAcceptsGzip(req: ParsedHttpHead): Boolean {
	val ae = req.header("accept-encoding").trim().lowercase()
	if (ae.isEmpty())
		return false
	if (ae.contains("gzip;q=0") || ae.contains("*;q=0"))
		return false

	return ae.contains("gzip") || ae.contains('*')
}

fun computeWebSocketAccept(secWebSocketKey: String): String {
	val sha1 = MessageDigest.getInstance("SHA-1")
		.digest((secWebSocketKey.trim() + WS_GUID).toByteArray(Charsets.ISO_8859_1))

	return Base64.getEncoder().encodeToString(sha1)
}

// Completes RFC 6455 handshake then immediately sends clean 1000 Normal Closure frame (uBlock noopws behavior)
internal fun writeNoopWebSocketTermination(req: ParsedHttpHead, out: OutputStream) {
	val key = req.header("sec-websocket-key")
	if (key.isEmpty()) {
		out.write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray())
		out.flush()
		return
	}

	val accept = computeWebSocketAccept(key)
	val hs = buildString {
		append("HTTP/1.1 101 Switching Protocols\r\n")
		append("Upgrade: websocket\r\n")
		append("Connection: Upgrade\r\n")
		append("Sec-WebSocket-Accept: ").append(accept).append("\r\n\r\n")
	}
	out.write(hs.toByteArray(Charsets.ISO_8859_1))
	out.write(byteArrayOf(0x88.toByte(), 0x02, 0x03, 0xE8.toByte()))
	out.flush()
}

fun selectNoopStub(method: String, pathAndQuery: String, acceptHeader: String, secDest: String): Pair<String, ByteArray>? {
	if (method.equals("OPTIONS", ignoreCase = true))
		return "text/plain" to ByteArray(0)

	val cleanPath = pathAndQuery.substringBefore('?').substringBefore('#').lowercase()
	val accept = acceptHeader.lowercase()
	val dest = secDest.lowercase()

	if (cleanPath.endsWith(".js") || cleanPath.endsWith(".mjs") || dest == "script" || accept.contains("javascript"))
		return "application/javascript; charset=utf-8" to ByteArray(0)

	if (cleanPath.endsWith(".css") || dest == "style" || accept.contains("text/css"))
		return "text/css; charset=utf-8" to ByteArray(0)

	if (
		cleanPath.endsWith(".gif") || cleanPath.endsWith(".png") || cleanPath.endsWith(".jpg") ||
		cleanPath.endsWith(".jpeg") || cleanPath.endsWith(".webp") || cleanPath.endsWith(".svg") ||
		cleanPath.endsWith(".ico") || cleanPath.endsWith(".avif") || dest == "image" || accept.startsWith("image/")
	) {
		return "image/gif" to TRANSPARENT_GIF_1X1
	}

	if (cleanPath.endsWith(".json") || accept.contains("application/json"))
		return "application/json; charset=utf-8" to "{}".toByteArray(Charsets.UTF_8)

	if (cleanPath.endsWith(".html") || cleanPath.endsWith(".htm") || dest == "iframe" || dest == "document")
		return "text/html; charset=utf-8" to "<!DOCTYPE html><html><head></head><body></body></html>".toByteArray(Charsets.UTF_8)

	if (cleanPath.endsWith(".xml") || cleanPath.endsWith(".vast"))
		return "application/xml; charset=utf-8" to "<?xml version=\"1.0\" encoding=\"UTF-8\"?><VAST version=\"3.0\"/>".toByteArray(Charsets.UTF_8)

	return null
}

internal fun isLikelyHtmlNavigation(req: ParsedHttpHead): Boolean {
	val dest = req.header("sec-fetch-dest")
	if (dest.equals("document", ignoreCase = true) || dest.equals("iframe", ignoreCase = true))
		return true

	return req.header("accept").contains("text/html", ignoreCase = true)
}

internal fun isEligibleHtmlResponse(resp: ParsedHttpHead): Boolean {
	if (resp.statusCode != 200)
		return false
	if (!resp.header("content-type").contains("text/html", ignoreCase = true))
		return false
	val ce = resp.header("content-encoding").trim().lowercase()

	return ce.isEmpty() || ce == "identity" || ce == "gzip" || ce == "x-gzip" || ce == "deflate"
}

private fun detectHtmlCharset(contentType: String): Charset {
	val idx = contentType.indexOf("charset=", ignoreCase = true)
	if (idx < 0)
		return Charsets.UTF_8

	val rawName = contentType.substring(idx + 8).substringBefore(';').trim().trim('"', '\'')
	return runCatching { Charset.forName(rawName) }.getOrDefault(Charsets.UTF_8)
}

internal fun forwardAndInjectHtmlResponse(
	respHead: ParsedHttpHead,
	cosmeticCss: String,
	cosmeticTailCss: String,
	upIn: InputStream,
	clientOut: OutputStream,
): HtmlForwardOutcome {
	val isKeepAlive = !respHead.header("connection").contains("close", ignoreCase = true)
	val ce = respHead.header("content-encoding").trim().lowercase()
	val isGzip = ce == "gzip" || ce == "x-gzip"
	val isDeflate = ce == "deflate"
	val isChunked = respHead.header("transfer-encoding").contains("chunked", ignoreCase = true)
	val clStr = respHead.header("content-length")

	if (clStr.isNotEmpty() && !isChunked) {
		val cl = clStr.toLongOrNull() ?: return HtmlForwardOutcome(false, false, "")
		if (cl < 0L)
			return HtmlForwardOutcome(false, false, "")
		if (cl == 0L || cl > MAX_COSMETIC_HTML_BYTES) {
			clientOut.write(respHead.rawBytes)
			val isOk = if (cl > 0L) copyExactBytes(upIn, clientOut, cl) else true
			return HtmlForwardOutcome(isOk && isKeepAlive, false, "")
		}

		val rawBody = ByteArray(cl.toInt())
		if (!readExactInto(upIn, rawBody))
			return HtmlForwardOutcome(false, false, "")

		val injected = PrivacySanitizer.injectCosmeticCssIntoHtmlWithOriginal(
			rawBody = rawBody,
			isGzipEncoded = isGzip,
			cssContent = cosmeticCss,
			charset = detectHtmlCharset(respHead.header("content-type")),
			isDeflateEncoded = isDeflate,
			tailCssContent = cosmeticTailCss,
		)
		if (injected != null) {
			writeRebuiltResponseHead(
				respHead = respHead,
				newContentLength = injected.injectedBytes.size,
				isRemoveContentEncoding = true,
				isCosmeticInjected = true,
				clientOut = clientOut,
			)
			clientOut.write(injected.injectedBytes)
			return HtmlForwardOutcome(isKeepAlive, true, injected.originalHtml)
		} else {
			clientOut.write(respHead.rawBytes)
			clientOut.write(rawBody)
			return HtmlForwardOutcome(isKeepAlive, false, "")
		}
	}

	if (isChunked) {
		val acc = ByteArrayOutputStream(32 * 1024)
		while (true) {
			val lineBytes = readAsciiLineCrlf(upIn) ?: return HtmlForwardOutcome(false, false, "")
			val sizeHex = String(lineBytes, Charsets.ISO_8859_1).trim().substringBefore(';')
			val chunkSize = sizeHex.toLongOrNull(16) ?: return HtmlForwardOutcome(false, false, "")
			if (chunkSize < 0L)
				return HtmlForwardOutcome(false, false, "")

			if (chunkSize == 0L) {
				while (true) {
					val trailer = readAsciiLineCrlf(upIn) ?: return HtmlForwardOutcome(false, false, "")
					if (trailer.size == 2 && trailer[0] == '\r'.code.toByte() && trailer[1] == '\n'.code.toByte())
						break
				}
				val rawBody = acc.toByteArray()
				val injected = PrivacySanitizer.injectCosmeticCssIntoHtmlWithOriginal(
					rawBody = rawBody,
					isGzipEncoded = isGzip,
					cssContent = cosmeticCss,
					charset = detectHtmlCharset(respHead.header("content-type")),
					isDeflateEncoded = isDeflate,
					tailCssContent = cosmeticTailCss,
				)
				if (injected != null) {
					writeRebuiltResponseHead(
						respHead = respHead,
						newContentLength = injected.injectedBytes.size,
						isRemoveContentEncoding = true,
						isCosmeticInjected = true,
						clientOut = clientOut,
					)
					clientOut.write(injected.injectedBytes)
					return HtmlForwardOutcome(isKeepAlive, true, injected.originalHtml)
				} else {
					writeRebuiltResponseHead(
						respHead = respHead,
						newContentLength = rawBody.size,
						isRemoveContentEncoding = false,
						isCosmeticInjected = false,
						clientOut = clientOut,
					)
					clientOut.write(rawBody)
					return HtmlForwardOutcome(isKeepAlive, false, "")
				}
			}

			if (acc.size().toLong() + chunkSize > MAX_COSMETIC_HTML_BYTES) {
				clientOut.write(respHead.rawBytes)
				if (acc.size() > 0) {
					val buffered = acc.toByteArray()
					val chunkPrefix = "${buffered.size.toString(16)}\r\n".toByteArray(Charsets.ISO_8859_1)
					clientOut.write(chunkPrefix)
					clientOut.write(buffered)
					clientOut.write("\r\n".toByteArray(Charsets.ISO_8859_1))
				}
				clientOut.write(lineBytes)
				if (!copyExactBytes(upIn, clientOut, chunkSize + 2L))
					return HtmlForwardOutcome(false, false, "")
				val isRestOk = relayChunkedBody(upIn, clientOut)
				return HtmlForwardOutcome(isRestOk && isKeepAlive, false, "")
			}

			val chunkPayload = ByteArray(chunkSize.toInt())
			if (!readExactInto(upIn, chunkPayload))
				return HtmlForwardOutcome(false, false, "")
			acc.write(chunkPayload)
			val crlf = ByteArray(2)
			if (!readExactInto(upIn, crlf))
				return HtmlForwardOutcome(false, false, "")
		}
	}

	// Connection: close response without Content-Length or Transfer-Encoding: buffer up to limit before EOF
	val eofAcc = ByteArrayOutputStream(32 * 1024)
	val buf = ByteArray(16 * 1024)
	var overflowed = false
	while (true) {
		val n = upIn.read(buf)
		if (n <= 0)
			break
		if (!overflowed) {
			if (eofAcc.size() + n > MAX_COSMETIC_HTML_BYTES) {
				overflowed = true
				clientOut.write(respHead.rawBytes)
				if (eofAcc.size() > 0)
					clientOut.write(eofAcc.toByteArray())
				clientOut.write(buf, 0, n)
			} else {
				eofAcc.write(buf, 0, n)
			}
		} else {
			clientOut.write(buf, 0, n)
		}
	}

	if (overflowed)
		return HtmlForwardOutcome(false, false, "")

	val rawBody = eofAcc.toByteArray()
	val injected = PrivacySanitizer.injectCosmeticCssIntoHtmlWithOriginal(
		rawBody = rawBody,
		isGzipEncoded = isGzip,
		cssContent = cosmeticCss,
		charset = detectHtmlCharset(respHead.header("content-type")),
		isDeflateEncoded = isDeflate,
		tailCssContent = cosmeticTailCss,
	)
	if (injected != null) {
		writeRebuiltResponseHead(
			respHead = respHead,
			newContentLength = injected.injectedBytes.size,
			isRemoveContentEncoding = true,
			isCosmeticInjected = true,
			clientOut = clientOut,
		)
		clientOut.write(injected.injectedBytes)
		return HtmlForwardOutcome(false, true, injected.originalHtml)
	}

	clientOut.write(respHead.rawBytes)
	if (rawBody.isNotEmpty())
		clientOut.write(rawBody)
	return HtmlForwardOutcome(false, false, "")
}

private fun writeRebuiltResponseHead(
	respHead: ParsedHttpHead,
	newContentLength: Int,
	isRemoveContentEncoding: Boolean,
	isCosmeticInjected: Boolean = false,
	clientOut: OutputStream,
) {
	val firstLine = String(respHead.rawBytes, Charsets.ISO_8859_1).substringBefore("\r\n")
	val sb = StringBuilder(respHead.rawBytes.size + 96)
	sb.append(firstLine).append("\r\n")
	for ((k, v) in respHead.headers) {
		if (k.equals("content-length", ignoreCase = true) || k.equals("transfer-encoding", ignoreCase = true))
			continue
		if (isRemoveContentEncoding && k.equals("content-encoding", ignoreCase = true))
			continue
		if (isCosmeticInjected) {
			if (
				k.equals("etag", ignoreCase = true) ||
				k.equals("last-modified", ignoreCase = true) ||
				k.equals("cache-control", ignoreCase = true) ||
				k.equals("expires", ignoreCase = true) ||
				k.equals("pragma", ignoreCase = true)
			) {
				continue
			}
			if (
				k.equals("content-security-policy", ignoreCase = true) ||
				k.equals("content-security-policy-report-only", ignoreCase = true)
			) {
				val relaxed = sanitizeHeaderToken(PrivacySanitizer.relaxCspForInlineStyle(v))
				sb.append(k).append(": ").append(relaxed).append("\r\n")
				continue
			}
		}
		sb.append(k).append(": ").append(v).append("\r\n")
	}
	if (isCosmeticInjected)
		sb.append("Cache-Control: no-cache, no-store, must-revalidate\r\n")
	sb.append("Content-Length: ").append(newContentLength).append("\r\n\r\n")
	clientOut.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
}

private fun readExactInto(src: InputStream, dst: ByteArray): Boolean {
	var off = 0
	while (off < dst.size) {
		val n = src.read(dst, off, dst.size - off)
		if (n <= 0)
			return false
		off += n
	}

	return true
}

private fun sanitizeHeaderToken(raw: String): String {
	return raw.replace("\r", "").replace("\n", "").trim()
}

internal fun writeNoopHttpStub(
	req: ParsedHttpHead,
	pathAndQuery: String,
	isKeepAlive: Boolean,
	out: OutputStream,
) {
	val connVal = if (isKeepAlive) "keep-alive" else "close"
	val rawOrigin = sanitizeHeaderToken(req.header("origin"))
	val hasSpecificOrigin = rawOrigin.isNotEmpty() && rawOrigin != "*"
	val allowOriginVal = if (hasSpecificOrigin) rawOrigin else "*"

	if (req.method.equals("OPTIONS", ignoreCase = true)) {
		val reqHeaders = sanitizeHeaderToken(req.header("access-control-request-headers")).ifEmpty { "*" }
		val hdr = buildString {
			append("HTTP/1.1 204 No Content\r\n")
			append("Access-Control-Allow-Origin: ").append(allowOriginVal).append("\r\n")
			append("Access-Control-Allow-Methods: GET, POST, OPTIONS, HEAD\r\n")
			append("Access-Control-Allow-Headers: ").append(reqHeaders).append("\r\n")
			if (hasSpecificOrigin)
				append("Access-Control-Allow-Credentials: true\r\n")
			append("Connection: ").append(connVal).append("\r\n")
			append("Content-Length: 0\r\n\r\n")
		}
		out.write(hdr.toByteArray(Charsets.ISO_8859_1))
		out.flush()
		return
	}

	val stub = selectNoopStub(
		method = req.method,
		pathAndQuery = pathAndQuery,
		acceptHeader = req.header("accept"),
		secDest = req.header("sec-fetch-dest"),
	)

	if (stub == null) {
		val hdr = buildString {
			append("HTTP/1.1 204 No Content\r\n")
			append("Access-Control-Allow-Origin: ").append(allowOriginVal).append("\r\n")
			if (hasSpecificOrigin)
				append("Access-Control-Allow-Credentials: true\r\n")
			append("Cache-Control: no-store\r\n")
			append("Connection: ").append(connVal).append("\r\n")
			append("Content-Length: 0\r\n\r\n")
		}
		out.write(hdr.toByteArray(Charsets.ISO_8859_1))
		out.flush()
		return
	}

	val body = if (req.method.equals("HEAD", ignoreCase = true)) ByteArray(0) else stub.second
	val hdr = buildString {
		append("HTTP/1.1 200 OK\r\n")
		append("Content-Type: ").append(stub.first).append("\r\n")
		append("Access-Control-Allow-Origin: ").append(allowOriginVal).append("\r\n")
		if (hasSpecificOrigin)
			append("Access-Control-Allow-Credentials: true\r\n")
		append("Cache-Control: no-store\r\n")
		append("Connection: ").append(connVal).append("\r\n")
		append("Content-Length: ").append(stub.second.size).append("\r\n\r\n")
	}
	out.write(hdr.toByteArray(Charsets.ISO_8859_1))
	if (body.isNotEmpty())
		out.write(body)
	out.flush()
}

internal fun drainSmallRequestBodyIfPresent(req: ParsedHttpHead, input: InputStream): Boolean {
	if (req.header("transfer-encoding").contains("chunked", ignoreCase = true))
		return false
	val clStr = req.header("content-length")
	if (clStr.isEmpty())
		return true
	val cl = clStr.toLongOrNull() ?: return false
	if (cl < 0L || cl > 65_536L)
		return false
	if (cl == 0L)
		return true

	var rem = cl.toInt()
	val skipBuf = ByteArray(4096)
	while (rem > 0) {
		val n = input.read(skipBuf, 0, minOf(rem, skipBuf.size))
		if (n <= 0)
			return false
		rem -= n
	}

	return true
}

internal fun writeForwardedRequestHead(
	req: ParsedHttpHead,
	pathAndQuery: String,
	host: String,
	port: Int,
	isTls: Boolean,
	isForceGzipOnly: Boolean,
	isStripAcceptEncoding: Boolean = false,
	isStripConditionalCache: Boolean = false,
	isForwardHttpProxy: Boolean = false,
	proxyAuthHeader: String = "",
	upOut: OutputStream,
) {
	val defaultPort = if (isTls) 443 else 80
	val hostAuthority = if (port == defaultPort) host else "$host:$port"
	val targetUri = if (isForwardHttpProxy) "http://$hostAuthority$pathAndQuery" else pathAndQuery

	val sb = StringBuilder(req.rawBytes.size + 64)
	sb.append(req.method).append(' ').append(targetUri).append(' ').append(req.version).append("\r\n")
	var isHostWritten = false
	var isAcceptEncWritten = false
	for ((k, v) in req.headers) {
		if (k.equals("proxy-connection", ignoreCase = true) || k.equals("proxy-authorization", ignoreCase = true))
			continue
		if (isStripConditionalCache && (k.equals("if-none-match", ignoreCase = true) || k.equals("if-modified-since", ignoreCase = true)))
			continue
		if (k.equals("host", ignoreCase = true))
			isHostWritten = true
		if (k.equals("accept-encoding", ignoreCase = true)) {
			if (isStripAcceptEncoding)
				continue
			if (isForceGzipOnly) {
				if (!isAcceptEncWritten) {
					sb.append("Accept-Encoding: gzip\r\n")
					isAcceptEncWritten = true
				}
				continue
			}
		}
		sb.append(k).append(": ").append(v).append("\r\n")
	}
	if (!isHostWritten)
		sb.append("Host: ").append(hostAuthority).append("\r\n")
	if (isForceGzipOnly && !isAcceptEncWritten)
		sb.append("Accept-Encoding: gzip\r\n")
	if (isForwardHttpProxy && proxyAuthHeader.isNotEmpty())
		sb.append("Proxy-Authorization: ").append(proxyAuthHeader).append("\r\n")
	sb.append("\r\n")
	upOut.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
}

internal fun forwardRequestBody(req: ParsedHttpHead, clientIn: InputStream, upOut: OutputStream): Boolean {
	val te = req.header("transfer-encoding")
	if (te.isNotEmpty()) {
		if (!te.contains("chunked", ignoreCase = true))
			return false
		return relayChunkedBody(clientIn, upOut)
	}
	val clStr = req.header("content-length")
	if (clStr.isEmpty())
		return true
	val cl = clStr.toLongOrNull() ?: return false
	if (cl < 0L)
		return false
	if (cl == 0L)
		return true

	return copyExactBytes(clientIn, upOut, cl)
}

internal fun forwardResponseBody(
	reqMethod: String,
	respHead: ParsedHttpHead,
	upIn: InputStream,
	clientOut: OutputStream,
): Boolean {
	val code = respHead.statusCode
	val isConnClose = respHead.header("connection").contains("close", ignoreCase = true)
	if (reqMethod.equals("HEAD", ignoreCase = true) || code in 100..199 || code == 204 || code == 304)
		return !isConnClose

	val te = respHead.header("transfer-encoding")
	if (te.isNotEmpty()) {
		if (!te.contains("chunked", ignoreCase = true))
			return false
		val isOk = relayChunkedBody(upIn, clientOut)
		return isOk && !isConnClose && respHead.header("content-length").isEmpty()
	}

	val clStr = respHead.header("content-length")
	if (clStr.isNotEmpty()) {
		val cl = clStr.toLongOrNull() ?: return false
		if (cl < 0L)
			return false
		val isOk = copyExactBytes(upIn, clientOut, cl)
		return isOk && !isConnClose
	}

	val buf = ByteArray(16 * 1024)
	while (true) {
		val n = upIn.read(buf)
		if (n <= 0)
			break
		clientOut.write(buf, 0, n)
	}

	return false
}

private fun copyExactBytes(src: InputStream, dst: OutputStream, count: Long): Boolean {
	var rem = count
	val buf = ByteArray(16 * 1024)
	while (rem > 0L) {
		val toRead = minOf(rem, buf.size.toLong()).toInt()
		val n = src.read(buf, 0, toRead)
		if (n <= 0)
			return false
		dst.write(buf, 0, n)
		rem -= n
	}

	return true
}

private fun relayChunkedBody(src: InputStream, dst: OutputStream): Boolean {
	while (true) {
		val lineBytes = readAsciiLineCrlf(src) ?: return false
		dst.write(lineBytes)
		val sizeHex = String(lineBytes, Charsets.ISO_8859_1).trim().substringBefore(';')
		val chunkSize = sizeHex.toLongOrNull(16) ?: return false
		if (chunkSize < 0L)
			return false
		if (chunkSize == 0L) {
			while (true) {
				val trailer = readAsciiLineCrlf(src) ?: return false
				dst.write(trailer)
				if (trailer.size == 2 && trailer[0] == '\r'.code.toByte() && trailer[1] == '\n'.code.toByte())
					break
			}
			return true
		}
		if (!copyExactBytes(src, dst, chunkSize + 2L))
			return false
	}
}

private fun readAsciiLineCrlf(input: InputStream): ByteArray? {
	val out = ByteArrayOutputStream(64)
	var prev = -1
	while (out.size() < 8192) {
		val b = input.read()
		if (b < 0)
			return null
		out.write(b)
		if (prev == '\r'.code && b == '\n'.code)
			return out.toByteArray()
		prev = b
	}

	return null
}

internal fun readHttpHeaderBlock(input: InputStream): ParsedHttpHead? {
	val raw = ByteArrayOutputStream(512)
	var state = 0
	while (raw.size() < 65_536) {
		val b = input.read()
		if (b < 0)
			return null
		raw.write(b)
		state = when {
			state == 0 && b == '\r'.code -> 1
			state == 1 && b == '\n'.code -> 2
			state == 2 && b == '\r'.code -> 3
			state == 3 && b == '\n'.code -> 4
			b == '\r'.code -> 1
			else -> 0
		}
		if (state == 4)
			break
	}
	if (state != 4)
		return null

	val bytes = raw.toByteArray()
	val text = String(bytes, Charsets.ISO_8859_1)
	val lines = text.split("\r\n")
	if (lines.isEmpty())
		return null

	val firstParts = lines[0].split(' ', limit = 3)
	if (firstParts.size < 2)
		return null

	val headers = ArrayList<Pair<String, String>>(lines.size)
	var seenContentLength: Long? = null
	for (i in 1 until lines.size) {
		val ln = lines[i]
		if (ln.isEmpty())
			break
		val colon = ln.indexOf(':')
		if (colon <= 0)
			continue
		val key = ln.substring(0, colon).trim()
		val value = ln.substring(colon + 1).trim()
		if (key.equals("content-length", ignoreCase = true)) {
			val parsedCl = value.toLongOrNull() ?: return null
			if (parsedCl < 0L)
				return null
			if (seenContentLength != null && seenContentLength != parsedCl)
				return null
			if (seenContentLength != null)
				continue
			seenContentLength = parsedCl
		}
		headers.add(key to value)
	}

	val isResponse = firstParts[0].startsWith("HTTP/", ignoreCase = true)
	val status = if (isResponse) firstParts[1].toIntOrNull() ?: 0 else 0

	return ParsedHttpHead(
		method = if (isResponse) "" else firstParts[0],
		target = if (isResponse) "" else firstParts[1],
		version = if (isResponse) firstParts[0] else (firstParts.getOrNull(2) ?: "HTTP/1.1"),
		statusCode = status,
		headers = headers,
		rawBytes = bytes,
	)
}

internal fun parseHostPort(input: String, defaultPort: Int): Pair<String, Int> {
	val trimmed = input.trim()
	if (trimmed.startsWith('[')) {
		val closeBracket = trimmed.indexOf(']')
		if (closeBracket > 0) {
			val ipv6 = trimmed.substring(1, closeBracket)
			if (closeBracket + 1 < trimmed.length && trimmed[closeBracket + 1] == ':') {
				val p = trimmed.substring(closeBracket + 2).toIntOrNull()
				if (p != null)
					return ipv6 to p
			}
			return ipv6 to defaultPort
		}
	}
	val colon = trimmed.lastIndexOf(':')
	if (colon > 0 && trimmed.indexOf(':') == colon) {
		val p = trimmed.substring(colon + 1).toIntOrNull()
		if (p != null)
			return trimmed.substring(0, colon) to p
	}

	return trimmed to defaultPort
}

internal fun extractHostAndPath(
	reqTarget: String,
	hostHeader: String,
	fixedHost: String,
	fixedPort: Int,
	isTls: Boolean,
): ResolvedTarget {
	val defaultPort = if (isTls) 443 else 80
	if (reqTarget.startsWith("http://", ignoreCase = true) || reqTarget.startsWith("https://", ignoreCase = true)) {
		val afterScheme = reqTarget.substring(reqTarget.indexOf("://") + 3)
		val slash = afterScheme.indexOf('/')
		val authority = if (slash >= 0) afterScheme.substring(0, slash) else afterScheme
		val path = if (slash >= 0) afterScheme.substring(slash) else "/"
		val hp = parseHostPort(authority, defaultPort)
		return ResolvedTarget(RuleEngine.normalizeHost(hp.first), hp.second, path)
	}

	val path = if (reqTarget.startsWith('/')) reqTarget else "/$reqTarget"
	if (fixedHost.isNotEmpty())
		return ResolvedTarget(RuleEngine.normalizeHost(fixedHost), fixedPort, path)

	val hp = parseHostPort(hostHeader, defaultPort)

	return ResolvedTarget(RuleEngine.normalizeHost(hp.first), hp.second, path)
}

class ParsedHttpHead(
	val method: String,
	val target: String,
	val version: String,
	val statusCode: Int,
	val headers: List<Pair<String, String>>,
	val rawBytes: ByteArray,
) {
	fun header(name: String): String {
		var first: String? = null
		var merged: StringBuilder? = null
		for ((k, v) in headers) {
			if (k.equals(name, ignoreCase = true)) {
				if (first == null) {
					first = v
				} else {
					if (merged == null)
						merged = StringBuilder(first.length + v.length + 4).append(first)
					merged.append(", ").append(v)
				}
			}
		}

		return merged?.toString() ?: first ?: ""
	}
}

data class ResolvedTarget(
	val host: String,
	val port: Int,
	val pathAndQuery: String,
)
