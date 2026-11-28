package com.vocablearn.ui.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vocablearn.R
import com.vocablearn.ui.theme.LocalAppThemePalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing

/** Anchors on Profile settings that the beginners' guide walks through. */
enum class SettingsGuideStep(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
) {
    WELCOME(R.string.guide_settings_welcome_title, R.string.guide_settings_welcome_body),
    REWARDS(R.string.guide_settings_rewards_title, R.string.guide_settings_rewards_body),
    DAILY_GOAL(R.string.guide_settings_goal_title, R.string.guide_settings_goal_body),
    PRACTICE_STYLE(R.string.guide_settings_practice_title, R.string.guide_settings_practice_body),
    THEME(R.string.guide_settings_theme_title, R.string.guide_settings_theme_body),
    LANGUAGE(R.string.guide_settings_language_title, R.string.guide_settings_language_body),
    REMINDER(R.string.guide_settings_reminder_title, R.string.guide_settings_reminder_body),
    REPLAY(R.string.guide_settings_replay_title, R.string.guide_settings_replay_body),
    ;

    companion object {
        val entriesInOrder: List<SettingsGuideStep> = entries.toList()
    }
}

/** Accent border while a settings card is the active guide target. */
@Composable
fun Modifier.settingsGuideHighlight(active: Boolean): Modifier {
    if (!active) return this
    val accent = LocalAppThemePalette.current.accent
    return border(BorderStroke(3.dp, accent), MaterialTheme.shapes.medium)
}

@Composable
fun SettingsBeginnersGuideOverlay(
    step: SettingsGuideStep,
    stepIndex: Int,
    stepCount: Int,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLast = stepIndex >= stepCount - 1
    val overlayCd = stringResource(R.string.cd_settings_guide_overlay)
    val skipCd = stringResource(R.string.cd_settings_guide_skip)
    val nextCd = stringResource(R.string.cd_settings_guide_next)
    val doneCd = stringResource(R.string.cd_settings_guide_done)
    val nextLabel = if (isLast) {
        stringResource(R.string.guide_settings_done)
    } else {
        stringResource(R.string.guide_settings_next)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
            .semantics { contentDescription = overlayCd },
        contentAlignment = Alignment.Center,
    ) {
        // Scrim blocker behind the Card — consumes taps outside the Card
        // without intercepting the Card's own buttons (ponytail: sibling Box, not parent clickable).
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        )
        Card(
            modifier = Modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
            Column(
                Modifier.padding(Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(
                    stringResource(R.string.guide_settings_progress, stepIndex + 1, stepCount).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Step progress reads as "how much of this tour is left" without a second label.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((stepIndex + 1).toFloat() / stepCount)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(LocalAppThemePalette.current.accent),
                    )
                }
                Text(
                    stringResource(step.titleRes),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppThemePalette.current.accent,
                )
                Text(
                    stringResource(step.bodyRes),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isLast) {
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier
                                .heightIn(min = Sizes.touchTarget)
                                .semantics { contentDescription = skipCd },
                        ) {
                            Text(stringResource(R.string.guide_settings_skip))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = if (isLast) onDone else onNext,
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .semantics { contentDescription = if (isLast) doneCd else nextCd },
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Text(nextLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
