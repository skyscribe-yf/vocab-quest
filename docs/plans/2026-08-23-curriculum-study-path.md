# Curriculum Study Path Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. Load skills before each area: `compose-ui`, `android-viewmodel`, `android-room-database` + backup rules, `android-local-persistence-datastore`, `android-testing`, `android-accessibility`, i18n in `docs/agents/requirements.md`. Domain tasks are **TDD-first**.

**Goal:** Let a learner pick a PEP 2024 textbook unit, learn only that unit’s unseen words, and give every G7S1 / G7S2 / G8S1 word a real example plus one unit-aligned reading passage — without changing SM-2 Review.

**Architecture:** Keep the three semester decks. `UnitCatalog` maps stable ids to existing seed tags. `SettingsManager` stores `currentUnitId` per profile. Learn and Home’s new-count call a scoped `newQueue`; Word Isles and Family Play keep the unscoped overload. Examples are filled on seed rows with blank-field backfill. `Passage.unitId` plus 26 texts replace the generic catalog. Backup snapshot **v10**.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room (no schema bump), DataStore, kotlinx-serialization backup, JUnit 4, androidTest.

**Design spec:** `docs/specs/2026-08-23-curriculum-study-path-design.md`

## Global Constraints

- Grades only via `Sm2.schedule` + `Xp.forGrade`. Isles / themes stay cosmetic.
- Stars / boosts / chests only via `domain/reward/` + `RewardRepository`.
- Every per-user query scopes by `userId`. Custom vocab never leaks into textbook Learn.
- Backup is full-replace. Snapshot bump **v9 → v10** with matching validator + normalizer.
- Domain has no Android imports. New UI strings in `values/strings.xml` **and** `values-zh-rCN/strings.xml`.
- No Room version bump. Do not add `currentUnitId` to `LearnerSettingsEntity`.
- `TrailRepository` and `RaceCoordinator` must keep calling unscoped `newQueue(userId, limit)`.

