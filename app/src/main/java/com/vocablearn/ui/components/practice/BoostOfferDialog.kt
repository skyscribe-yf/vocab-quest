package com.vocablearn.ui.components.practice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vocablearn.R

/** Shown once at the start of a Learn/Review session when the learner has an unused XP Boost. */
@Composable
fun XpBoostOfferDialog(
    onUse: () -> Unit,
    onDecline: () -> Unit,
    loading: Boolean = false,
    errorMessage: String? = null,
) {
    AlertDialog(
        onDismissRequest = { if (!loading) onDecline() },
        title = { Text(stringResource(R.string.boost_offer_title)) },
        text = {
            Column {
                Text(stringResource(R.string.boost_offer_body))
                if (errorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onUse, enabled = !loading) {
                Text(stringResource(R.string.boost_offer_yes), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDecline, enabled = !loading) {
                Text(stringResource(R.string.boost_offer_no))
            }
        },
    )
}
