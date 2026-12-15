package com.stickerworld.data.library

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.ApplicationScope
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.common.io.AtomicFiles
import com.stickerworld.core.database.PackDao
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.packformat.PackArchive
import com.stickerworld.core.packformat.PackReadResult
import com.stickerworld.data.R
import com.stickerworld.data.archive.CatalogPackInstaller
import com.stickerworld.domain.DownloadError
import com.stickerworld.domain.InstalledRemotePack
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.RemoteDownloadState
import com.stickerworld.domain.RemoteLibraryRepository
import com.stickerworld.domain.RemoteLibraryState
import com.stickerworld.domain.RemotePack
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteLibraryRepositoryImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dao: PackDao,
        private val installer: CatalogPackInstaller,
        private val packRepository: PackRepository,
        private val transport: LibraryTransport,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
        @ApplicationScope private val scope: CoroutineScope,
    ) : RemoteLibraryRepository {
        private val baseUrl: String = context.getString(R.string.library_base_url).trimEnd('/')
        private val catalogUrl = "$baseUrl/library/catalog.json"

        private val cacheDir = File(context.filesDir, CACHE_DIRECTORY)
        private val cacheCatalogFile = File(cacheDir, "catalog.json")
        private val cacheEtagFile = File(cacheDir, "catalog.etag")
        private val downloadsDir = File(context.cacheDir, DOWNLOAD_DIRECTORY)

        private val _state = MutableStateFlow<RemoteLibraryState>(RemoteLibraryState.Checking)
        override val state: StateFlow<RemoteLibraryState> = _state.asStateFlow()

        private val _downloads = MutableStateFlow<Map<String, RemoteDownloadState>>(emptyMap())
        override val downloads: StateFlow<Map<String, RemoteDownloadState>> = _downloads.asStateFlow()

        override val installs: StateFlow<Map<String, InstalledRemotePack>> =
            dao.observeCatalogInstalls()
                .map { rows ->
                    rows.associate { row ->
                        row.remoteId to
                            InstalledRemotePack(
                                remoteId = row.remoteId,
                                packId = row.packId,
                                version = row.version,
                                sha256 = row.sha256,
                            )
                    }
                }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

        private val refreshMutex = Mutex()
        private val activeTasks = ConcurrentHashMap<String, DownloadTask>()
        private val startLock = Any()
        private var started = false
        private var cacheLoaded = false
        private var lastPacks: List<RemotePack>? = null
        private var catalogEtag: String? = null

        private class DownloadTask(val pack: RemotePack) {
            var control = DownloadControl()

            @Volatile
            var paused: Boolean = false

            @Volatile
            var cancelled: Boolean = false

            @Volatile
            var job: Job? = null
        }

        private sealed interface DownloadOutcome {
            data object Installed : DownloadOutcome

            data class Failed(
                val error: DownloadError,
                val bytesDone: Long,
            ) : DownloadOutcome
        }

        private data class Chunk(
            val index: Int,
            val start: Long,
            val end: Long,
            val file: File,
            val expectedBytes: Long,
        )

        override fun start() {
            synchronized(startLock) {
                if (started) return
                started = true
            }
            scope.launch(ioDispatcher) { reconcile() }
            registerNetworkObserver()
            scope.launch {
                while (isActive) {
                    refreshInternal()
                    delay(REFRESH_INTERVAL_MS)
                }
            }
        }

        override fun refresh() {
            scope.launch { refreshInternal() }
        }

        @Suppress("TooGenericExceptionCaught", "LongMethod") // Any download failure must not crash the app worker.
        override fun download(pack: RemotePack) {
            val current = _downloads.value[pack.id]
            if (current is RemoteDownloadState.Downloading || current is RemoteDownloadState.Verifying) return
            val existingTask = activeTasks[pack.id]
            if (existingTask != null && existingTask.job?.isActive == true) return

            val doneBytes = partialBytes(pack)
            if (!hasNetwork() || _state.value is RemoteLibraryState.Offline) {
                _downloads.update {
                    it + (pack.id to RemoteDownloadState.Failed(DownloadError.NETWORK, doneBytes, pack.bytes))
                }
                return
            }
            val probe = if (downloadsDir.isDirectory || downloadsDir.mkdirs()) downloadsDir else context.cacheDir
            val usable = runCatching { probe.usableSpace }.getOrDefault(Long.MAX_VALUE)
            val needed = (pack.bytes - doneBytes).coerceAtLeast(0L) + STORAGE_MARGIN_BYTES
            if (usable > 0 && usable < needed) {
                _downloads.update {
                    it + (pack.id to RemoteDownloadState.Failed(DownloadError.STORAGE, doneBytes, pack.bytes))
                }
                return
            }

            val task = DownloadTask(pack)
            activeTasks[pack.id] = task
            _downloads.update {
                it + (pack.id to RemoteDownloadState.Downloading(doneBytes, pack.bytes, 0L))
            }
            task.job =
                scope.launch(ioDispatcher) {
                    try {
                        when (val outcome = downloadAndInstall(pack, task)) {
                            DownloadOutcome.Installed -> {
                                activeTasks.remove(pack.id, task)
                                _downloads.update { it - pack.id }
                            }
                            is DownloadOutcome.Failed -> {
                                activeTasks.remove(pack.id, task)
                                _downloads.update {
                                    it +
                                        (
                                            pack.id to
                                                RemoteDownloadState.Failed(
                                                    outcome.error,
                                                    outcome.bytesDone,
                                                    pack.bytes,
                                                )
                                        )
                                }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        if (task.cancelled) {
                            deletePartialFiles(pack)
                            activeTasks.remove(pack.id, task)
                            _downloads.update { it - pack.id }
                        } else if (task.paused) {
                            activeTasks.remove(pack.id, task)
                            _downloads.update {
                                it + (pack.id to RemoteDownloadState.Paused(partialBytes(pack), pack.bytes))
                            }
                        } else {
                            activeTasks.remove(pack.id, task)
                            _downloads.update {
                                it +
                                    (
                                        pack.id to
                                            RemoteDownloadState.Failed(
                                                DownloadError.UNKNOWN,
                                                partialBytes(pack),
                                                pack.bytes,
                                            )
                                    )
                            }
                        }
                        throw cancelled
                    } catch (error: Exception) {
                        Timber.w(error, "Catalog download failed for %s", pack.id)
                        activeTasks.remove(pack.id, task)
                        _downloads.update {
                            it +
                                (
                                    pack.id to
                                        RemoteDownloadState.Failed(
                                            DownloadError.UNKNOWN,
                                            partialBytes(pack),
                                            pack.bytes,
                                        )
                                )
                        }
                    }
                }
        }

        override fun pauseDownload(remoteId: String) {
            val task = activeTasks[remoteId] ?: return
            if (task.paused || task.cancelled) return
            task.paused = true
            task.control.cancel()
            task.job?.cancel()
            _downloads.update {
                it + (remoteId to RemoteDownloadState.Paused(partialBytes(task.pack), task.pack.bytes))
            }
        }

        override fun cancelDownload(remoteId: String) {
            val task = activeTasks.remove(remoteId)
            if (task != null) {
                task.cancelled = true
                task.control.cancel()
                task.job?.cancel()
                deletePartialFiles(task.pack)
            }
            _downloads.update { it - remoteId }
        }

        override suspend fun uninstall(remoteId: String): AppResult<Unit> =
            withContext(ioDispatcher) {
                val install =
                    dao.findCatalogInstall(remoteId)
                        ?: return@withContext AppResult.Success(Unit)
                val pack = dao.getPack(install.packId)
                if (pack == null) {
                    dao.deleteCatalogInstall(remoteId)
                    AppResult.Success(Unit)
                } else {
                    packRepository.deletePack(pack.id)
                }
            }

        private suspend fun refreshInternal() {
            refreshMutex.withLock {
                if (!cacheLoaded) {
                    withContext(ioDispatcher) { loadCacheIfNeeded() }
                }
                if (!hasNetwork()) {
                    setOffline()
                    return
                }
                val packs = withContext(ioDispatcher) { fetchCatalog() }
                if (packs == null) {
                    setOffline()
                } else {
                    _state.value = RemoteLibraryState.Online(packs, stale = false)
                }
            }
        }

        private fun loadCacheIfNeeded() {
            if (cacheLoaded) return
            cacheLoaded = true
            cacheDir.mkdirs()
            val raw =
                if (cacheCatalogFile.isFile) {
                    runCatching { cacheCatalogFile.readBytes() }.getOrNull()
                } else {
                    null
                }
            val parsed = raw?.let { CatalogParser.parse(it, baseUrl) }
            if (parsed != null) {
                lastPacks = parsed
                catalogEtag =
                    runCatching {
                        cacheEtagFile.takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }
                    }.getOrNull()
                if (_state.value is RemoteLibraryState.Checking) {
                    _state.value = RemoteLibraryState.Online(parsed, stale = true)
                }
                prefetchCovers(parsed)
            } else if (raw != null) {
                Timber.w("Discarding corrupted catalog cache")
                cacheCatalogFile.delete()
                cacheEtagFile.delete()
            }
        }

        private suspend fun fetchCatalog(): List<RemotePack>? {
            repeat(FETCH_ATTEMPTS) { attempt ->
                when (val catalog = transport.fetch(catalogUrl, CatalogParser.MAX_CATALOG_BYTES, catalogEtag)) {
                    FetchResult.NotModified -> {
                        val cached = lastPacks
                        if (cached != null) return cached
                        catalogEtag = null
                        cacheEtagFile.delete()
                    }
                    is FetchResult.Ok -> {
                        val packs = CatalogParser.parse(catalog.bytes, baseUrl)
                        if (packs != null) {
                            lastPacks = packs
                            catalogEtag = catalog.etag
                            saveCache(catalog.bytes, catalog.etag)
                            prefetchCovers(packs)
                            return packs
                        }
                        Timber.w("Catalog schema rejected")
                    }
                    is FetchResult.Failure -> {
                        Timber.w("Catalog fetch failed: %s", catalog.message)
                        return null
                    }
                }
                if (attempt + 1 < FETCH_ATTEMPTS) delay(RETRY_DELAY_MS)
            }
            return null
        }

        private fun saveCache(
            raw: ByteArray,
            etag: String?,
        ) {
            runCatching {
                cacheDir.mkdirs()
                AtomicFiles.write(cacheCatalogFile) { stream -> stream.write(raw) }
                if (etag != null) {
                    AtomicFiles.write(cacheEtagFile) { stream -> stream.write(etag.toByteArray()) }
                } else {
                    cacheEtagFile.delete()
                }
            }.onFailure { Timber.w(it, "Catalog cache write failed") }
        }

        private fun prefetchCovers(packs: List<RemotePack>) {
            runCatching {
                val loader = SingletonImageLoader.get(context)
                packs.forEach { pack ->
                    val request =
                        ImageRequest.Builder(context)
                            .data(pack.coverUrl)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                    loader.enqueue(request)
                }
            }.onFailure { Timber.w(it, "Cover prefetch failed") }
        }

        private fun setOffline() {
            _state.value = RemoteLibraryState.Offline(lastPacks.orEmpty())
        }

        @Suppress("LongMethod", "CyclomaticComplexMethod", "NestedBlockDepth") // Chunked download pipeline.
        private suspend fun downloadAndInstall(
            pack: RemotePack,
            task: DownloadTask,
        ): DownloadOutcome {
            downloadsDir.mkdirs()
            cleanupOtherVersions(pack)
            val total = pack.bytes
            if (total <= 0 || total > MAX_PACK_ARCHIVE_BYTES) {
                return DownloadOutcome.Failed(DownloadError.SERVER, 0)
            }
            val chunkSize = if (total <= CHUNK_SIZE_BYTES) total else CHUNK_SIZE_BYTES
            val chunkCount = ((total + chunkSize - 1) / chunkSize).toInt()
            val chunks =
                (0 until chunkCount).map { index ->
                    val start = index * chunkSize
                    val end = minOf(total - 1, start + chunkSize - 1)
                    Chunk(
                        index = index,
                        start = start,
                        end = end,
                        file = File(downloadsDir, "${pack.id}-v${pack.version}.chunk.$index"),
                        expectedBytes = end - start + 1,
                    )
                }
            chunks.forEach { chunk ->
                if (chunk.file.isFile && chunk.file.length() > chunk.expectedBytes) chunk.file.delete()
            }
            val initialDone = chunks.sumOf { chunk -> if (chunk.file.isFile) chunk.file.length() else 0L }
            val totalDone = AtomicLong(initialDone)
            val progressLock = Any()
            var lastSampleTime = System.nanoTime()
            var lastSampleBytes = initialDone
            var lastEmitTime = 0L
            var smoothedSpeed = 0L
            val reportProgress: (Long) -> Unit = { added ->
                val done = totalDone.addAndGet(added)
                synchronized(progressLock) {
                    val now = System.nanoTime()
                    if (now - lastEmitTime >= PROGRESS_EMIT_INTERVAL_NS || done >= total) {
                        val elapsed = (now - lastSampleTime).coerceAtLeast(1_000_000L)
                        val instant = ((done - lastSampleBytes).coerceAtLeast(0L) * 1_000_000_000L) / elapsed
                        smoothedSpeed =
                            if (smoothedSpeed == 0L) instant else (smoothedSpeed * 3 + instant) / 4
                        lastSampleTime = now
                        lastSampleBytes = done
                        lastEmitTime = now
                        _downloads.update {
                            it + (pack.id to RemoteDownloadState.Downloading(done, total, smoothedSpeed))
                        }
                    }
                }
            }
            _downloads.update {
                it + (pack.id to RemoteDownloadState.Downloading(initialDone, total, 0L))
            }

            val nextChunk = AtomicInteger(0)
            val firstError = AtomicReference<String?>(null)
            val workerCount = minOf(MAX_PARALLEL_CHUNKS, chunks.size)

            coroutineScope {
                List(workerCount) {
                    async(ioDispatcher) {
                        while (true) {
                            if (task.control.cancelled) return@async
                            val chunk = chunks.getOrNull(nextChunk.getAndIncrement()) ?: return@async
                            val error =
                                transport.downloadRange(
                                    url = pack.downloadUrl,
                                    chunkFile = chunk.file,
                                    chunkStart = chunk.start,
                                    chunkEndInclusive = chunk.end,
                                    control = task.control,
                                    onBytes = { count -> reportProgress(count.toLong()) },
                                )
                            if (error != null) {
                                if (error != "cancelled") {
                                    firstError.compareAndSet(null, error)
                                }
                                task.control.cancel()
                                return@async
                            }
                        }
                    }
                }.awaitAll()
            }
            if (task.paused || task.cancelled) throw CancellationException("Download stopped")
            val error = firstError.get()
            if (error != null) {
                Timber.w("Pack download failed for %s: %s", pack.id, error)
                return DownloadOutcome.Failed(mapDownloadError(error), totalDone.get().coerceAtMost(total))
            }
            val incomplete =
                chunks.firstOrNull {
                        chunk ->
                    !chunk.file.isFile || chunk.file.length() != chunk.expectedBytes
                }
            if (incomplete != null) {
                return DownloadOutcome.Failed(DownloadError.NETWORK, totalDone.get().coerceAtMost(total))
            }

            _downloads.update { it + (pack.id to RemoteDownloadState.Verifying(total)) }
            val archiveFile = File(downloadsDir, "${pack.id}-v${pack.version}.stkpack")
            try {
                mergeChunks(chunks, archiveFile)
                if (archiveFile.length() != total || !sha256Hex(archiveFile).equals(pack.sha256, ignoreCase = true)) {
                    Timber.w("Pack checksum mismatch for %s", pack.id)
                    deletePartialFiles(pack)
                    archiveFile.delete()
                    return DownloadOutcome.Failed(DownloadError.CHECKSUM, 0)
                }
                val read = PackArchive.read(archiveFile)
                if (read !is PackReadResult.Success) {
                    Timber.w("Pack archive rejected for %s", pack.id)
                    deletePartialFiles(pack)
                    archiveFile.delete()
                    return DownloadOutcome.Failed(DownloadError.ARCHIVE, 0)
                }
                val installed =
                    installer.install(pack.id, pack.version, pack.sha256, read) is AppResult.Success
                return if (installed) {
                    DownloadOutcome.Installed
                } else {
                    DownloadOutcome.Failed(DownloadError.STORAGE, 0)
                }
            } finally {
                deletePartialFiles(pack)
                archiveFile.delete()
            }
        }

        private fun mergeChunks(
            chunks: List<Chunk>,
            destination: File,
        ) {
            FileOutputStream(destination).use { output ->
                chunks.forEach { chunk -> copyChunk(chunk.file, output) }
                output.fd.sync()
            }
        }

        private fun copyChunk(
            source: File,
            output: FileOutputStream,
        ) {
            FileInputStream(source).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                }
            }
        }

        private fun mapDownloadError(label: String): DownloadError =
            when {
                label.startsWith("http_") || label == "range_mismatch" || label == "range_invalid" ||
                    label == "short_read" || label == "too_large" ||
                    label == "range_unsupported" -> DownloadError.SERVER
                label == "SocketTimeoutException" || label == "ConnectException" ||
                    label == "UnknownHostException" || label == "SocketException" ||
                    label == "EOFException" || label == "SSLException" || label == "SSLHandshakeException" -> {
                    DownloadError.NETWORK
                }
                else -> DownloadError.UNKNOWN
            }

        private fun partialBytes(pack: RemotePack): Long {
            val prefix = "${pack.id}-v${pack.version}.chunk."
            val files = downloadsDir.listFiles() ?: return 0L
            return files
                .filter { it.isFile && it.name.startsWith(prefix) }
                .sumOf { it.length() }
                .coerceAtMost(pack.bytes)
        }

        private fun deletePartialFiles(pack: RemotePack) {
            val prefix = "${pack.id}-v${pack.version}.chunk."
            downloadsDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(prefix)) file.delete()
            }
        }

        private fun cleanupOtherVersions(pack: RemotePack) {
            val keepPrefix = "${pack.id}-v${pack.version}."
            val idPrefix = "${pack.id}-v"
            downloadsDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(idPrefix) && !file.name.startsWith(keepPrefix)) {
                    file.delete()
                }
            }
        }

        private suspend fun reconcile() {
            runCatching {
                for (row in dao.getCatalogInstalls()) {
                    if (dao.getPack(row.packId) == null) {
                        dao.deleteCatalogInstall(row.remoteId)
                    }
                }
                downloadsDir.listFiles()?.forEach { it.delete() }
            }.onFailure { Timber.w(it, "Catalog install reconcile failed") }
        }

        private fun registerNetworkObserver() {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        refresh()
                    }

                    override fun onLost(network: Network) {
                        // activeNetwork can briefly still report the lost network, so keep the cache visible now.
                        setOffline()
                    }
                }
            runCatching { manager.registerDefaultNetworkCallback(callback) }
                .onFailure { Timber.w(it, "Network callback unavailable") }
        }

        private fun hasNetwork(): Boolean {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
            val network = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(network) ?: return false
            return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        private fun sha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString(separator = "") { byte -> "%02x".format(byte) }
        }

        private companion object {
            const val REFRESH_INTERVAL_MS = 10 * 60 * 1000L
            const val RETRY_DELAY_MS = 300L
            const val FETCH_ATTEMPTS = 2
            const val MAX_PACK_ARCHIVE_BYTES = 64L * 1024 * 1024
            const val CHUNK_SIZE_BYTES = 1024L * 1024L
            const val MAX_PARALLEL_CHUNKS = 4
            const val STORAGE_MARGIN_BYTES = 8L * 1024 * 1024
            const val PROGRESS_EMIT_INTERVAL_NS = 120_000_000L
            const val DOWNLOAD_DIRECTORY = "library-downloads"
            const val CACHE_DIRECTORY = "library-cache"
        }
    }
