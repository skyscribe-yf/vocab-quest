package com.vocablearn.ui.i18n

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.vocablearn.R
import com.vocablearn.domain.curriculum.CurriculumPack
import com.vocablearn.domain.curriculum.CurriculumUnit
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.domain.Badge
import com.vocablearn.domain.NextStep
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.practice.SpeechCoachingHint
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.QuestType
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.reward.FlairTitle
import com.vocablearn.domain.theme.AppThemeId
import com.vocablearn.domain.wordisles.WordIsland
import com.vocablearn.data.repository.CustomDeckInvalidReason
import com.vocablearn.data.repository.CustomWordInvalidReason
import com.vocablearn.data.tts.MimoVoice
import com.vocablearn.ui.navigation.TopDestination

@StringRes
fun TopDestination.labelRes(): Int = when (this) {
    TopDestination.HOME -> R.string.nav_home
    TopDestination.REVIEW -> R.string.nav_review
    TopDestination.EXPLORE -> R.string.nav_explore
    TopDestination.BACKUP -> R.string.nav_backup
    TopDestination.PROFILE -> R.string.nav_me
}

@Composable
fun TopDestination.labelText(): String = stringResource(labelRes())

@StringRes
fun Badge.labelRes(): Int = when (this) {
    Badge.FIRST_STEPS -> R.string.badge_first_steps_label
    Badge.HOT_STREAK -> R.string.badge_hot_streak_label
    Badge.ON_FIRE -> R.string.badge_on_fire_label
    Badge.UNSTOPPABLE -> R.string.badge_unstoppable_label
    Badge.COLLECTOR -> R.string.badge_collector_label
    Badge.PERFECT_DAY -> R.string.badge_perfect_day_label
    Badge.CENTURION -> R.string.badge_centurion_label
}

@StringRes
fun Badge.descriptionRes(): Int = when (this) {
    Badge.FIRST_STEPS -> R.string.badge_first_steps_desc
    Badge.HOT_STREAK -> R.string.badge_hot_streak_desc
    Badge.ON_FIRE -> R.string.badge_on_fire_desc
    Badge.UNSTOPPABLE -> R.string.badge_unstoppable_desc
    Badge.COLLECTOR -> R.string.badge_collector_desc
    Badge.PERFECT_DAY -> R.string.badge_perfect_day_desc
    Badge.CENTURION -> R.string.badge_centurion_desc
}

fun Context.badgeLabel(badge: Badge): String = getString(badge.labelRes())

@Composable
fun Badge.labelText(): String = stringResource(labelRes())

@Composable
fun Badge.descriptionText(): String = stringResource(descriptionRes())

@StringRes
fun FlairFrame.labelRes(): Int = when (this) {
    FlairFrame.BRONZE -> R.string.flair_frame_bronze
    FlairFrame.SILVER -> R.string.flair_frame_silver
    FlairFrame.GOLD -> R.string.flair_frame_gold
    FlairFrame.RAINBOW -> R.string.flair_frame_rainbow
}

@StringRes
fun FlairTitle.labelRes(): Int = when (this) {
    FlairTitle.WORD_SCOUT -> R.string.flair_title_word_scout
    FlairTitle.ISLE_HOPPER -> R.string.flair_title_isle_hopper
    FlairTitle.STREAK_STAR -> R.string.flair_title_streak_star
    FlairTitle.QUEST_CHAMP -> R.string.flair_title_quest_champ
}

fun Context.flairFrameLabel(frame: FlairFrame): String = getString(frame.labelRes())
fun Context.flairTitleLabel(title: FlairTitle): String = getString(title.labelRes())

@Composable
fun FlairFrame.labelText(): String = stringResource(labelRes())

@Composable
fun FlairTitle.labelText(): String = stringResource(labelRes())

@StringRes
fun AppThemeId.labelRes(): Int = when (this) {
    AppThemeId.SUNRISE -> R.string.theme_sunrise
    AppThemeId.LAGOON -> R.string.theme_lagoon
    AppThemeId.EMBER -> R.string.theme_ember
}

@Composable
fun AppThemeId.labelText(): String = stringResource(labelRes())

fun Context.themeLabel(theme: AppThemeId): String = getString(theme.labelRes())