**Verify commands (every phase):**
```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

**Phase order (locked):** P0 → P1 → P2 → P3 → P4 → P5

---

## Progress tracker

| Phase | Name | Status | Notes |
|-------|------|--------|-------|
| 0 | Unit catalog | ⬜ Not started | Domain only |
| 1 | Current unit + backup v10 | ⬜ Not started | DataStore + snapshot |
| 2 | Scoped Learn | ⬜ Not started | DAO + VM |
| 3 | Picker + Home card | ⬜ Not started | i18n |
| 4 | Examples + backfill | ⬜ Not started | All three packs |
| 5 | Unit passages | ⬜ Not started | 26 texts |

> **ACTIVE GOAL (agent):** Curriculum study path — in progress.

**Status legend:** ⬜ Not started · 🟨 In progress · ✅ Done · ⏸ Parked

---

## File map

| File | Role |
|------|------|
| `app/src/main/java/com/vocablearn/domain/curriculum/UnitCatalog.kt` | `CurriculumPack`, `CurriculumUnit`, `LearnScope`, `UnitCatalog` |
| `app/src/test/java/com/vocablearn/domain/curriculum/UnitCatalogTest.kt` | Catalog invariants |
| `app/src/main/java/com/vocablearn/data/SettingsManager.kt` | `currentUnitId` get/set |
| `app/src/main/java/com/vocablearn/data/backup/SettingsSnapshot.kt` | `UserSettingsPayload.currentUnitId` |
| `app/src/main/java/com/vocablearn/data/backup/BackupRepository.kt` | v10 default, validate `1..10`, export/import field |
| `app/src/main/java/com/vocablearn/data/local/Daos.kt` | `newQueueByTags`, `newQueueOwned`, matching counts |
| `app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt` | Scoped `newQueue` / `newRemaining` / `recommendNext` |
| `app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt` | Load scoped queue |
| `app/src/main/java/com/vocablearn/ui/learn/LearnScreen.kt` | Empty-unit CTA |
| `app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt` + `HomeScreen.kt` | This-unit card |
| `app/src/main/java/com/vocablearn/ui/explore/ExploreViewModel.kt` + `ExploreScreen.kt` | Unit picker |
| `app/src/main/java/com/vocablearn/ui/i18n/LocalizedLabels.kt` | Unit title resources |
| `app/src/main/res/values/strings.xml` + `values-zh-rCN/strings.xml` | All new copy |
| `app/src/main/java/com/vocablearn/data/repository/WordRepository.kt` | Blank example backfill |
| `app/src/main/java/com/vocablearn/data/seed/SeedData.kt` | Call backfill after add |
| `app/src/main/java/com/vocablearn/data/seed/ZhejiangGradeSeedWords.kt` | Fill examples |
| `app/src/main/java/com/vocablearn/domain/reading/Passage.kt` | `unitId` + 26 passages |
| `app/src/main/java/com/vocablearn/data/repository/ReadingRepository.kt` | Current unit first |

---

### Task 0: Unit catalog (TDD)

**Files:**
- Create: `app/src/main/java/com/vocablearn/domain/curriculum/UnitCatalog.kt`
- Test: `app/src/test/java/com/vocablearn/domain/curriculum/UnitCatalogTest.kt`

**Interfaces:**
- Produces: `CurriculumPack`, `CurriculumUnit`, `LearnScope`, `UnitCatalog.DEFAULT_ID`, `UnitCatalog.MY_WORDS_ID`, `UnitCatalog.all`, `UnitCatalog.byId`, `UnitCatalog.resolve`, `UnitCatalog.scopeFor`

- [ ] **Step 1: Write the failing test**

```kotlin
package com.vocablearn.domain.curriculum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitCatalogTest {
    @Test
    fun catalogHasTwentySixTextbookUnitsAndMyWords() {
        assertEquals(27, UnitCatalog.all.size)
        assertEquals(26, UnitCatalog.all.count { it.pack != CurriculumPack.MY_WORDS })
        assertEquals(UnitCatalog.MY_WORDS_ID, UnitCatalog.all.last().id)
    }

    @Test
    fun idsAreUniqueAndResolveUnknownToDefault() {
        assertEquals(UnitCatalog.all.size, UnitCatalog.all.map { it.id }.toSet().size)
        assertEquals(UnitCatalog.DEFAULT_ID, UnitCatalog.resolve(null).id)
        assertEquals(UnitCatalog.DEFAULT_ID, UnitCatalog.resolve("").id)
        assertEquals(UnitCatalog.DEFAULT_ID, UnitCatalog.resolve("not-a-unit").id)
        assertEquals("g7s2_u3", UnitCatalog.resolve("g7s2_u3").id)
        assertNull(UnitCatalog.byId("not-a-unit"))
    }

    @Test
    fun scopeUsesExactSeedTagsOrMyWords() {
        val unit = UnitCatalog.byId("g8s1_u1")!!
        assertEquals(LearnScope.Textbook("grade8,unit1"), UnitCatalog.scopeFor(unit))
        assertEquals(LearnScope.MyWords, UnitCatalog.scopeFor(UnitCatalog.byId(UnitCatalog.MY_WORDS_ID)!!))
        assertNull(UnitCatalog.byId(UnitCatalog.MY_WORDS_ID)!!.seedTags)
    }
}
```

- [ ] **Step 2: Run the test — expect FAIL** (types missing)

```bash
./gradlew :app:testDebugUnitTest --tests com.vocablearn.domain.curriculum.UnitCatalogTest
```

- [ ] **Step 3: Implement `UnitCatalog.kt`**

Put every row from the spec table in `all`, textbook units first (G7S1 → G7S2 → G8S1), `my_words` last. `sortIndex` is 0..n within the list.

```kotlin
package com.vocablearn.domain.curriculum

enum class CurriculumPack { G7S1, G7S2, G8S1, MY_WORDS }

data class CurriculumUnit(
    val id: String,
    val pack: CurriculumPack,
    val sortIndex: Int,
    val seedTags: String?,
)

