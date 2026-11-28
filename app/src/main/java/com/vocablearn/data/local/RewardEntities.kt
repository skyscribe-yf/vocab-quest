package com.vocablearn.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "reward_star_balances",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RewardStarBalanceEntity(
    @PrimaryKey val userId: Long,
    val balance: Int = 0,
)

@Serializable
@Entity(
    tableName = "reward_star_ledger",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("userId"),
        Index(value = ["userId", "receiptKey"], unique = true),
    ],
)
data class RewardStarLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val delta: Int,
    val source: String,
    val receiptKey: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "reward_boost_inventory",
    primaryKeys = ["userId", "boostType"],
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RewardBoostInventoryEntity(
    val userId: Long,
    val boostType: String,
    val count: Int = 0,
)

@Serializable
@Entity(
    tableName = "reward_owned_flair",
    primaryKeys = ["userId", "flairKey"],
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RewardOwnedFlairEntity(
    val userId: Long,
    val flairKey: String,
    val kind: String,
    val unlockedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "reward_equipped_flair",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RewardEquippedFlairEntity(
    @PrimaryKey val userId: Long,
    val frameKey: String? = null,
    val titleKey: String? = null,
)

@Serializable
@Entity(
    tableName = "reward_chest_claims",
    primaryKeys = ["userId", "claimKey"],
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RewardChestClaimEntity(
    val userId: Long,
    val claimKey: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Per-learner equipped Word Isles / chrome theme (`AppThemeId.key`). */
@Serializable
@Entity(
    tableName = "user_theme_prefs",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class UserThemePrefsEntity(
    @PrimaryKey val userId: Long,
    val themeKey: String = "sunrise",
)
