# English Learning Production Readiness — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (or
> subagent-driven-development) to implement **one phase at a time**. Steps use checkbox
> (`- [ ]`) syntax for tracking. Load skills before each area: `compose-ui`,
> `android-viewmodel`, `android-room-database` + backup rules, `android-local-persistence-datastore`,
> `android-testing`, `android-accessibility`, i18n in `docs/agents/requirements.md`.
> Domain tasks are **TDD-first**.

**Goal:** Make Vocab Quest production-ready for English learning — modest content pack,
pedagogy polish, DataStore-inclusive backup, GitHub release hygiene, and P2P soft-launch smoke.

**Architecture:** Grow `SeedData` + `PassageCatalog` with idempotent top-up; extend `Xp` for
mode weights; SettingsManager phonetic flag + speak coaching UI; bump backup snapshot to **v9**
with a settings payload; cut GitHub release docs/version; P2P checklist only unless blocked.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room (schema bump only if required — prefer no
Room bump for content/settings), DataStore, WorkManager (unchanged), JUnit 4, androidTest.

**Design spec:** `docs/specs/2026-07-23-english-learning-production-readiness-design.md`

**Verify commands (every phase):**
```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
# When touching backup / Compose: relevant androidTest if device available
```

**Phase order (locked):** P1 → P3 → P2 → P4 → P5  
(so backup v9 includes the phonetic setting from the start of the bump)

---

## Progress tracker

| Phase | Name | Status | Notes |
|-------|------|--------|-------|
| 0 | Docs / index | ✅ Done | Spec + plan + docs index + status |
| 1 | Content pack | ✅ Done | ~270 words; 14 passages; ensureSeedLibrary top-up |
| 3 | Pedagogy polish | ✅ Done | Mode XP; phonetic; ASR coaching |
| 2 | DataStore backup v9 | ✅ Done | Settings payload + full-replace restore |
| 4 | GitHub ship | ✅ Done | version + CHANGELOG + smoke; `assembleRelease` unsigned build green locally; tag cut is human follow-up |
| 5 | P2P soft launch | ✅ Done | Checklist ready; no blockers found in code path / physical smoke pending |

> **ACTIVE GOAL (agent):** English learning production readiness — **complete**. All phases ✅;
> physical two-device P2P smoke deferred to a human (no two devices in this environment).

**Status legend:** ⬜ Not started · 🟨 In progress · ✅ Done · ⏸ Parked

---

## Phase 0 — Docs (this PR / commit)

**Done criteria:** Spec + plan indexed; status notes the active goal.

### Task 0.1: Index

**Files:**
- Create: `docs/specs/2026-07-23-english-learning-production-readiness-design.md`
- Create: `docs/plans/2026-07-23-english-learning-production-readiness.md` (this file)
- Modify: `docs/README.md`
- Modify: `docs/agents/status.md` (active goal / deferred Play listing note if useful)

- [x] **Step 1:** Spec written from brainstorm lock.
- [x] **Step 2:** Plan written with progress tracker.
- [x] **Step 3:** Add row to `docs/README.md` specs/plans table.
- [x] **Step 4:** Note active goal + content/backup/ship ceilings in `docs/agents/status.md`.

---

## Phase 1 — Content pack

**Done criteria:** Seed word count in ~250–300 range; 10–15 passages; top-up adds missing
shared seeds without wiping progress; unit/android tests for top-up; assembleDebug + tests green.

### Task 1.1: Idempotent seed top-up (TDD)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/seed/SeedData.kt`
- Modify: `app/src/main/java/com/vocablearn/data/repository/WordRepository.kt` (if helpers needed)
- Test: `app/src/test/java/com/vocablearn/data/seed/SeedDataTopUpTest.kt` (or androidTest if Room needed)

- [ ] **Step 1:** Write failing test: DB with partial shared seeds → `seedOrTopUp()` adds only missing
  words by `syncId` / text; does not duplicate; does not reset progress.
- [ ] **Step 2:** Run test — expect FAIL.
- [ ] **Step 3:** Implement `seedIfEmpty` + top-up path (rename or add `ensureSeedLibrary()` called
  from existing app start hook).
- [ ] **Step 4:** Run test — expect PASS.
- [ ] **Step 5:** Commit: `feat(seed): idempotent built-in vocabulary top-up`

