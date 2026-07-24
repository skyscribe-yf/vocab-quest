package com.vocablearn.domain.practice

import kotlinx.serialization.Serializable

@Serializable
data class WordCard(
    val id: Long,
    val text: String,
    val definition: String,
    val example: String = "",
    /** Offline contextual Chinese explanation, mapped from WordEntity.exampleTranslation. */
    val exampleTranslation: String = "",
    val phonetic: String = "",
    val partOfSpeech: String = "",
)

@Serializable
enum class InputKind { CHOICE, TEXT, SPEECH }

@Serializable
data class PracticeQuestion(
    val mode: PracticeMode,
    val wordId: Long,
    val inputKind: InputKind,
    val instruction: String,
    val promptText: String,
    val answer: String,
    val options: List<String> = emptyList(),
    val audioWord: String? = null,
    val subPrompt: String = "",
    val phonetic: String = "",
)
