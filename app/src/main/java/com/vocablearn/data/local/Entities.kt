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

/** A word in the library. Shared across users; per-user state lives in [UserWordProgressEntity]. */
@Serializable
@Entity(
    tableName = "words",
    indices = [Index("text", unique = true), Index("deckId")]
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
)

@Serializable
@Entity(tableName = "decks")
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val builtIn: Boolean = false,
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