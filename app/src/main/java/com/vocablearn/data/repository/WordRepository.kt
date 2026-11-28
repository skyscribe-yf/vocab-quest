package com.vocablearn.data.repository

import androidx.room.withTransaction
import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordDao
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.p2p.SyncIds
import com.vocablearn.domain.WordOfTheDay
import com.vocablearn.domain.practice.WordCard
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

data class CustomWordDraft(
    val text: String,
    val definition: String,
    val phonetic: String = "",
    val partOfSpeech: String = "",
    val example: String = "",
    val exampleTranslation: String = "",
    val difficulty: Int = 3,
    val tags: String = "",
)

sealed interface CustomWordWriteOutcome {
    val text: String

    data class Created(
        override val text: String,
        val wordId: Long,
        val deckId: Long,
    ) : CustomWordWriteOutcome

    data class Updated(
        override val text: String,
        val wordId: Long,
    ) : CustomWordWriteOutcome

    data class Reused(
        override val text: String,
        val wordId: Long,
    ) : CustomWordWriteOutcome

    data class Deleted(
        override val text: String,
        val wordId: Long,
    ) : CustomWordWriteOutcome

    data class Forbidden(override val text: String) : CustomWordWriteOutcome

    data class Invalid(
        override val text: String,
        val reason: CustomWordInvalidReason,
    ) : CustomWordWriteOutcome
}

/** Stable codes for custom-word validation/write failures (UI maps to R.string). */
enum class CustomWordInvalidReason {
    WORD_REQUIRED,
    DEFINITION_REQUIRED,
    DIFFICULTY_RANGE,
    WORD_INVALID,
    COULD_NOT_CREATE_DECK,
    COULD_NOT_SAVE_WORD,
}

/** Stable codes for custom-deck write failures (UI maps to R.string when surfaced). */
enum class CustomDeckInvalidReason {
    NAME_REQUIRED,
    NAME_EXISTS,
    NOT_EMPTY,
}

data class CustomWordsSaveResult(
    val deckId: Long?,
    val outcomes: List<CustomWordWriteOutcome>,
)

sealed interface CustomDeckWriteOutcome {
    data class Updated(val deckId: Long, val name: String) : CustomDeckWriteOutcome
    data class Deleted(val deckId: Long) : CustomDeckWriteOutcome
    data object Forbidden : CustomDeckWriteOutcome
    data class Invalid(val reason: CustomDeckInvalidReason) : CustomDeckWriteOutcome
}

