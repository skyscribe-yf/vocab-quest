package com.vocablearn.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(user: UserEntity): Long
    @Update suspend fun update(user: UserEntity)
    @Query("SELECT * FROM users ORDER BY createdAt ASC") fun observeAll(): Flow<List<UserEntity>>
    @Query("SELECT * FROM users WHERE id = :id") suspend fun byId(id: Long): UserEntity?
    @Query("SELECT * FROM users WHERE id = :id") fun observeById(id: Long): Flow<UserEntity?>
    @Query("DELETE FROM users WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM users") suspend fun deleteAll()
    @Query("UPDATE users SET totalXp = totalXp + :xp WHERE id = :userId") suspend fun addXp(userId: Long, xp: Long)
    @Query(
        """UPDATE users SET streakDays = :streak, lastStreakDay = :day WHERE id = :userId"""
    ) suspend fun setStreak(userId: Long, streak: Int, day: Int)
}

@Dao
interface DeckDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(deck: DeckEntity): Long
    @Query("SELECT * FROM decks ORDER BY name ASC") fun observeAll(): Flow<List<DeckEntity>>
    @Query("SELECT * FROM decks ORDER BY name ASC") suspend fun allNow(): List<DeckEntity>
    @Query(
        """SELECT d.* FROM decks d
           WHERE (
             SELECT COUNT(*)
             FROM words w
             LEFT JOIN user_word_progress p
               ON p.wordId = w.id AND p.userId = :userId
             WHERE w.deckId = d.id
               AND (p.wordId IS NULL OR p.dueAt <= :now)
           ) >= :minimumWords
           ORDER BY d.name ASC, d.id ASC"""
    )
    suspend fun questEligibleNow(
        userId: Long,
        now: Long,
        minimumWords: Int,
    ): List<DeckEntity>
    @Query("SELECT * FROM decks WHERE id = :id") suspend fun byId(id: Long): DeckEntity?
    @Query("DELETE FROM decks WHERE id = :id AND builtIn = 0") suspend fun delete(id: Long)
    @Query("DELETE FROM decks") suspend fun deleteAll()
    @Query("SELECT COUNT(*) FROM words WHERE deckId = :deckId") suspend fun wordCount(deckId: Long): Int
}

@Dao
interface WordDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(word: WordEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(words: List<WordEntity>): List<Long>
    @Update suspend fun update(word: WordEntity)
    @Query("DELETE FROM words WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM words") suspend fun deleteAll()

    @Query("SELECT * FROM words WHERE id = :id") suspend fun byId(id: Long): WordEntity?
    @Query("SELECT * FROM words WHERE id = :id") fun observeById(id: Long): Flow<WordEntity?>
    @Query("SELECT * FROM words ORDER BY text ASC") fun observeAll(): Flow<List<WordEntity>>
    @Query("SELECT * FROM words WHERE deckId = :deckId ORDER BY text ASC") fun observeByDeck(deckId: Long): Flow<List<WordEntity>>

    /** Free-text search across the columns a child is most likely to explore by. */
    @Query(
        """SELECT * FROM words
           WHERE text LIKE '%' || :q || '%' OR definition LIKE '%' || :q || '%'
              OR tags LIKE '%' || :q || '%' OR example LIKE '%' || :q || '%'
           ORDER BY text ASC LIMIT :limit"""
    )
    suspend fun search(q: String, limit: Int): List<WordEntity>

    @Query("SELECT COUNT(*) FROM words") suspend fun count(): Int
    @Query("SELECT COUNT(*) FROM words WHERE deckId = :deckId") suspend fun countInDeck(deckId: Long): Int
    @Query("SELECT * FROM words WHERE text = :text LIMIT 1") suspend fun byText(text: String): WordEntity?

    /** A deterministic "word of the day" so every device picks the same one on a given day. */
    @Query("SELECT * FROM words ORDER BY ((id * 2654435761) % :prime) LIMIT 1")
    suspend fun wordOfTheDay(prime: Long): WordEntity?
}

