package com.vocablearn.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** A learner profile. Multiple users share one device, each with independent progress. */
@Serializable
@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Stable seed used to pick a deterministic avatar/emoji without storing images. */
    val avatarSeed: String,
    val createdAt: Long = System.currentTimeMillis(),
    val totalXp: Long = 0L,
    val streakDays: Int = 0,
    /** Epoch day (UTC) of the last review that counted toward the streak. */
    val lastStreakDay: Int = 0,
)

/** A word visible to all users when [ownerUserId] is null, or only to its owning learner. */
@Serializable
@Entity(
    tableName = "words",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["ownerUserId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["ownerUserId", "text"], unique = true),
        Index("ownerUserId"),
        Index("deckId"),
    ],
)
data class WordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val phonetic: String = "",
    val partOfSpeech: String = "",
    val definition: String,
    val example: String = "",
    val exampleTranslation: String = "",
    /** 1=easy .. 5=hard; seeds the initial ease factor for new words. */
    val difficulty: Int = 3,
    val tags: String = "",
    val deckId: Long = 0L,
    val source: String = "seed",
    val ownerUserId: Long? = null,
)

@Serializable
@Entity(
    tableName = "decks",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["ownerUserId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["ownerUserId", "name"], unique = true),
        Index("ownerUserId"),
    ],
)
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val builtIn: Boolean = false,
    val ownerUserId: Long? = null,
)

/** Per-user per-word spaced-repetition state. This is the forgetting-curve core. */
@Serializable
@Entity(
    tableName = "user_word_progress",
    primaryKeys = ["userId", "wordId"],
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = WordEntity::class, parentColumns = ["id"], childColumns = ["wordId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("wordId"), Index("dueAt")]
)
data class UserWordProgressEntity(
    val userId: Long,
    val wordId: Long,
    /** SM-2 ease factor, >= 1.3. */
    var easeFactor: Double = 2.5,
    var intervalDays: Int = 0,
    var repetitions: Int = 0,
    var lapses: Int = 0,
    var state: Int = STATE_NEW,
    /** Epoch millis when the word is next due. */
    var dueAt: Long = 0L,
    var lastReviewedAt: Long = 0L,
    var totalReviews: Int = 0,
    var correctReviews: Int = 0,
) {
    companion object {
        const val STATE_NEW = 0
        const val STATE_LEARNING = 1
        const val STATE_REVIEW = 2
        const val STATE_RELEARNING = 3
    }
}

@Serializable
@Entity(
    tableName = "review_log",
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("userId"), Index("reviewedAt")]
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val wordId: Long,
    val reviewedAt: Long,
    /** 0..5 SM-2 quality grade. */
    val grade: Int,
    val correct: Boolean,
)

@Serializable
@Entity(
    tableName = "achievements",
    primaryKeys = ["userId", "key"],
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("userId")]
)
data class AchievementEntity(
    val userId: Long,
    val key: String,
    val unlockedAt: Long = System.currentTimeMillis(),
)

/** Durable per-island rewards; landmark restoration remains a [com.vocablearn.domain.wordisles.WordIsles] derivation. */
@Serializable
@Entity(
    tableName = "island_progress",
    primaryKeys = ["userId", "islandId"],
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class IslandProgressEntity(
    val userId: Long,
    val islandId: String,
    val totalStars: Int = 0,
    val completedTrails: Int = 0,
)

/** Durable per-learner progress for one adventure season. */
@Serializable
@Entity(
    tableName = "adventure_progress",
    primaryKeys = ["userId", "seasonId"],
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class AdventureProgressEntity(
    val userId: Long,
    val seasonId: String,
    val currentEpisodeId: String? = null,
    val currentNodeId: String? = null,
    val episodeStartedAt: Long? = null,
    /** JSON array of completed node ids. */
    val completedNodeIdsJson: String = "[]",
    /** JSON array of skipped optional node ids. */
    val skippedNodeIdsJson: String = "[]",
    /** JSON array of story choice flags. */
    val choiceFlagsJson: String = "[]",
    /** JSON array of completed episode ids. */
    val completedEpisodeIdsJson: String = "[]",
    /** JSON array of unlocked journal entry strings. */
    val journalUnlockedJson: String = "[]",
    val updatedAt: Long = 0L,
)

/** The single resumable Word Isles trail for a learner. */
@Serializable
@Entity(
    tableName = "active_trails",
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ActiveTrailEntity(
    @PrimaryKey val userId: Long,
    val islandId: String,
    val currentPosition: Int = 0,
    val correctCount: Int = 0,
    val xpThisTrail: Long = 0L,
    val allCorrect: Boolean = true,
    /** [com.vocablearn.data.repository.TrailPhase] name: QUESTION, FEEDBACK, or SETTLING. */
    val phase: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Stable idempotency key for settlement of this exact trail session. */
    @ColumnInfo(defaultValue = "''") val sessionKey: String = "",
    /** Story encounter node id when this trail belongs to an adventure; null for free-play. */
    val adventureNodeId: String? = null,
)

/**
 * A frozen generated question. It deliberately has no word FK: missing/deleted words invalidate
 * the whole active trail instead of blocking library maintenance.
 */
@Serializable
@Entity(
    tableName = "active_trail_steps",
    primaryKeys = ["userId", "position"],
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("wordId")],
)
data class ActiveTrailStepEntity(
    val userId: Long,
    val position: Int,
    val wordId: Long,
    val questionJson: String,
    val gradeQuality: Int? = null,
    val correct: Boolean? = null,
    val xpEarned: Long = 0L,
    val answeredAt: Long? = null,
)

/** Records Room-local end-of-session rewards so keyed completion retries cannot duplicate them. */
@Serializable
@Entity(
    tableName = "session_completion_receipts",
    primaryKeys = ["userId", "sessionKey"],
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class SessionCompletionReceiptEntity(
    val userId: Long,
    val sessionKey: String,
    val roomBonusXp: Long,
    val unlockedBadgeKey: String? = null,
    /** Frozen before DataStore claims so a process-death retry knows which rewards it owns. */
    val crossStorePlanJson: String? = null,
    /** Written with Room XP in one transaction; its presence makes restore/retry a no-op. */
    val crossStoreResultJson: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** A session paired with its ordered immutable steps. */
data class ActiveTrailWithSteps(
    val session: ActiveTrailEntity,
    val steps: List<ActiveTrailStepEntity>,
)

/** A word joined with the current user's progress, for review sessions and dashboards. */
data class WordWithProgress(
    @ColumnInfo(name = "wordId") val wordId: Long,
    @ColumnInfo(name = "text") val text: String,
    @ColumnInfo(name = "phonetic") val phonetic: String,
    @ColumnInfo(name = "partOfSpeech") val partOfSpeech: String,
    @ColumnInfo(name = "definition") val definition: String,
    @ColumnInfo(name = "example") val example: String,
    @ColumnInfo(name = "exampleTranslation") val exampleTranslation: String,
    @ColumnInfo(name = "difficulty") val difficulty: Int,
    @ColumnInfo(name = "easeFactor") val easeFactor: Double,
    @ColumnInfo(name = "intervalDays") val intervalDays: Int,
    @ColumnInfo(name = "repetitions") val repetitions: Int,
    @ColumnInfo(name = "state") val state: Int,
    @ColumnInfo(name = "dueAt") val dueAt: Long,
    @ColumnInfo(name = "lapses") val lapses: Int,
)