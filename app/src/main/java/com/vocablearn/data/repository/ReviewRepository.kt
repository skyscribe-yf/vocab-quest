package com.vocablearn.data.repository

import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.AchievementEntity
import com.vocablearn.data.local.DayCount
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.ReviewLogEntity
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.SettingsManager
import com.vocablearn.domain.Badge
import com.vocablearn.domain.NextStep
import com.vocablearn.domain.NextStepRecommender
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.Sm2
import com.vocablearn.domain.Xp
import com.vocablearn.domain.quest.DailyQuest
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

data class ReviewResult(val xpEarned: Long, val unlockedBadge: Badge?)
data class SessionResult(
    val bonusXp: Long,
    val unlockedBadge: Badge?,
    val dailyGoalMet: Boolean = false,
    val completedQuests: List<DailyQuest> = emptyList(),
    val questComboMet: Boolean = false,
)

@Singleton
class ReviewRepository @Inject constructor(
    private val progressDao: ProgressDao,
    private val reviewLogDao: ReviewLogDao,
    private val achievementDao: AchievementDao,
    private val userRepo: UserRepository,
    private val settings: SettingsManager,
    private val questRepo: QuestRepository,
) {
    private val dayMs = 86_400_000L

    fun observeProgress(userId: Long): Flow<List<UserWordProgressEntity>> = progressDao.observeAllForUser(userId)
    fun observeAchievements(userId: Long): Flow<List<AchievementEntity>> = achievementDao.observeFor(userId)

    suspend fun dueQueue(userId: Long, limit: Int = 20): List<WordWithProgress> =
        progressDao.dueQueue(userId, System.currentTimeMillis(), limit)

    suspend fun reviewQueue(userId: Long, limit: Int = 30): List<WordWithProgress> =
        progressDao.reviewQueue(userId, System.currentTimeMillis(), limit)

    suspend fun newQueue(userId: Long, limit: Int = 10): List<WordWithProgress> =
        progressDao.newQueue(userId, limit)

    suspend fun dueCount(userId: Long): Int = progressDao.dueCount(userId, System.currentTimeMillis())
    suspend fun nextDueAt(userId: Long): Long? = progressDao.nextDueAt(userId, System.currentTimeMillis())
    suspend fun dueForecast(userId: Long, days: Int = 14): List<DayCount> =
        progressDao.dueForecast(userId, System.currentTimeMillis(), days)

    suspend fun masteredCount(userId: Long): Int = progressDao.countByState(userId, UserWordProgressEntity.STATE_REVIEW)
    suspend fun learnedCount(userId: Long): Int = progressDao.learnedCount(userId)
    suspend fun newRemaining(totalWords: Int, userId: Long): Int =
        (totalWords - learnedCount(userId)).coerceAtLeast(0)

    /** Submit one review grade; persists SM-2 state, logs the review, awards XP, and unlocks achievements. */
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

    /** End-of-session bonus + streak touch. Returns total bonus XP and any newly unlocked badge. */
    suspend fun finishSession(userId: Long, allCorrect: Boolean): SessionResult {
        var bonus = 0L
        var badge: Badge? = null
        var goalMet = false
        if (allCorrect) {
            bonus += Xp.PERFECT_SESSION
            if (unlockAchievement(userId, Badge.PERFECT_DAY.key)) badge = Badge.PERFECT_DAY
        }
        val streak = userRepo.touchStreak(userId)
        if (streak > 1) {
            bonus += Xp.STREAK_DAY_BONUS
        }
        // Check streak badges (highest tier first)
        if (streak >= 30 && unlockAchievement(userId, Badge.UNSTOPPABLE.key) && badge == null) badge = Badge.UNSTOPPABLE
        if (streak >= 7 && unlockAchievement(userId, Badge.ON_FIRE.key) && badge == null) badge = Badge.ON_FIRE
        if (streak >= 3 && unlockAchievement(userId, Badge.HOT_STREAK.key) && badge == null) badge = Badge.HOT_STREAK

        val target = settings.dailyGoalNow(userId)
        if (todayReviews(userId) >= target && settings.tryClaimGoalBonus(userId)) {
            bonus += Xp.DAILY_GOAL_BONUS
            goalMet = true
        }

        // ponytail: claims (DataStore) and XP (Room) are not one transaction; move claim
        // records into Room when real migrations replace destructive fallback.
        val questClaim = questRepo.claimCompleted(userId)
        bonus += questClaim.xp

        if (bonus > 0) userRepo.addXp(userId, bonus)
        return SessionResult(
            bonusXp = bonus,
            unlockedBadge = badge,
            dailyGoalMet = goalMet,
            completedQuests = questClaim.completed,
            questComboMet = questClaim.comboMet,
        )
    }

    suspend fun unlockAchievement(userId: Long, key: String): Boolean {
        if (achievementDao.has(userId, key)) return false
        achievementDao.unlock(AchievementEntity(userId = userId, key = key))
        userRepo.addXp(userId, Xp.ACHIEVEMENT_UNLOCK)
        return true
    }

    suspend fun achievementCount(userId: Long): Int = achievementDao.count(userId)
    suspend fun todayReviews(userId: Long): Int = reviewLogDao.countSince(userId, startOfTodayMs())
    suspend fun todayCorrect(userId: Long): Int = reviewLogDao.correctSince(userId, startOfTodayMs())
    suspend fun resetProgress(userId: Long) = progressDao.resetForUser(userId)

    /** The forgetting-curve-driven "what should I learn next" recommendation. */
    suspend fun recommendNext(userId: Long, totalWords: Int): NextStep {
        val due = dueCount(userId)
        val learned = learnedCount(userId)
        val newAvailable = (totalWords - learned).coerceAtLeast(0)
        val atRisk = isStreakAtRisk(userId)
        return NextStepRecommender.recommend(due, newAvailable, nextDueAt(userId), System.currentTimeMillis(), atRisk)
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

    private suspend fun isStreakAtRisk(userId: Long): Boolean {
        val user = userRepo.get(userId) ?: return false
        if (user.streakDays == 0) return false
        val today = UserRepository.todayEpochDay()
        return user.lastStreakDay < today
    }

    private fun startOfTodayMs(): Long {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0); cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