sealed class LearnScope {
    data class Textbook(val tags: String) : LearnScope()
    data object MyWords : LearnScope()
}

object UnitCatalog {
    const val DEFAULT_ID = "g7s1_starter1"
    const val MY_WORDS_ID = "my_words"

    val all: List<CurriculumUnit> = listOf(
        u("g7s1_starter1", CurriculumPack.G7S1, 0, "grade7,starter1"),
        u("g7s1_starter2", CurriculumPack.G7S1, 1, "grade7,starter2"),
        u("g7s1_starter3", CurriculumPack.G7S1, 2, "grade7,starter3"),
        u("g7s1_u1", CurriculumPack.G7S1, 3, "grade7,unit1"),
        u("g7s1_u2", CurriculumPack.G7S1, 4, "grade7,unit2"),
        u("g7s1_u3", CurriculumPack.G7S1, 5, "grade7,unit3"),
        u("g7s1_u4", CurriculumPack.G7S1, 6, "grade7,unit4"),
        u("g7s1_u5", CurriculumPack.G7S1, 7, "grade7,unit5"),
        u("g7s1_u6", CurriculumPack.G7S1, 8, "grade7,unit6"),
        u("g7s1_u7", CurriculumPack.G7S1, 9, "grade7,unit7"),
        u("g7s2_u1", CurriculumPack.G7S2, 10, "grade7s2,unit1"),
        u("g7s2_u2", CurriculumPack.G7S2, 11, "grade7s2,unit2"),
        u("g7s2_u3", CurriculumPack.G7S2, 12, "grade7s2,unit3"),
        u("g7s2_u4", CurriculumPack.G7S2, 13, "grade7s2,unit4"),
        u("g7s2_u5", CurriculumPack.G7S2, 14, "grade7s2,unit5"),
        u("g7s2_u6", CurriculumPack.G7S2, 15, "grade7s2,unit6"),
        u("g7s2_u7", CurriculumPack.G7S2, 16, "grade7s2,unit7"),
        u("g7s2_u8", CurriculumPack.G7S2, 17, "grade7s2,unit8"),
        u("g8s1_u1", CurriculumPack.G8S1, 18, "grade8,unit1"),
        u("g8s1_u2", CurriculumPack.G8S1, 19, "grade8,unit2"),
        u("g8s1_u3", CurriculumPack.G8S1, 20, "grade8,unit3"),
        u("g8s1_u4", CurriculumPack.G8S1, 21, "grade8,unit4"),
        u("g8s1_u5", CurriculumPack.G8S1, 22, "grade8,unit5"),
        u("g8s1_u6", CurriculumPack.G8S1, 23, "grade8,unit6"),
        u("g8s1_u7", CurriculumPack.G8S1, 24, "grade8,unit7"),
        u("g8s1_u8", CurriculumPack.G8S1, 25, "grade8,unit8"),
        u(MY_WORDS_ID, CurriculumPack.MY_WORDS, 26, null),
    )

    private val byId = all.associateBy { it.id }

    fun byId(id: String): CurriculumUnit? = byId[id]

    fun resolve(id: String?): CurriculumUnit =
        id?.let { byId(it) } ?: byId.getValue(DEFAULT_ID)

    fun scopeFor(unit: CurriculumUnit): LearnScope {
        val tags = unit.seedTags
        return if (tags == null) LearnScope.MyWords else LearnScope.Textbook(tags)
    }

