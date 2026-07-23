# Ship Readiness (A4) — Design Spec

**Date:** 2026-07-21  
**Target:** Vocab Quest ship / distribution readiness  
**User:** Kids and teen ESL learners; parents switching UI language  
**Approach:** Sequential gates — finish i18n → release polish → Compose regression tests  
**No new dependencies.** Offline-first. Multi-user rules unchanged.

## Overview

Land a **ship checklist**, not a new product feature. Work proceeds in three
gated phases so string resources stabilize before polish and tests lock
behavior.

| Phase | Name | Goal |
|-------|------|------|
| **A1** | Finish i18n | EN + zh-CN correct on all kid/parent-facing UI; Profile language sticks |
| **A3** | Release polish | Reminder → Review deep-link; monochrome notif icon; deterministic WOTD |
| **A2** | Compose regression | Instrumentation coverage for Home, Review, Rewards, Family Progress, Profile |

**Hard rules**

- Learning content (seed definitions, examples) stays English-first.
- Boosts / rewards still never alter SM-2 grades or due dates.
- Tests query via `R.string` / contentDescription — not hard-coded English.
- Verify with `./gradlew :app:assembleDebug :app:test` before claiming a phase done;
  run `androidTest` when a device/emulator is available.

**Out of A4:** new locales beyond EN/zh-CN; RTL pass; exact-alarm WorkManager;
mode-weighted XP; themes / Word Isles decor; Star ledger UI; Paparazzi/screenshot
library; multi-module split.

---

## 1. A1 — Finish i18n

### Current baseline

- Matching `values/strings.xml` and `values-zh-rCN/strings.xml`
- `locales_config.xml` + `AppLanguage` + Profile language chips
- `LocalizedLabels` for badges, quests, practice modes, flair, nav
- `AppLanguageTest` + `FakeAppContext` for unit-test string lookup
- Reminder channel/title/body already use `R.string.notif_*`

### In scope

1. **Audit ViewModel user-facing copy** still asserted as English in unit tests
   (e.g. Rewards, Family Progress, Scan, Word Detail `message` / `error`) and
   route through Context + string resources (or domain keys resolved at the UI
   boundary — prefer existing `FakeAppContext` pattern).
2. **Leave decorative emoji / glyphs** as literals (not localization work).
3. **Harden `AppLanguage`:** tag parsing for `zh`, `zh-CN`, `zh-Hans-CN`; apply
   via `AppCompatDelegate.setApplicationLocales`; unit coverage for edges.
4. **Manual smoke:** switch to 简体中文 → Home, Review, Rewards, Family Progress;
   confirm notification strings resolve for app locale.

### Out of scope

- Translating vocabulary seed content
- New languages
- RTL layout

### Done when

- `./gradlew :app:assembleDebug :app:test` green
- No intentional English `message`/`error` in ViewModels without a string resource
- Profile language switch survives process death (platform locales API)

---

## 2. A3 — Release polish

### 2.1 Reminder → Review deep-link

**Today:** `ReminderWorker` PendingIntent opens `MainActivity` with no extras
(Home).

**Change:**

- Stable intent extra, e.g. `MainActivity.EXTRA_OPEN_DESTINATION = "review"`
  (value aligned with `Routes` / top destination keys).
- `ReminderWorker` sets the extra on the content Intent.
- `MainActivity` / nav host consumes it **once** when a user is signed in and
  navigates to Review; if signed out, ignore and stay on Login.

**Tests:** intent parsing does not crash; optional Compose smoke that the extra
selects Review.

### 2.2 Dedicated notification icon

- Add monochrome vector in `res/drawable/` (white silhouette, transparent
  background — status-bar safe).
- `ReminderWorker` uses it instead of `R.mipmap.ic_launcher`.
- Keep existing localized channel/title/body strings.

### 2.3 Deterministic Word of the Day

**Today:** DAO `ORDER BY ((id * 2654435761) % :prime) LIMIT 1` with a fixed prime
(`WordRepository` ponytail).

**Change:**

- Day-keyed selection: hash `(localEpochDay, userId)` into the visible word set
  so the same learner sees the same word all calendar day.
- Preserve visibility: `ownerUserId IS NULL OR ownerUserId = :userId`.
- Pure helper (domain or repository-adjacent) + DAO/repository update.
- Unit test: fixed day → fixed word.

### Out of scope for A3

- Self-rescheduling one-shot WorkManager (drift ponytail remains)
- Themes, mode-weighted XP, Star ledger

### Done when

- Notification tap opens Review when logged in
- Status bar uses vector icon
- WOTD stable for a given day in tests
- assembleDebug + unit tests green

---

## 3. A2 — Compose / regression tests

### Approach

Reuse existing instrumentation style: `createAndroidComposeRule` + MockK
ViewModels + `VocabQuestTheme`. Prefer interaction assertions over pixel
screenshots (no screenshot library in A4).

Query with:

```kotlin
composeRule.activity.getString(R.string.…)
// or contentDescription from string resources
```

so a zh-CN test configuration does not break CI.

### Coverage

| Screen | Assert |
|--------|--------|
| Home | Daily chest / next-step CTA from fake state |
| Review | Idle / empty-queue messaging; optional deep-link smoke |
| Rewards | Stars balance + shop nodes from `RewardsUiState` |
| Family Progress | Learner row + flair; error state uses string resource |
| Profile | Language chips; Family Progress contentDescription still navigates |

### Also (unit, cheap)

- `AppLanguage` edges (if not already complete in A1)
- Deep-link extra parsing
- WOTD day-key helper
- Reminder intent flag builder (if extracted)

### Out of scope

- Full nav-graph E2E, CameraX, WorkManager timing, R8 release UI
- Paparazzi / screenshot golden files (README future work stays deferred)

### Done when

- New/updated `androidTest`s green on available emulator/CI
- A1/A3 behaviors covered at least once where practical
- `./gradlew :app:assembleDebug :app:test` still green

---

## 4. Execution order & gates

```
A1 complete ──► A3 complete ──► A2 complete ──► ship checklist done
```

Do not start A2 until A1 string IDs and A3 intent/WOTD APIs are stable.
Prefer one phase per PR (or one commit series) for reviewability.

### Suggested file touch map

**A1:** `ui/**` ViewModels/screens still holding English copy; `res/values*`;
`ui/i18n/*`; `testutil/FakeAppContext*`; related unit tests.

**A3:** `ReminderWorker`, `MainActivity` / nav wiring, `Routes` if needed;
new `drawable` icon; `WordRepository` / `Daos` / WOTD helper + tests.

**A2:** `androidTest/.../ui/{home,review,rewards,familyprogress,profile}/*`;
fix hard-coded English contentDescriptions from A1.

---

## 5. Explicit non-goals (ponytails left alone)

- Exact daily reminder clock time (periodic WorkManager drift)
- Mode-weighted XP
- Full app themes / Word Isles map decor
- Star ledger history UI
- Quest calendar history
- Multi-module split / complete DataStore backup
- Screenshot / Paparazzi golden tests

---

## 6. Success criteria (A4 overall)

1. Parent can switch UI to 简体中文 and use core flows without English chrome.
2. Daily reminder tap lands in Review for a signed-in learner.
3. Notification icon is status-bar appropriate.
4. Word of the Day is stable for a given local day per user.
5. Critical screens have Compose regression tests keyed off string resources.
6. Evidence: assembleDebug + unit tests green; androidTests run when device available.
