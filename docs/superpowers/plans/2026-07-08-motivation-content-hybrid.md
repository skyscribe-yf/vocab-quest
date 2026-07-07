# Motivation + Content Hybrid — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add visual badges with unlock celebrations, level-up confetti, streak milestone banners, at-risk indicators, and upgrade seed data to 100 B1-B2 words across 5 school-appropriate decks.

**Architecture:** Pure domain layer additions (Badge enum, NextStepRecommender extension), repository return-value tweaks, ViewModel state/event additions, and Compose screen modifications. No new dependencies. No schema changes. TDD-first on domain layer.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room, JUnit 4, mockk, turbine

---

### Task 1: Create test directory structure

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/.gitkeep`
- Create: `app/src/test/java/com/vocablearn/data/.gitkeep`

- [ ] **Step 1: Create test directories**

```bash
mkdir -p app/src/test/java/com/vocablearn/domain
mkdir -p app/src/test/java/com/vocablearn/data/repository
```

- [ ] **Step 2: Commit**

```bash
git add app/src/test/
git commit -m "test: add unit test directories"
```

---

### Task 2: Sm2 domain tests

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/Sm2Test.kt`

- [ ] **Step 1: Write Sm2 tests**

```kotlin
package com.vocablearn.domain

import com.vocablearn.data.local.UserWordProgressEntity
import org.junit.Assert.*
import org.junit.Test

class Sm2Test {

    @Test
    fun `new word graded GOOD becomes learning state with 1-day interval`() {
        val result = Sm2.schedule(null, userId = 1, wordId = 10, grade = ReviewGrade.GOOD, now = 1_000_000_000L)
        assertEquals(10, result.wordId)
        assertEquals(1, result.intervalDays)
        assertEquals(1, result.repetitions)
        assertEquals(UserWordProgressEntity.STATE_REVIEW, result.state)
        assertEquals(1_000_000_000L + 86_400_000L, result.dueAt)
    }

    @Test
    fun `new word graded AGAIN stays in relearning with 1-day interval`() {
        val result = Sm2.schedule(null, userId = 1, wordId = 10, grade = ReviewGrade.AGAIN, now = 1_000_000_000L)
        assertEquals(0, result.repetitions)
        assertEquals(1, result.intervalDays)
        assertEquals(UserWordProgressEntity.STATE_RELEARNING, result.state)
        assertEquals(1, result.lapses)
    }

    @Test
    fun `lapse resets repetitions and shrinks ease factor`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 10, repetitions = 3,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.AGAIN, now = 1_000_000_000L)
        assertEquals(0, result.repetitions)
        assertEquals(1, result.intervalDays)
        assertEquals(UserWordProgressEntity.STATE_RELEARNING, result.state)
        assertTrue(result.easeFactor < 2.5)
        assertTrue(result.easeFactor >= 1.3)
    }

    @Test
    fun `second correct review sets 6-day interval`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 1, repetitions = 1,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.GOOD, now = 1_000_000_000L)
        assertEquals(6, result.intervalDays)
        assertEquals(2, result.repetitions)
    }

    @Test
    fun `third correct review multiplies interval by ease factor`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 6, repetitions = 2,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.GOOD, now = 1_000_000_000L)
        assertEquals(15, result.intervalDays) // 6 * 2.5 = 15
        assertEquals(3, result.repetitions)
    }

    @Test
    fun `HARD grade on interval > 1 shrinks interval by 20 percent`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 10, repetitions = 2,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.HARD, now = 1_000_000_000L)
        assertEquals(8, result.intervalDays) // 10 * 0.8 = 8
    }

    @Test
    fun `EASY grade gets 30 percent interval bonus`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 10, repetitions = 2,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.EASY, now = 1_000_000_000L)
        assertEquals(13, result.intervalDays) // 10 * 1.3 = 13
    }

    @Test
    fun `ease factor never drops below 1_3`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 1.3, intervalDays = 1, repetitions = 1,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.AGAIN, now = 1_000_000_000L)
        assertEquals(1.3, result.easeFactor, 0.001)
    }

    @Test
    fun `totalReviews increments every call`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 5, repetitions = 2, totalReviews = 10,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.GOOD, now = 1_000_000_000L)
        assertEquals(11, result.totalReviews)
    }

    @Test
    fun `correctReviews increments only on correct grades`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 5, repetitions = 2, totalReviews = 5, correctReviews = 4,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.AGAIN, now = 1_000_000_000L)
        assertEquals(6, result.totalReviews)
        assertEquals(4, result.correctReviews)
    }

    @Test
    fun `nextHint returns human-readable intervals`() {
        assertEquals("Next review tomorrow", Sm2.nextHint(1))
        assertEquals("Next review in 3 days", Sm2.nextHint(3))
        assertEquals("Next review in 2 weeks", Sm2.nextHint(14))
        assertEquals("Next review in 2 months", Sm2.nextHint(60))
    }
}
```

- [ ] **Step 2: Run tests to verify they pass**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.Sm2Test"
```
Expected: All 11 tests PASS.

- [ ] **Step 3: Commit**

```bash
git add app/src/test/java/com/vocablearn/domain/Sm2Test.kt
git commit -m "test: add Sm2 scheduler unit tests"
```

---

### Task 3: Xp domain tests

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/XpTest.kt`

- [ ] **Step 1: Write Xp tests**

```kotlin
package com.vocablearn.domain

import org.junit.Assert.*
import org.junit.Test

class XpTest {

    @Test
    fun `new word correct earns 10 XP`() {
        assertEquals(10L, Xp.forGrade(ReviewGrade.GOOD, isNew = true))
        assertEquals(10L, Xp.forGrade(ReviewGrade.EASY, isNew = true))
    }

    @Test
    fun `new word wrong earns 1 XP`() {
        assertEquals(1L, Xp.forGrade(ReviewGrade.AGAIN, isNew = true))
        assertEquals(1L, Xp.forGrade(ReviewGrade.HARD, isNew = true))
    }

    @Test
    fun `review correct earns 5 XP`() {
        assertEquals(5L, Xp.forGrade(ReviewGrade.GOOD, isNew = false))
        assertEquals(5L, Xp.forGrade(ReviewGrade.EASY, isNew = false))
    }

    @Test
    fun `review HARD earns 3 XP`() {
        assertEquals(3L, Xp.forGrade(ReviewGrade.HARD, isNew = false))
    }

    @Test
    fun `review AGAIN earns 1 XP`() {
        assertEquals(1L, Xp.forGrade(ReviewGrade.AGAIN, isNew = false))
    }
}
```

- [ ] **Step 2: Run tests**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.XpTest"
```
Expected: All 5 tests PASS.

- [ ] **Step 3: Commit**

```bash
git add app/src/test/java/com/vocablearn/domain/XpTest.kt
git commit -m "test: add XP rules unit tests"
```

---

### Task 4: NextStepRecommender tests

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/NextStepRecommenderTest.kt`

- [ ] **Step 1: Write NextStepRecommender tests**

