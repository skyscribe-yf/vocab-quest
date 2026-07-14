# Daily Quests — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task.
> Steps use checkbox (`- [ ]`) syntax for tracking. Load the relevant Android skills
> before each area: `android-local-persistence-datastore` (SettingsManager),
> `android-room-database` (DAO queries), `android-viewmodel` (Home/Review/Learn),
> `compose-ui` + `android-material3-design-system` (QuestCard). See the design spec:
> `docs/superpowers/specs/2026-07-08-daily-quests-design.md`.

**Goal:** Give each learner 3 rotating daily quests (deterministic per day, slot 0 always
an easy "sure-win"), auto-completed with a celebration and a combo-chest bonus for
finishing all three. Progress is derived from the existing `review_log`; only tiny claim
stamps live in DataStore.

**Architecture:** Pure domain (`domain/quest/*`, `Xp.QUEST_*`), query-only DAO additions,
a `QuestRepository`, DataStore claim stamps, and Compose UI on Home + the session DONE
screens. No new dependencies. No Room schema change. TDD-first on the domain layer.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room, DataStore, JUnit 4.

**Key constraint:** the DB uses `fallbackToDestructiveMigration()`, so **do not add a Room
entity/table** — it would wipe every learner's progress. All quest state is derived +
DataStore, exactly like the daily-goal bonus.

---

### Task 1: Quest domain model + progress (TDD)

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/quest/DailyQuestTest.kt`
- Create: `app/src/main/java/com/vocablearn/domain/quest/DailyQuest.kt`

- [ ] **Step 1: Write the failing tests**

```kotlin
package com.vocablearn.domain.quest

import org.junit.Assert.*
import org.junit.Test

class DailyQuestTest {

    private fun quest(target: Int) = DailyQuest(
        slot = 0, type = QuestType.REVIEW_COUNT, title = "Practice", emoji = "⚔️",
        target = target, xpReward = 15L,
    )

    @Test
    fun `fraction is partial and not complete below target`() {
        val p = QuestProgress(quest(target = 10), done = 3)
        assertEquals(0.3f, p.fraction, 0.001f)
        assertFalse(p.complete)
    }

    @Test
    fun `fraction caps at 1 and complete when at or over target`() {
        val exact = QuestProgress(quest(target = 10), done = 10)
        assertEquals(1f, exact.fraction, 0.001f)
        assertTrue(exact.complete)

        val over = QuestProgress(quest(target = 10), done = 14)
        assertEquals(1f, over.fraction, 0.001f)
        assertTrue(over.complete)
    }

    @Test
    fun `zero target is complete with fraction 1`() {
        val p = QuestProgress(quest(target = 0), done = 0)
        assertTrue(p.complete)
        assertEquals(1f, p.fraction, 0.001f)
    }
}
```

- [ ] **Step 2: Run tests — EXPECT FAILURE (types not defined)**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.quest.DailyQuestTest"
```
Expected: FAIL — `DailyQuest` / `QuestProgress` unresolved.

- [ ] **Step 3: Create the model**

```kotlin
package com.vocablearn.domain.quest

/** Kinds of quest measurable from the existing review log. */
enum class QuestType { REVIEW_COUNT, CORRECT_COUNT, NEW_WORDS, DECK_FOCUS }

/** One generated quest for a given day. Pure data — no Android imports. */
data class DailyQuest(
    val slot: Int,
    val type: QuestType,
    val title: String,
    val emoji: String,
    val target: Int,
    val xpReward: Long,
    val deckId: Long? = null,
)

/** A quest paired with today's measured progress. */
data class QuestProgress(val quest: DailyQuest, val done: Int) {
    val fraction: Float =
        if (quest.target <= 0) 1f else (done.toFloat() / quest.target).coerceIn(0f, 1f)
    val complete: Boolean = done >= quest.target
}

/** Snapshot of today's measurable activity, fed to the pure evaluator. */
data class DailyStats(
    val reviews: Int,
    val correct: Int,
    val newWords: Int,
    val perDeckReviews: Map<Long, Int>,
)

/** Minimal deck reference the generator needs. */
data class DeckRef(val id: Long, val name: String)
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.quest.DailyQuestTest"
```
Expected: All tests PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/quest/DailyQuest.kt \
        app/src/test/java/com/vocablearn/domain/quest/DailyQuestTest.kt