    private fun u(id: String, pack: CurriculumPack, sortIndex: Int, seedTags: String?) =
        CurriculumUnit(id, pack, sortIndex, seedTags)
}
```

- [ ] **Step 4: Re-run the test — expect PASS**

- [ ] **Step 5: Commit** `feat(curriculum): add UnitCatalog for PEP units`

---

### Task 1: Current unit setting + backup v10

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/SettingsManager.kt`
- Modify: `app/src/main/java/com/vocablearn/data/backup/SettingsSnapshot.kt`
- Modify: `app/src/main/java/com/vocablearn/data/backup/BackupRepository.kt` (`Snapshot.version` default, `validate` range, `writeUserSettings` / `exportUserSettings`, `futureVersion` tests)
- Modify: `app/src/test/java/com/vocablearn/data/SettingsManagerTest.kt`
- Modify: `app/src/test/java/com/vocablearn/data/BackupSnapshotValidatorTest.kt`
- Modify: `app/src/test/java/com/vocablearn/data/BackupSnapshotTest.kt`
- Modify: `app/src/androidTest/java/com/vocablearn/data/backup/BackupRepositoryTrailQuestTest.kt` (the test that uses `version = 10` as future must become `version = 11`)

**Interfaces:**
- Consumes: `UnitCatalog.resolve`
- Produces: `SettingsManager.currentUnitId(userId)`, `currentUnitIdNow(userId)`, `setCurrentUnitId(userId, unitId)`, `UserSettingsPayload.currentUnitId: String?`

- [ ] **Step 1: Failing SettingsManager tests**

Add to `SettingsManagerTest.kt`:

```kotlin
@Test
fun currentUnitDefaultsToG7s1StarterAndIsPerUser() = runTest {
    val directory = Files.createTempDirectory("settings-current-unit-test")
    // same DataStore harness as phoneticHintDefaultsOffAndCanBeEnabledPerUser
    assertEquals("g7s1_starter1", manager.currentUnitIdNow(USER_ID))
    manager.setCurrentUnitId(USER_ID, "g7s2_u3")
    assertEquals("g7s2_u3", manager.currentUnitIdNow(USER_ID))
    assertEquals("g7s1_starter1", manager.currentUnitIdNow(USER_ID + 1))
    manager.setCurrentUnitId(USER_ID, "not-a-unit")
    assertEquals("g7s1_starter1", manager.currentUnitIdNow(USER_ID))
}
```

- [ ] **Step 2: Run — expect FAIL**

- [ ] **Step 3: Implement DataStore key**

```kotlin
private fun currentUnitKey(userId: Long) = stringPreferencesKey("current_unit_$userId")

fun currentUnitId(userId: Long): Flow<String> =
    settingsStore.data.map { UnitCatalog.resolve(it[currentUnitKey(userId)]).id }

suspend fun currentUnitIdNow(userId: Long): String =
    UnitCatalog.resolve(settingsStore.data.first()[currentUnitKey(userId)]).id

suspend fun setCurrentUnitId(userId: Long, unitId: String) {
    val resolved = UnitCatalog.resolve(unitId).id
    settingsStore.edit { it[currentUnitKey(userId)] = resolved }
}
```

Do **not** call `mirrorLearnerSettings`. Wire `currentUnitId` through `writeUserSettings` / `exportUserSettings`.

- [ ] **Step 4: Bump backup to v10**

- `Snapshot.version` default `10`
- `UserSettingsPayload` add `val currentUnitId: String? = null`
- `validate`: `require(snapshot.version in 1..10)`
- `normalizeSettingsForVersion`: if `version < 10`, copy settings users with `currentUnitId = null`
- Do not reject unknown unit ids on restore
- Change androidTest future-version fixture from `10` to `11`
- Add a unit test: v9 payload → `currentUnitId == null`; v10 export includes the set id

- [ ] **Step 5: Tests green; commit** `feat(backup): snapshot v10 current unit setting`

---

