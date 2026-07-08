package com.vocablearn.domain

/** A learner's progress toward today's practice goal. Pure — no Android imports. */
data class DailyGoalProgress(val done: Int, val target: Int) {
    val remaining: Int = (target - done).coerceAtLeast(0)
    val met: Boolean = done >= target
    val fraction: Float = if (target <= 0) 1f else (done.toFloat() / target).coerceIn(0f, 1f)
}

object DailyGoal {
    fun progress(done: Int, target: Int): DailyGoalProgress = DailyGoalProgress(done, target)

    /** Whether the daily reminder should fire: only when enabled and the goal isn't met. */
    fun shouldNotify(enabled: Boolean, done: Int, target: Int): Boolean = enabled && done < target
}