git commit -m "feat: add daily-quest domain model + progress (TDD)"
```

---

### Task 2: Quest generator + evaluator (TDD)

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/quest/DailyQuestGeneratorTest.kt`
- Create: `app/src/main/java/com/vocablearn/domain/quest/DailyQuestGenerator.kt`

- [ ] **Step 1: Write the failing tests**

```kotlin
package com.vocablearn.domain.quest

import org.junit.Assert.*
import org.junit.Test

class DailyQuestGeneratorTest {

    private val decks = listOf(DeckRef(1L, "Science"), DeckRef(2L, "Daily Life"))

    private fun seed(day: Int, user: Long) = day * 31L + user

    @Test
    fun `generate is deterministic for the same seed`() {
        val a = DailyQuestGenerator.generate(seed(100, 1L), dailyGoal = 10, decks = decks)
        val b = DailyQuestGenerator.generate(seed(100, 1L), dailyGoal = 10, decks = decks)
        assertEquals(a, b)
    }

    @Test
    fun `different day or user yields a different lineup`() {
        val base = DailyQuestGenerator.generate(seed(100, 1L), 10, decks)
        val otherDay = DailyQuestGenerator.generate(seed(101, 1L), 10, decks)
        val otherUser = DailyQuestGenerator.generate(seed(100, 2L), 10, decks)
        assertNotEquals(base, otherDay)
        assertNotEquals(base, otherUser)
    }

    @Test
    fun `always exactly three quests`() {
        assertEquals(3, DailyQuestGenerator.generate(seed(7, 1L), 10, decks).size)
    }

    @Test
    fun `slot 0 is always the review-count sure-win`() {
        repeat(20) { d ->
            val q = DailyQuestGenerator.generate(seed(d, 1L), 10, decks)
            assertEquals(0, q[0].slot)
            assertEquals(QuestType.REVIEW_COUNT, q[0].type)
            assertTrue(q[0].target <= 10) // sure-win: at most the daily goal
            assertTrue(q[0].target >= 3)
        }
    }

    @Test
    fun `no duplicate quest types across slots`() {
        repeat(20) { d ->
            val types = DailyQuestGenerator.generate(seed(d, 1L), 10, decks).map { it.type }
            assertEquals(types.size, types.toSet().size)
        }
    }

    @Test
    fun `sure-win target scales with the daily goal`() {
        assertEquals(3, DailyQuestGenerator.generate(seed(1, 1L), 5, decks)[0].target)   // max(3, 5/2)
        assertEquals(5, DailyQuestGenerator.generate(seed(1, 1L), 10, decks)[0].target)  // max(3, 10/2)
        assertEquals(10, DailyQuestGenerator.generate(seed(1, 1L), 20, decks)[0].target) // max(3, 20/2)
    }

    @Test
    fun `deck-focus is excluded when there are no decks`() {
        repeat(20) { d ->
            val q = DailyQuestGenerator.generate(seed(d, 1L), 10, decks = emptyList())
            assertTrue(q.none { it.type == QuestType.DECK_FOCUS })
        }
    }

    @Test
    fun `deck-focus quest carries a valid deckId when present`() {
        repeat(40) { d ->
            val deckQuest = DailyQuestGenerator
                .generate(seed(d, 1L), 10, decks)
                .firstOrNull { it.type == QuestType.DECK_FOCUS }
            if (deckQuest != null) assertTrue(decks.any { it.id == deckQuest.deckId })
        }
    }

    @Test
    fun `evaluate maps done from stats including per-deck`() {
        val quests = DailyQuestGenerator.generate(seed(3, 1L), 10, decks)
        val stats = DailyStats(
            reviews = 4, correct = 2, newWords = 1,
            perDeckReviews = mapOf(1L to 5, 2L to 1),
        )
        val progress = DailyQuestGenerator.evaluate(quests, stats)
        assertEquals(quests.size, progress.size)
        progress.forEach { p ->
            val expected = when (p.quest.type) {
                QuestType.REVIEW_COUNT -> 4
                QuestType.CORRECT_COUNT -> 2
                QuestType.NEW_WORDS -> 1
                QuestType.DECK_FOCUS -> stats.perDeckReviews[p.quest.deckId] ?: 0
            }
            assertEquals(expected, p.done)
        }
    }
}
```

