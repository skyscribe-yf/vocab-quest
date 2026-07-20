# Reward Loop Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task.
> Steps use checkbox (`- [ ]`) syntax for tracking.
>
> Load before each area: `android-room-database` (schema/migration), `android-di-hilt`,
> `android-viewmodel`, `compose-ui`, `android-testing`. Design spec:
> `docs/superpowers/specs/2026-07-20-reward-loop-design.md`.

**Goal:** Ship an economy-first Reward Loop — Stars from play, Daily/Session chests,
profile flair (frames + titles), and three safe boosts (XP / hint / streak shield) —
without changing SM-2 grades or due dates.

**Architecture:** Pure domain (`domain/reward/*`) owns economy math and boost legality.
Room v6 tables + `RewardRepository` own persistence and idempotent claims. Review/Home/
Practice ViewModels call the repository at existing hook points. Backup snapshot bumps
to version 6.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room (exportSchema + Migration 5→6),
JUnit 4 unit tests, Android instrumentation for migration.

## Global Constraints

- No new Gradle dependencies.
- Boosts never change SM-2 intervals, due dates, or review grades — only XP, UI hints,
  and calendar-streak protection.
- Every balance / inventory / claim / flair row is scoped by `userId`.
- Explicit `MIGRATION_5_6`; do not rely on destructive fallback.
- Currency UI label is **Stars**; table prefix `reward_` avoids clash with Word Isles
  `island_progress.totalStars`.
- Family Progress flair display is **out of this branch** (WIP on main); Profile shows
  equipped flair in v1 of this plan.

## File map

| File | Responsibility |
|------|----------------|
| `domain/reward/BoostType.kt` | Boost enum + catalog |
| `domain/reward/FlairCatalog.kt` | Frame/title keys + shop prices |
| `domain/reward/RewardEconomy.kt` | Star grants, loot tables, shop |
| `domain/reward/BoostRules.kt` | XP multiplier factor; shield gap rule |
| `data/local/RewardEntities.kt` | Room entities |
| `data/local/RewardDaos.kt` | DAOs |
| `data/local/VocabDatabase.kt` | v6 + migration |
| `data/repository/RewardRepository.kt` | All reward mutations |
| `data/repository/ReviewRepository.kt` | Star drip + XP boost on grade XP |
| `data/repository/UserRepository.kt` | Streak shield hook in `touchStreak` |
| `ui/rewards/*` | Shop/Closet screen + ViewModel |
| `ui/home/*`, `ui/learn/*`, `ui/review/*` | Daily chest, session chest, boost UI |
| `data/backup/BackupRepository.kt` | Snapshot v6 fields |

---

### Task 1: Domain catalogs + economy + boost rules (TDD)

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/reward/RewardEconomyTest.kt`
- Create: `app/src/test/java/com/vocablearn/domain/reward/BoostRulesTest.kt`
- Create: `app/src/main/java/com/vocablearn/domain/reward/BoostType.kt`
- Create: `app/src/main/java/com/vocablearn/domain/reward/FlairCatalog.kt`
- Create: `app/src/main/java/com/vocablearn/domain/reward/RewardEconomy.kt`
- Create: `app/src/main/java/com/vocablearn/domain/reward/BoostRules.kt`
- Modify: `app/src/main/java/com/vocablearn/domain/Sm2.kt` (add `Xp.XP_BOOST_MULTIPLIER` only if needed — prefer multiplier in `BoostRules`)

**Interfaces:**
- Produces:
  - `enum class BoostType { XP_BOOST, HINT_TOKEN, STREAK_SHIELD }`
  - `enum class FlairFrame(val key: String, val label: String, val emoji: String, val priceStars: Int)`
  - `enum class FlairTitle(val key: String, val label: String, val priceStars: Int)`
  - `enum class StarSource { REVIEW_CORRECT, SESSION_BONUS, DAILY_CHEST, SESSION_CHEST, QUEST_BONUS, SHOP_SPEND, SHOP_BUY_BOOST }`
  - `enum class ChestKind { DAILY, SESSION }`
  - `data class ChestLoot(val stars: Int, val boost: BoostType?, val frameKey: String?, val titleKey: String?)`
  - `object RewardEconomy` with `starsForCorrectAnswer(): Int`, `starsForSessionBonus(): Int`, `rollDailyChest(random: Random): ChestLoot`, `rollSessionChest(random: Random): ChestLoot`, `boostPackPrice(type: BoostType): Int`
  - `object BoostRules` with `const val XP_MULTIPLIER = 2L`, `fun applyXpBoost(baseXp: Long, active: Boolean): Long`, `fun shouldPreserveStreakOnGap(hasShield: Boolean): Boolean`

- [ ] **Step 1: Write failing tests**

```kotlin
package com.vocablearn.domain.reward

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class RewardEconomyTest {
    @Test
    fun `correct answer and session bonus are positive`() {
        assertTrue(RewardEconomy.starsForCorrectAnswer() > 0)
        assertTrue(RewardEconomy.starsForSessionBonus() > 0)
    }

    @Test
    fun `daily chest always grants some stars`() {
        repeat(50) {
            val loot = RewardEconomy.rollDailyChest(Random(it))
            assertTrue(loot.stars >= 1)
        }
    }

    @Test
    fun `boost pack prices are positive`() {
        BoostType.entries.forEach {
            assertTrue(RewardEconomy.boostPackPrice(it) > 0)
        }
    }

    @Test
    fun `flair catalog keys are unique`() {
        val keys = FlairFrame.entries.map { it.key } + FlairTitle.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }
}

