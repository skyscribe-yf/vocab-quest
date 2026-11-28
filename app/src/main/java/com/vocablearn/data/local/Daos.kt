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
    @Query("SELECT * FROM users ORDER BY createdAt ASC") suspend fun allNow(): List<UserEntity>
    @Query("SELECT * FROM users WHERE id = :id") suspend fun byId(id: Long): UserEntity?
    @Query("SELECT * FROM users WHERE id = :id") fun observeById(id: Long): Flow<UserEntity?>
    @Query("DELETE FROM users WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM users") suspend fun deleteAll()
    @Query("UPDATE users SET totalXp = totalXp + :xp WHERE id = :userId") suspend fun addXp(userId: Long, xp: Long)
    @Query("UPDATE users SET totalXp = 0, streakDays = 0, lastStreakDay = 0 WHERE id = :userId") suspend fun resetStats(userId: Long)
    @Query(
        """UPDATE users SET streakDays = :streak, lastStreakDay = :day WHERE id = :userId"""
    ) suspend fun setStreak(userId: Long, streak: Int, day: Int)
}

@Dao
interface DeckDao {
    @Insert suspend fun insert(deck: DeckEntity): Long
    @Update suspend fun update(deck: DeckEntity)
    @Query("SELECT * FROM decks ORDER BY name ASC") fun observeAll(): Flow<List<DeckEntity>>
    @Query("SELECT * FROM decks ORDER BY name ASC") suspend fun allNow(): List<DeckEntity>
    @Query(
        """SELECT * FROM decks
           WHERE ownerUserId IS NULL OR ownerUserId = :userId
           ORDER BY name ASC, id ASC"""
    )
    fun observeVisible(userId: Long): Flow<List<DeckEntity>>
    @Query(
        """SELECT * FROM decks
           WHERE ownerUserId IS NULL OR ownerUserId = :userId
           ORDER BY name ASC, id ASC"""
    )
    suspend fun visibleNow(userId: Long): List<DeckEntity>
    @Query(
        """SELECT * FROM decks
           WHERE ownerUserId = :userId
           ORDER BY name ASC, id ASC"""
    )
    suspend fun ownedNow(userId: Long): List<DeckEntity>
    @Query(
        """SELECT d.* FROM decks d
           WHERE (d.ownerUserId IS NULL OR d.ownerUserId = :userId)
             AND (
             SELECT COUNT(*)
             FROM words w
             LEFT JOIN user_word_progress p
               ON p.wordId = w.id AND p.userId = :userId
             WHERE w.deckId = d.id
               AND (w.ownerUserId IS NULL OR w.ownerUserId = :userId)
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
    /** Looks up a deck by its stable sync identity — used to make shared seed decks idempotent. */
    @Query("SELECT * FROM decks WHERE syncId = :syncId LIMIT 1") suspend fun bySyncId(syncId: String): DeckEntity?
    @Query(
        """SELECT * FROM decks
           WHERE id = :id AND (ownerUserId IS NULL OR ownerUserId = :userId)"""
    )
    suspend fun visibleById(userId: Long, id: Long): DeckEntity?
    @Query("SELECT * FROM decks WHERE id = :id AND ownerUserId = :userId")
    suspend fun ownedById(userId: Long, id: Long): DeckEntity?
    @Query("SELECT * FROM decks WHERE ownerUserId = :userId AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun ownedByName(userId: Long, name: String): DeckEntity?
    @Query("DELETE FROM decks WHERE id = :id AND builtIn = 0") suspend fun delete(id: Long)
    @Query("DELETE FROM decks WHERE id = :id AND ownerUserId = :userId")
    suspend fun deleteOwned(userId: Long, id: Long): Int
    @Query("DELETE FROM decks") suspend fun deleteAll()
    @Query("SELECT COUNT(*) FROM words WHERE deckId = :deckId") suspend fun wordCount(deckId: Long): Int
    @Query(
        """SELECT COUNT(*) FROM words
           WHERE deckId = :deckId AND (ownerUserId IS NULL OR ownerUserId = :userId)"""
    )
    suspend fun visibleWordCount(userId: Long, deckId: Long): Int
}

@Dao
interface WordDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(word: WordEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(words: List<WordEntity>): List<Long>
    @Update suspend fun update(word: WordEntity)
    @Query("DELETE FROM words WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM words WHERE id = :id AND ownerUserId = :userId")
    suspend fun deleteOwned(userId: Long, id: Long): Int
    @Query("DELETE FROM words") suspend fun deleteAll()

    @Query("SELECT * FROM words WHERE id = :id") suspend fun byId(id: Long): WordEntity?
    @Query("SELECT * FROM words WHERE syncId = :syncId LIMIT 1")
    suspend fun bySyncId(syncId: String): WordEntity?
    @Query("SELECT * FROM words WHERE id = :id") fun observeById(id: Long): Flow<WordEntity?>
    @Query("SELECT * FROM words ORDER BY text ASC") fun observeAll(): Flow<List<WordEntity>>
    @Query("SELECT * FROM words WHERE deckId = :deckId ORDER BY text ASC") fun observeByDeck(deckId: Long): Flow<List<WordEntity>>
    @Query(
        """SELECT * FROM words
           WHERE ownerUserId IS NULL OR ownerUserId = :userId
           ORDER BY text ASC, id ASC"""
    )
    fun observeVisible(userId: Long): Flow<List<WordEntity>>
    @Query(
        """SELECT * FROM words
           WHERE deckId = :deckId
             AND (ownerUserId IS NULL OR ownerUserId = :userId)
             AND (
               :q = ''
               OR text LIKE '%' || :q || '%' OR definition LIKE '%' || :q || '%'
               OR tags LIKE '%' || :q || '%' OR example LIKE '%' || :q || '%'
             )
           ORDER BY text ASC, id ASC"""
    )
    suspend fun visibleByDeck(userId: Long, deckId: Long, q: String): List<WordEntity>
    @Query(
        """SELECT * FROM words
           WHERE id = :id AND (ownerUserId IS NULL OR ownerUserId = :userId)"""
    )
    fun observeVisibleById(userId: Long, id: Long): Flow<WordEntity?>
    @Query(
        """SELECT * FROM words
           WHERE id = :id AND (ownerUserId IS NULL OR ownerUserId = :userId)"""
    )
    suspend fun visibleById(userId: Long, id: Long): WordEntity?
    @Query("SELECT * FROM words WHERE id = :id AND ownerUserId = :userId")
    suspend fun ownedById(userId: Long, id: Long): WordEntity?

    /** Free-text search across the columns a child is most likely to explore by. */
    @Query(
        """SELECT * FROM words
           WHERE text LIKE '%' || :q || '%' OR definition LIKE '%' || :q || '%'
              OR tags LIKE '%' || :q || '%' OR example LIKE '%' || :q || '%'
           ORDER BY text ASC LIMIT :limit"""
    )
    suspend fun search(q: String, limit: Int): List<WordEntity>
    @Query(
        """SELECT * FROM words
           WHERE (ownerUserId IS NULL OR ownerUserId = :userId)
             AND (
               text LIKE '%' || :q || '%' OR definition LIKE '%' || :q || '%'
               OR tags LIKE '%' || :q || '%' OR example LIKE '%' || :q || '%'
             )
           ORDER BY text ASC, id ASC LIMIT :limit"""
    )
    suspend fun searchVisible(userId: Long, q: String, limit: Int): List<WordEntity>

    /**
     * Candidate distractor words for one target: same textbook unit first, then anything else
     * visible to the learner, ordered by how close their difficulty is to [difficulty].
     *
     * The old pool was `searchVisible(userId, "", 40)` — an alphabetical slice of the whole
     * library — so every multiple-choice question offered the same unrelated options
     * (`a few`, `able`, `absent`, …) and a learner could answer by elimination instead of by
     * knowing the word. Nearest-difficulty same-unit words make the options plausible.
     */
    @Query(
        """SELECT * FROM words
           WHERE (ownerUserId IS NULL OR ownerUserId = :userId)
             AND id != :excludeId
             AND (:tags = '' OR tags = :tags)
           ORDER BY ABS(difficulty - :difficulty) ASC, id ASC
           LIMIT :limit"""
    )
    suspend fun distractorCandidatesInUnit(
        userId: Long,
        excludeId: Long,
        tags: String,
        difficulty: Int,
        limit: Int,
    ): List<WordEntity>

    @Query(
        """SELECT * FROM words
           WHERE (ownerUserId IS NULL OR ownerUserId = :userId)
             AND id != :excludeId
           ORDER BY ABS(difficulty - :difficulty) ASC, id ASC
           LIMIT :limit"""
    )
    suspend fun distractorCandidates(
        userId: Long,
        excludeId: Long,
        difficulty: Int,
        limit: Int,
    ): List<WordEntity>

    /** All words visible to the learner whose `tags` exactly match a textbook unit (new or learned). */
    @Query(
        """SELECT * FROM words w
           WHERE (w.ownerUserId IS NULL OR w.ownerUserId = :userId)
             AND w.tags = :tags
           ORDER BY w.difficulty ASC, w.id ASC"""
    )
    suspend fun visibleByTags(userId: Long, tags: String): List<WordEntity>

    @Query("SELECT COUNT(*) FROM words") suspend fun count(): Int
    @Query("SELECT COUNT(*) FROM words WHERE ownerUserId IS NULL") suspend fun countShared(): Int
    @Query("SELECT COUNT(*) FROM words WHERE deckId = :deckId") suspend fun countInDeck(deckId: Long): Int
    @Query(
        """SELECT COUNT(*) FROM user_word_progress p
           INNER JOIN words w ON w.id = p.wordId
           WHERE p.userId = :userId
             AND w.deckId = :deckId
             AND (w.ownerUserId IS NULL OR w.ownerUserId = :userId)"""
    )
    suspend fun deckLearnedCount(userId: Long, deckId: Long): Int
    @Query("SELECT * FROM words WHERE text = :text LIMIT 1") suspend fun byText(text: String): WordEntity?
    @Query(
        """SELECT * FROM words
           WHERE LOWER(text) = LOWER(:text)
             AND (ownerUserId IS NULL OR ownerUserId = :userId)
           LIMIT 1"""
    )
    suspend fun visibleByText(userId: Long, text: String): WordEntity?

    @Query(
        """SELECT w.id AS wordId, w.text AS text, w.phonetic AS phonetic, w.partOfSpeech AS partOfSpeech,
                  w.definition AS definition, w.example AS example, w.exampleTranslation AS exampleTranslation,
                  w.difficulty AS difficulty, COALESCE(p.easeFactor, 2.5) AS easeFactor,
                  COALESCE(p.intervalDays, 0) AS intervalDays, COALESCE(p.repetitions, 0) AS repetitions,
                  COALESCE(p.state, 0) AS state, COALESCE(p.dueAt, 0) AS dueAt, COALESCE(p.lapses, 0) AS lapses
           FROM words w
           LEFT JOIN user_word_progress p ON p.wordId = w.id AND p.userId = :userId
           WHERE w.id = :wordId
             AND (w.ownerUserId IS NULL OR w.ownerUserId = :userId)"""
    )
    suspend fun wordWithProgress(userId: Long, wordId: Long): WordWithProgress?

    @Query(
        """SELECT COUNT(*) FROM words
           WHERE ownerUserId IS NULL OR ownerUserId = :userId"""
    )
    suspend fun countVisible(userId: Long): Int
    @Query(
        """SELECT * FROM words
           WHERE (ownerUserId IS NULL OR ownerUserId = :userId)
             AND text = :text COLLATE NOCASE
           ORDER BY ownerUserId IS NULL DESC, id ASC
           LIMIT 1"""
    )
    suspend fun byVisibleText(userId: Long, text: String): WordEntity?

    /** A deterministic "word of the day" so every device picks the same one on a given day. */
    @Query("SELECT * FROM words ORDER BY ((id * 2654435761) % :prime) LIMIT 1")
    suspend fun wordOfTheDay(prime: Long): WordEntity?

    @Query(
        """SELECT * FROM words
           WHERE ownerUserId IS NULL OR ownerUserId = :userId
           ORDER BY id ASC
           LIMIT 1 OFFSET :offset""",
    )
    suspend fun visibleWordAtOffset(userId: Long, offset: Int): WordEntity?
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
           WHERE (w.ownerUserId IS NULL OR w.ownerUserId = :userId)
             AND (p.dueAt <= :now OR p.wordId IS NULL)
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
           WHERE (w.ownerUserId IS NULL OR w.ownerUserId = :userId)
             AND p.dueAt <= :now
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
           WHERE (w.ownerUserId IS NULL OR w.ownerUserId = :userId)
             AND p.wordId IS NULL
           ORDER BY w.difficulty ASC, w.id ASC LIMIT :limit"""
    )
    suspend fun newQueue(userId: Long, limit: Int): List<WordWithProgress>

