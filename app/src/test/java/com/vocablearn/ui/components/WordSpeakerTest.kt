package com.vocablearn.ui.components

import android.speech.tts.TextToSpeech
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordSpeakerTest {
    @Test
    fun latestPreInitRequestPlaysOnceWhenEnglishIsReady() {
        val fixture = Fixture()
        fixture.speaker.speak("first")
        fixture.speaker.speak("latest")
        fixture.speaker.speak(" ")

        fixture.initialize(TextToSpeech.SUCCESS)

        assertEquals(listOf(SpeakCall("latest", TextToSpeech.QUEUE_FLUSH)), fixture.engine.speakCalls)
        assertEquals(listOf(Locale.US), fixture.engine.languageRequests)
    }

    @Test
    fun unsupportedOrFailedInitializationDropsPendingRequest() {
        val unsupported = Fixture(languageResult = TextToSpeech.LANG_NOT_SUPPORTED)
        unsupported.speaker.speak("word")
        unsupported.initialize(TextToSpeech.SUCCESS)

        assertTrue(unsupported.engine.speakCalls.isEmpty())

        val failed = Fixture()
        failed.speaker.speak("word")
        failed.initialize(TextToSpeech.ERROR)

        assertTrue(failed.engine.speakCalls.isEmpty())
        assertTrue(failed.engine.languageRequests.isEmpty())
    }

    @Test
    fun readyRequestSpeaksImmediatelyWithQueueFlush() {
        val fixture = Fixture()
        fixture.initialize(TextToSpeech.SUCCESS)

        fixture.speaker.speak("word")

        assertEquals(listOf(SpeakCall("word", TextToSpeech.QUEUE_FLUSH)), fixture.engine.speakCalls)
    }

    @Test
    fun shutdownClearsPendingBlocksLateCallbacksAndIsIdempotent() {
        val fixture = Fixture()
        fixture.speaker.speak("word")

        fixture.speaker.shutdown()
        fixture.speaker.shutdown()
        fixture.initialize(TextToSpeech.SUCCESS)
        fixture.speaker.speak("after shutdown")

        assertEquals(1, fixture.engine.shutdownCalls)
        assertTrue(fixture.engine.speakCalls.isEmpty())
    }

    @Test
    fun synchronousInitializationCallbackIsProcessedAfterEngineAssignment() {
        val engine = FakeEngine()
        val factory = FakeFactory(engine, initializationStatusDuringCreate = TextToSpeech.SUCCESS)
        val speaker = WordSpeaker(factory)

        speaker.speak("word")

        assertEquals(listOf(SpeakCall("word", TextToSpeech.QUEUE_FLUSH)), engine.speakCalls)
        assertEquals(listOf(Locale.US), engine.languageRequests)
    }

    @Test
    fun onlyAvailableLanguageResultsAreReady() {
        assertTrue(WordSpeaker.isLanguageAvailable(TextToSpeech.LANG_AVAILABLE))
        assertTrue(WordSpeaker.isLanguageAvailable(TextToSpeech.LANG_COUNTRY_AVAILABLE))
        assertTrue(WordSpeaker.isLanguageAvailable(TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE))
        assertFalse(WordSpeaker.isLanguageAvailable(TextToSpeech.LANG_MISSING_DATA))
        assertFalse(WordSpeaker.isLanguageAvailable(TextToSpeech.LANG_NOT_SUPPORTED))
    }

    @Test
    fun remoteSuccessDelegatesWithoutUsingPlatformTts() {
        val remote = FakeRemoteSpeaker()
        val fixture = Fixture(wordSpeaker = remote)
        fixture.initialize(TextToSpeech.SUCCESS)

        fixture.speaker.speak("word")

        assertEquals(listOf("word"), remote.playedTexts)
        assertTrue(fixture.engine.speakCalls.isEmpty())
    }

    @Test
    fun remoteFailureFallsBackToPlatformForLatestRequest() {
        val remote = FakeRemoteSpeaker()
        val fixture = Fixture(wordSpeaker = remote)
        fixture.initialize(TextToSpeech.SUCCESS)
        fixture.speaker.speak("first")
        fixture.speaker.speak("latest")

        remote.fail(0)
        remote.fail(1)

        assertEquals(listOf(SpeakCall("latest", TextToSpeech.QUEUE_FLUSH)), fixture.engine.speakCalls)
    }

    @Test
    fun staleRemoteFallbackBeforeInitializationCannotPlayAfterNewerRemoteSuccess() {
        val remote = FakeRemoteSpeaker()
        val fixture = Fixture(wordSpeaker = remote)
        fixture.speaker.speak("old")
        remote.fail(0)
        fixture.speaker.speak("new")

        fixture.initialize(TextToSpeech.SUCCESS)

        assertEquals(listOf("old", "new"), remote.playedTexts)
        assertTrue(fixture.engine.speakCalls.isEmpty())
    }

    @Test
    fun shutdownCancelsRemoteAndIgnoresLateFallback() {
        val remote = FakeRemoteSpeaker()
        val fixture = Fixture(wordSpeaker = remote)
        fixture.initialize(TextToSpeech.SUCCESS)
        fixture.speaker.speak("word")

        fixture.speaker.shutdown()
        remote.fail(0)

        assertEquals(1, remote.shutdownCalls)
        assertTrue(fixture.engine.speakCalls.isEmpty())
    }

    @Test
    fun singleWordsRouteToWordSpeakerAndSentencesToSentenceSpeaker() {
        val word = FakeRemoteSpeaker()
        val sentence = FakeRemoteSpeaker()
        val fixture = Fixture(wordSpeaker = word, sentenceSpeaker = sentence)
        fixture.initialize(TextToSpeech.SUCCESS)

        fixture.speaker.speak("apple")
        fixture.speaker.speak("I like apples.")

        assertEquals(listOf("apple"), word.playedTexts)
        assertEquals(listOf("I like apples."), sentence.playedTexts)
        assertTrue(fixture.engine.speakCalls.isEmpty())
    }

    @Test
    fun shutdownStopsBothRemoteSpeakers() {
        val word = FakeRemoteSpeaker()
        val sentence = FakeRemoteSpeaker()
        val fixture = Fixture(wordSpeaker = word, sentenceSpeaker = sentence)

        fixture.speaker.shutdown()

        assertEquals(1, word.shutdownCalls)
        assertEquals(1, sentence.shutdownCalls)
    }

    private class Fixture(
        languageResult: Int = TextToSpeech.LANG_AVAILABLE,
        wordSpeaker: RemoteWordSpeaker? = null,
        sentenceSpeaker: RemoteWordSpeaker? = null,
    ) {
        val engine = FakeEngine(languageResult)
        private val factory = FakeFactory(engine)
        val speaker = WordSpeaker(factory, wordSpeaker, sentenceSpeaker)

        fun initialize(status: Int) = factory.initialize(status)
    }

    private class FakeFactory(
        private val engine: FakeEngine,
        private val initializationStatusDuringCreate: Int? = null,
    ) : WordSpeakerEngineFactory {
        private lateinit var onInit: (Int) -> Unit

        override fun create(onInit: (Int) -> Unit): WordSpeakerEngine {
            this.onInit = onInit
            initializationStatusDuringCreate?.let(onInit)
            return engine
        }

        fun initialize(status: Int) {
            onInit(status)
        }
    }

    private class FakeEngine(
        private val languageResult: Int = TextToSpeech.LANG_AVAILABLE,
    ) : WordSpeakerEngine {
        val languageRequests = mutableListOf<Locale>()
        val speakCalls = mutableListOf<SpeakCall>()
        var shutdownCalls = 0

        override fun setLanguage(language: Locale): Int {
            languageRequests += language
            return languageResult
        }

        override fun speak(text: String, queueMode: Int, utteranceId: String) {
            speakCalls += SpeakCall(text, queueMode)
        }

        override fun stop() = Unit

        override fun shutdown() {
            shutdownCalls += 1
        }
    }

    private data class SpeakCall(
        val text: String,
        val queueMode: Int,
    )

    private class FakeRemoteSpeaker : RemoteWordSpeaker {
        val playedTexts = mutableListOf<String>()
        private val fallbacks = mutableListOf<() -> Unit>()
        var shutdownCalls = 0

        override fun play(text: String, onFallback: () -> Unit) {
            playedTexts += text
            fallbacks += onFallback
        }

        override fun stop() = Unit

        override fun shutdown() {
            shutdownCalls += 1
        }

        fun fail(index: Int) {
            fallbacks[index].invoke()
        }
    }
}