class BoostRulesTest {
    @Test
    fun `xp boost doubles base xp when active`() {
        assertEquals(10L, BoostRules.applyXpBoost(5L, active = true))
        assertEquals(5L, BoostRules.applyXpBoost(5L, active = false))
    }

    @Test
    fun `streak preserved only when shield present`() {
        assertTrue(BoostRules.shouldPreserveStreakOnGap(hasShield = true))
        assertFalse(BoostRules.shouldPreserveStreakOnGap(hasShield = false))
    }
}
```

- [ ] **Step 2: Run tests — EXPECT FAILURE**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.reward.*"
```

Expected: FAIL — unresolved `RewardEconomy` / `BoostRules`.

- [ ] **Step 3: Implement domain**

```kotlin
package com.vocablearn.domain.reward

enum class BoostType { XP_BOOST, HINT_TOKEN, STREAK_SHIELD }

enum class FlairFrame(val key: String, val label: String, val emoji: String, val priceStars: Int) {
    BRONZE("frame_bronze", "Bronze Frame", "🟤", 40),
    SILVER("frame_silver", "Silver Frame", "⚪", 80),
    GOLD("frame_gold", "Gold Frame", "🟡", 120),
    RAINBOW("frame_rainbow", "Rainbow Frame", "🌈", 200),
}

enum class FlairTitle(val key: String, val label: String, val priceStars: Int) {
    WORD_SCOUT("title_word_scout", "Word Scout", 50),
    ISLE_HOPPER("title_isle_hopper", "Isle Hopper", 90),
    STREAK_STAR("title_streak_star", "Streak Star", 110),
    QUEST_CHAMP("title_quest_champ", "Quest Champ", 150),
}

enum class StarSource {
    REVIEW_CORRECT, SESSION_BONUS, DAILY_CHEST, SESSION_CHEST,
    QUEST_BONUS, SHOP_SPEND, SHOP_BUY_BOOST,
}

enum class ChestKind { DAILY, SESSION }

data class ChestLoot(
    val stars: Int,
    val boost: BoostType? = null,
    val frameKey: String? = null,
    val titleKey: String? = null,
)

object RewardEconomy {
    fun starsForCorrectAnswer(): Int = 2
    fun starsForSessionBonus(): Int = 5

    fun boostPackPrice(type: BoostType): Int = when (type) {
        BoostType.XP_BOOST -> 25
        BoostType.HINT_TOKEN -> 20
        BoostType.STREAK_SHIELD -> 35
    }

    fun rollDailyChest(random: Random): ChestLoot {
        val roll = random.nextInt(100)
        return when {
            roll < 5 -> ChestLoot(stars = 8, frameKey = FlairFrame.BRONZE.key)
            roll < 25 -> ChestLoot(stars = 6, boost = BoostType.HINT_TOKEN)
            roll < 40 -> ChestLoot(stars = 6, boost = BoostType.XP_BOOST)
            else -> ChestLoot(stars = 5)
        }
    }

    fun rollSessionChest(random: Random): ChestLoot {
        val roll = random.nextInt(100)
        return when {
            roll < 8 -> ChestLoot(stars = 10, boost = BoostType.STREAK_SHIELD)
            roll < 30 -> ChestLoot(stars = 8, boost = BoostType.XP_BOOST)
            else -> ChestLoot(stars = 6)
        }
    }

    /** Session chest eligibility: at least this many graded answers in the session. */
    const val SESSION_CHEST_MIN_ANSWERS = 3
    /** Rough chance gate — repository may still roll only when eligible. */
    const val SESSION_CHEST_CHANCE_PERCENT = 40
}

object BoostRules {
    const val XP_MULTIPLIER = 2L

    fun applyXpBoost(baseXp: Long, active: Boolean): Long =
        if (active) baseXp * XP_MULTIPLIER else baseXp

    fun shouldPreserveStreakOnGap(hasShield: Boolean): Boolean = hasShield
}
```

