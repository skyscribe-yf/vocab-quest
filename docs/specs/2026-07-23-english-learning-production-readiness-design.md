# English Learning Production Readiness — Design Spec

**Date:** 2026-07-23  
**Target:** Vocab Quest production-ready for English learning (content + durability + pedagogy + GitHub ship)  
**User:** Kids / teen ESL learners on shared offline devices; parents using EN or zh-CN UI  
**Companion plan:** [docs/plans/2026-07-23-english-learning-production-readiness.md](../plans/2026-07-23-english-learning-production-readiness.md)

## Overview

Learning features (SM-2, adaptive practice, sentence listening, speak, passage reading,
rewards, i18n, reminder deep-link) already ship. This program closes the gaps that block
calling the product **production-ready for English learning**: thin corpus, incomplete
backup of settings, deferred pedagogy polish, and GitHub release hygiene. Family P2P is
**soft-launch only**.

| Phase | Name | Outcome |
|-------|------|---------|
| **P1** | Content pack | ~250–300 seed words across the five existing decks; ~10–15 passages; idempotent seed top-up for upgrades |
| **P2** | DataStore backup | Goals, practice style, quest claims, passage progress, and related prefs survive full-replace restore (snapshot **v9**) |
| **P3** | Pedagogy polish | Mode-weighted XP; optional phonetic on hear-then-spell; ASR coaching hints |
| **P4** | GitHub ship | Version bump, `CHANGELOG.md`, release workflow path, device smoke checklist |
| **P5** | P2P soft launch | Two-device smoke checklist; harden **only** if smoke finds blockers |

## Locked product decisions

1. **Content scale** — Modest: ~250–300 words (thicken existing five decks) + ~10–15 passages.
2. **Distribution** — GitHub release ready (tag → AAB artifact). Play Console listing / privacy hosting are follow-ups, not this goal.
3. **Pedagogy** — Mode-weighted XP, phonetic toggle, and ASR coaching are **in scope**.
4. **Family P2P** — Soft launch: write and run smoke; fix blockers only.
5. **Corpus language** — Learning content stays English; UI remains EN + zh-CN.

## Hard rules (unchanged)

- All grades flow through `Sm2.schedule` + `Xp.forGrade` (weighted XP still returns a long via `Xp`, never hand-rolled due dates).
- Stars / boosts / chests only via `domain/reward/` + `RewardRepository` / `ThemeRepository`.
- Every per-user path scopes by `userId`; custom vocab never leaks.
- Backup remains **full-replace**; bump snapshot version + validators + normalizers together.
- Domain stays Android-free; mic / TTS stay in `ui/` (+ thin helpers).
- New UI strings in both `values/strings.xml` and `values-zh-rCN/strings.xml`.

---

## P1 — Content pack

### Intent

Make daily study feel real: enough built-in words and short passages that listening, cloze,
speak, and reading tracks have material without requiring CSV import on day one.

### Corpus

- Keep decks: Academic Core, Science & Tech, Daily Life, Emotions & Ideas, Exam Boost.
- Grow total seed words to **~250–300** (roughly +30–40 per deck from ~100 today).
- Keep `SeedData.w(...)` shape: phonetic, POS, definition, English example, zh example
  translation, difficulty, tags.
- Prefer examples that contain the target as a **whole word** so sentence listening / cloze
  can use them.

### Passages

- Expand `PassageCatalog` to **10–15** short texts.
- Each `targetWords` entry must exist in the seed set.
- No LLM generation; no illustrated storybook pipeline.

### Upgrade path for existing installs

`seedIfEmpty()` alone does not grow DBs that already seeded. Ship an **idempotent top-up**:
add missing shared seed words / decks by stable `syncId` without wiping progress.

CSV import remains the parent path for school lists.

### Explicit ceilings

- Human audio packs deferred (TTS only).
- No CEFR tagging UI in this program (difficulty 1–5 on words remains).

---

## P2 — DataStore-inclusive backup

### Intent

A restored backup must restore learning **preferences**, not only Room tables.

### Approach

