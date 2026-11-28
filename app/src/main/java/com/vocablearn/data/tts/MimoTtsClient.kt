package com.vocablearn.data.tts

import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/** Android-free, one-shot client for MiMo's non-streaming WAV speech endpoint. */
internal class MimoTtsClient(
    private val apiKey: String,
    private val transport: MimoTtsTransport = RetrofitMimoTtsTransport(),
) : MimoTtsService {
    override suspend fun synthesize(text: String, voice: MimoVoice): MimoTtsResult {
        if (apiKey.isBlank()) return MimoTtsResult.Disabled

        val response = try {
            transport.execute(apiKey, MimoTtsRequest.forText(text, voice))
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return MimoTtsResult.Failure(MimoTtsFailure.Network)
        }

        if (!response.isSuccessful) return MimoTtsResult.Failure(MimoTtsFailure.Http)
        return MimoTtsResponseParser.parse(response.body)
    }
}

internal fun interface MimoTtsService {
    suspend fun synthesize(text: String, voice: MimoVoice): MimoTtsResult
}

internal fun interface MimoTtsTransport {
    suspend fun execute(apiKey: String, request: MimoTtsRequest): MimoTtsHttpResponse
}

internal data class MimoTtsHttpResponse(
    val code: Int,
    val body: String?,
) {
    val isSuccessful: Boolean get() = code in 200..299
}

internal sealed interface MimoTtsResult {
    data class Success(val wavBytes: ByteArray) : MimoTtsResult
    data object Disabled : MimoTtsResult
    data class Failure(val reason: MimoTtsFailure) : MimoTtsResult
}

internal enum class MimoTtsFailure {
    Network,
    Http,
    MalformedAudio,
}

@Serializable
internal data class MimoTtsRequest(
    val model: String,
    val messages: List<MimoTtsMessage>,
    val audio: MimoTtsAudio,
) {
    companion object {
        fun forText(text: String, voice: MimoVoice) = MimoTtsRequest(
            model = MODEL_ID,
            messages = listOf(
                MimoTtsMessage(
                    role = "user",
                    content = "Speak clearly, warmly, and at a child-friendly pace for an English learner.",
                ),
                MimoTtsMessage(role = "assistant", content = text),
            ),
            audio = MimoTtsAudio(format = AUDIO_FORMAT, voice = voice.wireName),
        )

        const val MODEL_ID = "mimo-v2.5-tts"
        const val AUDIO_FORMAT = "wav"
    }
}

@Serializable
internal data class MimoTtsMessage(
    val role: String,
    val content: String,
)

@Serializable
internal data class MimoTtsAudio(
    val format: String,
    val voice: String,
)

internal class RetrofitMimoTtsTransport(
    baseUrl: String = BASE_URL,
    okHttpClient: OkHttpClient = MimoTtsNetwork.okHttpClient,
) : MimoTtsTransport {
    private val api by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .build()
            .create(MimoTtsApi::class.java)
    }

    override suspend fun execute(apiKey: String, request: MimoTtsRequest): MimoTtsHttpResponse {
        val body = mimoJson.encodeToString(MimoTtsRequest.serializer(), request)
            .toRequestBody(JSON_MEDIA_TYPE)
        val response = api.synthesize(apiKey, body)
        val responseBody = response.body()?.use { it.string() }
        response.errorBody()?.close()
        return MimoTtsHttpResponse(
            code = response.code(),
            body = responseBody,
        )
    }

    private companion object {
        const val BASE_URL = "https://api.xiaomimimo.com/v1/"
    }
}

private interface MimoTtsApi {
    @POST("chat/completions")
    suspend fun synthesize(
        @Header("api-key") apiKey: String,
        @Body body: okhttp3.RequestBody,
    ): Response<ResponseBody>
}

private object MimoTtsNetwork {
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()
}

private object MimoTtsResponseParser {
    fun parse(body: String?): MimoTtsResult {
        val encodedAudio = body
            ?.let { runCatching { mimoJson.decodeFromString(MimoTtsResponseDto.serializer(), it) }.getOrNull() }
            ?.choices
            ?.firstOrNull()
            ?.message
            ?.audio
            ?.data
            ?.takeIf(String::isNotBlank)
            ?: return MimoTtsResult.Failure(MimoTtsFailure.MalformedAudio)

        val wavBytes = runCatching { Base64.getDecoder().decode(encodedAudio) }.getOrNull()
            ?.takeIf(::isWav)
            ?: return MimoTtsResult.Failure(MimoTtsFailure.MalformedAudio)
        return MimoTtsResult.Success(wavBytes)
    }

    private fun isWav(bytes: ByteArray): Boolean = bytes.size >= 12 &&
        bytes.copyOfRange(0, 4).decodeToString() == "RIFF" &&
        bytes.copyOfRange(8, 12).decodeToString() == "WAVE"
}

@Serializable
private data class MimoTtsResponseDto(
    val choices: List<MimoTtsChoiceDto> = emptyList(),
)

@Serializable
private data class MimoTtsChoiceDto(
    val message: MimoTtsMessageDto? = null,
)

@Serializable
private data class MimoTtsMessageDto(
    val audio: MimoTtsAudioDto? = null,
)

@Serializable
private data class MimoTtsAudioDto(
    val data: String? = null,
)

private val mimoJson = Json {
    ignoreUnknownKeys = true
}

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