- [ ] **Step 4: Run tests — EXPECT PASS**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.reward.*"
```

- [ ] **Step 5: Commit**

```bash
git add docs/superpowers/specs/2026-07-20-reward-loop-design.md \
  app/src/main/java/com/vocablearn/domain/reward \
  app/src/test/java/com/vocablearn/domain/reward
git commit -m "$(cat <<'EOF'
feat(reward): add domain economy, flair catalog, and boost rules

EOF
)"
```

---

### Task 2: Room entities, DAOs, migration 5→6

**Files:**
- Create: `app/src/main/java/com/vocablearn/data/local/RewardEntities.kt`
- Create: `app/src/main/java/com/vocablearn/data/local/RewardDaos.kt`
- Modify: `app/src/main/java/com/vocablearn/data/local/VocabDatabase.kt`
- Modify: `app/src/main/java/com/vocablearn/di/AppModule.kt`
- Modify: `app/src/androidTest/java/com/vocablearn/data/local/VocabDatabaseMigrationTest.kt`
- Note: Room will export `app/schemas/com.vocablearn.data.local.VocabDatabase/6.json` on compile

**Interfaces:**
- Produces entities:
  - `RewardStarBalanceEntity(userId, balance)`
  - `RewardStarLedgerEntity(id, userId, delta, source, receiptKey?, createdAt)`
  - `RewardBoostInventoryEntity(userId, boostType, count)`
  - `RewardOwnedFlairEntity(userId, flairKey, kind)` // kind = "frame"|"title"
  - `RewardEquippedFlairEntity(userId, frameKey?, titleKey?)`
  - `RewardChestClaimEntity(userId, claimKey, createdAt)`
- Produces `RewardDao` with get/observe balance, insert ledger, upsert boost count,
  tryInsert claim (IGNORE), own/equip flair helpers
- Produces `VocabDatabase.MIGRATION_5_6`, version = 6

- [ ] **Step 1: Write failing instrumentation assertion for v6 tables**

In `VocabDatabaseMigrationTest`, add a test that runs migrations through 6 and queries
`reward_star_balances` existence (will fail until migration exists). Extend the existing
`runMigrationsAndValidate(..., 5, ...)` call sites that target latest version to `6` and
append `MIGRATION_5_6`.

- [ ] **Step 2: Run instrumentation migration test — EXPECT FAILURE**

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.vocablearn.data.local.VocabDatabaseMigrationTest
```

(If emulator unavailable in the agent environment, compile-only gate:)

```bash
./gradlew :app:compileDebugAndroidTestKotlin
```

Expected until Task 2 complete: unresolved `MIGRATION_5_6` / version mismatch.

- [ ] **Step 3: Add entities + DAO + migration**

Entity sketch (`RewardEntities.kt`):

