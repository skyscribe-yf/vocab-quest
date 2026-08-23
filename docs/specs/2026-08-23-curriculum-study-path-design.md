# Curriculum Study Path — Design Spec

**Date:** 2026-08-23  
**Target:** Vocab Quest school-week path for Zhejiang PEP 2024 junior-high vocabulary  
**User:** Kids / teen ESL learners on shared offline devices; parents using EN or zh-CN UI  
**Companion plan:** [docs/plans/2026-08-23-curriculum-study-path.md](../plans/2026-08-23-curriculum-study-path.md)

## Overview

The Zhejiang Grade 7 Sem 1/2 + Grade 8 Sem 1 seed packs are in the app (~1,258 headwords)
but they are not a school product yet: Learn is a global unseen queue, units exist only as
tags, every seed example is empty (so cloze / sentence listening fall back), and the 14
reading passages are generic stories.

This program turns those decks into a **curriculum study path**: pick a unit, learn its
unseen words, keep Review due-anywhere, and give every unit real examples plus one
aligned passage.

| Phase | Name | Outcome |
|-------|------|---------|
| **P0** | Domain catalog | `UnitCatalog` + stable ids for 26 textbook units and `my_words` |
| **P1** | Current unit + backup v10 | Per-profile DataStore key; snapshot **v10** round-trips it |
| **P2** | Scoped Learn | `newQueue` filter for Learn / Home only; trails and races stay global |
| **P3** | Picker + Home card | Explore picker; Home “this unit” card; EN + zh-CN copy |
| **P4** | Example backfill | Every seed word has an English example + zh translation; empty-field upgrade |
| **P5** | Unit passages | 26 unit-aligned passages replace the generic 14 |

## Locked product decisions

1. **Full school pack** — units + examples + unit-aligned passages in this program.
2. **All three existing decks** — G7S1, G7S2, G8S1. Every textbook unit gets examples and one passage.
3. **Home stays due-anywhere** — Review / SM-2 never wait on the current unit.
4. **Learner picks the unit** — persisted per profile. No parent-assign flow.
5. **Learn = unseen words in the current unit only** — no extra undued drills, no ungraded practice.
6. **Thin engine** — keep the three semester decks; units are the existing seed tags. No Room schema bump.
7. **My words** — last picker row; only `ownerUserId = this learner`. Textbook units never mix custom cards.

## Hard rules (unchanged)

- All grades flow through `Sm2.schedule` + `Xp.forGrade`. No hand-rolled due dates or XP.
- Stars / boosts / chests only via `domain/reward/` + `RewardRepository` / `ThemeRepository`.
- Every per-user path scopes by `userId`; custom vocab never leaks.
- Backup remains **full-replace**; bump snapshot version + validators + normalizers together.
- Domain stays Android-free; UI copy in both `values/strings.xml` and `values-zh-rCN/strings.xml`.
- Learning content (examples, passage bodies, vocabulary) stays English; UI is EN + zh-CN.

---

## Units

26 textbook units stay inside the three shared decks. Stable ids never change.

| Id | Pack | Seed tags | Textbook title |
|----|------|-----------|----------------|
| `g7s1_starter1` | G7S1 | `grade7,starter1` | Hello! |
| `g7s1_starter2` | G7S1 | `grade7,starter2` | Keep Tidy! |
| `g7s1_starter3` | G7S1 | `grade7,starter3` | Welcome! |
| `g7s1_u1` | G7S1 | `grade7,unit1` | You and Me |
| `g7s1_u2` | G7S1 | `grade7,unit2` | We're Family! |
| `g7s1_u3` | G7S1 | `grade7,unit3` | My School |
| `g7s1_u4` | G7S1 | `grade7,unit4` | My Favourite Subject |
| `g7s1_u5` | G7S1 | `grade7,unit5` | Fun Clubs |
| `g7s1_u6` | G7S1 | `grade7,unit6` | A Day in the Life |
| `g7s1_u7` | G7S1 | `grade7,unit7` | Happy Birthday! |
| `g7s2_u1` | G7S2 | `grade7s2,unit1` | Animal Friends |
| `g7s2_u2` | G7S2 | `grade7s2,unit2` | No Rules, No Order |
| `g7s2_u3` | G7S2 | `grade7s2,unit3` | Keep Fit |
| `g7s2_u4` | G7S2 | `grade7s2,unit4` | Eat Well |
| `g7s2_u5` | G7S2 | `grade7s2,unit5` | Here and Now |
| `g7s2_u6` | G7S2 | `grade7s2,unit6` | Rain or Shine |
| `g7s2_u7` | G7S2 | `grade7s2,unit7` | A Day to Remember |
| `g7s2_u8` | G7S2 | `grade7s2,unit8` | Once upon a Time |
| `g8s1_u1` | G8S1 | `grade8,unit1` | Happy Holiday |
| `g8s1_u2` | G8S1 | `grade8,unit2` | Home Sweet Home |
| `g8s1_u3` | G8S1 | `grade8,unit3` | Same or Different? |
| `g8s1_u4` | G8S1 | `grade8,unit4` | Amazing Plants and Animals |
| `g8s1_u5` | G8S1 | `grade8,unit5` | What a Delicious Meal! |
| `g8s1_u6` | G8S1 | `grade8,unit6` | Plan for Yourself |
| `g8s1_u7` | G8S1 | `grade8,unit7` | When Tomorrow Comes |
| `g8s1_u8` | G8S1 | `grade8,unit8` | Let's Communicate! |
| `my_words` | — | *(none)* | My words |

