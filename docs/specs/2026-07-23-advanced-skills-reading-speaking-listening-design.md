# Advanced Skills — Reading, Speaking & Deeper Listening — Design Spec

**Date:** 2026-07-23  
**Target:** Vocab Quest learning-depth iteration (beyond word-only practice)  
**User:** Child / teen ESL learners on shared offline devices  
**Companion plan:** [docs/plans/2026-07-23-advanced-skills-reading-speaking-listening.md](../plans/2026-07-23-advanced-skills-reading-speaking-listening.md)

## Overview

Vocab Quest already ships strong **word-level** practice (recognition, reverse choice,
hear-then-spell typed recall, sentence cloze, word listening). This iteration adds three
**advanced skill tracks** that still hang off known vocabulary and still grade into SM-2:

1. **Deeper listening** — hear a *sentence* (or short clip built from TTS), then choose
   meaning / fill a blank — not only an isolated word.
2. **Speech production** — “say the word” with on-device speech recognition (mic).
3. **Passage reading** — short texts built from (or tightly around) known vocab, with
   comprehension checks that still settle through `Sm2` / `Xp`.

All three stay **offline-first**, child-friendly, multi-user scoped, and EN+zh-CN for UI
copy. Learning content (passages, prompts, expected spoken forms) stays English.

---

## Current baseline (do not regress)

| Mode | Skill signal today |
|------|--------------------|
| `MULTIPLE_CHOICE` / `REVERSE_CHOICE` | Word ↔ meaning recognition |
| `LISTENING` | Hear **word** → pick definition |
| `TYPED_RECALL` | Hear-then-spell (definition + audio) |
| `CLOZE` | One example sentence with `_____` |
| TTS (`WordSpeaker`) | Playback only — no learner speech |

`MIXED` adaptive selection today escalates recognition → typed/cloze and does **not**
include `LISTENING` unless the learner locks `PracticeStyle.LISTENING`. Word Isles
`Listening Lagoon` is cosmetic only.

---

## Shared product rules

1. **Forgetting curve is sacred** — every graded item maps to `ReviewGrade` via
   `PracticeGrading` (or a thin sibling), then `ReviewRepository.submitReview` →
   `Sm2.schedule` + `Xp.forGrade`. No hand-rolled due dates / XP.
2. **Domain stays Android-free** — speech / mic / TTS live in `ui/` (or a thin
   `data`/`media` helper); domain receives normalized text / match results.
3. **Multi-user** — every queue, passage progress, and speech attempt scopes by
   `userId`; custom vocab never leaks into distractors or shared passages.
4. **i18n** — all new UI strings in `values/` + `values-zh-rCN/`; enums through
   `LocalizedLabels.kt`.
5. **No new dependencies without justification** — prefer platform
   `SpeechRecognizer` / `RecognizerIntent` and existing `TextToSpeech`.
6. **Ponytails** — mark intentional ceilings with `// ponytail:` and update
   `docs/agents/status.md`.

---

## Skill 1 — Deeper listening

### Intent

Train **sentence-level listening comprehension** using vocabulary the learner already
owns (example sentences, later short TTS phrases).

### Modes / prompts (proposed)

| Mode (name TBD) | Prompt | Answer | Grade |
|-----------------|--------|--------|-------|
| `LISTENING_CLOZE` | TTS speaks the full example; UI shows blanked sentence (or hides text) | Type the missing word | `AnswerCheck` → EXACT/CLOSE/WRONG |
| `LISTENING_MEANING` | TTS speaks the example sentence (word text hidden) | Pick definition / paraphrase | Choice → GOOD/AGAIN |

`LISTENING` (word → definition) remains for early mastery and as fallback when the
example is missing or unsuitable for cloze.

### Pedagogy

- Gate on `repetitions` / mastery similar to production: first exposures stay word-level
  `LISTENING` or recognition; sentence listening appears after
  `PracticeModeSelector.PRODUCTION_REPS` (or a dedicated constant).
- Prefer the word’s `example` when it contains the target as a whole word; otherwise
  fall back to word-level `LISTENING`.
- Optional later: include sentence listening in default `MIXED` (today’s gap).

### Explicit ceilings

- No pre-recorded human audio packs in v1 (TTS only).
- No multi-speaker dialogue / full podcast episodes.
- No offline ASR for listening (playback only).

---

## Skill 2 — Speech production (“say it”)

### Intent

Close the speaking gap: learner **produces** the English word aloud; the app grades
via platform speech recognition.

### Mode (proposed)

| Mode | Prompt | Answer | Grade |
|------|--------|--------|-------|
| `SPEAK` | Show definition (and/or hear model TTS once); mic button | Recognized transcript vs target word | Fuzzy match → `ReviewGrade` |

### Platform notes

- Permission: `RECORD_AUDIO` (runtime); deny path must remain usable (skip mode /
  fall back to typed recall — never hard-block Learn/Review).
- Prefer `SpeechRecognizer` / `RecognizerIntent` with `Locale.US` to match TTS.
- Domain API: `SpeechMatch.match(transcript, expected) → EXACT | CLOSE | WRONG`
  (reuse `AnswerCheck` normalization where possible; allow multi-hypothesis best match).
- Child UX: large mic target, clear listening / heard / try-again states, no raw
  error stack traces.

### Explicit ceilings

- Word-level only in v1 (not full sentence oral reading).
- No cloud ASR dependency; on-device availability varies by device — always have a
  non-speech fallback.
- No accent coaching / phoneme scoring beyond fuzzy text match.

---

## Skill 3 — Passage reading + comprehension

### Intent

Move from one-line cloze to **short passages** that recycle known words, then ask
comprehension questions that still feed SM-2 for the *target words* involved.

### Content model (proposed)

- Seeded or generated **passages** (2–5 short sentences) tagged with `targetWordIds`
  and optional `deckId` / CEFR-ish difficulty.
- Progress: which passages a user completed (user-scoped). Prefer additive Room
  tables + backup snapshot bump when persistence is required.
- Session flow: Read passage → 2–3 questions (detail / meaning / cloze-from-passage)
  → settle grades for touched word ids.

### Question types (v1)

1. **Detail choice** — “Which word means … in the story?” / “What did X do?”
2. **Vocab in context** — highlight a sentence; pick meaning of the target word
3. **Passage cloze** — blank one known word inside the passage

All map to existing `PracticeQuestion` shapes where possible, or a thin
`ReadingQuestion` DTO that the UI can render with shared choice/text views.

### Pedagogy

- Prefer passages whose targets are already learned / due (reuse review queue
  selection ideas).
- Completing a passage should not invent a parallel XP economy — use `Xp.forGrade`
  per graded word.
- Isles / themes stay cosmetic; a “Reading Cove” island (if added) must not change
  SM-2 math.

### Explicit ceilings

- No free-form essay answers.
- No illustrated storybook asset pipeline in v1 (Compose text + existing palette).
- No adaptive generative LLM passages (offline seed / templates only).

---

## Suggested ship order

1. **Deeper listening** — extends `domain/practice/` + TTS; smallest surface area.
2. **Speech production** — new permission + mic UX; still word-scoped.
3. **Passage reading** — content model + possible schema/backup bump; largest.

---

## Out of scope (for this program)

- Mode-weighted XP economy (still a ponytail on `Xp`).
- Per-mode analytics dashboard.
- Merging Learn + Review into one surface.
- Human-narrated audio packs / cloud TTS voices.
- Full IELTS/TOEFL-style long reading or oral exams.