### Task 2: Scoped newQueue (DAO + repository + Learn)

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/local/Daos.kt` (`ProgressDao`)
- Modify: `app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt`
- Modify: `app/src/test/java/com/vocablearn/ui/learn/LearnViewModelTest.kt`
- Create or extend androidTest: `app/src/androidTest/java/com/vocablearn/data/local/ProgressDaoLearnScopeTest.kt`

**Interfaces:**
- Consumes: `LearnScope`
- Produces:
  - `ProgressDao.newQueueByTags(userId, tags, limit)`
  - `ProgressDao.newQueueOwned(userId, limit)`
  - `ProgressDao.newCountByTags(userId, tags)`
  - `ProgressDao.newCountOwned(userId)`
  - `ReviewRepository.newQueue(userId, limit, scope: LearnScope)`
  - `ReviewRepository.newRemaining(userId, scope: LearnScope): Int`
  - Existing `newQueue(userId, limit)` **unchanged** (unscoped)

- [ ] **Step 1: androidTest — scoped queues**

```kotlin
@Test
fun newQueueByTagsReturnsOnlyThatUnitsUnseenSharedWords() = runBlocking {
    val user = database.userDao().insert(UserEntity(name = "Kid", avatarSeed = "fox"))
    val deck = database.deckDao().insert(DeckEntity(name = "G7", builtIn = true))
    val unit1 = database.wordDao().insert(
        WordEntity(text = "greet", definition = "招呼", tags = "grade7,starter1", deckId = deck),
    )
    database.wordDao().insert(
        WordEntity(text = "bottle", definition = "瓶子", tags = "grade7,starter2", deckId = deck),
    )
    val ownedDeck = database.deckDao().insert(DeckEntity(name = "Mine", ownerUserId = user))
    database.wordDao().insert(
        WordEntity(text = "private", definition = "mine", deckId = ownedDeck, ownerUserId = user),
    )

    val ids = database.progressDao().newQueueByTags(user, "grade7,starter1", 10).map { it.wordId }
    assertEquals(listOf(unit1), ids)
}

@Test
fun newQueueOwnedExcludesSiblingAndShared() = runBlocking {
    val learner = database.userDao().insert(UserEntity(name = "A", avatarSeed = "a"))
    val sibling = database.userDao().insert(UserEntity(name = "B", avatarSeed = "b"))
    val sharedDeck = database.deckDao().insert(DeckEntity(name = "Shared", builtIn = true))
    database.wordDao().insert(WordEntity(text = "shared", definition = "x", deckId = sharedDeck))
    val mine = database.deckDao().insert(DeckEntity(name = "Mine", ownerUserId = learner))
    val mineWord = database.wordDao().insert(
        WordEntity(text = "scan", definition = "y", deckId = mine, ownerUserId = learner),
    )
    val theirs = database.deckDao().insert(DeckEntity(name = "Mine", ownerUserId = sibling))
    database.wordDao().insert(
        WordEntity(text = "scan", definition = "z", deckId = theirs, ownerUserId = sibling),
    )
    val ids = database.progressDao().newQueueOwned(learner, 10).map { it.wordId }
    assertEquals(listOf(mineWord), ids)
}
```

SQL for `newQueueByTags` is the existing `newQueue` select list plus:

```sql
AND (w.ownerUserId IS NULL)
AND w.tags = :tags
AND p.wordId IS NULL
ORDER BY w.difficulty ASC, w.id ASC LIMIT :limit
```

`newQueueOwned`:

```sql
AND w.ownerUserId = :userId
AND p.wordId IS NULL
ORDER BY w.difficulty ASC, w.id ASC LIMIT :limit
```

Matching `COUNT(*)` queries for `newCountByTags` / `newCountOwned`.

- [ ] **Step 2: Repository dispatch**

```kotlin
suspend fun newQueue(userId: Long, limit: Int, scope: LearnScope): List<WordWithProgress> =
    when (scope) {
        is LearnScope.Textbook -> progressDao.newQueueByTags(userId, scope.tags, limit)
        LearnScope.MyWords -> progressDao.newQueueOwned(userId, limit)
    }

suspend fun newRemaining(userId: Long, scope: LearnScope): Int =
    when (scope) {
        is LearnScope.Textbook -> progressDao.newCountByTags(userId, scope.tags)
        LearnScope.MyWords -> progressDao.newCountOwned(userId)
    }
