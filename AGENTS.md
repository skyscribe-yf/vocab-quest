# AGENTS.md

## Project Identity

**Vocab Quest** is a gamified English vocabulary-learning Android app for children, built with
Kotlin + Jetpack Compose. It targets both phones and tablets, runs fully offline, and supports
multiple learner profiles on one device. The canonical feature set is the seven points in
`README.md` (adaptive UI, gamified learning + rewards, SM-2 forgetting curve with "what next",
multi-user, scan + CSV import, backup/restore, rich exploration).

## Stack

- Kotlin 2.0.21, AGP 8.5.2, JDK 17, compileSdk 35, minSdk 26, targetSdk 35.
- Jetpack Compose (BOM 2024.10.01), Material 3 + window-size-class, Navigation-Compose 2.8.3.
- Hilt 2.51.1 (KSP) for DI, Room 2.6.1 (KSP) for persistence, DataStore 1.1.1 for the
  active-user session, and WorkManager 2.9.1 for scheduled goal-aware review reminders.
- CameraX 1.3.4 + ML Kit text-recognition 16.0.1 for scan-to-identify.
- `kotlinx-serialization-json` 1.7.3 for backup JSON; Coil 2.7.0 for optional word images.
- No backend. Offline-first. Backup/restore is a local JSON snapshot.
- Release builds: R8 minify + resource shrink on, with keep rules in `app/proguard-rules.pro`
  (serialization, Room entities, ML Kit).

## Architecture & Layering

Single `:app` module, package `com.vocablearn`. Dependencies flow inward: `ui` → `domain` → `data`.

- `domain/` — pure Kotlin, **no Android imports**: `Sm2.kt` (SM-2 scheduler + the `Xp` reward
  object), `NextStepRecommender.kt` (forgetting-curve-driven "what should I learn next"),
  `Badge.kt` (badge enum + `fromKey` lookup), and `practice/` (mode selection, question
  factory, typed-answer checking, grade mapping).
- `data/` — Room (`local/`: `Entities.kt`, `Daos.kt`, `VocabDatabase.kt`), repositories
  (`repository/`: `Word`, `Review`, `User`), CSV import (`csv/CsvImporter.kt`), backup
  (`backup/BackupRepository.kt`), seed data (`seed/SeedData.kt`), `SessionManager.kt`
  (DataStore active user).
- `ui/` — Compose screens, ViewModels (`@HiltViewModel`), theme (`theme/`), navigation
  (`navigation/Routes.kt` is the single source of truth for destinations + arg keys;
  `NavGraph.kt` wires them). State via `StateFlow` collected with
  `collectAsStateWithLifecycle()`. Screens are stateless where possible (state hoisted into
  ViewModels); `Modifier` is the first optional param on reusable composables.
- `di/AppModule.kt` — Hilt providers for the database, DAOs, and session.

## Build & Verify

```bash
./gradlew :app:assembleDebug        # release: :app:assembleRelease (R8 on)
./gradlew :app:test                 # unit tests (domain: Sm2, Xp, NextStepRecommender)
./gradlew :app:installDebug         # device/emulator install
```

Requirements: Android SDK (compileSdk 35), JDK 17. CSV import format and `sample_words.csv`
live in `app/src/main/assets/`.

## Agent Operating Rules

1. **Load the relevant skill before touching an area.** Skills are vendored in
   `.agents/skills/` (copied from the Mind Shield project). Routing:
   - Compose UI / state hoisting / performance → `compose-ui`
   - Material 3 tokens / theme / adaptive → `android-material3-design-system`
   - Screen design, hierarchy, overflow/RTL safety → `android-mobile-frontend-design`
   - Project structure / DI / layers → `android-architecture`, `android-di-hilt`
   - Room → `android-room-database`; DataStore → `android-local-persistence-datastore`
   - CameraX / ML Kit → `android-media`; permissions → `android-permissions-activity-results`
   - Navigation → `android-navigation-best-practices`; ViewModels → `android-viewmodel`
   - Coroutines → `android-coroutines`; WorkManager → `android-background-work`
   - Accessibility → `android-accessibility`; testing → `android-testing`
   Read the `SKILL.md` (and `references/` when needed) **before** writing code in that area.
2. **Reuse before you write.** Check `ui/components/CommonComponents.kt` (`XpPill`, `StatCard`,
   `XpBar`, `StreakFlame`, `EmptyState`, `WordSpeaker`) and the repositories before adding new
   utilities. Don't reimplement what's a few files over.
3. **No new dependencies without justification.** The build already covers the seven features.
   Prefer stdlib / platform features (e.g. `TextToSpeech`, `FileProvider`) over new libraries.
4. **Keep it child-friendly and tablet-safe.** Vivid colors via `RewardPalette`, big touch
   targets, `widthIn(max = 720.dp)` for wide content, and stress for long strings/RTL.
5. **Forgetting curve is sacred.** All review grading flows through `domain/Sm2.kt` — both the
   scheduler (`Sm2.schedule`) and the reward economy (`Xp.forGrade`). Never hand-roll due-date
   or XP math in a screen or repository; call the scheduler.
6. **Multi-user correctness.** Every per-user query must scope by `userId`. Built-in and migrated
 shared vocabulary has `ownerUserId = null`; new custom decks and words belong to one learner and
 must never leak through search, queues, distractors, quests, or direct-id lookups. The active user
 comes from `SessionManager.currentUserId`; do not cache it in singletons.
7. **Backup is full-replace.** `BackupRepository.restore` wipes the DB first by design (FK-safe
   order, re-insert keeping original ids). Don't add partial-restore paths without explicit
   approval.
8. **Verify before claiming done.** Run `./gradlew :app:assembleDebug` and the domain unit
   tests before declaring a change complete. Evidence before assertions.
9. **Ponytail.** Write the minimum correct code. Mark deliberate simplifications with a
   `// ponytail:` comment naming the ceiling and the upgrade path. Deletion over addition.
   Non-trivial logic leaves one runnable check (the domain already does this: `Sm2Test`,
   `XpTest`, `NextStepRecommenderTest`).

## Current Status / Known Simplifications

- Room schemas are exported and migrations are explicit; continue adding a real migration for
  every future schema version.
- Single `:app` module; multi-module split (`:core:*`, `:feature:*`) is future work.
- No password auth — profiles are shared-device, by design (not a security boundary).
- Goal-aware review reminders are scheduled through `ReminderScheduler`; timing remains inexact
  because WorkManager periodic requests may drift.
- `WordRepository.wordOfTheDay` uses a prime multiplier to keep `ORDER BY` stable-ish
  (`// ponytail:`) — replace with a deterministic daily pick if reproducibility matters.
- Mode-weighted XP for production modes is intentionally deferred; all practice modes map to
  existing `ReviewGrade` and current `Xp.forGrade` values (`// ponytail:` upgrade path).
- Unit tests cover domain, repository, and ViewModel logic; instrumentation tests cover Room
  migrations, DAO behavior, backup/restore, and key Compose flows. Screenshot tests are future work.
- The Lost Lexicon story encounters reuse the five-question trail machinery (`// ponytail:`
  shorter 3-question encounters would need variable-length trails). Story choice outcomes affect
  dialogue and journal only, never SM-2 scheduling or XP.