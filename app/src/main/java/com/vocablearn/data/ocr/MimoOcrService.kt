package com.vocablearn.data.ocr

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

/**
 * One-shot English-word extraction from a photo, via an OpenAI-compatible
 * `chat/completions` vision call (MiMo `mimo-v2.5`, same endpoint/pattern as
 * `MimoTtsClient`). Android-free; returns a disabled result when no key is configured.
 */
internal class MimoOcrClient(
    private val apiKey: String,
    private val transport: OcrTransport = RetrofitOcrTransport(),
) : OcrService {
    override suspend fun extractWords(jpegBytes: ByteArray): OcrResult {
        if (apiKey.isBlank()) return OcrResult.Disabled
        val response = try {
            transport.execute(apiKey, OcrRequest.forImage(jpegBytes))
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return OcrResult.Failure(OcrFailure.Network)
        }
        if (!response.isSuccessful) return OcrResult.Failure(OcrFailure.Http)
        return OcrResponseParser.parse(response.body)
    }
}

fun interface OcrService {
    suspend fun extractWords(jpegBytes: ByteArray): OcrResult
}

sealed interface OcrResult {
    data class Success(val words: List<String>) : OcrResult
    data object Disabled : OcrResult
    data class Failure(val reason: OcrFailure) : OcrResult
}

enum class OcrFailure { Network, Http, Malformed }

private const val MODEL_ID = "mimo-v2.5"
private const val MAX_WORDS = 40
private val WORD_PATTERN = Regex("^[a-z][a-z'-]*$")

private val PROMPT = "Extract every distinct English word visible in this image. " +
    "Return one word per line, lowercase, in the order they appear. " +
    "Words only — no punctuation, no numbers, no translations, no sentences. " +
    "If there are no English words, return NO WORDS."

@Serializable
internal data class OcrRequest(
    val model: String,
    val messages: List<OcrMessage>,
    val max_completion_tokens: Int,
    val thinking: OcrThinking = OcrThinking("disabled"),
) {
    companion object {
        fun forImage(jpegBytes: ByteArray) = OcrRequest(
            model = MODEL_ID,
            messages = listOf(
                OcrMessage(
                    role = "user",
                    content = listOf(
                        OcrContentPart(
                            type = "image_url",
                            imageUrl = OcrImageUrl(
                                "data:image/jpeg;base64,${Base64.getEncoder().encodeToString(jpegBytes)}",
                            ),
                        ),
                        OcrContentPart(type = "text", text = PROMPT),
                    ),
                ),
            ),
            max_completion_tokens = 1024,
        )
    }
}

@Serializable
internal data class OcrMessage(
    val role: String,
    val content: List<OcrContentPart>,
)

@Serializable
internal data class OcrContentPart(
    val type: String,
    val imageUrl: OcrImageUrl? = null,
    val text: String? = null,
)

@Serializable
internal data class OcrImageUrl(val url: String)

@Serializable
internal data class OcrThinking(val type: String)

internal fun interface OcrTransport {
    suspend fun execute(apiKey: String, request: OcrRequest): OcrHttpResponse
}

internal data class OcrHttpResponse(
    val code: Int,
    val body: String?,
) {
    val isSuccessful: Boolean get() = code in 200..299
}

internal class RetrofitOcrTransport(
    baseUrl: String = BASE_URL,
    okHttpClient: OkHttpClient = OcrNetwork.okHttpClient,
) : OcrTransport {
    private val api by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .build()
            .create(OcrApi::class.java)
    }

    override suspend fun execute(apiKey: String, request: OcrRequest): OcrHttpResponse {
        val body = ocrJson.encodeToString(OcrRequest.serializer(), request)
            .toRequestBody(JSON_MEDIA_TYPE)
        val response = api.recognize(apiKey, body)
        val responseBody = response.body()?.use { it.string() }
        response.errorBody()?.close()
        return OcrHttpResponse(code = response.code(), body = responseBody)
    }

    private companion object {
        const val BASE_URL = "https://api.xiaomimimo.com/v1/"
    }
}

private interface OcrApi {
    @POST("chat/completions")
    suspend fun recognize(
        @Header("api-key") apiKey: String,
        @Body body: okhttp3.RequestBody,
    ): Response<ResponseBody>
}

private object OcrNetwork {
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()
}

private object OcrResponseParser {
    fun parse(body: String?): OcrResult {
        val content = body
            ?.let { runCatching { ocrJson.decodeFromString(OcrResponseDto.serializer(), it) }.getOrNull() }
            ?.choices
            ?.firstOrNull()
            ?.message
            ?.content
            ?.takeIf(String::isNotBlank)
            ?: return OcrResult.Failure(OcrFailure.Malformed)

        if (content.trim().equals("NO WORDS", ignoreCase = true)) {
            return OcrResult.Success(emptyList())
        }

        val words = content.lineSequence()
            .map { it.trim().lowercase() }
            .filter { it.matches(WORD_PATTERN) && it.length >= 2 }
            .distinct()
            .take(MAX_WORDS)
            .toList()
        return OcrResult.Success(words)
    }
}

@Serializable
private data class OcrResponseDto(
    val choices: List<OcrChoiceDto> = emptyList(),
)

@Serializable
private data class OcrChoiceDto(
    val message: OcrMessageDto? = null,
)

@Serializable
private data class OcrMessageDto(
    val content: String? = null,
)

private val ocrJson = Json {
    ignoreUnknownKeys = true
}

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
