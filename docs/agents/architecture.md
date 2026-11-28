# Architecture

Load this before changing packages, DI, navigation, persistence, or layer boundaries.

## Module & dependency direction

Single `:app` module, package `com.vocablearn`.

```
ui/  →  domain/  →  data/
di/                 (Hilt providers)
```

Dependencies flow **inward**. `domain/` is pure Kotlin — **no Android imports**.

## `domain/`

| Area | Responsibility |
|------|----------------|
| `Sm2.kt` | SM-2 scheduler + `Xp` reward object |
| `NextStepRecommender.kt` | Forgetting-curve "what next" |
| `Badge.kt` | Badge enum + `fromKey` |
| `DailyGoal.kt`, `WordOfTheDay.kt` | Goal helpers / WOTD stability |
| `practice/` | Mode selection (MIXED includes listening + speak), question factory (typed recall = hear-then-spell; sentence listening), answer/speech match, grade mapping |
| `reading/` | Seeded passages + reading question builder (cosmetic Isles unaffected) |
| `reward/` | `RewardEconomy`, `BoostRules` / `BoostType`, `FlairCatalog` |
| `wordisles/` | Island unlock + trail star rules (landmarks cosmetic) |
| `quest/` | Daily quest lineup / refresh schedule |
| `theme/` | `AppThemeId` unlock by total Word Isles stars |
| `curriculum/` | PEP unit catalog, learn scopes (textbook tags vs My words) |

## `data/`

| Area | Responsibility |
|------|----------------|
| `local/` | `Entities.kt`, `RewardEntities.kt`, `Daos.kt`, `VocabDatabase.kt` (v7; `MIGRATION_1_2`…`MIGRATION_6_7`) |
| `repository/` | `Word`, `Review`, `User`, `Reward`, `Theme`, `Trail`, `Quest`, `FamilyProgress`, `Reading` |
| `csv/`, `backup/`, `seed/` | Import, full-replace snapshot, seed data |
| `SessionManager` | DataStore active user — do not cache in singletons |
| `SettingsManager` | Per-user goals / practice style / quest settlement / completed passages; device reminder prefs; settings beginners' guide flag |
| `work/` | `ReminderScheduler`, `ReminderWorker` |

## `ui/`

- Feature folders: `home`, `learn`, `review`, `explore`, `reading`, `scan`, `backup`, `profile`, `login`,
  `wordisles`, `rewards`, `familyprogress`, `familyplay`
- Shared: `components/` (+ `components/practice/`), `theme/`, `i18n/` (`AppLanguage`,
  `LocalizedLabels` — see [requirements.md § i18n](requirements.md#i18n))
- Navigation: `navigation/Routes.kt` is the single source of truth for destinations + arg keys;
  `NavGraph.kt` wires them. Also `AdaptiveScaffold`, `AppRoot`.
- State: `StateFlow` in `@HiltViewModel`s, collected with `collectAsStateWithLifecycle()`.
- Screens are stateless where possible (state hoisted into ViewModels).
- `Modifier` is the first optional param on reusable composables.

## `di/AppModule.kt`

Hilt providers for the database (**all** migrations registered), DAOs, session, settings, clock.

## Reuse map (prefer these over new utilities)

`ui/components/`: `XpPill`, `StatCard`, `XpBar`, `StreakFlame`, `EmptyState`, `DailyGoalRing`,
`QuestCard`, `DailyChestCard`, `BadgeCard`, `WordSpeaker`, `WordListener`, `practice/PracticeQuestionView`.

Check repositories before inventing new data access paths.