    /** Unseen shared words whose `tags` exactly match a textbook unit. */
    @Query(
        """SELECT w.id AS wordId, w.text AS text, w.phonetic AS phonetic, w.partOfSpeech AS partOfSpeech,
                  w.definition AS definition, w.example AS example, w.exampleTranslation AS exampleTranslation,
                  w.difficulty AS difficulty, 2.5 AS easeFactor, 0 AS intervalDays, 0 AS repetitions,
                  0 AS state, 0 AS dueAt, 0 AS lapses
           FROM words w
           LEFT JOIN user_word_progress p ON p.wordId = w.id AND p.userId = :userId
           WHERE w.ownerUserId IS NULL
             AND w.tags = :tags
             AND p.wordId IS NULL
           ORDER BY w.difficulty ASC, w.id ASC LIMIT :limit"""
    )
    suspend fun newQueueByTags(userId: Long, tags: String, limit: Int): List<WordWithProgress>

    /** Unseen custom words owned by this learner. */
    @Query(
        """SELECT w.id AS wordId, w.text AS text, w.phonetic AS phonetic, w.partOfSpeech AS partOfSpeech,
                  w.definition AS definition, w.example AS example, w.exampleTranslation AS exampleTranslation,
                  w.difficulty AS difficulty, 2.5 AS easeFactor, 0 AS intervalDays, 0 AS repetitions,
                  0 AS state, 0 AS dueAt, 0 AS lapses
           FROM words w
           LEFT JOIN user_word_progress p ON p.wordId = w.id AND p.userId = :userId
           WHERE w.ownerUserId = :userId
             AND p.wordId IS NULL
           ORDER BY w.difficulty ASC, w.id ASC LIMIT :limit"""
    )
    suspend fun newQueueOwned(userId: Long, limit: Int): List<WordWithProgress>

