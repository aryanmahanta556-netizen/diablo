package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.CoreState
import com.example.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * Refined, quiet DIABLO core with a slow breathing cadence in ice-blue tones.
 * Never flashy; respects the system's reduced-motion setting.
 */
@Composable
fun DiabloCore(
    state: CoreState,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    showStatusLabel: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val reducedMotion = rememberReducedMotion()
    val accent = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.secondary
    val surfaceGlow = MaterialTheme.colorScheme.primaryContainer
    val mutedText = MaterialTheme.colorScheme.onSurfaceVariant

    val breath: Float
    val ringRotation: Float
    if (reducedMotion) {
        breath = 0.5f
        ringRotation = 0f
    } else {
        val transition = rememberInfiniteTransition(label = "diablo_core_breath")
        val animBreath by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (state) {
                        CoreState.IDLE -> 3800
                        CoreState.THINKING -> 2200
                        CoreState.LISTENING -> 1900
                        CoreState.SPEAKING -> 1700
                    },
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "core_breath_value"
        )
        val animRot by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 20000, easing = LinearEasing)
            ),
            label = "core_ring_rotation"
        )
        breath = animBreath
        ringRotation = if (state == CoreState.IDLE) 0f else animRot
    }

    val smoothedRms by animateFloatAsState(
        targetValue = if (reducedMotion) 0f else rmsLevel.coerceIn(0f, 1f),
        animationSpec = tween(140),
        label = "smoothed_rms"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .semantics { contentDescription = "DIABLO core: ${state.label.lowercase()}" }
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = accent),
                            onClick = onClick
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = this.size.width / 2f
                val cy = this.size.height / 2f
                val center = Offset(cx, cy)
                val maxR = minOf(cx, cy) * 0.92f

                val energy = when (state) {
                    CoreState.IDLE -> breath * 0.16f
                    CoreState.THINKING -> 0.18f + breath * 0.28f
                    CoreState.LISTENING -> 0.22f + breath * 0.24f + smoothedRms * 0.34f
                    CoreState.SPEAKING -> 0.24f + breath * 0.26f + smoothedRms * 0.32f
                }

                // Soft ambient radial halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.20f + energy * 0.22f),
                            surfaceGlow.copy(alpha = 0.18f + energy * 0.14f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxR
                    ),
                    radius = maxR,
                    center = center
                )

                // Hairline outer breathing ring
                val ringR = maxR * (0.64f + energy * 0.14f)
                drawCircle(
                    color = accent.copy(alpha = 0.26f + energy * 0.22f),
                    radius = ringR,
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx())
                )

                // Subtle slow arc while listening / thinking / speaking
                if (state != CoreState.IDLE) {
                    rotate(ringRotation) {
                        val arcRectTopLeft = Offset(cx - ringR, cy - ringR)
                        val arcSize = Size(ringR * 2f, ringR * 2f)
                        drawArc(
                            color = accent.copy(alpha = 0.72f),
                            startAngle = 0f,
                            sweepAngle = 82f,
                            useCenter = false,
                            topLeft = arcRectTopLeft,
                            size = arcSize,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Calm luminous inner sphere
                val innerR = maxR * (0.34f + energy * 0.12f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.90f),
                            accentSoft.copy(alpha = 0.92f),
                            accent.copy(alpha = 0.78f)
                        ),
                        center = Offset(cx - innerR * 0.22f, cy - innerR * 0.24f),
                        radius = innerR * 1.4f
                    ),
                    radius = innerR,
                    center = center
                )
            }
        }

        if (showStatusLabel) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when (state) {
                    CoreState.IDLE -> "Ready"
                    CoreState.LISTENING -> "Listening"
                    CoreState.THINKING -> "Thinking"
                    CoreState.SPEAKING -> "Speaking"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (state == CoreState.IDLE) mutedText else accent
            )
        }
    }
}

/**
 * Calm monochrome/ice-blue waveform bars driven by real microphone RMS levels.
 */
@Composable
fun DiabloWaveform(
    state: CoreState,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    barCount: Int = 14
) {
    val reducedMotion = rememberReducedMotion()
    val accent = MaterialTheme.colorScheme.primary
    val phase: Float
    if (reducedMotion) {
        phase = 0f
    } else {
        val transition = rememberInfiniteTransition(label = "waveform_transition")
        val animPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)),
            label = "wave_phase"
        )
        phase = animPhase
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
    ) {
        val totalW = size.width
        val totalH = size.height
        val slotW = totalW / barCount
        val barW = (slotW * 0.45f).coerceAtLeast(2f)
        val centerY = totalH / 2f

        for (i in 0 until barCount) {
            val normPos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envelope = sin(normPos * PI.toFloat())
            val wave = if (reducedMotion) {
                0.28f + 0.35f * envelope
            } else {
                when (state) {
                    CoreState.IDLE -> 0.16f
                    CoreState.LISTENING -> {
                        val live = 0.20f + rmsLevel * 0.80f
                        (live * envelope) * (0.68f + 0.32f * sin(phase * 1.8f + i * 0.65f))
                    }
                    CoreState.THINKING -> {
                        0.18f + 0.42f * ((sin(phase * 1.5f - i * 0.55f) + 1f) / 2f) * envelope
                    }
                    CoreState.SPEAKING -> {
                        0.20f + 0.65f * ((sin(phase * 2.0f + i * 0.6f) + 1f) / 2f) * envelope
                    }
                }
            }.coerceIn(0.12f, 0.95f)

            val barH = totalH * wave
            val x = i * slotW + (slotW - barW) / 2f
            drawRoundRect(
                color = accent.copy(alpha = if (state == CoreState.IDLE) 0.35f else 0.78f),
                topLeft = Offset(x, centerY - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}
