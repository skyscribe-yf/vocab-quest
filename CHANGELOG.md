# Changelog

All notable changes to Vocab Quest are documented in this file.

## Unreleased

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