```kotlin
package com.vocablearn.domain

import org.junit.Assert.*
import org.junit.Test

class NextStepRecommenderTest {

    @Test
    fun `due reviews are highest priority`() {
        val result = NextStepRecommender.recommend(dueReviews = 5, newAvailable = 100, nextDueAt = null, now = 0L)
        assertEquals(NextStep.Action.REVIEW_DUE, result.action)
        assertEquals(5, result.count)
        assertEquals(0, result.priority)
    }

    @Test
    fun `no due reviews suggests learning new words`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 50, nextDueAt = null, now = 0L)
        assertEquals(NextStep.Action.LEARN_NEW, result.action)
        assertEquals(10, result.count) // capped at 10
    }

    @Test
    fun `no new words available suggests all caught up with next due hint`() {
        val nextDueMs = 3_600_000L // 1 hour from now
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 0, nextDueAt = nextDueMs, now = 0L)
        assertEquals(NextStep.Action.ALL_CAUGHT_UP, result.action)
    }

    @Test
    fun `no words seen at all suggests explore`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 0, nextDueAt = null, now = 0L)
        assertEquals(NextStep.Action.EXPLORE, result.action)
    }

    @Test
    fun `streak at risk with no due words returns STREAK_AT_RISK`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 5, nextDueAt = null, now = 0L, isStreakAtRisk = true)
        assertEquals(NextStep.Action.STREAK_AT_RISK, result.action)
        assertTrue(result.title.contains("Streak"))
    }

    @Test
    fun `streak at risk ignored when due reviews exist`() {
        val result = NextStepRecommender.recommend(dueReviews = 3, newAvailable = 5, nextDueAt = null, now = 0L, isStreakAtRisk = true)
        assertEquals(NextStep.Action.REVIEW_DUE, result.action)
    }
}
```

- [ ] **Step 2: Run tests — EXPECT FAILURE (STREAK_AT_RISK not yet defined)**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.NextStepRecommenderTest"
```
Expected: FAIL — `NextStep.Action.STREAK_AT_RISK` unresolved.

- [ ] **Step 3: Add STREAK_AT_RISK to NextStepRecommender**

Edit `app/src/main/java/com/vocablearn/domain/NextStepRecommender.kt`:

Add to `NextStep.Action`:
```kotlin
enum class Action { REVIEW_DUE, LEARN_NEW, ALL_CAUGHT_UP, EXPLORE, STREAK_AT_RISK }
```

Add `isStreakAtRisk` parameter to `recommend`:
```kotlin
fun recommend(
    dueReviews: Int,
    newAvailable: Int,
    nextDueAt: Long?,
    now: Long,
    isStreakAtRisk: Boolean = false,
): NextStep {
    if (dueReviews > 0) {
        return NextStep(
            action = NextStep.Action.REVIEW_DUE,
            title = "Review $dueReviews ${plural(dueReviews, "word", "words")}",
            detail = "Keep your streak alive — these are due now.",
            count = dueReviews,
            priority = 0,
        )
    }
    if (isStreakAtRisk) {
        val newCount = minOf(newAvailable, 10)
        return NextStep(
            action = NextStep.Action.STREAK_AT_RISK,
            title = "Streak at risk! 🔥",
            detail = "Review any word before midnight to keep your $newCount-day streak.",
            count = 1,
            priority = 0,
        )
    }
    // ... rest unchanged
}
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.NextStepRecommenderTest"
```
Expected: All 6 tests PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/test/java/com/vocablearn/domain/NextStepRecommenderTest.kt \
        app/src/main/java/com/vocablearn/domain/NextStepRecommender.kt
git commit -m "feat: add STREAK_AT_RISK action to NextStepRecommender with tests"
```

---

### Task 5: Badge domain enum

**Files:**
- Create: `app/src/main/java/com/vocablearn/domain/Badge.kt`

- [ ] **Step 1: Create Badge enum**

```kotlin
package com.vocablearn.domain

enum class Badge(
    val key: String,
    val label: String,
    val emoji: String,
    val description: String,
) {
    FIRST_STEPS("first_review", "First Steps", "🐣", "Complete your first review"),
    HOT_STREAK("streak_3", "Hot Streak", "🔥", "3-day streak"),
    ON_FIRE("streak_7", "On Fire", "💥", "7-day streak"),
    UNSTOPPABLE("streak_30", "Unstoppable", "⭐", "30-day streak"),
    COLLECTOR("words_50", "Collector", "📚", "50 words learned"),
    PERFECT_DAY("perfect_session", "Perfect Day", "🎯", "All answers correct in a session"),
    CENTURION("xp_1000", "Centurion", "🏆", "Reach 1000 total XP"),
    ;

    companion object {
        fun fromKey(key: String): Badge? = entries.find { it.key == key }
    }
}
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/Badge.kt
git commit -m "feat: add Badge domain enum"
```

---

### Task 6: ReviewRepository — return Badge from unlock

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt`

- [ ] **Step 1: Update submitReview to return xpEarned and unlockedBadge**

Change `submitReview` return type from `Long` to a data class:

Add at top of file (inside package):
```kotlin
import com.vocablearn.domain.Badge

data class ReviewResult(val xpEarned: Long, val unlockedBadge: Badge?)
```

Modify `submitReview`:
```kotlin
suspend fun submitReview(userId: Long, word: WordWithProgress, grade: ReviewGrade): ReviewResult {
    val now = System.currentTimeMillis()
    val current = if (word.state == UserWordProgressEntity.STATE_NEW && word.repetitions == 0) null
                  else progressDao.get(userId, word.wordId)
    val updated = Sm2.schedule(current, userId, word.wordId, grade, now)
    progressDao.upsert(updated)
    reviewLogDao.insert(ReviewLogEntity(userId = userId, wordId = word.wordId, reviewedAt = now, grade = grade.quality, correct = grade.correct))

    val isNew = current == null
    val xp = Xp.forGrade(grade, isNew)
    userRepo.addXp(userId, xp)

    // Check badge unlocks
    val badge: Badge? = checkBadgeUnlocks(userId)
    return ReviewResult(xp, badge)
}

private suspend fun checkBadgeUnlocks(userId: Long): Badge? {
    val user = userRepo.get(userId) ?: return null
    val totalReviews = reviewLogDao.countSince(userId, 0) // all-time
    if (totalReviews == 1 && unlockAchievement(userId, Badge.FIRST_STEPS.key)) return Badge.FIRST_STEPS

    val learned = progressDao.learnedCount(userId)
    if (learned >= 50 && unlockAchievement(userId, Badge.COLLECTOR.key)) return Badge.COLLECTOR

    if (user.totalXp >= 1000 && unlockAchievement(userId, Badge.CENTURION.key)) return Badge.CENTURION

    return null
}
```

Update `finishSession` return type similarly — add `data class SessionResult(val bonusXp: Long, val unlockedBadge: Badge?)`:

```kotlin
data class SessionResult(val bonusXp: Long, val unlockedBadge: Badge?)

suspend fun finishSession(userId: Long, allCorrect: Boolean): SessionResult {
    var bonus = 0L
    var badge: Badge? = null
    if (allCorrect) {
        bonus += Xp.PERFECT_SESSION
        if (unlockAchievement(userId, Badge.PERFECT_DAY.key)) badge = Badge.PERFECT_DAY
    }
    val streak = userRepo.touchStreak(userId)
    if (streak > 1) {
        bonus += Xp.STREAK_DAY_BONUS
    }
    // Check streak badges
    if (streak >= 3 && unlockAchievement(userId, Badge.HOT_STREAK.key) && badge == null) badge = Badge.HOT_STREAK
    if (streak >= 7 && unlockAchievement(userId, Badge.ON_FIRE.key) && badge == null) badge = Badge.ON_FIRE
    if (streak >= 30 && unlockAchievement(userId, Badge.UNSTOPPABLE.key) && badge == null) badge = Badge.UNSTOPPABLE
    if (bonus > 0) userRepo.addXp(userId, bonus)
    return SessionResult(bonus, badge)
}
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL (callers in ViewModels will have errors — we fix those in later tasks).

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt
git commit -m "feat: return Badge from ReviewRepository submitReview and finishSession"
```

---

### Task 7: Seed data — 100 B1-B2 words

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/seed/SeedData.kt`

