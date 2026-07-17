package com.vocablearn.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserEntity::class,
        DeckEntity::class,
        WordEntity::class,
        UserWordProgressEntity::class,
        ReviewLogEntity::class,
        AchievementEntity::class,
        IslandProgressEntity::class,
        ActiveTrailEntity::class,
        ActiveTrailStepEntity::class,
        SessionCompletionReceiptEntity::class,
        AdventureProgressEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class VocabDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun deckDao(): DeckDao
    abstract fun wordDao(): WordDao
    abstract fun progressDao(): ProgressDao
    abstract fun reviewLogDao(): ReviewLogDao
    abstract fun achievementDao(): AchievementDao
    abstract fun trailDao(): TrailDao
    abstract fun adventureDao(): AdventureDao
    abstract fun backupDao(): BackupDao
    abstract fun sessionCompletionReceiptDao(): SessionCompletionReceiptDao

    companion object {
        const val NAME = "vocab_quest.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `island_progress` (
                        `userId` INTEGER NOT NULL,
                        `islandId` TEXT NOT NULL,
                        `totalStars` INTEGER NOT NULL,
                        `completedTrails` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `islandId`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `active_trails` (
                        `userId` INTEGER NOT NULL,
                        `islandId` TEXT NOT NULL,
                        `currentPosition` INTEGER NOT NULL,
                        `correctCount` INTEGER NOT NULL,
                        `xpThisTrail` INTEGER NOT NULL,
                        `allCorrect` INTEGER NOT NULL,
                        `phase` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `active_trail_steps` (
                        `userId` INTEGER NOT NULL,
                        `position` INTEGER NOT NULL,
                        `wordId` INTEGER NOT NULL,
                        `questionJson` TEXT NOT NULL,
                        `gradeQuality` INTEGER,
                        `correct` INTEGER,
                        `xpEarned` INTEGER NOT NULL,
                        `answeredAt` INTEGER,
                        PRIMARY KEY(`userId`, `position`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_active_trail_steps_wordId` ON `active_trail_steps` (`wordId`)",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """ALTER TABLE `active_trails`
                       ADD COLUMN `sessionKey` TEXT NOT NULL DEFAULT ''""".trimIndent(),
                )
                db.execSQL(
                    """UPDATE `active_trails`
                       SET `sessionKey` = 'legacy:' || `userId` || ':' || `islandId` || ':' || `createdAt`
                       WHERE `sessionKey` = ''""".trimIndent(),
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `session_completion_receipts` (
                        `userId` INTEGER NOT NULL,
                        `sessionKey` TEXT NOT NULL,
                        `roomBonusXp` INTEGER NOT NULL,
                        `unlockedBadgeKey` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `sessionKey`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """ALTER TABLE `session_completion_receipts`
                       ADD COLUMN `crossStorePlanJson` TEXT""".trimIndent(),
                )
                db.execSQL(
                    """ALTER TABLE `session_completion_receipts`
                       ADD COLUMN `crossStoreResultJson` TEXT""".trimIndent(),
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """ALTER TABLE `decks`
                       ADD COLUMN `ownerUserId` INTEGER
                       REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE""".trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_decks_ownerUserId` ON `decks` (`ownerUserId`)",
                )
                db.execSQL(
                    """CREATE UNIQUE INDEX IF NOT EXISTS `index_decks_ownerUserId_name`
                       ON `decks` (`ownerUserId`, `name`)""".trimIndent(),
                )

                db.execSQL(
                    """ALTER TABLE `words`
                       ADD COLUMN `ownerUserId` INTEGER
                       REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE""".trimIndent(),
                )
                db.execSQL("DROP INDEX IF EXISTS `index_words_text`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_words_ownerUserId` ON `words` (`ownerUserId`)",
                )
                db.execSQL(
                    """CREATE UNIQUE INDEX IF NOT EXISTS `index_words_ownerUserId_text`
                       ON `words` (`ownerUserId`, `text`)""".trimIndent(),
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """ALTER TABLE `active_trails`
                       ADD COLUMN `adventureNodeId` TEXT""".trimIndent(),
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `adventure_progress` (
                        `userId` INTEGER NOT NULL,
                        `seasonId` TEXT NOT NULL,
                        `currentEpisodeId` TEXT,
                        `currentNodeId` TEXT,
                        `episodeStartedAt` INTEGER,
                        `completedNodeIdsJson` TEXT NOT NULL,
                        `skippedNodeIdsJson` TEXT NOT NULL,
                        `choiceFlagsJson` TEXT NOT NULL,
                        `completedEpisodeIdsJson` TEXT NOT NULL,
                        `journalUnlockedJson` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `seasonId`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
            }
        }
    }
}