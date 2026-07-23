package com.vocablearn.ui.components

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Thin wrappers around platform speech recognition for [com.vocablearn.domain.practice.PracticeMode.SPEAK].
 * Domain matching stays in [com.vocablearn.domain.practice.SpeechMatch].
 */
object WordListener {
    fun isRecognitionAvailable(context: Context): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun recognizeIntent(prompt: String): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        }

    fun transcripts(data: Intent?): List<String> =
        data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
}