```

Keep `newQueue(userId, limit: Int = 10)` as the unscoped DAO call.

- [ ] **Step 3: LearnViewModel**

```kotlin
val unit = UnitCatalog.resolve(settings.currentUnitIdNow(userId))
val loaded = reviewRepo.newQueue(userId, 10, UnitCatalog.scopeFor(unit))
```

Empty path: keep `LearnPhase.DONE` and `R.string.learn_empty` (Task 3 will retarget the string). Do not call `submitReview`.

Update `LearnViewModelTest` mocks from `newQueue(USER_ID, 10)` to `newQueue(USER_ID, 10, any())` (or the concrete `LearnScope`).

- [ ] **Step 4: `recommendNext` uses scoped remaining**

```kotlin
suspend fun recommendNext(userId: Long, totalWords: Int): NextStep {
    val due = dueCount(userId)
    val scope = UnitCatalog.scopeFor(UnitCatalog.resolve(settings.currentUnitIdNow(userId)))
    val newAvailable = newRemaining(userId, scope)
    val atRisk = isStreakAtRisk(userId)
    return NextStepRecommender.recommend(due, newAvailable, nextDueAt(userId), System.currentTimeMillis(), atRisk)
}
```

`totalWords` stays on the signature for Home stats; do not use it for `newAvailable`.

- [ ] **Step 5: Tests green; commit** `feat(learn): scope newQueue to current unit`

---

### Task 3: Picker, Home card, i18n

**Files:**
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/res/values-zh-rCN/strings.xml`
- Modify: `app/src/main/java/com/vocablearn/ui/i18n/LocalizedLabels.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/explore/ExploreViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/explore/ExploreScreen.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/learn/LearnScreen.kt`
- Modify: Home / Explore / Learn ViewModel tests

**Interfaces:**
- Consumes: `UnitCatalog`, `SettingsManager.setCurrentUnitId`, `ReviewRepository.newRemaining`
- Produces: `fun CurriculumUnit.titleRes(): Int` in `LocalizedLabels.kt`

- [ ] **Step 1: Strings (both locales)**

Required keys (EN shown; write matching zh-CN):

- `curriculum_pack_g7s1` = `Grade 7 · Sem 1`
- `curriculum_pack_g7s2` = `Grade 7 · Sem 2`
- `curriculum_pack_g8s1` = `Grade 8 · Sem 1`
- `curriculum_pack_my_words` = `My words`
- One `curriculum_unit_<id>` per catalog id (textbook English title from the spec table)
- `home_this_unit` = `This unit`
- `home_unit_unseen` = `%1$d new in this unit`
- `home_change_unit` = `Change unit`
- `explore_units` = `Textbook units`
- `learn_empty` rewrite = `No new words left in this unit. Review due words or pick another unit.`
- `learn_change_unit` = `Pick another unit`

zh-CN pack labels: `七年级上` / `七年级下` / `八年级上` / `我的单词`. Unit strings: `七年级上 · 入门1 Hello!` style (keep the English textbook title).

- [ ] **Step 2: `LocalizedLabels`**

```kotlin
@StringRes
fun CurriculumUnit.titleRes(): Int = when (id) {
    "g7s1_starter1" -> R.string.curriculum_unit_g7s1_starter1
    // …every id…
    UnitCatalog.MY_WORDS_ID -> R.string.curriculum_unit_my_words
    else -> R.string.curriculum_unit_g7s1_starter1
}
```

- [ ] **Step 3: Explore picker**

`ExploreUiState` adds `currentUnitId: String`, `units: List<CurriculumUnit> = UnitCatalog.all`.

`selectUnit(id: String)` → `settings.setCurrentUnitId` then refresh.

UI: section above the deck browser — pack filter chips, then unit chips/cards. Selected unit highlighted. 48.dp min touch targets. `widthIn(max = 720.dp)`.

- [ ] **Step 4: Home card**

`HomeUiState` adds `currentUnitId`, `currentUnitUnseen: Int`.

Card under the next-step card: localized title, `home_unit_unseen`, primary Learn if unseen > 0 else `home_change_unit` → Explore. Do not change next-step priority.

- [ ] **Step 5: Learn empty CTA**