@Singleton
class WordRepository @Inject constructor(
    private val wordDao: WordDao,
    private val deckDao: DeckDao,
    private val progressDao: ProgressDao,
    private val reviewLogDao: ReviewLogDao,
    private val transactionRunner: TrailTransactionRunner,
    private val database: VocabDatabase,
) {
    fun observeAllWords(userId: Long): Flow<List<WordEntity>> = wordDao.observeVisible(userId)
    fun observeDecks(userId: Long): Flow<List<DeckEntity>> = deckDao.observeVisible(userId)
    fun observeWord(userId: Long, id: Long): Flow<WordEntity?> = wordDao.observeVisibleById(userId, id)

    suspend fun getWord(userId: Long, id: Long): WordEntity? = wordDao.visibleById(userId, id)
    suspend fun findVisibleByText(userId: Long, text: String): WordEntity? =
        wordDao.visibleByText(userId, text)
    suspend fun wordWithProgress(userId: Long, wordId: Long): WordWithProgress? =
        wordDao.wordWithProgress(userId, wordId)
    suspend fun search(userId: Long, query: String, limit: Int = 50): List<WordEntity> =
        wordDao.searchVisible(userId, query, limit)
    /**
     * Distractor candidates for [excludeId]: words from the same textbook unit and of similar
     * difficulty first, topped up from anywhere else the learner can see when the unit is too
     * small to fill a choice set.
     */
    suspend fun distractorPool(userId: Long, excludeId: Long, limit: Int = 40): List<WordCard> {
        val target = wordDao.visibleById(userId, excludeId)
        val difficulty = target?.difficulty ?: DEFAULT_DIFFICULTY
        val unitCandidates = wordDao.distractorCandidatesInUnit(
            userId = userId,
            excludeId = excludeId,
            tags = target?.tags.orEmpty(),
            difficulty = difficulty,
            limit = limit,
        )
        val pool = if (unitCandidates.size >= limit) {
            unitCandidates
        } else {
            val seen = unitCandidates.mapTo(mutableSetOf()) { it.id }
            unitCandidates + wordDao
                .distractorCandidates(userId, excludeId, difficulty, limit)
                .filter { seen.add(it.id) }
        }
        return pool.take(limit)
            .filter { it.id != excludeId }
            .map { it.toCard() }
    }

    suspend fun wordOfTheDay(userId: Long, epochDay: Int = LocalDate.now().toEpochDay().toInt()): WordEntity? {
        val count = wordDao.countVisible(userId)
        if (count <= 0) return null
        val offset = WordOfTheDay.index(epochDay = epochDay, userId = userId, count = count)
        return wordDao.visibleWordAtOffset(userId, offset)
    }
    suspend fun totalWords(userId: Long): Int = wordDao.countVisible(userId)
    suspend fun totalSharedWords(): Int = wordDao.countShared()

    /**
     * Returns the id of the shared built-in deck for [name], creating it on first run.
     * Idempotent across app upgrades: an existing deck is matched by its stable syncId and
     * reused rather than duplicated, so a partial or already-seeded install can safely top up.
     */
    internal suspend fun ensureSharedSeedDeck(
        name: String,
        description: String = "",
    ): Long {
        val syncId = SyncIds.builtinDeck(name)
        deckDao.bySyncId(syncId)?.let { return it.id }
        return deckDao.insert(
            DeckEntity(
                name = name,
                description = description,
                builtIn = true,
                syncId = syncId,
            ),
        )
    }

    /** Seeds shared built-in words, skipping rows already present after a partial first launch. */
    internal suspend fun addSharedSeedWords(words: List<WordEntity>): Int {
        val ids = wordDao.insertAll(words)
        return ids.count { it > 0 }
    }

    /**
     * Renames shared seed rows whose headword was corrupted by PDF extraction, in place.
     * Keeps `wordId` (and therefore SM-2 progress + review history), and re-keys `syncId` so
     * the stored corpus and the bundled one agree again. Idempotent — a second run finds
     * nothing to rename.
     *
     * Some corrected headwords collide with a word that already exists (the malformed fragment
     * was a second sense of a real word). Their progress moves onto the surviving row before
     * the duplicate is dropped.
     */
    internal suspend fun renameLegacySeedHeadwords(renames: Map<String, String>): Int =
        transactionRunner.inTransaction {
            var renamed = 0
            renames.forEach { (legacy, canonical) ->
                val existing = wordDao.bySyncId(SyncIds.builtinWord(legacy)) ?: return@forEach
                if (existing.ownerUserId != null) return@forEach
                val canonicalSyncId = SyncIds.builtinWord(canonical)
                val survivor = wordDao.bySyncId(canonicalSyncId)
                when {
                    survivor == null -> wordDao.update(
                        existing.copy(text = canonical, syncId = canonicalSyncId),
                    )

                    survivor.id == existing.id -> wordDao.update(existing.copy(text = canonical))

                    else -> {
                        progressDao.reassignWord(existing.id, survivor.id)
                        reviewLogDao.reassignWord(existing.id, survivor.id)
                        wordDao.delete(existing.id)
                    }
                }
                renamed += 1
            }
            renamed
        }

    /**
     * Refreshes example fields on existing shared seed rows to the bundled corpus — but only
     * for rows still carrying the retired template generator's filler (or blank examples).
     * Hand-tuned/user-set examples are never stomped.
     */
    internal suspend fun refreshSeedExamples(seeds: List<WordEntity>): Int {
        var updated = 0
        seeds.forEach { seed ->
            val existing = wordDao.bySyncId(seed.syncId) ?: return@forEach
            if (!isLegacyTemplateExample(existing.example)) return@forEach
            if (existing.example != seed.example || existing.exampleTranslation != seed.exampleTranslation) {
                wordDao.update(existing.copy(example = seed.example, exampleTranslation = seed.exampleTranslation))
                updated += 1
            }
        }
        return updated
    }

    /** Blank or one of the retired `fill_seed_examples.py` template shapes. */
    private fun isLegacyTemplateExample(example: String): Boolean {
        val e = example.trim()
        return e.isBlank() ||
            (e.startsWith("There is a ") && e.endsWith(" on my desk.")) ||
            (e.startsWith("Please ") && e.endsWith(" with your partner.")) ||
            e.startsWith("The teacher smiled and said") ||
            (e.startsWith("We practised ") && e.endsWith(" in English class today.")) ||
            e.endsWith(" can sit with us today.") ||
            (e.startsWith("The ") && e.endsWith(" picture is on the wall.")) ||
            (e.startsWith("The boy said ") && e.endsWith(" when the bell rang.")) ||
            (e.startsWith("We marked ") && e.endsWith(" on the classroom map."))
    }

    suspend fun ownedDecks(userId: Long): List<DeckEntity> = deckDao.ownedNow(userId)

    /** All visible words belonging to a textbook unit (`tags` match), for check-one-unit mode. */
    suspend fun wordsByTags(userId: Long, tags: String): List<WordEntity> =
        wordDao.visibleByTags(userId, tags)

    suspend fun saveCustomWords(
        userId: Long,
        drafts: List<CustomWordDraft>,
        existingDeckId: Long? = null,
        newDeckName: String? = null,
        source: String,
    ): CustomWordsSaveResult = database.withTransaction {
        if (database.userDao().byId(userId) == null) {
            return@withTransaction CustomWordsSaveResult(
                deckId = null,
                outcomes = drafts.map { CustomWordWriteOutcome.Forbidden(it.text) },
            )
        }

        var deck = existingDeckId?.let { deckDao.ownedById(userId, it) }
        if (existingDeckId != null && deck == null) {
            return@withTransaction CustomWordsSaveResult(
                deckId = null,
                outcomes = drafts.map { CustomWordWriteOutcome.Forbidden(it.text) },
            )
        }
        val deckName = newDeckName?.trim().takeUnless { it.isNullOrBlank() } ?: DEFAULT_SCAN_DECK
        val outcomes = buildList {
            drafts.forEach { rawDraft ->
                val draft = rawDraft.normalizedOrNull()
                if (draft == null) {
                    add(
                        CustomWordWriteOutcome.Invalid(
                            text = rawDraft.text.trim(),
                            reason = rawDraft.validationError(),
                        ),
                    )
                    return@forEach
                }

                wordDao.byVisibleText(userId, draft.text)?.let { existing ->
                    add(CustomWordWriteOutcome.Reused(draft.text, existing.id))
                    return@forEach
                }

                if (deck == null) {
                    deck = deckDao.ownedByName(userId, deckName) ?: run {
                        val id = deckDao.insert(
                            DeckEntity(
                                name = deckName,
                                ownerUserId = userId,
                                syncId = SyncIds.newUuid(),
                            ),
                        )
                        deckDao.ownedById(userId, id)
                    }
                }
                val targetDeck = deck
                if (targetDeck == null) {
                    add(
                        CustomWordWriteOutcome.Invalid(
                            draft.text,
                            CustomWordInvalidReason.COULD_NOT_CREATE_DECK,
                        ),
                    )
                    return@forEach
                }
                val wordId = wordDao.insert(
                    draft.toEntity(
                        deckId = targetDeck.id,
                        ownerUserId = userId,
                        source = source,
                    ),
                )
                if (wordId > 0L) {
                    add(CustomWordWriteOutcome.Created(draft.text, wordId, targetDeck.id))
                } else {
                    val existing = wordDao.byVisibleText(userId, draft.text)
                    if (existing != null) {
                        add(CustomWordWriteOutcome.Reused(draft.text, existing.id))
                    } else {
                        add(
                            CustomWordWriteOutcome.Invalid(
                                draft.text,
                                CustomWordInvalidReason.COULD_NOT_SAVE_WORD,
                            ),
                        )
                    }
                }
            }
        }
        CustomWordsSaveResult(deckId = deck?.id, outcomes = outcomes)
    }

    suspend fun updateCustomWord(
        userId: Long,
        wordId: Long,
        deckId: Long,
        draft: CustomWordDraft,
    ): CustomWordWriteOutcome = database.withTransaction {
        val existing = wordDao.ownedById(userId, wordId)
            ?: return@withTransaction CustomWordWriteOutcome.Forbidden(draft.text)
        if (deckDao.ownedById(userId, deckId) == null) {
            return@withTransaction CustomWordWriteOutcome.Forbidden(existing.text)
        }
        val normalized = draft.normalizedOrNull()
            ?: return@withTransaction CustomWordWriteOutcome.Invalid(
                text = draft.text.trim(),
                reason = draft.validationError(),
            )
        val duplicate = wordDao.byVisibleText(userId, normalized.text)
        if (duplicate != null && duplicate.id != wordId) {
            return@withTransaction CustomWordWriteOutcome.Reused(normalized.text, duplicate.id)
        }
        wordDao.update(
            normalized.toEntity(
                id = wordId,
                deckId = deckId,
                ownerUserId = userId,
                source = existing.source,
                syncId = existing.syncId.ifBlank { SyncIds.newUuid() },
            ),
        )
        CustomWordWriteOutcome.Updated(normalized.text, wordId)
    }

    suspend fun deleteCustomWord(userId: Long, wordId: Long): CustomWordWriteOutcome =
        database.withTransaction {
            val existing = wordDao.ownedById(userId, wordId)
                ?: return@withTransaction CustomWordWriteOutcome.Forbidden("")
            val trailDao = database.trailDao()
            if (trailDao.activeTrailUsesWord(userId, wordId)) {
                trailDao.invalidateTrailForRecovery(userId)
            }
            if (wordDao.deleteOwned(userId, wordId) != 1) {
                return@withTransaction CustomWordWriteOutcome.Forbidden(existing.text)
            }
            CustomWordWriteOutcome.Deleted(existing.text, wordId)
        }

    suspend fun renameCustomDeck(
        userId: Long,
        deckId: Long,
        name: String,
    ): CustomDeckWriteOutcome = database.withTransaction {
        val deck = deckDao.ownedById(userId, deckId)
            ?: return@withTransaction CustomDeckWriteOutcome.Forbidden
        val normalizedName = name.trim()
        if (normalizedName.isBlank()) {
            return@withTransaction CustomDeckWriteOutcome.Invalid(CustomDeckInvalidReason.NAME_REQUIRED)
        }
        val duplicate = deckDao.ownedByName(userId, normalizedName)
        if (duplicate != null && duplicate.id != deckId) {
            return@withTransaction CustomDeckWriteOutcome.Invalid(CustomDeckInvalidReason.NAME_EXISTS)
        }
        deckDao.update(deck.copy(name = normalizedName))
        CustomDeckWriteOutcome.Updated(deckId, normalizedName)
    }

    suspend fun deleteCustomDeck(
        userId: Long,
        deckId: Long,
    ): CustomDeckWriteOutcome = database.withTransaction {
        if (deckDao.ownedById(userId, deckId) == null) {
            return@withTransaction CustomDeckWriteOutcome.Forbidden
        }
        if (deckDao.wordCount(deckId) > 0) {
            return@withTransaction CustomDeckWriteOutcome.Invalid(CustomDeckInvalidReason.NOT_EMPTY)
        }
        if (deckDao.deleteOwned(userId, deckId) == 1) {
            CustomDeckWriteOutcome.Deleted(deckId)
        } else {
            CustomDeckWriteOutcome.Forbidden
        }
    }

    suspend fun deckWordCount(userId: Long, deckId: Long): Int =
        deckDao.visibleWordCount(userId, deckId)

    /** Deck browsing is unbounded — a blank [query] lists the whole deck, unlike [search]'s limit. */
    suspend fun deckWords(userId: Long, deckId: Long, query: String = ""): List<WordEntity> =
        wordDao.visibleByDeck(userId, deckId, query)

    /** Words of one deck the learner has started, matching [ReviewRepository.learnedCount]'s definition. */
    suspend fun deckLearnedCount(userId: Long, deckId: Long): Int =
        wordDao.deckLearnedCount(userId, deckId)

    private companion object {
        const val DEFAULT_SCAN_DECK = "My Scans"
        /** Matches `WordEntity.difficulty`'s default, used when the target row is missing. */
        const val DEFAULT_DIFFICULTY = 3
    }
}

