package com.vocablearn.ui.components.practice

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight

/** Shown once at the start of a Learn/Review session when the learner has an unused XP Boost. */
@Composable
fun XpBoostOfferDialog(
    onUse: () -> Unit,
    onDecline: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text("⚡ Use an XP Boost?") },
        text = { Text("Double your XP for this whole session!") },
        confirmButton = {
            TextButton(onClick = onUse) { Text("Yes, boost me!", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDecline) { Text("No thanks") }
        },
    )
}
