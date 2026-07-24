# Build & Test

Load this before claiming a change complete, adding tests, or changing CI/build config.

## Commands

```bash
./gradlew :app:assembleDebug        # release: :app:assembleRelease (R8 on)
./gradlew :app:test                 # unit tests (domain + repository + ViewModel)
./gradlew :app:installDebug         # device/emulator install
```

Requirements: Android SDK (compileSdk 35), JDK 17.

**Verify before claiming done.** Run `:app:assembleDebug` and the relevant unit tests.
Evidence before assertions — do not declare success from compile alone when logic changed.

## Unit tests (`app/src/test`)

Cover domain, repository, and ViewModel logic. Non-trivial logic should leave at least one
runnable check. Existing anchors include:

| Area | Examples |
|------|----------|
| SM-2 / XP | `Sm2Test`, `XpTest`, `NextStepRecommenderTest` |
| Practice | `PracticeModeSelectorTest`, `PracticeQuestionFactoryTest`, `AnswerCheckTest`, … |
| Reward | `RewardEconomyTest`, `BoostRulesTest`, `RewardRepositoryTest` |
| Word Isles / theme | `WordIslesTest`, `AppThemeTest`, `TrailRepositoryTest` |
| Quests | `DailyQuestGeneratorTest`, `QuestDayTest`, `QuestRefreshScheduleTest`, … |
| Backup | `BackupSnapshotTest`, `BackupSnapshotValidatorTest` |
| Settings / family | `SettingsManagerTest`, `FamilyProgressRepositoryTest` |
| UI VMs | `HomeViewModelTest`, `ReviewViewModelTest`, `RewardsViewModelTest`, … |

## Instrumentation tests (`app/src/androidTest`)

Cover Room migrations, DAO behavior, backup/restore, and key Compose flows
(e.g. Home, Review, Rewards, Word Isles, Family Progress, Profile, practice views).

Room schema JSON for migration tests is under `app/schemas/` (wired into androidTest assets).

## GitHub release smoke

Cut a release by pushing an annotated tag `vX.Y.Z` that **exactly matches** `versionName` in
`app/build.gradle.kts`. On tag push, [`.github/workflows/release.yml`](../../.github/workflows/release.yml)
runs **lint**, **unit tests** (`testDebugUnitTest`), and **`bundleRelease`**, uploads the AAB and
ProGuard mapping, then opens a GitHub Release.

### Manual device smoke (before or right after tagging)

Install the release artifact (or a local `assembleRelease` build) and spot-check:

| Check | What to verify |
|-------|----------------|
| **Locales** | Core flows in **EN** and **zh-CN** (profile switch or system locale). |
| **Reminder → Review** | Notification / reminder path lands in Review and cards work. |
| **Listen / speak** | Listen and speak practice modes; confirm **typed fallback** when mic/TTS unavailable. |
| **Backup** | Export/import backup on a build with **Room v9+** schema (round-trip, no data loss). |
| **Passage reading** | Open a passage, read through, exit without crash or stuck state. |

**Play Store listing** (screenshots, store copy, rollout) is a **follow-up** — out of scope for this
GitHub-release checklist.

## Gaps (do not pretend these exist)

- Screenshot / golden tests — future work
- Managed device (`pixel2Api30`) is defined; prefer local unit + targeted androidTest for day-to-day
