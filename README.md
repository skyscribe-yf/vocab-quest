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
   adaptive practice modes (multiple choice, reverse choice, typed recall, cloze, listening)
   that still grade through SM-2. Word Isles adds a three-island map with five-question adaptive
   trails that can be resumed or abandoned while in progress, plus **The Lost Lexicon** — a
   six-episode story season with branching dialogue, preparation missions, and boss encounters.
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
   with pronunciation (platform TextToSpeech), examples, and tags.

## Architecture

Clean-ish layering in a single `:app` module (package `com.vocablearn`):

```
ui/         Compose screens + ViewModels + theme + navigation (presentation)
domain/     SM-2 scheduler, XP rules, "what next" recommender, practice engine, adventure
            story engine (pure Kotlin)
data/       Room entities/DAOs/db, repositories, CSV importer, backup, seed, session,
            adventure catalog (data)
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

## CSV import format

Required columns: `word`, `definition`. Optional: `phonetic`, `pos`, `example`,
`exampleTranslation`, `tags`, `difficulty` (1–5). See `app/src/main/assets/sample_words.csv`.

## Skills

Android agent skills are vendored under `.agents/skills/` (copied from the Mind Shield project)
and cover Compose, Material 3, adaptive layouts, Room, Hilt, CameraX/ML Kit, accessibility, and
more. Load the relevant `SKILL.md` before touching each area.

## Status

Initial scaffold — all seven features have a working implementation. Room schemas are exported
and migrations are covered by instrumentation tests. Goal-aware review reminders are scheduled
with WorkManager. Word Isles includes Season One (**The Lost Lexicon**): six offline story
episodes with branching dialogue and SM-2-backed encounters. Future work: multi-module split,
complete DataStore backup, and screenshot tests.