```kotlin
@Serializable
@Entity(
    tableName = "reward_star_balances",
    foreignKeys = [ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)],
)
data class RewardStarBalanceEntity(
    @PrimaryKey val userId: Long,
    val balance: Int = 0,
)

@Serializable
@Entity(
    tableName = "reward_star_ledger",
    foreignKeys = [ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("userId"), Index(value = ["userId", "receiptKey"], unique = true)],
)
data class RewardStarLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val delta: Int,
    val source: String,
    val receiptKey: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "reward_boost_inventory",
    primaryKeys = ["userId", "boostType"],
    foreignKeys = [ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)],
)
data class RewardBoostInventoryEntity(
    val userId: Long,
    val boostType: String,
    val count: Int = 0,
)

@Serializable
@Entity(
    tableName = "reward_owned_flair",
    primaryKeys = ["userId", "flairKey"],
    foreignKeys = [ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)],
)
data class RewardOwnedFlairEntity(
    val userId: Long,
    val flairKey: String,
    val kind: String, // "frame" or "title"
    val unlockedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "reward_equipped_flair",
    foreignKeys = [ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)],
)
data class RewardEquippedFlairEntity(
    @PrimaryKey val userId: Long,
    val frameKey: String? = null,
    val titleKey: String? = null,
)

@Serializable
@Entity(
    tableName = "reward_chest_claims",
    primaryKeys = ["userId", "claimKey"],
    foreignKeys = [ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)],
)
data class RewardChestClaimEntity(
    val userId: Long,
    val claimKey: String,
    val createdAt: Long = System.currentTimeMillis(),
)
```

`MIGRATION_5_6`: `CREATE TABLE` for each of the six tables with the same columns/FKs/indexes
as the entities (mirror style of `MIGRATION_1_2`).

Wire: `@Database(entities = [..., reward entities...], version = 6)`, abstract `rewardDao()`,
`AppModule.addMigrations(MIGRATION_5_6)` + `provideRewardDao`.

Unique index on ledger `(userId, receiptKey)` — SQLite allows multiple NULLs; non-null
receipt keys enforce idempotent grants.

- [ ] **Step 4: Compile + migration test PASS**

```bash
./gradlew :app:compileDebugKotlin :app:compileDebugAndroidTestKotlin
```

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/local/RewardEntities.kt \
  app/src/main/java/com/vocablearn/data/local/RewardDaos.kt \
  app/src/main/java/com/vocablearn/data/local/VocabDatabase.kt \
  app/src/main/java/com/vocablearn/di/AppModule.kt \
  app/schemas/com.vocablearn.data.local.VocabDatabase/6.json \
  app/src/androidTest/java/com/vocablearn/data/local/VocabDatabaseMigrationTest.kt
git commit -m "$(cat <<'EOF'
feat(reward): add Room v6 reward tables and migration

EOF
)"
```

---

### Task 3: RewardRepository — balance, grant/spend, inventory, flair, chests

**Files:**
- Create: `app/src/test/java/com/vocablearn/data/repository/RewardRepositoryTest.kt`
- Create: `app/src/main/java/com/vocablearn/data/repository/RewardRepository.kt`

**Interfaces:**
- Consumes: `RewardDao`, `RewardEconomy`, `BoostType`, `ChestKind`, `FlairFrame`, `FlairTitle`
- Produces:
  - `suspend fun balance(userId: Long): Int`
  - `fun observeBalance(userId: Long): Flow<Int>`
  - `suspend fun grantStars(userId, delta, source, receiptKey?): Boolean` // false if duplicate receipt
  - `suspend fun trySpendStars(userId, cost, source, receiptKey?): Boolean`
  - `suspend fun boostCount(userId, type): Int`
  - `suspend fun addBoost(userId, type, n: Int = 1)`
  - `suspend fun tryConsumeBoost(userId, type): Boolean`
  - `suspend fun openDailyChest(userId, epochDay: Int = ...): ChestLoot?` // null if already claimed
  - `suspend fun openSessionChest(userId, sessionKey: String, answerCount: Int, random): ChestLoot?`
  - `suspend fun buyBoostPack(userId, type): Boolean`
  - `suspend fun buyFlairFrame(userId, frame): Boolean` / `buyFlairTitle(...)`
  - `suspend fun equipFrame(userId, frameKey: String?)` / `equipTitle(...)`
  - `fun observeEquipped(userId): Flow<RewardEquippedFlairEntity?>`
  - `fun dailyChestClaimKey(epochDay: Int) = "daily:$epochDay"`
  - `fun sessionChestClaimKey(sessionKey: String) = "session-chest:$sessionKey"`

- [ ] **Step 1: Write unit tests with in-memory fakes or Room in-memory**

Prefer a narrow fake `RewardDao` in the unit test (like other repository tests in this
repo). Cover: grant increments balance + ledger; duplicate `receiptKey` does not double;
spend fails when insufficient; daily chest once per day; session chest respects min
answers + chance + idempotent key; buy frame debits and owns; equip requires ownership.

- [ ] **Step 2: Run — EXPECT FAIL**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.data.repository.RewardRepositoryTest"
```

