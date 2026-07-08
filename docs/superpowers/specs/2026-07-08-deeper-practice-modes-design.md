# Deeper Practice Modes — Design Spec

**Date:** 2026-07-08
**Target:** Vocab Quest v4 (learning-depth iteration)
**User:** Teen ESL learners (13-14), siblings sharing one device

## Overview

The first three iterations built a complete daily-habit *wrapper* (rewards, streaks,
daily goal, reminders) but never touched the **study mechanic itself**. Today there are
only two study surfaces and both produce a weak learning signal:

- **Learn (new words)** — a single 4-choice *recognition* quiz (word → pick definition).
  Kids pattern-match / eliminate; correct always maps to `GOOD`.
- **Review (due words)** — a *self-graded* flashcard (reveal, then tap Again/Hard/Good/Easy).
  Honesty-based; nothing verifies the learner actually recalled anything.

Because "the forgetting curve is sacred," the whole app is only as good as the grades fed
into `Sm2.schedule`. v4 raises grade quality by adding **production** practice (recall,
spelling, cloze, listening) and by making Review *actively* test recall instead of asking
the learner to grade themselves.

**No new dependencies. No Room schema change.** All new logic is pure Kotlin in a new
`domain/practice/` package; the per-user practice-style preference lives in the existing
`SettingsManager` (DataStore). TTS reuses the existing `WordSpeaker`.

---

## 1. Practice modes

| Mode              | Prompt                              | Answer            | Skill        |
|-------------------|-------------------------------------|-------------------|--------------|
| `MULTIPLE_CHOICE` | the word (+ 🔊)                     | pick definition   | recognition  |
| `REVERSE_CHOICE`  | the definition                      | pick the word     | recognition  |
| `TYPED_RECALL`    | the definition (+ pos / phonetic)   | **type** the word | production   |
| `CLOZE`           | example sentence with a `_____`     | **type** the word | production   |
| `LISTENING`       | 🔊 the word (text hidden)           | pick definition   | listening    |

`CLOZE` requires the word's `example` to contain the word (whole-word, case-insensitive).
When it doesn't, the factory transparently falls back to `TYPED_RECALL`.

---

## 2. Adaptive mode selection (pedagogy)

A per-user **practice style** (stored in `SettingsManager`, default `MIXED`):

- `MIXED` — adaptive by mastery (the recommended default).
- `MULTIPLE_CHOICE` / `TYPED` / `CLOZE` / `LISTENING` — lock to one style.

`PracticeModeSelector.select(style, repetitions, hasCloze, rng)` is a **pure function**:

- **First exposure guard.** `repetitions == 0` (a word the learner has never answered)
  is *always* recognition — you cannot recall a word you just met. An explicit `TYPED`/
  `CLOZE` style is coerced to `MULTIPLE_CHOICE` on first exposure.
- **`MIXED` tiers.** `repetitions < PRODUCTION_REPS` (default 2) → recognition tier
  (`MULTIPLE_CHOICE` / `REVERSE_CHOICE`, plus `LISTENING` once enabled). At/above the
  threshold → production tier (`TYPED_RECALL`, or `CLOZE` when the example supports it).

Consequence: `Learn` (which only serves brand-new words) stays recognition-based (now with
reverse-choice variety), while production modes surface in `Review` as words mature — exactly
where the weak-signal problem lives. `PRODUCTION_REPS` is tunable (`// ponytail:`).

---

## 3. Auto-grading — the SM-2 bridge

All grades still flow through `Sm2.schedule` + `Xp.forGrade` (never hand-rolled).

- **Choice modes** stay binary: `correct → GOOD`, `wrong → AGAIN`
  (`PracticeGrading.gradeForChoice`).
- **Typed / cloze** use `AnswerCheck.match(input, expected)`:
  - `EXACT` (normalized equality) → `GOOD`
  - `CLOSE` (Levenshtein ≤ 1 for words ≥ 4 chars — a single typo) → `HARD`
  - `WRONG` → `AGAIN`
  - mapped by `PracticeGrading.gradeFor(match)`.
- Normalization: trim, lowercase, strip non-alphanumeric (so `"Analyse!"` == `"analyse"`).

