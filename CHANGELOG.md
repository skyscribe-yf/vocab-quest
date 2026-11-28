# Changelog

All notable changes to Vocab Quest are documented in this file.

## Unreleased

### Sync

- Family sync no longer truncates: batches were capped at 200 records with no follow-up request,
  so a device that needed more kept the truncated set forever (learner events are never pruned,
  so an active learner crosses 200 events within weeks). Batches now carry `hasMore` + a keyset
  cursor and the receiver keeps asking until the stream ends.
- Projection rebuilds can no longer zero out a learner: XP is only ever raised by a rebuild, and
  a lower star total is applied only when the event log itself contains the spending that
  explains it.
- Manifests read events through a projection query (no `payloadJson`), and the frame limit was
  raised to 1 MiB — a manifest past ~1 800 records used to exceed 256 KB and dropped the
  connection on connect.
- `shouldApplyRemote` lost its unreachable delete-wins branch; its doc now states that equal
  Lamport counters are decided by device id, not by delete-wins.
- Backup restore inserts all words in one batch instead of row by row.

### Performance

- Baseline profile wired end-to-end (`:baselineprofile` module, `androidx.baselineprofile` 1.3.3,
  profileinstaller). Measured on a OnePlus 8T (Android 14) release build: cold start median
  **578 ms → ~520 ms (-10%)** and much tighter spread (535–657 ms → 510–554 ms). The generated
  profile lives in `app/src/release/generated/baselineProfiles/baseline-prof.txt`; regenerate with
  `./gradlew :app:generateBaselineProfile` (runs on the Gradle-managed `pixel2Api30` emulator).
- Startup hygiene: StrictMode (thread disk/network + leaked closables) in debug builds; the window
  background now matches the Compose surface color (light + `values-night`) so no white flash
  shows between splash exit and the first frame.
- Recomposition fixes: memoized the Word Isles unlock set and landmark labels, the Home forecast
  "today" bucket, and the Profile derived lists (other learners, locked badges).
- Contrast fix: the Home level-up overlay draws on a scrim with inverse ink instead of white text
  over the light home surface.

### UI

- Full design-language pass across every screen: complete Material 3 color roles (no more default
  purple chrome in navigation, chips, sheets), a full type scale, and one corner/spacing system.
- Readable "reward ink" variants so gold XP/star text passes contrast on light surfaces.
- Shared building blocks: `SelectChip`, `SectionHeader`, `LoadingLabel`, `SessionProgressHeader`,
  `SessionResultCard`/`ResultChip`/`SessionDoneCard` for Learn, Review, Word Isles trails and
  Spell Check; Home hero header and a wrapping quick-action grid (fixes clipped tile labels).
- Rules recorded in [docs/agents/ui-design-language.md](docs/agents/ui-design-language.md).

## 0.3.0

### Curriculum

- Learner-picked textbook unit (PEP 2024 G7S1 / G7S2 / G8S1 + My words).
- Learn introduces only unseen words from the current unit; Review stays due-anywhere.
- Example sentences + zh translations on all built-in seed words, with blank-field backfill.
- 26 unit-aligned reading passages replace the generic catalog.
- Backup snapshot **v10** round-trips `currentUnitId`.

## 0.2.0

### Content

- Built-in library top-up via `ensureSeedLibrary` (~270 words, 14 reading passages).

### Pedagogy

- Mode-weighted XP (`ModeXp`) for recognition vs production practice.
- Optional phonetic hints on typed recall (`phoneticHintEnabled`).
- Speak-mode on-device ASR with WRONG/CLOSE coaching hints.

### Backup

- Snapshot **v9**: learning settings DataStore payload in full-replace export/restore.

### Release

- Version bump and changelog for GitHub ship (production-readiness Phase 4).
