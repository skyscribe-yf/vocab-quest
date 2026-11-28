# Motivation + Content Hybrid — Design Spec

**Date:** 2026-07-08
**Target:** Vocab Quest v2 (family-first iteration)
**User:** Teen ESL learners (13-14), siblings sharing one device

## Overview

Four changes that make the app rewarding to use daily while upgrading content
to school-appropriate difficulty:

1. **Visual badge system** — 7 badges with unlock celebrations
2. **Level-up celebrations** — lightweight confetti + level-bump text
3. **Streak enhancements** — milestone banners, at-risk indicator, timeline
4. **Content upgrade** — ~100 B1-B2 words across 5 decks + deck browser

All four reuse existing DB schema. No new dependencies. Streak-at-risk adds one `NextStep.Action` enum value (`STREAK_AT_RISK`).

---

## 1. Badge System

### Badge catalog (7 badges for v1)

| Key               | Label        | Emoji | Unlock condition                  |
|-------------------|-------------|-------|-----------------------------------|
| `first_review`    | First Steps | 🐣    | Complete 1 review                 |
| `streak_3`        | Hot Streak  | 🔥    | 3-day streak                      |
| `streak_7`        | On Fire     | 💥    | 7-day streak                      |
| `streak_30`       | Unstoppable | ⭐    | 30-day streak                     |
| `words_50`        | Collector   | 📚    | 50 words learned                  |
| `perfect_session` | Perfect Day | 🎯    | All answers correct in a session  |
| `xp_1000`         | Centurion   | 🏆    | Reach 1000 total XP               |

### Data layer

- New file: `domain/Badge.kt` — enum with `key, label, emoji, conditionDescription`.
- `AchievementEntity` (Room) unchanged — badges persist as key strings.
- `ReviewRepository.submitReview` already calls `unlockAchievement`; we return the unlocked `Badge?` so ViewModels can emit a one-shot event.

### Unlock flow

1. `ReviewRepository` detects new achievement → returns the `Badge` metadata.
2. ViewModel emits a `SharedFlow<Badge>` one-shot event.
3. HomeScreen or ReviewScreen overlays `BadgeUnlockScreen` — full-screen card with emoji, label, and confetti. Auto-dismiss after 3 seconds or on tap.

### Badge display

- ProfileScreen shows a badge grid (2 columns). Locked badges are greyed out with `?` emoji and description text ("Review 3 days in a row"). Unlocked badges show emoji, label, and unlocked date.

### Unlock condition checking

- `first_review`, `perfect_session` — checked in `ReviewRepository.finishSession`.
- `streak_3/7/30` — checked in `ReviewRepository.finishSession` after `touchStreak`.
- `words_50` — checked in `ReviewRepository.submitReview` after new-word learn.
- `xp_1000` — checked in `ReviewRepository.submitReview` after XP add.

---

## 2. Level-up Celebrations

### Confetti

- New file: `ui/components/ConfettiOverlay.kt`
- A `@Composable` that renders colored circles animating from center outward + fading over ~2s.
- No library. Uses `Canvas` + `animateFloatAsState` for particle positions.

### Trigger

- `HomeViewModel` computes `level` from `user.totalXp / 100`. When level changes between state emissions, emits a one-shot event.
- `HomeScreen` shows `ConfettiOverlay` + "Level X! 🎉" text for 2 seconds on level-up.

---

## 3. Streak Enhancements

### Milestone banner

- When `finishSession` returns a streak badge unlock (3, 7, 30), `ReviewScreen` DONE phase shows a special banner: "🔥 N-day streak! +15 XP" instead of the generic "Review done!" message. Badge card appears below.

### At-risk indicator

- In `NextStepRecommender`, add a new parameter `isStreakAtRisk: Boolean` (computed by caller: `lastStreakDay != todayEpochDay && currentHour >= 18`).
- When at risk and `dueCount == 0`, return a new action `STREAK_AT_RISK` with title "Streak at risk! 🔥" and detail "Review any word before midnight to keep your streak." Tapping navigates to Explore where they can pick a word.
- The HomeScreen NextStep card shows a warning gradient (orange/red) when at risk.
- No new DB field needed — `UserEntity.lastStreakDay` + current time comparison.

### Profile streak timeline

- ProfileScreen shows a horizontal timeline: day 1 → 3 → 7 → 30, with filled/unfilled circles and labels.

---

## 4. Content Upgrade

### New seed data (`data/seed/SeedData.kt`)

Replace 36 elementary words with 100 B1-B2 words across 5 decks:

| Deck             | Count | Theme                                                      |
|------------------|-------|------------------------------------------------------------|
| Academic Core    | 28    | analyze, evidence, contrast, summarize, hypothesis, factor |
| Science & Tech   | 22    | molecule, orbit, gravity, circuit, algorithm, renewable    |
| Daily Life       | 22    | schedule, afford, convince, appreciate, hesitate           |
| Emotions & Ideas | 18    | anxious, confident, inspire, prejudice, perspective        |
| Exam Boost       | 10    | nevertheless, furthermore, consequently, whereas, despite  |

Each word includes: phonetic, part of speech, short definition, example sentence, example translation (Chinese).

### Deck browser on Explore screen

- Top of ExploreScreen: horizontally scrollable deck cards (or 2-column grid).
- Each card shows: deck name, word count (`DECK_X / TOTAL`), per-user progress bar (learned/max).
- Tap a deck → filters the word list to that deck's words.
- "All Words" tab keeps full search.
- `ExploreViewModel` loads deck list + per-deck counts via `DeckDao` + `ProgressDao`.

---

## 5. Files Changed

```
NEW:
  domain/Badge.kt
  ui/components/ConfettiOverlay.kt
  ui/components/BadgeCard.kt
  ui/components/BadgeUnlockScreen.kt

MODIFIED:
  ui/home/HomeScreen.kt          — confetti on level-up, streak-at-risk next step
  ui/home/HomeViewModel.kt       — detect level change, emit badge events
  ui/profile/ProfileScreen.kt    — badge grid + streak timeline
  ui/profile/ProfileViewModel.kt — map AchievementEntity → Badge metadata
  ui/review/ReviewScreen.kt      — streak milestone banner on DONE
  ui/review/ReviewViewModel.kt   — emit badge events
  ui/explore/ExploreScreen.kt    — deck grid + per-deck progress
  ui/explore/ExploreViewModel.kt — load deck stats
  data/seed/SeedData.kt          — new B1-B2 words
  data/repository/ReviewRepository.kt — return Badge? from submitReview/finishSession
  domain/NextStepRecommender.kt  — streak-at-risk logic
```

No new dependencies. No schema changes. No new DB tables.

---

## 6. Explicitly Deferred

- Sound effects / TTS improvements
- Onboarding tutorial
- Daily quest generator
- Sibling leaderboard
- Learning statistics dashboard
- Parent controls / passcode
- Dark mode
- Accessibility audit
- UI tests

---

## 7. Testing

Domain unit tests added alongside changes:
- `Sm2Test.kt` — schedule edge cases (lapse, intervals, ease factor)
- `XpTest.kt` — XP values for each grade
- `NextStepRecommenderTest.kt` — recommendation priorities
- `BadgeTest.kt` — unlock condition logic

Standard JUnit 4. No new test dependencies.
