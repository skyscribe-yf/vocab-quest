package com.vocablearn.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserEntity::class,
        DeckEntity::class,
        WordEntity::class,
        UserWordProgressEntity::class,
        ReviewLogEntity::class,
        AchievementEntity::class,
    ],
    version = 1,
    // ponytail: schema export off for an init project; flip on + add room.schemaLocation
    // ksp arg before shipping migrations.
    exportSchema = false,
)
abstract class VocabDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun deckDao(): DeckDao
    abstract fun wordDao(): WordDao
    abstract fun progressDao(): ProgressDao
    abstract fun reviewLogDao(): ReviewLogDao
    abstract fun achievementDao(): AchievementDao

    companion object {
        const val NAME = "vocab_quest.db"
    }
}