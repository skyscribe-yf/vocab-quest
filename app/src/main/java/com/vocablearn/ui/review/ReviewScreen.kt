package com.vocablearn.ui.review

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.theme.RewardPalette

@Composable
fun ReviewScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onDone: () -> Unit,
    viewModel: ReviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId) { viewModel.start(userId) }
    val context = LocalContext.current
    val speaker = remember { WordSpeaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    Box(Modifier.fillMaxSize().padding(contentPadding).padding(20.dp)) {
        if (state.loading) {
            Text("Loading your review…", Modifier.align(Alignment.Center))
            return@Box
        }
        Column(
            Modifier.fillMaxSize().align(Alignment.Center).widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.phase != ReviewPhase.DONE) {
                LinearProgressIndicator(
                    progress = { (state.index + 1f) / state.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
                    color = RewardPalette.gold,
                )
                Text("Card ${state.index + 1} of ${state.total}", style = MaterialTheme.typography.labelMedium)
            }

            when (state.phase) {
                ReviewPhase.SHOW -> state.word?.let { word ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(4.dp)) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(word.text, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                                Text("  🔊", fontSize = 28.sp, modifier = Modifier.clickable { speaker.speak(word.text) })
                            }
                            if (word.phonetic.isNotBlank()) Text(word.phonetic, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(4.dp))
                            Button(onClick = viewModel::reveal, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.grape)) {
                                Text("Show answer", color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                ReviewPhase.REVEAL -> state.word?.let { word ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(4.dp)) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(word.text, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                                Text("  🔊", fontSize = 28.sp, modifier = Modifier.clickable { speaker.speak(word.text) })
                            }
                            if (word.phonetic.isNotBlank()) Text(word.phonetic, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            Text(word.definition, style = MaterialTheme.typography.titleMedium)
                            if (word.example.isNotBlank()) {
                                Text("\"${word.example}\"", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (word.exampleTranslation.isNotBlank()) Text(word.exampleTranslation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GradeButton("Again", ReviewGrade.AGAIN, RewardPalette.coral, viewModel)
                        GradeButton("Hard", ReviewGrade.HARD, RewardPalette.gold, viewModel)
                        GradeButton("Good", ReviewGrade.GOOD, RewardPalette.grass, viewModel)
                        GradeButton("Easy", ReviewGrade.EASY, RewardPalette.sky, viewModel)
                    }
                }
                ReviewPhase.GRADED -> {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(state.lastGrade?.label ?: "", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("+${state.lastXp} XP", style = MaterialTheme.typography.titleMedium, color = RewardPalette.gold)
                        Text(state.lastHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = viewModel::next, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                            Text("Next →", color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                ReviewPhase.DONE -> {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("🏆", fontSize = 80.sp)
                        Text(state.finishedMessage, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        if (state.sessionBonus > 0) Text("Bonus: +${state.sessionBonus} XP 🌟", style = MaterialTheme.typography.titleMedium, color = RewardPalette.gold)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onDone, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                            Text("Back home", color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.GradeButton(label: String, grade: ReviewGrade, color: androidx.compose.ui.graphics.Color, viewModel: ReviewViewModel) {
    Button(
        onClick = { viewModel.grade(grade) },
        modifier = Modifier.weight(1f).height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color),
    ) { Text(label, color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}
