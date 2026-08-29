package com.vocablearn.data.tts

import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Free human-recorded single-word audio from Youdao's dictvoice endpoint.
 * No API key; returns MP3. The caller's fallback chain covers misses and offline.
 */
internal class YoudaoDictVoiceService(
    private val transport: YoudaoDictVoiceTransport = OkHttpYoudaoDictVoiceTransport(),
) : MimoTtsService {
    override suspend fun synthesize(text: String, voice: MimoVoice): MimoTtsResult {
        val bytes = try {
            transport.fetch(text)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return MimoTtsResult.Failure(MimoTtsFailure.Network)
        }
        if (bytes == null) return MimoTtsResult.Failure(MimoTtsFailure.Http)
        return bytes.takeIf(::isMp3)?.let { MimoTtsResult.Success(it) }
            ?: MimoTtsResult.Failure(MimoTtsFailure.MalformedAudio)
    }

    private fun isMp3(bytes: ByteArray): Boolean = bytes.size >= 3 &&
        (bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte() ||
            bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0) == 0xE0)

    companion object {
        /** Distinct cache-key namespace so dictionary MP3s never collide with MiMo WAVs. */
        const val CACHE_MODEL = "youdao-dictvoice"
        const val CACHE_FORMAT = "mp3"
    }
}

internal fun interface YoudaoDictVoiceTransport {
    /** Returns audio bytes for 2xx responses, null otherwise. */
    suspend fun fetch(word: String): ByteArray?
}

internal class OkHttpYoudaoDictVoiceTransport(
    private val baseUrl: String = ENDPOINT,
    private val client: OkHttpClient = YoudaoNetwork.okHttpClient,
) : YoudaoDictVoiceTransport {
    override suspend fun fetch(word: String): ByteArray? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$baseUrl?audio=${URLEncoder.encode(word, "UTF-8")}&type=$US_VOICE_TYPE")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.bytes()
        }
    }

    private companion object {
        const val ENDPOINT = "https://dict.youdao.com/dictvoice"
        const val US_VOICE_TYPE = "2"
    }
}

private object YoudaoNetwork {
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()
}