- [ ] **Step 3: Implement `RewardRepository`**

Critical transaction patterns:

```kotlin
suspend fun grantStars(...): Boolean = db.withTransaction {
    if (receiptKey != null && dao.ledgerExists(userId, receiptKey)) return@withTransaction false
    val bal = dao.balance(userId) ?: RewardStarBalanceEntity(userId, 0)
    dao.upsertBalance(bal.copy(balance = bal.balance + delta))
    dao.insertLedger(RewardStarLedgerEntity(userId = userId, delta = delta, source = source.name, receiptKey = receiptKey))
    true
}

suspend fun openDailyChest(userId: Long, epochDay: Int): ChestLoot? = db.withTransaction {
    val key = dailyChestClaimKey(epochDay)
    if (dao.insertClaim(RewardChestClaimEntity(userId, key)) == -1L) return@withTransaction null
    val loot = RewardEconomy.rollDailyChest(Random.Default)
    applyLoot(userId, loot, StarSource.DAILY_CHEST, receiptKey = "loot:$key")
    loot
}
```

`applyLoot` grants stars (with receipt), adds boost if present, inserts owned flair if
frame/title key present.

Session chest:

```kotlin
if (answerCount < RewardEconomy.SESSION_CHEST_MIN_ANSWERS) return null
if (random.nextInt(100) >= RewardEconomy.SESSION_CHEST_CHANCE_PERCENT) {
    // still insert a negative claim? No — only claim when actually opening.
    // Use a separate "rolled miss" receipt? YAGNI: only insert claim when loot granted.
    // Problem: rerun would re-roll. Fix: always insert claim key first; on miss store empty loot.
}
```

**Required behavior:** insert claim first; if insert ignored → return null; else roll;
if miss chance, grant `ChestLoot(stars = 0)` still counts as opened (or grant 1 star
consolation). Prefer consolation `ChestLoot(stars = 1)` when chance fails so kids always
get something when the chest UI appears — **UI only shows chest when repository says to
offer**. Simpler approach for v1:

- ViewModel offers session chest UI only when `answerCount >= MIN` and a random roll in
  the VM passes chance **before** calling open — **bad** (not idempotent).
- Better: `openSessionChest` always claims once; inside, if chance fails grant
  `ChestLoot(stars = RewardEconomy.starsForSessionBonus())` minimum; if chance succeeds
  use `rollSessionChest`. Always returns loot on first claim, null on duplicate.

- [ ] **Step 4: Tests PASS**

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/repository/RewardRepository.kt \
  app/src/test/java/com/vocablearn/data/repository/RewardRepositoryTest.kt
git commit -m "$(cat <<'EOF'
feat(reward): add RewardRepository for stars, chests, boosts, flair

EOF
)"
```

---

### Task 4: Wire Stars + XP boost into review grading; streak shield into touchStreak

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt`
- Modify: `app/src/main/java/com/vocablearn/data/repository/UserRepository.kt`
- Modify: `app/src/test/java/com/vocablearn/data/repository/ReviewRepositoryTest.kt` (or create focused tests)
- Create/Modify: `app/src/test/java/com/vocablearn/data/repository/UserRepositoryStreakShieldTest.kt`

**Interfaces:**
- Consumes: `RewardRepository`, `BoostRules`
- `ReviewRepository` constructor gains `RewardRepository`
- Session arming: practice ViewModels call `rewardRepo.tryConsumeBoost(XP_BOOST)` at session
  start and pass `xpBoostActive: Boolean` into grading — **or** store armed flag in
  `RewardRepository` (`armXpBoost(userId)` / `isXpBoostArmed` / `clearXpBoostArm` using
  DataStore or a `reward_boost_inventory` row `XP_BOOST_ARMED` count 0/1).

**Recommended arming (Room, multi-user safe):**
- `suspend fun armXpBoostForSession(userId): Boolean` — consumes one `XP_BOOST` and sets
  equipped-arm row via ledger receipt `xp-arm:$sessionKey` **or** a dedicated
  `RewardSessionArmEntity(userId, xpBoostActive: Boolean)`.
