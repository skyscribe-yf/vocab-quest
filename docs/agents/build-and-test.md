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

## P2P soft-launch smoke

Two-device, same-Wi-Fi checklist for `docs/specs/2026-07-23-local-family-p2p-design.md`. Requires
two physical Android devices (NSD/mDNS discovery does not work reliably on a single emulator or
over emulator-to-host networking) — treat as a **human follow-up**, not CI-automatable.

1. **Setup** — Install the debug/release build on both devices; join the **same Wi-Fi network**
   (no VPN, no client-isolation router mode); open the app on both and foreground the Family Play
   hub (discovery only runs while foregrounded).
2. **Discover** — Device A shows Device B in the nearby-devices list within ~10s; unpaired-device
   prompt is debounced (doesn't spam).
3. **Pair** — Accept pairing on both sides; confirm both devices land in the same family group
   with stable device IDs (re-pairing after app restart doesn't create duplicates).
4. **Two-way sync** — On Device A, complete a review/learn session for one profile; on Device B,
   confirm the same learner's progress (SM-2 due dates, XP, stars) syncs over within a few
   seconds. Repeat in the other direction. Kill/reopen one app mid-sync and confirm it resumes
   without duplicating events (tombstones respected).
5. **Race (Easy)** — Host an Easy race from Device A; Device B joins; both see personalized
   questions from their own best-match vocabulary (not a shared word set); play to completion;
   confirm standings rank by points, then fewer DNFs, then `learnerSyncId`.
6. **Race (Medium)** — Repeat with Medium (different timer/format).
7. **SM-2 isolation (critical)** — After both races, check each learner's SM-2 schedule (due
   dates, ease factor) and XP/stars/quest/streak counters are **unchanged by race outcome** —
   only normal learning-session grades affect them; race points must only affect the race
   `RaceStanding`/`RaceSummary`, never `Sm2` or `Xp`.
8. **Record** — Note pass/fail per step in the plan's Phase 5 row; if a step fails, file it as a
   blocker before marking Phase 5 done.

**Current status:** checklist written; no two physical devices available in this environment, so
the physical run is **deferred to a human**. Code-path review found no obvious compile/docs
blocker — `RaceScoring`/`RaceCoordinator` compute points independently of `Sm2`/`Xp`.

## Gaps (do not pretend these exist)

- Screenshot / golden tests — future work
- Managed device (`pixel2Api30`) is defined; prefer local unit + targeted androidTest for day-to-day
