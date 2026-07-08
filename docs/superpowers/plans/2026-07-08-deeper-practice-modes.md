# Deeper Practice Modes — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task.
> Steps use checkbox (`- [ ]`) syntax for tracking. Load the relevant Android skills
> before each area: `compose-ui` (question composables, TextField state),
> `android-material3-design-system` (chips/segmented picker), `android-viewmodel`
> (state hoisting), `android-local-persistence-datastore` (SettingsManager),
> `android-testing` (JUnit domain tests). Domain tasks are **TDD-first**.

**Goal:** Add production-based practice (`REVERSE_CHOICE`, `TYPED_RECALL`, `CLOZE`,
`LISTENING`) on top of the existing recognition quiz, choose modes adaptively by mastery,
and auto-grade every answer into an SM-2 `ReviewGrade` so `Sm2` + `Xp` stay the single
source of scheduling/reward truth. Turn `Review` from self-grading into real active recall.

**Architecture:** A new pure-Kotlin `domain/practice/` package (mode selector, question
model, question factory, answer checker + grade mapping), a per-user practice-style
preference in `SettingsManager` (DataStore), `WordRepository` mappers to an Android-free
`WordCard`, one shared Compose question view, and ViewModel/Screen wiring in Learn, Review,
and Profile. No new dependencies. No Room schema change.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room, DataStore, JUnit 4.

**Design spec:** `docs/superpowers/specs/2026-07-08-deeper-practice-modes-design.md`.

**Verify commands:**
```bash
./gradlew :app:testDebugUnitTest        # domain unit tests
./gradlew :app:compileDebugKotlin       # fast compile check
./gradlew :app:assembleDebug            # full build
```

---

### Task 1: PracticeMode + PracticeModeSelector (TDD)

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/practice/PracticeModeSelectorTest.kt`
- Create: `app/src/main/java/com/vocablearn/domain/practice/PracticeMode.kt`

- [ ] **Step 1: Write the failing tests**

```kotlin
package com.vocablearn.domain.practice

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class PracticeModeSelectorTest {

    private val recognition = setOf(PracticeMode.MULTIPLE_CHOICE, PracticeMode.REVERSE_CHOICE)
    private val production = setOf(PracticeMode.TYPED_RECALL, PracticeMode.CLOZE)

    @Test
    fun `explicit multiple choice always returns multiple choice`() {
        assertEquals(PracticeMode.MULTIPLE_CHOICE,
            PracticeModeSelector.select(PracticeStyle.MULTIPLE_CHOICE, repetitions = 9, hasCloze = true))
    }

    @Test
    fun `first exposure is always recognition even for a typed style`() {
        assertEquals(PracticeMode.MULTIPLE_CHOICE,
            PracticeModeSelector.select(PracticeStyle.TYPED, repetitions = 0, hasCloze = true))
        assertEquals(PracticeMode.MULTIPLE_CHOICE,
            PracticeModeSelector.select(PracticeStyle.CLOZE, repetitions = 0, hasCloze = true))
    }

    @Test
    fun `explicit typed after first exposure is typed recall`() {
        assertEquals(PracticeMode.TYPED_RECALL,
            PracticeModeSelector.select(PracticeStyle.TYPED, repetitions = 3, hasCloze = false))
    }

    @Test
    fun `explicit cloze falls back to typed when no cloze available`() {
        assertEquals(PracticeMode.TYPED_RECALL,
            PracticeModeSelector.select(PracticeStyle.CLOZE, repetitions = 3, hasCloze = false))
        assertEquals(PracticeMode.CLOZE,
            PracticeModeSelector.select(PracticeStyle.CLOZE, repetitions = 3, hasCloze = true))
    }

    @Test
    fun `mixed stays recognition below the production threshold`() {
        repeat(20) { seed ->
            val mode = PracticeModeSelector.select(
                PracticeStyle.MIXED, repetitions = 1, hasCloze = true, rng = Random(seed.toLong()))
            assertTrue("$mode should be recognition", mode in recognition)
        }
    }

    @Test
    fun `mixed escalates to production at or above the threshold`() {
        repeat(20) { seed ->
            val mode = PracticeModeSelector.select(
                PracticeStyle.MIXED, repetitions = PracticeModeSelector.PRODUCTION_REPS,
                hasCloze = true, rng = Random(seed.toLong()))
            assertTrue("$mode should be production", mode in production)
        }
    }

    @Test
    fun `mixed production never returns cloze when unavailable`() {
        repeat(20) { seed ->
            val mode = PracticeModeSelector.select(
                PracticeStyle.MIXED, repetitions = 5, hasCloze = false, rng = Random(seed.toLong()))
            assertEquals(PracticeMode.TYPED_RECALL, mode)
        }
    }
}
```

- [ ] **Step 2: Run tests — EXPECT FAILURE (types not defined)**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.practice.PracticeModeSelectorTest"
```
Expected: FAIL — `PracticeMode` / `PracticeStyle` / `PracticeModeSelector` unresolved.

