package com.vocablearn.ui.practice

import android.content.Context
import androidx.annotation.StringRes
import com.vocablearn.R
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.domain.Xp
import com.vocablearn.ui.i18n.badgeLabel
import com.vocablearn.ui.i18n.questTitle

/**
 * The three ways Learn and Review word the end-of-session summary differently. Everything else in
 * the message (stars, daily goal, quests, combo) is identical, so only the headline and the badge
 * line are parameters and the copy lives in one place.
 */
data class CompletionCopy(
    @StringRes val headline: Int,
    @StringRes val badgeLine: Int,
)

/** Builds the multi-line end-of-session summary shown on the done card. */
fun Context.sessionCompletionMessage(
    result: SessionResult,
    copy: CompletionCopy,
    xpThisSession: Long,
    sessionStars: Int,
): String = buildString {
    append(getString(copy.headline, xpThisSession + result.bonusXp))
    append('\n')
    append(getString(R.string.session_stars_earned, sessionStars))
    result.unlockedBadge?.let { badge ->
        append('\n')
        append(getString(copy.badgeLine, badgeLabel(badge)))
    }
    if (result.dailyGoalMet) {
        append('\n')
        append(getString(R.string.session_daily_goal, Xp.DAILY_GOAL_BONUS))
    }
    result.completedQuests.forEach { quest ->
        append('\n')
        append(getString(R.string.session_quest_done, questTitle(quest), quest.xpReward))
    }
    if (result.questComboMet) {
        append('\n')
        append(getString(R.string.session_all_quests, Xp.QUEST_COMBO))
    }
}
