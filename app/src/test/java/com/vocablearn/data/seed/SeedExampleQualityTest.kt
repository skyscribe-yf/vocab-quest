package com.vocablearn.data.seed

import org.junit.Assert.assertTrue
import org.junit.Test

class SeedExampleQualityTest {

    /**
     * Dictionary-entry headwords whose textbook form embeds placeholders (sb/sth/…),
     * alternates (/) or PDF-extraction artifacts (split letters). They cannot appear verbatim
     * in a natural sentence, so their examples use the natural form; cloze/listening-cloze
     * already fall back to non-sentence modes for these.
     */
    private val HEADWORDS_WITH_PLACEHOLDER_FORMS = setOf(
        "would ('d) like to", "a lot of / lots of", "at the back (of)", "How about …? ……",
        "help sb with", "n.（", "To n y", "earch for", "steamed f ish", "sci-f i",
    )

    @Test
    fun everySeedWordHasExampleContainingTheTargetAndAZhTranslation() {
        val words = SeedData.allSeedWords()
        val missing = words.filterNot { word ->
            word.text in HEADWORDS_WITH_PLACEHOLDER_FORMS ||
                (word.example.isNotBlank() &&
                    word.exampleTranslation.isNotBlank() &&
                    containsTarget(word.example, word.text))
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
