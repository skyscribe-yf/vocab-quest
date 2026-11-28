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
        RewardStarBalanceEntity::class,
        RewardStarLedgerEntity::class,
        RewardBoostInventoryEntity::class,
        RewardOwnedFlairEntity::class,
        RewardEquippedFlairEntity::class,
        RewardChestClaimEntity::class,
        UserThemePrefsEntity::class,
        LearnerEventEntity::class,
        LearnerSettingsEntity::class,
        SyncTombstoneEntity::class,
        RaceSummaryEntity::class,
        FamilyMemberEntity::class,
        DeviceMetaEntity::class,
    ],
    version = 8,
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
    abstract fun backupDao(): BackupDao
    abstract fun sessionCompletionReceiptDao(): SessionCompletionReceiptDao
    abstract fun rewardDao(): RewardDao
    abstract fun themeDao(): ThemeDao
    abstract fun learnerEventDao(): LearnerEventDao
    abstract fun learnerSettingsDao(): LearnerSettingsDao
    abstract fun syncTombstoneDao(): SyncTombstoneDao
    abstract fun raceSummaryDao(): RaceSummaryDao
    abstract fun familyMemberDao(): FamilyMemberDao
    abstract fun deviceMetaDao(): DeviceMetaDao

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
                    """CREATE TABLE IF NOT EXISTS `reward_star_balances` (
                        `userId` INTEGER NOT NULL,
                        `balance` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `reward_star_ledger` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` INTEGER NOT NULL,
                        `delta` INTEGER NOT NULL,
                        `source` TEXT NOT NULL,
                        `receiptKey` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reward_star_ledger_userId` ON `reward_star_ledger` (`userId`)",
                )
                db.execSQL(
                    """CREATE UNIQUE INDEX IF NOT EXISTS `index_reward_star_ledger_userId_receiptKey`
                       ON `reward_star_ledger` (`userId`, `receiptKey`)""".trimIndent(),
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `reward_boost_inventory` (
                        `userId` INTEGER NOT NULL,
                        `boostType` TEXT NOT NULL,
                        `count` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `boostType`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `reward_owned_flair` (
                        `userId` INTEGER NOT NULL,
                        `flairKey` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `unlockedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `flairKey`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `reward_equipped_flair` (
                        `userId` INTEGER NOT NULL,
                        `frameKey` TEXT,
                        `titleKey` TEXT,
                        PRIMARY KEY(`userId`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `reward_chest_claims` (
                        `userId` INTEGER NOT NULL,
                        `claimKey` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `claimKey`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `user_theme_prefs` (
                        `userId` INTEGER NOT NULL,
                        `themeKey` TEXT NOT NULL,
                        PRIMARY KEY(`userId`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
            }
        }

        /**
         * Family P2P sync: stable syncIds, event ledgers, learner settings, tombstones,
         * race summaries, and trusted family members.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `users` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `users` ADD COLUMN `lamport` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `users` ADD COLUMN `syncDeviceId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `decks` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `decks` ADD COLUMN `lamport` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `decks` ADD COLUMN `syncDeviceId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `words` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `words` ADD COLUMN `lamport` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `words` ADD COLUMN `syncDeviceId` TEXT NOT NULL DEFAULT ''")

                // Deterministic backfill before unique indexes.
                db.execSQL(
                    """UPDATE `users`
                       SET `syncId` = 'user:' || `id`
                       WHERE `syncId` = ''""",
                )
                db.execSQL(
                    """UPDATE `decks`
                       SET `syncId` = CASE
                         WHEN `builtIn` = 1 THEN 'builtin:deck:' || lower(`name`)
                         WHEN `ownerUserId` IS NULL THEN 'shared:deck:' || `id`
                         ELSE 'deck:' || `id`
                       END
                       WHERE `syncId` = ''""",
                )
                db.execSQL(
                    """UPDATE `words`
                       SET `syncId` = CASE
                         WHEN `ownerUserId` IS NULL THEN 'builtin:word:' || lower(`text`)
                         ELSE 'word:' || `id`
                       END
                       WHERE `syncId` = ''""",
                )

                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_users_syncId` ON `users` (`syncId`)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_decks_syncId` ON `decks` (`syncId`)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_words_syncId` ON `words` (`syncId`)",
                )

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `learner_events` (
                        `eventId` TEXT NOT NULL,
                        `userId` INTEGER NOT NULL,
                        `kind` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `lamport` INTEGER NOT NULL,
                        PRIMARY KEY(`eventId`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learner_events_userId` ON `learner_events` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learner_events_kind` ON `learner_events` (`kind`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learner_events_createdAt` ON `learner_events` (`createdAt`)")
                db.execSQL(
                    """CREATE INDEX IF NOT EXISTS `index_learner_events_userId_kind_createdAt`
                       ON `learner_events` (`userId`, `kind`, `createdAt`)""".trimIndent(),
                )

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `learner_settings` (
                        `userId` INTEGER NOT NULL,
                        `syncId` TEXT NOT NULL,
                        `dailyGoal` INTEGER NOT NULL,
                        `practiceStyle` TEXT NOT NULL,
                        `questLineupJson` TEXT,
                        `questHighWaterDay` INTEGER NOT NULL,
                        `lamport` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`),
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent(),
                )
                db.execSQL(
                    """INSERT OR IGNORE INTO `learner_settings`
                       (`userId`, `syncId`, `dailyGoal`, `practiceStyle`, `questLineupJson`,
                        `questHighWaterDay`, `lamport`, `deviceId`, `updatedAt`)
                       SELECT `id`, 'settings:' || `id`, 10, 'MIXED', NULL, 0, 0, '', 0
                       FROM `users`""",
                )

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `sync_tombstones` (
                        `syncId` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `deletedAt` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `lamport` INTEGER NOT NULL,
                        PRIMARY KEY(`syncId`)
                    )""".trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_tombstones_kind` ON `sync_tombstones` (`kind`)")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sync_tombstones_deletedAt` ON `sync_tombstones` (`deletedAt`)",
                )

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `race_summaries` (
                        `raceId` TEXT NOT NULL,
                        `level` TEXT NOT NULL,
                        `startedAt` INTEGER NOT NULL,
                        `finishedAt` INTEGER NOT NULL,
                        `standingsJson` TEXT NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `lamport` INTEGER NOT NULL,
                        PRIMARY KEY(`raceId`)
                    )""".trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_race_summaries_startedAt` ON `race_summaries` (`startedAt`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_race_summaries_finishedAt` ON `race_summaries` (`finishedAt`)",
                )

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `family_members` (
                        `deviceId` TEXT NOT NULL,
                        `familyId` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `publicKeyPin` TEXT NOT NULL,
                        `pairedAt` INTEGER NOT NULL,
                        `lastSeenAt` INTEGER NOT NULL,
                        `revoked` INTEGER NOT NULL,
                        PRIMARY KEY(`deviceId`)
                    )""".trimIndent(),
                )

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `device_meta` (
                        `key` TEXT NOT NULL,
                        `value` TEXT NOT NULL,
                        PRIMARY KEY(`key`)
                    )""".trimIndent(),
                )

                // Baseline XP events so projections survive sync without inventing history.
                db.execSQL(
                    """INSERT INTO `learner_events`
                       (`eventId`, `userId`, `kind`, `payloadJson`, `createdAt`, `deviceId`, `lamport`)
                       SELECT
                         'baseline:xp:' || `id`,
                         `id`,
                         'XP_EVENT',
                         '{"delta":' || `totalXp` || ',"source":"baseline"}',
                         `createdAt`,
                         'local',
                         1
                       FROM `users`
                       WHERE `totalXp` > 0""",
                )
            }
        }
    }
}