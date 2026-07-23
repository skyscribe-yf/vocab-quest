# Advanced Skills — Reading, Speaking & Deeper Listening — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (or
> subagent-driven-development) to implement **one phase at a time**. Steps use checkbox
> (`- [ ]`) syntax for tracking. Load Android skills before each area: `compose-ui`,
> `android-viewmodel`, `android-permissions-activity-results` (speech), `android-room-database`
> + backup rules (passages), `android-testing`, `android-accessibility`, i18n rules in
> `docs/agents/requirements.md`. Domain tasks are **TDD-first**.

**Goal:** Add three gradual skill tracks on top of word-level practice — deeper
sentence listening, spoken “say it” production, and short passage reading with
comprehension — while every grade still flows through `Sm2` + `Xp`.

**Architecture:** Extend `domain/practice/` for new modes / matchers; keep Android
(TTS, mic, permissions) in `ui/` (+ thin helpers). Passage content may add Room
tables and a backup snapshot bump. Reuse `PracticeQuestionView`, `WordSpeaker`,
`AnswerCheck` / `PracticeGrading`, and `ReviewRepository.submitReview`.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room (schema bump only if passages
persist), DataStore, platform `TextToSpeech` + `SpeechRecognizer` / `RecognizerIntent`,
JUnit 4.

**Design spec:** `docs/specs/2026-07-23-advanced-skills-reading-speaking-listening-design.md`

**Verify commands (every phase):**
```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.practice.*"
./gradlew :app:compileDebugKotlin
./gradlew :app:assembleDebug
```

---

## Progress tracker

Update this table as phases complete. Do not start Phase N+1 until Phase N’s
**Done criteria** are checked off (unless you explicitly carve a parallel spike).

| Phase | Skill | Status | Notes |
|-------|-------|--------|-------|
| 0 | Shared foundations / docs | ✅ Done | Names locked; docs indexed; status ponytails |
| 1 | Deeper listening | ✅ Done | Sentence TTS → cloze / meaning via LISTENING style |
| 2 | Speech production | ✅ Done | SPEAK + mic + typed fallback |
| 3 | Passage reading | ✅ Done | Seed passages + Explore entry; DataStore progress (A) |
| 4 | Polish / MIXED / docs | 🟨 In progress | Default adaptive mix, README, status |

> **ACTIVE GOAL (agent):** Implement phases 0→4 on branch
> `feat/advanced-skills-reading-speaking-listening` until the progress table is all ✅.
> After each phase’s Done criteria + verify commands pass, create one Conventional Commit
> for that phase, then continue. Do not stop between phases unless blocked.

**Status legend:** ⬜ Not started · 🟨 In progress · ✅ Done · ⏸ Parked

**Recommended order:** 0 → 1 → 2 → 3 → 4 (listening first, speaking second, reading last).

---

## Phase 0 — Shared foundations

**Done criteria:** Spec + this plan indexed; naming decided; no product behavior change yet.

### Task 0.1: Index docs

**Files:**
- Modify: `docs/README.md`
- Keep: `docs/specs/2026-07-23-advanced-skills-reading-speaking-listening-design.md`
- Keep: `docs/plans/2026-07-23-advanced-skills-reading-speaking-listening.md` (this file)

- [x] **Step 1:** Add a row to the specs/plans table in `docs/README.md` for this topic.
- [x] **Step 2:** Mark Phase 0 as 🟨 in the progress table above once indexed (leave ✅ until 0.2–0.3 done).

### Task 0.2: Lock mode / style names

**Files (decision only until Phase 1):**
- Future: `domain/practice/PracticeMode.kt`
- Future: `ui/i18n/LocalizedLabels.kt`, `res/values/strings.xml`, `res/values-zh-rCN/strings.xml`

Proposed names (adjust here if you rename before coding):

| Enum | Purpose |
|------|---------|
| `LISTENING_CLOZE` | Hear sentence → type blanked word |
| `LISTENING_MEANING` | Hear sentence → pick meaning |
| `SPEAK` | Mic → match spoken word |
| (reading) | Prefer reuse of choice/cloze shapes; optional `READING_DETAIL` later |

