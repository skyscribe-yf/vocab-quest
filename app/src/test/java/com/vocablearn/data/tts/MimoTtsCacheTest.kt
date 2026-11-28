package com.vocablearn.data.tts

import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MimoTtsCacheTest {
    @Test
    fun cacheKeyIncludesTextModelVoiceAndFormat() {
        val defaultVoice = MimoTtsCacheKey.forRequest("apple", "model", MimoVoice.DEFAULT, "wav")
        val otherVoice = MimoTtsCacheKey.forRequest("apple", "model", MimoVoice.MIA, "wav")
        val otherText = MimoTtsCacheKey.forRequest("pear", "model", MimoVoice.DEFAULT, "wav")

        assertNotEquals(defaultVoice, otherVoice)
        assertNotEquals(defaultVoice, otherText)
    }

    @Test
    fun storedAudioIsReturnedAsACacheHit() = runBlocking {
        val root = Files.createTempDirectory("mimo-cache-hit").toFile()
        val cache = MimoTtsCache(root)
        val key = MimoTtsCacheKey.forRequest("apple", "model", MimoVoice.DEFAULT, "wav")

        try {
            val token = cache.newWriteToken()
            val stored = cache.write(token, key, AUDIO)
            val hit = cache.find(key)

            assertEquals(stored?.file, hit?.file)
            assertArrayEquals(AUDIO, hit?.file?.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun clearDuringSynthesisRejectsTheStaleAtomicWrite() = runBlocking {
        val root = Files.createTempDirectory("mimo-cache-clear-race").toFile()
        val cache = MimoTtsCache(root)
        val key = MimoTtsCacheKey.forRequest("apple", "model", MimoVoice.DEFAULT, "wav")

        try {
            val staleToken = cache.newWriteToken()
            assertEquals(0, cache.clear())

            assertNull(cache.write(staleToken, key, AUDIO))
            assertNull(cache.find(key))
            assertTrue(root.listFiles().isNullOrEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun tokenCapturedBeforeMissRejectsWriteAfterClear() = runBlocking {
        val root = Files.createTempDirectory("mimo-cache-miss-clear-race").toFile()
        val cache = MimoTtsCache(root)
        val key = MimoTtsCacheKey.forRequest("apple", "model", MimoVoice.DEFAULT, "wav")

        try {
            val requestToken = cache.newWriteToken()
            assertNull(cache.find(key))
            cache.clear()

            assertNull(cache.write(requestToken, key, AUDIO))
            assertNull(cache.find(key))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun cacheMissSynthesisRequiresValidatedNetwork() {
        assertTrue(canSynthesizeMimoCacheMiss(MimoTtsNetworkAvailability { true }))
        assertTrue(!canSynthesizeMimoCacheMiss(MimoTtsNetworkAvailability { false }))
    }

    @Test
    fun delayedPlaybackRemovalCannotDeleteAFreshRewrite() = runBlocking {
        val root = Files.createTempDirectory("mimo-cache-rewrite-race").toFile()
        val cache = MimoTtsCache(root)
        val key = MimoTtsCacheKey.forRequest("apple", "model", MimoVoice.DEFAULT, "wav")

        try {
            val staleEntry = cache.write(cache.newWriteToken(), key, AUDIO)!!
            val freshEntry = cache.write(cache.newWriteToken(), key, NEW_AUDIO)!!

            cache.remove(staleEntry)
            val hit = cache.find(key)

            assertNotEquals(staleEntry.version, freshEntry.version)
            assertArrayEquals(NEW_AUDIO, hit?.file?.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    private companion object {
        val AUDIO = byteArrayOf(1, 2, 3, 4)
        val NEW_AUDIO = byteArrayOf(5, 6, 7, 8)
    }
}
