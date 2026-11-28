package com.vocablearn.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.vocablearn.ui.theme.RewardPalette
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A lightweight confetti burst — colored circles that spread from center and fade. */
@Composable
fun ConfettiOverlay(
    modifier: Modifier = Modifier,
    colors: List<Color> = listOf(
        RewardPalette.coral,
        RewardPalette.gold,
        RewardPalette.grass,
        RewardPalette.grape,
        RewardPalette.sky,
    ),
    particleCount: Int = 30,
    durationMs: Int = 2000,
    onFinished: () -> Unit = {},
) {
    val alpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        alpha.animateTo(0f, animationSpec = tween(durationMs))
        onFinished()
    }

    val particles = remember {
        List(particleCount) {
            val angle = Random.nextDouble() * 2 * Math.PI
            val distance = Random.nextDouble() * 300 + 100
            ParticleState(
                dx = (cos(angle) * distance).toFloat(),
                dy = (sin(angle) * distance).toFloat(),
                color = colors[it % colors.size],
                radius = Random.nextFloat() * 8f + 4f,
            )
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2
        val cy = size.height / 2
        val a = alpha.value
        particles.forEach { p ->
            drawCircle(
                color = p.color.copy(alpha = a),
                radius = p.radius * a,
                center = Offset(cx + p.dx * (1f - a), cy + p.dy * (1f - a)),
            )
        }
    }
}

private data class ParticleState(val dx: Float, val dy: Float, val color: Color, val radius: Float)
