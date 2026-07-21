package com.vocablearn.domain

/**
 * Picks a stable Word-of-the-Day index for a learner on a local calendar day.
 * Same (epochDay, userId, count) always returns the same index in `0 until count`.
 */
object WordOfTheDay {
    fun index(epochDay: Int, userId: Long, count: Int): Int {
        require(count > 0) { "count must be positive" }
        var mixed = epochDay.toLong() * 31L + userId
        mixed = mixed xor (mixed ushr 33)
        mixed *= -0xae502812aa7333L
        mixed = mixed xor (mixed ushr 33)
        mixed *= -0x3b314601e57a39adL
        mixed = mixed xor (mixed ushr 33)
        val positive = mixed and Long.MAX_VALUE
        return (positive % count.toLong()).toInt()
    }
}
