# Changelog

All notable changes to Vocab Quest are documented in this file.

## Unreleased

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