- [x] **Step 1:** Confirm names in this section (edit the table if you choose different ids).
- [x] **Step 2:** Note any rename in a one-line comment under the progress table.

Names locked as proposed (`LISTENING_CLOZE`, `LISTENING_MEANING`, `SPEAK`).

### Task 0.3: Document ceilings in status

**Files:**
- Modify: `docs/agents/status.md` (when first code ships; can wait until Phase 1 commit)

- [x] **Step 1:** Add ponytail rows for: TTS-only sentence audio; ASR device variance + typed fallback; seed/template passages only (no LLM).

---

## Phase 1 — Deeper listening

**Done criteria:** Sentence-level listening modes exist in domain + UI; Learn/Review (or
Review-only) can surface them; unit tests green; EN+zh-CN strings; `assembleDebug` OK.

**Skills to load:** `compose-ui`, `android-viewmodel`, `android-testing`

### Task 1.1: Domain modes + selector (TDD)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/domain/practice/PracticeMode.kt`
- Modify: `app/src/test/java/com/vocablearn/domain/practice/PracticeModeSelectorTest.kt`

- [x] **Step 1:** Add failing tests for:
  - first exposure never selects sentence listening
  - after `PRODUCTION_REPS`, `MIXED` *may* return `LISTENING_CLOZE` / `LISTENING_MEANING` when `hasCloze` / example present (decide probability; document)
  - explicit `PracticeStyle.LISTENING` can escalate word `LISTENING` → sentence modes when example supports it
  - fallback to word `LISTENING` when example unsuitable
- [x] **Step 2:** Run tests — expect FAIL.
- [x] **Step 3:** Implement enum values + selector rules (keep domain Android-free).
- [x] **Step 4:** Run tests — expect PASS.
- [x] **Step 5:** Commit when implementing (message focus: *why* sentence listening gated by mastery).

Decision: MIXED keeps typed/cloze production in Phase 1; sentence listening ships via
`PracticeStyle.LISTENING` escalation (folded into MIXED in Phase 4).

### Task 1.2: Question factory + validator (TDD)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/domain/practice/PracticeQuestionFactory.kt`
- Modify: `app/src/main/java/com/vocablearn/domain/practice/PracticeQuestionValidator.kt`
- Modify: `app/src/test/java/com/vocablearn/domain/practice/PracticeQuestionFactoryTest.kt`
- Modify: `app/src/test/java/com/vocablearn/domain/practice/PracticeQuestionValidatorTest.kt`

- [x] **Step 1:** Failing tests:
  - `LISTENING_CLOZE` sets `audioWord` (or dedicated `audioText`) to the **full example**, blanked `promptText`, `answer` = target word
  - `LISTENING_MEANING` sets audio to example, empty/hidden prompt word, choice options = definitions
  - unsuitable example → factory falls back to word `LISTENING`
- [x] **Step 2:** Implement builders; reuse cloze whole-word blanking helper from existing `CLOZE`.
- [x] **Step 3:** Relax validator so sentence listening may carry longer `audioWord` / blanked prompt.
- [x] **Step 4:** Unit tests PASS.