@Dao
interface ProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: UserWordProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(progress: List<UserWordProgressEntity>)

    @Query("SELECT * FROM user_word_progress WHERE userId = :userId AND wordId = :wordId")
    suspend fun get(userId: Long, wordId: Long): UserWordProgressEntity?

    @Query("SELECT * FROM user_word_progress WHERE userId = :userId")
    fun observeAllForUser(userId: Long): Flow<List<UserWordProgressEntity>>

    /** Words due now (or never seen) for the active user, joined with word content. */
    @Query(
        """SELECT w.id AS wordId, w.text AS text, w.phonetic AS phonetic, w.partOfSpeech AS partOfSpeech,
                  w.definition AS definition, w.example AS example, w.exampleTranslation AS exampleTranslation,
                  w.difficulty AS difficulty, p.easeFactor AS easeFactor, p.intervalDays AS intervalDays,
                  p.repetitions AS repetitions, p.state AS state, p.dueAt AS dueAt, p.lapses AS lapses
           FROM words w
           LEFT JOIN user_word_progress p ON p.wordId = w.id AND p.userId = :userId
           WHERE p.dueAt <= :now OR p.wordId IS NULL
           ORDER BY (p.wordId IS NULL) DESC, p.dueAt ASC
           LIMIT :limit"""
    )
    suspend fun dueQueue(userId: Long, now: Long, limit: Int): List<WordWithProgress>

    /** Only already-seen words that are due — used for the daily review session. */
    @Query(
        """SELECT w.id AS wordId, w.text AS text, w.phonetic AS phonetic, w.partOfSpeech AS partOfSpeech,
                  w.definition AS definition, w.example AS example, w.exampleTranslation AS exampleTranslation,
                  w.difficulty AS difficulty, p.easeFactor AS easeFactor, p.intervalDays AS intervalDays,
                  p.repetitions AS repetitions, p.state AS state, p.dueAt AS dueAt, p.lapses AS lapses
           FROM words w
           INNER JOIN user_word_progress p ON p.wordId = w.id AND p.userId = :userId
           WHERE p.dueAt <= :now
           ORDER BY p.dueAt ASC LIMIT :limit"""
    )
    suspend fun reviewQueue(userId: Long, now: Long, limit: Int): List<WordWithProgress>

    /** The next N never-seen words for a "learn new" session. */
    @Query(
        """SELECT w.id AS wordId, w.text AS text, w.phonetic AS phonetic, w.partOfSpeech AS partOfSpeech,
                  w.definition AS definition, w.example AS example, w.exampleTranslation AS exampleTranslation,
                  w.difficulty AS difficulty, 2.5 AS easeFactor, 0 AS intervalDays, 0 AS repetitions,
                  0 AS state, 0 AS dueAt, 0 AS lapses
           FROM words w
           LEFT JOIN user_word_progress p ON p.wordId = w.id AND p.userId = :userId
           WHERE p.wordId IS NULL
           ORDER BY w.difficulty ASC, w.id ASC LIMIT :limit"""
    )
    suspend fun newQueue(userId: Long, limit: Int): List<WordWithProgress>

    @Query("SELECT COUNT(*) FROM user_word_progress WHERE userId = :userId AND dueAt <= :now")
    suspend fun dueCount(userId: Long, now: Long): Int

    @Query("SELECT COUNT(*) FROM user_word_progress WHERE userId = :userId AND state = :state")
    suspend fun countByState(userId: Long, state: Int): Int

    @Query("SELECT COUNT(*) FROM user_word_progress WHERE userId = :userId")
    suspend fun learnedCount(userId: Long): Int

    @Query("SELECT MIN(dueAt) FROM user_word_progress WHERE userId = :userId AND dueAt > :now")
    suspend fun nextDueAt(userId: Long, now: Long): Long?

    /** Words due per day for the next [days] days — feeds the forgetting-curve forecast chart. */
    @Query(
        """SELECT (dueAt / 86400000) AS dayBucket, COUNT(*) AS cnt
           FROM user_word_progress WHERE userId = :userId AND dueAt > :now
           GROUP BY dayBucket ORDER BY dayBucket ASC LIMIT :days"""
    )
    suspend fun dueForecast(userId: Long, now: Long, days: Int): List<DayCount>

    @Query("DELETE FROM user_word_progress WHERE userId = :userId") suspend fun resetForUser(userId: Long)
    @Query("DELETE FROM user_word_progress") suspend fun deleteAll()
}