- **Default** if unset, blank, or unknown: `g7s1_starter1`.
- Seed `tags` stay the existing two-token strings. Catalog maps `id → tags` with **exact**
  equality (`words.tags = :tags`). Do not `LIKE '%unit1%'` (would collide if a later pack
  adds `unit10`).
- `my_words` is not a seed tag. It means `ownerUserId = :userId` and no progress row.

---

## Product behavior

### Current unit

Stored per profile in DataStore (`current_unit_$userId`). Survives process death. Profile
switch loads that profile’s unit. A parent changes it by opening that profile — no extra
Family Progress assigner.

Explore is the picker: pack (G7S1 / G7S2 / G8S1) then units, **My words** last. Home shows
a this-unit card (localized title, unseen remaining, Learn if unseen > 0, change-unit
always). Learn never asks “which unit?” mid-session.

### Learn

`LearnViewModel.start` loads `newQueue(userId, 10, scope)` for the resolved current unit.
Session size stays 10. Existing practice factory, SM-2 submit, boosts, and hints are
unchanged.

If the unit has no unseen words: keep today’s empty Learn path (`LearnPhase.DONE` + empty
copy). Copy must name the unit and offer **change unit** (Explore) and, when due > 0,
**review**. No XP, Stars, or SM-2 writes.

### Review and Home “what next”

`reviewQueue` / due count / 14-day forecast stay global. `NextStepRecommender` priority
is unchanged (due first). Only the **new-available** count passed into it becomes
unit-scoped, so “Learn N new words” means this unit.

### Callers that must stay unscoped

`TrailRepository` and `RaceCoordinator` keep calling `newQueue(userId, limit)` with **no**
scope. Word Isles and family races must not shrink to the current unit.

### Examples

Every built-in seed row gets:

- English `example` that contains the headword or phrase as a **whole word / whole phrase**
  (case-insensitive). Multi-word items such as `You're welcome` must appear as that phrase.
- Chinese `exampleTranslation` of that sentence.

Authoring bar: one natural classroom sentence, not a definition restated as “X means Y.”
Prefer the word in a form cloze can blank (the surface form stored in `text`).

**Upgrade:** `ensureSeedLibrary` backfills `example` / `exampleTranslation` on existing
shared rows matched by `syncId` **only when the stored field is blank**. Never overwrite a
parent or CSV edit.

### Passages

Replace `PassageCatalog`’s generic 14 texts with **one passage per textbook unit** (26).

- `Passage` gains `unitId` (catalog id). Passage `id` is `read_<unitId>` (stable).
- 2–4 sentences. `targetWords` has 2–3 headwords from **that unit**.
- Every target exists in the seed set, appears as a whole word in `body`, and belongs to
  that unit’s tag string.
- Explore reading lists all passages; **current unit first**, then catalog order.
- Settlement is unchanged: grade target words through `Sm2` / `Xp`. Completing a passage
  still records the passage id in DataStore.

`my_words` has no built-in passage.

---

## Architecture

No Room version bump. Units are tags + a pure Kotlin catalog.

```
ui/explore (picker)  ──► SettingsManager.currentUnitId
ui/home (card)       ──► UnitCatalog + newRemaining(scope)
ui/learn             ──► ReviewRepository.newQueue(userId, 10, scope)
domain/curriculum    ──► UnitCatalog, LearnScope, CurriculumUnit
data/local/Daos      ──► newQueueByTags / newQueueOwned
data/seed            ──► examples + blank-field backfill
domain/reading       ──► Passage.unitId + 26 texts
```

### Domain types

```kotlin
data class CurriculumUnit(
    val id: String,
    val pack: CurriculumPack,
    val sortIndex: Int,
    val seedTags: String?, // null only for MY_WORDS
)

enum class CurriculumPack { G7S1, G7S2, G8S1, MY_WORDS }

sealed class LearnScope {
    data class Textbook(val tags: String) : LearnScope()
    data object MyWords : LearnScope()
}

object UnitCatalog {
    const val DEFAULT_ID = "g7s1_starter1"
    const val MY_WORDS_ID = "my_words"
    val all: List<CurriculumUnit>
    fun byId(id: String): CurriculumUnit?
    fun resolve(id: String?): CurriculumUnit  // unknown → DEFAULT
    fun scopeFor(unit: CurriculumUnit): LearnScope
}
```

