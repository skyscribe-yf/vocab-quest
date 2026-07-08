# Daily Goal + Goal-Aware Reminder — Design Spec

**Date:** 2026-07-08
**Target:** Vocab Quest v3 (daily-habit iteration)
**User:** Teen ESL learners (13-14), siblings sharing one device

## Overview

Two interlocking pieces that turn the app into a daily habit:

1. **Daily goal** — a per-user target of *N words practiced today* (default 10,
   selectable 5 / 10 / 20). A progress ring on Home shows `done / target`, and a
   one-time bonus XP fires the first time the goal is met each day.
2. **Goal-aware reminder** — a once-a-day notification that fires **only if the
   goal isn't met yet**, nudging the currently signed-in learner back in.

The two reinforce each other: the reminder chases the same number the ring shows,
and goes quiet the moment the ring completes.

**No new dependencies. No Room schema change.** WorkManager 2.9.1, hilt-work 1.2.0,
DataStore 1.1.1, and the `POST_NOTIFICATIONS` permission are already in the
build/manifest, and `HiltWorkerFactory` is already wired in `VocabQuestApp`. All new
state lives in DataStore, so learner progress in Room is never wiped.

---

## 1. Architecture & Layering

Respects the inward dependency flow `ui → domain → data`.

- `domain/DailyGoal.kt` — **pure Kotlin, no Android imports**:
  - `progress(done, target)` → `DailyGoalProgress(done, target)` with `fraction`,
    `met`, `remaining`.
  - `shouldNotify(enabled, done, target)` → `Boolean` — the reminder decision,
    testable without Android.
- `domain/Sm2.kt` — add `Xp.DAILY_GOAL_BONUS = 20L`. XP math stays in the `Xp`
  object per the "forgetting curve is sacred" rule; no hand-rolled XP in screens or
  workers.
- `data/SettingsManager.kt` — new DataStore (`preferencesDataStore(name = "settings")`),
  same pattern as `SessionManager`:
  - per-user goal target: `intPreferencesKey("goal_$userId")`, default 10.
  - per-user goal-bonus stamp: `intPreferencesKey("goal_bonus_day_$userId")` (epoch day).
  - global reminder switch: `booleanPreferencesKey("reminder_enabled")`, default false.
  - global reminder hour: `intPreferencesKey("reminder_hour")`, default 18 (6pm).
- `data/work/ReminderWorker.kt` — `@HiltWorker CoroutineWorker`, I/O only.
- `data/work/ReminderScheduler.kt` — channel creation + enqueue/cancel helper.

**Multi-user rule:** the reminder targets whoever is signed in
(`SessionManager.currentUserId`); the goal target and bonus stamp are keyed per
`userId`.

**Why DataStore, not a `UserEntity` column:** the DB is built with
`fallbackToDestructiveMigration()`, so a schema change would wipe every learner's
progress. DataStore avoids that and matches the existing session pattern.

---

## 2. Daily Goal Mechanics

### What counts as "done"

`ReviewRepository.todayReviews(userId)` already counts every graded card since local
midnight (both new-word first grades and repeat reviews). So `done = todayReviews`,
`target = SettingsManager.dailyGoal(userId)`. No new DAO query.

> ponytail: `todayReviews` counts every grade submission (an `Again` then `Good` on
> the same card counts twice). For a kid's goal this is fine/generous; a distinct-word
> count is the upgrade path if strictness ever matters.

### Progress ring (Home)

- New `DailyGoalRing` composable in `ui/components/CommonComponents.kt` (reuse-first):
  a `Canvas` arc drawing `done / target` with `RewardPalette` colors, a center label
  ("7 / 10"), and a 🎯 → ✅ swap when met.
- `HomeUiState` gains `dailyDone: Int` and `dailyGoal: Int`. `HomeViewModel.load`
  reads the target from `SettingsManager` and `dailyDone` from `todayReviews`.
- Placed inside the existing **"Today"** card on `HomeScreen`, above the
  "reviews correct today" line.

### Bonus XP, once per day

- When a finished session pushes `todayReviews` from below the target to at/over it,
  award `Xp.DAILY_GOAL_BONUS` exactly once per day.
- Checked in `ReviewRepository.finishSession` (data layer, alongside the existing
  streak / perfect-session logic). Guarded by the `goal_bonus_day_<userId>` DataStore
  stamp so it can't re-award the same day.
- `SessionResult` gains `dailyGoalMet: Boolean`; the bonus is folded into `bonusXp`.

### Celebration