### Task 1.3: UI + TTS wiring

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/components/practice/PracticeQuestionView.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/components/WordSpeaker.kt` (only if phrase length needs handling)
- Modify: Learn / Review ViewModels + screens that build questions
- Modify: `LocalizedLabels.kt`, both `strings.xml`

- [x] **Step 1:** Instruction copy EN+zh-CN (“Listen and fill the blank”, “Listen and choose the meaning”).
- [x] **Step 2:** Ensure auto-play + replay speak the **sentence** for new modes.
- [x] **Step 3:** Confirm grading still uses `AnswerCheck` / choice grading → `submitReview`.
- [x] **Step 4:** Manual smoke on emulator: Review a mature word with a good example.
- [x] **Step 5:** `./gradlew :app:assembleDebug`
- [x] **Step 6:** Mark Phase 1 ✅ in the progress table; update `docs/agents/status.md` if needed.

---

## Phase 2 — Speech production (“say it”)

**Done criteria:** `SPEAK` mode works when mic permission granted; denied/unavailable
falls back without breaking sessions; domain matching tested; i18n complete.

**Skills to load:** `android-permissions-activity-results`, `compose-ui`, `android-viewmodel`,
`android-accessibility`, `android-testing`

### Task 2.1: Speech match domain (TDD)

**Files:**
- Create: `app/src/main/java/com/vocablearn/domain/practice/SpeechMatch.kt` (or extend `AnswerCheck`)
- Create: `app/src/test/java/com/vocablearn/domain/practice/SpeechMatchTest.kt`

- [x] **Step 1:** Failing tests for normalize + best-of-N hypotheses → EXACT / CLOSE / WRONG.
- [x] **Step 2:** Map matches through existing `PracticeGrading.gradeFor`.
- [x] **Step 3:** Unit tests PASS.

### Task 2.2: Practice mode + factory

**Files:**
- Modify: `PracticeMode.kt`, `PracticeModeSelector.kt` logic, factory, validator, tests
- Modify: `PracticeStyle` if you add a lockable `SPEAK` / keep under `MIXED` only — decide and document here:

> **Decision:** Lockable `PracticeStyle.SPEAK`; first exposure → MC; ASR missing → typed recall.

- [x] **Step 1:** Add `SPEAK` mode; first-exposure guard → recognition (never force speak on brand-new words).
- [x] **Step 2:** Factory builds definition prompt + expected `answer` = word text; no choice options.
- [x] **Step 3:** Unit tests PASS.

### Task 2.3: Mic permission + recognizer UI

**Files:**
- Modify: `app/src/main/AndroidManifest.xml` (`RECORD_AUDIO`)
- Create or modify: speech helper under `ui/components/` (e.g. `WordListener.kt`) — **no domain Android imports**
- Modify: `PracticeQuestionView.kt` for mic affordance + listening states
- Modify: Learn/Review ViewModels to accept transcript → grade
- Modify: both `strings.xml`, `LocalizedLabels` if needed

- [x] **Step 1:** Declare permission; runtime request with clear child-friendly rationale string (EN+zh-CN).
- [x] **Step 2:** Wrap `SpeechRecognizer` / `RecognizerIntent`; surface listening / partial / final / error.
- [x] **Step 3:** On deny or `SpeechRecognizer.isRecognitionAvailable == false`, fall back to `TYPED_RECALL` for that card (or skip speak in selector) — session must continue.
- [x] **Step 4:** Accessibility: content descriptions for mic states; large touch target.
- [x] **Step 5:** Manual smoke: grant / deny / no-recognizer paths.
- [x] **Step 6:** `assembleDebug`; mark Phase 2 ✅.

### Task 2.4: Explicit non-goals check

- [x] Confirm no cloud ASR SDK added.
- [x] Confirm no sentence-level oral reading in this phase.
- [x] Add/adjust `// ponytail:` on fuzzy match / device variance.

---

## Phase 3 — Passage reading + comprehension

**Done criteria:** Learner can open a short passage built around known vocab, answer
2–3 comprehension items, and grades settle via `submitReview` for target word ids;
backup/schema consistent if new tables exist.

**Skills to load:** `android-room-database`, `android-architecture`, `compose-ui`,
`android-navigation-best-practices`, `android-testing`

### Task 3.1: Content model decision

> **Decision (pick one before coding):**
>
> - [x] **A. Seed-only assets** — JSON/CSV in `assets/`; no Room table for passages (progress in DataStore keys).
> - [x] **B. Room tables** — `passages` + `user_passage_progress`; bump DB **and** backup snapshot validators together.

- [x] **Step 1:** Record choice A or B above.
- [x] **Step 2:** If B, list migration `MIGRATION_7_8` + snapshot version bump in this checkbox note when implementing.

### Task 3.2: Domain passage + question builder (TDD)

**Files (illustrative — adjust to decision):**
- Create: `app/src/main/java/com/vocablearn/domain/reading/Passage.kt`
- Create: `app/src/main/java/com/vocablearn/domain/reading/ReadingQuestionFactory.kt`
- Create: matching unit tests under `app/src/test/java/com/vocablearn/domain/reading/`