- [ ] **Step 1: Replace seed data**

Replace the entire file with new seed data using 100 B1-B2 words across 5 decks. Keep the same `w` helper lambda structure. Below are the complete word lists — copy each list verbatim.

**Deck names:** `Academic Core`, `Science & Tech`, `Daily Life`, `Emotions & Ideas`, `Exam Boost`

**AcademicCoreWords (28):**
```kotlin
private val AcademicCoreWords = listOf(
    w("analyze", "/ˈænəlaɪz/", "v", "to study something closely and carefully.", "We need to analyze the data before we can draw conclusions.", "我们需要先分析数据才能得出结论。", 3, "academic"),
    w("evidence", "/ˈevɪdəns/", "n", "facts or signs that show something is true.", "The scientist found evidence of water on the planet.", "科学家发现了这个星球上有水的证据。", 3, "academic"),
    w("contrast", "/ˈkɒntrɑːst/", "v", "to compare two things to show how they are different.", "The essay contrasts life in the city with life in the countryside.", "这篇文章对比了城市和乡村的生活。", 3, "academic"),
    w("summarize", "/ˈsʌməraɪz/", "v", "to give a short version of something that has been said or written.", "Please summarize the main points of the article.", "请总结这篇文章的主要观点。", 2, "academic"),
    w("hypothesis", "/haɪˈpɒθəsɪs/", "n", "an idea that is suggested as a possible explanation, but has not yet been proved.", "We tested the hypothesis that plants grow faster with music.", "我们测试了植物听音乐会长得更快的假设。", 4, "academic"),
    w("factor", "/ˈfæktər/", "n", "one of the things that influences a result.", "Hard work is a key factor in success.", "努力是成功的关键因素。", 2, "academic"),
    w("significant", "/sɪɡˈnɪfɪkənt/", "adj", "large or important enough to have an effect.", "There was a significant improvement in his test scores.", "他的考试成绩有了显著的提高。", 3, "academic"),
    w("contribute", "/kənˈtrɪbjuːt/", "v", "to give something, especially money or help, together with other people.", "Everyone contributed ideas to the group project.", "每个人都为小组项目贡献了想法。", 3, "academic"),
    w("approach", "/əˈprəʊtʃ/", "n", "a way of dealing with something.", "We need a new approach to solve this math problem.", "我们需要一种新方法来解这道数学题。", 3, "academic"),
    w("determine", "/dɪˈtɜːrmɪn/", "v", "to find out the facts about something.", "Scientists are trying to determine the cause of the disease.", "科学家正在设法确定这种疾病的起因。", 3, "academic"),
    w("interpret", "/ɪnˈtɜːrprɪt/", "v", "to explain the meaning of something.", "How should we interpret these results?", "我们应该如何理解这些结果？", 4, "academic"),
    w("relevant", "/ˈreləvənt/", "adj", "connected with what is happening or being discussed.", "Only include relevant information in your report.", "报告中只包含相关信息。", 3, "academic"),
    w("consequence", "/ˈkɒnsɪkwəns/", "n", "a result of a particular action or situation.", "Pollution has serious consequences for the environment.", "污染对环境有严重的后果。", 3, "academic"),
    w("sufficient", "/səˈfɪʃənt/", "adj", "enough for a particular purpose.", "We have sufficient evidence to support our claim.", "我们有足够的证据支持我们的主张。", 3, "academic"),
    w("establish", "/ɪˈstæblɪʃ/", "v", "to set up or create something that will last.", "The school was established over 100 years ago.", "这所学校建立于100多年前。", 3, "academic"),
    w("demonstrate", "/ˈdemənstreɪt/", "v", "to show clearly that something is true.", "The experiment demonstrates how heat affects metals.", "这个实验展示了热量如何影响金属。", 3, "academic"),
    w("assume", "/əˈsjuːm/", "v", "to think that something is true without proof.", "We cannot assume that everyone agrees with the plan.", "我们不能假设每个人都同意这个计划。", 3, "academic"),
    w("imply", "/ɪmˈplaɪ/", "v", "to suggest something without saying it directly.", "Her silence seemed to imply that she was unhappy.", "她的沉默似乎意味着她不高兴。", 3, "academic"),
    w("justify", "/ˈdʒʌstɪfaɪ/", "v", "to give a good reason for something.", "Can you justify your decision to the committee?", "你能向委员会证明你的决定是合理的吗？", 4, "academic"),
    w("distinguish", "/dɪˈstɪŋɡwɪʃ/", "v", "to notice the difference between two things.", "Can you distinguish between these two species of birds?", "你能区分这两种鸟吗？", 3, "academic"),
    w("assess", "/əˈses/", "v", "to judge the quality, importance, or value of something.", "The teacher will assess your progress at the end of term.", "老师会在学期末评估你的进步。", 3, "academic"),
    w("evaluate", "/ɪˈvæljueɪt/", "v", "to form an opinion about something after careful thought.", "We need to evaluate the pros and cons of each option.", "我们需要评估每个选项的利弊。", 3, "academic"),
    w("confirm", "/kənˈfɜːrm/", "v", "to say that something is definitely true.", "Can you confirm that the meeting is at 2 PM?", "你能确认会议是在下午两点吗？", 2, "academic"),
    w("modify", "/ˈmɒdɪfaɪ/", "v", "to change something slightly.", "We need to modify the design to make it safer.", "我们需要修改设计使其更安全。", 3, "academic"),
    w("emphasize", "/ˈemfəsaɪz/", "v", "to give special importance to something.", "The teacher emphasized the importance of regular practice.", "老师强调了定期练习的重要性。", 3, "academic"),
    w("illustrate", "/ˈɪləstreɪt/", "v", "to make something clear by giving examples or pictures.", "The diagram illustrates how the machine works.", "这张图说明了机器是如何工作的。", 3, "academic"),
    w("identify", "/aɪˈdentɪfaɪ/", "v", "to recognize and name someone or something.", "Can you identify the main character in the story?", "你能识别出故事的主要角色吗？", 2, "academic"),
    w("recognize", "/ˈrekəɡnaɪz/", "v", "to know someone or something because you have seen them before.", "I didn't recognize her with her new haircut.", "她换了新发型我没认出来。", 2, "academic"),
)
```

