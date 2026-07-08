package com.vocablearn.data.repository

import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.WordDao
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.domain.practice.WordCard
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WordRepository @Inject constructor(
    private val wordDao: WordDao,
    private val deckDao: DeckDao,
) {
    fun observeAllWords(): Flow<List<WordEntity>> = wordDao.observeAll()
    fun observeDecks(): Flow<List<DeckEntity>> = deckDao.observeAll()
    fun observeDeckWords(deckId: Long): Flow<List<WordEntity>> = wordDao.observeByDeck(deckId)
    fun observeWord(id: Long): Flow<WordEntity?> = wordDao.observeById(id)

    suspend fun getWord(id: Long): WordEntity? = wordDao.byId(id)
    suspend fun search(query: String, limit: Int = 50): List<WordEntity> = wordDao.search(query, limit)
    suspend fun distractorPool(excludeId: Long, limit: Int = 40): List<WordCard> =
        wordDao.search("", limit)
            .filter { it.id != excludeId }
            .map { it.toCard() }

    suspend fun wordOfTheDay(): WordEntity? = wordDao.wordOfTheDay(1_000_003L) // ponytail: prime keeps ORDER BY stable-ish
    suspend fun totalWords(): Int = wordDao.count()

    suspend fun createDeck(name: String, description: String = "", builtIn: Boolean = false): Long =
        deckDao.insert(DeckEntity(name = name, description = description, builtIn = builtIn))

    suspend fun addWord(word: WordEntity): Long = wordDao.insert(word)

    /** Bulk insert, skipping words whose text already exists. Returns the number actually added. */
    suspend fun addWords(words: List<WordEntity>): Int {
        val ids = wordDao.insertAll(words)
        return ids.count { it > 0 }
    }

    suspend fun deleteWord(id: Long) = wordDao.delete(id)
    suspend fun deleteDeck(id: Long) = deckDao.delete(id)
    suspend fun deckWordCount(deckId: Long): Int = deckDao.wordCount(deckId)
}

fun WordEntity.toCard(): WordCard = WordCard(
    id = id,
    text = text,
    definition = definition,
    example = example,
    phonetic = phonetic,
    partOfSpeech = partOfSpeech,
)

fun WordWithProgress.toCard(): WordCard = WordCard(
    id = wordId,
    text = text,
    definition = definition,
    example = example,
    phonetic = phonetic,
    partOfSpeech = partOfSpeech,
)