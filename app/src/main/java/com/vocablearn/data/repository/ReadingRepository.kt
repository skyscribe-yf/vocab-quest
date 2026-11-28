package com.vocablearn.data.repository

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.reading.Passage
import com.vocablearn.domain.reading.PassageCatalog
import com.vocablearn.domain.reading.ReadingQuestionFactory
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

data class PassageListItem(
    val passage: Passage,
    val completed: Boolean,
    val availableTargets: Int,
)

data class ReadingSession(
    val passage: Passage,
    val targets: List<WordWithProgress>,
    val questions: List<PracticeQuestion>,
)

@Singleton
class ReadingRepository @Inject constructor(
    private val wordRepo: WordRepository,
    private val settings: SettingsManager,
) {
    fun completedPassageIds(userId: Long): Flow<Set<String>> =
        settings.completedPassageIds(userId)

    suspend fun listPassages(userId: Long): List<PassageListItem> {
        val current = settings.currentUnitIdNow(userId)
        val completed = settings.completedPassageIdsNow(userId)
        return PassageCatalog.all
            .sortedByDescending { it.unitId == current }
            .map { passage ->
            val available = passage.targetWords.count { text ->
                wordRepo.findVisibleByText(userId, text) != null
            }
            PassageListItem(
                passage = passage,
                completed = passage.id in completed,
                availableTargets = available,
            )
        }
    }

    suspend fun startSession(userId: Long, passageId: String): ReadingSession? {
        val passage = PassageCatalog.byId(passageId) ?: return null
        val targets = passage.targetWords.mapNotNull { text ->
            val entity = wordRepo.findVisibleByText(userId, text) ?: return@mapNotNull null
            wordRepo.wordWithProgress(userId, entity.id)
        }
        if (targets.isEmpty()) return null
        val cards = targets.map { it.toCard() }
        val pool = wordRepo.distractorPool(userId, cards.first().id, 40)
        val questions = ReadingQuestionFactory.build(passage, cards, pool)
        if (questions.isEmpty()) return null
        return ReadingSession(passage = passage, targets = targets, questions = questions)
    }

    suspend fun markCompleted(userId: Long, passageId: String) {
        settings.markPassageCompleted(userId, passageId)
    }
}
