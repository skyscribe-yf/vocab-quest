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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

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
        title = { Text("⚡ Use an XP Boost?") },
        text = {
            Column {
                Text("Double your XP for this whole session!")
                if (errorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onUse, enabled = !loading) { Text("Yes, boost me!", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDecline, enabled = !loading) { Text("No thanks") }
        },
    )
}
