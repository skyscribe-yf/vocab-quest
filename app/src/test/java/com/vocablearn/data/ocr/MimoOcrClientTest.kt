package com.vocablearn.data.ocr

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTransport(val response: OcrHttpResponse) : OcrTransport {
    var lastRequest: OcrRequest? = null
    override suspend fun execute(apiKey: String, request: OcrRequest): OcrHttpResponse {
        lastRequest = request
        return response
    }
}

class MimoOcrClientTest {

    private fun client(response: OcrHttpResponse) = MimoOcrClient("test-key", FakeTransport(response))

    @Test
    fun `parses distinct lowercase english words only`() = runBlocking {
        val json = """{"choices":[{"message":{"content":"Apple\nyes\napple\nbanana123\nhello-world\nthe\n"}}]}"""
        val result = client(OcrHttpResponse(200, json)).extractWords(byteArrayOf(1))
        val words = (result as OcrResult.Success).words
        assertEquals(listOf("apple", "yes", "hello-world", "the"), words)
    }

    @Test
    fun `returns no words when content has none`() = runBlocking {
        val json = """{"choices":[{"message":{"content":"NO WORDS\n"}}]}"""
        val result = client(OcrHttpResponse(200, json)).extractWords(byteArrayOf(1))
        assertTrue((result as OcrResult.Success).words.isEmpty())
    }

    @Test
    fun `http error maps to failure`() = runBlocking {
        val result = client(OcrHttpResponse(500, "boom")).extractWords(byteArrayOf(1))
        assertTrue(result is OcrResult.Failure && result.reason == OcrFailure.Http)
    }

    @Test
    fun `malformed body maps to failure`() = runBlocking {
        val result = client(OcrHttpResponse(200, "not json")).extractWords(byteArrayOf(1))
        assertTrue(result is OcrResult.Failure && result.reason == OcrFailure.Malformed)
    }

    @Test
    fun `blank key returns disabled`() = runBlocking {
        val result = MimoOcrClient("", FakeTransport(OcrHttpResponse(200, "")))
            .extractWords(byteArrayOf(1))
        assertEquals(OcrResult.Disabled, result)
    }
}
