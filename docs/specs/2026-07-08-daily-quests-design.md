# Daily Quests — Design Spec

**Date:** 2026-07-08
**Target:** Vocab Quest v4 (recurring-engagement iteration)
**User:** Teen ESL learners (13-14), siblings sharing one device

## Overview

A **daily quest** system that layers rotating, bite-sized objectives on top of the
existing fixed daily goal to give learners a fresh reason to come back every day.

Each day every learner gets **3 quests**, chosen deterministically from a pool so the
lineup is stable all day and fresh tomorrow. Slot 1 is always an easy "sure-win" so a
kid can reliably land at least one victory. Quests **auto-complete** with a celebration
the moment their bar fills, and finishing all three lands a **combo chest** bonus.

The whole feature reuses the existing schema, the existing session checkpoint
(`ReviewRepository.finishSession`), and the existing celebration path (`ConfettiOverlay`
+ `finishedMessage`).

**No new dependencies. No Room schema change. No data-wipe risk.** Progress is *derived*
from the existing `review_log`, and only tiny per-day "claimed" stamps live in DataStore —
the same approach the daily-goal bonus already uses (`SettingsManager.tryClaimGoalBonus`).

---

## 1. Architecture & Layering

Respects the inward dependency flow `ui → domain → data`.

- `domain/quest/` — **pure Kotlin, no Android imports** (testable):
  - `DailyQuest.kt` — `QuestType` enum, `DailyQuest`, `QuestProgress`, `DailyStats`.
  - `DailyQuestGenerator.kt` — deterministic lineup + pure `evaluate(...)`.
- `domain/Sm2.kt` — add `Xp.QUEST_COMPLETE = 15L` and `Xp.QUEST_COMBO = 30L`. All XP
  math stays in the `Xp` object per the "forgetting curve is sacred" rule; no hand-rolled
  XP in a screen, repository, or generator.
- `data/SettingsManager.kt` — per-user quest claim state in the existing `settings`
  DataStore (day + 3-bit mask + combo day). No `UserEntity` column (would wipe the DB).
- `data/local/Daos.kt` — **query-only** additions to `ReviewLogDao` (no entity/schema
  change): per-deck counts today, new-words-today.
- `data/repository/QuestRepository.kt` — composes the generator with a `DailyStats`
  snapshot from the DAOs; owns the claim/award logic.
- `ui/components/QuestCard.kt` — the "Today's Quests" card.

**Multi-user rule:** everything is keyed by the active `userId`
(`SessionManager.currentUserId`); the quest seed and claim stamps are per-user, so
siblings on one device get independent lineups and progress.

**Why DataStore, not a Room table:** the DB is built with
`fallbackToDestructiveMigration()`, so adding a `quests` table would wipe every learner's
progress on the next update. Deriving progress + DataStore stamps avoids that entirely
and matches the daily-goal design.

---

## 2. Quest Model

### Quest types (only what `review_log` can measure)

`ReviewLogEntity` records `userId, wordId, reviewedAt, grade, correct`. Everything below
is derivable from it (some via a join to `words`):

| Type           | Copy                                   | `done` derived from                                   |
|----------------|----------------------------------------|-------------------------------------------------------|
| `REVIEW_COUNT` | "Practice N words today"               | `todayReviews` (grades since local midnight)          |
| `CORRECT_COUNT`| "Get N answers right today"            | `todayCorrect`                                        |
| `NEW_WORDS`    | "Learn N new words today"              | words whose *first-ever* review is today              |
| `DECK_FOCUS`   | "Practice N words from {deck}"         | `review_log ⨝ words` grouped by `deckId`, today       |

> Practice-mode-specific quests (e.g. "win a cloze round") are intentionally **out** —
> the review log doesn't record which `PracticeMode` was used, and adding it is a schema
> change. Deferred (see §7).

### Core types (`domain/quest/DailyQuest.kt`)