### Task 1.2: Expand word corpus

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/seed/SeedData.kt`

- [ ] **Step 1:** Author words to reach **~250–300** total across five decks; every row has
  phonetic, example containing target when possible, zh `exampleTranslation`.
- [ ] **Step 2:** Add a cheap unit assertion or count helper test that seed lists size is in range
  (e.g. `SeedData.totalSeedWordCount()` internal/test visibility).
- [ ] **Step 3:** `./gradlew :app:testDebugUnitTest` for seed tests; assembleDebug.
- [ ] **Step 4:** Commit: `feat(seed): expand built-in decks toward launch pack size`

### Task 1.3: Expand passages

**Files:**
- Modify: `app/src/main/java/com/vocablearn/domain/reading/Passage.kt`
- Test: extend existing reading tests if any; else `PassageCatalogTest.kt`

- [ ] **Step 1:** Write failing test: catalog size in 10..15; every `targetWords` entry exists in
  a published seed word set (inject list or shared constant).
- [ ] **Step 2:** Add passages (10–15) whose targets ⊆ seed words.
- [ ] **Step 3:** Tests green; commit: `feat(reading): expand passage catalog for launch pack`

### Task 1.4: Phase 1 gate

- [x] Mark Phase 1 ✅ in progress table.
- [x] Update `docs/agents/status.md` if top-up / TTS ceilings change.

---

## Phase 3 — Pedagogy polish

**Done criteria:** Mode-weighted XP tested; phonetic setting default off works in typed recall;
SPEAK coaching strings EN+zh-CN; SM-2 due dates unchanged.

### Task 3.1: Mode-weighted XP (TDD)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/domain/Sm2.kt` (`Xp`) and/or new
  `app/src/main/java/com/vocablearn/domain/practice/ModeXp.kt`
- Modify: review / learn submit paths that call `Xp.forGrade` to pass `PracticeMode` when known
- Test: `app/src/test/java/com/vocablearn/domain/XpTest.kt` (or new `ModeXpTest.kt`)

- [ ] **Step 1:** Failing tests for recognition vs production multipliers (document table in test).
- [ ] **Step 2:** Implement weights; keep `forGrade(grade, isNew)` as default weight 1.0 overload
  or deprecate carefully with call-site updates.
- [ ] **Step 3:** Confirm boosts still multiply session XP only; Isles untouched.
- [ ] **Step 4:** Commit: `feat(xp): weight XP by practice mode`

### Task 3.2: Phonetic toggle

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/SettingsManager.kt`
- Modify: Profile / practice settings UI
- Modify: `PracticeQuestionFactory` / Review+Learn ViewModels to pass showPhonetic
- Modify: `res/values/strings.xml`, `res/values-zh-rCN/strings.xml`
- Test: SettingsManager + factory unit tests

- [ ] **Step 1:** Failing test: default false; when true, typed recall question includes phonetic.
- [ ] **Step 2:** Implement DataStore key + UI chip/switch + wire factory.
- [ ] **Step 3:** i18n both locales; commit: `feat(practice): optional phonetic on hear-then-spell`

### Task 3.3: ASR coaching hints

**Files:**
- Modify: `app/src/main/java/com/vocablearn/domain/practice/SpeechMatch.kt` (reason codes if needed)
- Modify: speak UI / Review practice flow
- Modify: `LocalizedLabels.kt` + strings EN/zh-CN
- Test: mapping unit test; optional Compose smoke

- [ ] **Step 1:** Failing test: WRONG / CLOSE map to stable coaching keys (not English literals in domain).
- [ ] **Step 2:** UI shows coaching; typed fallback unchanged when ASR unavailable.
- [ ] **Step 3:** Commit: `feat(practice): speak-mode ASR coaching hints`

### Task 3.4: Phase 3 gate

- [x] Remove phonetic ponytail from factory or rewrite to point at setting.
- [x] Mark Phase 3 ✅; `./gradlew :app:assembleDebug :app:testDebugUnitTest`

---

## Phase 2 — DataStore backup (snapshot v9)

**Done criteria:** v9 export includes settings; restore replaces Room + DataStore prefs;
v8 and older normalize; androidTest round-trip for goal + passages + phonetic.

### Task 2.1: Settings payload model (TDD)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/backup/BackupRepository.kt`
- Create: helper types as needed under `data/backup/`
- Modify: `SettingsManager` export/import APIs (Android-free DTO in data layer)
- Test: `BackupSnapshotValidatorTest`, new settings normalize tests