- [x] **Step 1:** Model: `id`, title, body, `targetWordIds`, optional difficulty.
- [x] **Step 2:** Factory emits 2–3 questions (detail choice, vocab-in-context, passage cloze) reusing `PracticeQuestion` where possible.
- [x] **Step 3:** Unit tests for blanking, distractors scoped to allowed pool, empty-target guard.

### Task 3.3: Data + selection

**Files:**
- Seed or repository under `data/seed/` / `data/repository/`
- Modify: selection to prefer due / learned targets for the active `userId`

- [x] **Step 1:** Ship at least **3** short seeded passages using existing Academic/Daily seed words.
- [x] **Step 2:** Repository API: `passagesForUser(userId)`, `markCompleted(userId, passageId)`.
- [x] **Step 3:** Multi-user tests: progress does not leak across profiles.
- [x] **Step 4:** If Room: instrumentation migration test + backup restore normalizer.

### Task 3.4: UI surface

**Files:**
- Create: `ui/reading/` (ViewModel + Screen) **or** embed under Explore — decide:

> **Entry point:** Explore → Passage reading (`Route.Reading`)

- Modify: `navigation/Routes.kt`, `NavGraph.kt`, AdaptiveScaffold nav if top-level
- Modify: both `strings.xml`, `LocalizedLabels`

- [x] **Step 1:** Read phase (scrollable passage, child typography, `widthIn(max = 720.dp)`).
- [x] **Step 2:** Question phase reuses `PracticeQuestionView` + `WordSpeaker` if audio optional.
- [x] **Step 3:** On each graded answer, call `submitReview` for the relevant `wordId`.
- [x] **Step 4:** Done phase: XP summary consistent with Learn/Review patterns.
- [x] **Step 5:** Manual smoke phone + tablet width.
- [x] **Step 6:** `assembleDebug`; mark Phase 3 ✅.

### Task 3.5: Cosmetic-only Isles (optional)

- [x] If adding a “Reading Cove” island: landmarks cosmetic only; **no** SM-2 / XP side effects (assert in domain test like existing Word Isles rules).

---

## Phase 4 — Polish, adaptive mix, docs

**Done criteria:** Default `MIXED` includes the new skills at sensible rates; README /
requirements / architecture mention the tracks; status ponytails current.

### Task 4.1: MIXED pedagogy pass

**Files:**
- Modify: `PracticeModeSelector` + tests

- [ ] **Step 1:** Document probability table (recognition / listening word / listening sentence / typed / cloze / speak).
- [ ] **Step 2:** Implement; keep first-exposure recognition-only.
- [ ] **Step 3:** Unit tests cover distribution invariants (not flaky exact counts — use seeded `Random`).

### Task 4.2: Product docs

**Files:**
- Modify: `README.md` features bullet
- Modify: `docs/agents/requirements.md` shipped layers (if needed)
- Modify: `docs/agents/architecture.md` (`domain/reading/` if added)
- Modify: `docs/agents/status.md`

- [ ] **Step 1:** Document what shipped vs still ponytail.
- [ ] **Step 2:** Mark Phase 4 ✅ and set overall program note at top of progress table.

### Task 4.3: Final verify

- [ ] `./gradlew :app:testDebugUnitTest`
- [ ] Relevant `connectedDebugAndroidTest` if Room/backup touched
- [ ] `./gradlew :app:assembleDebug`

---

## Dependency / risk cheat sheet

| Risk | Mitigation |
|------|------------|
| ASR missing on emulator / some devices | Always fall back to typed recall; never block queue |
| Long TTS sentences truncated | Keep examples short; ponytail human audio later |
| Passage schema vs YAGNI | Prefer Decision A until progress sync/backup needs tables |
| Double XP on passage + review same day | One `submitReview` per word per answer; no parallel economy |
| MIXED feels chaotic | Ship Phase 1–2 behind explicit styles first; enable MIXED in Phase 4 |

---

## Execution notes for gradual work

1. Treat **each Phase** as its own PR / commit series.
2. Check boxes as you go; move the progress table status to 🟨 when starting, ✅ when Done criteria met.
3. If you pause mid-phase, leave a one-line “WIP:” note under that phase’s Done criteria.
4. Do not implement Phase 3 schema bumps without also updating backup validators (invariant).
