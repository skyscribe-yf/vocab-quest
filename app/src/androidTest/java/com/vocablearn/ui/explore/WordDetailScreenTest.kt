package com.vocablearn.ui.explore

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.data.local.WordEntity
import com.vocablearn.ui.theme.VocabQuestTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordDetailScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun ownedWordExposesEditAction() {
        val state = MutableStateFlow(
            WordDetailUiState(
                loading = false,
                word = WordEntity(
                    id = WORD_ID,
                    text = "comet",
                    definition = "An icy object",
                    ownerUserId = USER_ID,
                ),
                canEdit = true,
            ),
        )
        val viewModel = mockk<WordDetailViewModel>(relaxed = true)
        every { viewModel.state } returns state

        composeRule.setContent {
            VocabQuestTheme {
                WordDetailScreen(
                    userId = USER_ID,
                    wordId = WORD_ID,
                    contentPadding = PaddingValues(),
                    onBack = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Edit custom word").performClick()

        verify(exactly = 1) { viewModel.beginEdit() }
    }

    private companion object {
        const val USER_ID = 7L
        const val WORD_ID = 9L
    }
}
