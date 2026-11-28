package com.vocablearn.data.p2p.sync

import kotlinx.serialization.Serializable

@Serializable
data class ReviewEventPayload(
    val wordSyncId: String,
    val wordId: Long,
    val gradeQuality: Int,
    val reviewedAt: Long,
)

@Serializable
data class XpEventPayload(
    val delta: Long,
    val source: String,
)

@Serializable
data class StarEventPayload(
    val delta: Int,
    val source: String,
    val receiptKey: String? = null,
)

@Serializable
data class StreakEventPayload(
    val streakDays: Int,
    val epochDay: Int,
)
