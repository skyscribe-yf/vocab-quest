package com.vocablearn.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.QuestType
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsManagerQuestTest {

    private lateinit var storeScope: CoroutineScope
    private lateinit var storeFile: File
    private lateinit var settings: SettingsManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        storeFile = File(
            context.cacheDir,
            "settings-manager-quest-${UUID.randomUUID()}.preferences_pb",
        )
        settings = SettingsManager(
            PreferenceDataStoreFactory.create(scope = storeScope) { storeFile },
        )
    }

    @After
    fun tearDown() {
        storeScope.cancel()
        storeFile.delete()
    }

    @Test
    fun questClaimsAreAtomicPerUserAndResetOnANewDay() = runBlocking {
        val userId = System.nanoTime()
        val day = 500_000

        val claims = simultaneous(20) {
            settings.tryClaimQuest(userId, slot = 0, todayEpochDay = day)
        }

        assertEquals(1, claims.count { it })
        assertFalse(settings.tryClaimQuest(userId, slot = 0, todayEpochDay = day))
        assertTrue(settings.tryClaimQuest(userId + 1, slot = 0, todayEpochDay = day))

        val comboClaims = simultaneous(20) {
            settings.tryClaimQuestCombo(userId, todayEpochDay = day)
        }

        assertEquals(1, comboClaims.count { it })
        assertFalse(settings.tryClaimQuestCombo(userId, todayEpochDay = day))
        assertTrue(settings.tryClaimQuestCombo(userId + 1, todayEpochDay = day))
        assertTrue(settings.tryClaimQuest(userId, slot = 0, todayEpochDay = day + 1))
        assertTrue(settings.tryClaimQuestCombo(userId, todayEpochDay = day + 1))
    }

    @Test
    fun questClaimsRejectDayRollbackWithoutResettingCurrentClaims() = runBlocking {
        val slotUserId = System.nanoTime()
        val comboUserId = slotUserId + 1
        val day = 510_000

        assertTrue(settings.tryClaimQuest(slotUserId, slot = 0, todayEpochDay = day))
        assertFalse(settings.tryClaimQuest(slotUserId, slot = 0, todayEpochDay = day - 1))
        assertFalse(settings.tryClaimQuest(slotUserId, slot = 0, todayEpochDay = day))
        assertEquals(0b001, settings.questClaimMaskToday(slotUserId, todayEpochDay = day))
        assertTrue(settings.tryClaimQuest(slotUserId, slot = 0, todayEpochDay = day + 1))

        assertTrue(settings.tryClaimQuestCombo(comboUserId, todayEpochDay = day))
        assertFalse(settings.tryClaimQuestCombo(comboUserId, todayEpochDay = day - 1))
        assertFalse(settings.tryClaimQuestCombo(comboUserId, todayEpochDay = day))
        assertTrue(settings.tryClaimQuestCombo(comboUserId, todayEpochDay = day + 1))
    }

    @Test
    fun questHighWaterRejectsCrossKeyClaimRollback() = runBlocking {
        val slotFirstUserId = System.nanoTime()
        val comboFirstUserId = slotFirstUserId + 1
        val day = 520_000

        assertTrue(settings.tryClaimQuest(slotFirstUserId, slot = 0, todayEpochDay = day))
        assertFalse(settings.tryClaimQuestCombo(slotFirstUserId, todayEpochDay = day - 1))
        assertTrue(settings.tryClaimQuestCombo(slotFirstUserId, todayEpochDay = day))

        assertTrue(settings.tryClaimQuestCombo(comboFirstUserId, todayEpochDay = day))
        assertFalse(
            settings.tryClaimQuest(comboFirstUserId, slot = 0, todayEpochDay = day - 1),
        )
        assertTrue(settings.tryClaimQuest(comboFirstUserId, slot = 0, todayEpochDay = day))
    }

    @Test
    fun concurrentClaimsAcrossAllSlotsPreserveEveryBit() = runBlocking {
        val userId = System.nanoTime()
        val day = 525_000

        val claims = simultaneous(60) { index ->
            settings.tryClaimQuest(
                userId = userId,
                slot = index % 3,
                todayEpochDay = day,
            )
        }

        assertEquals(3, claims.count { it })
        assertEquals(0b111, settings.questClaimMaskToday(userId, todayEpochDay = day))
    }

    @Test
    fun questClaimMaskUsesThreeSlotsAndRejectsInvalidSlotsSafely() = runBlocking {
        val userId = System.nanoTime()
        val day = 550_000

        assertEquals(0, settings.questClaimMaskToday(userId, todayEpochDay = day))
        assertFalse(settings.tryClaimQuest(userId, slot = -1, todayEpochDay = day))
        assertFalse(settings.tryClaimQuest(userId, slot = 3, todayEpochDay = day))
        assertEquals(0, settings.questClaimMaskToday(userId, todayEpochDay = day))

        assertTrue(settings.tryClaimQuest(userId, slot = 0, todayEpochDay = day))
        assertTrue(settings.tryClaimQuest(userId, slot = 1, todayEpochDay = day))
        assertTrue(settings.tryClaimQuest(userId, slot = 2, todayEpochDay = day))
        assertEquals(0b111, settings.questClaimMaskToday(userId, todayEpochDay = day))
    }

    @Test
    fun questLineupIsStableForTheDayAndIndependentPerUser() = runBlocking {
        val userId = System.nanoTime()
        val day = 600_000
        val firstCandidate = lineup("First")
        val changedCandidate = lineup("Changed")

        val concurrent = simultaneous(20) { index ->
            settings.getOrCreateQuestLineup(
                userId = userId,
                epochDay = day,
                candidate = if (index % 2 == 0) firstCandidate else changedCandidate,
            )
        }

        assertEquals(1, concurrent.toSet().size)
        val cached = concurrent.first()
        assertEquals(
            cached,
            settings.getOrCreateQuestLineup(userId, day, lineup("Later")),
        )
        assertEquals(
            changedCandidate,
            settings.getOrCreateQuestLineup(userId + 1, day, changedCandidate),
        )
        assertEquals(
            changedCandidate,
            settings.getOrCreateQuestLineup(userId, day + 1, changedCandidate),
        )
    }

    @Test
    fun questHighWaterKeepsFutureLineupWhenAnOlderDayIsRequested() = runBlocking {
        val userId = System.nanoTime()
        val day = 610_000
        val future = lineup("Future")
        val oldCandidate = lineup("Old")
        val next = lineup("Next")

        assertEquals(future, settings.getOrCreateQuestLineup(userId, day, future))
        assertEquals(oldCandidate, settings.getOrCreateQuestLineup(userId, day - 1, oldCandidate))
        assertFalse(settings.tryClaimQuest(userId, slot = 0, todayEpochDay = day - 1))
        assertFalse(settings.tryClaimQuestCombo(userId, todayEpochDay = day - 1))
        assertEquals(future, settings.getOrCreateQuestLineup(userId, day, lineup("Changed")))

        assertEquals(next, settings.getOrCreateQuestLineup(userId, day + 1, next))
        assertTrue(settings.tryClaimQuest(userId, slot = 0, todayEpochDay = day + 1))
        assertTrue(settings.tryClaimQuestCombo(userId, todayEpochDay = day + 1))
    }

    private suspend fun <T> simultaneous(
        count: Int,
        action: suspend (Int) -> T,
    ): List<T> = coroutineScope {
        val waiting = AtomicInteger()
        val allWaiting = CompletableDeferred<Unit>()
        val start = CompletableDeferred<Unit>()
        val work = List(count) { index ->
            async(Dispatchers.Default) {
                if (waiting.incrementAndGet() == count) allWaiting.complete(Unit)
                start.await()
                action(index)
            }
        }
        allWaiting.await()
        start.complete(Unit)
        work.awaitAll()
    }

    private fun lineup(prefix: String): List<DailyQuest> = listOf(
        quest(0, QuestType.REVIEW_COUNT, "$prefix review"),
        quest(1, QuestType.CORRECT_COUNT, "$prefix correct"),
        quest(2, QuestType.NEW_WORDS, "$prefix new"),
    )

    private fun quest(
        slot: Int,
        type: QuestType,
        title: String,
    ) = DailyQuest(
        slot = slot,
        type = type,
        title = title,
        emoji = "⭐",
        target = 3,
        xpReward = 15L,
    )
}