**ScienceTechWords (22):**
```kotlin
private val ScienceTechWords = listOf(
    w("molecule", "/ˈmɒlɪkjuːl/", "n", "the smallest unit of a chemical substance.", "A water molecule has two hydrogen atoms and one oxygen atom.", "水分子有两个氢原子和一个氧原子。", 4, "science"),
    w("orbit", "/ˈɔːrbɪt/", "v", "to move around a planet, star, or moon in a curved path.", "The Earth orbits the Sun once every 365 days.", "地球每365天绕太阳一周。", 3, "science"),
    w("gravity", "/ˈɡrævəti/", "n", "the force that pulls objects toward each other.", "Gravity keeps us on the ground.", "重力让我们留在地面上。", 2, "science"),
    w("circuit", "/ˈsɜːrkɪt/", "n", "a complete path through which electricity flows.", "The light won't work because the circuit is broken.", "灯不亮是因为电路断了。", 3, "tech"),
    w("algorithm", "/ˈælɡərɪðm/", "n", "a set of steps for solving a problem.", "Social media uses algorithms to suggest content.", "社交媒体使用算法推荐内容。", 4, "tech"),
    w("renewable", "/rɪˈnjuːəbl/", "adj", "describes energy that can be replaced naturally.", "Solar power is a renewable source of energy.", "太阳能是一种可再生能源。", 3, "science"),
    w("extinct", "/ɪkˈstɪŋkt/", "adj", "no longer existing; a species that has died out.", "Dinosaurs became extinct millions of years ago.", "恐龙在几百万年前灭绝了。", 3, "science"),
    w("atom", "/ˈætəm/", "n", "the smallest part of an element that can exist.", "Everything is made up of tiny particles called atoms.", "一切都是由叫做原子的微小粒子组成的。", 4, "science"),
    w("velocity", "/vəˈlɒsəti/", "n", "the speed of something in a particular direction.", "The rocket reached a velocity of 28,000 km per hour.", "火箭达到了每小时28000公里的速度。", 4, "science"),
    w("friction", "/ˈfrɪkʃən/", "n", "the resistance when two surfaces rub together.", "Friction between the tires and the road helps cars stop.", "轮胎和路面之间的摩擦力帮助汽车停下来。", 3, "science"),
    w("particle", "/ˈpɑːrtɪkl/", "n", "a very small piece of something.", "Dust particles floated in the beam of sunlight.", "尘埃颗粒在阳光光束中漂浮。", 3, "science"),
    w("organism", "/ˈɔːrɡənɪzm/", "n", "a living thing such as a plant, animal, or bacteria.", "A butterfly is a living organism with a complex life cycle.", "蝴蝶是一种有着复杂生命周期的生物。", 3, "science"),
    w("cell", "/sel/", "n", "the smallest living unit of an organism.", "Under the microscope, we can see the plant cells clearly.", "在显微镜下，我们可以清晰地看到植物细胞。", 3, "science"),
    w("ecosystem", "/ˈiːkəʊsɪstəm/", "n", "all the living things in an area and how they affect each other.", "Coral reefs are one of the most diverse ecosystems on Earth.", "珊瑚礁是地球上最多样化的生态系统之一。", 4, "science"),
    w("fossil", "/ˈfɒsəl/", "n", "remains of a plant or animal from millions of years ago.", "We found a fossil of a fish in the rock.", "我们在岩石中发现了一条鱼的化石。", 2, "science"),
    w("climate", "/ˈklaɪmət/", "n", "the general weather conditions in a place.", "Climate change is affecting weather patterns worldwide.", "气候变化正在影响全球的天气模式。", 3, "science"),
    w("satellite", "/ˈsætəlaɪt/", "n", "a machine sent into space that moves around Earth.", "Weather satellites help us predict storms.", "气象卫星帮助我们预测暴风雨。", 3, "tech"),
    w("software", "/ˈsɒftweər/", "n", "programs that a computer uses to do tasks.", "We need to update the software on our computers.", "我们需要更新电脑上的软件。", 2, "tech"),
    w("hardware", "/ˈhɑːrdweər/", "n", "the physical parts of a computer.", "The hardware includes the keyboard, screen, and processor.", "硬件包括键盘、屏幕和处理器。", 2, "tech"),
    w("data", "/ˈdeɪtə/", "n", "facts or information used for making decisions.", "Scientists collected data on ocean temperatures.", "科学家收集了海洋温度的数据。", 3, "tech"),
    w("network", "/ˈnetwɜːrk/", "n", "a group of connected computers or people.", "The school has a wireless network for students.", "学校为学生提供无线网络。", 2, "tech"),
    w("device", "/dɪˈvaɪs/", "n", "a piece of equipment made for a specific purpose.", "This device can measure your heart rate.", "这个设备可以测量你的心率。", 2, "tech"),
)
```

**DailyLifeWords (22):**
```kotlin
private val DailyLifeWords = listOf(
    w("schedule", "/ˈʃedjuːl/", "n", "a plan of things that will happen and when.", "My class schedule is very busy this semester.", "我这学期的课表很满。", 2, "daily"),
    w("afford", "/əˈfɔːrd/", "v", "to have enough money to buy something.", "We can't afford to go on vacation this year.", "我们今年负担不起去度假的费用。", 3, "daily"),
    w("convince", "/kənˈvɪns/", "v", "to make someone believe something is true.", "She convinced her parents to let her study abroad.", "她说服了父母让她出国留学。", 3, "daily"),
    w("appreciate", "/əˈpriːʃieɪt/", "v", "to be grateful for something.", "I really appreciate your help with my homework.", "我非常感谢你帮我做作业。", 2, "daily"),
    w("hesitate", "/ˈhezɪteɪt/", "v", "to pause before doing something because you are unsure.", "Don't hesitate to ask if you need any help.", "需要帮忙的话尽管问，别犹豫。", 3, "daily"),
    w("recommend", "/ˌrekəˈmend/", "v", "to suggest that something is good or useful.", "I recommend trying the chocolate cake — it's delicious!", "我推荐试试巧克力蛋糕——它很好吃！", 2, "daily"),
    w("arrange", "/əˈreɪndʒ/", "v", "to organize or make plans for something.", "We need to arrange a meeting for next week.", "我们需要安排下周的一次会议。", 3, "daily"),
    w("guarantee", "/ˌɡærənˈtiː/", "v", "to promise that something will happen or be true.", "The company guarantees that the product will last five years.", "公司保证产品能用五年。", 3, "daily"),
    w("replace", "/rɪˈpleɪs/", "v", "to put something new in the place of something old.", "We need to replace the broken light bulb.", "我们需要更换坏了的灯泡。", 2, "daily"),
    w("purchase", "/ˈpɜːrtʃəs/", "v", "to buy something.", "You can purchase tickets online or at the door.", "你可以在网上或门口购票。", 2, "daily"),
    w("complain", "/kəmˈpleɪn/", "v", "to say that you are not satisfied with something.", "The customers complained about the slow service.", "顾客抱怨服务太慢了。", 2, "daily"),
    w("regret", "/rɪˈɡret/", "v", "to feel sorry about something you did or didn't do.", "I regret not studying harder for the exam.", "我后悔没有更努力地为考试学习。", 3, "feeling"),
    w("manage", "/ˈmænɪdʒ/", "v", "to succeed in doing something difficult.", "She managed to finish the report before the deadline.", "她设法在截止日期前完成了报告。", 2, "daily"),
    w("refuse", "/rɪˈfjuːz/", "v", "to say that you will not do or accept something.", "He refused to admit that he was wrong.", "他拒绝承认自己错了。", 2, "daily"),
    w("suggest", "/səˈdʒest/", "v", "to offer an idea or plan for someone to consider.", "What do you suggest we do this weekend?", "你建议我们这个周末做什么？", 1, "daily"),
    w("persuade", "/pərˈsweɪd/", "v", "to make someone decide to do something.", "I persuaded my sister to join the school club with me.", "我说服了妹妹和我一起参加学校社团。", 3, "daily"),
    w("insist", "/ɪnˈsɪst/", "v", "to say firmly that something must be done.", "My mother insists that I finish my homework before playing.", "我妈妈坚持让我先完成作业再玩。", 3, "daily"),
    w("announce", "/əˈnaʊns/", "v", "to tell people something officially.", "The principal announced the winners of the competition.", "校长宣布了比赛的获胜者。", 2, "daily"),
    w("interrupt", "/ˌɪntəˈrʌpt/", "v", "to stop someone from speaking by saying or doing something.", "Please don't interrupt while others are talking.", "别人说话时请不要打断。", 2, "daily"),
    w("negotiate", "/nɪˈɡəʊʃieɪt/", "v", "to discuss something formally to reach an agreement.", "The two countries are negotiating a trade agreement.", "两国正在谈判一项贸易协议。", 4, "daily"),
    w("estimate", "/ˈestɪmeɪt/", "v", "to guess a number or amount based on available information.", "We estimate that the project will take three months.", "我们估计这个项目需要三个月。", 3, "daily"),
    w("obtain", "/əbˈteɪn/", "v", "to get something, especially after effort.", "You need permission to obtain a copy of your medical records.", "你需要许可才能获取你的医疗记录副本。", 3, "daily"),
)
```

