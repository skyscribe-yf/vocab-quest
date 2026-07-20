package com.vocablearn.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RewardDao {
    @Query("SELECT * FROM reward_star_balances WHERE userId = :userId")
    suspend fun balance(userId: Long): RewardStarBalanceEntity?

    @Query("SELECT * FROM reward_star_balances WHERE userId = :userId")
    fun observeBalance(userId: Long): Flow<RewardStarBalanceEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBalance(balance: RewardStarBalanceEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLedger(entry: RewardStarLedgerEntity): Long

    @Query(
        """SELECT EXISTS(
             SELECT 1 FROM reward_star_ledger
             WHERE userId = :userId AND receiptKey = :receiptKey
           )""",
    )
    suspend fun ledgerExists(userId: Long, receiptKey: String): Boolean

    @Query(
        """SELECT * FROM reward_boost_inventory
           WHERE userId = :userId AND boostType = :boostType""",
    )
    suspend fun boostInventory(userId: Long, boostType: String): RewardBoostInventoryEntity?

    @Query("SELECT * FROM reward_boost_inventory WHERE userId = :userId")
    fun observeBoostInventory(userId: Long): Flow<List<RewardBoostInventoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBoostInventory(inventory: RewardBoostInventoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertClaim(claim: RewardChestClaimEntity): Long

    @Query(
        """SELECT EXISTS(
             SELECT 1 FROM reward_chest_claims
             WHERE userId = :userId AND claimKey = :key
           )""",
    )
    suspend fun claimExists(userId: Long, key: String): Boolean

    @Query(
        """SELECT * FROM reward_owned_flair
           WHERE userId = :userId AND flairKey = :flairKey""",
    )
    suspend fun ownedFlair(userId: Long, flairKey: String): RewardOwnedFlairEntity?

    @Query("SELECT * FROM reward_owned_flair WHERE userId = :userId")
    fun observeOwnedFlair(userId: Long): Flow<List<RewardOwnedFlairEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOwnedFlair(flair: RewardOwnedFlairEntity): Long

    @Query("SELECT * FROM reward_equipped_flair WHERE userId = :userId")
    fun observeEquippedFlair(userId: Long): Flow<RewardEquippedFlairEntity?>

    @Query("SELECT * FROM reward_equipped_flair WHERE userId = :userId")
    suspend fun equippedFlair(userId: Long): RewardEquippedFlairEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEquippedFlair(flair: RewardEquippedFlairEntity)

    @Query("DELETE FROM reward_star_balances")
    suspend fun deleteAllBalances()

    @Query("DELETE FROM reward_star_ledger")
    suspend fun deleteAllLedgerEntries()

    @Query("DELETE FROM reward_boost_inventory")
    suspend fun deleteAllBoostInventory()

    @Query("DELETE FROM reward_owned_flair")
    suspend fun deleteAllOwnedFlair()

    @Query("DELETE FROM reward_equipped_flair")
    suspend fun deleteAllEquippedFlair()

    @Query("DELETE FROM reward_chest_claims")
    suspend fun deleteAllChestClaims()
}