- [ ] **Step 2: Run tests — EXPECT FAILURE (generator not defined)**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.quest.DailyQuestGeneratorTest"
```
Expected: FAIL — `DailyQuestGenerator` unresolved.

- [ ] **Step 3: Create the generator**

```kotlin
package com.vocablearn.domain.quest

import com.vocablearn.domain.Xp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

object DailyQuestGenerator {
    const val COUNT = 3

    /** Deterministic lineup: same (day, user) seed → identical quests all day. */
    fun generate(seed: Long, dailyGoal: Int, decks: List<DeckRef>): List<DailyQuest> {
        val rng = Random(seed)

        val sureWin = DailyQuest(
            slot = 0,
            type = QuestType.REVIEW_COUNT,
            title = "Practice ${max(3, dailyGoal / 2)} words",
            emoji = "⚔️",
            target = max(3, dailyGoal / 2),
            xpReward = Xp.QUEST_COMPLETE,
        )

        // Pool for slots 1..2 (REVIEW_COUNT is reserved for the sure-win).
        val pool = buildList {
            add(QuestType.CORRECT_COUNT)
            add(QuestType.NEW_WORDS)
            if (decks.isNotEmpty()) add(QuestType.DECK_FOCUS)
        }.shuffled(rng)

        val rest = pool.take(COUNT - 1).mapIndexed { i, type ->
            buildQuest(slot = i + 1, type = type, dailyGoal = dailyGoal, decks = decks, rng = rng)
        }
        return listOf(sureWin) + rest
    }

    private fun buildQuest(slot: Int, type: QuestType, dailyGoal: Int, decks: List<DeckRef>, rng: Random): DailyQuest =
        when (type) {
            QuestType.CORRECT_COUNT -> {
                val target = max(3, (dailyGoal * 0.6).roundToInt())
                DailyQuest(slot, type, "Get $target answers right", "🎯", target, Xp.QUEST_COMPLETE)
            }
            QuestType.NEW_WORDS ->
                DailyQuest(slot, type, "Learn 3 new words", "🌱", 3, Xp.QUEST_COMPLETE)
            QuestType.DECK_FOCUS -> {
                val deck = decks[rng.nextInt(decks.size)]
                DailyQuest(slot, type, "Practice 5 from ${deck.name}", "📚", 5, Xp.QUEST_COMPLETE, deckId = deck.id)
            }
            QuestType.REVIEW_COUNT -> // not reached (reserved for sure-win)
                DailyQuest(slot, type, "Practice $dailyGoal words", "⚔️", dailyGoal, Xp.QUEST_COMPLETE)
        }

    /** Pure: pair each quest with measured progress from [stats]. */
    fun evaluate(quests: List<DailyQuest>, stats: DailyStats): List<QuestProgress> =
        quests.map { q ->
            val done = when (q.type) {
                QuestType.REVIEW_COUNT -> stats.reviews
                QuestType.CORRECT_COUNT -> stats.correct
                QuestType.NEW_WORDS -> stats.newWords
                QuestType.DECK_FOCUS -> stats.perDeckReviews[q.deckId] ?: 0
            }
            QuestProgress(q, done)
        }
}
```

> Note: `generate` references `Xp.QUEST_COMPLETE`, added in Task 3. If implementing
> strictly test-first, either do Task 3 first or temporarily inline `15L` and swap it.
> Recommended order: **Task 3 before Task 2's Step 3.**

- [ ] **Step 4: Run tests to verify they pass**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.quest.DailyQuestGeneratorTest"
```
Expected: All tests PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/quest/DailyQuestGenerator.kt \
        app/src/test/java/com/vocablearn/domain/quest/DailyQuestGeneratorTest.kt