fun Context.flairLabelForKey(key: String?): String? {
    if (key.isNullOrBlank()) return null
    FlairFrame.entries.find { it.key == key }?.let { return flairFrameLabel(it) }
    FlairTitle.entries.find { it.key == key }?.let { return flairTitleLabel(it) }
    return null
}

@StringRes
fun BoostType.labelRes(): Int = when (this) {
    BoostType.XP_BOOST -> R.string.boost_xp
    BoostType.HINT_TOKEN -> R.string.boost_hint
    BoostType.STREAK_SHIELD -> R.string.boost_streak_shield
}

@Composable
fun BoostType.labelText(): String = stringResource(labelRes())

fun Context.boostLabel(type: BoostType): String = getString(type.labelRes())

@StringRes
fun MimoVoice.labelRes(): Int = when (this) {
    MimoVoice.DEFAULT -> R.string.mimo_voice_default
    MimoVoice.BINGTANG -> R.string.mimo_voice_bingtang
    MimoVoice.JASMINE -> R.string.mimo_voice_jasmine
    MimoVoice.SODA -> R.string.mimo_voice_soda
    MimoVoice.BIRCH -> R.string.mimo_voice_birch
    MimoVoice.MIA -> R.string.mimo_voice_mia
    MimoVoice.CHLOE -> R.string.mimo_voice_chloe
    MimoVoice.MILO -> R.string.mimo_voice_milo
    MimoVoice.DEAN -> R.string.mimo_voice_dean
}

@Composable
fun MimoVoice.labelText(): String = stringResource(labelRes())

@StringRes
fun PracticeStyle.labelRes(): Int = when (this) {
    PracticeStyle.MIXED -> R.string.practice_style_mixed
    PracticeStyle.MULTIPLE_CHOICE -> R.string.practice_style_choices
    PracticeStyle.TYPED -> R.string.practice_style_typing
    PracticeStyle.CLOZE -> R.string.practice_style_fill_blank
    PracticeStyle.LISTENING -> R.string.practice_style_listening
    PracticeStyle.SPEAK -> R.string.practice_style_speak
}

@Composable
fun PracticeStyle.labelText(): String = stringResource(labelRes())

@StringRes
fun PracticeMode.instructionRes(): Int = when (this) {
    PracticeMode.MULTIPLE_CHOICE -> R.string.practice_instr_meaning
    PracticeMode.CHINESE_MEANING_CHOICE -> R.string.practice_instr_chinese_meaning
    PracticeMode.CHINESE_REVERSE_CHOICE -> R.string.practice_instr_chinese_word
    PracticeMode.LISTENING -> R.string.practice_instr_listen
    PracticeMode.LISTENING_CLOZE -> R.string.practice_instr_listen_cloze
    PracticeMode.LISTENING_MEANING -> R.string.practice_instr_listen_meaning
    PracticeMode.REVERSE_CHOICE -> R.string.practice_instr_which_word
    PracticeMode.TYPED_RECALL -> R.string.practice_instr_type
    PracticeMode.CLOZE -> R.string.practice_instr_cloze
    PracticeMode.SPEAK -> R.string.practice_instr_speak
}

@Composable
fun PracticeMode.instructionText(): String = stringResource(instructionRes())

@StringRes
fun SpeechCoachingHint.labelRes(): Int = when (this) {
    SpeechCoachingHint.CLOSE -> R.string.speech_coach_close
    SpeechCoachingHint.WRONG -> R.string.speech_coach_wrong
}

@Composable
fun SpeechCoachingHint.labelText(): String = stringResource(labelRes())

fun Context.speechCoachingLabel(hint: SpeechCoachingHint): String = getString(hint.labelRes())

@StringRes
fun ReviewGrade.labelRes(): Int = when (this) {
    ReviewGrade.AGAIN -> R.string.grade_again
    ReviewGrade.HARD -> R.string.grade_hard
    ReviewGrade.GOOD -> R.string.grade_good
    ReviewGrade.EASY -> R.string.grade_easy
}

@Composable
fun ReviewGrade.labelText(): String = stringResource(labelRes())

@StringRes
fun WordIsland.displayNameRes(): Int = when (this) {
    WordIsland.DEFINITION_DOCK -> R.string.island_definition_dock
    WordIsland.SYNONYM_SHORE -> R.string.island_synonym_shore
    WordIsland.LISTENING_LAGOON -> R.string.island_listening_lagoon
}

@Composable
fun WordIsland.displayNameText(): String = stringResource(displayNameRes())

