package com.vocablearn.data.tts

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class YoudaoDictVoiceServiceTest {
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
    fun fetchesEncodedWordFromDictvoiceEndpoint() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(okio.Buffer().write(MP3_BYTES)))
        val service = YoudaoDictVoiceService(OkHttpYoudaoDictVoiceTransport(server.url("/").toString()))

        val result = service.synthesize("don't", MimoVoice.DEFAULT)

        val request = server.takeRequest()
        assertEquals("/", request.requestUrl?.encodedPath)
        assertEquals("don't", request.requestUrl?.queryParameter("audio"))
        assertEquals("2", request.requestUrl?.queryParameter("type"))
        assertArrayEquals(MP3_BYTES, (result as MimoTtsResult.Success).wavBytes)
    }

    @Test
    fun non2xxResponseIsTypedHttpFailure() = runBlocking {
        val service = YoudaoDictVoiceService(FakeTransport(null))

        val result = service.synthesize("zzzzqqqqxx", MimoVoice.DEFAULT)

        assertEquals(MimoTtsResult.Failure(MimoTtsFailure.Http), result)
    }

    @Test
    fun nonMp3BodyIsTypedMalformedAudioFailure() = runBlocking {
        val service = YoudaoDictVoiceService(FakeTransport(byteArrayOf(1, 2, 3)))

        val result = service.synthesize("apple", MimoVoice.DEFAULT)

        assertEquals(MimoTtsResult.Failure(MimoTtsFailure.MalformedAudio), result)
    }

    @Test
    fun transportExceptionIsTypedNetworkFailure() = runBlocking {
        val service = YoudaoDictVoiceService(FakeTransport(throwOnFetch = true))

        val result = service.synthesize("apple", MimoVoice.DEFAULT)

        assertEquals(MimoTtsResult.Failure(MimoTtsFailure.Network), result)
    }

    @Test
    fun cacheKeyNamespaceIsDistinctFromMimo() {
        val youdaoKey = MimoTtsCacheKey.forRequest(
            text = "apple",
            model = YoudaoDictVoiceService.CACHE_MODEL,
            voice = MimoVoice.DEFAULT,
            format = YoudaoDictVoiceService.CACHE_FORMAT,
        )
        val mimoKey = MimoTtsCacheKey.forRequest(
            text = "apple",
            model = MimoTtsRequest.MODEL_ID,
            voice = MimoVoice.DEFAULT,
            format = MimoTtsRequest.AUDIO_FORMAT,
        )

        assertTrue(youdaoKey.value != mimoKey.value)
    }

    private class FakeTransport(
        private val bytes: ByteArray? = null,
        private val throwOnFetch: Boolean = false,
    ) : YoudaoDictVoiceTransport {
        override suspend fun fetch(word: String): ByteArray? {
            if (throwOnFetch) throw RuntimeException("boom")
            return bytes
        }
    }

    private companion object {
        val MP3_BYTES = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(),
            0, 0, 0, 0, 0, 0, 0, 0,
        )
    }
}