/** Aggregate row: a day bucket (epoch days) and a count. */
data class DayCount(val dayBucket: Int, val cnt: Int)

/** Aggregate row: a deck id and its review count. */
data class DeckCount(val deckId: Long, val cnt: Int)

@Dao
interface ReviewLogDao {
    @Insert suspend fun insert(log: ReviewLogEntity): Long
    @Query("SELECT COUNT(*) FROM review_log WHERE userId = :userId AND reviewedAt >= :since") suspend fun countSince(userId: Long, since: Long): Int
    @Query("SELECT COUNT(*) FROM review_log WHERE userId = :userId AND correct = 1 AND reviewedAt >= :since") suspend fun correctSince(userId: Long, since: Long): Int
    @Query(
        """SELECT COUNT(*) FROM review_log
           WHERE userId = :userId
             AND reviewedAt >= :startInclusive
             AND reviewedAt < :endExclusive"""
    )
    suspend fun countForQuestDay(
        userId: Long,
        startInclusive: Long,
        endExclusive: Long,
    ): Int

    @Query(
        """SELECT COUNT(*) FROM review_log
           WHERE userId = :userId
             AND correct = 1
             AND reviewedAt >= :startInclusive
             AND reviewedAt < :endExclusive"""
    )
    suspend fun correctForQuestDay(
        userId: Long,
        startInclusive: Long,
        endExclusive: Long,
    ): Int

    @Query(
        """SELECT w.deckId AS deckId, COUNT(*) AS cnt
           FROM review_log r
           INNER JOIN words w ON w.id = r.wordId
           WHERE r.userId = :userId AND r.reviewedAt >= :since
           GROUP BY w.deckId"""
    )
    suspend fun perDeckCountSince(userId: Long, since: Long): List<DeckCount>

    @Query(
        """SELECT w.deckId AS deckId, COUNT(*) AS cnt
           FROM review_log r
           INNER JOIN words w ON w.id = r.wordId
           WHERE r.userId = :userId
             AND r.reviewedAt >= :startInclusive
             AND r.reviewedAt < :endExclusive
           GROUP BY w.deckId"""
    )
    suspend fun perDeckCountForQuestDay(
        userId: Long,
        startInclusive: Long,
        endExclusive: Long,
    ): List<DeckCount>

    @Query(
        """SELECT COUNT(*) FROM (
             SELECT wordId, MIN(reviewedAt) AS firstAt
             FROM review_log
             WHERE userId = :userId
             GROUP BY wordId
           )
           WHERE firstAt >= :since"""
    )
    suspend fun newWordsSince(userId: Long, since: Long): Int

    @Query(
        """SELECT COUNT(*) FROM (
             SELECT wordId, MIN(reviewedAt) AS firstAt
             FROM review_log
             WHERE userId = :userId
             GROUP BY wordId
           )
           WHERE firstAt >= :startInclusive AND firstAt < :endExclusive"""
    )
    suspend fun newWordsForQuestDay(
        userId: Long,
        startInclusive: Long,
        endExclusive: Long,
    ): Int

    @Query("SELECT * FROM review_log WHERE userId = :userId ORDER BY reviewedAt DESC LIMIT :limit") suspend fun recent(userId: Long, limit: Int): List<ReviewLogEntity>
    @Query("DELETE FROM review_log") suspend fun deleteAll()
}

@Dao
interface AchievementDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun unlock(a: AchievementEntity): Long
    @Query("SELECT * FROM achievements WHERE userId = :userId ORDER BY unlockedAt DESC") fun observeFor(userId: Long): Flow<List<AchievementEntity>>
    @Query("SELECT COUNT(*) FROM achievements WHERE userId = :userId") suspend fun count(userId: Long): Int
    @Query("SELECT EXISTS(SELECT 1 FROM achievements WHERE userId = :userId AND key = :key)") suspend fun has(userId: Long, key: String): Boolean
    @Query("DELETE FROM achievements") suspend fun deleteAll()
}