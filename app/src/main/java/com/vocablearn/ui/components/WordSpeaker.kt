package com.vocablearn.ui.components

import android.content.Context
import android.speech.tts.TextToSpeech
import com.vocablearn.BuildConfig
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.tts.MimoTtsCache
import com.vocablearn.data.tts.MimoTtsClient
import com.vocablearn.data.tts.MimoVoice
import com.vocablearn.data.tts.MimoVoiceProvider
import com.vocablearn.data.tts.YoudaoDictVoiceService
import java.util.Locale

/**
 * Wraps the platform [TextToSpeech] engine so children can hear a word pronounced.
 * Single words use free human-recorded Youdao audio (cached on disk); sentences use
 * MiMo cloud TTS when configured; platform TTS is the last-resort fallback.
 */
class WordSpeaker internal constructor(
    private val engineFactory: WordSpeakerEngineFactory,
    private val wordSpeaker: RemoteWordSpeaker? = null,
    private val sentenceSpeaker: RemoteWordSpeaker? = null,
) {
    constructor(context: Context) : this(
        engineFactory = AndroidWordSpeakerEngineFactory(context.applicationContext),
        wordSpeaker = MimoTtsPlayer(
            context = context.applicationContext,
            service = YoudaoDictVoiceService(),
            cache = MimoTtsCache.inFilesDir(context.applicationContext.filesDir),
            voiceProvider = MimoVoiceProvider { MimoVoice.DEFAULT },
            cacheKeyModel = YoudaoDictVoiceService.CACHE_MODEL,
            cacheKeyFormat = YoudaoDictVoiceService.CACHE_FORMAT,
        ),
        sentenceSpeaker = BuildConfig.MIMO_API_KEY.takeIf(String::isNotBlank)?.let { apiKey ->
            val appContext = context.applicationContext
            val settings = SettingsManager.from(appContext)
            MimoTtsPlayer(
                context = appContext,
                service = MimoTtsClient(apiKey),
                cache = MimoTtsCache.inFilesDir(appContext.filesDir),
                voiceProvider = MimoVoiceProvider { settings.mimoVoiceNow() },
            )
        },
    )

    private var engine: WordSpeakerEngine? = null
    private var deferredInitializationStatus: Int? = null
    private var initializationComplete = false
    private var ready = false
    private var shutdown = false
    private var pendingText: String? = null
    private var requestId = 0L

    init {
        val createdEngine = engineFactory.create(::onInit)
        synchronized(this) {
            engine = createdEngine
            deferredInitializationStatus?.let { status ->
                deferredInitializationStatus = null
                completeInitialization(createdEngine, status)
            }
        }
    }

    @Synchronized
    fun speak(text: String) {
        if (shutdown || text.isBlank()) return

        requestId += 1
        pendingText = null
        val id = requestId
        val remote = if (isSingleWord(text)) wordSpeaker else sentenceSpeaker
        if (remote != null) {
            engine?.stop()
            remote.play(text) { fallbackToPlatform(id, text) }
        } else {
            speakWithPlatform(text)
        }
    }

    private fun isSingleWord(text: String): Boolean = text.none(Char::isWhitespace)

    @Synchronized
    fun shutdown() {
        if (shutdown) return

        shutdown = true
        ready = false
        pendingText = null
        deferredInitializationStatus = null
        requestId += 1
        wordSpeaker?.shutdown()
        sentenceSpeaker?.shutdown()
        val activeEngine = engine
        engine = null
        activeEngine?.shutdown()
    }

    @Synchronized
    private fun onInit(status: Int) {
        if (shutdown) return

        val activeEngine = engine
        if (activeEngine == null) {
            deferredInitializationStatus = status
        } else {
            completeInitialization(activeEngine, status)
        }
    }

    private fun completeInitialization(activeEngine: WordSpeakerEngine, status: Int) {
        initializationComplete = true
        ready = status == TextToSpeech.SUCCESS &&
            isLanguageAvailable(activeEngine.setLanguage(Locale.US))
        if (!ready) {
            pendingText = null
            return
        }

        pendingText?.let { text ->
            pendingText = null
            speak(activeEngine, text)
        }
    }

    @Synchronized
    private fun fallbackToPlatform(id: Long, text: String) {
        if (shutdown || id != requestId) return
        speakWithPlatform(text)
    }

    private fun speakWithPlatform(text: String) {
        val activeEngine = engine ?: return
        if (ready) {
            speak(activeEngine, text)
        } else if (!initializationComplete) {
            pendingText = text
        }
    }

    private fun speak(engine: WordSpeakerEngine, text: String) {
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, text.hashCode().toString())
    }

    internal companion object {
        fun isLanguageAvailable(result: Int): Boolean = result == TextToSpeech.LANG_AVAILABLE ||
            result == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
            result == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
    }
}

internal fun interface WordSpeakerEngineFactory {
    fun create(onInit: (Int) -> Unit): WordSpeakerEngine
}

internal interface WordSpeakerEngine {
    fun setLanguage(language: Locale): Int
    fun speak(text: String, queueMode: Int, utteranceId: String)
    fun stop()
    fun shutdown()
}

internal interface RemoteWordSpeaker {
    fun play(text: String, onFallback: () -> Unit)
    fun stop()
    fun shutdown()
}

private class AndroidWordSpeakerEngineFactory(
    private val context: Context,
) : WordSpeakerEngineFactory {
    override fun create(onInit: (Int) -> Unit): WordSpeakerEngine =
        AndroidWordSpeakerEngine(TextToSpeech(context, onInit))
}

private class AndroidWordSpeakerEngine(
    private val delegate: TextToSpeech,
) : WordSpeakerEngine {
    override fun setLanguage(language: Locale): Int = delegate.setLanguage(language)

    override fun speak(text: String, queueMode: Int, utteranceId: String) {
        delegate.speak(text, queueMode, null, utteranceId)
    }

    override fun stop() {
        delegate.stop()
    }

    override fun shutdown() {
        delegate.shutdown()
    }
}
