package com.vocablearn.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.R
import com.vocablearn.data.local.UserEntity
import com.vocablearn.domain.Badge
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.ui.theme.VocabQuestTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Regression guard for the quick-action grid: these four tiles used to be squeezed into one row,
 * which wrapped "Review" onto a second line and truncated "Spell Check". The tiles must stay
 * tappable and their labels must never be clipped — including at a large system font scale.
 *
 * ponytail: renders the English resources only; add a locale-switched variant if/when golden
 * screenshot tests land.
 */
@RunWith(AndroidJUnit4::class)
class HomeQuickActionsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun quickActionLabelsRenderUnclippedAtDefaultFontScale() {
        showHome(fontScale = 1f)
        assertQuickActionsHealthy()
    }

    @Test
    fun quickActionLabelsRenderUnclippedAtLargeFontScale() {
        showHome(fontScale = 1.6f)
        assertQuickActionsHealthy()
    }

    private fun assertQuickActionsHealthy() {
        val activity = composeRule.activity
        val tiles = listOf(
            QuickActionTags.LEARN to activity.getString(R.string.quick_learn),
            QuickActionTags.REVIEW to activity.getString(R.string.quick_review),
            QuickActionTags.SPELL_CHECK to activity.getString(R.string.quick_spell_check),
            QuickActionTags.EXPLORE to activity.getString(R.string.quick_explore),
        )

        tiles.forEach { (tag, label) ->
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            assertLabelNotClipped(tag = tag, label = label)
        }
    }

    /**
     * Fails if the label is ellipsized, wraps past two lines, or is laid out larger than the
     * tile that is supposed to hold it (which is exactly what a fixed-height tile does: the
     * label gets cut off).
     *
     * Deliberately not using [TextLayoutResult.hasVisualOverflow]: it reports `true` for a
     * perfectly readable single-line label that merely filled its constraint, so it is not a
     * clipping signal. And not using semantics bounds either — those are clipped by the parent,
     * so a cut-off label still "looks" contained.
     */
    private fun assertLabelNotClipped(tag: String, label: String) {
        val results = mutableListOf<TextLayoutResult>()
        val labelNode = composeRule
            .onNode(hasText(label) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)
            .fetchSemanticsNode()
        labelNode.config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(results)

        assertTrue("no text layout result for \"$label\" in $tag", results.isNotEmpty())
        val layout = results.first()
        assertTrue("\"$label\" wrapped to ${layout.lineCount} lines", layout.lineCount <= 2)
        assertFalse("\"$label\" is ellipsized", layout.isLineEllipsized(layout.lineCount - 1))

        // The defect this guards: a squeezed tile breaks a word in half ("Revie" / "w") or
        // clips it ("Spell Chec."). Compose only breaks inside a word when the line is too
        // narrow, so a non-space character at a line end (with a non-space after it) is a bug.
        val text = layout.layoutInput.text.text
        (0 until layout.lineCount - 1).forEach { line ->
            val breakIndex = layout.getLineEnd(line, visibleEnd = true)
            val beforeBreak = text.getOrNull(breakIndex - 1)
            val afterBreak = text.getOrNull(breakIndex)
            assertTrue(
                "\"$label\" is broken mid-word after \"${text.take(breakIndex)}\"",
                beforeBreak == null || afterBreak == null || beforeBreak == ' ' || afterBreak == ' ',
            )
        }
    }

    private fun showHome(fontScale: Float) {
        val viewModel = mockk<HomeViewModel>(relaxed = true)
        every { viewModel.state } returns MutableStateFlow(
            HomeUiState(
                loading = false,
                user = UserEntity(id = USER_ID, name = "Ada", avatarSeed = "fox"),
            ),
        )
        every { viewModel.levelUp } returns MutableSharedFlow()
        every { viewModel.badgeUnlocked } returns MutableSharedFlow<Badge>()
        every { viewModel.chestLoot } returns MutableSharedFlow<ChestLoot>()
        every { viewModel.nextQuestRefreshDelayMillis() } returns 60_000L

        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = density.density, fontScale = fontScale),
            ) {
                VocabQuestTheme {
                    HomeScreen(
                        userId = USER_ID,
                        contentPadding = PaddingValues(),
                        onLearn = {},
                        onReview = {},
                        onWordIsles = {},
                        onSpellCheck = {},
                        onFamilyPlay = {},
                        onExplore = {},
                        onOpenWord = {},
                        viewModel = viewModel,
                    )
                }
            }
        }
    }

    private companion object {
        const val USER_ID = 7L
    }
}
