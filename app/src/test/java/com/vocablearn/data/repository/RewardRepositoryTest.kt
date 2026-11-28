package com.vocablearn.data.repository

import com.vocablearn.data.local.RewardBoostInventoryEntity
import com.vocablearn.data.local.RewardChestClaimEntity
import com.vocablearn.data.local.RewardDao
import com.vocablearn.data.local.RewardEquippedFlairEntity
import com.vocablearn.data.local.RewardOwnedFlairEntity
import com.vocablearn.data.local.RewardStarBalanceEntity
import com.vocablearn.data.local.RewardStarLedgerEntity
import com.vocablearn.domain.quest.QuestDay
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.reward.FlairTitle
import com.vocablearn.domain.reward.RewardEconomy
import com.vocablearn.domain.reward.StarSource
import io.mockk.mockk
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RewardRepositoryTest {

    @Test
    fun grantIncrementsBalanceAndWritesLedgerEntry() = runTest {
        val harness = harness()

        val granted = harness.repository.grantStars(USER_ID, 5, StarSource.REVIEW_CORRECT)

        assertTrue(granted)
        assertEquals(5, harness.repository.balance(USER_ID))
        assertEquals(1, harness.dao.ledger.size)
        assertEquals(StarSource.REVIEW_CORRECT.name, harness.dao.ledger.single().source)
    }

    @Test
    fun duplicateReceiptKeyDoesNotDoubleGrantStars() = runTest {
        val harness = harness()

        val first = harness.repository.grantStars(USER_ID, 5, StarSource.QUEST_BONUS, receiptKey = "quest-1")
        val duplicate = harness.repository.grantStars(USER_ID, 5, StarSource.QUEST_BONUS, receiptKey = "quest-1")

        assertTrue(first)
        assertFalse(duplicate)
        assertEquals(5, harness.repository.balance(USER_ID))
        assertEquals(1, harness.dao.ledger.size)
    }

    @Test
    fun spendFailsWhenBalanceIsInsufficient() = runTest {
        val harness = harness()
        harness.repository.grantStars(USER_ID, 10, StarSource.REVIEW_CORRECT)

        val spent = harness.repository.trySpendStars(USER_ID, 20, StarSource.SHOP_SPEND)

        assertFalse(spent)
        assertEquals(10, harness.repository.balance(USER_ID))
    }

    @Test
    fun spendDebitsBalanceWhenSufficient() = runTest {
        val harness = harness()
        harness.repository.grantStars(USER_ID, 10, StarSource.REVIEW_CORRECT)

        val spent = harness.repository.trySpendStars(USER_ID, 6, StarSource.SHOP_SPEND)

        assertTrue(spent)
        assertEquals(4, harness.repository.balance(USER_ID))
    }

    @Test
    fun addAndConsumeBoostTracksCount() = runTest {
        val harness = harness()

        harness.repository.addBoost(USER_ID, BoostType.HINT_TOKEN, 2)
        assertEquals(2, harness.repository.boostCount(USER_ID, BoostType.HINT_TOKEN))

        val consumedFirst = harness.repository.tryConsumeBoost(USER_ID, BoostType.HINT_TOKEN)
        val consumedSecond = harness.repository.tryConsumeBoost(USER_ID, BoostType.HINT_TOKEN)
        val consumedThird = harness.repository.tryConsumeBoost(USER_ID, BoostType.HINT_TOKEN)

        assertTrue(consumedFirst)
        assertTrue(consumedSecond)
        assertFalse(consumedThird)
        assertEquals(0, harness.repository.boostCount(USER_ID, BoostType.HINT_TOKEN))
    }

    @Test
    fun dailyChestCanOnlyBeClaimedOncePerEpochDay() = runTest {
        val harness = harness()

        val first = harness.repository.openDailyChest(USER_ID, epochDay = 100)
        val duplicate = harness.repository.openDailyChest(USER_ID, epochDay = 100)
        val nextDay = harness.repository.openDailyChest(USER_ID, epochDay = 101)

        assertNotNull(first)
        assertNull(duplicate)
        assertNotNull(nextDay)
        assertTrue(harness.repository.balance(USER_ID) > 0)
    }

    @Test
    fun dailyChestGrantsLootFromEconomyRoll() = runTest {
        val harness = harness()

        val loot = harness.repository.openDailyChest(USER_ID, epochDay = 7)

        assertNotNull(loot)
        assertEquals(loot!!.stars, harness.repository.balance(USER_ID))
    }

    @Test
    fun dailyChestDefaultEpochDayUsesLocalCalendarDayLikeQuests() = runTest {
        val harness = harness()
        val expectedEpochDay = QuestDay.from(Instant.ofEpochMilli(NOW), ZoneId.systemDefault()).epochDay

        harness.repository.openDailyChest(USER_ID)

        assertTrue(harness.repository.isDailyChestClaimed(USER_ID, expectedEpochDay))
    }

    @Test
    fun sessionChestRequiresMinimumAnswerCount() = runTest {
        val harness = harness()

        val result = harness.repository.openSessionChest(
            USER_ID,
            sessionKey = "session-1",
            answerCount = RewardEconomy.SESSION_CHEST_MIN_ANSWERS - 1,
            random = Random(1),
        )

        assertNull(result)
        assertEquals(0, harness.dao.claims.size)
        assertEquals(0, harness.repository.balance(USER_ID))
    }

    @Test
    fun sessionChestIsIdempotentPerSessionKey() = runTest {
        val harness = harness()
        val alwaysHit = fixedRandom(0)

        val first = harness.repository.openSessionChest(
            USER_ID,
            sessionKey = "session-1",
            answerCount = RewardEconomy.SESSION_CHEST_MIN_ANSWERS,
            random = alwaysHit,
        )
        val duplicate = harness.repository.openSessionChest(
            USER_ID,
            sessionKey = "session-1",
            answerCount = RewardEconomy.SESSION_CHEST_MIN_ANSWERS,
            random = alwaysHit,
        )

        assertNotNull(first)
        assertNull(duplicate)
    }

    @Test
    fun sessionChestReturnsNullAndGrantsNothingWhenChanceFails() = runTest {
        val harness = harness()
        val alwaysMiss = fixedRandom(RewardEconomy.SESSION_CHEST_CHANCE_PERCENT)

        val loot = harness.repository.openSessionChest(
            USER_ID,
            sessionKey = "session-1",
            answerCount = RewardEconomy.SESSION_CHEST_MIN_ANSWERS,
            random = alwaysMiss,
        )

        assertNull(loot)
        assertEquals(0, harness.repository.balance(USER_ID))
    }

    @Test
    fun sessionChestMissStillRecordsClaimSoItCannotBeRerolled() = runTest {
        val harness = harness()
        val alwaysMiss = fixedRandom(RewardEconomy.SESSION_CHEST_CHANCE_PERCENT)
        val alwaysHit = fixedRandom(0)

        val missed = harness.repository.openSessionChest(
            USER_ID,
            sessionKey = "session-1",
            answerCount = RewardEconomy.SESSION_CHEST_MIN_ANSWERS,
            random = alwaysMiss,
        )
        // Retrying the same session key with a roll that would otherwise hit must still be
        // blocked by the claim already recorded on the miss.
        val retried = harness.repository.openSessionChest(
            USER_ID,
            sessionKey = "session-1",
            answerCount = RewardEconomy.SESSION_CHEST_MIN_ANSWERS,
            random = alwaysHit,
        )

        assertNull(missed)
        assertNull(retried)
        assertEquals(0, harness.repository.balance(USER_ID))
    }

    @Test
    fun sessionChestRollsEconomyLootWhenChanceSucceeds() = runTest {
        val harness = harness()
        val alwaysHit = fixedRandom(0)

        val loot = harness.repository.openSessionChest(
            USER_ID,
            sessionKey = "session-1",
            answerCount = RewardEconomy.SESSION_CHEST_MIN_ANSWERS,
            random = alwaysHit,
        )

        assertNotNull(loot)
        assertEquals(RewardEconomy.rollSessionChest(fixedRandom(0)).stars, loot!!.stars)
    }

    @Test
    fun buyFlairFrameDebitsBalanceAndGrantsOwnership() = runTest {
        val harness = harness()
        harness.repository.grantStars(USER_ID, FlairFrame.BRONZE.priceStars, StarSource.REVIEW_CORRECT)

        val bought = harness.repository.buyFlairFrame(USER_ID, FlairFrame.BRONZE)

        assertTrue(bought)
        assertEquals(0, harness.repository.balance(USER_ID))
        assertNotNull(harness.dao.ownedFlair(USER_ID, FlairFrame.BRONZE.key))
    }

    @Test
    fun buyFlairFrameFailsWithoutEnoughStars() = runTest {
        val harness = harness()

        val bought = harness.repository.buyFlairFrame(USER_ID, FlairFrame.GOLD)

        assertFalse(bought)
        assertNull(harness.dao.ownedFlair(USER_ID, FlairFrame.GOLD.key))
    }

    @Test
    fun buyingAnAlreadyOwnedFrameIsIdempotentAndDoesNotChargeAgain() = runTest {
        val harness = harness()
        harness.repository.grantStars(USER_ID, FlairFrame.BRONZE.priceStars, StarSource.REVIEW_CORRECT)
        harness.repository.buyFlairFrame(USER_ID, FlairFrame.BRONZE)

        val second = harness.repository.buyFlairFrame(USER_ID, FlairFrame.BRONZE)

        assertTrue(second)
        assertEquals(0, harness.repository.balance(USER_ID))
    }

    @Test
    fun equipFrameFailsWhenNotOwned() = runTest {
        val harness = harness()

        val equipped = harness.repository.equipFrame(USER_ID, FlairFrame.GOLD.key)

        assertFalse(equipped)
        assertNull(harness.dao.equippedFlair(USER_ID))
    }

    @Test
    fun equipFrameSucceedsAfterPurchaseAndPreservesEquippedTitle() = runTest {
        val harness = harness()
        harness.dao.upsertEquippedFlair(RewardEquippedFlairEntity(USER_ID, titleKey = "title_word_scout"))
        harness.repository.grantStars(USER_ID, FlairFrame.BRONZE.priceStars, StarSource.REVIEW_CORRECT)
        harness.repository.buyFlairFrame(USER_ID, FlairFrame.BRONZE)

        val equipped = harness.repository.equipFrame(USER_ID, FlairFrame.BRONZE.key)

        assertTrue(equipped)
        val row = harness.dao.equippedFlair(USER_ID)
        assertEquals(FlairFrame.BRONZE.key, row?.frameKey)
        assertEquals("title_word_scout", row?.titleKey)
    }

    @Test
    fun equipFrameNullUnequipsWithoutRequiringOwnership() = runTest {
        val harness = harness()

        val unequipped = harness.repository.equipFrame(USER_ID, null)

        assertTrue(unequipped)
        assertNull(harness.dao.equippedFlair(USER_ID)?.frameKey)
    }

    @Test
    fun equipFrameRejectsKeyOwnedAsTitle() = runTest {
        val harness = harness()
        harness.repository.grantStars(USER_ID, FlairTitle.WORD_SCOUT.priceStars, StarSource.REVIEW_CORRECT)
        harness.repository.buyFlairTitle(USER_ID, FlairTitle.WORD_SCOUT)

        val equipped = harness.repository.equipFrame(USER_ID, FlairTitle.WORD_SCOUT.key)

        assertFalse(equipped)
        assertNull(harness.dao.equippedFlair(USER_ID)?.frameKey)
    }

    @Test
    fun equipTitleRejectsKeyOwnedAsFrame() = runTest {
        val harness = harness()
        harness.repository.grantStars(USER_ID, FlairFrame.BRONZE.priceStars, StarSource.REVIEW_CORRECT)
        harness.repository.buyFlairFrame(USER_ID, FlairFrame.BRONZE)

        val equipped = harness.repository.equipTitle(USER_ID, FlairFrame.BRONZE.key)

        assertFalse(equipped)
        assertNull(harness.dao.equippedFlair(USER_ID)?.titleKey)
    }

    @Test
    fun grantStarsRejectsDeltaThatWouldOverflowBalance() = runTest {
        val harness = harness()
        harness.repository.grantStars(USER_ID, 1, StarSource.REVIEW_CORRECT)

        val granted = harness.repository.grantStars(USER_ID, Int.MAX_VALUE, StarSource.REVIEW_CORRECT)

        assertFalse(granted)
        assertEquals(1, harness.repository.balance(USER_ID))
        assertEquals(1, harness.dao.ledger.size)
    }

    @Test
    fun grantStarsRejectsZeroOrNegativeDelta() = runTest {
        val harness = harness()

        val zero = harness.repository.grantStars(USER_ID, 0, StarSource.REVIEW_CORRECT)
        val negative = harness.repository.grantStars(USER_ID, -5, StarSource.REVIEW_CORRECT)

        assertFalse(zero)
        assertFalse(negative)
        assertEquals(0, harness.repository.balance(USER_ID))
        assertEquals(0, harness.dao.ledger.size)
    }

    @Test
    fun trySpendStarsRejectsZeroOrNegativeCost() = runTest {
        val harness = harness()
        harness.repository.grantStars(USER_ID, 10, StarSource.REVIEW_CORRECT)

        val zero = harness.repository.trySpendStars(USER_ID, 0, StarSource.SHOP_SPEND)
        val negative = harness.repository.trySpendStars(USER_ID, -5, StarSource.SHOP_SPEND)

        assertFalse(zero)
        assertFalse(negative)
        assertEquals(10, harness.repository.balance(USER_ID))
    }

    @Test
    fun addBoostRejectsZeroOrNegativeCount() = runTest {
        val harness = harness()

        harness.repository.addBoost(USER_ID, BoostType.HINT_TOKEN, 0)
        harness.repository.addBoost(USER_ID, BoostType.HINT_TOKEN, -3)

        assertEquals(0, harness.repository.boostCount(USER_ID, BoostType.HINT_TOKEN))
    }

    @Test
    fun buyBoostPackFailsWhenInventoryAtMaxWithoutDebitingStars() = runTest {
        val harness = harness()
        val price = RewardEconomy.boostPackPrice(BoostType.HINT_TOKEN)
        harness.repository.grantStars(USER_ID, price, StarSource.REVIEW_CORRECT)
        harness.dao.upsertBoostInventory(
            RewardBoostInventoryEntity(USER_ID, BoostType.HINT_TOKEN.name, Int.MAX_VALUE),
        )

        val bought = harness.repository.buyBoostPack(USER_ID, BoostType.HINT_TOKEN)

        assertFalse(bought)
        assertEquals(price, harness.repository.balance(USER_ID))
        assertEquals(Int.MAX_VALUE, harness.repository.boostCount(USER_ID, BoostType.HINT_TOKEN))
    }

    private fun harness(): Harness {
        val dao = FakeRewardDao()
        val repository = RewardRepository(
            rewardDao = dao,
            transactionRunner = ImmediateTransactionRunner,
            clock = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC),
            learnerEventDao = mockk(relaxed = true),
            identityStore = mockk(relaxed = true),
        )
        return Harness(dao, repository)
    }

    private fun fixedRandom(value: Int): Random = object : Random() {
        override fun nextBits(bits: Int): Int = value
        override fun nextInt(until: Int): Int = value
    }

    private data class Harness(val dao: FakeRewardDao, val repository: RewardRepository)

    private object ImmediateTransactionRunner : TrailTransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
    }

    /** Narrow in-memory fake covering only the behavior RewardRepository relies on. */
    private class FakeRewardDao : RewardDao {
        val balances = mutableMapOf<Long, RewardStarBalanceEntity>()
        val ledger = mutableListOf<RewardStarLedgerEntity>()
        val boosts = mutableMapOf<Pair<Long, String>, RewardBoostInventoryEntity>()
        val claims = mutableSetOf<Pair<Long, String>>()
        val owned = mutableMapOf<Pair<Long, String>, RewardOwnedFlairEntity>()
        val equipped = mutableMapOf<Long, RewardEquippedFlairEntity>()
        private val balanceFlows = mutableMapOf<Long, MutableStateFlow<RewardStarBalanceEntity?>>()
        private val equippedFlows = mutableMapOf<Long, MutableStateFlow<RewardEquippedFlairEntity?>>()
        private val boostFlows = mutableMapOf<Long, MutableStateFlow<List<RewardBoostInventoryEntity>>>()
        private val ownedFlows = mutableMapOf<Long, MutableStateFlow<List<RewardOwnedFlairEntity>>>()

        override suspend fun balance(userId: Long): RewardStarBalanceEntity? = balances[userId]

        override fun observeBalance(userId: Long): Flow<RewardStarBalanceEntity?> =
            balanceFlows.getOrPut(userId) { MutableStateFlow(balances[userId]) }

        override suspend fun upsertBalance(balance: RewardStarBalanceEntity) {
            balances[balance.userId] = balance
            balanceFlows.getOrPut(balance.userId) { MutableStateFlow(null) }.value = balance
        }

        override suspend fun insertLedger(entry: RewardStarLedgerEntity): Long {
            ledger.add(entry)
            return ledger.size.toLong()
        }

        override suspend fun ledgerExists(userId: Long, receiptKey: String): Boolean =
            ledger.any { it.userId == userId && it.receiptKey == receiptKey }

        override suspend fun boostInventory(userId: Long, boostType: String): RewardBoostInventoryEntity? =
            boosts[userId to boostType]

        override fun observeBoostInventory(userId: Long): Flow<List<RewardBoostInventoryEntity>> =
            boostFlows.getOrPut(userId) { MutableStateFlow(boosts.values.filter { it.userId == userId }) }

        override suspend fun upsertBoostInventory(inventory: RewardBoostInventoryEntity) {
            boosts[inventory.userId to inventory.boostType] = inventory
            boostFlows.getOrPut(inventory.userId) { MutableStateFlow(emptyList()) }.value =
                boosts.values.filter { it.userId == inventory.userId }
        }

        override suspend fun insertClaim(claim: RewardChestClaimEntity): Long =
            if (claims.add(claim.userId to claim.claimKey)) 1L else -1L

        override suspend fun claimExists(userId: Long, key: String): Boolean =
            (userId to key) in claims

        override suspend fun ownedFlair(userId: Long, flairKey: String): RewardOwnedFlairEntity? =
            owned[userId to flairKey]

        override fun observeOwnedFlair(userId: Long): Flow<List<RewardOwnedFlairEntity>> =
            ownedFlows.getOrPut(userId) { MutableStateFlow(owned.values.filter { it.userId == userId }) }

        override suspend fun insertOwnedFlair(flair: RewardOwnedFlairEntity): Long {
            val key = flair.userId to flair.flairKey
            if (owned.containsKey(key)) return -1L
            owned[key] = flair
            ownedFlows.getOrPut(flair.userId) { MutableStateFlow(emptyList()) }.value =
                owned.values.filter { it.userId == flair.userId }
            return 1L
        }

        override fun observeEquippedFlair(userId: Long): Flow<RewardEquippedFlairEntity?> =
            equippedFlows.getOrPut(userId) { MutableStateFlow(equipped[userId]) }

        override suspend fun equippedFlair(userId: Long): RewardEquippedFlairEntity? = equipped[userId]

        override suspend fun upsertEquippedFlair(flair: RewardEquippedFlairEntity) {
            equipped[flair.userId] = flair
            equippedFlows.getOrPut(flair.userId) { MutableStateFlow(null) }.value = flair
        }

        override suspend fun deleteAllBalances() {
            balances.clear()
        }

        override suspend fun deleteAllLedgerEntries() {
            ledger.clear()
        }

        override suspend fun deleteAllBoostInventory() {
            boosts.clear()
        }

        override suspend fun deleteAllOwnedFlair() {
            owned.clear()
        }

        override suspend fun deleteAllEquippedFlair() {
            equipped.clear()
        }

        override suspend fun deleteAllChestClaims() {
            claims.clear()
        }
    }

    private companion object {
        const val USER_ID = 7L
        const val NOW = 1_700_000_000_000L
    }
}