- On the Review/Learn **DONE** screen, when `dailyGoalMet` is true, show a
  "🎯 Daily goal complete! +20 XP" line appended to `finishedMessage` (same mechanism
  as the existing badge line). Reuses `ConfettiOverlay` — no new animation code.

### Target picker

- A "Daily goal" row on Profile with a 5 / 10 / 20 segmented selector, writing to
  `SettingsManager` for the active user. Default 10.

---

## 3. Reminder

### `ReminderWorker` (`@HiltWorker`, `CoroutineWorker`)

Thin — the decision is the pure `DailyGoal.shouldNotify(...)`. `doWork()`:

1. `userId = sessionManager.currentUserId.first()`; null → `Result.success()`
   (nobody signed in).
2. Load `reminder_enabled` + per-user target from `SettingsManager`;
   `done = reviewRepo.todayReviews(userId)`.
3. `if (!DailyGoal.shouldNotify(enabled, done, target)) return success()` — skip when
   disabled or goal already met.
4. Post a friendly, streak-aware notification. Title: "Time to practice! 🦊". Body:
   "`remaining` words to go to hit today's goal", or when the streak is at risk,
   "Keep your `N`-day streak alive! 🔥".
5. `Result.success()`.

### `ReminderScheduler`

- Creates the notification channel (`"daily_reminder"`, importance DEFAULT) idempotently.
- Enqueues a `PeriodicWorkRequest` (24h period) with an `initialDelay` to the next
  occurrence of `reminder_hour`, unique name `"daily-reminder"`,
  `ExistingPeriodicWorkPolicy.UPDATE`. WorkManager persists across reboots.
- `cancel()` cancels the unique work when the switch is turned off.

> ponytail: a 24h-periodic request drifts slightly versus an exact clock time; a
> self-rescheduling one-time worker is the precise upgrade if it ever matters.

### Permission (API 33+)

- Profile "Daily reminder" switch + time picker. Enabling triggers a
  `POST_NOTIFICATIONS` runtime request via `rememberLauncherForActivityResult`.
  Granted → persist enabled + schedule; denied → revert the switch and show a
  one-line rationale. On API < 33 no prompt is shown.
- `VocabQuestApp.onCreate` re-enqueues (idempotent `UPDATE`) when enabled, so the job
  survives app updates.

### Tap behavior (v1)

- The notification opens the app to Home (default launcher intent). The existing
  "Recommended next" card already points at the right action.

> ponytail: deep-linking straight into Review via a `MainActivity` intent extra is an
> easy follow-up.

---

## 4. Files Changed

```
NEW:
  domain/DailyGoal.kt
  data/SettingsManager.kt
  data/work/ReminderWorker.kt
  data/work/ReminderScheduler.kt
  ui/components/DailyGoalRing.kt        (or add to CommonComponents.kt)
  app/src/test/java/com/vocablearn/domain/DailyGoalTest.kt

MODIFIED:
  domain/Sm2.kt                         — Xp.DAILY_GOAL_BONUS
  data/repository/ReviewRepository.kt   — daily-goal detection; SessionResult.dailyGoalMet
  di/AppModule.kt                       — provide SettingsManager
  ui/home/HomeViewModel.kt              — dailyDone / dailyGoal state
  ui/home/HomeScreen.kt                 — DailyGoalRing in the Today card
  ui/profile/ProfileViewModel.kt        — goal + reminder settings state
  ui/profile/ProfileScreen.kt           — goal picker + reminder toggle/time + permission
  ui/review/ReviewViewModel.kt          — surface dailyGoalMet in finishedMessage
  ui/learn/LearnViewModel.kt            — surface dailyGoalMet in finishedMessage
  VocabQuestApp.kt                      — channel + re-enqueue reminder on start
```

No new dependencies. No schema change. No new DB tables.

---

## 5. Explicitly Deferred

- Deep-link notification → Review screen (v1 opens Home).
- Per-distinct-word goal counting (v1 counts every grade).
- Per-user reminder times (v1 has one global time).
- Smart/adaptive send-time, quiet hours, weekend logic.
- Goal history / "days goal hit" streak / calendar heatmap.
- Sibling comparison of goals.

---

## 6. Testing

Domain unit tests, standard JUnit 4, no new test dependencies:

- `DailyGoalTest.kt`:
  - `progress(done, target)` — 0, partial, exactly-met, over-shoot, `target = 0` guard.
  - `shouldNotify(enabled, done, target)` — disabled, met, unmet truth table.
- Add a `DAILY_GOAL_BONUS` case to `XpTest.kt`.

The worker and scheduler stay thin/side-effecting; all real logic sits behind the
pure functions, so there are no fragile instrumented tests (one runnable check per the
ponytail rule).
