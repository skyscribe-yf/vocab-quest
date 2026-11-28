package com.vocablearn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vocablearn.R
import com.vocablearn.domain.AvatarCatalog
import com.vocablearn.domain.LocalAvatar
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.ui.theme.LocalRewardInk
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.VocabQuestTheme
import com.vocablearn.ui.theme.forFill
import java.io.File

/** A consistent, frame-aware presentation of the avatar stored on a learner profile. */
@Composable
fun LearnerAvatar(
    avatarSeed: String,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    frameKey: String? = null,
) {
    val frameColor = flairFrameColor(frameKey) ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(if (frameKey == null) 2.dp else 4.dp, frameColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // Emoji fallback paints underneath; a locally-picked image covers it when it loads.
        Text(
            text = AvatarCatalog.forSeed(avatarSeed).emoji,
            fontSize = (size.value * 0.48f).sp,
        )
        val localFile = LocalAvatar.fileNameOf(avatarSeed)?.let { fileName ->
            val context = LocalContext.current
            remember(fileName) { File(context.filesDir, "avatars").resolve(fileName) }
        }
        if (localFile != null) {
            AsyncImage(
                model = localFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvatarPickerDialog(
    selectedAvatarKey: String,
    onAvatarSelected: (String) -> Unit,
    onPickLocalImage: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = {
            Text(
                text = stringResource(R.string.avatar_picker_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AvatarCatalog.options.forEach { avatar ->
                        val selected = avatar.key == selectedAvatarKey
                        val description = stringResource(
                            if (selected) R.string.cd_avatar_selected else R.string.cd_avatar_option,
                            avatar.emoji,
                        )
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                )
                                .border(
                                    if (selected) 3.dp else 1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape,
                                )
                                .clickable { onAvatarSelected(avatar.key) }
                                .semantics {
                                    contentDescription = description
                                    role = Role.RadioButton
                                    this.selected = selected
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = avatar.emoji, fontSize = 30.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(onClick = onPickLocalImage)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Filled.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.avatar_pick_from_gallery),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Text(stringResource(R.string.done), fontWeight = FontWeight.Bold)
            }
        },
    )
}

/** Ring colour per owned frame; unowned frames use theme roles, not ad-hoc literals. */
@Composable
private fun flairFrameColor(frameKey: String?): Color? = when (frameKey) {
    FlairFrame.BRONZE.key -> Color(0xFF9A6A44)
    FlairFrame.SILVER.key -> MaterialTheme.colorScheme.outline
    FlairFrame.GOLD.key -> LocalRewardInk.current.forFill(RewardPalette.gold)
    FlairFrame.RAINBOW.key -> Color(0xFF7460B8)
    else -> null
}

@Preview(showBackground = true)
@Composable
private fun LearnerAvatarPreview() {
    VocabQuestTheme {
        LearnerAvatar(avatarSeed = "unicorn", frameKey = FlairFrame.RAINBOW.key)
    }
}

@Preview(showBackground = true)
@Composable
private fun AvatarPickerDialogPreview() {
    VocabQuestTheme {
        AvatarPickerDialog(
            selectedAvatarKey = "fox",
            onAvatarSelected = {},
            onPickLocalImage = {},
            onDismiss = {},
        )
    }
}