    @Query(
        """SELECT COUNT(*) FROM words w
           LEFT JOIN user_word_progress p ON p.wordId = w.id AND p.userId = :userId
           WHERE w.ownerUserId IS NULL
             AND w.tags = :tags
             AND p.wordId IS NULL"""
    )
    suspend fun newCountByTags(userId: Long, tags: String): Int

    @Query(
        """SELECT COUNT(*) FROM words w
           LEFT JOIN user_word_progress p ON p.wordId = w.id AND p.userId = :userId
           WHERE w.ownerUserId = :userId
             AND p.wordId IS NULL"""
    )
    suspend fun newCountOwned(userId: Long): Int

    @Query("SELECT COUNT(*) FROM user_word_progress WHERE userId = :userId AND dueAt <= :now")
    suspend fun dueCount(userId: Long, now: Long): Int

    @Query("SELECT COUNT(*) FROM user_word_progress WHERE userId = :userId AND state = :state")
    suspend fun countByState(userId: Long, state: Int): Int

    /**
     * Words a learner has genuinely retained: still in the review state, recalled correctly at
     * least [minRepetitions] times, and spaced out to at least [minIntervalDays].
     *
     * Counting `state = REVIEW` alone marked a word "mastered" after a single correct answer
     * (the first success already moves it to STATE_REVIEW), so the Home stat read as 1 after
     * one card and stopped meaning anything.
     */
    @Query(
        """SELECT COUNT(*) FROM user_word_progress
           WHERE userId = :userId
             AND state = :state
             AND repetitions >= :minRepetitions
             AND intervalDays >= :minIntervalDays"""
    )
    suspend fun countMastered(
        userId: Long,
        state: Int,
        minRepetitions: Int,
        minIntervalDays: Int,
    ): Int