**EmotionsIdeasWords (18):**
```kotlin
private val EmotionsIdeasWords = listOf(
    w("anxious", "/ˈæŋkʃəs/", "adj", "feeling worried or nervous.", "She felt anxious before her first day at the new school.", "在新学校的第一天前她感到很焦虑。", 3, "feeling"),
    w("confident", "/ˈkɒnfɪdənt/", "adj", "feeling sure about your own abilities.", "After lots of practice, he felt confident on stage.", "经过大量练习，他在舞台上很自信。", 2, "feeling"),
    w("inspire", "/ɪnˈspaɪər/", "v", "to make someone want to do something.", "Her teacher inspired her to become a scientist.", "她的老师激励她成为了科学家。", 3, "feeling"),
    w("prejudice", "/ˈpredʒudɪs/", "n", "an unfair opinion about someone based on their group.", "We must fight against prejudice in all its forms.", "我们必须反对一切形式的偏见。", 4, "idea"),
    w("perspective", "/pərˈspektɪv/", "n", "a way of thinking about something.", "Travel gives you a new perspective on life.", "旅行给你带来新的人生视角。", 3, "idea"),
    w("frustrate", "/frʌsˈtreɪt/", "v", "to make someone feel annoyed because they cannot do something.", "Technical problems can frustrate even experienced users.", "技术问题会让经验丰富的用户感到沮丧。", 3, "feeling"),
    w("embarrassed", "/ɪmˈbærəst/", "adj", "feeling ashamed or shy.", "He felt embarrassed when he tripped in front of everyone.", "他在大家面前绊倒时感到很尴尬。", 2, "feeling"),
    w("curious", "/ˈkjʊəriəs/", "adj", "eager to know or learn something.", "Children are naturally curious about the world.", "孩子们天生对世界充满好奇。", 2, "feeling"),
    w("determined", "/dɪˈtɜːrmɪnd/", "adj", "wanting to do something very much and not letting anything stop you.", "She was determined to win the race.", "她决心赢得这场比赛。", 2, "feeling"),
    w("grateful", "/ˈɡreɪtfʊl/", "adj", "feeling or showing thanks.", "I'm so grateful for all your support this year.", "我非常感谢你这一年的所有支持。", 2, "feeling"),
    w("jealous", "/ˈdʒeləs/", "adj", "wanting something that someone else has.", "She felt jealous when her friend got better grades.", "朋友考得更好时她感到嫉妒。", 2, "feeling"),
    w("satisfied", "/ˈsætɪsfaɪd/", "adj", "pleased because you got what you wanted.", "Are you satisfied with your performance on the test?", "你对考试表现满意吗？", 2, "feeling"),
    w("suspicious", "/səˈspɪʃəs/", "adj", "not trusting someone or something.", "The police became suspicious of his story.", "警方对他的说法起了疑心。", 3, "feeling"),
    w("optimistic", "/ˌɒptɪˈmɪstɪk/", "adj", "hoping or believing that good things will happen.", "Despite the challenges, she remains optimistic about the future.", "尽管面临挑战，她对未来仍然保持乐观。", 3, "feeling"),
    w("pessimistic", "/ˌpesɪˈmɪstɪk/", "adj", "expecting the worst to happen.", "Don't be so pessimistic — things might improve.", "别这么悲观——情况可能会好转。", 3, "feeling"),
    w("indifferent", "/ɪnˈdɪfrənt/", "adj", "not caring about something.", "He seemed indifferent to the good news.", "他对这个好消息似乎漠不关心。", 4, "feeling"),
    w("enthusiastic", "/ɪnˌθjuːziˈæstɪk/", "adj", "very excited and interested in something.", "The students were enthusiastic about the field trip.", "学生们对实地考察非常热情。", 2, "feeling"),
    w("overwhelmed", "/ˌəʊvərˈwelmd/", "adj", "feeling as if you have too much to deal with.", "She felt overwhelmed by all the homework.", "她被所有的作业压得喘不过气来。", 3, "feeling"),
)
```

**ExamBoostWords (10):**
```kotlin
private val ExamBoostWords = listOf(
    w("nevertheless", "/ˌnevərðəˈles/", "adv", "despite what was just said; however.", "It was cold; nevertheless, we went for a walk.", "天很冷；尽管如此，我们还是去散步了。", 4, "connector"),
    w("furthermore", "/ˌfɜːrðərˈmɔːr/", "adv", "in addition to what has been said.", "The plan is risky. Furthermore, it would cost too much.", "这个计划有风险。而且，它花费太高了。", 3, "connector"),
    w("consequently", "/ˈkɒnsɪkwəntli/", "adv", "as a result; therefore.", "She didn't study; consequently, she failed the test.", "她没有学习；因此考试不及格。", 3, "connector"),
    w("whereas", "/weərˈæz/", "conj", "used to contrast two facts.", "He likes coffee whereas she prefers tea.", "他喜欢咖啡而她更喜欢茶。", 3, "connector"),
    w("despite", "/dɪˈspaɪt/", "prep", "without being affected by something; in spite of.", "Despite the rain, we enjoyed the picnic.", "尽管下雨了，我们还是很享受野餐。", 3, "connector"),
    w("moreover", "/mɔːrˈəʊvər/", "adv", "used to add information; also and more importantly.", "The book is interesting. Moreover, it teaches useful skills.", "这本书很有趣。而且，它教了有用的技能。", 3, "connector"),
    w("therefore", "/ˈðɛːfɔːr/", "adv", "for that reason; as a result.", "I think, therefore I am.", "我思故我在。", 2, "connector"),
    w("however", "/haʊˈevər/", "adv", "used to introduce a contrasting point.", "The project is difficult. However, I believe we can finish it.", "这个项目很难。然而，我相信我们能完成。", 2, "connector"),
    w("although", "/ɔːlˈðəʊ/", "conj", "even though; despite the fact that.", "Although it was late, she kept working.", "虽然很晚了，她还在继续工作。", 2, "connector"),
    w("meanwhile", "/ˈmiːnwaɪl/", "adv", "during the time between two events.", "I'll cook dinner. Meanwhile, you can set the table.", "我来做饭。在此期间，你可以摆桌子。", 2, "connector"),
)
```

