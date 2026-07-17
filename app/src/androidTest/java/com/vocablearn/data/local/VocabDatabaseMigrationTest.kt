package com.vocablearn.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VocabDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        VocabDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migratesPopulatedV1RowsAndCreatesEmptyWordIslesTables() {
        helper.createDatabase(DATABASE_NAME, 1).apply {
            execSQL(
                """INSERT INTO users (id, name, avatarSeed, createdAt, totalXp, streakDays, lastStreakDay)
                   VALUES (7, 'Learner', 'fox', 10, 42, 3, 20000)""",
            )
            execSQL(
                """INSERT INTO words
                   (id, text, phonetic, partOfSpeech, definition, example, exampleTranslation,
                    difficulty, tags, deckId, source)
                   VALUES (11, 'orbit', '', 'noun', 'A path', '', '', 3, '', 0, 'seed')""",
            )
            execSQL(
                """INSERT INTO user_word_progress
                   (userId, wordId, easeFactor, intervalDays, repetitions, lapses, state, dueAt,
                    lastReviewedAt, totalReviews, correctReviews)
                   VALUES (7, 11, 2.5, 4, 2, 0, 2, 500, 400, 2, 2)""",
            )
            execSQL(
                """INSERT INTO review_log (id, userId, wordId, reviewedAt, grade, correct)
                   VALUES (19, 7, 11, 400, 5, 1)""",
            )
            close()
        }

        helper.runMigrationsAndValidate(
            DATABASE_NAME,
            6,
            true,
            VocabDatabase.MIGRATION_1_2,
            VocabDatabase.MIGRATION_2_3,
            VocabDatabase.MIGRATION_3_4,
            VocabDatabase.MIGRATION_4_5,
            VocabDatabase.MIGRATION_5_6,
        ).use { database ->
            database.query("SELECT name, totalXp FROM users WHERE id = 7").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Learner", cursor.getString(0))
                assertEquals(42L, cursor.getLong(1))
            }
            database.query(
                "SELECT repetitions, state FROM user_word_progress WHERE userId = 7 AND wordId = 11",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2, cursor.getInt(0))
                assertEquals(2, cursor.getInt(1))
            }
            database.query("SELECT grade, correct FROM review_log WHERE id = 19").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(5, cursor.getInt(0))
                assertEquals(1, cursor.getInt(1))
            }
            listOf(
                "island_progress",
                "active_trails",
                "active_trail_steps",
                "session_completion_receipts",
                "adventure_progress",
            ).forEach { table ->
                database.query("SELECT EXISTS(SELECT 1 FROM $table)").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertFalse(cursor.getInt(0) == 1)
                }
            }
            database.query("PRAGMA table_info(active_trails)").use { cursor ->
                val columns = mutableSetOf<String>()
                while (cursor.moveToNext()) {
                    columns += cursor.getString(1)
                }
                assertTrue(columns.contains("adventureNodeId"))
            }
        }
    }

    @Test
    fun migratesV2TrailWithDeterministicLegacySessionKey() {
        helper.createDatabase(V2_DATABASE_NAME, 2).apply {
            execSQL(
                """INSERT INTO users (id, name, avatarSeed, createdAt, totalXp, streakDays, lastStreakDay)
                   VALUES (8, 'Legacy learner', 'owl', 10, 0, 0, 0)""",
            )
            execSQL(
                """INSERT INTO active_trails
                   (userId, islandId, currentPosition, correctCount, xpThisTrail, allCorrect,
                    phase, createdAt, updatedAt)
                   VALUES (8, 'definition_dock', 0, 0, 0, 1, 'QUESTION', 123, 124)""",
            )
            close()
        }

        helper.runMigrationsAndValidate(
            V2_DATABASE_NAME,
            6,
            true,
            VocabDatabase.MIGRATION_2_3,
            VocabDatabase.MIGRATION_3_4,
            VocabDatabase.MIGRATION_4_5,
            VocabDatabase.MIGRATION_5_6,
        ).use { database ->
            database.query("SELECT sessionKey FROM active_trails WHERE userId = 8").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("legacy:8:definition_dock:123", cursor.getString(0))
            }
        }
    }

    @Test
    fun migratesV3ReceiptWithNoCrossStoreSettlementData() {
        helper.createDatabase(V3_DATABASE_NAME, 3).apply {
            execSQL(
                """INSERT INTO users (id, name, avatarSeed, createdAt, totalXp, streakDays, lastStreakDay)
                   VALUES (9, 'Receipt learner', 'otter', 10, 0, 0, 0)""",
            )
            execSQL(
                """INSERT INTO session_completion_receipts
                   (userId, sessionKey, roomBonusXp, unlockedBadgeKey, createdAt)
                   VALUES (9, 'trail-9', 10, NULL, 20)""",
            )
            close()
        }

        helper.runMigrationsAndValidate(
            V3_DATABASE_NAME,
            6,
            true,
            VocabDatabase.MIGRATION_3_4,
            VocabDatabase.MIGRATION_4_5,
            VocabDatabase.MIGRATION_5_6,
        ).use { database ->
            database.query(
                """SELECT crossStorePlanJson, crossStoreResultJson
                   FROM session_completion_receipts
                   WHERE userId = 9 AND sessionKey = 'trail-9'""",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
                assertTrue(cursor.isNull(1))
            }
        }
    }

    @Test
    fun migratesV4LibraryRowsAsSharedLegacyContent() {
        helper.createDatabase(V4_DATABASE_NAME, 4).apply {
            execSQL(
                """INSERT INTO users (id, name, avatarSeed, createdAt, totalXp, streakDays, lastStreakDay)
                   VALUES (10, 'Scanner', 'fox', 10, 0, 0, 0)""",
            )
            execSQL(
                """INSERT INTO decks (id, name, description, createdAt, builtIn)
                   VALUES (21, 'Imported', '', 20, 0)""",
            )
            execSQL(
                """INSERT INTO words
                   (id, text, phonetic, partOfSpeech, definition, example, exampleTranslation,
                    difficulty, tags, deckId, source)
                   VALUES (31, 'legacy', '', '', 'Kept shared', '', '', 3, '', 21, 'csv')""",
            )
            close()
        }

        helper.runMigrationsAndValidate(
            V4_DATABASE_NAME,
            6,
            true,
            VocabDatabase.MIGRATION_4_5,
            VocabDatabase.MIGRATION_5_6,
        ).use { database ->
            database.query("SELECT ownerUserId FROM decks WHERE id = 21").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
            }
            database.query("SELECT ownerUserId FROM words WHERE id = 31").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
            }
        }
    }

    @Test
    fun migratesV5ActiveTrailWithNullAdventureNodeId() {
        helper.createDatabase(V5_DATABASE_NAME, 5).apply {
            execSQL(
                """INSERT INTO users (id, name, avatarSeed, createdAt, totalXp, streakDays, lastStreakDay)
                   VALUES (11, 'Voyager', 'fox', 10, 0, 0, 0)""",
            )
            execSQL(
                """INSERT INTO active_trails
                   (userId, islandId, currentPosition, correctCount, xpThisTrail, allCorrect,
                    phase, createdAt, updatedAt, sessionKey)
                   VALUES (11, 'definition_dock', 0, 0, 0, 1, 'QUESTION', 123, 124, 'trail-11')""",
            )
            close()
        }

        helper.runMigrationsAndValidate(
            V5_DATABASE_NAME,
            6,
            true,
            VocabDatabase.MIGRATION_5_6,
        ).use { database ->
            database.query(
                "SELECT adventureNodeId FROM active_trails WHERE userId = 11",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
            }
            database.query("SELECT EXISTS(SELECT 1 FROM adventure_progress)").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertFalse(cursor.getInt(0) == 1)
            }
        }
    }

    private companion object {
        const val DATABASE_NAME = "vocab-migration-test"
        const val V2_DATABASE_NAME = "vocab-v2-migration-test"
        const val V3_DATABASE_NAME = "vocab-v3-migration-test"
        const val V4_DATABASE_NAME = "vocab-v4-migration-test"
        const val V5_DATABASE_NAME = "vocab-v5-migration-test"
    }
}