fun Context.islandDisplayName(island: WordIsland): String = getString(island.displayNameRes())

@StringRes
fun landmarkLabelRes(label: String): Int? = when (label) {
    "Clue Lighthouse" -> R.string.landmark_clue_lighthouse
    "Dictionary Dock" -> R.string.landmark_dictionary_dock
    "Meaning Map" -> R.string.landmark_meaning_map
    "Word-Twin Bridge" -> R.string.landmark_word_twin_bridge
    "Buddy Palm" -> R.string.landmark_buddy_palm
    "Matchmaker Market" -> R.string.landmark_matchmaker_market
    "Echo Shell" -> R.string.landmark_echo_shell
    "Soundwave Waterfall" -> R.string.landmark_soundwave_waterfall
    "Listening Lookout" -> R.string.landmark_listening_lookout
    else -> null
}

@Composable
fun landmarkLabelText(label: String): String {
    val res = landmarkLabelRes(label)
    return if (res != null) stringResource(res) else label
}

fun Context.landmarkLabel(label: String): String {
    val res = landmarkLabelRes(label) ?: return label
    return getString(res)
}

@Composable
fun DailyQuest.titleText(): String = when (type) {
    QuestType.REVIEW_COUNT -> stringResource(R.string.quest_practice_n_words, target)
    QuestType.CORRECT_COUNT -> stringResource(R.string.quest_get_n_right, target)
    QuestType.NEW_WORDS -> stringResource(R.string.quest_learn_3_new)
    QuestType.DECK_FOCUS -> {
        val deckName = title.substringAfter("from ", missingDelimiterValue = "").ifBlank {
            stringResource(R.string.deck)
        }
        stringResource(R.string.quest_deck_focus, target, deckName)
    }
}

fun Context.questTitle(quest: DailyQuest): String = when (quest.type) {
    QuestType.REVIEW_COUNT -> getString(R.string.quest_practice_n_words, quest.target)
    QuestType.CORRECT_COUNT -> getString(R.string.quest_get_n_right, quest.target)
    QuestType.NEW_WORDS -> getString(R.string.quest_learn_3_new)
    QuestType.DECK_FOCUS -> {
        // ponytail: English "from " in persisted title is a stable parse key for the deck name
        // (deck names themselves stay user/content English). Prefer a dedicated field later.
        val deckName = quest.title.substringAfter("from ", missingDelimiterValue = "").ifBlank {
            getString(R.string.deck)
        }
        getString(R.string.quest_deck_focus, quest.target, deckName)
    }
}

@Composable
fun NextStep.titleText(): String = when (action) {
    NextStep.Action.REVIEW_DUE -> if (count == 1) {
        stringResource(R.string.next_review_title_one, count)
    } else {
        stringResource(R.string.next_review_title_other, count)
    }
    NextStep.Action.STREAK_AT_RISK -> stringResource(R.string.next_streak_title)
    NextStep.Action.LEARN_NEW -> if (count == 1) {
        stringResource(R.string.next_learn_title_one, count)
    } else {
        stringResource(R.string.next_learn_title_other, count)
    }
    NextStep.Action.ALL_CAUGHT_UP -> stringResource(R.string.next_caught_up_title)
    NextStep.Action.EXPLORE -> stringResource(R.string.next_explore_title)
}

@Composable
fun NextStep.detailText(nextDueHint: String? = null): String = when (action) {
    NextStep.Action.REVIEW_DUE -> stringResource(R.string.next_review_detail)
    NextStep.Action.STREAK_AT_RISK -> stringResource(R.string.next_streak_detail)
    NextStep.Action.LEARN_NEW -> stringResource(R.string.next_learn_detail)
    NextStep.Action.ALL_CAUGHT_UP -> stringResource(
        R.string.next_caught_up_detail,
        nextDueHint ?: stringResource(R.string.next_time_now),
    )
    NextStep.Action.EXPLORE -> stringResource(R.string.next_explore_detail)
}

fun Context.nextDueHint(msUntilDue: Long): String {
    if (msUntilDue <= 0) return getString(R.string.next_time_now)
    val hours = msUntilDue / 3_600_000L
    return when {
        hours < 1 -> getString(R.string.next_time_min, (msUntilDue / 60_000L).toInt())
        hours < 24 -> getString(R.string.next_time_hours, hours.toInt())
        else -> getString(R.string.next_time_days, (hours / 24).toInt())
    }
}