git commit -m "feat: add deterministic daily-quest generator + evaluator (TDD)"
```

---

### Task 3: XP constants

**Files:**
- Modify: `app/src/main/java/com/vocablearn/domain/Sm2.kt`
- Modify: `app/src/test/java/com/vocablearn/domain/XpTest.kt`

- [ ] **Step 1: Add constants to the `Xp` object**

In `Sm2.kt`, inside `object Xp`, next to the other bonuses:
```kotlin
const val QUEST_COMPLETE = 15L
const val QUEST_COMBO = 30L
```

- [ ] **Step 2: Add test cases to `XpTest.kt`**

```kotlin
    @Test
    fun `quest complete is 15 XP`() {
        assertEquals(15L, Xp.QUEST_COMPLETE)
    }

    @Test
    fun `quest combo is 30 XP`() {
        assertEquals(30L, Xp.QUEST_COMBO)
    }
```

- [ ] **Step 3: Run tests**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.XpTest"
```
Expected: All tests PASS.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/Sm2.kt \
        app/src/test/java/com/vocablearn/domain/XpTest.kt
git commit -m "feat: add QUEST_COMPLETE and QUEST_COMBO to XP economy"
```

---

### Task 4: SettingsManager — quest claim stamps

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/SettingsManager.kt`

Mirror the existing `tryClaimGoalBonus` pattern (day + mask + combo day).

- [ ] **Step 1: Add keys + claim helpers**

```kotlin
    private fun questClaimDayKey(userId: Long) = intPreferencesKey("quest_claim_day_$userId")
    private fun questClaimMaskKey(userId: Long) = intPreferencesKey("quest_claim_mask_$userId")
    private fun questComboDayKey(userId: Long)  = intPreferencesKey("quest_combo_day_$userId")

    /** Bits claimed today; 0 if the stored day isn't today (auto-resets each day). */
    suspend fun questClaimMaskToday(
        userId: Long,
        today: Int = UserRepository.todayEpochDay(),
    ): Int {
        val prefs = context.settingsStore.data.first()
        val day = prefs[questClaimDayKey(userId)] ?: -1
        return if (day == today) prefs[questClaimMaskKey(userId)] ?: 0 else 0
    }

    /** Claim quest [slot] once today. Returns true only on the first claim. */
    suspend fun tryClaimQuest(
        userId: Long,
        slot: Int,
        today: Int = UserRepository.todayEpochDay(),
    ): Boolean {
        val bit = 1 shl slot
        var claimed = false
        context.settingsStore.edit { prefs ->
            val day = prefs[questClaimDayKey(userId)] ?: -1
            val mask = if (day == today) prefs[questClaimMaskKey(userId)] ?: 0 else 0
            if (mask and bit == 0) {
                prefs[questClaimDayKey(userId)] = today
                prefs[questClaimMaskKey(userId)] = mask or bit
                claimed = true
            }
        }
        return claimed
    }

    /** Claim the all-3 combo once today. Returns true only on the first claim. */
    suspend fun tryClaimQuestCombo(
        userId: Long,
        today: Int = UserRepository.todayEpochDay(),
    ): Boolean {
        val already = context.settingsStore.data.first()[questComboDayKey(userId)] ?: -1
        if (already == today) return false
        context.settingsStore.edit { it[questComboDayKey(userId)] = today }
        return true
    }
```

Add `import com.vocablearn.data.repository.UserRepository` if not already present.

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/SettingsManager.kt
git commit -m "feat: add per-day quest claim stamps to SettingsManager"
```

---

### Task 5: DAO queries — per-deck + new-words today (queries only)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/local/Daos.kt`

No entity/schema change — only new `@Query` methods on `ReviewLogDao`.

- [ ] **Step 1: Add an aggregate row + queries**

Near `DayCount`, add:
```kotlin
/** Aggregate row: a deck id and a review count. */
data class DeckCount(val deckId: Long, val cnt: Int)
```

