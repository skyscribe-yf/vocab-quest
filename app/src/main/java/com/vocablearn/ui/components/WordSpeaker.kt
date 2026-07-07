package com.vocablearn.ui.components

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Wraps the platform [TextToSpeech] engine so children can hear a word pronounced.
 * No third-party dependency — uses Android's built-in TTS.
 */
class WordSpeaker(context: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context, this)
    private var ready = false

    override fun onInit(status: Int) { if (status == TextToSpeech.SUCCESS) ready = tts.setLanguage(Locale.US) != TextToSpeech.LANG_MISSING_DATA }

    fun speak(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, text.hashCode().toString())
    }

    fun shutdown() = tts.shutdown()
}