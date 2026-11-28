package com.vocablearn.testutil

import android.content.Context
import com.vocablearn.R
import io.mockk.every
import io.mockk.mockk
import java.util.Locale

/** JVM unit-test stand-in for [Context.getString] using the English `values/strings.xml` copy. */
fun fakeAppContext(): Context {
    val templates = mapOf(
        R.string.learn_empty to "No new words left in this unit. Review due words or pick another unit.",
        R.string.review_empty to "Nothing due right now — you're all caught up! 🎉",
        R.string.session_bonus_save_failed to
            "Session ended, but bonus saving failed. Please go back home.",
        R.string.boost_apply_failed to "Couldn't apply your boost. Try again?",
        R.string.learn_session_complete to "Session complete! ⭐ %1\$d XP earned.",
        R.string.review_done to "Review done! ⭐ %1\$d XP earned.",
        R.string.session_stars_earned to "⭐ %1\$d Stars earned",
        R.string.session_badge to "🏆 Badge: %1\$s!",
        R.string.session_badge_unlocked to "🏆 Badge unlocked: %1\$s!",
        R.string.session_daily_goal to "🎯 Daily goal complete! +%1\$d XP",
        R.string.session_quest_done to "⚔️ Quest done: %1\$s! +%2\$d XP",
        R.string.session_all_quests to "🏆 All quests complete! +%1\$d XP",
        R.string.quest_practice_n_words to "Practice %1\$d words",
        R.string.quest_get_n_right to "Get %1\$d answers right",
        R.string.quest_learn_3_new to "Learn 3 new words",
        R.string.quest_deck_focus to "Practice %1\$d from %2\$s",
        R.string.deck to "Deck",
        R.string.badge_first_steps_label to "First Steps",
        R.string.badge_hot_streak_label to "Hot Streak",
        R.string.badge_on_fire_label to "On Fire",
        R.string.badge_unstoppable_label to "Unstoppable",
        R.string.badge_collector_label to "Collector",
        R.string.badge_perfect_day_label to "Perfect Day",
        R.string.badge_centurion_label to "Centurion",
        R.string.review_hint_again to "See it again in a moment",
        R.string.review_hint_hard to "Back in ~1 day",
        R.string.review_hint_good_tomorrow to "Back tomorrow",
        R.string.review_hint_good_days to "Back in ~%1\$d days",
        R.string.review_hint_easy to "Spaced out — nice work!",
        R.string.speech_coach_close to "So close! Listen carefully and try saying it again.",
        R.string.speech_coach_wrong to "Not quite — say the word clearly and try again!",
        R.string.err_definition_required to "Definition is required",
        R.string.err_choose_deck to "Choose a deck",
        R.string.msg_word_updated to "Word updated",
        R.string.err_word_already_library to "That word is already in your library",
        R.string.err_shared_readonly to "This shared word is read-only",
        R.string.err_could_not_update to "Could not update word",
        R.string.msg_word_deleted to "Word deleted",
        R.string.err_could_not_delete to "Could not delete this word",
        R.string.err_word_required to "Word is required",
        R.string.err_difficulty_range to "Difficulty must be from 1 to 5",
        R.string.err_word_invalid to "Word is invalid",
        R.string.err_could_not_create_deck to "Could not create a deck",
        R.string.err_could_not_save_word to "Could not save this word",
        R.string.err_deck_name_required to "Deck name is required",
        R.string.err_deck_name_exists to "A deck with that name already exists",
        R.string.err_deck_not_empty to "Move or delete the words in this deck first",
        R.string.err_add_definition_every to "Add a definition for every word",
        R.string.default_scan_deck to "My Scans",
        R.string.save_summary to "Saved %1\$d word(s)",
        R.string.import_summary to "Imported %1\$d word(s)",
        R.string.save_summary_reused to "· %1\$d already available",
        R.string.save_summary_skipped to "· %1\$d skipped",
        R.string.imported_deck_name to "Imported %1\$s",
        R.string.import_into_deck to "into \"%1\$s\"",
        R.string.csv_rows_skipped to "(%1\$d CSV rows skipped)",
        R.string.err_no_words_in_file to "No words found in file",
        R.string.err_import_failed to "Import failed: %1\$s",
        R.string.err_cannot_open_file to "Cannot open file",
        R.string.msg_exported_to to "Exported to %1\$s",
        R.string.msg_export_failed to "Export failed: %1\$s",
        R.string.msg_restore_failed to "Restore failed: %1\$s",
        R.string.msg_boost_bought to "Boost pack added!",
        R.string.msg_not_enough_boost to "Not enough Stars for that boost yet.",
        R.string.msg_flair_unlocked to "%1\$s unlocked!",
        R.string.msg_not_enough_frame to "Not enough Stars for that frame yet.",
        R.string.msg_not_enough_title to "Not enough Stars for that title yet.",
        R.string.flair_frame_bronze to "Bronze Frame",
        R.string.flair_frame_silver to "Silver Frame",
        R.string.flair_frame_gold to "Gold Frame",
        R.string.flair_frame_rainbow to "Rainbow Frame",
        R.string.flair_title_word_scout to "Word Scout",
        R.string.flair_title_isle_hopper to "Isle Hopper",
        R.string.flair_title_streak_star to "Streak Star",
        R.string.flair_title_quest_champ to "Quest Champ",
        R.string.boost_xp to "XP Boost",
        R.string.boost_hint to "Hint Token",
        R.string.boost_streak_shield to "Streak Shield",
        R.string.err_family_load to "Couldn't load family progress.",
        R.string.theme_sunrise to "Sunrise",
        R.string.theme_lagoon to "Lagoon",
        R.string.theme_ember to "Ember",
        R.string.theme_look to "Look",
        R.string.theme_locked_earn to "Earn %1\$d Word Isles stars",
        R.string.wi_finishing to "Finishing your adventure…",
        R.string.wi_trying_finish_rewards to "Trying to finish your rewards…",
        R.string.wi_recover_tap_try to
            "We can recover this completed trail. Tap Try again to finish it.",
        R.string.msg_restored_summary to "Restored %1\$d users, %2\$d words, %3\$d progress rows.",
        R.string.csv_err_empty_file to "Empty file",
        R.string.csv_err_missing_column to "Missing required column: %1\$s",
    )

    fun resolve(id: Int, args: Array<out Any?>): String {
        val template = templates[id] ?: return "missing:$id"
        if (args.isEmpty()) return template
        return String.format(Locale.US, template, *args)
    }

    fun formatArgsFromInvocation(args: List<Any?>): Array<out Any?> {
        if (args.isEmpty()) return emptyArray()
        // MockK may pack Java varargs as a single Object[].
        val only = args.singleOrNull()
        if (only is Array<*>) return only
        return args.toTypedArray()
    }

    val context = mockk<Context>(relaxed = true)
    every { context.getString(any()) } answers { resolve(firstArg(), emptyArray()) }
    every { context.getString(any(), *anyVararg()) } answers {
        resolve(firstArg(), formatArgsFromInvocation(invocation.args.drop(1)))
    }
    return context
}