    @Query("SELECT COUNT(*) FROM user_word_progress WHERE userId = :userId")
    suspend fun learnedCount(userId: Long): Int

    @Query("SELECT MIN(dueAt) FROM user_word_progress WHERE userId = :userId AND dueAt > :now")
    suspend fun nextDueAt(userId: Long, now: Long): Long?

    /** Upcoming due instants — the repository buckets them into local days for the forecast. */
    @Query(
        """SELECT dueAt FROM user_word_progress
           WHERE userId = :userId AND dueAt > :now
           ORDER BY dueAt ASC"""
    )
    suspend fun upcomingDueInstants(userId: Long, now: Long): List<Long>

    @Query("DELETE FROM user_word_progress WHERE userId = :userId") suspend fun resetForUser(userId: Long)
    @Query("DELETE FROM user_word_progress") suspend fun deleteAll()

    /**
     * Moves [fromWordId] progress onto [toWordId] for every learner, used when a duplicated
     * seed row is folded into its canonical word. A learner who already has progress on the
     * surviving word keeps that row (it is the authoritative one); the duplicate's row is
     * dropped so the composite primary key never conflicts.
     */
    @Transaction
    suspend fun reassignWord(fromWordId: Long, toWordId: Long) {
        deleteProgressShadowedBy(toWordId = toWordId, fromWordId = fromWordId)
        moveWordProgress(fromWordId = fromWordId, toWordId = toWordId)
    }