- [ ] **Step 3: Create `PracticeMode.kt`**

```kotlin
package com.vocablearn.domain.practice

import kotlin.random.Random

/** How a practice question is presented and answered. */
enum class PracticeMode { MULTIPLE_CHOICE, REVERSE_CHOICE, TYPED_RECALL, CLOZE, LISTENING }

/** A learner's chosen practice style. MIXED = adaptive by mastery (default). */
enum class PracticeStyle { MIXED, MULTIPLE_CHOICE, TYPED, CLOZE, LISTENING }

/**
 * Choose the practice mode for one card. Pure — no Android imports.
 *
 * A word's first exposure ([repetitions] == 0) is always recognition: you cannot recall a
 * word you have only just met. In MIXED, words below [PRODUCTION_REPS] stay on recognition,
 * then escalate to production (typed / cloze) as recall is proven.
 *
 * LISTENING is only produced by an explicit style until it is added to the MIXED pool
 * (see Task 10); keeping it out of MIXED for now keeps early phases deterministic.
 */
object PracticeModeSelector {
    // ponytail: PRODUCTION_REPS is a simple mastery gate; a real "recall probability"
    // threshold from the SM-2 ease/interval is the upgrade path.
    const val PRODUCTION_REPS = 2

    fun select(
        style: PracticeStyle,
        repetitions: Int,
        hasCloze: Boolean,
        rng: Random = Random,
    ): PracticeMode {
        val firstExposure = repetitions <= 0
        return when (style) {
            PracticeStyle.MULTIPLE_CHOICE -> PracticeMode.MULTIPLE_CHOICE
            PracticeStyle.LISTENING -> PracticeMode.LISTENING
            PracticeStyle.TYPED ->
                if (firstExposure) PracticeMode.MULTIPLE_CHOICE else PracticeMode.TYPED_RECALL
            PracticeStyle.CLOZE ->
                if (firstExposure) PracticeMode.MULTIPLE_CHOICE
                else if (hasCloze) PracticeMode.CLOZE else PracticeMode.TYPED_RECALL
            PracticeStyle.MIXED ->
                if (firstExposure || repetitions < PRODUCTION_REPS) {
                    if (rng.nextBoolean()) PracticeMode.MULTIPLE_CHOICE else PracticeMode.REVERSE_CHOICE
                } else {
                    if (hasCloze && rng.nextBoolean()) PracticeMode.CLOZE else PracticeMode.TYPED_RECALL
                }
        }
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.practice.PracticeModeSelectorTest"
```
Expected: All 7 tests PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/practice/PracticeMode.kt \
        app/src/test/java/com/vocablearn/domain/practice/PracticeModeSelectorTest.kt
git commit -m "feat: add practice mode + adaptive mode selector (TDD)"
```

---

### Task 2: PracticeQuestion + WordCard model

**Files:**
- Create: `app/src/main/java/com/vocablearn/domain/practice/PracticeQuestion.kt`

Pure model only — no behavior, so no dedicated test (exercised by Task 3's factory tests).

- [ ] **Step 1: Create `PracticeQuestion.kt`**

```kotlin
package com.vocablearn.domain.practice

/** A minimal, Android-free view of a word — everything the factory needs to build a question. */
data class WordCard(
    val id: Long,
    val text: String,
    val definition: String,
    val example: String = "",
    val phonetic: String = "",
    val partOfSpeech: String = "",
)

/** How the learner supplies the answer. */
enum class InputKind { CHOICE, TEXT }

/**
 * A generated practice question. [answer] is always the correct string (word or definition).
 * CHOICE modes populate [options]; TEXT modes leave it empty and the learner types.
 */
data class PracticeQuestion(
    val mode: PracticeMode,
    val wordId: Long,
    val inputKind: InputKind,
    /** Short instruction, e.g. "Type the word" or "Choose the meaning". */
    val instruction: String,
    /** Visible prompt (definition, cloze sentence, or "" when the prompt is pure audio). */
    val promptText: String,
    /** The correct answer to match/select against. */
    val answer: String,
    /** Non-empty only for CHOICE modes. */
    val options: List<String> = emptyList(),
    /** Word to pronounce for LISTENING, else null. */
    val audioWord: String? = null,
    /** Optional secondary hint shown with the prompt (pos / phonetic for typed recall). */
    val subPrompt: String = "",
)
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/practice/PracticeQuestion.kt
git commit -m "feat: add PracticeQuestion + WordCard domain model"
```

---

### Task 3: PracticeQuestionFactory (TDD)

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/practice/PracticeQuestionFactoryTest.kt`
- Create: `app/src/main/java/com/vocablearn/domain/practice/PracticeQuestionFactory.kt`

- [ ] **Step 1: Write the failing tests**

