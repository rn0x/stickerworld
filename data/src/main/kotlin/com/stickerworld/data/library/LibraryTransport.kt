package com.stickerworld.data.library

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.jvm.Volatile

sealed interface FetchResult {
    data class Ok(val bytes: ByteArray, val etag: String?) : FetchResult

    data object NotModified : FetchResult

    data class Failure(val message: String) : FetchResult
}

/** Shared cancellation token for all chunk connections of one download. */
class DownloadControl {
    @Volatile
    var cancelled: Boolean = false

    private val connections = ConcurrentHashMap.newKeySet<HttpURLConnection>()

    fun register(connection: HttpURLConnection) {
        connections.add(connection)
        if (cancelled) {
            runCatching { connection.disconnect() }
        }
    }

    fun unregister(connection: HttpURLConnection) {
        connections.remove(connection)
    }

    fun cancel() {
        cancelled = true
        connections.toList().forEach { connection ->
            runCatching { connection.disconnect() }
        }
        connections.clear()
    }
}

interface LibraryTransport {
    fun fetch(
        url: String,
        maxBytes: Int,
        etag: String?,
    ): FetchResult

    /**
     * Downloads bytes [chunkStart]..[chunkEndInclusive] into [chunkFile], resuming an
     * existing partial chunk with an HTTP Range request. Returns null on success.
     */
    fun downloadRange(
        url: String,
        chunkFile: File,
        chunkStart: Long,
        chunkEndInclusive: Long,
        control: DownloadControl,
        onBytes: (Int) -> Unit,
    ): String?
}

class UrlConnectionLibraryTransport
    @Inject
    constructor() : LibraryTransport {
        override fun fetch(
            url: String,
            maxBytes: Int,
            etag: String?,
        ): FetchResult {
            var connection: HttpURLConnection? = null
            try {
                connection = open(url)
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                if (etag != null) connection.setRequestProperty("If-None-Match", etag)
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) return FetchResult.NotModified
                if (code != HttpURLConnection.HTTP_OK) return FetchResult.Failure("http_$code")
                val responseEtag = connection.getHeaderField("ETag")
                val stream = connection.inputStream
                val bytes = stream.use { input -> readBounded(input, maxBytes) }
                if (bytes == null) return FetchResult.Failure("too_large")
                return FetchResult.Ok(bytes, responseEtag)
            } catch (error: IOException) {
                return FetchResult.Failure(error.javaClass.simpleName)
            } finally {
                connection?.disconnect()
            }
        }

        @Suppress(
            "ReturnCount",
            "TooGenericExceptionCaught",
            "CyclomaticComplexMethod",
            "NestedBlockDepth",
            "SwallowedException",
        ) // A chunk download has one failure label per guard.
        override fun downloadRange(
            url: String,
            chunkFile: File,
            chunkStart: Long,
            chunkEndInclusive: Long,
            control: DownloadControl,
            onBytes: (Int) -> Unit,
        ): String? {
            val expectedChunkBytes = chunkEndInclusive - chunkStart + 1
            if (expectedChunkBytes <= 0) return null
            var existing = if (chunkFile.isFile) chunkFile.length() else 0L
            if (existing > expectedChunkBytes) {
                chunkFile.delete()
                existing = 0L
            }
            if (existing == expectedChunkBytes) return null
            val requestStart = chunkStart + existing
            val requestedBytes = chunkEndInclusive - requestStart + 1
            var connection: HttpURLConnection? = null
            try {
                connection = open(url)
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                connection.setRequestProperty("Range", "bytes=$requestStart-$chunkEndInclusive")
                control.register(connection)
                if (control.cancelled) return "cancelled"
                val code = connection.responseCode
                if (control.cancelled) return "cancelled"
                if (code == HTTP_RANGE_NOT_SATISFIABLE) {
                    chunkFile.delete()
                    return "range_invalid"
                }
                val partial = code == HTTP_PARTIAL_CONTENT
                if (!partial) {
                    if (code == HttpURLConnection.HTTP_OK) {
                        // Some servers ignore Range. Accept only when this request covers the whole file.
                        val length = connection.contentLengthLong
                        val wholeFile = requestStart == 0L && existing == 0L && length == requestedBytes
                        if (!wholeFile) return "range_unsupported"
                    } else {
                        return "http_$code"
                    }
                }
                if (partial) {
                    val contentRange = connection.getHeaderField("Content-Range").orEmpty().trim()
                    val match = CONTENT_RANGE_PATTERN.matchEntire(contentRange)
                    val rangeStart = match?.groupValues?.get(1)?.toLongOrNull()
                    val rangeEnd = match?.groupValues?.get(2)?.toLongOrNull()
                    if (rangeStart != requestStart || rangeEnd != chunkEndInclusive) return "range_mismatch"
                }
                var written = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(chunkFile, existing > 0).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (control.cancelled) return "cancelled"
                            val read = input.read(buffer)
                            if (read < 0) break
                            written += read
                            if (written > requestedBytes) return "too_large"
                            output.write(buffer, 0, read)
                            onBytes(read)
                        }
                        output.fd.sync()
                    }
                }
                if (control.cancelled) return "cancelled"
                if (written != requestedBytes) return "short_read"
                return null
            } catch (error: IOException) {
                return if (control.cancelled) "cancelled" else error.javaClass.simpleName
            } catch (error: Exception) {
                return if (control.cancelled) "cancelled" else "failed"
            } finally {
                connection?.let { active ->
                    control.unregister(active)
                    runCatching { active.disconnect() }
                }
            }
        }

        private fun open(url: String): HttpURLConnection {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = true
            connection.requestMethod = "GET"
            connection.useCaches = false
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.setRequestProperty("User-Agent", "StickerWorld-Android")
            return connection
        }

        private fun readBounded(
            stream: InputStream,
            maxBytes: Int,
        ): ByteArray? {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) return null
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }

        private companion object {
            val CONTENT_RANGE_PATTERN = Regex("^bytes (\\d+)-(\\d+)/(\\d+)$")
            const val HTTP_PARTIAL_CONTENT = 206
            const val HTTP_RANGE_NOT_SATISFIABLE = 416
            const val CONNECT_TIMEOUT_MS = 6_000
            const val READ_TIMEOUT_MS = 8_000
            const val DOWNLOAD_READ_TIMEOUT_MS = 20_000
        }
    }