`scopeFor`: `seedTags == null` → `LearnScope.MyWords`, else `LearnScope.Textbook(tags)`.

### Persistence

- DataStore key `current_unit_$userId`. Missing / invalid → `UnitCatalog.DEFAULT_ID` on read.
- `setCurrentUnitId` persists only a catalog id (`resolve` first).
- **Not** added to Room `LearnerSettingsEntity` (would force schema v8). Ponytail: current
  unit is device-local; P2P progress still syncs; two devices may show different selected
  units until each learner picks.

### Backup v10

- `Snapshot.version` default **10**. Validator accepts `1..10`. Version `> 10` still rejects
  before wipe (update the androidTest that currently treats `10` as “future”).
- `UserSettingsPayload.currentUnitId: String? = null`.
- Export writes the stored id. Restore writes it through `SettingsManager`.
- Snapshots `< 10`: normalizer leaves `currentUnitId` null → app default.
- Unknown id in a v10 payload: persist as-is on restore; `resolve` defaults at read time
  (do not fail the whole backup).

### i18n

Unit titles and all new chrome (picker headings, Home card, empty Learn, My words) go
through `LocalizedLabels` + both string trees. Textbook English titles stay the learning
name; zh-CN strings are the parent-facing unit names (e.g. 七年级上 · 入门1 Hello!).

---

## Error handling

| Case | Behavior |
|------|----------|
| Blank / unknown `currentUnitId` | Read as `g7s1_starter1`. Do not crash. |
| Unit has zero unseen words | Empty Learn (no session rewards). Home due card still first if due > 0. |
| All textbook units exhausted | Learner picks another unit or My words, or reviews due words. |
| Sibling custom words | `newQueueOwned` uses this `userId` only. Existing visibility rules stand. |
| Shared word in a textbook unit | Learnable when that unit is current; never appears under My words. |
| Passage `startSession` with no visible targets | Existing `null` → reading UI empty/error, no SM-2 write. |
| Example missing the target | Cloze already falls back to typed recall; seed quality tests must reject this before ship. |
| Backfill vs edited example | Blank only. Non-blank stored example is sacred. |
| Profile switch mid-Learn | Existing `isCurrent` / generation guards; new profile loads its own unit. |
| P2P race / Isles trail | Unscoped `newQueue`; ignore current unit. |

---

## Testing

| Area | Proof |
|------|--------|
| `UnitCatalog` | 27 entries; unique ids; `resolve(null/junk) == DEFAULT`; `scopeFor` tags vs My words |
| DAO `newQueueByTags` | Returns only matching unseen shared words; does not return other units or owned words |
| DAO `newQueueOwned` | This learner’s custom unseen only; sibling private words excluded |
| Unscoped `newQueue` | Still shared + owned (existing `CustomVocabularyDaoTest`) |
| Learn VM | Calls scoped queue; empty unit → empty copy, no `submitReview` |
| Home | `recommendNext` new-count is unit-scoped; due still wins |
| Settings | Per-user isolation; invalid write coalesces to a catalog id |
| Backup | v10 export/import keeps `currentUnitId`; v9 normalizes to null; v11 rejected |
| Seed quality | Every seed word: non-empty example + translation; example contains target as whole word/phrase |
| Backfill | Empty row filled; non-empty row untouched |
| Passages | Size 26; unique ids; `unitId` in catalog (not `my_words`); targets ⊆ that unit; body contains each target |
| i18n | New keys exist in EN and zh-CN |

Verify: `./gradlew :app:assembleDebug :app:testDebugUnitTest`. DAO / backup paths: relevant
androidTest when a device is available.

---

## Success criteria

1. A learner can set a current unit; Learn only introduces that unit’s unseen words.
2. Due reviews from any unit still lead Home and Review.
3. All G7S1 / G7S2 / G8S1 seed words have usable examples; cloze / sentence listening no
   longer systematically fall back for this corpus.
4. Each of the 26 units has one passage; reading list leads with the current unit.
5. Upgrades backfill blank examples without wiping progress or parent edits.
6. Backup v10 restores the current unit; SM-2 / XP / Stars unchanged.

## Explicit non-goals

- Play Store listing, privacy hosting, Play App Signing
- Grade 8 Sem 2 / Grade 9 / other editions
- Parent-assign homework or Family Progress unit lock
- Review locked to the current unit
- Ungraded extra practice
- Room unit table / one deck per unit / JSON asset rewrite
- P2P sync of `currentUnitId`
- Human audio packs, LLM passages, illustrated storybook art
- Built-in deck delete for leftover launch-pack decks (existing ponytail)

## Ponytails this program adds

- `// ponytail:` current unit is DataStore-only (not Room `LearnerSettings` / P2P LWW).
- `// ponytail:` passage catalog is still authored templates (26 unit texts, no LLM).
- `// ponytail:` retired launch-pack decks may still exist on upgraded installs.