XP is unchanged for v4 (production-correct = `GOOD` = same XP as MC-correct). A
mode-weighted economy (production worth more) is the documented upgrade path
(`// ponytail:` on `Xp`).

---

## 4. Architecture & layering

Respects `ui → domain → data`; the new domain package has **no Android imports**.

```
domain/practice/
  PracticeMode.kt          enum PracticeMode, enum PracticeStyle, PracticeModeSelector
  PracticeQuestion.kt      WordCard (pure DTO), InputKind, PracticeQuestion
  PracticeQuestionFactory.kt   build(target, pool, mode, rng) → PracticeQuestion (+ cloze fallback)
  AnswerCheck.kt           normalize / levenshtein / match(); PracticeGrading grade mapping
```

- `WordCard` is a tiny Android-free view of a word (`id, text, definition, example,
  phonetic, partOfSpeech`). `WordEntity` / `WordWithProgress` map to it in the data/ui
  layer, so domain never imports Room types.
- `SettingsManager` gains a per-user `practice_style_<userId>` key (default `MIXED`).
- `WordRepository` gains a `distractorPool(limit)` returning `List<WordCard>` and mappers
  (`WordEntity.toCard()`, `WordWithProgress.toCard()`).
- UI: one shared `ui/components/practice/PracticeQuestionView.kt` renders any
  `PracticeQuestion` (a `ChoiceQuestionView` and a `TextQuestionView` + a 🔊 button for
  listening). `LearnViewModel`/`LearnScreen` and `ReviewViewModel`/`ReviewScreen` build a
  `PracticeQuestion` per card, collect the answer, auto-grade, and submit through the
  unchanged `ReviewRepository.submitReview(...)`.

`Review` moves from self-grade to active recall (auto-graded). This is behavior-changing,
so it is its own implementation phase and can be cut without affecting the rest.

---

## 5. Files changed

```
NEW:
  domain/practice/PracticeMode.kt
  domain/practice/PracticeQuestion.kt
  domain/practice/PracticeQuestionFactory.kt
  domain/practice/AnswerCheck.kt
  ui/components/practice/PracticeQuestionView.kt
  app/src/test/java/com/vocablearn/domain/practice/PracticeModeSelectorTest.kt
  app/src/test/java/com/vocablearn/domain/practice/PracticeQuestionFactoryTest.kt
  app/src/test/java/com/vocablearn/domain/practice/AnswerCheckTest.kt

MODIFIED:
  data/SettingsManager.kt              — per-user practiceStyle
  data/repository/WordRepository.kt    — distractorPool + WordCard mappers
  ui/learn/LearnViewModel.kt / LearnScreen.kt     — generate + auto-grade questions
  ui/review/ReviewViewModel.kt / ReviewScreen.kt  — active-recall auto-grading
  ui/profile/ProfileViewModel.kt / ProfileScreen.kt — practice-style picker
  README.md / AGENTS.md                — document the new domain package + feature
```

No new dependencies. No schema change. No new DB tables.

---

## 6. Explicitly deferred

- **Speech recognition** ("say it") — needs the mic + Speech APIs; large.
- **Manual "I actually knew it" override** on a wrong typed answer (double-submit risk).
- **Mode-weighted XP** economy (production worth more than recognition).
- **Per-mode analytics** (accuracy by mode) — belongs with the future insights dashboard.
- **Merging Learn + Review** into a single practice surface (keep two entry points).
- **Fuzzy accent/inflection matching** beyond a single-char typo (e.g. plurals, tense).

---

## 7. Testing

Pure-domain JUnit 4 unit tests (matching `Sm2Test` / `XpTest` / `NextStepRecommenderTest`):

- `AnswerCheckTest` — normalization, EXACT/CLOSE/WRONG boundaries, short-word strictness,
  empty input, grade mapping.
- `PracticeQuestionFactoryTest` — MC/reverse option sets contain the answer + distractors,
  distinctness, small-pool degradation, cloze blanking, **cloze→typed fallback** when the
  example lacks the word.
- `PracticeModeSelectorTest` — first-exposure guard, explicit-style coercion, MIXED tier
  boundaries at `PRODUCTION_REPS`, cloze-unavailable fallback.

Screens/ViewModels stay thin over the pure functions, so there are no fragile instrumented
tests (one runnable check per area, per the ponytail rule).