private fun CustomWordDraft.validationError(): CustomWordInvalidReason = when {
    text.trim().isBlank() -> CustomWordInvalidReason.WORD_REQUIRED
    definition.trim().isBlank() -> CustomWordInvalidReason.DEFINITION_REQUIRED
    difficulty !in 1..5 -> CustomWordInvalidReason.DIFFICULTY_RANGE
    else -> CustomWordInvalidReason.WORD_INVALID
}

private fun CustomWordDraft.normalizedOrNull(): CustomWordDraft? {
    if (text.trim().isBlank() || definition.trim().isBlank() || difficulty !in 1..5) return null
    return copy(
        text = text.trim().lowercase(Locale.ROOT),
        definition = definition.trim(),
        phonetic = phonetic.trim(),
        partOfSpeech = partOfSpeech.trim(),
        example = example.trim(),
        exampleTranslation = exampleTranslation.trim(),
        tags = tags.split(",")
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .joinToString(","),
    )
}

private fun CustomWordDraft.toEntity(
    id: Long = 0L,
    deckId: Long,
    ownerUserId: Long,
    source: String,
    syncId: String = SyncIds.newUuid(),
): WordEntity = WordEntity(
    id = id,
    text = text,
    phonetic = phonetic,
    partOfSpeech = partOfSpeech,
    definition = definition,
    example = example,
    exampleTranslation = exampleTranslation,
    difficulty = difficulty,
    tags = tags,
    deckId = deckId,
    source = source,
    ownerUserId = ownerUserId,
    syncId = syncId,
)

fun WordEntity.toCard(): WordCard = WordCard(
    id = id,
    text = text,
    definition = definition,
    example = example,
    exampleTranslation = exampleTranslation,
    phonetic = phonetic,
    partOfSpeech = partOfSpeech,
)

fun WordWithProgress.toCard(): WordCard = WordCard(
    id = wordId,
    text = text,
    definition = definition,
    example = example,
    exampleTranslation = exampleTranslation,
    phonetic = phonetic,
    partOfSpeech = partOfSpeech,
)
