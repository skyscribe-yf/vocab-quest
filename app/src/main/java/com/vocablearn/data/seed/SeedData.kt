package com.vocablearn.data.seed

import com.vocablearn.data.repository.WordRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Seeds the shared starter library the first time the app runs, and tops it up on later
 * launches. Built-in decks are the Zhejiang PEP 2024 grade packs.
 */
@Singleton
class SeedData @Inject constructor(private val wordRepo: WordRepository) {

    /**
     * Ensures the shared starter library exists and is complete. Safe to call on every app
     * start: a first launch creates the decks/words; a later launch whose corpus grew since
     * the install's last run tops up only the shared words/decks still missing (matched by
     * stable syncId) and replaces legacy template filler examples with the bundled corpus,
     * without resetting any learner's progress.
     *
     * // ponytail: installs that already received the retired launch-pack decks keep those
     * rows (built-in deck delete is not wired); new installs only get the grade packs.
     */
    suspend fun ensureSeedLibrary() {
        wordRepo.renameLegacySeedHeadwords(ZhejiangGradeSeedWords.legacyHeadwordRenames)
        val grade7Sem1 = wordRepo.ensureSharedSeedDeck(
            "Grade 7 · Zhejiang (Sem 1)",
            "PEP 2024 Grade 7 Sem 1 unit vocabulary.",
        )
        val grade7Sem2 = wordRepo.ensureSharedSeedDeck(
            "Grade 7 · Zhejiang (Sem 2)",
            "PEP 2024 Grade 7 Sem 2 unit vocabulary.",
        )
        val grade8Sem1 = wordRepo.ensureSharedSeedDeck(
            "Grade 8 · Zhejiang (Sem 1)",
            "PEP 2024 Grade 8 Sem 1 unit vocabulary.",
        )

        val allSeeds =
            ZhejiangGradeSeedWords.grade7Sem1.map { it.copy(deckId = grade7Sem1) } +
                ZhejiangGradeSeedWords.grade7Sem2.map { it.copy(deckId = grade7Sem2) } +
                ZhejiangGradeSeedWords.grade8Sem1.map { it.copy(deckId = grade8Sem1) }
        wordRepo.addSharedSeedWords(allSeeds)
        wordRepo.refreshSeedExamples(allSeeds)
    }

    companion object {
        /** Total built-in seed words across the Zhejiang grade packs. */
        fun totalSeedWordCount(): Int =
            ZhejiangGradeSeedWords.grade7Sem1.size +
                ZhejiangGradeSeedWords.grade7Sem2.size +
                ZhejiangGradeSeedWords.grade8Sem1.size

        /**
         * Every word text across all built-in decks.
         * Used to validate that content built on top of the seed corpus
         * (e.g. [com.vocablearn.domain.reading.PassageCatalog]) only references words that
         * actually exist in the shared library.
         */
        fun allSeedWords() =
            ZhejiangGradeSeedWords.grade7Sem1 +
                ZhejiangGradeSeedWords.grade7Sem2 +
                ZhejiangGradeSeedWords.grade8Sem1

        fun allWordTexts(): Set<String> = allSeedWords().map { it.text }.toSet()

        fun seedWordsByTags(): Map<String, Set<String>> =
            allSeedWords().groupBy { it.tags }.mapValues { (_, words) -> words.map { it.text }.toSet() }
    }
}