- YAGNI: add nullable column on nothing — use in-memory only in ViewModel for v1:
  consume boost at session start in VM; pass `xpBoostActive` into `submitReview`.
  Crash mid-session loses the boost (document as ponytail).

Plan choice: **ViewModel-held `xpBoostActive`** after `tryConsumeBoost` at session start.

- [ ] **Step 1: Failing tests**

```kotlin
@Test
fun `touchStreak gap with shield preserves streak and reports consumed`() {
    // arrange user lastStreakDay = today-2, streakDays = 5, shield count 1
    // act touchStreak with shield consumer
    // assert streakDays == 5, lastStreakDay == today, shield == 0
}

@Test
fun `submitReview grants stars on correct and applies xp multiplier when boosted`() {
    // assert Stars ledger + XP == BoostRules.applyXpBoost(base, true)
}
```

- [ ] **Step 2: Run — EXPECT FAIL**

- [ ] **Step 3: Implement**

`UserRepository.touchStreak`:

```kotlin
suspend fun touchStreak(
    userId: Long,
    todayDay: Int = todayEpochDay(),
    tryConsumeStreakShield: suspend () -> Boolean = { false },
): Int {
    val u = userDao.byId(userId) ?: return 0
    if (u.lastStreakDay == todayDay) return u.streakDays
    val newStreak = when {
        u.lastStreakDay == todayDay - 1 -> u.streakDays + 1
        u.lastStreakDay < todayDay - 1 && tryConsumeStreakShield() -> u.streakDays
        else -> 1
    }
    userDao.setStreak(userId, newStreak, todayDay)
    return newStreak
}
```

`ReviewRepository.settleRoomSessionRewards` / `finishSession` path:

```kotlin
val streak = userRepo.touchStreak(userId) {
    rewardRepo.tryConsumeBoost(userId, BoostType.STREAK_SHIELD)
}
```

`submitReviewInTransaction` — add param `xpBoostActive: Boolean = false`:

```kotlin
val base = Xp.forGrade(grade, isNew)
val xp = BoostRules.applyXpBoost(base, xpBoostActive)
userRepo.addXp(userId, xp)
if (grade.correct) {
    rewardRepo.grantStars(
        userId,
        RewardEconomy.starsForCorrectAnswer(),
        StarSource.REVIEW_CORRECT,
        receiptKey = null, // many per session; ledger without receipt is fine
    )
}
```

Also grant session star bonus once in `settleRoomSessionRewards` with receipt
`session-stars:$completionKey` when key present.

Public `submitReview` must thread `xpBoostActive` from callers (Learn/Review/Trail).

Hint token: add `RewardRepository` usage from practice ViewModels later in Task 6 —
for this task, only ensure `tryConsumeBoost(HINT_TOKEN)` exists (already Task 3).

- [ ] **Step 4: Tests PASS**

- [ ] **Step 5: Commit**

```bash
git commit -m "$(cat <<'EOF'
feat(reward): grant Stars on reviews and honor XP/streak boosts

EOF
)"
```

---

### Task 5: Backup / restore includes reward tables (version 6)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/backup/BackupRepository.kt`
- Modify: related backup validator + tests under `app/src/test` / `androidTest`

**Interfaces:**
- Bump `BackupSnapshot.version` default to `6`
- Add lists for all six reward entity types
- Export/import in FK-safe order; wipe includes new tables
- Validator: `version in 1..6`; reward lists required when version >= 6 (empty allowed)

- [ ] **Step 1: Extend backup unit/instrumentation tests for v6 round-trip of star balance**
- [ ] **Step 2: EXPECT FAIL**
- [ ] **Step 3: Implement export/restore fields**
- [ ] **Step 4: PASS**
- [ ] **Step 5: Commit**

```bash
git commit -m "$(cat <<'EOF'
feat(reward): include reward tables in backup snapshot v6

EOF
)"
```

---

### Task 6: Rewards Shop/Closet UI + navigation

**Files:**
- Create: `app/src/main/java/com/vocablearn/ui/rewards/RewardsViewModel.kt`
- Create: `app/src/main/java/com/vocablearn/ui/rewards/RewardsScreen.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/navigation/Routes.kt` — add `Rewards`
- Modify: `app/src/main/java/com/vocablearn/ui/NavGraph.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/profile/ProfileScreen.kt` — row to open Rewards + show equipped frame/title
- Create: `app/src/test/java/com/vocablearn/ui/rewards/RewardsViewModelTest.kt`