```kotlin
enum class QuestType { REVIEW_COUNT, CORRECT_COUNT, NEW_WORDS, DECK_FOCUS }

/** One generated quest for a given day. Pure data — no Android imports. */
data class DailyQuest(
    val slot: Int,               // 0..2; slot 0 is always the sure-win
    val type: QuestType,
    val title: String,
    val emoji: String,
    val target: Int,
    val xpReward: Long,
    val deckId: Long? = null,    // set for DECK_FOCUS
)

/** A quest paired with today's measured progress. */
data class QuestProgress(val quest: DailyQuest, val done: Int) {
    val fraction: Float = if (quest.target <= 0) 1f
                          else (done.toFloat() / quest.target).coerceIn(0f, 1f)
    val complete: Boolean = done >= quest.target
}

/** Snapshot of today's measurable activity, fed to the pure evaluator. */
data class DailyStats(
    val reviews: Int,
    val correct: Int,
    val newWords: Int,
    val perDeckReviews: Map<Long, Int>,
)
```

---

## 3. Generation & Evaluation (pure, deterministic)

### `DailyQuestGenerator`

```kotlin
object DailyQuestGenerator {
    const val COUNT = 3

    /** Deterministic lineup: same (day, user) → identical quests all day. */
    fun generate(seed: Long, dailyGoal: Int, decks: List<DeckRef>): List<DailyQuest>

    /** Pure: pair each quest with measured progress + detect all-complete. */
    fun evaluate(quests: List<DailyQuest>, stats: DailyStats): List<QuestProgress>
}

/** Minimal deck reference the generator needs (id + display name). */
data class DeckRef(val id: Long, val name: String)
```

- **Seed:** `seed = epochDay * 31L + userId`. Stable within a day, changes daily and
  per-user. Uses `kotlin.random.Random(seed)` for reproducible shuffling.
- **Slot 0 — sure-win:** always `REVIEW_COUNT` with `target = max(3, dailyGoal / 2)` and
  `xpReward = QUEST_COMPLETE`. Guarantees a reliable daily victory.
- **Slots 1–2:** drawn without replacement from the remaining pool
  (`CORRECT_COUNT`, `NEW_WORDS`, `DECK_FOCUS`). `DECK_FOCUS` only enters the pool when at
  least one deck exists; its `deckId`/name are picked from `decks` by the seeded RNG.