    @Query(
        """DELETE FROM user_word_progress
           WHERE wordId = :fromWordId
             AND userId IN (SELECT userId FROM user_word_progress WHERE wordId = :toWordId)"""
    )
    suspend fun deleteProgressShadowedBy(toWordId: Long, fromWordId: Long)

    @Query("UPDATE user_word_progress SET wordId = :toWordId WHERE wordId = :fromWordId")
    suspend fun moveWordProgress(fromWordId: Long, toWordId: Long)
}

/** Aggregate row: a local epoch day and the number of words due on it. */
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

    /** Inclusive start / exclusive end window for a learner's review events. */
    @Query(
        """SELECT * FROM review_log
           WHERE userId = :userId
             AND reviewedAt >= :startInclusive
             AND reviewedAt < :endExclusive
           ORDER BY reviewedAt ASC, id ASC"""
    )
    suspend fun between(
        userId: Long,
        startInclusive: Long,
        endExclusive: Long,
    ): List<ReviewLogEntity>

    @Query("DELETE FROM review_log") suspend fun deleteAll()
    @Query("DELETE FROM review_log WHERE userId = :userId") suspend fun deleteForUser(userId: Long)

    /** Re-points review history when a duplicated seed row is folded into its canonical word. */
    @Query("UPDATE review_log SET wordId = :toWordId WHERE wordId = :fromWordId")
    suspend fun reassignWord(fromWordId: Long, toWordId: Long)
}

@Dao
interface AchievementDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun unlock(a: AchievementEntity): Long
    @Query("SELECT * FROM achievements WHERE userId = :userId ORDER BY unlockedAt DESC") fun observeFor(userId: Long): Flow<List<AchievementEntity>>
    @Query("SELECT COUNT(*) FROM achievements WHERE userId = :userId") suspend fun count(userId: Long): Int
    @Query("SELECT EXISTS(SELECT 1 FROM achievements WHERE userId = :userId AND key = :key)") suspend fun has(userId: Long, key: String): Boolean
    @Query("DELETE FROM achievements") suspend fun deleteAll()
    @Query("DELETE FROM achievements WHERE userId = :userId") suspend fun deleteForUser(userId: Long)
}

@Dao
interface SessionCompletionReceiptDao {
    @Query(
        """SELECT * FROM session_completion_receipts
           WHERE userId = :userId AND sessionKey = :sessionKey"""
    )
    suspend fun get(userId: Long, sessionKey: String): SessionCompletionReceiptEntity?

    @Query(
        """SELECT * FROM session_completion_receipts
           WHERE userId = :userId
             AND crossStorePlanJson IS NOT NULL
             AND crossStoreResultJson IS NOT NULL
           ORDER BY createdAt ASC, sessionKey ASC"""
    )
    suspend fun completedCrossStoreReceiptsForUser(userId: Long): List<SessionCompletionReceiptEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(receipt: SessionCompletionReceiptEntity)

    @Query(
        """UPDATE session_completion_receipts
           SET crossStorePlanJson = :planJson
           WHERE userId = :userId
             AND sessionKey = :sessionKey
             AND crossStorePlanJson IS NULL
             AND crossStoreResultJson IS NULL"""
    )
    suspend fun persistCrossStorePlanIfAbsent(
        userId: Long,
        sessionKey: String,
        planJson: String,
    ): Int

    @Query(
        """UPDATE session_completion_receipts
           SET crossStoreResultJson = :resultJson
           WHERE userId = :userId
             AND sessionKey = :sessionKey
             AND crossStoreResultJson IS NULL"""
    )
    suspend fun updateCrossStoreResultIfAbsent(
        userId: Long,
        sessionKey: String,
        resultJson: String,
    ): Int

    @Query("DELETE FROM session_completion_receipts")
    suspend fun deleteAll()

    @Query("DELETE FROM session_completion_receipts WHERE userId = :userId")
    suspend fun deleteForUser(userId: Long)
}

@Dao
interface TrailDao {
    @Query("SELECT * FROM active_trails WHERE userId = :userId")
    suspend fun activeSession(userId: Long): ActiveTrailEntity?

    @Query("SELECT * FROM active_trail_steps WHERE userId = :userId ORDER BY position ASC")
    suspend fun activeSteps(userId: Long): List<ActiveTrailStepEntity>

    @Transaction
    suspend fun activeTrail(userId: Long): ActiveTrailWithSteps? =
        activeSession(userId)?.let { session ->
            ActiveTrailWithSteps(session = session, steps = activeSteps(userId))
        }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: ActiveTrailEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSteps(steps: List<ActiveTrailStepEntity>)

