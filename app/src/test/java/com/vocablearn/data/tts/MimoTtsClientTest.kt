package com.vocablearn.data.tts

import java.util.Base64
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MimoTtsClientTest {
    private val server = MockWebServer()

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.shutdown()
    }

    @Test
    fun sendsDocumentedPayloadAndParsesWavAudio() = runBlocking {
        val transport = FakeTransport(successResponse())
        val result = MimoTtsClient(apiKey = "test-key", transport = transport)
            .synthesize("apple", MimoVoice.CHLOE)

        assertEquals("test-key", transport.apiKey)
        assertEquals("mimo-v2.5-tts", transport.request?.model)
        assertEquals(
            listOf("user", "assistant"),
            transport.request?.messages?.map(MimoTtsMessage::role),
        )
        assertEquals("apple", transport.request?.messages?.get(1)?.content)
        assertEquals("wav", transport.request?.audio?.format)
        assertEquals("Chloe", transport.request?.audio?.voice)
        assertArrayEquals(WAV_BYTES, (result as MimoTtsResult.Success).wavBytes)
    }

    @Test
    fun non2xxResponseIsTypedHttpFailure() = runBlocking {
        val result = MimoTtsClient("key", FakeTransport(MimoTtsHttpResponse(401, "ignored")))
            .synthesize("apple", MimoVoice.DEFAULT)

        assertEquals(MimoTtsResult.Failure(MimoTtsFailure.Http), result)
    }

    @Test
    fun missingOrMalformedAudioIsTypedFailure() = runBlocking {
        val missing = MimoTtsClient("key", FakeTransport(MimoTtsHttpResponse(200, "{\"choices\":[]}")))
            .synthesize("apple", MimoVoice.DEFAULT)
        val malformed = MimoTtsClient(
            "key",
            FakeTransport(MimoTtsHttpResponse(200, "{\"choices\":[{\"message\":{\"audio\":{\"data\":\"not-base64\"}}}]}")),
        ).synthesize("apple", MimoVoice.DEFAULT)

        assertEquals(MimoTtsResult.Failure(MimoTtsFailure.MalformedAudio), missing)
        assertEquals(MimoTtsResult.Failure(MimoTtsFailure.MalformedAudio), malformed)
    }

    @Test
    fun blankKeyDisablesCloudRequest() = runBlocking {
        val transport = FakeTransport(successResponse())
        val result = MimoTtsClient("   ", transport).synthesize("apple", MimoVoice.DEFAULT)

        assertEquals(MimoTtsResult.Disabled, result)
        assertTrue(transport.request == null)
    }

    @Test
    fun retrofitTransportSendsDocumentedRequestContract() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(successResponse().body!!))

        val result = MimoTtsClient(
            apiKey = TEST_API_KEY,
            transport = RetrofitMimoTtsTransport(server.url("/").toString()),
        ).synthesize("apricot", MimoVoice.MILO)

        val request = server.takeRequest()
        val payload = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        val messages = payload.getValue("messages").jsonArray
        val assistant = messages.single { it.jsonObject.getValue("role").jsonPrimitive.content == "assistant" }
            .jsonObject

        assertEquals("/chat/completions", request.path)
        assertTrue(request.headers.names().any { it.equals("api-key", ignoreCase = true) })
        assertEquals("mimo-v2.5-tts", payload.getValue("model").jsonPrimitive.content)
        assertEquals("apricot", assistant.getValue("content").jsonPrimitive.content)
        assertEquals("Milo", payload.getValue("audio").jsonObject.getValue("voice").jsonPrimitive.content)
        assertEquals("wav", payload.getValue("audio").jsonObject.getValue("format").jsonPrimitive.content)
        assertTrue(result is MimoTtsResult.Success)
    }

    private class FakeTransport(
        private val response: MimoTtsHttpResponse,
    ) : MimoTtsTransport {
        var apiKey: String? = null
        var request: MimoTtsRequest? = null

        override suspend fun execute(apiKey: String, request: MimoTtsRequest): MimoTtsHttpResponse {
            this.apiKey = apiKey
            this.request = request
            return response
        }
    }

    private fun successResponse(): MimoTtsHttpResponse = MimoTtsHttpResponse(
        code = 200,
        body = "{\"choices\":[{\"message\":{\"audio\":{\"data\":\"${Base64.getEncoder().encodeToString(WAV_BYTES)}\"}}}]}",
    )

    private companion object {
        const val TEST_API_KEY = "contract-test-key"
        val WAV_BYTES = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            0, 0, 0, 0,
            'W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte(),
        )
    }
}
