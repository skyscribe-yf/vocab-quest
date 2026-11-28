# Requirements

Load this before changing product behavior, stack versions, assets, or user-visible copy.

## Product

**Vocab Quest** is a gamified English vocabulary-learning Android app for children (phones +
tablets). Fully offline. Multiple learner profiles on one device.

Canonical feature set (`README.md`):

1. Full-screen adaptive UI (edge-to-edge; phone bottom nav / tablet rail via `WindowSizeClass`)
2. Gamified learning + rewards (XP, levels, streaks, badges, adaptive practice modes)
3. SM-2 forgetting curve + "what next" (due dates, home recommendation, 14-day forecast)
4. Multi-user profiles (independent progress; custom decks owned per learner)
5. Scan & CSV import (CameraX + ML Kit; learner-owned decks)
6. Backup & restore (full-replace JSON snapshot)
7. Rich exploration (search, decks, word-of-the-day, detail + TTS)

Shipped layers on top of those seven:

- Word Isles trails (five-question adaptive trails; landmarks cosmetic only)
- Stars / boosts / flair / daily+session chests (`domain/reward/`)
- Daily quests
- Family Progress (from Profile)
- EN / zh-CN UI (`AppLanguage`, `values` + `values-zh-rCN`)
- Light chrome themes unlocked by Isles stars (Sunrise / Lagoon / Ember)
- Deeper practice: sentence listening, speak-with-mic (typed fallback), passage reading (Explore)

## Stack (do not bump casually)

- Kotlin 2.0.21, AGP 8.5.2, JDK 17, compileSdk 35, minSdk 26, targetSdk 35
- Jetpack Compose BOM 2024.10.01, Material 3 + window-size-class, Navigation-Compose 2.8.3
- Hilt 2.51.1 (KSP), Room 2.6.1 (KSP, schema **v7**, exported under `app/schemas/`)
- DataStore 1.1.1 (session + settings), WorkManager 2.9.1 (goal-aware review reminders;
  deep-link via `MainActivity.EXTRA_OPEN_DESTINATION`)
- AppCompat 1.7.0 + `locales_config.xml` for per-app language
- CameraX 1.3.4, ML Kit text-recognition 16.0.1
- `kotlinx-serialization-json` 1.7.3, Coil 2.7.0
- No backend. Offline-first. Backup snapshot **version 9** (learning settings DataStore payload
  from v9, current unit from v10; rewards v6, themes v7, P2P v8; older snapshots normalized on restore)
- Release: R8 minify + resource shrink; keep rules in `app/proguard-rules.pro`

## Assets & copy

- CSV format + `sample_words.csv` → `app/src/main/assets/`
- Prefer stdlib / platform (`TextToSpeech`, `FileProvider`, AppCompat locales) over new libraries

## i18n

Supported UI languages: **English (`en`)** and **Simplified Chinese (`zh-CN`)**. Spec context:
[ship-readiness-design](../specs/2026-07-21-ship-readiness-design.md).

| Rule | Detail |
|------|--------|
| Locales | Declared in `res/xml/locales_config.xml`. Switch via `AppLanguage` + `AppCompatDelegate.setApplicationLocales` (Profile language chips). |
| String resources | Every user-visible string ships in **both** `res/values/strings.xml` and `res/values-zh-rCN/strings.xml`. No EN-only UI copy. |
| Compose | Prefer `stringResource(R.string…)` / `stringResource(id, …)`. Do not hardcode user-facing English (or Chinese) in UI code. |
| Domain / data | Stay Android-free. Persist and return **reason codes / enums**; map to `R.string` only in `ui/` (usually `LocalizedLabels.kt`). |
| Enums & landmarks | Badges, practice modes/styles, quests, flair, themes, islands, nav destinations, invalid-reason codes → `ui/i18n/LocalizedLabels.kt` with matching string resources in both locales. |
| Content language | Learner vocabulary (words, definitions, examples) stays English learning content; TTS pronunciation uses English (`Locale.US` in `WordSpeaker`). Do not localize the dictionary corpus. |
| Native labels | Language picker labels use each language's native script (`English` / `简体中文`) so users can find their language in any locale. |
| Length / layout | Chinese and long translations must fit child-friendly layouts; stress overflow on phones and tablets (`widthIn(max = 720.dp)`). |
| Tests | Prefer `R.string` / contentDescription over hard-coded English in Compose and ViewModel assertions. |
| New languages | Adding a locale requires `locales_config.xml`, a `values-*` strings tree, an `AppLanguage` entry, and dual coverage for every key — treat as an explicit product decision. |

## Hard product invariants

These are non-negotiable; see also [operating-rules.md](operating-rules.md).

| Invariant | Rule |
|-----------|------|
| Forgetting curve | All grading through `domain/Sm2.kt` (`Sm2.schedule`, `Xp.forGrade`). No hand-rolled due dates or XP. |
| Reward economy | Stars, boost prices, chest rolls only via `domain/reward/` + `RewardRepository` / `ThemeRepository`. |
| Isles / themes cosmetic | Landmarks and light themes never change SM-2, question selection, or XP. |
| Multi-user | Every per-user query scopes by `userId`. Shared vocab `ownerUserId = null`; custom content never leaks. |
| Backup | `BackupRepository.restore` is full-replace only. Bump snapshot version + validators together. |
| Child / tablet UX | Big targets, `RewardPalette` / theme palettes, `widthIn(max = 720.dp)`, long-string/RTL stress. |
| i18n | EN + zh-CN for all UI copy; domain/data stay string-resource-free; vocab corpus stays English. |
