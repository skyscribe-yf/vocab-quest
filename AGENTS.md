# AGENTS.md

## Project Identity

**Vocab Quest** is a gamified English vocabulary-learning Android app for children, built with
Kotlin + Jetpack Compose. It targets both phones and tablets, runs fully offline, and supports
multiple learner profiles on one device. The canonical feature set is the seven points in
`README.md` (adaptive UI, gamified learning + rewards, SM-2 forgetting curve with "what next",
multi-user, scan + CSV import, backup/restore, rich exploration).

## Stack

- Kotlin 2.0.21, AGP 8.5.2, JDK 17, compileSdk 35, minSdk 26.
- Jetpack Compose (BOM 2024.10.01), Material 3, Navigation-Compose, WindowSizeClass (adaptive).
- Hilt for DI, Room for persistence, DataStore for the active-user session, WorkManager ready.
- CameraX + ML Kit text recognition for scan-to-identify; kotlinx.serialization for backup JSON.
- No backend. Offline-first. Backup/restore is a local JSON snapshot.

## Architecture & Layering

Single `:app` module, package `com.vocablearn`. Dependencies flow inward: `ui` → `domain` → `data`.

- `ui/` — Compose screens, ViewModels (`@HiltViewModel`), theme, navigation. State via `StateFlow`
  collected with `collectAsStateWithLifecycle()`. Screens are stateless where possible (state
  hoisted into ViewModels); `Modifier` is the first optional param on reusable composables.
- `domain/` — pure Kotlin: `Sm2.kt` (SM-2 scheduler + XP rules), `NextStepRecommender.kt`
  (forgetting-curve-driven "what should I learn next"). No Android imports here.
- `data/` — Room (`local/`), repositories (`repository/`), CSV import (`csv/`), backup
  (`backup/`), seed data (`seed/`), `SessionManager` (DataStore active user).
- `di/AppModule.kt` — Hilt providers for the database, DAOs, and session.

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
5. **Forgetting curve is sacred.** All review grading flows through `domain/Sm2.kt`. Never
   hand-roll due-date math in a screen or repository; call the scheduler.
6. **Multi-user correctness.** Every per-user query must scope by `userId`. The active user comes
   from `SessionManager.currentUserId`; do not cache it in singletons.
7. **Backup is full-replace.** `BackupRepository.restore` wipes the DB first by design. Don't add
   partial-restore paths without explicit approval.
8. **Verify before claiming done.** Run `./gradlew :app:assembleDebug` (and unit tests where
   relevant) before declaring a change complete. Evidence before assertions.
9. **Ponytail.** Write the minimum correct code. Mark deliberate simplifications with a
   `// ponytail:` comment naming the ceiling and the upgrade path. Deletion over addition.

## Current Status / Known Simplifications

- Room `exportSchema = false` and `fallbackToDestructiveMigration` — flip on + add real migrations
  before release (`// ponytail:` in `VocabDatabase.kt` / `AppModule.kt`).
- Single `:app` module; multi-module split (`:core:*`, `:feature:*`) is future work.
- No password auth — profiles are shared-device, by design (not a security boundary).
- Review-reminder `WorkManager` job is wired (worker factory) but not yet scheduled.
- No screenshot/UI tests yet; unit tests cover pure domain logic where added.