    @Transaction
    suspend fun insertTrail(session: ActiveTrailEntity, steps: List<ActiveTrailStepEntity>) {
        insertSession(session)
        insertSteps(steps)
    }

    @Query(
        """UPDATE active_trail_steps
           SET gradeQuality = :gradeQuality, correct = :correct, xpEarned = :xpEarned, answeredAt = :answeredAt
           WHERE userId = :userId AND position = :position AND answeredAt IS NULL"""
    )
    suspend fun markAnsweredIfCurrent(
        userId: Long,
        position: Int,
        gradeQuality: Int,
        correct: Boolean,
        xpEarned: Long,
        answeredAt: Long,
    ): Int

    @Query(
        """UPDATE active_trails
           SET correctCount = :correctCount, xpThisTrail = :xpThisTrail, allCorrect = :allCorrect,
               phase = 'FEEDBACK', updatedAt = :updatedAt
           WHERE userId = :userId AND currentPosition = :position AND phase = :expectedPhase"""
    )
    suspend fun showFeedbackIfCurrent(
        userId: Long,
        position: Int,
        correctCount: Int,
        xpThisTrail: Long,
        allCorrect: Boolean,
        expectedPhase: String,
        updatedAt: Long,
    ): Int

    @Query(
        """UPDATE active_trails
           SET currentPosition = :nextPosition, phase = 'QUESTION', updatedAt = :updatedAt
           WHERE userId = :userId AND currentPosition = :position AND phase = 'FEEDBACK'"""
    )
    suspend fun advanceFromFeedback(
        userId: Long,
        position: Int,
        nextPosition: Int,
        updatedAt: Long,
    ): Int

    @Query(
        """UPDATE active_trails
           SET phase = 'SETTLING', updatedAt = :updatedAt
           WHERE userId = :userId
             AND currentPosition = :position
             AND sessionKey = :sessionKey
             AND phase = 'FEEDBACK'"""
    )
    suspend fun reserveFinalFeedback(
        userId: Long,
        position: Int,
        sessionKey: String,
        updatedAt: Long,
    ): Int

    @Query("DELETE FROM active_trail_steps WHERE userId = :userId")
    suspend fun deleteStepsForUser(userId: Long): Int

    @Query(
        """SELECT EXISTS(
             SELECT 1 FROM active_trail_steps
             WHERE userId = :userId AND wordId = :wordId
           )"""
    )
    suspend fun activeTrailUsesWord(userId: Long, wordId: Long): Boolean

    @Query("DELETE FROM active_trails WHERE userId = :userId AND phase != 'SETTLING'")
    suspend fun deleteAbandonableSession(userId: Long): Int

    @Transaction
    suspend fun abandonTrail(userId: Long): Int {
        val deleted = deleteAbandonableSession(userId)
        if (deleted == 1) deleteStepsForUser(userId)
        return deleted
    }

    /**
     * Recovery-only DAO path for data that failed repository validation. The repository exposes
     * no public force-delete operation; unlike [abandonTrail], this clears corrupt SETTLING state
     * without awarding rewards.
     */
    @Query("DELETE FROM active_trails WHERE userId = :userId")
    suspend fun deleteSessionForInvalidation(userId: Long): Int

    @Transaction
    suspend fun invalidateTrailForRecovery(userId: Long): Int {
        val deleted = deleteSessionForInvalidation(userId)
        if (deleted == 1) deleteStepsForUser(userId)
        return deleted
    }

