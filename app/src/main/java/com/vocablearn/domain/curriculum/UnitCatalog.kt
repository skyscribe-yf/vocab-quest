package com.vocablearn.domain.curriculum

enum class CurriculumPack { G7S1, G7S2, G8S1, MY_WORDS }

data class CurriculumUnit(
    val id: String,
    val pack: CurriculumPack,
    val sortIndex: Int,
    /** Exact `words.tags` value for textbook units; null for [CurriculumPack.MY_WORDS]. */
    val seedTags: String?,
)

sealed class LearnScope {
    data class Textbook(val tags: String) : LearnScope()
    data object MyWords : LearnScope()
}

object UnitCatalog {
    const val DEFAULT_ID = "g7s1_starter1"
    const val MY_WORDS_ID = "my_words"

    val all: List<CurriculumUnit> = listOf(
        u("g7s1_starter1", CurriculumPack.G7S1, 0, "grade7,starter1"),
        u("g7s1_starter2", CurriculumPack.G7S1, 1, "grade7,starter2"),
        u("g7s1_starter3", CurriculumPack.G7S1, 2, "grade7,starter3"),
        u("g7s1_u1", CurriculumPack.G7S1, 3, "grade7,unit1"),
        u("g7s1_u2", CurriculumPack.G7S1, 4, "grade7,unit2"),
        u("g7s1_u3", CurriculumPack.G7S1, 5, "grade7,unit3"),
        u("g7s1_u4", CurriculumPack.G7S1, 6, "grade7,unit4"),
        u("g7s1_u5", CurriculumPack.G7S1, 7, "grade7,unit5"),
        u("g7s1_u6", CurriculumPack.G7S1, 8, "grade7,unit6"),
        u("g7s1_u7", CurriculumPack.G7S1, 9, "grade7,unit7"),
        u("g7s2_u1", CurriculumPack.G7S2, 10, "grade7s2,unit1"),
        u("g7s2_u2", CurriculumPack.G7S2, 11, "grade7s2,unit2"),
        u("g7s2_u3", CurriculumPack.G7S2, 12, "grade7s2,unit3"),
        u("g7s2_u4", CurriculumPack.G7S2, 13, "grade7s2,unit4"),
        u("g7s2_u5", CurriculumPack.G7S2, 14, "grade7s2,unit5"),
        u("g7s2_u6", CurriculumPack.G7S2, 15, "grade7s2,unit6"),
        u("g7s2_u7", CurriculumPack.G7S2, 16, "grade7s2,unit7"),
        u("g7s2_u8", CurriculumPack.G7S2, 17, "grade7s2,unit8"),
        u("g8s1_u1", CurriculumPack.G8S1, 18, "grade8,unit1"),
        u("g8s1_u2", CurriculumPack.G8S1, 19, "grade8,unit2"),
        u("g8s1_u3", CurriculumPack.G8S1, 20, "grade8,unit3"),
        u("g8s1_u4", CurriculumPack.G8S1, 21, "grade8,unit4"),
        u("g8s1_u5", CurriculumPack.G8S1, 22, "grade8,unit5"),
        u("g8s1_u6", CurriculumPack.G8S1, 23, "grade8,unit6"),
        u("g8s1_u7", CurriculumPack.G8S1, 24, "grade8,unit7"),
        u("g8s1_u8", CurriculumPack.G8S1, 25, "grade8,unit8"),
        u(MY_WORDS_ID, CurriculumPack.MY_WORDS, 26, null),
    )

    private val byIdMap: Map<String, CurriculumUnit> = all.associateBy { it.id }

    fun byId(id: String): CurriculumUnit? = byIdMap[id]

    fun resolve(id: String?): CurriculumUnit =
        id?.takeIf { it.isNotBlank() }?.let { byIdMap[it] } ?: byIdMap.getValue(DEFAULT_ID)

    fun scopeFor(unit: CurriculumUnit): LearnScope {
        val tags = unit.seedTags
        return if (tags == null) LearnScope.MyWords else LearnScope.Textbook(tags)
    }

    private fun u(
        id: String,
        pack: CurriculumPack,
        sortIndex: Int,
        seedTags: String?,
    ) = CurriculumUnit(id, pack, sortIndex, seedTags)
}
