# Status / Known Simplifications

Load this before planning refactors or "finishing" deferred work. Mark new ceilings with
`// ponytail:` in code and update this file when intentional.

## Current

- **UI design language pass:** every screen restyled against
  [`ui-design-language.md`](ui-design-language.md) — full M3 color roles (no default purple chrome),
  complete type scale, shared shape/spacing tokens, readable reward ink, and shared building blocks
  (`SelectChip`, `SectionHeader`, session chrome). Theme/palette decisions live in `ui/theme/`;
  new screens should read that doc before inventing spacing, radius or color.

- **Shipped 0.3.0:** [Curriculum study path](../plans/2026-08-23-curriculum-study-path.md) — unit picker + scoped Learn,
  seed examples for all Zhejiang packs, 26 unit passages, backup snapshot **v10**. Spec:
  [curriculum-study-path-design](../specs/2026-08-23-curriculum-study-path-design.md).
- **Former goal (complete):** [English learning production readiness](../plans/2026-07-23-english-learning-production-readiness.md)
  — all phases ✅. **Phase 1 content pack:** `ensureSeedLibrary` top-up; built-in decks are
    the Zhejiang Grade 7 Sem 1/2 + Grade 8 Sem 1 packs from PEP 2024 textbook PDFs
    (launch pack retired); 14 reading passages retargeted to that corpus. **Phase 3 pedagogy:** mode-weighted XP (`ModeXp`), optional phonetic on typed
    recall, speak-mode ASR coaching hints. **Phase 2 backup v9:** settings payload export +
    full-replace restore. **Phase 4 GitHub ship:** version/CHANGELOG + release smoke doc. **Phase 5
    P2P soft launch:** two-device smoke checklist written in
    [`build-and-test.md`](build-and-test.md#p2p-soft-launch-smoke); physical run deferred to a human
    (no two devices in this environment); code review found no SM-2/race-point blocker. Spec:
    [production-readiness-design](../specs/2026-07-23-english-learning-production-readiness-design.md).
- // ponytail: retired launch-pack decks may still exist on upgraded installs (built-in deck
  delete is not wired); new installs only seed Grade 7/8 packs.
- Room schemas exported through **v7**; every future schema bump needs a real migration **and**
  a matching backup snapshot bump + restore normalizer when tables change. Backup snapshot is
  currently **v10** (current unit + learning settings DataStore payload); bump validators with schema changes.
- Single `:app` module; multi-module split (`:core:*`, `:feature:*`) is future work.
- No password auth — profiles are shared-device by design (not a security boundary).
- Goal-aware review reminders via `ReminderScheduler` deep-link to Review; WorkManager periodic
  timing may drift.
- Rewards shop/closet, daily/session chests, and in-session boosts/hints are wired; Star grants
  and boost effects must stay behind `RewardRepository` settlement (no double-claim across
  process death / profile switch).
- Profile settings beginners' guide is re-enableable via `SettingsManager.settingsGuideWanted`
  (default on for first visit).
- **Family races award points only.** `RaceCoordinator` scores answers but never calls
  `submitReview` / `finishSession`, so a race does not move SM-2 due dates, award XP or stars,
  advance the streak, or settle quests — matching
  [local-family-p2p-design](../specs/2026-07-23-local-family-p2p-design.md) §Locked decisions 5.
  `RaceDoesNotTouchLearningProgressTest` guards this. Race question *selection* still reads the
  due/new queues.
- Unit tests cover domain, repository, and ViewModel logic; instrumentation covers migrations,
  DAOs, backup/restore, and key Compose flows.

## Intentional ceilings (`// ponytail:`)

| Topic | Ceiling | Upgrade path |
|-------|---------|--------------|
| Mode-weighted XP | Recognition vs production multipliers via `ModeXp`; Isles unchanged | Tune weights / more modes if needed |
| Typed recall | Hear-then-spell; phonetic off by default (`phoneticHintEnabled`) | Richer hints / IPA tooling |
| Word Isles art | Compose shapes + emoji/glyph landmark slots | Illustrated atlas painters |
| Light themes | Tint Isles + Home/nav accents; unlock from Isles stars only | Broader chrome if needed |
| Settings receipts | Per-day ownership keys retained indefinitely | Prune when settings growth hurts |
| Screenshot tests | None | Add golden / screenshot suite |
| DataStore in backup | Session-only keys outside v10 payload | Extend `SettingsSnapshot` if new prefs must round-trip |
| Current unit sync | DataStore only; not in Room `LearnerSettings` / P2P LWW | Mirror if families need the same selected unit |
| Sentence listening audio | TTS-only (no human audio packs) | Optional recorded clips later |
| Speech recognition | On-device ASR; typed fallback; WRONG/CLOSE coaching strings | Deeper accent/phoneme analysis |
| Passage reading content | 26 authored unit templates (no LLM) | Authoring tools / more packs |
| Spell check OCR | Cloud LLM OCR optional (MiMo `mimo-v2.5`, OpenAI-compatible) via `MIMO_API_KEY`; no on-device fallback in that mode | Local OCR / more providers if needed |
| Spell check unit picker | Textbook units only; "My Words" excluded | Owned-word scan path |
| Spell check wrong-word save | Persisted per word (not one batch transaction); dedupe via by-name deck reuse | Batch transaction when profiles grow |
| Learning reset (Profile) | Local-device only; P2P family peers keep their copy of pre-reset events | Cross-device reset protocol if families need it |
| Baseline profile | Generated on the Gradle-managed `pixel2Api30` emulator (`./gradlew :app:generateBaselineProfile`); the ColorOS test phone can't run it — it denies shell `pm grant` and `/data/misc/profiles` access, which the BaselineProfileRule needs. The `:baselineprofile` module targets SDK 32 so storage permissions stay install-time. | Use a stock emulator/device for regeneration |