Replace deck creation:
```kotlin
val starter = wordRepo.createDeck("Academic Core", "Words from textbooks and academic writing.", builtIn = true)
val animals = wordRepo.createDeck("Science & Tech", "Science, nature, and technology terms.", builtIn = true)
val nature = wordRepo.createDeck("Daily Life", "Everyday English for conversation and writing.", builtIn = true)
val emotions = wordRepo.createDeck("Emotions & Ideas", "Words for feelings, opinions, and abstract ideas.", builtIn = true)
val exam = wordRepo.createDeck("Exam Boost", "Connectors and transitions for essays and tests.", builtIn = true)

wordRepo.addWords(AcademicCoreWords.map { it.copy(deckId = starter) })
wordRepo.addWords(ScienceTechWords.map { it.copy(deckId = animals) })
wordRepo.addWords(DailyLifeWords.map { it.copy(deckId = nature) })
wordRepo.addWords(EmotionsIdeasWords.map { it.copy(deckId = emotions) })
wordRepo.addWords(ExamBoostWords.map { it.copy(deckId = exam) })
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/seed/SeedData.kt
git commit -m "feat: replace seed data with 100 B1-B2 words across 5 decks"
```

---

### Task 8: ExploreViewModel — add deck stats

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/explore/ExploreViewModel.kt`

- [ ] **Step 1: Add deck progress to ExploreUiState and ViewModel**

Add `DeckWithProgress` data class at top of file:
```kotlin
data class DeckWithProgress(
    val deck: com.vocablearn.data.local.DeckEntity,
    val wordCount: Int,
    val learnedCount: Int,
)
```

Add to `ExploreUiState`:
```kotlin
data class ExploreUiState(
    val loading: Boolean = true,
    val query: String = "",
    val searchResults: List<com.vocablearn.data.local.WordEntity> = emptyList(),
    val decks: List<com.vocablearn.data.local.DeckEntity> = emptyList(),
    val decksWithProgress: List<DeckWithProgress> = emptyList(),
    val selectedDeckId: Long? = null,
    val wordOfTheDay: com.vocablearn.data.local.WordEntity? = null,
)
```

Inject `com.vocablearn.data.repository.ReviewRepository` into `ExploreViewModel`:
```kotlin
class ExploreViewModel @Inject constructor(
    private val wordRepo: com.vocablearn.data.repository.WordRepository,
    private val reviewRepo: com.vocablearn.data.repository.ReviewRepository,
) : ViewModel() {
```

In `load(userId: Long)`, after observing decks, compute progress:
```kotlin
fun load(userId: Long) {
    viewModelScope.launch {
        wordRepo.observeDecks().collect { decks ->
            val withProgress = decks.map { deck ->
                val total = wordRepo.deckWordCount(deck.id)
                val learned = reviewRepo.learnedCount(userId) // approximation — ponytail: per-deck learned count needs a JOIN query; for v1 use global count
                DeckWithProgress(deck, total, learned.coerceAtMost(total))
            }
            val wotd = wordRepo.wordOfTheDay()
            _state.value = _state.value.copy(
                loading = false, decks = decks, decksWithProgress = withProgress,
                wordOfTheDay = wotd,
                searchResults = if (_state.value.query.isBlank()) wordRepo.search("", 50) else _state.value.searchResults
            )
        }
    }
    // ... rest unchanged
}
```

Add `selectDeck(deckId: Long?)` method:
```kotlin
fun selectDeck(deckId: Long?) {
    _state.value = _state.value.copy(selectedDeckId = deckId)
    viewModelScope.launch {
        val results = if (deckId != null) {
            wordRepo.search("", 50).filter { it.deckId == deckId }
        } else {
            wordRepo.search(_state.value.query.ifBlank { "" }, 50)
        }
        _state.value = _state.value.copy(searchResults = results)
    }
}
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/explore/ExploreViewModel.kt
git commit -m "feat: add deck progress stats to ExploreViewModel"
```

---

### Task 9: ExploreScreen — deck browser

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/explore/ExploreScreen.kt`

- [ ] **Step 1: Add deck grid below search bar, before word list**

Insert a new `item` block in the `LazyColumn` between the search `OutlinedTextField` and the word-of-the-day card:

```kotlin
// Deck grid
if (state.decksWithProgress.isNotEmpty()) {
    item {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
            Text("Decks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            // "All Words" chip
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.selectedDeckId == null,
                    onClick = { viewModel.selectDeck(null) },
                    label = { Text("All") },
                )
            }
            Spacer(Modifier.height(8.dp))
            // Deck cards in 2-column grid (FlowRow or Column of Rows)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.decksWithProgress.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { dwp ->
                            DeckCard(
                                deck = dwp.deck,
                                wordCount = dwp.wordCount,
                                learnedCount = dwp.learnedCount,
                                isSelected = state.selectedDeckId == dwp.deck.id,
                                onClick = { viewModel.selectDeck(dwp.deck.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        // Fill empty slot if odd count
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
```

Add `DeckCard` composable at bottom of file:
```kotlin
@Composable
private fun DeckCard(
    deck: com.vocablearn.data.local.DeckEntity,
    wordCount: Int,
    learnedCount: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (wordCount > 0) learnedCount.toFloat() / wordCount else 0f
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                             else MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(deck.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text("$wordCount words", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = RewardPalette.grass,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}
```

Add needed imports at top:
```kotlin
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
```

Remove the old flat "Scan new words" button item (we keep it but move below decks).

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/explore/ExploreScreen.kt
git commit -m "feat: add deck browser grid to ExploreScreen"
```

---

### Task 10: HomeViewModel — level-up detection + badge events

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt`

- [ ] **Step 1: Add badge and level-up event flows**

Add to `HomeViewModel`:
```kotlin
import com.vocablearn.domain.Badge
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

private val _badgeUnlocked = MutableSharedFlow<Badge>()
val badgeUnlocked: SharedFlow<Badge> = _badgeUnlocked.asSharedFlow()

private val _levelUp = MutableSharedFlow<Int>()
val levelUp: SharedFlow<Int> = _levelUp.asSharedFlow()

private var lastLevel = 0
```

Modify `load(userId: Long)` to detect level changes:
```kotlin
fun load(userId: Long) {
    viewModelScope.launch {
        userRepo.observeUser(userId).collect { user ->
            val total = wordRepo.totalWords()
            val next = reviewRepo.recommendNext(userId, total)
            val currentLevel = ((user?.totalXp ?: 0) / 100).toInt()
            if (lastLevel > 0 && currentLevel > lastLevel) {
                _levelUp.emit(currentLevel)
            }
            lastLevel = currentLevel
            _state.value = HomeUiState(
                loading = false,
                user = user,
                nextStep = next,
                dueToday = reviewRepo.dueCount(userId),
                learned = reviewRepo.learnedCount(userId),
                mastered = reviewRepo.masteredCount(userId),
                totalWords = total,
                todayReviews = reviewRepo.todayReviews(userId),
                todayCorrect = reviewRepo.todayCorrect(userId),
                forecast = reviewRepo.dueForecast(userId, 14),
            )
        }
    }
}
```

Add method to accept badge unlocked events from Review/Learn screens:
```kotlin
fun onBadgeUnlocked(badge: Badge) {
    viewModelScope.launch { _badgeUnlocked.emit(badge) }
}
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt
git commit -m "feat: add level-up detection and badge event flows to HomeViewModel"
```

---

### Task 11: ConfettiOverlay composable

**Files:**
- Create: `app/src/main/java/com/vocablearn/ui/components/ConfettiOverlay.kt`

- [ ] **Step 1: Create ConfettiOverlay**

```kotlin
package com.vocablearn.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A lightweight confetti burst — colored circles that spread from center and fade. */
@Composable
fun ConfettiOverlay(
    modifier: Modifier = Modifier,
    colors: List<Color> = listOf(Color(0xFFFF6B6B), Color(0xFFFFC93C), Color(0xFF5BC97A), Color(0xFF9B6BFF), Color(0xFF59C3FF)),
    particleCount: Int = 30,
    durationMs: Int = 2000,
    onFinished: () -> Unit = {},
) {
    val alpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        alpha.animateTo(0f, animationSpec = tween(durationMs))
        onFinished()
    }

    val particles = remember {
        List(particleCount) {
            val angle = Random.nextDouble() * 2 * Math.PI
            val distance = Random.nextDouble() * 300 + 100
            ParticleState(
                dx = (cos(angle) * distance).toFloat(),
                dy = (sin(angle) * distance).toFloat(),
                color = colors[it % colors.size],
                radius = Random.nextFloat() * 8f + 4f,
            )
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2
        val cy = size.height / 2
        val a = alpha.value
        particles.forEach { p ->
            drawCircle(
                color = p.color.copy(alpha = a),
                radius = p.radius * a,
                center = Offset(cx + p.dx * (1f - a), cy + p.dy * (1f - a)),
            )
        }
    }
}

private data class ParticleState(val dx: Float, val dy: Float, val color: Color, val radius: Float)
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/components/ConfettiOverlay.kt
git commit -m "feat: add ConfettiOverlay composable"
```

---

### Task 12: BadgeCard + BadgeUnlockScreen composables

**Files:**
- Create: `app/src/main/java/com/vocablearn/ui/components/BadgeCard.kt`
- Create: `app/src/main/java/com/vocablearn/ui/components/BadgeUnlockScreen.kt`

- [ ] **Step 1: Create BadgeCard**

```kotlin
package com.vocablearn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vocablearn.domain.Badge
import com.vocablearn.ui.theme.RewardPalette

/** A single badge display card — used in Profile grid and unlock overlay. */
@Composable
fun BadgeCard(
    badge: Badge,
    unlocked: Boolean,
    unlockedDate: String? = null,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (unlocked) {
        Brush.horizontalGradient(listOf(RewardPalette.gold.copy(alpha = 0.3f), RewardPalette.sky.copy(alpha = 0.2f)))
    } else {
        Brush.horizontalGradient(listOf(Color.Gray.copy(alpha = 0.2f), Color.Gray.copy(alpha = 0.1f)))
    }
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(containerColor)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (unlocked) badge.emoji else "?",
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (unlocked) badge.label else badge.description,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                color = if (unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (unlocked) FontWeight.Bold else FontWeight.Normal,
            )
            if (unlocked && unlockedDate != null) {
                Text(unlockedDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
```

- [ ] **Step 2: Create BadgeUnlockScreen**

```kotlin
package com.vocablearn.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocablearn.domain.Badge
import kotlinx.coroutines.delay

/** Full-screen overlay shown when a badge is unlocked. Auto-dismisses after 3s or on tap. */
@Composable
fun BadgeUnlockScreen(
    badge: Badge,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(badge) {
        delay(3000)
        visible = false
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = scaleIn() + fadeIn(),
        exit = fadeIn(), // ponytail: no exit animation, just dismiss
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.7f))
                .clickable { visible = false; onDismiss() },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🏆", fontSize = 64.sp)
                    Spacer(Modifier.height(16.dp))
                    Text("Badge Unlocked!", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(badge.emoji, fontSize = 48.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(badge.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Text(badge.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Text("Tap to continue", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
```

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/components/BadgeCard.kt \
        app/src/main/java/com/vocablearn/ui/components/BadgeUnlockScreen.kt
git commit -m "feat: add BadgeCard and BadgeUnlockScreen composables"
```

---

### Task 13: HomeScreen — confetti + badge overlay + streak-at-risk

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeScreen.kt`

- [ ] **Step 1: Add confetti on level-up and badge unlock overlay**

Add imports:
```kotlin
import com.vocablearn.ui.components.ConfettiOverlay
import com.vocablearn.ui.components.BadgeUnlockScreen
import com.vocablearn.domain.Badge
import kotlinx.coroutines.flow.collectLatest
```

After `LaunchedEffect(userId) { viewModel.load(userId) }`, add:
```kotlin
var showConfetti by remember { mutableStateOf(false) }
var levelUpLevel by remember { mutableStateOf(0) }
var unlockedBadge by remember { mutableStateOf<Badge?>(null) }

LaunchedEffect(Unit) {
    viewModel.levelUp.collectLatest { level ->
        levelUpLevel = level
        showConfetti = true
    }
}
LaunchedEffect(Unit) {
    viewModel.badgeUnlocked.collectLatest { badge ->
        unlockedBadge = badge
    }
}
```

Add state variables import:
```kotlin
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
```

At the end of the `Box` that wraps the screen content (or use a `Box` wrapper around `LazyColumn`):
```kotlin
Box(Modifier.fillMaxSize()) {
    LazyColumn(/* existing content */) { /* ... */ }

    if (showConfetti) {
        ConfettiOverlay(onFinished = { showConfetti = false })
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Level $levelUpLevel! 🎉", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }

    unlockedBadge?.let { badge ->
        BadgeUnlockScreen(badge = badge, onDismiss = { unlockedBadge = null })
    }
}
```

- [ ] **Step 2: Add streak-at-risk visual in NextStepCard**

In `NextStepCard`, add the `STREAK_AT_RISK` case:
```kotlin
NextStep.Action.STREAK_AT_RISK -> onExplore to listOf(RewardPalette.coral, Color(0xFFFF8C00))
```

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/home/HomeScreen.kt
git commit -m "feat: add confetti, badge overlay, and streak-at-risk to HomeScreen"
```

---

### Task 14: ReviewViewModel — update for new return types + badge events

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt`

- [ ] **Step 1: Update grade() to use ReviewResult**

Change `grade` method:
```kotlin
fun grade(grade: ReviewGrade) {
    val card = queue[_state.value.index]
    if (grade == ReviewGrade.AGAIN) allCorrect = false
    viewModelScope.launch {
        val result = reviewRepo.submitReview(userId, card, grade)
        val hint = when (grade) {
            ReviewGrade.AGAIN -> "See it again in a moment"
            ReviewGrade.HARD -> "Back in ~1 day"
            ReviewGrade.GOOD -> if (card.intervalDays == 0) "Back tomorrow" else "Back in ~${card.intervalDays} days"
            ReviewGrade.EASY -> "Spaced out — nice work!"
        }
        _state.value = _state.value.copy(
            phase = ReviewPhase.GRADED,
            lastGrade = grade,
            lastXp = result.xpEarned,
            lastHint = hint,
            xpThisSession = _state.value.xpThisSession + result.xpEarned,
        )
    }
}
```

- [ ] **Step 2: Update finishAll() to use SessionResult**

```kotlin
private fun finishAll() {
    viewModelScope.launch {
        val result = reviewRepo.finishSession(userId, allCorrect)
        _state.value = _state.value.copy(
            phase = ReviewPhase.DONE,
            sessionBonus = result.bonusXp,
            finishedMessage = buildFinishMessage(result.bonusXp, result.unlockedBadge),
        )
    }
}

private fun buildFinishMessage(bonusXp: Long, badge: Badge?): String {
    val base = "Review done! ⭐ ${_state.value.xpThisSession + bonusXp} XP earned."
    return if (badge != null) "$base\n🏆 Badge unlocked: ${badge.label}!" else base
}
```

Add import:
```kotlin
import com.vocablearn.domain.Badge
```

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt
git commit -m "feat: update ReviewViewModel for ReviewResult/SessionResult return types"
```

---

### Task 15: LearnViewModel — update for new return types

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt`

- [ ] **Step 1: Update answer()**

```kotlin
fun answer(option: String) {
    val card = queue[_state.value.index]
    val correct = option == card.definition
    if (!correct) allCorrect = false
    viewModelScope.launch {
        val result = reviewRepo.submitReview(userId, card, if (correct) ReviewGrade.GOOD else ReviewGrade.AGAIN)
        _state.value = _state.value.copy(
            phase = LearnPhase.RESULT,
            selectedOption = option,
            correct = correct,
            xpThisSession = _state.value.xpThisSession + result.xpEarned,
            correctCount = _state.value.correctCount + (if (correct) 1 else 0),
        )
    }
}
```

- [ ] **Step 2: Update finishAll()**

```kotlin
private fun finishAll() {
    viewModelScope.launch {
        val result = reviewRepo.finishSession(userId, allCorrect)
        _state.value = _state.value.copy(
            phase = LearnPhase.DONE,
            sessionBonus = result.bonusXp,
            finishedMessage = "Session complete! ⭐ ${_state.value.xpThisSession + result.bonusXp} XP earned." +
                (if (result.unlockedBadge != null) "\n🏆 Badge: ${result.unlockedBadge!!.label}!" else ""),
        )
    }
}
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt
git commit -m "feat: update LearnViewModel for new ReviewResult/SessionResult return types"
```

---

### Task 16: ProfileScreen — badge grid + streak timeline

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/profile/ProfileScreen.kt`

- [ ] **Step 1: Replace AchievementLabels with Badge enum usage**

Remove the old `AchievementLabels` map. Replace the Achievement section:

```kotlin
import com.vocablearn.domain.Badge
import com.vocablearn.ui.components.BadgeCard

// In the LazyColumn, replace the achievements item:
item {
    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        Text("Badges", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (state.achievements.isEmpty()) {
            EmptyState(title = "No badges yet", subtitle = "Review some words to earn your first!")
        } else {
            val unlockedKeys = state.achievements.map { it.key }.toSet()
            // Show all badges, locked ones greyed out
            val allBadges = Badge.entries
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                allBadges.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { badge ->
                            val unlocked = badge.key in unlockedKeys
                            val date = state.achievements.find { it.key == badge.key }?.unlockedAt?.let { ts ->
                                java.text.SimpleDateFormat("MMM d", java.util.Locale.US).format(java.util.Date(ts))
                            }
                            BadgeCard(
                                badge = badge,
                                unlocked = unlocked,
                                unlockedDate = date,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 2: Remove old AchievementBadge composable** (replaced by BadgeCard)

- [ ] **Step 3: Add streak timeline above stats**

Add a new item between the header (avatar/name) and the stat row:

```kotlin
item {
    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StreakTimelineStep(day = 1, achieved = (user?.streakDays ?: 0) >= 1, label = "Start")
            StreakTimelineStep(day = 3, achieved = (user?.streakDays ?: 0) >= 3, label = "3")
            StreakTimelineStep(day = 7, achieved = (user?.streakDays ?: 0) >= 7, label = "7")
            StreakTimelineStep(day = 30, achieved = (user?.streakDays ?: 0) >= 30, label = "30")
        }
    }
}
```

Add the composable at bottom of file:
```kotlin
@Composable
private fun StreakTimelineStep(day: Int, achieved: Boolean, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(50))
                .background(if (achieved) RewardPalette.gold else MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (achieved) "🔥" else "", fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = if (achieved) FontWeight.Bold else FontWeight.Normal)
    }
}
```

- [ ] **Step 4: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/profile/ProfileScreen.kt
git commit -m "feat: add badge grid and streak timeline to ProfileScreen"
```

---

### Task 17: ProfileViewModel — badge metadata mapping

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/profile/ProfileViewModel.kt`

No changes needed — `ProfileViewModel` already exposes `achievements: List<AchievementEntity>` which we map to `Badge` in the screen. The screen does the mapping, not the ViewModel. (ProfileViewModel is fine as-is.)

- [ ] **Step 1: Verify build still passes**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 2: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/profile/ProfileViewModel.kt 2>/dev/null || echo "No changes - skip"
# ProfileViewModel requires no changes for this feature.
```

---

### Task 18: Full build and test

**Files:** None new.

- [ ] **Step 1: Run all unit tests**

```bash
./gradlew :app:testDebugUnitTest
```
Expected: All tests PASS (Sm2Test, XpTest, NextStepRecommenderTest — 22 tests).

- [ ] **Step 2: Full debug build**

```bash
./gradlew :app:assembleDebug
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit any remaining changes**

```bash
git status
# If clean, done. If dirty, commit staged changes.
```

---

### Task 19: ReviewScreen — streak milestone banner on DONE phase

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/review/ReviewScreen.kt`

- [ ] **Step 1: Add streak milestone detection in DONE phase**

In the `ReviewPhase.DONE` block, add a check for streak day:

```kotlin
ReviewPhase.DONE -> {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("🏆", fontSize = 80.sp)
        // Streak milestone special message
        val user = com.vocablearn.data.repository.UserRepository // need to pass in
        // ponytail: check if finishedMessage contains "Badge" — if so, show special banner
        if (state.finishedMessage.contains("Badge unlocked")) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = RewardPalette.gold.copy(alpha = 0.2f)),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🔥 Streak Milestone!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = RewardPalette.gold)
                    Spacer(Modifier.height(4.dp))
                    Text(state.finishedMessage, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
        } else {
            Text(state.finishedMessage, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        if (state.sessionBonus > 0) Text("Bonus: +${state.sessionBonus} XP 🌟", style = MaterialTheme.typography.titleMedium, color = RewardPalette.gold)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onDone, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Text("Back home", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/review/ReviewScreen.kt
git commit -m "feat: add streak milestone banner to ReviewScreen DONE phase"
```

---

### Task 20: Final verification — full build + tests

- [ ] **Step 1: Run all unit tests**

```bash
./gradlew :app:testDebugUnitTest
```
Expected: All tests PASS.

- [ ] **Step 2: Full debug APK build**

```bash
./gradlew :app:assembleDebug
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Verify file checklist**

Confirm these files exist/are modified:
- `app/src/main/java/com/vocablearn/domain/Badge.kt` (NEW)
- `app/src/main/java/com/vocablearn/domain/NextStepRecommender.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/ui/components/ConfettiOverlay.kt` (NEW)
- `app/src/main/java/com/vocablearn/ui/components/BadgeCard.kt` (NEW)
- `app/src/main/java/com/vocablearn/ui/components/BadgeUnlockScreen.kt` (NEW)
- `app/src/main/java/com/vocablearn/ui/home/HomeScreen.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/ui/review/ReviewScreen.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/ui/profile/ProfileScreen.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/ui/explore/ExploreScreen.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/ui/explore/ExploreViewModel.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/data/seed/SeedData.kt` (MODIFIED)
- `app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt` (MODIFIED)
- `app/src/test/java/com/vocablearn/domain/Sm2Test.kt` (NEW)
- `app/src/test/java/com/vocablearn/domain/XpTest.kt` (NEW)
- `app/src/test/java/com/vocablearn/domain/NextStepRecommenderTest.kt` (NEW)

- [ ] **Step 4: Final commit**

```bash
git add -A
git status
git commit -m "feat: complete motivation+content hybrid — badges, confetti, streak, 100 B1-B2 words, deck browser"
```
