package com.vocablearn.data.seed

import org.junit.Assert.assertTrue
import org.junit.Test

class SeedExampleQualityTest {

    /**
     * Dictionary-entry headwords whose textbook form embeds placeholders (`sb`/`sth`/`…`),
     * alternates (`/`) or optional parts in brackets. They cannot appear verbatim in a
     * natural sentence, so their examples use a concrete instance instead; cloze/listening-cloze
     * already fall back to non-sentence modes for these.
     */
    private val HEADWORDS_WITH_PLACEHOLDER_FORMS = setOf(
        "would ('d) like to", "a lot of / lots of", "at the back (of)", "How about …? ……",
        "help sb with",
        // Ellipsis patterns (… in the headword) — a natural sentence uses a real instance.
        "not … at all", "What about …? ……", "too … to", "from … to …", "set … free",
        "as … as …", "mix … with …", "fill … with …", "benefit … from …",
        "pay attention (to …)", "keep (…) away from …", "Congratulations (on …)!",
        "have (…) to do with sb / sth", "run low (on sth)", "depend on / upon",
        "make up (with sb)", "drop sb a line", "move on (to sth)", "be connected with / to",
        // sb / sth placeholders.
        "prepare sth for", "make sb's/the bed", "to sb's surprise", "succeed in doing sth",
        "take sb's breath away", "ready to do sth", "fight against sb / sth", "add sth to sth",
        "give sb a lift", "share sth with sb", "have sth in common", "lend (sb) a hand",
        "feel free (to do sth)", "play a part (in sth)", "be home to sb / sth",
        "pour sth into sth", "cut sth in / into sth", "put sth back", "along with sb / sth",
        "keep on doing sth", "stick to sth", "show sb around", "show interest in sth",
        "argue with sb",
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

    /**
     * No seed entry may reach the Learn screen or a spelling / typed-recall quiz with an
     * example that dumps raw template placeholders into the sentence — those read as
     * nonsense to a child and make cloze / listening modes unusable.
     */
    @Test
    fun noSeedExampleUsesRawPlaceholdersInline() {
        val offenders = SeedData.allSeedWords()
            .filter { RAW_PLACEHOLDER.containsMatchIn(it.example) }
            .map { "${it.text} -> ${it.example}" }

        assertTrue("examples with raw placeholders: $offenders", offenders.isEmpty())
    }

    /**
     * Guards the PDF-extraction defects that used to ship verbatim in the bundled corpus:
     *  - a headword that absorbed the opening `（` of its Chinese definition (`n.（`),
     *  - split letters / stray spacing (`To n y`, `sci-f i`, `sit -up`),
     *  - bare artifacts left behind by the extractor (`millimeter)`, punctuation-only),
     *  - definitions still carrying the orphaned `）` (`美式）秋天`).
     */
    @Test
    fun noSeedHeadwordCarriesExtractionArtifacts() {
        val badHeadwords = SeedData.allSeedWords()
            .map { it.text }
            .filter { text ->
                '（' in text ||
                    '）' in text ||
                    "  " in text ||
                    text != text.trim() ||
                    text.none { it.isLetterOrDigit() } ||
                    // unbalanced ASCII paren, e.g. the stray closer in `millimeter)`
                    text.count { it == '(' } != text.count { it == ')' } ||
                    // space parked before a hyphen, e.g. `sit -up`
                    text.contains(" -") ||
                    // split letters / a part-of-speech suffix glued on, e.g. `To n y` / `separate adj`
                    hasSplitLetterOrPosTag(text)
            }

        assertTrue(
            "headwords carrying extraction artifacts: ${badHeadwords.distinct()}",
            badHeadwords.isEmpty(),
        )

        val badDefinitions = SeedData.allSeedWords()
            .filter { it.definition.trimStart().startsWith('）') }
            .map { "${it.text} -> ${it.definition}" }

        assertTrue(
            "definitions starting with an orphaned ）: $badDefinitions",
            badDefinitions.isEmpty(),
        )
    }

    private fun containsTarget(example: String, target: String): Boolean {
        val needle = Regex.escape(target.trim())
        return Regex("(?<!\\p{L})$needle(?!\\p{L})", RegexOption.IGNORE_CASE).containsMatchIn(example)
    }

    /**
     * Catches the two shapes the PDF extractor left inside headwords:
     *  - a split letter: `n` in `To n y`, `f` in `steamed f ish`, `i` in `sci-f i`
     *    (contraction placeholders such as `('d)` and the words `a`/`I` are exempt);
     *  - a part-of-speech abbreviation glued onto a multi-word headword:
     *    `separate adj`, `transport n`, `face-to-face adj`.
     * A legitimate single-token headword (`adv`) is not flagged.
     */
    private fun hasSplitLetterOrPosTag(text: String): Boolean {
        val tokens = text.split(' ')
        val splitLetter = tokens.any { token ->
            val letters = token.filter { it.isLetter() }
            letters.length == 1 && "'" !in token && letters !in LEGIT_SINGLE_LETTERS
        }
        val gluedPosTag = tokens.size > 1 && tokens.last().lowercase() in POS_TAGS
        return splitLetter || gluedPosTag
    }

    private companion object {
        /** `sb` / `sth` placeholders and bare ellipses must not leak into a sentence. */
        val RAW_PLACEHOLDER = Regex("\\b(?:sb|sth)\\b|…")

        /** Single letters that are real English words, not split-letter artifacts. */
        val LEGIT_SINGLE_LETTERS = setOf("a", "A", "I")

        /** Part-of-speech abbreviations the extractor glued onto headwords. */
        val POS_TAGS = setOf(
            "n", "v", "adj", "adv", "pron", "conj", "prep", "interj", "modal", "num",
        )
    }
}