- Current Room snapshot is **v8**. Bump backup snapshot to **v9** with a portable
  settings payload in the same JSON file.
- Include per-user (and device-global where applicable) DataStore keys used by
  `SettingsManager` / session that affect learning: goals, practice style, quest claim /
  settlement ownership, quest lineup / high-water, completed passages, settings guide flag,
  reminder prefs, and the new phonetic toggle from P3.
- Restore: full-replace Room as today, then **replace** DataStore keys for users in the
  snapshot (no merge of stale local prefs with restored users).
- Older snapshots (< 9): normalize to empty/default settings payload.
- After restore, active user: prefer previous `currentUserId` if still present, else first
  user in the snapshot.

### Out of scope

- Partial restore; cloud settings sync; pruning old quest receipt keys (existing ponytail).

### Tests

- Unit: serialize / validate / normalize v8→v9.
- androidTest: goals + passage completions survive export → restore.

---

## P3 — Pedagogy polish

### Mode-weighted XP

- Extend `domain` XP API so callers can pass `PracticeMode` (or a small weight helper).
- Production / deeper modes (typed, cloze, speak, sentence listening) pay slightly more than
  early recognition; boosts remain session multipliers only.
- Unit tests lock the weight table. Isles / themes stay cosmetic.

### Phonetic in hear-then-spell

- Per-user DataStore setting, default **off** (phonetic can leak spelling).
- When on, typed-recall prompts may show `phonetic`.
- EN + zh-CN UI; setting included in v9 backup.

### ASR coaching

- On `SPEAK` miss / near-miss, show short child-friendly coaching strings from match result
  via `LocalizedLabels` / `R.string`.
- Keep typed fallback when mic / ASR unavailable.
- No cloud ASR; no phoneme-level engine (ponytail remains).

---

## P4 — GitHub ship

- Bump `versionName` / `versionCode` off `0.1.0` / `1` (e.g. `0.2.0` / `2` at cut time).
- Add root `CHANGELOG.md` for `.github/workflows/release.yml` note extraction.
- Document tag → release artifact path.
- Device / manual smoke: EN + 简体中文 core flows; reminder → Review; listen + speak (+ typed
  fallback); backup after P2; passage reading.

### Out of scope

- Play Console listing, privacy policy hosting, Play App Signing enrollment (checklist
  follow-ups only).

---

## P5 — Family P2P soft launch

- Write two-device same-Wi‑Fi smoke: discover → pair → sync → race.
- Harden **only** if smoke finds blockers.
- Crypto ponytail (Keystore-wrapped EC + ECDH → AES-GCM) stays.

---

## Suggested ship order

```
P1 content ──► P2 backup ──► P3 pedagogy ──► P4 GitHub ship ──► P5 P2P smoke
```

P3 phonetic setting should land before or with P2 payload finalization so v9 includes it
(settings key can be added in P3 and covered by P2 tests if P2 lands first with a reserved
slot — prefer **P2 after P3 keys exist**, or implement P2 export of known keys and add
phonetic in P3 with a follow-up assertion). Recommended: **P1 → P3 (phonetic key) → P2 → P4 → P5**,
or keep P1 → P2 → P3 and extend v9 payload when phonetic ships (one snapshot bump only if
P2 waits for P3). **Lock for implementation:** P1 → P3 → P2 → P4 → P5 so backup v9 includes
phonetic from day one of the bump.

---

## Success criteria

1. Seed library ~250–300 words; passages 10–15; upgrades top up without wipe.
2. Export → restore preserves Room **and** learning DataStore prefs (v9).
3. Mode-weighted XP, phonetic toggle, ASR coaching live and tested; SM-2 unchanged.
4. Tagged GitHub release path works (`CHANGELOG` + version bump + `bundleRelease`).
5. P2P smoke checklist written and executed; blockers fixed only if found.

## Explicit non-goals

- Play Store listing completion
- Multi-module split / screenshot goldens / illustrated Isles art
- Human-narrated audio packs / LLM passages
- Exact-alarm WorkManager redesign
- Full mutual-TLS P2P crypto