Inside `ReviewLogDao`:
```kotlin
    /** Reviews since [since], grouped by the reviewed word's deck. */
    @Query(
        """SELECT w.deckId AS deckId, COUNT(*) AS cnt
           FROM review_log r INNER JOIN words w ON w.id = r.wordId
           WHERE r.userId = :userId AND r.reviewedAt >= :since
           GROUP BY w.deckId"""
    )
    suspend fun perDeckCountSince(userId: Long, since: Long): List<DeckCount>

    /** Distinct words whose first-ever review for this user is on/after [since]. */
    @Query(
        """SELECT COUNT(*) FROM (
             SELECT wordId, MIN(reviewedAt) AS firstAt
             FROM review_log WHERE userId = :userId
             GROUP BY wordId
           ) WHERE firstAt >= :since"""
    )
    suspend fun newWordsSince(userId: Long, since: Long): Int
```

- [ ] **Step 2: Build to verify compilation (Room codegen validates the SQL)**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/local/Daos.kt
git commit -m "feat: add per-deck + new-words-today review-log queries"
```

---

### Task 6: QuestRepository

**Files:**
- Create: `app/src/main/java/com/vocablearn/data/repository/QuestRepository.kt`
- Modify: `app/src/main/java/com/vocablearn/di/AppModule.kt`

- [ ] **Step 1: Create the repository**

```kotlin
package com.vocablearn.data.repository

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.WordDao
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.DailyQuestGenerator
import com.vocablearn.domain.quest.DailyStats
import com.vocablearn.domain.quest.DeckRef
import com.vocablearn.domain.quest.QuestProgress
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/** Result of claiming quest rewards at a session checkpoint. */
data class QuestClaim(val xp: Long, val completed: List<DailyQuest>, val comboMet: Boolean)

