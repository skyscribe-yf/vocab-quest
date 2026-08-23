package com.vocablearn.data.backup

import com.vocablearn.data.local.ActiveTrailEntity
import com.vocablearn.data.local.ActiveTrailStepEntity
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.IslandProgressEntity
import com.vocablearn.data.local.RewardBoostInventoryEntity
import com.vocablearn.data.local.RewardChestClaimEntity
import com.vocablearn.data.local.RewardEquippedFlairEntity
import com.vocablearn.data.local.RewardOwnedFlairEntity
import com.vocablearn.data.local.RewardStarBalanceEntity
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
import org.junit.Assert.assertEquals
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
        val snapshot = snapshot(version = 11)

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun acceptsVersionTenSnapshot() {
        BackupSnapshotValidator.validate(snapshot(version = 10))
    }

    @Test
    fun rejectsSettingsForUnknownUserAtVersionNine() {
        val snapshot = snapshot(version = 9).copy(
            settings = SettingsSnapshot(users = listOf(UserSettingsPayload(userId = 99L))),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsSettingsCurrentUserReferencingUnknownUserAtVersionNine() {
        val snapshot = snapshot(version = 9).copy(
            settings = SettingsSnapshot(currentUserId = 99L),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsDuplicateUserSettingsRowsAtVersionNine() {
        val snapshot = snapshot(version = 9).copy(
            settings = SettingsSnapshot(
                users = listOf(
                    UserSettingsPayload(userId = USER_ID, dailyGoal = 10),
                    UserSettingsPayload(userId = USER_ID, dailyGoal = 20),
                ),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsInvalidPracticeStyleAtVersionNine() {
        val snapshot = snapshot(version = 9).copy(
            settings = SettingsSnapshot(
                users = listOf(UserSettingsPayload(userId = USER_ID, practiceStyle = "NOT_A_STYLE")),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsNonPositiveDailyGoalAtVersionNine() {
        val snapshot = snapshot(version = 9).copy(
            settings = SettingsSnapshot(
                users = listOf(UserSettingsPayload(userId = USER_ID, dailyGoal = 0)),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsSettlementOwnerKeyBelongingToAnotherUserAtVersionNine() {
        val snapshot = snapshot(version = 9).copy(
            settings = SettingsSnapshot(
                users = listOf(
                    UserSettingsPayload(
                        userId = USER_ID,
                        settlementOwners = mapOf("settlement_goal_owner_99_20015" to "trail-a"),
                    ),
                ),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsMalformedQuestLineupJsonAtVersionNine() {
        val snapshot = snapshot(version = 9).copy(
            settings = SettingsSnapshot(
                users = listOf(UserSettingsPayload(userId = USER_ID, questLineupJson = "not json")),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun acceptsValidSettingsPayloadAtVersionNine() {
        val snapshot = snapshot(version = 9).copy(
            settings = SettingsSnapshot(
                reminderEnabled = true,
                reminderHour = 19,
                settingsGuideWanted = false,
                currentUserId = USER_ID,
                users = listOf(
                    UserSettingsPayload(
                        userId = USER_ID,
                        dailyGoal = 20,
                        practiceStyle = "TYPED",
                        phoneticHintEnabled = true,
                        completedPassageIds = listOf("passage-1"),
                        questHighWaterDay = 20_015,
                        settlementOwners = mapOf(
                            "settlement_goal_owner_${USER_ID}_20015" to "trail-a",
                            "settlement_quest_owner_${USER_ID}_20015_0" to "trail-a",
                        ),
                    ),
                ),
            ),
        )

        BackupSnapshotValidator.validate(snapshot)
    }

    @Test
    fun settingsPayloadNormalizesToDefaultBelowVersionNine() {
        val snapshot = snapshot(version = 8).copy(
            settings = SettingsSnapshot(
                users = listOf(UserSettingsPayload(userId = USER_ID, dailyGoal = 99)),
            ),
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertEquals(SettingsSnapshot(), normalized.settings)
        BackupSnapshotValidator.validate(normalized)
    }

    @Test
    fun rejectsStarBalanceForUnknownUserAtVersionSix() {
        val snapshot = snapshot(version = 6).copy(
            rewardStarBalances = listOf(RewardStarBalanceEntity(userId = 99L, balance = 10)),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsUnknownBoostTypeAtVersionSix() {
        val snapshot = snapshot(version = 6).copy(
            rewardBoostInventory = listOf(
                RewardBoostInventoryEntity(userId = USER_ID, boostType = "NOT_A_BOOST", count = 1),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsEquippedFrameNotOwnedByThatLearnerAtVersionSix() {
        val snapshot = snapshot(version = 6).copy(
            rewardEquippedFlair = listOf(RewardEquippedFlairEntity(userId = USER_ID, frameKey = "frame_gold")),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsEquippedFrameOwnedAsTitleAtVersionSix() {
        val snapshot = snapshot(version = 6).copy(
            rewardOwnedFlair = listOf(
                RewardOwnedFlairEntity(userId = USER_ID, flairKey = "title_word_scout", kind = "title"),
            ),
            rewardEquippedFlair = listOf(
                RewardEquippedFlairEntity(userId = USER_ID, frameKey = "title_word_scout"),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsEquippedTitleOwnedAsFrameAtVersionSix() {
        val snapshot = snapshot(version = 6).copy(
            rewardOwnedFlair = listOf(
                RewardOwnedFlairEntity(userId = USER_ID, flairKey = "frame_gold", kind = "frame"),
            ),
            rewardEquippedFlair = listOf(
                RewardEquippedFlairEntity(userId = USER_ID, titleKey = "frame_gold"),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rewardValidationIsSkippedBelowVersionSix() {
        val snapshot = snapshot(version = 5).copy(
            rewardStarBalances = listOf(RewardStarBalanceEntity(userId = 99L, balance = 10)),
        )

        BackupSnapshotValidator.validate(snapshot)
    }

    @Test
    fun acceptsValidRewardStateAtVersionSix() {
        val snapshot = snapshot(version = 6).copy(
            rewardStarBalances = listOf(RewardStarBalanceEntity(userId = USER_ID, balance = 40)),
            rewardBoostInventory = listOf(
                RewardBoostInventoryEntity(userId = USER_ID, boostType = "HINT_TOKEN", count = 3),
            ),
            rewardOwnedFlair = listOf(
                RewardOwnedFlairEntity(userId = USER_ID, flairKey = "frame_gold", kind = "frame"),
            ),
            rewardEquippedFlair = listOf(RewardEquippedFlairEntity(userId = USER_ID, frameKey = "frame_gold")),
            rewardChestClaims = listOf(RewardChestClaimEntity(userId = USER_ID, claimKey = "daily:2026-07-20")),
        )

        BackupSnapshotValidator.validate(snapshot)
    }

    @Test
    fun rejectsDuplicateWordTextForTheSameOwnerBeforeRestore() {
        val snapshot = snapshot(
            words = listOf(
                WordEntity(id = WORD_ID, text = "orbit", definition = "A path"),
                WordEntity(id = 3L, text = "orbit", definition = "A duplicate"),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun acceptsSameWordTextOwnedByDifferentLearners() {
        val otherUserId = 3L
        val snapshot = snapshot(
            users = listOf(
                UserEntity(id = USER_ID, name = "Learner", avatarSeed = "seed"),
                UserEntity(id = otherUserId, name = "Sibling", avatarSeed = "sibling"),
            ),
            decks = listOf(
                DeckEntity(id = 10L, name = "Scans", ownerUserId = USER_ID),
                DeckEntity(id = 11L, name = "Scans", ownerUserId = otherUserId),
            ),
            words = listOf(
                WordEntity(
                    id = WORD_ID,
                    text = "orbit",
                    definition = "First",
                    deckId = 10L,
                    ownerUserId = USER_ID,
                ),
                WordEntity(
                    id = 4L,
                    text = "orbit",
                    definition = "Second",
                    deckId = 11L,
                    ownerUserId = otherUserId,
                ),
            ),
        )

        BackupSnapshotValidator.validate(snapshot)
    }

    @Test
    fun rejectsOwnedWordDuplicatingVisibleSharedSpelling() {
        val snapshot = snapshot(
            decks = listOf(DeckEntity(id = 10L, name = "Scans", ownerUserId = USER_ID)),
            words = listOf(
                WordEntity(id = WORD_ID, text = "orbit", definition = "Shared"),
                WordEntity(
                    id = 4L,
                    text = "orbit",
                    definition = "Owned duplicate",
                    deckId = 10L,
                    ownerUserId = USER_ID,
                ),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun acceptsLegacyCaseDistinctSharedWordText() {
        val snapshot = snapshot(
            version = 4,
            words = listOf(
                WordEntity(id = WORD_ID, text = "Orbit", definition = "First"),
                WordEntity(id = 4L, text = "orbit", definition = "Second"),
            ),
        )

        BackupSnapshotValidator.validate(snapshot)
    }

    @Test
    fun rejectsOwnedWordWithMissingOwner() {
        val snapshot = snapshot(
            words = listOf(
                WordEntity(
                    id = WORD_ID,
                    text = "orbit",
                    definition = "A path",
                    ownerUserId = 99L,
                ),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsVersionFiveOwnedWordWithoutDefinition() {
        val snapshot = snapshot(
            decks = listOf(DeckEntity(id = 10L, name = "Scans", ownerUserId = USER_ID)),
            words = listOf(
                WordEntity(
                    id = WORD_ID,
                    text = "orbit",
                    definition = " ",
                    deckId = 10L,
                    ownerUserId = USER_ID,
                ),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsOwnedWordInAnotherLearnersDeck() {
        val siblingId = 3L
        val snapshot = snapshot(
            users = listOf(
                UserEntity(id = USER_ID, name = "Learner", avatarSeed = "seed"),
                UserEntity(id = siblingId, name = "Sibling", avatarSeed = "sibling"),
            ),
            decks = listOf(DeckEntity(id = 10L, name = "Scans", ownerUserId = siblingId)),
            words = listOf(
                WordEntity(
                    id = WORD_ID,
                    text = "orbit",
                    definition = "A path",
                    deckId = 10L,
                    ownerUserId = USER_ID,
                ),
            ),
        )

        assertInvalid { BackupSnapshotValidator.validate(snapshot) }
    }

    @Test
    fun rejectsProgressForAnotherLearnersOwnedWord() {
        val siblingId = 3L
        val snapshot = snapshot(
            users = listOf(
                UserEntity(id = USER_ID, name = "Learner", avatarSeed = "seed"),
                UserEntity(id = siblingId, name = "Sibling", avatarSeed = "sibling"),
            ),
            decks = listOf(DeckEntity(id = 10L, name = "Scans", ownerUserId = siblingId)),
            words = listOf(
                WordEntity(
                    id = WORD_ID,
                    text = "orbit",
                    definition = "A path",
                    deckId = 10L,
                    ownerUserId = siblingId,
                ),
            ),
            progress = listOf(UserWordProgressEntity(userId = USER_ID, wordId = WORD_ID)),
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
        version: Int = 5,
        users: List<UserEntity> = listOf(
            UserEntity(id = USER_ID, name = "Learner", avatarSeed = "seed"),
        ),
        decks: List<DeckEntity> = emptyList(),
        words: List<WordEntity> = listOf(WordEntity(id = WORD_ID, text = "orbit", definition = "A path")),
    ) = BackupRepository.Snapshot(
        version = version,
        exportedAt = 1L,
        users = users,
        decks = decks,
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