- [x] **Step 1:** Failing tests: version 9 required fields; version < 9 → empty/default settings.
- [x] **Step 2:** Implement export of known keys (goals, style, quests, passages, guide,
  reminders, phonetic, settlement ownership keys that are safe to round-trip).
- [x] **Step 3:** Validator accepts 1..9; commit: `feat(backup): snapshot v9 settings payload model`

### Task 2.2: Restore wiring

**Files:**
- Modify: `BackupRepository.restore`
- Modify: session active user selection after restore
- Test: androidTest backup round-trip

- [x] **Step 1:** Failing androidTest: set goal + complete passage + phonetic on → export → wipe/restore → prefs match.
- [x] **Step 2:** Implement replace-DataStore-after-Room path.
- [x] **Step 3:** Commit: `feat(backup): restore DataStore settings with v9 snapshots`

### Task 2.3: Docs + Phase 2 gate

- [x] Update `docs/agents/requirements.md` backup version note (v9).
- [x] Update `docs/agents/status.md` — clear “DataStore in backup” ponytail or narrow it.
- [x] Mark Phase 2 ✅.

---

## Phase 4 — GitHub ship

**Done criteria:** version bumped; CHANGELOG present; release workflow documented; smoke
checklist checked off (or explicitly deferred items listed).

### Task 4.1: Version + CHANGELOG

**Files:**
- Modify: `app/build.gradle.kts` (`versionCode`, `versionName`)
- Create: `CHANGELOG.md`
- Modify: `README.md` status blurb if needed

- [ ] **Step 1:** Set version (e.g. `0.2.0` / `2`) reflecting this goal.
- [ ] **Step 2:** Write `CHANGELOG.md` section for that version (content, backup v9, pedagogy, ship).
- [ ] **Step 3:** Commit: `chore(release): bump to 0.2.0 and add CHANGELOG`

### Task 4.2: Ship checklist doc

**Files:**
- Create or modify: `docs/agents/build-and-test.md` or short `docs/specs/…` ship notes in status
- Prefer: add “GitHub release smoke” section under `docs/agents/build-and-test.md`

- [ ] **Step 1:** Document: tag `vX.Y.Z` must match `versionName`; workflow runs lint/tests/`bundleRelease`.
- [ ] **Step 2:** Manual smoke checklist (EN, zh-CN, reminder→Review, listen/speak, backup, passages).
- [ ] **Step 3:** Note Play listing as follow-up (non-goal).
- [ ] **Step 4:** Commit: `docs(ship): GitHub release and device smoke checklist`

### Task 4.3: Verify release build

- [x] `./gradlew :app:assembleRelease` green locally (unsigned APK; no release signing config
  configured, which is expected for local verification).
- [x] Mark Phase 4 ✅ (tag cut is a human step after merge).

---

## Phase 5 — P2P soft launch

**Done criteria:** Smoke checklist written; smoke run noted; code fixes only for blockers found.

### Task 5.1: Smoke checklist

**Files:**
- Modify: `docs/specs/2026-07-23-local-family-p2p-design.md` follow-ups **or**
  add section in this plan’s appendix / `docs/agents/build-and-test.md`

- [x] **Step 1:** Write two-device checklist: same Wi‑Fi, foreground discovery, pair, two-way sync,
  host race Easy/Medium, verify SM-2 not replaced by race points. See
  `docs/agents/build-and-test.md#p2p-soft-launch-smoke`.
- [x] **Step 2:** Run smoke; record pass/fail in plan progress notes. **Result: physical two
  devices not available in this environment — checklist written; physical smoke pending, deferred
  to a human.** Code review of `RaceScoring`/`RaceCoordinator`/`EventProjector` found no obvious
  compile/docs blocker; race points and `Sm2`/`Xp` remain independent by construction.
- [x] **Step 3:** No blocker found — mark Phase 5 ✅ with "checklist ready; no blockers found in
  code path / physical smoke pending".

---

## Final gate

- [x] All phases ✅ in progress table.
- [x] `docs/agents/status.md` + `requirements.md` reflect shipped state.
- [x] `./gradlew :app:assembleDebug :app:testDebugUnitTest` green.
- [x] ACTIVE GOAL line marked complete.

---

## Out of scope (do not sneak in)

- Play Console listing / privacy hosting / Play App Signing
- Multi-module split, Paparazzi, illustrated Isles art
- Human audio packs, LLM passages, exact-alarm reminders
- P2P crypto redesign without a smoke blocker