@Singleton
class QuestRepository @Inject constructor(
    private val reviewLogDao: ReviewLogDao,
    private val deckDao: DeckDao,
    private val wordDao: WordDao,
    private val settings: SettingsManager,
) {
    /** Today's quests paired with live progress for [userId]. */
    suspend fun todayQuests(userId: Long): List<QuestProgress> {
        val quests = DailyQuestGenerator.generate(
            seed = seed(userId),
            dailyGoal = settings.dailyGoalNow(userId),
            decks = decks(),
        )
        return DailyQuestGenerator.evaluate(quests, statsToday(userId))
    }

    /**
     * Award XP for any newly completed quests + the all-3 combo, once per day.
     * Call from ReviewRepository.finishSession.
     */
    suspend fun claimCompleted(userId: Long): QuestClaim {
        val today = UserRepository.todayEpochDay()
        val progress = todayQuests(userId)
        var xp = 0L
        val completed = mutableListOf<DailyQuest>()
        for (p in progress) {
            if (p.complete && settings.tryClaimQuest(userId, p.quest.slot, today)) {
                xp += p.quest.xpReward
                completed += p.quest
            }
        }
        var comboMet = false
        if (progress.isNotEmpty() && progress.all { it.complete } &&
            settings.tryClaimQuestCombo(userId, today)
        ) {
            xp += com.vocablearn.domain.Xp.QUEST_COMBO
            comboMet = true
        }
        return QuestClaim(xp, completed, comboMet)
    }

    private suspend fun decks(): List<DeckRef> =
        deckDao.observeAll().let { /* one-shot */ it }.let { emptyList<DeckRef>() }
            .ifEmpty { fetchDecks() }

    private suspend fun fetchDecks(): List<DeckRef> =
        // DeckDao exposes observeAll(); add a one-shot allNow() query, or reuse a snapshot.
        deckSnapshot()

    private suspend fun deckSnapshot(): List<DeckRef> = emptyList() // replaced in Step 2

    private suspend fun statsToday(userId: Long): DailyStats {
        val since = startOfTodayMs()
        return DailyStats(
            reviews = reviewLogDao.countSince(userId, since),
            correct = reviewLogDao.correctSince(userId, since),
            newWords = reviewLogDao.newWordsSince(userId, since),
            perDeckReviews = reviewLogDao.perDeckCountSince(userId, since)
                .associate { it.deckId to it.cnt },
        )
    }

    private fun seed(userId: Long): Long = UserRepository.todayEpochDay() * 31L + userId

    private fun startOfTodayMs(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
```

- [ ] **Step 2: Add a one-shot deck query and simplify `decks()`**

The stubbed `decks()`/`deckSnapshot()` above are placeholders. In `Daos.kt`, add a
one-shot query to `DeckDao`:
```kotlin
    @Query("SELECT * FROM decks ORDER BY name ASC") suspend fun allNow(): List<DeckEntity>
```
Then replace the `decks()`/`fetchDecks()`/`deckSnapshot()` helpers in `QuestRepository`
with a single method:
```kotlin
    private suspend fun decks(): List<DeckRef> =
        deckDao.allNow().map { DeckRef(it.id, it.name) }
```
(remove the placeholder helpers and the unused `wordDao` if it ends up unused).

- [ ] **Step 3: Provide it in Hilt**

In `di/AppModule.kt`, add a provider (or rely on `@Inject` constructor + `@Singleton` —
if the module provides DAOs, ensure `DeckDao` is available; it already is). If AppModule
uses explicit providers, add:
```kotlin
    @Provides @Singleton
    fun provideQuestRepository(
        reviewLogDao: ReviewLogDao,
        deckDao: DeckDao,
        wordDao: WordDao,
        settings: SettingsManager,
    ): QuestRepository = QuestRepository(reviewLogDao, deckDao, wordDao, settings)
```
> Check how existing repositories (e.g. `ReviewRepository`) are provided and match that
> style — several repos rely on constructor injection alone.

- [ ] **Step 4: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/repository/QuestRepository.kt \
        app/src/main/java/com/vocablearn/data/local/Daos.kt \
        app/src/main/java/com/vocablearn/di/AppModule.kt
git commit -m "feat: add QuestRepository composing generator + live stats"
```

---

### Task 7: Claim quests in finishSession

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt`

- [ ] **Step 1: Inject QuestRepository and extend SessionResult**

Add the constructor dependency:
```kotlin
    private val questRepo: QuestRepository,
```

Extend the result type:
```kotlin
data class SessionResult(
    val bonusXp: Long,
    val unlockedBadge: Badge?,
    val dailyGoalMet: Boolean = false,
    val completedQuests: List<com.vocablearn.domain.quest.DailyQuest> = emptyList(),
    val questComboMet: Boolean = false,
)
```

- [ ] **Step 2: Claim after the daily-goal block in `finishSession`**

Before the final `if (bonus > 0) userRepo.addXp(...)`:
```kotlin
    val questClaim = questRepo.claimCompleted(userId)
    bonus += questClaim.xp
```
And include the quest fields in the returned `SessionResult`:
```kotlin
    if (bonus > 0) userRepo.addXp(userId, bonus)
    return SessionResult(
        bonusXp = bonus,
        unlockedBadge = badge,
        dailyGoalMet = goalMet,
        completedQuests = questClaim.completed,
        questComboMet = questClaim.comboMet,
    )
```

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL (ViewModels still compile — new fields default; wired in Task 9).

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt
git commit -m "feat: claim daily-quest rewards in finishSession"
```

---

### Task 8: Today's Quests card + Home wiring

**Files:**
- Create: `app/src/main/java/com/vocablearn/ui/components/QuestCard.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeScreen.kt`

- [ ] **Step 1: Create `QuestCard`**

A `Card` titled "Today's Quests" containing three rows. Each row: `emoji + quest.title`,
a `LinearProgressIndicator`/mini bar for `progress.fraction` with a `"$done / $target"`
label, and a ✅ + tinted background when `complete`. Use `RewardPalette` colors and keep
`Modifier` the first optional param.

```kotlin
@Composable
fun QuestCard(quests: List<QuestProgress>, modifier: Modifier = Modifier) {
    if (quests.isEmpty()) return
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Today's Quests", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            quests.forEach { p -> QuestRow(p) }
        }
    }
}
```
Implement `QuestRow(progress)` privately in the same file (emoji, title, bar, done/target,
✅ when complete). Reuse existing bar styling patterns from `CommonComponents.kt`.

- [ ] **Step 2: Extend HomeUiState + load**

In `HomeViewModel.kt`, add to `HomeUiState`:
```kotlin
    val quests: List<com.vocablearn.domain.quest.QuestProgress> = emptyList(),
```
Inject `QuestRepository`, and in `load` set:
```kotlin
                    quests = questRepo.todayQuests(userId),
```

- [ ] **Step 3: Place the card on HomeScreen**

In `HomeScreen.kt`, add below the "Recommended next" card:
```kotlin
com.vocablearn.ui.components.QuestCard(quests = state.quests)
```

- [ ] **Step 4: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/components/QuestCard.kt \
        app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt \
        app/src/main/java/com/vocablearn/ui/home/HomeScreen.kt
git commit -m "feat: add Today's Quests card to Home"
```

---

### Task 9: Surface quest completion on session DONE screens

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt`

- [ ] **Step 1: Append quest lines in `ReviewViewModel.finishAll`**

Inside the `buildString` block that assembles `finishedMessage`, after the goal line:
```kotlin
            result.completedQuests.forEach {
                append("\n⚔️ Quest done: ${it.title}! +${it.xpReward} XP")
            }
            if (result.questComboMet) {
                append("\n🏆 All quests complete! +${com.vocablearn.domain.Xp.QUEST_COMBO} XP")
            }
```

- [ ] **Step 2: Same addition in `LearnViewModel.finishAll`**

- [ ] **Step 3: Trigger confetti on combo (reuse)**

Where the existing one-shot celebration event is emitted (level-up / goal-met), also emit
it when `result.questComboMet` is true so `ConfettiOverlay` fires. Match the existing
event mechanism — no new animation.

- [ ] **Step 4: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt \
        app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt
git commit -m "feat: surface quest + combo completion on session DONE screens"
```

---

### Task 10: Final verification

- [ ] **Step 1: Run all unit tests**

```bash
./gradlew :app:testDebugUnitTest
```
Expected: All PASS (Sm2Test, XpTest incl. QUEST_*, NextStepRecommenderTest, DailyGoalTest,
DailyQuestTest, DailyQuestGeneratorTest).

- [ ] **Step 2: Full debug build**

```bash
./gradlew :app:assembleDebug
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Manual smoke (device/emulator, optional but recommended)**

```bash
./gradlew :app:installDebug
```
Verify: Home shows three quests; slot 0 is the easy one; bars advance as you review;
completing a quest shows the "⚔️ Quest done" line and awards +15 XP once; finishing all
three shows "🏆 All quests complete!", awards +30 XP once, and fires confetti; the lineup
is stable across app restarts on the same day and different the next day; a second profile
gets an independent lineup.

- [ ] **Step 4: Final commit (if anything remains)**

```bash
git status
git add -A
git commit -m "feat: complete daily quests"
```

---

### File checklist

- `domain/quest/DailyQuest.kt` (NEW)
- `domain/quest/DailyQuestGenerator.kt` (NEW)
- `domain/Sm2.kt` (MODIFIED — `Xp.QUEST_COMPLETE` / `QUEST_COMBO`)
- `data/SettingsManager.kt` (MODIFIED — quest claim stamps)
- `data/local/Daos.kt` (MODIFIED — `perDeckCountSince`, `newWordsSince`, `DeckDao.allNow`, `DeckCount`)
- `data/repository/QuestRepository.kt` (NEW)
- `data/repository/ReviewRepository.kt` (MODIFIED — claim in finishSession; SessionResult fields)
- `di/AppModule.kt` (MODIFIED, if it uses explicit providers)
- `ui/components/QuestCard.kt` (NEW)
- `ui/home/HomeViewModel.kt` / `HomeScreen.kt` (MODIFIED)
- `ui/review/ReviewViewModel.kt` / `ui/learn/LearnViewModel.kt` (MODIFIED)
- `app/src/test/java/com/vocablearn/domain/quest/DailyQuestTest.kt` (NEW)
- `app/src/test/java/com/vocablearn/domain/quest/DailyQuestGeneratorTest.kt` (NEW)
- `app/src/test/java/com/vocablearn/domain/XpTest.kt` (MODIFIED)