```kotlin
package com.vocablearn.domain.practice

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class PracticeQuestionFactoryTest {

    private val target = WordCard(1, "analyze", "examine in detail",
        example = "Scientists analyze the data carefully.", phonetic = "/ˈæn.əl.aɪz/", partOfSpeech = "verb")
    private val pool = listOf(
        WordCard(2, "orbit", "the curved path of an object around a star"),
        WordCard(3, "hesitate", "pause before doing something"),
        WordCard(4, "convince", "make someone believe something"),
        WordCard(5, "renewable", "able to be replaced naturally"),
    )

    @Test
    fun `multiple choice asks the word and offers definitions including the answer`() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.MULTIPLE_CHOICE, Random(0))
        assertEquals(InputKind.CHOICE, q.inputKind)
        assertEquals(target.definition, q.answer)
        assertTrue(q.promptText.contains("analyze"))
        assertTrue(q.answer in q.options)
        assertEquals(q.options.size, q.options.distinct().size)
        assertTrue(q.options.size in 2..PracticeQuestionFactory.CHOICE_OPTIONS)
    }

    @Test
    fun `reverse choice asks the definition and offers words including the answer`() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.REVERSE_CHOICE, Random(0))
        assertEquals(InputKind.CHOICE, q.inputKind)
        assertEquals(target.text, q.answer)
        assertTrue(q.promptText.contains("examine in detail"))
        assertTrue(target.text in q.options)
    }

    @Test
    fun `typed recall is a text question whose answer is the word`() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.TYPED_RECALL, Random(0))
        assertEquals(InputKind.TEXT, q.inputKind)
        assertEquals(target.text, q.answer)
        assertTrue(q.options.isEmpty())
        assertTrue(q.promptText.contains("examine in detail"))
    }

    @Test
    fun `cloze blanks the target word inside its example, case-insensitively`() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.CLOZE, Random(0))
        assertEquals(PracticeMode.CLOZE, q.mode)
        assertEquals(InputKind.TEXT, q.inputKind)
        assertEquals(target.text, q.answer)
        assertFalse(q.promptText.contains("analyze", ignoreCase = true))
        assertTrue(q.promptText.contains(PracticeQuestionFactory.BLANK))
    }

    @Test
    fun `cloze falls back to typed recall when the example lacks the word`() {
        val noExample = target.copy(example = "They studied the results.")
        val q = PracticeQuestionFactory.build(noExample, pool, PracticeMode.CLOZE, Random(0))
        assertEquals(PracticeMode.TYPED_RECALL, q.mode)
        assertEquals(noExample.text, q.answer)
    }

    @Test
    fun `listening hides the word text and carries the audio word`() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.LISTENING, Random(0))
        assertEquals(InputKind.CHOICE, q.inputKind)
        assertEquals(target.text, q.audioWord)
        assertFalse(q.promptText.contains("analyze"))
        assertTrue(target.definition in q.options)
    }

    @Test
    fun `choice degrades gracefully with a tiny distractor pool`() {
        val q = PracticeQuestionFactory.build(target, pool.take(1), PracticeMode.MULTIPLE_CHOICE, Random(0))
        assertTrue(target.definition in q.options)
        assertTrue(q.options.size in 1..2)
    }
}
```

- [ ] **Step 2: Run tests — EXPECT FAILURE**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.practice.PracticeQuestionFactoryTest"
```
Expected: FAIL — `PracticeQuestionFactory` unresolved.

- [ ] **Step 3: Create `PracticeQuestionFactory.kt`**

```kotlin
package com.vocablearn.domain.practice

import kotlin.random.Random

/**
 * Builds a [PracticeQuestion] from a [target] word and a [pool] of other words used for
 * distractors. Pure — no Android imports. CLOZE transparently falls back to TYPED_RECALL
 * when the target word cannot be found inside its own example sentence.
 */
object PracticeQuestionFactory {
    const val CHOICE_OPTIONS = 4
    const val BLANK = "_____"

    fun build(target: WordCard, pool: List<WordCard>, mode: PracticeMode, rng: Random = Random): PracticeQuestion {
        val effective = if (mode == PracticeMode.CLOZE && clozeSentence(target) == null) PracticeMode.TYPED_RECALL else mode
        return when (effective) {
            PracticeMode.MULTIPLE_CHOICE -> choiceByDefinition(target, pool, rng, audio = false)
            PracticeMode.LISTENING -> choiceByDefinition(target, pool, rng, audio = true)
            PracticeMode.REVERSE_CHOICE -> choiceByWord(target, pool, rng)
            PracticeMode.TYPED_RECALL -> typed(target)
            PracticeMode.CLOZE -> cloze(target)
        }
    }