    @Query(
        """DELETE FROM active_trails
           WHERE userId = :userId
             AND currentPosition = :position
             AND sessionKey = :sessionKey
             AND phase = 'SETTLING'"""
    )
    suspend fun deleteSettlingTrailIfCurrent(userId: Long, position: Int, sessionKey: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIslandProgress(progress: IslandProgressEntity): Long

    @Query(
        """UPDATE island_progress
           SET totalStars = totalStars + :stars, completedTrails = completedTrails + 1
           WHERE userId = :userId AND islandId = :islandId"""
    )
    suspend fun addIslandCompletion(userId: Long, islandId: String, stars: Int): Int

    @Transaction
    suspend fun incrementIslandProgress(userId: Long, islandId: String, stars: Int) {
        insertIslandProgress(IslandProgressEntity(userId = userId, islandId = islandId))
        addIslandCompletion(userId, islandId, stars)
    }

    @Query(
        """SELECT totalStars FROM island_progress
           WHERE userId = :userId AND islandId = :islandId"""
    )
    suspend fun islandStars(userId: Long, islandId: String): Int?

    @Query(
        """SELECT COALESCE(SUM(totalStars), 0)
           FROM island_progress
           WHERE userId = :userId
             AND islandId IN ('definition_dock', 'synonym_shore', 'listening_lagoon')"""
    )
    suspend fun totalStars(userId: Long): Int

    @Query("SELECT * FROM island_progress WHERE userId = :userId ORDER BY islandId ASC")
    suspend fun islandProgressForUser(userId: Long): List<IslandProgressEntity>

    @Query("SELECT * FROM island_progress WHERE userId = :userId ORDER BY islandId ASC")
    fun observeIslandProgress(userId: Long): Flow<List<IslandProgressEntity>>

    /** Recovery-only cleanup for rows that cannot be produced by normal trail completion. */
    @Query(
        """DELETE FROM island_progress
           WHERE userId = :userId
             AND (
               islandId NOT IN ('definition_dock', 'synonym_shore', 'listening_lagoon')
               OR totalStars < 0
               OR completedTrails < 0
               OR totalStars > completedTrails * 3
             )"""
    )
    suspend fun deleteCorruptIslandProgressForUser(userId: Long): Int

    @Query("DELETE FROM island_progress WHERE userId = :userId")
    suspend fun deleteIslandProgressForUser(userId: Long): Int

    /** Looks up a persisted step's card with safe, non-null defaults for words never reviewed. */
    @Query(
        """SELECT w.id AS wordId, w.text AS text, w.phonetic AS phonetic, w.partOfSpeech AS partOfSpeech,
                  w.definition AS definition, w.example AS example, w.exampleTranslation AS exampleTranslation,
                  w.difficulty AS difficulty, COALESCE(p.easeFactor, 2.5) AS easeFactor,
                  COALESCE(p.intervalDays, 0) AS intervalDays, COALESCE(p.repetitions, 0) AS repetitions,
                  COALESCE(p.state, 0) AS state, COALESCE(p.dueAt, 0) AS dueAt, COALESCE(p.lapses, 0) AS lapses
           FROM words w
           LEFT JOIN user_word_progress p ON p.wordId = w.id AND p.userId = :userId
           WHERE w.id = :wordId
             AND (w.ownerUserId IS NULL OR w.ownerUserId = :userId)"""
    )
    suspend fun wordWithProgress(userId: Long, wordId: Long): WordWithProgress?

    @Query("SELECT * FROM island_progress ORDER BY userId ASC, islandId ASC")
    suspend fun allIslandProgress(): List<IslandProgressEntity>

    @Query("SELECT * FROM active_trails ORDER BY userId ASC")
    suspend fun allActiveSessions(): List<ActiveTrailEntity>

    @Query("SELECT * FROM active_trail_steps ORDER BY userId ASC, position ASC")
    suspend fun allActiveSteps(): List<ActiveTrailStepEntity>

    @Query("DELETE FROM active_trail_steps")
    suspend fun deleteAllSteps()

    @Query("DELETE FROM active_trails")
    suspend fun deleteAllSessions()

    @Query("DELETE FROM island_progress")
    suspend fun deleteAllIslandProgress()
}

/** A single consistent database snapshot for portable backup. */
data class BackupSnapshotData(
    val users: List<UserEntity>,
    val decks: List<DeckEntity>,
    val words: List<WordEntity>,
    val progress: List<UserWordProgressEntity>,
    val reviewLogs: List<ReviewLogEntity>,
    val achievements: List<AchievementEntity>,
    val islandProgress: List<IslandProgressEntity>,
    val activeTrails: List<ActiveTrailEntity>,
    val activeTrailSteps: List<ActiveTrailStepEntity>,
    val completionReceipts: List<SessionCompletionReceiptEntity>,
    val rewardStarBalances: List<RewardStarBalanceEntity>,
    val rewardStarLedger: List<RewardStarLedgerEntity>,
    val rewardBoostInventory: List<RewardBoostInventoryEntity>,
    val rewardOwnedFlair: List<RewardOwnedFlairEntity>,
    val rewardEquippedFlair: List<RewardEquippedFlairEntity>,
    val rewardChestClaims: List<RewardChestClaimEntity>,
    val userThemePrefs: List<UserThemePrefsEntity>,
    val learnerEvents: List<LearnerEventEntity> = emptyList(),
    val learnerSettings: List<LearnerSettingsEntity> = emptyList(),
    val syncTombstones: List<SyncTombstoneEntity> = emptyList(),
    val raceSummaries: List<RaceSummaryEntity> = emptyList(),
)

@Dao
interface BackupDao {
    @Query("SELECT * FROM users ORDER BY id ASC")
    suspend fun users(): List<UserEntity>

