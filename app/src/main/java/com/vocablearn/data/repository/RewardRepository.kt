package com.vocablearn.data.repository

import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.LearnerEventEntity
import com.vocablearn.data.local.RewardBoostInventoryEntity
import com.vocablearn.data.local.RewardChestClaimEntity
import com.vocablearn.data.local.RewardDao
import com.vocablearn.data.local.RewardEquippedFlairEntity
import com.vocablearn.data.local.RewardOwnedFlairEntity
import com.vocablearn.data.local.RewardStarBalanceEntity
import com.vocablearn.data.local.RewardStarLedgerEntity
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.data.p2p.sync.StarEventPayload
import com.vocablearn.domain.quest.QuestDay
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.reward.FlairTitle
import com.vocablearn.domain.reward.RewardEconomy
import com.vocablearn.domain.reward.StarSource
import com.vocablearn.domain.sync.SyncRecordKind
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Stars, boosts, chests, and cosmetic flair. All mutations that touch more than one table
 * (balance + ledger, claim + loot) run inside [transactionRunner] so a crash mid-grant can't
 * split the receipt from its effect.
 */
@Singleton
class RewardRepository @Inject constructor(
    private val rewardDao: RewardDao,
    private val transactionRunner: TrailTransactionRunner,
    private val clock: Clock,
    private val learnerEventDao: LearnerEventDao,
    private val identityStore: DeviceIdentityStore,
) {
    private val eventJson = Json { encodeDefaults = true }

    suspend fun balance(userId: Long): Int = rewardDao.balance(userId)?.balance ?: 0

    fun observeBalance(userId: Long): Flow<Int> =
        rewardDao.observeBalance(userId).map { it?.balance ?: 0 }

    suspend fun grantStars(
        userId: Long,
        delta: Int,
        source: StarSource,
        receiptKey: String? = null,
    ): Boolean = transactionRunner.inTransaction {
        grantStarsInTransaction(userId, delta, source, receiptKey)
    }

    suspend fun trySpendStars(
        userId: Long,
        cost: Int,
        source: StarSource,
        receiptKey: String? = null,
    ): Boolean = transactionRunner.inTransaction {
        trySpendStarsInTransaction(userId, cost, source, receiptKey)
    }

    suspend fun boostCount(userId: Long, type: BoostType): Int =
        rewardDao.boostInventory(userId, type.name)?.count ?: 0

    fun observeBoostCounts(userId: Long): Flow<Map<BoostType, Int>> =
        rewardDao.observeBoostInventory(userId).map { rows ->
            val byType = rows.mapNotNull { row ->
                runCatching { BoostType.valueOf(row.boostType) }.getOrNull()?.let { it to row.count }
            }.toMap()
            BoostType.entries.associateWith { byType[it] ?: 0 }
        }

    suspend fun addBoost(userId: Long, type: BoostType, n: Int = 1) {
        transactionRunner.inTransaction { addBoostInTransaction(userId, type, n) }
    }

    suspend fun tryConsumeBoost(userId: Long, type: BoostType): Boolean = transactionRunner.inTransaction {
        val current = rewardDao.boostInventory(userId, type.name) ?: return@inTransaction false
        if (current.count <= 0) return@inTransaction false
        rewardDao.upsertBoostInventory(current.copy(count = current.count - 1))
        true
    }

    fun dailyChestClaimKey(epochDay: Int) = "daily:$epochDay"

    fun sessionChestClaimKey(sessionKey: String) = "session-chest:$sessionKey"

    /** Cheap availability check for UI — does not open/claim the chest. */
    suspend fun isDailyChestClaimed(userId: Long, epochDay: Int = currentEpochDay()): Boolean =
        rewardDao.claimExists(userId, dailyChestClaimKey(epochDay))

    suspend fun openDailyChest(
        userId: Long,
        epochDay: Int = currentEpochDay(),
    ): ChestLoot? = transactionRunner.inTransaction {
        val key = dailyChestClaimKey(epochDay)
        if (rewardDao.insertClaim(RewardChestClaimEntity(userId, key)) == -1L) return@inTransaction null
        val loot = RewardEconomy.rollDailyChest(Random.Default)
        applyLoot(userId, loot, StarSource.DAILY_CHEST, receiptKey = "loot:$key")
        loot
    }

    /**
     * Claims once per [sessionKey] (idempotent) regardless of outcome, so a chance miss can
     * never be retried by calling again with the same key. Returns `null` when the session is
     * too short, the key was already claimed, or the chance roll misses — the caller (Learn /
     * Review) only shows the chest UI when the result is non-null.
     */
    suspend fun openSessionChest(
        userId: Long,
        sessionKey: String,
        answerCount: Int,
        random: Random = Random.Default,
    ): ChestLoot? {
        if (answerCount < RewardEconomy.SESSION_CHEST_MIN_ANSWERS) return null
        return transactionRunner.inTransaction {
            val key = sessionChestClaimKey(sessionKey)
            if (rewardDao.insertClaim(RewardChestClaimEntity(userId, key)) == -1L) return@inTransaction null
            if (random.nextInt(100) >= RewardEconomy.SESSION_CHEST_CHANCE_PERCENT) return@inTransaction null
            val loot = RewardEconomy.rollSessionChest(random)
            applyLoot(userId, loot, StarSource.SESSION_CHEST, receiptKey = "loot:$key")
            loot
        }
    }

    suspend fun buyBoostPack(userId: Long, type: BoostType): Boolean = transactionRunner.inTransaction {
        val price = RewardEconomy.boostPackPrice(type)
        val balance = rewardDao.balance(userId) ?: RewardStarBalanceEntity(userId, 0)
        if (balance.balance < price) return@inTransaction false
        val boost = rewardDao.boostInventory(userId, type.name)
            ?: RewardBoostInventoryEntity(userId, type.name, 0)
        if (boost.count > Int.MAX_VALUE - 1) return@inTransaction false
        if (!trySpendStarsInTransaction(userId, price, StarSource.SHOP_BUY_BOOST)) return@inTransaction false
        if (!addBoostInTransaction(userId, type, 1)) return@inTransaction false
        true
    }

    suspend fun buyFlairFrame(userId: Long, frame: FlairFrame): Boolean = transactionRunner.inTransaction {
        buyFlairInTransaction(userId, frame.key, frame.priceStars, KIND_FRAME)
    }

    suspend fun buyFlairTitle(userId: Long, title: FlairTitle): Boolean = transactionRunner.inTransaction {
        buyFlairInTransaction(userId, title.key, title.priceStars, KIND_TITLE)
    }

    /** No-op (returns false) if [frameKey] isn't owned with kind "frame"; pass null to unequip. */
    suspend fun equipFrame(userId: Long, frameKey: String?): Boolean = transactionRunner.inTransaction {
        if (frameKey != null && rewardDao.ownedFlair(userId, frameKey)?.kind != KIND_FRAME) return@inTransaction false
        val current = rewardDao.equippedFlair(userId) ?: RewardEquippedFlairEntity(userId)
        rewardDao.upsertEquippedFlair(current.copy(frameKey = frameKey))
        true
    }

    /** No-op (returns false) if [titleKey] isn't owned with kind "title"; pass null to unequip. */
    suspend fun equipTitle(userId: Long, titleKey: String?): Boolean = transactionRunner.inTransaction {
        if (titleKey != null && rewardDao.ownedFlair(userId, titleKey)?.kind != KIND_TITLE) return@inTransaction false
        val current = rewardDao.equippedFlair(userId) ?: RewardEquippedFlairEntity(userId)
        rewardDao.upsertEquippedFlair(current.copy(titleKey = titleKey))
        true
    }

    fun observeEquipped(userId: Long): Flow<RewardEquippedFlairEntity?> = rewardDao.observeEquippedFlair(userId)

    fun observeOwnedFlairKeys(userId: Long): Flow<Set<String>> =
        rewardDao.observeOwnedFlair(userId).map { rows -> rows.map { it.flairKey }.toSet() }

    private suspend fun grantStarsInTransaction(
        userId: Long,
        delta: Int,
        source: StarSource,
        receiptKey: String?,
    ): Boolean {
        if (delta <= 0) return false
        if (receiptKey != null && rewardDao.ledgerExists(userId, receiptKey)) return false
        val current = rewardDao.balance(userId) ?: RewardStarBalanceEntity(userId, 0)
        if (current.balance > Int.MAX_VALUE - delta) return false
        rewardDao.upsertBalance(current.copy(balance = current.balance + delta))
        rewardDao.insertLedger(
            RewardStarLedgerEntity(userId = userId, delta = delta, source = source.name, receiptKey = receiptKey),
        )
        appendStarEvent(userId, delta, source, receiptKey)
        return true
    }

    private suspend fun trySpendStarsInTransaction(
        userId: Long,
        cost: Int,
        source: StarSource,
        receiptKey: String? = null,
    ): Boolean {
        if (cost <= 0) return false
        if (receiptKey != null && rewardDao.ledgerExists(userId, receiptKey)) return false
        val current = rewardDao.balance(userId) ?: RewardStarBalanceEntity(userId, 0)
        if (current.balance < cost) return false
        rewardDao.upsertBalance(current.copy(balance = current.balance - cost))
        rewardDao.insertLedger(
            RewardStarLedgerEntity(userId = userId, delta = -cost, source = source.name, receiptKey = receiptKey),
        )
        appendStarEvent(userId, -cost, source, receiptKey)
        return true
    }

    private suspend fun addBoostInTransaction(userId: Long, type: BoostType, n: Int): Boolean {
        if (n <= 0) return false
        val current = rewardDao.boostInventory(userId, type.name) ?: RewardBoostInventoryEntity(userId, type.name, 0)
        if (current.count > Int.MAX_VALUE - n) return false
        rewardDao.upsertBoostInventory(current.copy(count = current.count + n))
        return true
    }

    private suspend fun buyFlairInTransaction(userId: Long, key: String, price: Int, kind: String): Boolean {
        if (rewardDao.ownedFlair(userId, key) != null) return true
        if (!trySpendStarsInTransaction(userId, price, StarSource.SHOP_SPEND)) return false
        rewardDao.insertOwnedFlair(RewardOwnedFlairEntity(userId, key, kind))
        return true
    }

    private suspend fun applyLoot(userId: Long, loot: ChestLoot, source: StarSource, receiptKey: String) {
        if (loot.stars != 0) {
            grantStarsInTransaction(userId, loot.stars, source, receiptKey)
        }
        loot.boost?.let { addBoostInTransaction(userId, it, 1) }
        loot.frameKey?.let { rewardDao.insertOwnedFlair(RewardOwnedFlairEntity(userId, it, KIND_FRAME)) }
        loot.titleKey?.let { rewardDao.insertOwnedFlair(RewardOwnedFlairEntity(userId, it, KIND_TITLE)) }
    }

    private suspend fun appendStarEvent(
        userId: Long,
        delta: Int,
        source: StarSource,
        receiptKey: String?,
    ) {
        val now = clock.millis()
        val deviceId = runCatching { identityStore.ensureDeviceId() }.getOrDefault("local")
        val eventId = receiptKey?.let { "star:$userId:$it" } ?: UUID.randomUUID().toString()
        learnerEventDao.insert(
            LearnerEventEntity(
                eventId = eventId,
                userId = userId,
                kind = SyncRecordKind.STAR_EVENT.name,
                payloadJson = eventJson.encodeToString(
                    StarEventPayload(delta = delta, source = source.name, receiptKey = receiptKey),
                ),
                createdAt = now,
                deviceId = deviceId,
                lamport = now,
            ),
        )
    }

    /** Local calendar day, matching [com.vocablearn.domain.quest.QuestRefreshSchedule]'s epoch day. */
    private fun currentEpochDay(): Int = QuestDay.from(clock).epochDay

    private companion object {
        const val KIND_FRAME = "frame"
        const val KIND_TITLE = "title"
    }
}
