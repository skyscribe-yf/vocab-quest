package com.vocablearn.domain.practice

/**
 * Mode-weighted XP table (design §P3): production / deeper practice modes reward slightly
 * more than early recognition modes, so kids are nudged toward harder recall as they learn a
 * word. Purely a session XP multiplier via `Xp.forGrade` — never touches `Sm2.schedule` or the
 * forgetting curve, and Isles / themes stay cosmetic.
 */
object ModeXp {
    const val RECOGNITION_WEIGHT = 1.0
    const val PRODUCTION_WEIGHT = 1.2

    /** Early recognition: multiple choice, reverse choice, and plain word listening. */
    private val recognitionModes = setOf(
        PracticeMode.MULTIPLE_CHOICE,
        PracticeMode.REVERSE_CHOICE,
        PracticeMode.LISTENING,
    )

    /** Production / deeper recall: typed, cloze, speak, and sentence-level listening. */
    private val productionModes = setOf(
        PracticeMode.TYPED_RECALL,
        PracticeMode.CLOZE,
        PracticeMode.SPEAK,
        PracticeMode.LISTENING_CLOZE,
        PracticeMode.LISTENING_MEANING,
    )

    /** Weight for [mode]; unknown/null modes (call sites without a mode) keep the base rate. */
    fun weightFor(mode: PracticeMode?): Double = when (mode) {
        in productionModes -> PRODUCTION_WEIGHT
        in recognitionModes -> RECOGNITION_WEIGHT
        else -> RECOGNITION_WEIGHT
    }
}