    @Query("SELECT * FROM decks ORDER BY id ASC")
    suspend fun decks(): List<DeckEntity>

    @Query("SELECT * FROM words ORDER BY id ASC")
    suspend fun words(): List<WordEntity>

    @Query("SELECT * FROM user_word_progress ORDER BY userId ASC, wordId ASC")
    suspend fun progress(): List<UserWordProgressEntity>

    @Query("SELECT * FROM review_log ORDER BY id ASC")
    suspend fun reviewLogs(): List<ReviewLogEntity>

    @Query("SELECT * FROM achievements ORDER BY userId ASC, key ASC")
    suspend fun achievements(): List<AchievementEntity>

    @Query("SELECT * FROM island_progress ORDER BY userId ASC, islandId ASC")
    suspend fun islandProgress(): List<IslandProgressEntity>

    @Query("SELECT * FROM active_trails ORDER BY userId ASC")
    suspend fun activeTrails(): List<ActiveTrailEntity>

    @Query("SELECT * FROM active_trail_steps ORDER BY userId ASC, position ASC")
    suspend fun activeTrailSteps(): List<ActiveTrailStepEntity>

    @Query("SELECT * FROM session_completion_receipts ORDER BY userId ASC, sessionKey ASC")
    suspend fun completionReceipts(): List<SessionCompletionReceiptEntity>

    @Query("SELECT * FROM reward_star_balances ORDER BY userId ASC")
    suspend fun rewardStarBalances(): List<RewardStarBalanceEntity>

    @Query("SELECT * FROM reward_star_ledger ORDER BY id ASC")
    suspend fun rewardStarLedger(): List<RewardStarLedgerEntity>

    @Query("SELECT * FROM reward_boost_inventory ORDER BY userId ASC, boostType ASC")
    suspend fun rewardBoostInventory(): List<RewardBoostInventoryEntity>

    @Query("SELECT * FROM reward_owned_flair ORDER BY userId ASC, flairKey ASC")
    suspend fun rewardOwnedFlair(): List<RewardOwnedFlairEntity>

    @Query("SELECT * FROM reward_equipped_flair ORDER BY userId ASC")
    suspend fun rewardEquippedFlair(): List<RewardEquippedFlairEntity>

    @Query("SELECT * FROM reward_chest_claims ORDER BY userId ASC, claimKey ASC")
    suspend fun rewardChestClaims(): List<RewardChestClaimEntity>

    @Query("SELECT * FROM user_theme_prefs ORDER BY userId ASC")
    suspend fun userThemePrefs(): List<UserThemePrefsEntity>

    @Query("SELECT * FROM learner_events ORDER BY createdAt ASC, eventId ASC")
    suspend fun learnerEvents(): List<LearnerEventEntity>

    @Query("SELECT * FROM learner_settings ORDER BY userId ASC")
    suspend fun learnerSettings(): List<LearnerSettingsEntity>

    @Query("SELECT * FROM sync_tombstones ORDER BY deletedAt ASC")
    suspend fun syncTombstones(): List<SyncTombstoneEntity>

    @Query("SELECT * FROM race_summaries ORDER BY finishedAt ASC")
    suspend fun raceSummaries(): List<RaceSummaryEntity>

    @Transaction
    suspend fun exportSnapshot(): BackupSnapshotData = BackupSnapshotData(
        users = users(),
        decks = decks(),
        words = words(),
        progress = progress(),
        reviewLogs = reviewLogs(),
        achievements = achievements(),
        islandProgress = islandProgress(),
        activeTrails = activeTrails(),
        activeTrailSteps = activeTrailSteps(),
        completionReceipts = completionReceipts(),
        rewardStarBalances = rewardStarBalances(),
        rewardStarLedger = rewardStarLedger(),
        rewardBoostInventory = rewardBoostInventory(),
        rewardOwnedFlair = rewardOwnedFlair(),
        rewardEquippedFlair = rewardEquippedFlair(),
        rewardChestClaims = rewardChestClaims(),
        userThemePrefs = userThemePrefs(),
        learnerEvents = learnerEvents(),
        learnerSettings = learnerSettings(),
        syncTombstones = syncTombstones(),
        raceSummaries = raceSummaries(),
    )
}