    private fun choiceByDefinition(target: WordCard, pool: List<WordCard>, rng: Random, audio: Boolean): PracticeQuestion {
        val distractors = pool.map { it.definition }
            .filter { it.isNotBlank() && it != target.definition }
            .distinct().shuffled(rng).take(CHOICE_OPTIONS - 1)
        val options = (distractors + target.definition).shuffled(rng)
        return PracticeQuestion(
            mode = if (audio) PracticeMode.LISTENING else PracticeMode.MULTIPLE_CHOICE,
            wordId = target.id,
            inputKind = InputKind.CHOICE,
            instruction = if (audio) "Listen and choose the meaning" else "What does this word mean?",
            promptText = if (audio) "" else target.text,
            answer = target.definition,
            options = options,
            audioWord = if (audio) target.text else null,
        )
    }

    private fun choiceByWord(target: WordCard, pool: List<WordCard>, rng: Random): PracticeQuestion {
        val distractors = pool.map { it.text }
            .filter { it.isNotBlank() && !it.equals(target.text, ignoreCase = true) }
            .distinct().shuffled(rng).take(CHOICE_OPTIONS - 1)
        val options = (distractors + target.text).shuffled(rng)
        return PracticeQuestion(
            mode = PracticeMode.REVERSE_CHOICE,
            wordId = target.id,
            inputKind = InputKind.CHOICE,
            instruction = "Which word means this?",
            promptText = target.definition,
            answer = target.text,
            options = options,
        )
    }

    private fun typed(target: WordCard): PracticeQuestion = PracticeQuestion(
        mode = PracticeMode.TYPED_RECALL,
        wordId = target.id,
        inputKind = InputKind.TEXT,
        instruction = "Type the word",
        promptText = target.definition,
        answer = target.text,
        subPrompt = listOf(target.partOfSpeech, target.phonetic).filter { it.isNotBlank() }.joinToString("  "),
    )

    private fun cloze(target: WordCard): PracticeQuestion = PracticeQuestion(
        mode = PracticeMode.CLOZE,
        wordId = target.id,
        inputKind = InputKind.TEXT,
        instruction = "Fill in the missing word",
        promptText = clozeSentence(target) ?: target.definition,
        answer = target.text,
    )

