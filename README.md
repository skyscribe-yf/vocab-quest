# Vocab Quest

A gamified English vocabulary-learning app for kids, built for Android phones **and** tablets
with Jetpack Compose. Children learn words through a quiz game, earn XP and badges, keep a daily
streak, and follow a spaced-repetition (forgetting-curve) schedule that always tells them what to
do next. Multiple learners share one device, each with their own progress. Add words by scanning
real-world text with the camera, importing a CSV, or browsing the built-in library. Back up and
restore everything to a single file.

## Features

1. **Full-screen, adaptive UI** — edge-to-edge; phones get a bottom nav bar, tablets get a side
   navigation rail, driven by `WindowSizeClass`.
2. **Gamified learning + rewards** — XP, levels, streaks, badges, celebration animations, and
   adaptive practice modes (multiple choice, reverse choice, typed recall, cloze, listening,
   sentence listening, speak) that still grade through SM-2. Explore also offers short
   vocab-based **passage reading** with comprehension checks. Word Isles adds a three-island
   map with five-question adaptive trails that can be resumed or abandoned while in progress.
3. **Forgetting curve + "what next"** — an SM-2 spaced-repetition scheduler
   (`domain/Sm2.kt`) drives per-word due dates; the home dashboard recommends the next action
   (review due → learn new → explore) and shows a 14-day due-forecast chart.
4. **Multi-user** — every learner on the device is a profile; the active user is stored in
   DataStore and each has independent progress, XP, streak, badges, and custom vocabulary.
   Built-in content stays shared, while new scanned/CSV decks are visible only to their owner.
5. **Scan & import** — CameraX + ML Kit on-device text recognition turns real-world text into
   editable card drafts with a required meaning and deck assignment; CSV import accepts a
   `word,definition,...` file via the system file picker into a learner-owned deck.
6. **Backup & restore** — one JSON snapshot of the whole DB, exportable to a file and shareable
   via FileProvider; restore replaces the DB.
7. **Rich exploration** — search, browse by deck, word-of-the-day, and a full word detail screen
   with pronunciation (platform TextToSpeech by default, optional MiMo cloud voice), examples,
   and tags.

## Architecture

Clean-ish layering in a single `:app` module (package `com.vocablearn`):

```
ui/         Compose screens + ViewModels + theme + navigation (presentation)
domain/     SM-2 scheduler, XP rules, "what next" recommender, practice engine (pure Kotlin)
data/       Room entities/DAOs/db, repositories, CSV importer, backup, seed, session (data)
di/         Hilt module
```

- **DI**: Hilt (`@HiltAndroidApp`, `@HiltViewModel`, `@InstallIn(SingletonComponent)`).
- **State**: `StateFlow` in ViewModels, collected with `collectAsStateWithLifecycle()`.
- **Persistence**: Room (`VocabDatabase`) + DataStore (active user session).
- **Offline-first**: no backend; backup/restore is local JSON.

## Build

Requirements: Android SDK (compileSdk 35, minSdk 26), JDK 17.

```bash
./gradlew :app:assembleDebug
```

Install on a device/emulator:

```bash
./gradlew :app:installDebug
```

## Optional MiMo cloud TTS

Platform TextToSpeech remains the offline default. To enable the optional MiMo v2.5 cloud voice
for local builds, copy `.env.example` to a root `.env` file and set `MIMO_API_KEY`. Leave it blank
to keep cloud TTS disabled; the app automatically falls back to platform TTS if a cloud request
fails.

Successful MiMo WAV files are kept only in app-private device storage (`files/mimo_tts`) for faster
replay. The cache is shared by profiles, excluded from backups, and bounded to 40 files or 20 MiB;
it is least-recently-used evicted. When cloud TTS is enabled, Profile lets you choose from MiMo's
documented voices and clear downloaded voices. Clearing removes the cached files, so the next cache
miss regenerates the pronunciation.

`MIMO_API_KEY` is injected into `BuildConfig` for convenience, which is **not secret storage**:
any key embedded there can be recovered from an APK. Use only a non-production or tightly
restricted MiMo key, never a broadly privileged production credential.

## CSV import format

Required columns: `word`, `definition`. Optional: `phonetic`, `pos`, `example`,
`exampleTranslation`, `tags`, `difficulty` (1–5). See `app/src/main/assets/sample_words.csv`.

## Skills & agent docs

Android agent skills are vendored under `.agents/skills/` (copied from the Mind Shield project)
and cover Compose, Material 3, adaptive layouts, Room, Hilt, CameraX/ML Kit, accessibility, and
more. Load the relevant `SKILL.md` before touching each area.

Agent prompts live under `docs/agents/`; design specs / plans under `docs/specs/` and
`docs/plans/`. Start from `AGENTS.md` or the topic index in `docs/README.md`.

## Status

**0.2.0** — seed content pack (~270 words, 14 passages), pedagogy (mode XP, phonetic toggle,
ASR coaching), and backup snapshot v9 (settings DataStore). All seven features remain wired;
Room schemas exported with instrumentation-tested migrations. Goal-aware review reminders use
WorkManager. Future work: multi-module split and screenshot tests.
