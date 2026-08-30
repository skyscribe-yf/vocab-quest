# Spell Check (拼写检查) — Scan / unit → spelling quiz

**Date:** 2026-08-30 · **Status:** spec (implementation)

A temporary "check my vocabulary" mode: scan words with the camera (cloud LLM OCR via an
OpenAI-compatible API) or pick a curriculum unit, then the app quizzes each word by showing
the Chinese meaning + phonetic and asking the learner to type the spelling. Wrong words are
auto-recorded into the library for targeted review. The session loops until 100 % correct.

## User flow

1. **Home** quick action 「Spell Check / 拼写检查」 → new route `Route.SpellCheck`.
2. **Setup** — two sources:
   - **Scan**: camera preview + "Take photo" → JPEG → cloud OCR (OpenAI-compatible
     `chat/completions` with `image_url` base64, model `mimo-v2.5`, MiMo endpoint already
     used by `MimoTtsClient`, key from `.env` → `BuildConfig.MIMO_API_KEY`) → word chips,
     select/deselect.
   - **Pick a unit**: `UnitCatalog` textbook units (grouped by pack) → all words with that
     unit's `tags` (new DAO query, both shared and owned words).
3. **Edit list** — every word is editable (`CustomWordDraft`): text / Chinese meaning /
   phonetic / part of speech; add rows and delete rows. Definitions are required
   (`WordRepository` validation). Scanned words start with an empty definition: the learner
   fills it here. → 「Start Check (n)」.
4. **Quiz** — per word: Chinese definition (large), phonetic + part of speech (when present),
   text input (no autocorrect). Grading reuses `domain/practice/AnswerCheck`:
   - `EXACT` or `CLOSE` → correct. `CLOSE` shows an "almost!" note with the correct spelling.
   - `WRONG` → incorrect, shows the correct spelling; the word is re-queued (round counter
     increments). Session ends only when the queue is empty → guaranteed 100 %.
5. **Summary** — words, correct-on-first-try, tricky words; "practice again" / done.

## SM-2 / XP (product decision)

Only wrong words touch the forgetting curve. On the **first wrong answer** of a word, the
ViewModel immediately persists it (exactly once per word):

- word already visible in the library (unit seed or owned) → `ReviewRepository.submitReview`
  with `ReviewGrade.AGAIN` (SM-2 lapse; enters the review plan);
- new word (scanned) → `WordRepository.saveCustomWords` into a learner-owned deck
  「Wrong Words / 错词本」 (`source = "check"`), then `submitReview` AGAIN on the created id.

Correct answers award nothing and change no schedule. This is a temporary check mode, not a
study session.

## Reuse

- `domain/practice/AnswerCheck` (match + normalize) and `WordCard`.
- `data/repository/WordRepository.saveCustomWords` (deck reuse by name, per-user scoping).
- `data/repository/ReviewRepository.submitReview` (SM-2 sacred path).
- `data/local/Daos.kt` new read-only query `visibleByTags` (no schema change, no migration,
  no backup bump).
- MiMo client pattern from `data/tts/MimoTtsClient.kt` (Retrofit, `api-key` header,
  hand-built JSON body, Android-free).

## New files

- `data/ocr/MimoOcrService.kt` — `OcrService` fun interface + `MimoOcrClient`
  (OpenAI-compatible vision), `OcrResult` sealed result; parser keeps single lowercase
  English tokens, dedupes, caps at 40.
- `domain/spellcheck/SpellCheckSession.kt` — pure loop: queue, rounds, wrong-once set,
  correct-on-first-try, done when queue empty.
- `ui/spellcheck/SpellCheckViewModel.kt`, `ui/spellcheck/SpellCheckScreen.kt` — phases:
  SETUP → SCAN / UNIT_PICK → EDIT → QUIZ → GRADED → SUMMARY.
- Spec + plan row in `docs/README.md`.

## Modified

- `navigation/Routes.kt`, `NavGraph.kt` (new destination), `HomeScreen.kt` (4th quick action).
- `WordRepository.kt` (`wordsByTags`), `Daos.kt` (`visibleByTags`).
- `di/AppModule.kt` (`@Provides OcrService` from `BuildConfig.MIMO_API_KEY`).
- `strings.xml` + `values-zh-rCN/strings.xml` (all new copy in both locales).

## Ceilings (`// ponytail:`)

- Cloud OCR is optional: `MimoOcrClient` returns `Disabled` when the key is blank; the app
  otherwise stays offline-first. No on-device fallback in this mode.
- Unit picker lists textbook units only; "My Words" excluded (single query, no owned scan).
- OCR returns single tokens only; multi-word items are added/edited manually.
- Wrong-word persistence is per-word (not one batch transaction), duplicated safe via
  by-name deck reuse and `Reused` outcomes.

## Verification

- Unit tests: `SpellCheckSessionTest` (loop/rounds/wrong-once), MiMo response parser test.
- `./gradlew :app:assembleDebug :app:testDebugUnitTest`.
- Device smoke (human): scan a page → quiz → wrong word appears in Wrong Words deck and in
  the review plan the next day.
