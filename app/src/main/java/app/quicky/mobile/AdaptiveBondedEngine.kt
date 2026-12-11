package app.quicky.mobile

import android.webkit.MimeTypeMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class Block(val id: Int, val start: Long, val end: Long)

data class InterfaceMetrics(
    val label: String,
    val speedBps: Long = 0,
    val bytesReceived: Long = 0,
    val isActive: Boolean = true,
    val activeStreams: Int = 0,
    val statusNote: String? = null
)

data class ProbeResult(
    val totalLength: Long,
    val etag: String?,
    val supportsRange: Boolean,
    val fileName: String,
    val usedDefaultFallback: Boolean = false,
    val activeLabel: String = "DEFAULT",
    val finalUrl: String = ""
)

private class InFlightBlock(
    val id: Int,
    val startByte: Long,
    val nextByte: AtomicLong,
    val endByte: AtomicLong
)

private class BlockCompletionState(
    val activeParts: AtomicInteger = AtomicInteger(0),
    val failed: AtomicBoolean = AtomicBoolean(false)
)

private val MIME_EXTENSION_FALLBACK = mapOf(
    "video/x-matroska" to "mkv",
    "application/x-rar-compressed" to "rar",
    "application/x-7z-compressed" to "7z"
)

class AdaptiveBondedEngine(
    private val bondingManager: NetworkBondingManager,
    val blockSize: Long = 2L * 1024 * 1024 // 2 MB adaptive segments
) {
    private val isPaused = AtomicBoolean(false)
    private val _interfaceMetrics = MutableStateFlow<Map<String, InterfaceMetrics>>(emptyMap())
    val interfaceMetrics = _interfaceMetrics.asStateFlow()

    suspend fun probeMetadata(
        url: String,
        fallbackName: String = extractFileName(url),
        disabledInterfaces: Set<String> = emptySet()
    ): ProbeResult = withContext(Dispatchers.IO) {
        // Probe with GET Range: bytes=0-0 (works with S3/R2 presigned GET URLs where HEAD returns 403)
        val probeReq = Request.Builder()
            .url(url)
            .addHeader("Range", "bytes=0-0")
            .build()

        fun executeProbe(label: String, client: OkHttpClient, usedFallback: Boolean): ProbeResult =
            client.newCall(probeReq).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IOException("HTTP ${res.code}: ${res.message.ifEmpty { "Request rejected" }}")
                }
                val contentRange = res.header("Content-Range")
                val total = contentRange?.substringAfterLast("/")?.toLongOrNull()
                    ?: res.header("Content-Length")?.toLongOrNull()
                    ?: -1L
                ProbeResult(
                    totalLength = total,
                    etag = res.header("ETag"),
                    supportsRange = res.code == 206 && contentRange != null,
                    fileName = resolveFileName(res, fallbackName),
                    usedDefaultFallback = usedFallback,
                    activeLabel = label,
                    finalUrl = res.request.url.toString()
                )
            }

        val (primaryLabel, primaryProbeClient) = bondingManager.getProbeClientEntry(disabledInterfaces)
        try {
            executeProbe(primaryLabel, primaryProbeClient, usedFallback = false)
        } catch (e: IOException) {
            if (primaryProbeClient !== bondingManager.defaultClient) {
                executeProbe("DEFAULT", bondingManager.defaultClient, usedFallback = true)
            } else {
                throw e
            }
        }
    }

    suspend fun start(
        url: String,
        destDir: File,
        fallbackName: String,
        cellularLimitBytes: Long? = null,
        disabledInterfaces: Set<String> = emptySet(),
        onFileResolved: (File, DownloadSession) -> Unit = { _, _ -> },
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        isPaused.set(false)
        bondingManager.ensureListening()
        val filteredClients = bondingManager.activeClients.filterKeys { it !in disabledInterfaces }
        if (bondingManager.activeClients.isNotEmpty() && filteredClients.isEmpty()) {
            throw IllegalStateException("Enable at least one network channel")
        }
        val probe = probeMetadata(url, fallbackName, disabledInterfaces)
        val clients = ConcurrentHashMap(
            if (probe.usedDefaultFallback) {
                mapOf("DEFAULT" to bondingManager.defaultClient)
            } else {
                filteredClients.ifEmpty { mapOf("DEFAULT" to bondingManager.defaultClient) }
            }
        )
        val singleStreamLabel = probe.activeLabel
        val singleStreamClient = if (probe.usedDefaultFallback) {
            bondingManager.defaultClient
        } else {
            clients[singleStreamLabel] ?: bondingManager.defaultClient
        }

        val actualDest = File(destDir, probe.fileName)
        val canonicalDir = destDir.canonicalPath.let { if (it.endsWith(File.separator)) it else it + File.separator }
        if (!actualDest.canonicalPath.startsWith(canonicalDir)) {
            throw SecurityException("Unsafe resolved filename: ${probe.fileName}")
        }
        val session = DownloadSession(actualDest)
        onFileResolved(actualDest, session)

        val totalLength = probe.totalLength
        val etag = probe.etag
        val chunkUrl = probe.finalUrl.ifBlank { url }

        if (!probe.supportsRange || totalLength <= 0) {
            // Fallback to single-stream download when server does not support byte ranges
            downloadSingleStream(
                singleStreamLabel, singleStreamClient, chunkUrl, actualDest, totalLength,
                disabledInterfaces, onProgress
            )
            return@withContext !isPaused.get()
        }

        // Pre-flight check storage space
        StorageSafety.assertSufficientSpace(actualDest.parentFile ?: actualDest, totalLength)

        // 2. Resume check or fresh allocation
        val isResumed = session.loadExisting(url, etag)
        val activeBlockSize = (if (isResumed) session.loadedBlockSize else null) ?: computeBlockSize(totalLength)

        val completed = RandomAccessFile(actualDest, "rw").use { raf ->
            if (!isResumed) {
                raf.setLength(totalLength)
            }
            val channel = raf.channel

            // 3. Build backlog of remaining blocks
            val queue = ConcurrentLinkedQueue<Block>()
            var offset = 0L
            var blockId = 0
            while (offset < totalLength) {
                val end = (offset + activeBlockSize - 1).coerceAtMost(totalLength - 1)
                if (!session.completedBlocks.contains(blockId)) {
                    queue.add(Block(blockId, offset, end))
                }
                offset = end + 1
                blockId++
            }

            val initialDownloaded = session.completedBlocks.sumOf { id ->
                val start = id * activeBlockSize
                val end = ((id + 1) * activeBlockSize - 1).coerceAtMost(totalLength - 1)
                (end - start + 1).coerceAtLeast(0L)
            }
            val totalDownloaded = AtomicLong(initialDownloaded)
            val interfaceBytes = ConcurrentHashMap<String, AtomicLong>().apply {
                clients.keys.forEach { put(it, AtomicLong(0L)) }
            }
            val activeWorkers = ConcurrentHashMap<String, AtomicInteger>().apply {
                clients.keys.forEach { put(it, AtomicInteger(0)) }
            }
            val channelNotes = ConcurrentHashMap<String, String>()
            val workers = CopyOnWriteArrayList<Job>()
            val lastWorkerError = AtomicReference<String?>(null)
            val lastProgressEmitMs = AtomicLong(0L)
            val inFlight = ConcurrentHashMap<Long, InFlightBlock>()
            val blockStates = ConcurrentHashMap<Int, BlockCompletionState>()

            fun spawnWorker(label: String, client: OkHttpClient) {
                activeWorkers[label]!!.incrementAndGet()
                workers.add(
                    launch(Dispatchers.IO) {
                        try {
                            runWorker(
                                label, client, clients, queue, chunkUrl, channel, session,
                                totalDownloaded, interfaceBytes[label]!!, cellularLimitBytes,
                                totalLength, lastWorkerError, lastProgressEmitMs,
                                inFlight, blockStates, channelNotes, onProgress
                            )
                        } finally {
                            activeWorkers[label]!!.decrementAndGet()
                        }
                    }
                )
            }

            // 4. Spawn initial workers per interface (4x Wi-Fi/Ethernet, 2x Cellular, or 1x for small files)
            clients.forEach { (label, client) ->
                val initialCount = if (totalLength < 2 * activeBlockSize) 1 else if (label == "CELLULAR") 2 else 4
                repeat(initialCount) { spawnWorker(label, client) }
            }
            _interfaceMetrics.value = clients.keys.associateWith { label ->
                InterfaceMetrics(label = label, activeStreams = activeWorkers[label]!!.get())
            }

            // 5. Aggregated 1-second telemetry, adaptive stream scaling, dynamic interface pickup & state flush
            val ticker = launch(Dispatchers.Default) {
                val prevBytes = ConcurrentHashMap<String, Long>().apply {
                    clients.keys.forEach { put(it, 0L) }
                }
                val smoothedSpeeds = ConcurrentHashMap<String, Long>().apply {
                    clients.keys.forEach { put(it, 0L) }
                }
                val prevThroughput = ConcurrentHashMap<String, Long>().apply {
                    clients.keys.forEach { put(it, 0L) }
                }
                var lastTickMs = System.currentTimeMillis()
                while (isActive && !isPaused.get()) {
                    delay(1000)
                    val now = System.currentTimeMillis()
                    val elapsedMs = (now - lastTickMs).coerceAtLeast(1L)
                    lastTickMs = now

                    // Dynamically pick up newly connected or replaced interfaces mid-download
                    if (!probe.usedDefaultFallback && !isPaused.get() && queue.isNotEmpty()) {
                        bondingManager.activeClients.forEach { (key, client) ->
                            if (key !in disabledInterfaces) {
                                val existing = clients[key]
                                if (!interfaceBytes.containsKey(key)) {
                                    clients[key] = client
                                    interfaceBytes[key] = AtomicLong(0L)
                                    activeWorkers[key] = AtomicInteger(0)
                                    prevBytes[key] = 0L
                                    prevThroughput[key] = 0L
                                    val initialCount = if (totalLength < 2 * activeBlockSize) 1 else if (key == "CELLULAR") 2 else 4
                                    repeat(initialCount) { spawnWorker(key, client) }
                                } else if (existing !== client) {
                                    clients[key] = client
                                    channelNotes.remove(key)
                                    if ((activeWorkers[key]?.get() ?: 0) == 0) {
                                        val respawnCount = if (totalLength < 2 * activeBlockSize) 1 else if (key == "CELLULAR") 2 else 4
                                        repeat(respawnCount) { spawnWorker(key, client) }
                                    }
                                }
                            }
                        }
                    }

                    val updated = LinkedHashMap<String, InterfaceMetrics>()
                    clients.keys.forEach { label ->
                        val total = interfaceBytes[label]?.get() ?: 0L
                        val delta = (total - (prevBytes[label] ?: 0L)).coerceAtLeast(0L)
                        prevBytes[label] = total
                        val instantBps = (delta * 1000L) / elapsedMs
                        val smoothedBps = smoothSpeedBps(smoothedSpeeds[label] ?: 0L, instantBps)
                        smoothedSpeeds[label] = smoothedBps
                        val hitCap = label == "CELLULAR" && cellularLimitBytes != null && total >= cellularLimitBytes
                        val isConnected = label == "DEFAULT" || bondingManager.activeClients.containsKey(label)
                        updated[label] = InterfaceMetrics(
                            label = label,
                            speedBps = smoothedBps,
                            bytesReceived = total,
                            isActive = isConnected && !hitCap,
                            activeStreams = activeWorkers[label]?.get() ?: 0,
                            statusNote = when {
                                hitCap -> "Cap reached"
                                !isConnected -> "Reconnecting..."
                                else -> channelNotes[label]
                            }
                        )
                    }
                    if ("CELLULAR" !in disabledInterfaces && !bondingManager.activeClients.containsKey("CELLULAR")) {
                        updated["CELLULAR"] = InterfaceMetrics(
                            label = "CELLULAR",
                            isActive = false,
                            statusNote = "Radio unavailable"
                        )
                    }
                    _interfaceMetrics.value = updated

                    if (!isPaused.get() && queue.size >= 2) {
                        clients.forEach { (label, client) ->
                            val currentCount = activeWorkers[label]?.get() ?: 0
                            val maxStreams = if (label == "CELLULAR") 4 else 8
                            val speed = updated[label]?.speedBps ?: 0L
                            val prevSpeed = prevThroughput[label] ?: 0L
                            val isChannelActive = updated[label]?.isActive == true
                            if (isChannelActive && currentCount in 1 until maxStreams && speed > 0 &&
                                (currentCount <= 2 || speed >= prevSpeed * 1.10)
                            ) {
                                spawnWorker(label, client)
                            }
                            prevThroughput[label] = speed
                        }
                    }

                    session.persist(url, totalLength, etag, activeBlockSize)
                }
            }

            while (workers.any { it.isActive }) {
                workers.toList().joinAll()
            }

            // Survive transient Wi-Fi <-> Wi-Fi or Wi-Fi <-> Cellular handoff gaps
            var handoffWaitCycles = 0
            var handoffRecoveries = 0
            while (!isPaused.get() && queue.isNotEmpty() && handoffWaitCycles < 24 && handoffRecoveries < 4) {
                val err = lastWorkerError.get()
                val isPermanentHttpError = err != null && (err.startsWith("HTTP 40") || err.startsWith("HTTP 41"))
                val hitCellularCapOnly = clients.keys == setOf("CELLULAR") &&
                    cellularLimitBytes != null &&
                    (interfaceBytes["CELLULAR"]?.get() ?: 0L) >= cellularLimitBytes
                if (isPermanentHttpError || hitCellularCapOnly) break

                val availableEntries = if (probe.usedDefaultFallback) {
                    listOf("DEFAULT" to bondingManager.defaultClient)
                } else {
                    bondingManager.activeClients.entries
                        .filter { it.key !in disabledInterfaces }
                        .filter { (key, _) ->
                            key != "CELLULAR" || cellularLimitBytes == null ||
                                (interfaceBytes["CELLULAR"]?.get() ?: 0L) < cellularLimitBytes
                        }
                        .map { it.key to it.value }
                }

                if (availableEntries.isNotEmpty()) {
                    lastWorkerError.set(null)
                    handoffRecoveries++
                    availableEntries.forEach { (key, newClient) ->
                        clients[key] = newClient
                        channelNotes.remove(key)
                        interfaceBytes.putIfAbsent(key, AtomicLong(0L))
                        activeWorkers.putIfAbsent(key, AtomicInteger(0))
                        val count = if (totalLength < 2 * activeBlockSize) 1 else if (key == "CELLULAR") 2 else 4
                        repeat(count) { spawnWorker(key, newClient) }
                    }
                    while (workers.any { it.isActive }) {
                        workers.toList().joinAll()
                    }
                    handoffWaitCycles = 0
                    continue
                }

                delay(500L)
                handoffWaitCycles++
            }
            ticker.cancel()
            channel.force(false)

            val done = !isPaused.get() && queue.isEmpty()
            if (done) {
                onProgress(totalLength, totalLength)
                session.cleanup()
            } else {
                session.persist(url, totalLength, etag, activeBlockSize)
                val hitCellularCapOnly = clients.keys == setOf("CELLULAR") &&
                    cellularLimitBytes != null &&
                    (interfaceBytes["CELLULAR"]?.get() ?: 0L) >= cellularLimitBytes
                if (!isPaused.get() && queue.isNotEmpty() && lastWorkerError.get() != null && !hitCellularCapOnly) {
                    throw IOException(lastWorkerError.get())
                }
            }
            done
        }
        return@withContext completed
    }

    private suspend fun runWorker(
        label: String,
        client: OkHttpClient,
        clients: ConcurrentHashMap<String, OkHttpClient>,
        queue: ConcurrentLinkedQueue<Block>,
        url: String,
        channel: FileChannel,
        session: DownloadSession,
        totalDownloaded: AtomicLong,
        adapterBytes: AtomicLong,
        cellularLimitBytes: Long?,
        totalLength: Long,
        lastWorkerError: AtomicReference<String?>,
        lastProgressEmitMs: AtomicLong,
        inFlight: ConcurrentHashMap<Long, InFlightBlock>,
        blockStates: ConcurrentHashMap<Int, BlockCompletionState>,
        channelNotes: ConcurrentHashMap<String, String>,
        onProgress: (Long, Long) -> Unit
    ) {
        val buf = ByteArray(128 * 1024)
        val retryDelays = longArrayOf(300L, 900L, 1800L)

        while (!isPaused.get()) {
            if (label == "CELLULAR" && cellularLimitBytes != null && adapterBytes.get() >= cellularLimitBytes) {
                break
            }
            val polled = queue.poll()
            val block: Block
            val blockState: BlockCompletionState
            if (polled != null) {
                block = polled
                blockState = blockStates.computeIfAbsent(block.id) { BlockCompletionState() }
                if (blockState.activeParts.incrementAndGet() == 1) {
                    blockState.failed.set(false)
                }
            } else {
                // Tail phase: steal second half of largest remaining in-flight block (>= 512 KB)
                val stolen = stealTailBlock(inFlight, blockStates) ?: break
                block = stolen.first
                blockState = stolen.second
            }

            val myInFlight = InFlightBlock(
                id = block.id,
                startByte = block.start,
                nextByte = AtomicLong(block.start),
                endByte = AtomicLong(block.end)
            )
            inFlight[block.start] = myInFlight

            var pos = block.start
            var partSucceeded = false
            var attempt = 0

            try {
                while (!isPaused.get()) {
                    val currentEnd = myInFlight.endByte.get()
                    if (pos > currentEnd) {
                        partSucceeded = true
                        break
                    }
                    try {
                        val req = Request.Builder()
                            .url(url)
                            .addHeader("Range", "bytes=$pos-$currentEnd")
                            .build()

                        val activeClient = if (label == "DEFAULT") {
                            bondingManager.defaultClient
                        } else {
                            bondingManager.activeClients[label] ?: clients[label] ?: client
                        }
                        activeClient.newCall(req).execute().use { res ->
                            if (res.code == 429 || res.code == 503) {
                                blockState.failed.set(true)
                                if (pos <= myInFlight.endByte.get()) {
                                    queue.add(Block(block.id, pos, myInFlight.endByte.get()))
                                }
                                return
                            }
                            if (res.code == 403 || res.code == 401) {
                                channelNotes[label] = "Rejected (${res.code} IP-locked)"
                            }
                            if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                            val stream = res.body?.byteStream() ?: throw IOException("Null stream")

                            var read: Int
                            while (stream.read(buf).also { read = it } != -1) {
                                if (isPaused.get()) {
                                    blockState.failed.set(true)
                                    val limit = myInFlight.endByte.get()
                                    if (pos <= limit) {
                                        queue.add(Block(block.id, pos, limit))
                                    }
                                    return
                                }
                                val currentLimit = myInFlight.endByte.get()
                                if (pos > currentLimit) break
                                val writable = minOf(read.toLong(), currentLimit - pos + 1).toInt()
                                if (writable <= 0) break

                                val bb = ByteBuffer.wrap(buf, 0, writable)
                                while (bb.hasRemaining()) {
                                    pos += channel.write(bb, pos)
                                }
                                myInFlight.nextByte.set(pos)
                                adapterBytes.addAndGet(writable.toLong())
                                val current = totalDownloaded.addAndGet(writable.toLong())
                                val now = System.currentTimeMillis()
                                val prevEmit = lastProgressEmitMs.get()
                                if (now - prevEmit >= 100L && lastProgressEmitMs.compareAndSet(prevEmit, now)) {
                                    onProgress(current, totalLength)
                                }
                                if (pos > myInFlight.endByte.get()) break
                            }
                        }
                        partSucceeded = true
                        break
                    } catch (e: Exception) {
                        val isPermanentHttp = e.message?.let {
                            it.startsWith("HTTP 40") || it.startsWith("HTTP 41")
                        } == true
                        val canRetry = !isPaused.get() && !isPermanentHttp && attempt < retryDelays.size
                        if (canRetry) {
                            delay(retryDelays[attempt])
                            attempt++
                        } else {
                            lastWorkerError.compareAndSet(null, e.localizedMessage ?: e.javaClass.simpleName)
                            blockState.failed.set(true)
                            val limit = myInFlight.endByte.get()
                            if (!isPaused.get() && pos <= limit) {
                                queue.add(Block(block.id, pos, limit))
                            }
                            return
                        }
                    }
                }
            } finally {
                inFlight.remove(block.start)
                if (!partSucceeded) {
                    blockState.failed.set(true)
                }
                if (blockState.activeParts.decrementAndGet() == 0) {
                    if (!blockState.failed.get() && !isPaused.get()) {
                        session.completedBlocks.add(block.id)
                    }
                    blockStates.remove(block.id)
                }
            }
        }
    }

    private fun stealTailBlock(
        inFlight: ConcurrentHashMap<Long, InFlightBlock>,
        blockStates: ConcurrentHashMap<Int, BlockCompletionState>
    ): Pair<Block, BlockCompletionState>? {
        val candidate = inFlight.values
            .maxByOrNull { it.endByte.get() - it.nextByte.get() + 1 }
            ?: return null
        val oldEnd = candidate.endByte.get()
        val currentNext = candidate.nextByte.get()
        val remaining = oldEnd - currentNext + 1
        if (remaining < 512L * 1024) return null

        val state = blockStates[candidate.id] ?: return null
        state.activeParts.incrementAndGet()
        val mid = currentNext + remaining / 2
        if (!candidate.endByte.compareAndSet(oldEnd, mid)) {
            state.activeParts.decrementAndGet()
            return null
        }
        return Block(candidate.id, mid + 1, oldEnd) to state
    }

    companion object {
        fun computeBlockSize(totalLength: Long): Long = when {
            totalLength < 10L * 1024 * 1024 -> 512L * 1024
            totalLength <= 100L * 1024 * 1024 -> 2L * 1024 * 1024
            totalLength <= 1024L * 1024 * 1024 -> 4L * 1024 * 1024
            else -> 8L * 1024 * 1024
        }
    }

    fun pause() {
        isPaused.set(true)
    }

    private fun singleStreamMetrics(
        label: String,
        speedBps: Long,
        bytesReceived: Long,
        isActive: Boolean,
        activeStreams: Int,
        disabledInterfaces: Set<String>
    ): Map<String, InterfaceMetrics> {
        val map = LinkedHashMap<String, InterfaceMetrics>()
        map[label] = InterfaceMetrics(
            label = label,
            speedBps = speedBps,
            bytesReceived = bytesReceived,
            isActive = isActive,
            activeStreams = activeStreams
        )
        bondingManager.activeClients.keys.forEach { otherKey ->
            if (otherKey != label && otherKey !in disabledInterfaces) {
                map[otherKey] = InterfaceMetrics(
                    label = otherKey,
                    isActive = false,
                    activeStreams = 0,
                    statusNote = "Single-stream (no 206)"
                )
            }
        }
        return map
    }

    private suspend fun downloadSingleStream(
        label: String,
        client: OkHttpClient,
        url: String,
        dest: File,
        knownLength: Long,
        disabledInterfaces: Set<String>,
        onProgress: (Long, Long) -> Unit
    ) {
        if (knownLength > 0) {
            StorageSafety.assertSufficientSpace(dest.parentFile ?: dest, knownLength)
        }
        var currentLabel = label
        var currentClient = client
        var downloaded = 0L
        var attempt = 0
        val maxHandoffAttempts = 3

        try {
            while (!isPaused.get()) {
                downloaded = 0L
                _interfaceMetrics.value = singleStreamMetrics(currentLabel, 0L, 0L, true, 1, disabledInterfaces)
                try {
                    val req = Request.Builder().url(url).build()
                    currentClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) throw IOException("HTTP ${res.code}: ${res.message}")
                        val total = knownLength.takeIf { it > 0 } ?: res.header("Content-Length")?.toLongOrNull() ?: -1L
                        val stream = res.body?.byteStream() ?: throw IOException("Empty response body")
                        dest.outputStream().use { out ->
                            val buf = ByteArray(128 * 1024)
                            var lastTickTime = System.currentTimeMillis()
                            var bytesSinceTick = 0L
                            var smoothedBps = 0L
                            var read: Int
                            while (stream.read(buf).also { read = it } != -1) {
                                if (isPaused.get()) return
                                out.write(buf, 0, read)
                                downloaded += read
                                bytesSinceTick += read
                                val now = System.currentTimeMillis()
                                val deltaMs = now - lastTickTime
                                if (deltaMs >= 500L) {
                                    val instantBps = (bytesSinceTick * 1000L) / deltaMs.coerceAtLeast(1L)
                                    smoothedBps = smoothSpeedBps(smoothedBps, instantBps)
                                    _interfaceMetrics.value = singleStreamMetrics(
                                        currentLabel, smoothedBps, downloaded, true, 1, disabledInterfaces
                                    )
                                    lastTickTime = now
                                    bytesSinceTick = 0L
                                }
                                onProgress(downloaded, if (total > 0) total else downloaded)
                            }
                        }
                    }
                    return
                } catch (e: IOException) {
                    val isPermanentHttp = e.message?.let {
                        it.startsWith("HTTP 40") || it.startsWith("HTTP 41")
                    } == true
                    attempt++
                    if (isPaused.get() || isPermanentHttp || attempt >= maxHandoffAttempts) {
                        throw e
                    }
                    // Wait briefly for a replacement interface during Wi-Fi <-> Wi-Fi or Wi-Fi <-> Cellular switch
                    var switched: Pair<String, OkHttpClient>? = null
                    for (waitStep in 0 until 16) {
                        if (isPaused.get()) return
                        val nextEntry = bondingManager.getProbeClientEntry(disabledInterfaces)
                        if (nextEntry.first != "DEFAULT" || bondingManager.activeClients.isEmpty()) {
                            if (nextEntry.first != "DEFAULT" || waitStep >= 6) {
                                switched = nextEntry
                                break
                            }
                        }
                        delay(500L)
                    }
                    if (switched == null) throw e
                    currentLabel = switched.first
                    currentClient = switched.second
                }
            }
        } finally {
            _interfaceMetrics.value = singleStreamMetrics(currentLabel, 0L, downloaded, false, 0, disabledInterfaces)
        }
    }

    private fun smoothSpeedBps(prevSmoothed: Long, instantBps: Long): Long {
        if (prevSmoothed <= 0L) return instantBps
        val alpha = if (instantBps >= prevSmoothed) 0.35 else 0.25
        val next = (prevSmoothed * (1.0 - alpha) + instantBps * alpha).toLong()
        return if (instantBps == 0L && next < 10_000L) 0L else next
    }

    private fun resolveFileName(res: Response, fallbackName: String): String {
        val disposition = res.header("Content-Disposition")
        val fromExtDisp = disposition?.let {
            Regex("""filename\*\s*=\s*(?:UTF-8|utf-8)?'[^']*'([^;\r\n]+)""", RegexOption.IGNORE_CASE)
                .find(it)?.groupValues?.getOrNull(1)?.trim()?.removeSurrounding("\"")
                ?.let { raw ->
                    try {
                        URLDecoder.decode(raw, "UTF-8")
                    } catch (_: Exception) {
                        raw
                    }
                }
        }?.takeIf { it.isNotBlank() }

        val fromPlainDisp = disposition?.let {
            Regex("""filename\s*=\s*"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
                .find(it)?.groupValues?.getOrNull(1)?.trim()
        }?.takeIf { it.isNotBlank() }

        val fromRedirect = res.request.url.pathSegments.lastOrNull()
            ?.takeIf { it.isNotBlank() && !it.equals("download", ignoreCase = true) }
            ?: extractFileName(res.request.url.toString()).takeIf { it != "download.bin" }

        val candidate = fromExtDisp
            ?: fromPlainDisp
            ?: fromRedirect
            ?: fallbackName.ifBlank { "download.bin" }

        val sanitized = candidate.replace(Regex("""[/\\:*?"<>|]"""), "_").trim().ifBlank { "download.bin" }
        val mime = res.header("Content-Type")?.substringBefore(";")?.trim()?.lowercase()
        val hasExtension = sanitized.contains('.') && !sanitized.endsWith('.')
        val isGenericBin = sanitized.endsWith(".bin", ignoreCase = true) && mime != "application/octet-stream"

        if ((!hasExtension || isGenericBin) && !mime.isNullOrBlank()) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?: MIME_EXTENSION_FALLBACK[mime]
            if (!ext.isNullOrBlank()) {
                val base = if (isGenericBin) sanitized.dropLast(4) else sanitized.trimEnd('.')
                return "${base.take((119 - ext.length).coerceAtLeast(1))}.$ext"
            }
        }

        return sanitized.take(120)
    }
}