On empty Learn, show `learn_change_unit` calling the existing Explore navigation (thread `onExplore` through `LearnScreen` / `NavGraph` if missing).

- [ ] **Step 6: Tests + commit** `feat(ui): unit picker and Home this-unit card`

---

### Task 4: Seed examples + blank-field backfill

**Files:**
- Create: `app/src/test/java/com/vocablearn/data/seed/SeedExampleQualityTest.kt`
- Modify: `app/src/main/java/com/vocablearn/data/repository/WordRepository.kt`
- Modify: `app/src/main/java/com/vocablearn/data/seed/SeedData.kt`
- Modify: `app/src/main/java/com/vocablearn/data/seed/ZhejiangGradeSeedWords.kt`
- Modify: `app/src/test/java/com/vocablearn/data/seed/SeedDataTopUpTest.kt`
- Modify: `app/src/main/java/com/vocablearn/data/local/Daos.kt` (`WordDao.bySyncId` if missing)

**Interfaces:**
- Produces: `WordRepository.backfillBlankSeedExamples(seeds: List<WordEntity>): Int`
- Quality helper (test or domain): whole-word / whole-phrase containment, case-insensitive

- [ ] **Step 1: Failing quality test (the content contract)**

```kotlin
class SeedExampleQualityTest {
    @Test
    fun everySeedWordHasExampleContainingTheTargetAndAZhTranslation() {
        val words = ZhejiangGradeSeedWords.grade7Sem1 +
            ZhejiangGradeSeedWords.grade7Sem2 +
            ZhejiangGradeSeedWords.grade8Sem1
        val missing = words.filterNot { word ->
            word.example.isNotBlank() &&
                word.exampleTranslation.isNotBlank() &&
                containsTarget(word.example, word.text)
        }
        assertTrue("missing examples (${missing.size}): ${missing.take(8).map { it.text }}", missing.isEmpty())
    }

    private fun containsTarget(example: String, target: String): Boolean {
        val needle = Regex.escape(target.trim())
        return Regex("(?<!\\p{L})$needle(?!\\p{L})", RegexOption.IGNORE_CASE).containsMatchIn(example)
    }
}
```

`ZhejiangGradeSeedWords` is `internal` — either keep the test in the same module/package or add `internal` test visibility via `SeedData.allSeedWords(): List<WordEntity>` (prefer a `SeedData` helper so the test stays `com.vocablearn.data.seed`).

- [ ] **Step 2: Run — expect FAIL** on empty examples

- [ ] **Step 3: Backfill (TDD first)**

Test: insert a shared word with `syncId = SyncIds.builtinWord("greet")`, empty example; after `ensureSeedLibrary()`, that row’s example is non-blank; a second row with a custom example `"Keep my sentence."` is unchanged.

```kotlin
internal suspend fun backfillBlankSeedExamples(seeds: List<WordEntity>): Int {
    var updated = 0
    seeds.forEach { seed ->
        val existing = wordDao.bySyncId(seed.syncId) ?: return@forEach
        val nextExample = existing.example.ifBlank { seed.example }
        val nextTr = existing.exampleTranslation.ifBlank { seed.exampleTranslation }
        if (nextExample != existing.example || nextTr != existing.exampleTranslation) {
            wordDao.update(existing.copy(example = nextExample, exampleTranslation = nextTr))
            updated += 1
        }
    }
    return updated
}
```

Call it from `ensureSeedLibrary()` after `addSharedSeedWords`.

If `WordDao.bySyncId` does not exist:

```kotlin
@Query("SELECT * FROM words WHERE syncId = :syncId LIMIT 1")
suspend fun bySyncId(syncId: String): WordEntity?
```

- [ ] **Step 4: Author examples for all 1,258 seed rows**

Fill the 5th and 6th `w(...)` arguments (today `""`, `""`). Rules:

- One natural English sentence or short dialogue line.
- Target `text` appears as a whole word/phrase (the quality test is the gate).
- Chinese `exampleTranslation` matches the sentence, not the definition alone.
- Do not invent a second definition. Do not leave placeholders like `TODO` or `...`.
- Author **every** row in G7S1, G7S2, and G8S1. The quality test must be empty-missing.

