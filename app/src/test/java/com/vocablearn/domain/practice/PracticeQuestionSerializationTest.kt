package com.vocablearn.domain.practice

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class PracticeQuestionSerializationTest {

    @Test
    fun roundTripPreservesRandomizedQuestionPayloadExactly() {
        val question = PracticeQuestion(
            mode = PracticeMode.LISTENING,
            wordId = 42L,
            inputKind = InputKind.CHOICE,
            instruction = "Listen and choose the meaning",
            promptText = "",
            answer = "eager to know",
            options = listOf("eager to know", "very quiet", "full of light", "hard to lift"),
            audioWord = "curious",
            subPrompt = "/ˈkjʊr.i.əs/",
        )

        val encoded = Json.encodeToString(question)
        val restored = Json.decodeFromString<PracticeQuestion>(encoded)

        assertEquals(question, restored)
    }
}