@StringRes
fun CustomWordInvalidReason.labelRes(): Int = when (this) {
    CustomWordInvalidReason.WORD_REQUIRED -> R.string.err_word_required
    CustomWordInvalidReason.DEFINITION_REQUIRED -> R.string.err_definition_required
    CustomWordInvalidReason.DIFFICULTY_RANGE -> R.string.err_difficulty_range
    CustomWordInvalidReason.WORD_INVALID -> R.string.err_word_invalid
    CustomWordInvalidReason.COULD_NOT_CREATE_DECK -> R.string.err_could_not_create_deck
    CustomWordInvalidReason.COULD_NOT_SAVE_WORD -> R.string.err_could_not_save_word
}

fun Context.customWordInvalidMessage(reason: CustomWordInvalidReason): String =
    getString(reason.labelRes())

@StringRes
fun CustomDeckInvalidReason.labelRes(): Int = when (this) {
    CustomDeckInvalidReason.NAME_REQUIRED -> R.string.err_deck_name_required
    CustomDeckInvalidReason.NAME_EXISTS -> R.string.err_deck_name_exists
    CustomDeckInvalidReason.NOT_EMPTY -> R.string.err_deck_not_empty
}

fun Context.customDeckInvalidMessage(reason: CustomDeckInvalidReason): String =
    getString(reason.labelRes())

@StringRes
fun CurriculumPack.labelRes(): Int = when (this) {
    CurriculumPack.G7S1 -> R.string.curriculum_pack_g7s1
    CurriculumPack.G7S2 -> R.string.curriculum_pack_g7s2
    CurriculumPack.G8S1 -> R.string.curriculum_pack_g8s1
    CurriculumPack.MY_WORDS -> R.string.curriculum_pack_my_words
}

@StringRes
fun CurriculumUnit.titleRes(): Int = when (id) {
    "g7s1_starter1" -> R.string.curriculum_unit_g7s1_starter1
    "g7s1_starter2" -> R.string.curriculum_unit_g7s1_starter2
    "g7s1_starter3" -> R.string.curriculum_unit_g7s1_starter3
    "g7s1_u1" -> R.string.curriculum_unit_g7s1_u1
    "g7s1_u2" -> R.string.curriculum_unit_g7s1_u2
    "g7s1_u3" -> R.string.curriculum_unit_g7s1_u3
    "g7s1_u4" -> R.string.curriculum_unit_g7s1_u4
    "g7s1_u5" -> R.string.curriculum_unit_g7s1_u5
    "g7s1_u6" -> R.string.curriculum_unit_g7s1_u6
    "g7s1_u7" -> R.string.curriculum_unit_g7s1_u7
    "g7s2_u1" -> R.string.curriculum_unit_g7s2_u1
    "g7s2_u2" -> R.string.curriculum_unit_g7s2_u2
    "g7s2_u3" -> R.string.curriculum_unit_g7s2_u3
    "g7s2_u4" -> R.string.curriculum_unit_g7s2_u4
    "g7s2_u5" -> R.string.curriculum_unit_g7s2_u5
    "g7s2_u6" -> R.string.curriculum_unit_g7s2_u6
    "g7s2_u7" -> R.string.curriculum_unit_g7s2_u7
    "g7s2_u8" -> R.string.curriculum_unit_g7s2_u8
    "g8s1_u1" -> R.string.curriculum_unit_g8s1_u1
    "g8s1_u2" -> R.string.curriculum_unit_g8s1_u2
    "g8s1_u3" -> R.string.curriculum_unit_g8s1_u3
    "g8s1_u4" -> R.string.curriculum_unit_g8s1_u4
    "g8s1_u5" -> R.string.curriculum_unit_g8s1_u5
    "g8s1_u6" -> R.string.curriculum_unit_g8s1_u6
    "g8s1_u7" -> R.string.curriculum_unit_g8s1_u7
    "g8s1_u8" -> R.string.curriculum_unit_g8s1_u8
    UnitCatalog.MY_WORDS_ID -> R.string.curriculum_unit_my_words
    else -> R.string.curriculum_unit_g7s1_starter1
}

@Composable
fun CurriculumUnit.titleText(): String = stringResource(titleRes())

@Composable
fun CurriculumPack.labelText(): String = stringResource(labelRes())
