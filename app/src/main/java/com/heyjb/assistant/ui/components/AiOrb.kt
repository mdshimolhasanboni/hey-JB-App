package com.heyjb.assistant.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextSecondary
import com.heyjb.assistant.domain.model.AssistantVisualState
import kotlin.math.sin

@Composable
fun AiOrb(
    visualState: AssistantVisualState,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_transition")

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (visualState) {
                    AssistantVisualState.LISTENING -> 650
                    AssistantVisualState.PROCESSING -> 850
                    AssistantVisualState.SPEAKING -> 750
                    AssistantVisualState.IDLE -> 2000
                    AssistantVisualState.INACTIVE -> 3200
                    AssistantVisualState.ERROR -> 500
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (visualState == AssistantVisualState.PROCESSING) 1400 else 5000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_sweep"
    )

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val animatedRms by animateFloatAsState(
        targetValue = if (visualState == AssistantVisualState.LISTENING) rmsLevel else 0.15f,
        animationSpec = spring(),
        label = "rms_anim"
    )

    val (coreColorA, coreColorB, label) = when (visualState) {
        AssistantVisualState.INACTIVE -> Triple(Color(0xFF1E293B), Color(0xFF334155), "INACTIVE")
        AssistantVisualState.IDLE -> Triple(ElectricBlue, NeonCyan, "READY")
        AssistantVisualState.LISTENING -> Triple(NeonCyan, CyanGlow, "LISTENING")
        AssistantVisualState.PROCESSING -> Triple(CyberPurple, ElectricBlue, "THINKING")
        AssistantVisualState.SPEAKING -> Triple(ElectricBlue, CyberPurple, "SPEAKING")
        AssistantVisualState.ERROR -> Triple(RoseError, Color(0xFFF97316), "ERROR")
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val baseRadius = (minOf(this.size.width, this.size.height) / 2f) * 0.72f
                val boost = if (visualState == AssistantVisualState.LISTENING) animatedRms * 18f else 0f
                val radius = (baseRadius * pulse) + boost

                // Outer ambient glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            coreColorA.copy(alpha = if (visualState == AssistantVisualState.INACTIVE) 0.14f else 0.42f),
                            coreColorB.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius * 1.45f
                    ),
                    radius = radius * 1.45f,
                    center = center
                )

                // Core gradient sphere
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(coreColorA, coreColorB),
                        start = Offset(center.x - radius, center.y - radius),
                        end = Offset(center.x + radius, center.y + radius)
                    ),
                    radius = radius * 0.68f,
                    center = center
                )

                // Rotating orbital arc
                drawArc(
                    color = coreColorB.copy(alpha = if (visualState == AssistantVisualState.INACTIVE) 0.25f else 0.9f),
                    startAngle = sweepAngle,
                    sweepAngle = if (visualState == AssistantVisualState.PROCESSING) 130f else 85f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius * 0.92f, center.y - radius * 0.92f),
                    size = Size(radius * 1.84f, radius * 1.84f),
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )

                drawArc(
                    color = coreColorA.copy(alpha = if (visualState == AssistantVisualState.INACTIVE) 0.2f else 0.65f),
                    startAngle = sweepAngle + 180f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius * 1.06f, center.y - radius * 1.06f),
                    size = Size(radius * 2.12f, radius * 2.12f),
                    style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                )
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (visualState == AssistantVisualState.INACTIVE) TextSecondary else Color.White
            )
        }

        // Reactive voice waveform strip
        Row(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(22.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barCount = 18
                val spacing = this.size.width / barCount
                val barWidth = spacing * 0.52f
                val activeAmp = when (visualState) {
                    AssistantVisualState.LISTENING -> 0.4f + animatedRms * 0.6f
                    AssistantVisualState.SPEAKING -> 0.72f
                    AssistantVisualState.PROCESSING -> 0.45f
                    AssistantVisualState.IDLE -> 0.16f
                    AssistantVisualState.INACTIVE -> 0.08f
                    AssistantVisualState.ERROR -> 0.35f
                }

                for (i in 0 until barCount) {
                    val osc = (sin(wavePhase + i * 0.65f) + 1f) / 2f
                    val barHeight = (this.size.height * (0.18f + osc * activeAmp))
                        .coerceIn(4f, this.size.height)
                    val x = i * spacing + (spacing - barWidth) / 2f
                    val y = (this.size.height - barHeight) / 2f
                    drawRoundRect(
                        color = if (i % 2 == 0) coreColorA else coreColorB,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
        }
    }
}