Work pack-by-pack in the same task if needed, but do not mark this task done until `SeedExampleQualityTest` is green.

- [ ] **Step 5: `assembleDebug` + unit tests green; commit** `feat(seed): add unit examples and blank-field backfill`

---

### Task 5: Unit-aligned passages

**Files:**
- Modify: `app/src/main/java/com/vocablearn/domain/reading/Passage.kt`
- Modify: `app/src/test/java/com/vocablearn/domain/reading/PassageCatalogTest.kt`
- Modify: `app/src/main/java/com/vocablearn/data/repository/ReadingRepository.kt`
- Existing reading ViewModel tests if they hard-code old ids (`happy_holiday`, …)

**Interfaces:**
- Produces: `Passage(id, title, body, targetWords, unitId)`
- `PassageCatalog.all.size == 26`
- `ReadingRepository.listPassages` sorts current unit first

- [ ] **Step 1: Update tests first**

Replace `size in 10..15` with `size == 26`. Add:

```kotlin
@Test
fun everyPassageMapsToATextbookUnitAndTargetsStayInThatUnit() {
    val byTags = SeedData.seedWordsByTags() // add helper: Map<String, Set<String>> text by tags
    PassageCatalog.all.forEach { passage ->
        val unit = UnitCatalog.byId(passage.unitId)
        assertTrue(unit != null && unit.pack != CurriculumPack.MY_WORDS)
        val allowed = byTags[unit!!.seedTags].orEmpty()
        passage.targetWords.forEach { target ->
            assertTrue("$target not in ${unit.id}", target in allowed)
        }
    }
}
```

Keep: unique ids, targets non-empty, targets in seed, targets in body.

- [ ] **Step 2: Run — expect FAIL**

- [ ] **Step 3: Extend `Passage` and replace the catalog**

```kotlin
data class Passage(
    val id: String,
    val title: String,
    val body: String,
    val targetWords: List<String>,
    val unitId: String,
)
```

One passage per textbook unit:

- `id = "read_" + unitId` (e.g. `read_g8s1_u1`)
- `title` = textbook unit title from the spec table
- `body` = 2–4 short English sentences that recycle 2–3 headwords from that unit
- `targetWords` = those 2–3 headwords, each present as a whole word in `body`

Delete the old 14 generic passages (completed ids in DataStore may linger; reading list simply won’t show them — acceptable, no migration).

Add `SeedData.seedWordsByTags(): Map<String, Set<String>>` from the three grade lists.

- [ ] **Step 4: Sort reading list**

```kotlin
suspend fun listPassages(userId: Long): List<PassageListItem> {
    val current = settings.currentUnitIdNow(userId)
    val completed = settings.completedPassageIdsNow(userId)
    return PassageCatalog.all
        .sortedByDescending { it.unitId == current }
        .map { /* existing PassageListItem mapping */ }
}
```

- [ ] **Step 5: Tests green; commit** `feat(reading): replace catalog with 26 unit passages`

---

### Task 6: Docs gate + verify

**Files:**
- Modify: `docs/agents/status.md` (active goal, backup v10, new ponytails)
- Modify: `docs/agents/requirements.md` (backup version 10)
- Modify: `docs/agents/architecture.md` (`domain/curriculum`)
- Modify: `docs/README.md` (already indexed if Task 0 docs landed; confirm)
- Modify: this plan’s progress table

- [ ] **Step 1:** Mark phases ✅ only when their tests are green.
- [ ] **Step 2:** `./gradlew :app:assembleDebug :app:testDebugUnitTest`
- [ ] **Step 3:** Commit `docs(curriculum): mark study-path program complete`

---

## Out of scope (do not sneak in)

- Play listing, parent-assign, unit-locked Review, Room unit table, JSON asset rewrite
- Grade 8 Sem 2 / Grade 9
- P2P sync of current unit
- Built-in deck delete for leftover launch packs
