package com.vocablearn.data.tts

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The fixed provider voices supported by MiMo's documented v2.5 TTS endpoint. */
enum class MimoVoice(val wireName: String) {
    DEFAULT("mimo_default"),
    BINGTANG("冰糖"),
    JASMINE("茉莉"),
    SODA("苏打"),
    BIRCH("白桦"),
    MIA("Mia"),
    CHLOE("Chloe"),
    MILO("Milo"),
    DEAN("Dean"),
    ;

    companion object {
        fun fromWireName(value: String?): MimoVoice =
            entries.firstOrNull { it.wireName == value } ?: DEFAULT
    }
}

internal fun interface MimoVoiceProvider {
    suspend fun currentVoice(): MimoVoice
}

/** Android supplies this only for cache misses; cached speech remains playable offline. */
internal fun interface MimoTtsNetworkAvailability {
    fun isValidated(): Boolean
}

internal fun canSynthesizeMimoCacheMiss(availability: MimoTtsNetworkAvailability): Boolean =
    availability.isValidated()

/**
 * Device-global, ephemeral generated-audio cache. Entries are bounded to 40 WAV files or 20 MiB,
 * evicting least-recently-used files after each successful atomic write.
 */
internal class MimoTtsCache(
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val state = cacheStates.getOrPut(directory.absoluteFile.path) { CacheState() }

    suspend fun find(key: MimoTtsCacheKey): MimoTtsCacheEntry? = withContext(ioDispatcher) {
        state.lock.withLock {
            val file = File(directory, key.fileName)
            file.takeIf(File::isFile)?.let {
                val version = state.entryVersions.getOrPut(key.value) { state.nextOrder() }
                state.touch(key, it)
                MimoTtsCacheEntry(it, key, version)
            }
        }
    }

    suspend fun newWriteToken(): MimoTtsCacheWriteToken = state.lock.withLock {
        MimoTtsCacheWriteToken(state, state.generation)
    }

    /** Returns null when a clear happened after [token] was created or storage cannot cache safely. */
    suspend fun write(
        token: MimoTtsCacheWriteToken,
        key: MimoTtsCacheKey,
        wavBytes: ByteArray,
    ): MimoTtsCacheEntry? = withContext(ioDispatcher) {
        if (wavBytes.isEmpty() || wavBytes.size > MAX_BYTES) return@withContext null
        state.lock.withLock {
            if (token.state !== state || token.generation != state.generation) return@withLock null
            if (!directory.exists() && !directory.mkdirs()) return@withLock null

            val target = File(directory, key.fileName)
            val temporary = File(directory, ".${key.value}.${UUID.randomUUID()}.tmp")
            try {
                temporary.outputStream().use { it.write(wavBytes) }
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
                val version = state.nextOrder()
                state.entryVersions[key.value] = version
                state.touch(key, target)
                enforceBoundsLocked()
                target.takeIf(File::isFile)?.let { MimoTtsCacheEntry(it, key, version) }
            } catch (_: Exception) {
                temporary.delete()
                null
            }
        }
    }

    suspend fun clear(): Int = withContext(ioDispatcher) {
        state.lock.withLock {
            state.generation += 1
            state.entryVersions.clear()
            state.accessOrders.clear()
            directory.listFiles()
                ?.filter { it.isFile && it.name.endsWith(WAV_EXTENSION) }
                ?.count { it.delete() }
                ?: 0
        }
    }

    /** Removes [entry] only if it has not been atomically replaced since playback started. */
    suspend fun remove(entry: MimoTtsCacheEntry) = withContext(ioDispatcher) {
        state.lock.withLock {
            if (entry.file.parentFile?.absoluteFile != directory.absoluteFile) return@withLock
            if (state.entryVersions[entry.key.value] != entry.version) return@withLock
            if (entry.file.delete()) {
                state.entryVersions.remove(entry.key.value)
                state.accessOrders.remove(entry.key.value)
            }
        }
    }

    private fun enforceBoundsLocked() {
        val files = directory.listFiles()
            ?.filter { it.isFile && it.name.endsWith(WAV_EXTENSION) }
            ?.sortedWith(
                compareBy<File> { state.accessOrders[it.nameWithoutExtension] ?: it.lastModified() }
                    .thenBy { it.name },
            )
            ?.toMutableList()
            ?: return
        var totalBytes = files.sumOf(File::length)
        while (files.size > MAX_FILES || totalBytes > MAX_BYTES) {
            val oldest = files.removeFirst()
            totalBytes -= oldest.length()
            if (oldest.delete()) {
                val key = oldest.nameWithoutExtension
                state.entryVersions.remove(key)
                state.accessOrders.remove(key)
            }
        }
    }

    companion object {
        const val DIRECTORY_NAME = "mimo_tts"
        private const val MAX_FILES = 40
        private const val MAX_BYTES = 20L * 1024L * 1024L
        private const val WAV_EXTENSION = ".wav"

        fun inFilesDir(filesDir: File): MimoTtsCache = MimoTtsCache(File(filesDir, DIRECTORY_NAME))
    }
}

data class MimoTtsCacheKey(val value: String) {
    val fileName: String get() = "$value.wav"

    companion object {
        fun forRequest(
            text: String,
            model: String,
            voice: MimoVoice,
            format: String,
        ): MimoTtsCacheKey {
            val source = listOf(text, model, voice.wireName, format).joinToString(separator = "\u0000")
            val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray(Charsets.UTF_8))
            return MimoTtsCacheKey(digest.joinToString(separator = "") { "%02x".format(it) })
        }
    }
}

internal class MimoTtsCacheWriteToken internal constructor(
    internal val state: CacheState,
    internal val generation: Long,
)

internal data class MimoTtsCacheEntry(
    val file: File,
    val key: MimoTtsCacheKey,
    val version: Long,
)

internal class CacheState {
    val lock = Mutex()
    var generation = 0L
    var order = 0L
    val entryVersions = mutableMapOf<String, Long>()
    val accessOrders = mutableMapOf<String, Long>()

    fun nextOrder(): Long = ++order

    fun touch(key: MimoTtsCacheKey, file: File) {
        accessOrders[key.value] = nextOrder()
        file.setLastModified(System.currentTimeMillis())
    }
}

private val cacheStates = ConcurrentHashMap<String, CacheState>()
