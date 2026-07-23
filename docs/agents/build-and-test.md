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

## Gaps (do not pretend these exist)

- Screenshot / golden tests — future work
- Fuller DataStore-inclusive backup — future work
- Managed device (`pixel2Api30`) is defined; prefer local unit + targeted androidTest for day-to-day
