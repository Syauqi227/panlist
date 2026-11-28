package com.metrolist.desktop.discord

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.UUID

data class DiscordActivityPayload(
    val type: Int = 2, // 2 = Listening, 0 = Playing
    val details: String? = null,
    val state: String? = null,
    val startTimestamp: Long? = null,
    val endTimestamp: Long? = null,
    val largeImage: String? = null,
    val largeText: String? = null,
    val smallImage: String? = null,
    val smallText: String? = null,
    val buttons: List<Pair<String, String>> = emptyList(),
)

class DiscordIpcClient(
    var clientId: String = DEFAULT_CLIENT_ID,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
) {
    companion object {
        const val DEFAULT_CLIENT_ID = "1560875581988671528"
        private const val OP_HANDSHAKE = 0
        private const val OP_FRAME = 1
        private const val OP_CLOSE = 2
        private const val OP_PING = 3
        private const val OP_PONG = 4

        private val PING_PACKET_BYTES: ByteArray = ByteBuffer.allocate(10)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(OP_PING)
            .putInt(2)
            .put('{'.code.toByte())
            .put('}'.code.toByte())
            .array()
    }

    @Volatile
    private var pipe: RandomAccessFile? = null
    private val mutex = Mutex()

    @Volatile
    private var isConnected = false

    @Volatile
    private var isRunning = false

    @Volatile
    private var currentActivity: DiscordActivityPayload? = null
    private var connectionLoopJob: Job? = null
    private var senderJob: Job? = null
    private val activitySignal = Channel<Unit>(Channel.CONFLATED)
    private val wakeConnectionSignal = Channel<Unit>(Channel.CONFLATED)

    internal var pipePathsOverride: List<String>? = null

    var onStatusChanged: ((Boolean) -> Unit)? = null

    fun start() {
        if (isRunning) return
        isRunning = true
        startSenderLoop()
        startConnectionLoop()
    }

    fun stop() {
        isRunning = false
        connectionLoopJob?.cancel()
        senderJob?.cancel()
        currentActivity = null
        scope.launch(Dispatchers.IO) {
            clearAndCloseInternal(onlyIfStopped = true)
        }
    }

    fun stopBlocking(timeoutMs: Long = 800L) {
        isRunning = false
        connectionLoopJob?.cancel()
        senderJob?.cancel()
        currentActivity = null
        try {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(timeoutMs) {
                    clearAndCloseInternal(onlyIfStopped = false)
                }
            }
        } catch (_: Throwable) {
        } finally {
            // Pastikan pipe benar-benar tertutup meskipun mutex sempat tertahan
            closePipeInternal()
            notifyStatus(false)
        }
    }

    private suspend fun clearAndCloseInternal(onlyIfStopped: Boolean = false) {
        mutex.withLock {
            if (onlyIfStopped && isRunning) return@withLock
            val currentPipe = pipe
            if (isConnected && currentPipe != null) {
                try {
                    val clearJson = buildActivityJson(null)
                    writePacketInternal(currentPipe, OP_FRAME, clearJson)
                    val hasAck = waitForData(currentPipe, 180L, ignoreRunningState = true)
                    if (hasAck) {
                        readPacketInternal(currentPipe)
                    }
                    writePacketInternal(currentPipe, OP_CLOSE, "{}")
                } catch (_: Throwable) {}
            }
            closePipeInternal()
            notifyStatus(false)
        }
    }

    fun updateClientId(newId: String) {
        if (newId.isBlank() || newId == clientId) return
        clientId = newId.trim()
        if (isRunning) {
            scope.launch {
                mutex.withLock { closePipeInternal() }
                notifyStatus(false)
            }
        }
    }

    fun setActivity(activity: DiscordActivityPayload?) {
        currentActivity = activity
        if (!isRunning) return
        if (isConnected) {
            activitySignal.trySend(Unit)
        } else if (activity != null) {
            wakeConnectionSignal.trySend(Unit)
        }
    }

    fun clearActivity() {
        currentActivity = null
        if (!isConnected || !isRunning) return
        activitySignal.trySend(Unit)
    }

    private fun startSenderLoop() {
        senderJob?.cancel()
        senderJob = scope.launch(Dispatchers.IO) {
            for (signal in activitySignal) {
                if (!isActive || !isRunning) break
                if (isConnected) {
                    sendActivityPayload(currentActivity)
                }
            }
        }
    }

    private fun startConnectionLoop() {
        connectionLoopJob?.cancel()
        connectionLoopJob = scope.launch(Dispatchers.IO) {
            while (isActive && isRunning) {
                val hasActivePresence = currentActivity != null
                if (!isConnected) {
                    val connected = connectPipe()
                    if (connected && isRunning) {
                        currentActivity?.let { activitySignal.trySend(Unit) }
                    }
                } else if (hasActivePresence) {
                    // Cek keaktifan pipe hanya saat kartu sedang aktif tampil di Discord
                    checkConnectionHealth()
                }

                val sleepMs = when {
                    isConnected && hasActivePresence -> 15_000L
                    isConnected && !hasActivePresence -> 60_000L
                    !isConnected && hasActivePresence -> 5_000L
                    else -> 30_000L
                }
                withTimeoutOrNull(sleepMs) {
                    wakeConnectionSignal.receive()
                }
            }
        }
    }

    private suspend fun connectPipe(): Boolean = mutex.withLock {
        closePipeInternal()
        val paths = pipePathsOverride ?: (0..9).map { "\\\\.\\pipe\\discord-ipc-$it" }
        for (pipePath in paths) {
            if (!isRunning) return false
            try {
                val file = RandomAccessFile(pipePath, "rw")

                // Kirim Handshake
                val handshakeJson = buildJsonObject {
                    put("v", 1)
                    put("client_id", clientId)
                }.toString()

                writePacketInternal(file, OP_HANDSHAKE, handshakeJson)

                // Tunggu respon READY dari Discord (maks 1 detik)
                val hasData = waitForData(file, 1000L)
                if (hasData) {
                    val (op, _) = readPacketInternal(file)
                    if (op == OP_FRAME) {
                        pipe = file
                        isConnected = true
                        notifyStatus(true)
                        return true
                    }
                }
                file.close()
            } catch (_: Exception) {
                closePipeInternal()
            }
        }
        notifyStatus(false)
        return false
    }

    private suspend fun checkConnectionHealth() = mutex.withLock {
        val currentPipe = pipe ?: return@withLock
        if (!isConnected || !isRunning) return@withLock

        try {
            currentPipe.write(PING_PACKET_BYTES)
            val hasData = waitForData(currentPipe, 500L)
            if (hasData) {
                readPacketInternal(currentPipe)
            }
        } catch (_: Throwable) {
            closePipeInternal()
            notifyStatus(false)
        }
    }

    private suspend fun sendActivityPayload(activity: DiscordActivityPayload?) {
        mutex.withLock {
            val currentPipe = pipe ?: return@withLock
            if (!isConnected || !isRunning) return@withLock

            try {
                val payload = buildActivityJson(activity)
                writePacketInternal(currentPipe, OP_FRAME, payload)

                // Bersihkan buffer respon dari Discord
                val hasData = waitForData(currentPipe, 500L)
                if (hasData) {
                    readPacketInternal(currentPipe)
                }
            } catch (_: Throwable) {
                closePipeInternal()
                notifyStatus(false)
            }
        }
    }

    private fun waitForData(
        file: RandomAccessFile,
        timeoutMs: Long,
        ignoreRunningState: Boolean = false,
    ): Boolean {
        val startTime = System.currentTimeMillis()
        while ((ignoreRunningState || isRunning) && System.currentTimeMillis() - startTime < timeoutMs) {
            try {
                if (file.length() > 0) return true
            } catch (_: Throwable) {
                return false
            }
            Thread.sleep(25)
        }
        return false
    }

    private fun readPacketInternal(raf: RandomAccessFile): Pair<Int, String> {
        val header = ByteArray(8)
        raf.readFully(header)
        val headerBuf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val op = headerBuf.int
        val len = headerBuf.int
        if (len < 0 || len > 1_048_576) {
            throw IOException("Invalid Discord IPC packet length: $len")
        }

        val body = ByteArray(len)
        raf.readFully(body)
        val jsonStr = String(body, StandardCharsets.UTF_8)
        return Pair(op, jsonStr)
    }

    internal fun buildActivityJson(activity: DiscordActivityPayload?): String {
        val pid = getPid()
        val root = buildJsonObject {
            put("cmd", "SET_ACTIVITY")
            putJsonObject("args") {
                put("pid", pid)
                if (activity == null) {
                    put("activity", JsonNull)
                } else {
                    putJsonObject("activity") {
                        put("type", activity.type)
                        activity.details?.takeIf { it.isNotBlank() }?.let {
                            put("details", it.padToMinLen(2).take(128))
                        }
                        activity.state?.takeIf { it.isNotBlank() }?.let {
                            put("state", it.padToMinLen(2).take(128))
                        }

                        if (activity.startTimestamp != null || activity.endTimestamp != null) {
                            putJsonObject("timestamps") {
                                activity.startTimestamp?.let { put("start", it) }
                                activity.endTimestamp?.let { put("end", it) }
                            }
                        }

                        if (activity.largeImage != null || activity.smallImage != null) {
                            putJsonObject("assets") {
                                activity.largeImage?.let { put("large_image", it) }
                                activity.largeText?.let { put("large_text", it.take(128)) }
                                activity.smallImage?.let { put("small_image", it) }
                                activity.smallText?.let { put("small_text", it.take(128)) }
                            }
                        }

                        if (activity.buttons.isNotEmpty()) {
                            putJsonArray("buttons") {
                                for ((label, url) in activity.buttons.take(2)) {
                                    addJsonObject {
                                        put("label", label.take(32))
                                        put("url", url.take(512))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            put("nonce", UUID.randomUUID().toString())
        }

        return root.toString()
    }

    private fun writePacketInternal(raf: RandomAccessFile, op: Int, json: String) {
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        val buf = ByteBuffer.allocate(8 + bytes.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(op)
        buf.putInt(bytes.size)
        buf.put(bytes)
        raf.write(buf.array())
    }

    private fun closePipeInternal() {
        isConnected = false
        try {
            pipe?.close()
        } catch (_: Throwable) {}
        pipe = null
    }

    private fun notifyStatus(connected: Boolean) {
        try {
            onStatusChanged?.invoke(connected)
        } catch (_: Throwable) {}
    }

    private fun getPid(): Int {
        return try {
            ProcessHandle.current().pid().toInt()
        } catch (_: Throwable) {
            1000
        }
    }

    private fun String.padToMinLen(minLen: Int): String {
        return if (this.length < minLen) this.padEnd(minLen, ' ') else this
    }
}
