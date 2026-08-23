package com.vocablearn.data.seed

import org.junit.Assert.assertTrue
import org.junit.Test

class SeedExampleQualityTest {
    @Test
    fun everySeedWordHasExampleContainingTheTargetAndAZhTranslation() {
        val words = SeedData.allSeedWords()
        val missing = words.filterNot { word ->
            word.example.isNotBlank() &&
                word.exampleTranslation.isNotBlank() &&
                containsTarget(word.example, word.text)
        }
        assertTrue(
            "missing examples (${missing.size}): ${missing.take(8).map { it.text }}",
            missing.isEmpty(),
        )
    }

    private fun containsTarget(example: String, target: String): Boolean {
        val needle = Regex.escape(target.trim())
        return Regex("(?<!\\p{L})$needle(?!\\p{L})", RegexOption.IGNORE_CASE).containsMatchIn(example)
    }
}
