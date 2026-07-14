package com.vocablearn.data.backup

import com.vocablearn.data.local.ActiveTrailEntity
import com.vocablearn.data.local.ActiveTrailStepEntity
import com.vocablearn.data.local.IslandProgressEntity
import com.vocablearn.data.local.SessionCompletionReceiptEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.CrossStoreClaimPlan
import com.vocablearn.data.repository.CrossStoreSessionReward
import com.vocablearn.data.repository.QuestClaimPlan
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.QuestType
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestion
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.fail
import org.junit.Test

class BackupSnapshotValidatorTest {

    @Test
    fun rejectsUnknownIslandProgressBeforeRestore() {
        val snapshot = snapshot(
            islandProgress = listOf(IslandProgressEntity(USER_ID, "fake_island", totalStars = 3, completedTrails = 1)),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsActiveTrailLockedByValidatedKnownStars() {
        val snapshot = snapshot(
            activeTrails = listOf(activeTrail(islandId = "synonym_shore")),
            activeTrailSteps = steps(),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsOrphanTrailStepsBeforeRestore() {
        val snapshot = snapshot(activeTrailSteps = steps())

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsProgressReferencingMissingWordBeforeRestore() {
        val snapshot = snapshot(
            progress = listOf(UserWordProgressEntity(userId = USER_ID, wordId = 99L)),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsUnsupportedFutureSnapshotVersion() {
        val snapshot = snapshot(version = 5)

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsDuplicateWordTextBeforeRestore() {
        val snapshot = snapshot(
            words = listOf(
                WordEntity(id = WORD_ID, text = "orbit", definition = "A path"),
                WordEntity(id = 3L, text = "orbit", definition = "A duplicate"),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun acceptsStructurallyValidUnlockedV2Snapshot() {
        val snapshot = snapshot(
            version = 2,
            islandProgress = listOf(
                IslandProgressEntity(USER_ID, "definition_dock", totalStars = 3, completedTrails = 1),
            ),
            activeTrails = listOf(activeTrail(islandId = "synonym_shore")),
            activeTrailSteps = steps(),
        )

        BackupSnapshotValidator.validate(normalizeSnapshotForRestore(snapshot))
    }

    @Test
    fun rejectsBlankTrailKeyInVersionOneSnapshot() {
        val snapshot = snapshot(
            version = 1,
            activeTrails = listOf(activeTrail(islandId = "definition_dock")),
            activeTrailSteps = steps(),
        )

        assertInvalid { BackupSnapshotValidator.validate(normalizeSnapshotForRestore(snapshot)) }
    }

    @Test
    fun rejectsJsonValidButUnanswerableTrailQuestionBeforeRestore() {
        val invalidQuestion = PracticeQuestion(
            mode = PracticeMode.MULTIPLE_CHOICE,
            wordId = WORD_ID,
            inputKind = InputKind.CHOICE,
            instruction = " ",
            promptText = " ",
            answer = "A path",
            options = listOf("A path", "A sound"),
        )
        val snapshot = snapshot(
            version = 2,
            activeTrails = listOf(activeTrail(islandId = "definition_dock")),
            activeTrailSteps = steps().mapIndexed { index, step ->
                if (index == 0) {
                    step.copy(questionJson = Json.encodeToString(invalidQuestion))
                } else {
                    step
                }
            },
        )

        assertInvalid { BackupSnapshotValidator.validate(normalizeSnapshotForRestore(snapshot)) }
    }

    @Test
    fun rejectsSettledReceiptWithoutItsFrozenClaimPlan() {
        val snapshot = snapshot().copy(
            completionReceipts = listOf(
                SessionCompletionReceiptEntity(
                    userId = USER_ID,
                    sessionKey = "trail",
                    roomBonusXp = 0L,
                    crossStoreResultJson = Json.encodeToString(
                        CrossStoreSessionReward(
                            bonusXp = 0L,
                            dailyGoalMet = false,
                            completedQuests = emptyList(),
                            questComboMet = false,
                        ),
                    ),
                ),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsSettledReceiptWithDuplicateQuestRewards() {
        val quest = DailyQuest(
            slot = 0,
            type = QuestType.REVIEW_COUNT,
            title = "Review words",
            emoji = "⭐",
            target = 3,
            xpReward = 10L,
        )
        val snapshot = snapshot().copy(
            completionReceipts = listOf(
                SessionCompletionReceiptEntity(
                    userId = USER_ID,
                    sessionKey = "trail",
                    roomBonusXp = 0L,
                    crossStorePlanJson = Json.encodeToString(
                        CrossStoreClaimPlan(
                            questPlan = QuestClaimPlan(
                                epochDay = 20_000,
                                completed = listOf(quest),
                                comboEligible = false,
                            ),
                        ),
                    ),
                    crossStoreResultJson = Json.encodeToString(
                        CrossStoreSessionReward(
                            bonusXp = 20L,
                            dailyGoalMet = false,
                            completedQuests = listOf(quest, quest),
                            questComboMet = false,
                        ),
                    ),
                ),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    private fun snapshot(
        islandProgress: List<IslandProgressEntity> = emptyList(),
        activeTrails: List<ActiveTrailEntity> = emptyList(),
        activeTrailSteps: List<ActiveTrailStepEntity> = emptyList(),
        progress: List<UserWordProgressEntity> = emptyList(),
        version: Int = 4,
        words: List<WordEntity> = listOf(WordEntity(id = WORD_ID, text = "orbit", definition = "A path")),
    ) = BackupRepository.Snapshot(
        version = version,
        exportedAt = 1L,
        users = listOf(UserEntity(id = USER_ID, name = "Learner", avatarSeed = "seed")),
        decks = emptyList(),
        words = words,
        progress = progress,
        reviewLogs = emptyList(),
        achievements = emptyList(),
        islandProgress = islandProgress,
        activeTrails = activeTrails,
        activeTrailSteps = activeTrailSteps,
    )

    private fun activeTrail(islandId: String) = ActiveTrailEntity(
        userId = USER_ID,
        islandId = islandId,
        phase = "QUESTION",
        createdAt = 1L,
        updatedAt = 1L,
    )

    private fun steps(): List<ActiveTrailStepEntity> =
        (0 until 5).map { position ->
            ActiveTrailStepEntity(
                userId = USER_ID,
                position = position,
                wordId = WORD_ID,
                questionJson = Json.encodeToString(
                    PracticeQuestion(
                        mode = PracticeMode.MULTIPLE_CHOICE,
                        wordId = WORD_ID,
                        inputKind = InputKind.CHOICE,
                        instruction = "Choose",
                        promptText = "orbit",
                        answer = "A path",
                        options = listOf("A path", "A sound"),
                    ),
                ),
            )
        }

    private fun assertInvalid(block: () -> Unit) {
        try {
            block()
            fail("Expected malformed backup to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }

    companion object {
        private const val USER_ID = 1L
        private const val WORD_ID = 2L
    }
}
