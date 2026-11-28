package com.vocablearn.data.p2p.sync

import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.LearnerEventEntity
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.RewardDao
import com.vocablearn.data.local.RewardStarBalanceEntity
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.Sm2
import com.vocablearn.domain.sync.SyncRecordKind
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rebuilds local projections from append-only learner events.
 * Review progress is replayed through [Sm2.schedule] in deterministic order.
 */
@Singleton
class EventProjector @Inject constructor(
    private val learnerEventDao: LearnerEventDao,
    private val progressDao: ProgressDao,
    private val userDao: UserDao,
    private val rewardDao: RewardDao,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun rebuildAffected(records: List<SyncRecord>) {
        val userIds = records.mapNotNull { record ->
            when (record.kind) {
                SyncRecordKind.REVIEW_EVENT,
                SyncRecordKind.XP_EVENT,
                SyncRecordKind.STAR_EVENT,
                SyncRecordKind.STREAK_EVENT,
                -> {
                    runCatching {
                        json.decodeFromString(LearnerEventEntity.serializer(), record.payloadJson).userId
                    }.getOrNull()
                }
                else -> null
            }
        }.toSet()
        userIds.forEach { rebuildUser(it) }
    }

    suspend fun rebuildUser(userId: Long) {
        rebuildProgress(userId)
        rebuildXp(userId)
        rebuildStars(userId)
        rebuildStreak(userId)
    }

    private suspend fun rebuildProgress(userId: Long) {
        val events = learnerEventDao.forUserKind(userId, SyncRecordKind.REVIEW_EVENT.name)
        val byWord = linkedMapOf<Long, MutableList<ReviewEventPayload>>()
        events.forEach { event ->
            val payload = runCatching {
                json.decodeFromString(ReviewEventPayload.serializer(), event.payloadJson)
            }.getOrNull() ?: return@forEach
            byWord.getOrPut(payload.wordId) { mutableListOf() }.add(payload)
        }
        byWord.forEach { (wordId, reviews) ->
            var current: UserWordProgressEntity? = null
            reviews.sortedBy { it.reviewedAt }.forEach { review ->
                val grade = ReviewGrade.entries.firstOrNull { it.quality == review.gradeQuality }
                    ?: return@forEach
                current = Sm2.schedule(current, userId, wordId, grade, review.reviewedAt)
            }
            current?.let { progressDao.upsert(it) }
        }
    }

    private suspend fun rebuildXp(userId: Long) {
        val events = learnerEventDao.forUserKind(userId, SyncRecordKind.XP_EVENT.name)
        var total = 0L
        events.forEach { event ->
            val payload = runCatching {
                json.decodeFromString(XpEventPayload.serializer(), event.payloadJson)
            }.getOrNull() ?: return@forEach
            total += payload.delta
        }
        val user = userDao.byId(userId) ?: return
        // XP only ever grows, so a smaller sum means this device's event log is incomplete
        // (e.g. a truncated sync); the local total is then the better truth.
        if (total > user.totalXp) {
            userDao.update(user.copy(totalXp = total))
        }
    }

    private suspend fun rebuildStars(userId: Long) {
        val events = learnerEventDao.forUserKind(userId, SyncRecordKind.STAR_EVENT.name)
        var total = 0
        var sawSpend = false
        events.forEach { event ->
            val payload = runCatching {
                json.decodeFromString(StarEventPayload.serializer(), event.payloadJson)
            }.getOrNull() ?: return@forEach
            if (payload.delta < 0) sawSpend = true
            total += payload.delta
        }
        val balance = total.coerceAtLeast(0)
        val current = rewardDao.balance(userId)?.balance ?: 0
        // Stars can go down (shop spending), so a smaller sum is only trustworthy when this
        // device's own log contains that spending; otherwise the log is incomplete and the
        // local balance wins.
        if (current != balance && (balance >= current || sawSpend)) {
            rewardDao.upsertBalance(RewardStarBalanceEntity(userId, balance))
        }
    }

    private suspend fun rebuildStreak(userId: Long) {
        val events = learnerEventDao.forUserKind(userId, SyncRecordKind.STREAK_EVENT.name)
        if (events.isEmpty()) return
        val latest = events.maxWith(compareBy<LearnerEventEntity> { it.createdAt }.thenBy { it.eventId })
        val payload = runCatching {
            json.decodeFromString(StreakEventPayload.serializer(), latest.payloadJson)
        }.getOrNull() ?: return
        val user = userDao.byId(userId) ?: return
        if (user.streakDays != payload.streakDays || user.lastStreakDay != payload.epochDay) {
            userDao.setStreak(userId, payload.streakDays, payload.epochDay)
        }
    }
}
