# Hear-Then-Spell Typed Recall — Design Spec

**Date:** 2026-07-21  
**Target:** Vocab Quest practice depth (spelling prompt upgrade)  
**User:** Child / teen ESL learners on shared offline devices

## Overview

`TYPED_RECALL` is the app’s spelling / production typing mode today: show the
definition (+ POS / phonetic) and ask the learner to type the word. That tests
meaning → spelling, but it never trains **dictation** (hear the word → spell it).

Listening already exists as a separate skill, but it is recognition only
(`LISTENING` = hear → pick meaning). This change upgrades typed recall so the
prompt is **hear-then-spell** while keeping the same mode, grading, and call
sites.

**No new dependencies. No Room schema change. No new `PracticeMode` /
`PracticeStyle`.** Learn, Review, and trails keep selecting `TYPED_RECALL` as
they do today; only the question shape and prompt UI change.

---

## 1. Behavior

For every `TYPED_RECALL` question:

| Surface | Before | After |
|---------|--------|-------|
| Audio | none | Auto-play on show + replay button (`audioWord = word text`) |
| Primary prompt | Definition as headline text | Definition still visible as text |
| Sub-prompt | POS + phonetic | POS only (phonetic omitted — it leaks spelling) |
| Answer | Type the word | Unchanged (`InputKind.TEXT`) |
| Grading | `AnswerCheck` → `PracticeGrading` → SM-2 | Unchanged |
| Hint | First letter + `…` | Unchanged |

Instruction copy becomes “Listen and type the word” (EN + zh-CN).

First-exposure guard is unchanged: `PracticeStyle.TYPED` still coerces to
`MULTIPLE_CHOICE` when `repetitions <= 0`. Hear-then-spell only appears once
typed recall is selected.

---

## 2. Injection points

Keep the existing pipeline; change only these seams:

```
PracticeModeSelector          // unchanged
        ↓
PracticeQuestionFactory.typedRecall   // set audioWord; reshape prompt/subPrompt
        ↓
PracticeQuestionValidator             // allow audioWord on TYPED_RECALL
        ↓
PracticeQuestionView.PromptCard       // show speaker AND definition together
        ↓
AnswerCheck / PracticeGrading / Sm2   // unchanged
```

### 2.1 Factory (`PracticeQuestionFactory.typedRecall`)

Build:

- `mode = TYPED_RECALL`
- `inputKind = TEXT`
- `promptText = target.definition` (required, non-blank for valid words)
- `audioWord = target.text`
- `answer = target.text`
- `subPrompt = target.partOfSpeech` when non-blank, else `""`
- `options = emptyList()`

Cloze fallback to typed recall uses the same builder, so cloze-unavailable words
also get hear-then-spell.

### 2.2 Validator (`PracticeQuestionValidator`)

Today only `LISTENING` may set `audioWord`; every other mode must have
`audioWord == null`. Relax that:

- `LISTENING` — require non-blank `audioWord`; `promptText` may be blank
  (unchanged).
- `TYPED_RECALL` — require non-blank `audioWord` **and** non-blank
  `promptText`.
- All other modes — `audioWord` must remain `null`.

Input-kind and options rules stay the same (`TYPED_RECALL` → `TEXT`, no options).

This keeps trail/backup question validation aligned with what the UI can render.

### 2.3 Prompt UI (`PracticeQuestionView.PromptCard`)

Today: if `audioWord != null`, show only the pronunciation button (definition is
hidden). That fits pure listening choice.

After: three prompt layouts driven by existing fields only:

1. **Audio + prompt text** (`audioWord` set and `promptText` non-blank) —
   pronunciation button, then the definition as supporting text. Used by
   hear-then-spell typed recall.
2. **Audio only** (`audioWord` set, `promptText` blank) — button only. Used by
   `LISTENING`.
3. **Text only** (`audioWord` null) — headline `promptText`. Used by MC /
   reverse / cloze.

`LaunchedEffect` auto-speak on `(wordId, mode)` when `audioWord` is present
already covers typed recall; no ViewModel change.

`subPrompt` rendering is unchanged (POS under the prompt when present).

### 2.4 i18n

- Update `practice_instr_type` (and zh-CN) to the listen-and-type wording.
- Profile style label can stay “Typing” — it still means production typing;
  the richer prompt is an implementation detail of that style.

---

## 3. What does not change

- `PracticeMode` / `PracticeStyle` enums and `PracticeModeSelector` thresholds.
- `AnswerCheck` normalization / Levenshtein CLOSE rule / grade mapping.
- Hint economy and first-letter hint for typed recall.
- Learn / Review / `TrailRepository` call sites (they already call
  `PracticeQuestionFactory.build`).
- XP / SM-2 scheduling.
- Scramble, letter tiles, dedicated Spelling style — deferred.

---

## 4. Testing

Domain (unit):

- `PracticeQuestionFactoryTest` — typed recall has `audioWord == text`,
  `promptText == definition`, phonetic absent from `subPrompt`, POS preserved.
- `PracticeQuestionValidatorTest` — typed + audio + definition is valid; typed
  without audio invalid; typed with audio but blank prompt invalid; non-typed
  non-listening with audio still invalid; listening rules unchanged.

UI (instrumentation, extend existing):

- `PracticeQuestionViewTest` — typed question with `audioWord` + definition
  shows both replay affordance and definition text (and still accepts typed
  submit).

Regression:

- `./gradlew :app:testDebugUnitTest` (at least practice package)
- `./gradlew :app:assembleDebug`

---

## 5. Risks / ponytails

- **TTS unavailable / silent device:** definition remains visible, so the item
  is still answerable as meaning → type. Replay button is best-effort.
- **Definition blank in bad data:** validator rejects; factory does not invent
  a fallback prompt (same as today’s reliance on seeded/imported definitions).
- **Phonetic removal:** slightly harder spelling for advanced learners who used
  IPA as a scaffold; acceptable for a dictation-first prompt. Re-add behind a
  setting later if needed (`// ponytail:`).
- **Serialized trail questions:** older trail rows stored as typed-without-audio
  fail the tightened validator and are regenerated by existing trail rebuild
  paths that already drop invalid shapes.

---

## 6. Success criteria

1. After first exposure, typing-style practice presents audio + definition and
   accepts a typed spelling answer.
2. Listening mode UI/behavior is unchanged (audio-only choice).
3. Grading and scheduling still go only through `AnswerCheck` / `Sm2`.
4. Domain + existing practice tests pass; debug assemble succeeds.