    /** Replace whole-word, case-insensitive occurrences of the word in its example with [BLANK]; null if none. */
    private fun clozeSentence(target: WordCard): String? {
        if (target.example.isBlank()) return null
        val pattern = Regex("\\b${Regex.escape(target.text)}\\b", RegexOption.IGNORE_CASE)
        if (!pattern.containsMatchIn(target.example)) return null
        return pattern.replace(target.example, BLANK)
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.practice.PracticeQuestionFactoryTest"
```
Expected: All 7 tests PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/practice/PracticeQuestionFactory.kt \
        app/src/test/java/com/vocablearn/domain/practice/PracticeQuestionFactoryTest.kt
git commit -m "feat: add PracticeQuestionFactory with cloze fallback (TDD)"
```

---

### Task 4: AnswerCheck + PracticeGrading (TDD)

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/practice/AnswerCheckTest.kt`
- Create: `app/src/main/java/com/vocablearn/domain/practice/AnswerCheck.kt`

- [ ] **Step 1: Write the failing tests**

```kotlin
package com.vocablearn.domain.practice

import com.vocablearn.domain.ReviewGrade
import org.junit.Assert.*
import org.junit.Test

class AnswerCheckTest {

    @Test
    fun `exact match ignores case whitespace and punctuation`() {
        assertEquals(AnswerCheck.Match.EXACT, AnswerCheck.match("  Analyze! ", "analyze"))
    }

    @Test
    fun `single typo in a long word is close`() {
        assertEquals(AnswerCheck.Match.CLOSE, AnswerCheck.match("analyse", "analyze"))
        assertEquals(AnswerCheck.Match.CLOSE, AnswerCheck.match("hesitat", "hesitate"))
    }

    @Test
    fun `short words require an exact answer`() {
        assertEquals(AnswerCheck.Match.WRONG, AnswerCheck.match("cot", "cat"))
    }

    @Test
    fun `unrelated answer is wrong`() {
        assertEquals(AnswerCheck.Match.WRONG, AnswerCheck.match("orbit", "analyze"))
    }

    @Test
    fun `empty input is wrong`() {
        assertEquals(AnswerCheck.Match.WRONG, AnswerCheck.match("   ", "analyze"))
    }

    @Test
    fun `grade mapping follows exact-good close-hard wrong-again`() {
        assertEquals(ReviewGrade.GOOD, PracticeGrading.gradeFor(AnswerCheck.Match.EXACT))
        assertEquals(ReviewGrade.HARD, PracticeGrading.gradeFor(AnswerCheck.Match.CLOSE))
        assertEquals(ReviewGrade.AGAIN, PracticeGrading.gradeFor(AnswerCheck.Match.WRONG))
    }

    @Test
    fun `choice grade is binary`() {
        assertEquals(ReviewGrade.GOOD, PracticeGrading.gradeForChoice(true))
        assertEquals(ReviewGrade.AGAIN, PracticeGrading.gradeForChoice(false))
    }
}
```

- [ ] **Step 2: Run tests — EXPECT FAILURE**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.practice.AnswerCheckTest"
```
Expected: FAIL — `AnswerCheck` / `PracticeGrading` unresolved.

- [ ] **Step 3: Create `AnswerCheck.kt`**

```kotlin
package com.vocablearn.domain.practice

import com.vocablearn.domain.ReviewGrade
import kotlin.math.min

/** Grades a typed answer against the expected word. Pure — no Android imports. */
object AnswerCheck {
    enum class Match { EXACT, CLOSE, WRONG }

    /** Lowercase, trim, and strip anything that isn't a letter or digit. */
    fun normalize(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

    fun match(input: String, expected: String): Match {
        val a = normalize(input)
        val b = normalize(expected)
        if (a.isEmpty()) return Match.WRONG
        if (a == b) return Match.EXACT
        // Allow one typo, but only for words long enough that a single edit is unambiguous.
        return if (b.length >= 4 && levenshtein(a, b) <= 1) Match.CLOSE else Match.WRONG
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[b.length]
    }
}

/** Maps a checked answer to the SM-2 grade. Keeps grade math out of screens/repositories. */
object PracticeGrading {
    fun gradeFor(match: AnswerCheck.Match): ReviewGrade = when (match) {
        AnswerCheck.Match.EXACT -> ReviewGrade.GOOD
        AnswerCheck.Match.CLOSE -> ReviewGrade.HARD
        AnswerCheck.Match.WRONG -> ReviewGrade.AGAIN
    }

    fun gradeForChoice(correct: Boolean): ReviewGrade = if (correct) ReviewGrade.GOOD else ReviewGrade.AGAIN
}
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.practice.AnswerCheckTest"
```
Expected: All 7 tests PASS.

- [ ] **Step 5: Run the full domain suite (no regressions)**

```bash
./gradlew :app:testDebugUnitTest
```
Expected: Sm2Test, XpTest, NextStepRecommenderTest, DailyGoalTest, and the 3 new practice
suites all PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/practice/AnswerCheck.kt \
        app/src/test/java/com/vocablearn/domain/practice/AnswerCheckTest.kt
git commit -m "feat: add AnswerCheck + PracticeGrading SM-2 bridge (TDD)"
```

---

### Task 5: Data plumbing — practice style + WordCard mappers

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/SettingsManager.kt`
- Modify: `app/src/main/java/com/vocablearn/data/repository/WordRepository.kt`

- [ ] **Step 1: Add per-user practice style to `SettingsManager`**

Add imports and keys:
```kotlin
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vocablearn.domain.practice.PracticeStyle
```
```kotlin
    private fun practiceStyleKey(userId: Long) = stringPreferencesKey("practice_style_$userId")

    fun practiceStyle(userId: Long): Flow<PracticeStyle> =
        context.settingsStore.data.map { it.toPracticeStyle(userId) }

    suspend fun practiceStyleNow(userId: Long): PracticeStyle =
        context.settingsStore.data.first().toPracticeStyle(userId)

    suspend fun setPracticeStyle(userId: Long, style: PracticeStyle) {
        context.settingsStore.edit { it[practiceStyleKey(userId)] = style.name }
    }

    private fun Preferences.toPracticeStyle(userId: Long): PracticeStyle =
        this[practiceStyleKey(userId)]?.let { runCatching { PracticeStyle.valueOf(it) }.getOrNull() }
            ?: PracticeStyle.MIXED
```

> `SettingsManager` is already provided in `di/AppModule.kt`; no DI change needed.

- [ ] **Step 2: Add `WordCard` mappers + distractor pool to `WordRepository`**

Add imports:
```kotlin
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.domain.practice.WordCard
```
Add mappers + query:
```kotlin
    /** A pool of words (excludes [excludeId]) for building quiz distractors. */
    suspend fun distractorPool(excludeId: Long, limit: Int = 40): List<WordCard> =
        wordDao.search("", limit).filter { it.id != excludeId }.map { it.toCard() }
```
Add top-level mapping helpers at the bottom of the file (data → domain is allowed):
```kotlin
fun WordEntity.toCard(): WordCard =
    WordCard(id, text, definition, example, phonetic, partOfSpeech)

fun WordWithProgress.toCard(): WordCard =
    WordCard(wordId, text, definition, example, phonetic, partOfSpeech)
```

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/SettingsManager.kt \
        app/src/main/java/com/vocablearn/data/repository/WordRepository.kt
git commit -m "feat: add practice-style setting + WordCard mappers"
```

---

### Task 6: Shared practice question composables

**Files:**
- Create: `app/src/main/java/com/vocablearn/ui/components/practice/PracticeQuestionView.kt`

One stateless, reusable view that renders any `PracticeQuestion` and reports outcomes via
callbacks. `Modifier` is the first optional param. Reuse `RewardPalette` + `WordSpeaker`.

- [ ] **Step 1: Create `PracticeQuestionView.kt`**

```kotlin
package com.vocablearn.ui.components.practice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.theme.RewardPalette

/**
 * Renders a [question] and reports the learner's answer. CHOICE questions call
 * [onChoice] with the tapped option; TEXT questions call [onSubmitText] with the typed text.
 * Stateless: the caller (ViewModel-backed screen) owns phase + grading.
 */
@Composable
fun PracticeQuestionView(
    question: PracticeQuestion,
    speaker: WordSpeaker,
    onChoice: (String) -> Unit,
    onSubmitText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(question.wordId, question.mode) {
        question.audioWord?.let { speaker.speak(it) }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PromptCard(question, speaker)
        when (question.inputKind) {
            InputKind.CHOICE -> question.options.forEach { option ->
                Button(
                    onClick = { onChoice(option) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) { Text(option, textAlign = TextAlign.Center) }
            }
            InputKind.TEXT -> TextAnswer(onSubmitText)
        }
    }
}

@Composable
private fun PromptCard(question: PracticeQuestion, speaker: WordSpeaker) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(question.instruction, style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.height(8.dp))
            if (question.audioWord != null) {
                Text("🔊", fontSize = 48.sp,
                    modifier = Modifier.clickable { speaker.speak(question.audioWord!!) })
            } else {
                Text(question.promptText, style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            if (question.subPrompt.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(question.subPrompt, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
private fun TextAnswer(onSubmit: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            modifier = Modifier.weight(1f),
            singleLine = true,
            label = { Text("Your answer") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { if (value.isNotBlank()) onSubmit(value) }),
        )
        Button(
            onClick = { if (value.isNotBlank()) onSubmit(value) },
            modifier = Modifier.heightIn(min = 56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.grape),
        ) { Text("Check", fontWeight = FontWeight.Bold) }
    }
}
```

> ponytail: `autoCorrectEnabled` is the current API name; if the compile target flags it,
> use `autoCorrect = false`. Keep the keyboard from "helping" the learner spell.

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/components/practice/PracticeQuestionView.kt
git commit -m "feat: add reusable PracticeQuestionView (choice + typed + listening)"
```

---

### Task 7: Wire practice modes into Learn (new words)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/learn/LearnScreen.kt`

Keep the INTRO → practice → RESULT → DONE flow. Replace the hand-built MC options with a
generated `PracticeQuestion` (recognition tier, since Learn only serves brand-new words),
and auto-grade the answer.

- [ ] **Step 1: Update `LearnViewModel`**

Inject `SettingsManager`; build a question per card and grade via the domain bridge.
```kotlin
// constructor: add
private val settings: com.vocablearn.data.SettingsManager,
```
Replace the `options`/`selectedOption`/manual grade fields in `LearnUiState` with the
question + result:
```kotlin
data class LearnUiState(
    val loading: Boolean = true,
    val phase: LearnPhase = LearnPhase.INTRO,
    val index: Int = 0,
    val total: Int = 0,
    val word: WordWithProgress? = null,
    val question: com.vocablearn.domain.practice.PracticeQuestion? = null,
    val correct: Boolean = false,
    val correctAnswer: String = "",
    val xpThisSession: Long = 0,
    val correctCount: Int = 0,
    val sessionBonus: Long = 0,
    val finishedMessage: String = "",
)
```
Build the question in `showCard`:
```kotlin
private suspend fun showCard(i: Int) {
    val card = queue[i]
    val style = settings.practiceStyleNow(userId)
    val hasCloze = card.example.contains(card.text, ignoreCase = true)
    val mode = com.vocablearn.domain.practice.PracticeModeSelector
        .select(style, card.repetitions, hasCloze)
    val pool = wordRepo.distractorPool(card.wordId, 40)
    val question = com.vocablearn.domain.practice.PracticeQuestionFactory
        .build(com.vocablearn.data.repository.toCard(card), pool, mode)
    _state.value = LearnUiState(
        loading = false, phase = LearnPhase.INTRO, index = i, total = queue.size,
        word = card, question = question,
        xpThisSession = _state.value.xpThisSession, correctCount = _state.value.correctCount,
    )
}
```
> Note: `card` is `WordWithProgress`; call its `toCard()` extension (Task 5). Import it or
> reference as `card.toCard()` once `com.vocablearn.data.repository.toCard` is imported.

Add the two answer entry points and grade with the domain bridge:
```kotlin
fun answerChoice(option: String) {
    val q = _state.value.question ?: return
    grade(option == q.answer, com.vocablearn.domain.practice.PracticeGrading.gradeForChoice(option == q.answer), q.answer)
}

fun answerText(text: String) {
    val q = _state.value.question ?: return
    val match = com.vocablearn.domain.practice.AnswerCheck.match(text, q.answer)
    val grade = com.vocablearn.domain.practice.PracticeGrading.gradeFor(match)
    grade(match != com.vocablearn.domain.practice.AnswerCheck.Match.WRONG, grade, q.answer)
}

private fun grade(correct: Boolean, grade: com.vocablearn.domain.ReviewGrade, answer: String) {
    val card = queue[_state.value.index]
    if (!grade.correct) allCorrect = false
    viewModelScope.launch {
        val result = reviewRepo.submitReview(userId, card, grade)
        _state.value = _state.value.copy(
            phase = LearnPhase.RESULT,
            correct = correct,
            correctAnswer = answer,
            xpThisSession = _state.value.xpThisSession + result.xpEarned,
            correctCount = _state.value.correctCount + if (correct) 1 else 0,
        )
    }
}
```
Keep `beginQuiz()` (INTRO → QUIZ), `next()`, and `finishAll()` as-is.

- [ ] **Step 2: Update `LearnScreen`**

- INTRO card: unchanged (still shows the word + definition + example before quizzing).
- QUIZ phase: replace `QuizCard(...)` with the shared view:
```kotlin
LearnPhase.QUIZ -> state.question?.let { q ->
    com.vocablearn.ui.components.practice.PracticeQuestionView(
        question = q,
        speaker = speaker,
        onChoice = viewModel::answerChoice,
        onSubmitText = viewModel::answerText,
    )
}
```
- RESULT phase: show `correctAnswer` when wrong so the learner sees the right spelling:
```kotlin
if (!state.correct) Text("Answer: ${state.correctAnswer}", ...)
```
Delete the now-unused private `QuizCard` composable.

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt \
        app/src/main/java/com/vocablearn/ui/learn/LearnScreen.kt
git commit -m "feat: generate + auto-grade practice questions in Learn"
```

---

### Task 8: Convert Review to active recall (behavior change — cuttable)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/review/ReviewScreen.kt`

Replace the SHOW → REVEAL → self-grade flow with QUESTION → GRADED. The learner answers a
generated question; the grade is derived automatically and fed to SM-2. On a wrong/close
answer the correct answer is shown (no manual override in v4 — see spec §6).

- [ ] **Step 1: Rework `ReviewViewModel`**

Inject `SettingsManager` + `WordRepository`. New phase enum + state:
```kotlin
enum class ReviewPhase { QUESTION, GRADED, DONE }

data class ReviewUiState(
    val loading: Boolean = true,
    val phase: ReviewPhase = ReviewPhase.QUESTION,
    val index: Int = 0,
    val total: Int = 0,
    val question: com.vocablearn.domain.practice.PracticeQuestion? = null,
    val lastGrade: com.vocablearn.domain.ReviewGrade? = null,
    val lastCorrect: Boolean = false,
    val correctAnswer: String = "",
    val lastXp: Long = 0,
    val lastHint: String = "",
    val xpThisSession: Long = 0,
    val sessionBonus: Long = 0,
    val finishedMessage: String = "",
)
```
`start()` unchanged (loads `reviewQueue`). `show(i)` builds a question keyed on the word's
real `repetitions` (so mature words get production modes):
```kotlin
private suspend fun show(i: Int) {
    val card = queue[i]
    val style = settings.practiceStyleNow(userId)
    val hasCloze = card.example.contains(card.text, ignoreCase = true)
    val mode = PracticeModeSelector.select(style, card.repetitions, hasCloze)
    val pool = wordRepo.distractorPool(card.wordId, 40)
    val question = PracticeQuestionFactory.build(card.toCard(), pool, mode)
    _state.value = _state.value.copy(
        loading = false, phase = ReviewPhase.QUESTION, index = i, total = queue.size, question = question)
}
```
Answer entry points mirror Learn (`answerChoice` / `answerText`) → derive grade → submit:
```kotlin
private fun grade(correct: Boolean, grade: ReviewGrade, answer: String) {
    val card = queue[_state.value.index]
    if (grade == ReviewGrade.AGAIN) allCorrect = false
    viewModelScope.launch {
        val result = reviewRepo.submitReview(userId, card, grade)
        _state.value = _state.value.copy(
            phase = ReviewPhase.GRADED,
            lastGrade = grade, lastCorrect = correct, correctAnswer = answer,
            lastXp = result.xpEarned, lastHint = hintFor(grade, card),
            xpThisSession = _state.value.xpThisSession + result.xpEarned,
        )
    }
}
```
Keep `next()` / `finishAll()` (badge + daily-goal lines) unchanged. `start()` still emits the
"Nothing due" DONE message. `hintFor` reuses the existing per-grade hint text.

- [ ] **Step 2: Rework `ReviewScreen`**

- QUESTION phase renders `PracticeQuestionView(question, speaker, onChoice = viewModel::answerChoice, onSubmitText = viewModel::answerText)`.
- GRADED phase shows grade label + "+X XP" + hint (existing UI), plus, when
  `!state.lastCorrect`, an "Answer: {correctAnswer}" line, then the "Next →" button.
- DONE phase unchanged. Delete the old `GradeButton` row and SHOW/REVEAL cards.

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt \
        app/src/main/java/com/vocablearn/ui/review/ReviewScreen.kt
git commit -m "feat: convert Review to auto-graded active recall"
```

---

### Task 9: Profile — practice-style picker

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/profile/ProfileViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/profile/ProfileScreen.kt`

- [ ] **Step 1: Add practice-style state + action to `ProfileViewModel`**

```kotlin
// in ProfileUiState:
val practiceStyle: PracticeStyle = PracticeStyle.MIXED,
```
```kotlin
// in load(userId), a new collector:
viewModelScope.launch {
    settings.practiceStyle(userId).collect { style ->
        _state.value = _state.value.copy(practiceStyle = style)
    }
}
```
```kotlin
fun setPracticeStyle(userId: Long, style: PracticeStyle) = viewModelScope.launch {
    settings.setPracticeStyle(userId, style)
}
```
Add `import com.vocablearn.domain.practice.PracticeStyle`.

- [ ] **Step 2: Add a "Practice style" row to `ProfileScreen`**

Mirror the existing daily-goal chip row: a label + `FilterChip`s for each `PracticeStyle`
(friendly labels: Mixed / Choices / Typing / Fill-blank / Listening), each calling
`viewModel.setPracticeStyle(userId, style)`. Keep it inside the settings section.

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/profile/ProfileViewModel.kt \
        app/src/main/java/com/vocablearn/ui/profile/ProfileScreen.kt
git commit -m "feat: add practice-style picker to Profile"
```

---

### Task 10 (optional): Add LISTENING to the MIXED pool

**Files:**
- Modify: `app/src/main/java/com/vocablearn/domain/practice/PracticeMode.kt`
- Modify: `app/src/test/java/com/vocablearn/domain/practice/PracticeModeSelectorTest.kt`

Only do this once Tasks 7–8 verify audio plays correctly on-device (the view auto-speaks the
word on show). Fold `LISTENING` into the MIXED recognition tier and update the recognition
membership set in the test. Keep it a small, isolated change so it can be reverted easily.

- [ ] **Step 1: Widen the MIXED recognition branch to include LISTENING**
- [ ] **Step 2: Update `recognition` set in `PracticeModeSelectorTest` and re-run**
- [ ] **Step 3: Commit** (`feat: include listening mode in the adaptive mix`)

---

### Task 11: Final verification + docs

- [ ] **Step 1: Full unit-test suite**

```bash
./gradlew :app:testDebugUnitTest
```
Expected: all domain suites PASS (Sm2, Xp, NextStepRecommender, DailyGoal, +
PracticeModeSelector, PracticeQuestionFactory, AnswerCheck).

- [ ] **Step 2: Full debug build**

```bash
./gradlew :app:assembleDebug
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Manual smoke (device/emulator)**

```bash
./gradlew :app:installDebug
```
Verify:
- Learn: new words show recognition questions (choice / reverse); wrong answers reveal the
  correct answer; XP accrues.
- Review: due words present a question; typed answers auto-grade (exact = correct,
  one typo = "Hard"); mature words (reviewed a few times) start asking for typing/cloze.
- Profile: switching practice style changes the questions in the next session; the choice
  persists per learner and does not leak across profiles.
- Daily-goal + streak + badge flows from v2/v3 still fire on session completion.

- [ ] **Step 4: Update docs**

- `README.md` — extend feature 2 to mention typed recall / cloze / listening + adaptive mode.
- `AGENTS.md` — add `domain/practice/` to the `domain/` description and note the mode-weighted
  XP `// ponytail:` under Known Simplifications.

```bash
git add README.md AGENTS.md
git commit -m "docs: document deeper practice modes"
```

- [ ] **Step 5: Final status check**

```bash
git status
```
Expected: clean working tree; all tasks committed.

---

### File checklist

- `domain/practice/PracticeMode.kt` (NEW)
- `domain/practice/PracticeQuestion.kt` (NEW)
- `domain/practice/PracticeQuestionFactory.kt` (NEW)
- `domain/practice/AnswerCheck.kt` (NEW)
- `data/SettingsManager.kt` (MODIFIED — practiceStyle)
- `data/repository/WordRepository.kt` (MODIFIED — distractorPool + WordCard mappers)
- `ui/components/practice/PracticeQuestionView.kt` (NEW)
- `ui/learn/LearnViewModel.kt` / `LearnScreen.kt` (MODIFIED)
- `ui/review/ReviewViewModel.kt` / `ReviewScreen.kt` (MODIFIED)
- `ui/profile/ProfileViewModel.kt` / `ProfileScreen.kt` (MODIFIED)
- `app/src/test/java/com/vocablearn/domain/practice/PracticeModeSelectorTest.kt` (NEW)
- `app/src/test/java/com/vocablearn/domain/practice/PracticeQuestionFactoryTest.kt` (NEW)
- `app/src/test/java/com/vocablearn/domain/practice/AnswerCheckTest.kt` (NEW)
- `README.md` / `AGENTS.md` (MODIFIED)