**Interfaces:**
- `Route.Rewards.path = "rewards"`
- `RewardsUiState(balance, boosts, ownedKeys, equippedFrame, equippedTitle, message?)`
- Actions: `buyBoost`, `buyFrame`, `buyTitle`, `equipFrame`, `equipTitle`

- [ ] **Step 1: ViewModel unit tests for buy/equip state updates (fake repo)**
- [ ] **Step 2: EXPECT FAIL**
- [ ] **Step 3: Implement screen** — single scroll column, `widthIn(max = 720.dp)`, sections:
  Balance, Boost packs, Frames, Titles. Boost cards include subtitle:
  `"Doesn't change how words are scheduled."`
- [ ] **Step 4: `./gradlew :app:assembleDebug` + unit tests PASS
- [ ] **Step 5: Commit**

```bash
git commit -m "$(cat <<'EOF'
feat(reward): add Rewards shop/closet screen from Profile

EOF
)"
```

---

### Task 7: Home Daily Chest + session chest + practice boost UX

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeScreen.kt`
- Create: `app/src/main/java/com/vocablearn/ui/components/DailyChestCard.kt` (or inline)
- Modify: `app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt`
- Modify: practice question UI for Hint button
- Modify: session DONE UI in Learn/Review screens for chest + stars earned
- Tests: `HomeViewModelTest` (create/extend), Learn/Review ViewModel tests as needed

**Behavior:**
1. Home `load`: if daily chest not claimed → `dailyChestAvailable = true`
2. `openDailyChest()` → repository; emit loot for dialog + confetti
3. Learn/Review session start: optional dialog/banner “Use XP Boost?” if count > 0;
   on Yes → `tryConsumeBoost(XP_BOOST)` and set `xpBoostActive = true` for submits
4. Hint: if `HINT_TOKEN` count > 0 and question is multiple-choice / cloze, show Hint;
   on use → consume and reveal correct option or fill (mode-specific). Typed recall:
   reveal first letter only (ponytail).
5. On `finishSession` success: call `openSessionChest(userId, completionKey, answerCount)`;
   if loot != null show chest on DONE

- [ ] **Step 1: Failing ViewModel tests for daily chest availability + open**
- [ ] **Step 2: EXPECT FAIL**
- [ ] **Step 3: Implement UI hooks**
- [ ] **Step 4: Unit tests PASS + `./gradlew :app:assembleDebug`**
- [ ] **Step 5: Commit**

```bash
git commit -m "$(cat <<'EOF'
feat(reward): wire daily/session chests and in-session boosts

EOF
)"
```

---

### Task 8: Verification gate

**Files:** none new

- [ ] **Step 1: Run unit tests**

```bash
./gradlew :app:testDebugUnitTest
```

Expected: PASS (or only pre-existing failures unrelated to reward — investigate if new).

- [ ] **Step 2: Assemble**

```bash
./gradlew :app:assembleDebug
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Manual success checklist (document in commit message / PR later)**

1. Earn Stars from a short review session  
2. Open Daily Chest on Home  
3. Buy + equip a frame in Rewards  
4. Use XP Boost or Hint once  
5. Confirm a word’s `dueAt` matches non-boosted SM-2 for the same grade (spot-check)

- [ ] **Step 4: Final commit only if verification fixes were needed**

---

## Self-review (plan vs spec)

| Spec item | Task |
|-----------|------|
| Stars from play + session | 1, 3, 4 |
| Daily + Session chests | 3, 7 |
| Frames + titles shop/equip | 1, 3, 6 |
| XP / Hint / Streak shield | 1, 3, 4, 7 |
| SM-2 untouched | 4 (boost only XP/streak calendar) |
| Multi-user scoping | 2–3 (userId keys) |
| Backup full-replace | 5 |
| Family Progress flair | Deferred (WIP on main) — Profile only |
| Quest/Isles star bonuses | Optional hook in Task 4/7 if trivial; else ponytail follow-up |

**Placeholder scan:** none intentional — loot numbers are concrete in Task 1.  
**Type consistency:** `BoostType`, `ChestLoot`, `StarSource`, claim key helpers shared across tasks 1–7.
