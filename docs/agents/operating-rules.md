# Operating Rules

Load this at the start of any coding task. Pair with the topic docs in this folder, the
matching skill under `.agents/skills/`, and the topic **spec** from
[docs/README.md](../README.md) (do not wander `docs/`).

## 1. Load the right skill first

Skills are vendored in `.agents/skills/` (from the Mind Shield project). Read `SKILL.md`
(and `references/` when needed) **before** writing code in that area.

| Area | Skill |
|------|-------|
| Compose UI / state hoisting / performance | `compose-ui` |
| Material 3 tokens / theme / adaptive | `android-material3-design-system` |
| Screen design, hierarchy, overflow/RTL | `android-mobile-frontend-design` |
| Project structure / layers | `android-architecture` |
| Hilt DI | `android-di-hilt` |
| Room | `android-room-database` |
| DataStore | `android-local-persistence-datastore` |
| CameraX / ML Kit | `android-media` |
| Permissions | `android-permissions-activity-results` |
| Navigation | `android-navigation-best-practices` |
| ViewModels | `android-viewmodel` |
| Coroutines | `android-coroutines` |
| WorkManager | `android-background-work` |
| Accessibility | `android-accessibility` |
| Testing | `android-testing` |

## 2. Reuse before you write

Check `ui/components/` and the repositories before adding utilities. See the reuse map in
[architecture.md](architecture.md).

## 3. No new dependencies without justification

Prefer stdlib / platform features. The build already covers the product surface in
[requirements.md](requirements.md).

## 4. Child-friendly and tablet-safe

Vivid colors via `RewardPalette` / theme palettes, big touch targets, `widthIn(max = 720.dp)`,
stress long strings/RTL.

## 5. i18n (EN + zh-CN)

Full rules: [requirements.md § i18n](requirements.md#i18n). Spec:
[ship-readiness-design](../specs/2026-07-21-ship-readiness-design.md).

- Ship every new user-visible string in **both** `values/strings.xml` and
  `values-zh-rCN/strings.xml`.
- Map domain enums / reason codes through `ui/i18n/LocalizedLabels.kt` — never put
  `R.string` or Android `Context` into `domain/` or repositories' domain APIs.
- Learning vocabulary stays English; TTS stays English pronunciation.
- Tests should assert via `R.string` / contentDescription, not hard-coded English.

## 6. Forgetting curve is sacred

All review grading flows through `domain/Sm2.kt` — `Sm2.schedule` and `Xp.forGrade`. Never
hand-roll due-date or XP math in a screen or repository. Word Isles landmarks and light themes
stay cosmetic (no SM-2 / selection / XP side effects).

## 7. Multi-user correctness

Every per-user query must scope by `userId`. Built-in and migrated shared vocabulary has
`ownerUserId = null`; new custom decks and words belong to one learner and must never leak
through search, queues, distractors, quests, trails, rewards, or direct-id lookups.

Active user comes from `SessionManager.currentUserId` — do not cache it in singletons.
Goals / practice style / quest claims live in `SettingsManager` (also user-scoped).
Cancel reward observers on profile switch.

## 8. Reward economy is sacred

Stars, boost prices, and chest rolls live in `domain/reward/` (`RewardEconomy`, `BoostRules`).
Persist only through `RewardRepository` / `ThemeRepository`. Scope every query by `userId`.

## 9. Backup is full-replace

`BackupRepository.restore` wipes the DB first (FK-safe order, re-insert keeping original ids).
Snapshot is version 7 (rewards from v6, themes from v7). No partial-restore paths without
explicit approval. Keep validators / normalizers in sync when bumping.

## 10. Verify before claiming done

See [build-and-test.md](build-and-test.md). Evidence before assertions.

## 11. Ponytail

Write the minimum correct code. Mark deliberate simplifications with a `// ponytail:` comment
naming the ceiling and the upgrade path. Deletion over addition. Non-trivial logic leaves one
runnable check (domain already covers SM-2, XP, practice, reward economy, Word Isles, quests,
themes). Current ceilings: [status.md](status.md).