- **Target scaling** (off the learner's daily goal):
  - `REVIEW_COUNT` → `dailyGoal`
  - `CORRECT_COUNT` → `round(dailyGoal * 0.6)` (min 3)
  - `NEW_WORDS` → `3`
  - `DECK_FOCUS` → `5`
- **`evaluate`** maps each quest to its `done` from `DailyStats` (`DECK_FOCUS` reads
  `perDeckReviews[deckId]`), producing `QuestProgress`. `allComplete = progress.all { it.complete }`.

Determinism keeps the UI honest (no reshuffle on recomposition/app restart) and makes the
generator fully unit-testable without Android.

---

## 4. Persistence — claim stamps (DataStore only)

Added to `SettingsManager` (same `settings` DataStore, mirrors `tryClaimGoalBonus`):

```kotlin
private fun questClaimDayKey(userId: Long) = intPreferencesKey("quest_claim_day_$userId")
private fun questClaimMaskKey(userId: Long) = intPreferencesKey("quest_claim_mask_$userId")
private fun questComboDayKey(userId: Long)  = intPreferencesKey("quest_combo_day_$userId")

/** Bits already claimed today (0 if the stored day isn't today — auto-resets). */
suspend fun questClaimMaskToday(userId: Long, today: Int): Int

/** Claim slot [slot] once today. Returns true if newly claimed. */
suspend fun tryClaimQuest(userId: Long, slot: Int, today: Int): Boolean

/** Claim the all-3 combo once today. Returns true if newly claimed. */
suspend fun tryClaimQuestCombo(userId: Long, today: Int): Boolean
```

Because the mask is tied to `quest_claim_day` and treated as `0` whenever the stored day
≠ today, there is **no unbounded key growth** (three fixed keys per user) and the same
quest/combo can never be double-awarded.

> ponytail: quest *history* (a "quests hit" streak / calendar) would need real
> persistence — deliberately out of scope for v4 (see §7).

---

## 5. Rewards, Session Hook & UI

### XP (in `Xp`)

- `QUEST_COMPLETE = 15L` — once per quest when its bar fills.
- `QUEST_COMBO = 30L` — once per day when all three are done.

### Claim hook — `ReviewRepository.finishSession`

Same checkpoint that already awards the perfect-session, streak, and daily-goal bonuses:

1. Build today's `List<QuestProgress>` via `QuestRepository.todayQuests(userId)`.
2. For each `complete` quest not yet in the claim mask → `tryClaimQuest(...)` → add
   `Xp.QUEST_COMPLETE`, collect it into `completedQuests`.
3. If `allComplete` and `tryClaimQuestCombo(...)` → add `Xp.QUEST_COMBO`, set
   `questComboMet = true`.
4. Fold the total into `bonusXp`; extend the result:

```kotlin
data class SessionResult(
    val bonusXp: Long,
    val unlockedBadge: Badge?,
    val dailyGoalMet: Boolean = false,
    val completedQuests: List<DailyQuest> = emptyList(),
    val questComboMet: Boolean = false,
)
```

Auto-claim means completion is surfaced at session end (exactly like the daily-goal
bonus) — no extra taps for a child.

### Home surface — "Today's Quests" card

- New `QuestCard` placed below the "Recommended next" card on `HomeScreen`, using
  `RewardPalette`.
- Three rows: emoji + title, a mini progress bar (`done / target`), and a ✅ swap plus a
  subtle tinted background when complete.
- `HomeUiState` gains `quests: List<QuestProgress>`; `HomeViewModel.load()` reads them
  live from `QuestRepository` so the bars reflect the current review counts.

### Celebration (reuse only)

- `ReviewViewModel` / `LearnViewModel` append to the existing `finishedMessage`:
  `"⚔️ Quest done: {title}! +15 XP"` per completed quest, and
  `"🏆 All quests complete! +30 XP"` on combo.
- The combo re-triggers `ConfettiOverlay` — same mechanism as level-up / goal-met. No new
  animation code, no new navigation destination.

---

## 6. Files Changed

```
NEW:
  domain/quest/DailyQuest.kt
  domain/quest/DailyQuestGenerator.kt
  data/repository/QuestRepository.kt
  ui/components/QuestCard.kt
  app/src/test/java/com/vocablearn/domain/quest/DailyQuestGeneratorTest.kt
  app/src/test/java/com/vocablearn/domain/quest/DailyQuestTest.kt

MODIFIED:
  domain/Sm2.kt                         — Xp.QUEST_COMPLETE / QUEST_COMBO
  data/SettingsManager.kt               — quest claim day/mask/combo (DataStore)
  data/local/Daos.kt                    — perDeckCountSince, newWordsSince (queries only)
  data/repository/ReviewRepository.kt   — claim quests in finishSession; extend SessionResult
  di/AppModule.kt                       — provide QuestRepository
  ui/home/HomeViewModel.kt              — quests state
  ui/home/HomeScreen.kt                 — Today's Quests card
  ui/review/ReviewViewModel.kt          — surface completed quests in finishedMessage
  ui/learn/LearnViewModel.kt            — same
  app/src/test/java/com/vocablearn/domain/XpTest.kt
```

No new dependencies. No schema change. No new DB tables.

---

## 7. Explicitly Deferred

- Quest **history** / "quests-hit" streak / calendar heatmap (needs real persistence).
- Per-`PracticeMode` quests (needs mode logging in `review_log` = schema change).
- Weekly / "epic" multi-day quests.
- Quest-only badges (the achievements table could hold one-time keys, but out for v4).
- A dedicated Quests screen (v4 lives on Home).
- Sibling quest comparison / shared leaderboard.
- Tap-to-claim (v4 auto-claims).
- Reroll / skip a quest.

---

## 8. Testing

Domain unit tests, standard JUnit 4, no new test dependencies:

- `DailyQuestGeneratorTest.kt`:
  - determinism — same seed → identical lineup; different day/user → different lineup.
  - always exactly 3 quests; slot 0 is always the `REVIEW_COUNT` sure-win.
  - no duplicate `QuestType` across the three slots.
  - targets scale with the daily goal (5 / 10 / 20 cases).
  - `DECK_FOCUS` excluded when `decks` is empty; included (with a valid `deckId`) otherwise.
- `DailyQuestTest.kt`:
  - `QuestProgress.fraction` / `complete` boundaries (0, partial, exact, overshoot, `target = 0`).
  - `evaluate(...)` maps `DECK_FOCUS` from `perDeckReviews` and computes `allComplete`.
- `XpTest.kt` — add `QUEST_COMPLETE` (15) and `QUEST_COMBO` (30) cases.

The repository/UI stay thin and side-effecting; all real logic sits behind pure functions,
so there are no fragile instrumented tests (one runnable check per the ponytail rule).
