package com.pocketagent.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pocketagent.app.data.OrbState
import com.pocketagent.app.ui.theme.AccentBlue
import com.pocketagent.app.ui.theme.AccentCyan
import com.pocketagent.app.ui.theme.AccentViolet
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VoiceOrb(
    orbState: OrbState,
    size: Dp = 156.dp,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_transition")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (orbState) {
                    OrbState.LISTENING -> 900
                    OrbState.THINKING -> 600
                    else -> 1900
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .size(size)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.minDimension * 0.34f
            val activeScale = if (orbState == OrbState.MUTED) 0.92f else pulse
            val radius = baseRadius * activeScale

            val primaryColor = if (orbState == OrbState.MUTED) Color(0xFF64748B) else AccentCyan
            val midColor = if (orbState == OrbState.MUTED) Color(0xFF475569) else AccentBlue
            val outerColor = if (orbState == OrbState.MUTED) Color(0xFF334155) else AccentViolet

            // Outer ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        midColor.copy(alpha = 0.38f),
                        outerColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = this.size.minDimension * 0.50f * activeScale
                ),
                radius = this.size.minDimension * 0.50f * activeScale,
                center = center
            )

            // Orbiting energy ring
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(primaryColor, midColor, outerColor, primaryColor),
                    center = center
                ),
                radius = radius * 1.18f,
                center = center,
                style = Stroke(width = 3.5.dp.toPx()),
                alpha = if (orbState == OrbState.IDLE) 0.45f else 0.90f
            )

            // Orbiting shimmer dot
            val dotAngle = phase
            val dotOffset = Offset(
                x = center.x + cos(dotAngle) * (radius * 1.18f),
                y = center.y + sin(dotAngle) * (radius * 1.18f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = 4.dp.toPx(),
                center = dotOffset
            )

            // Core gradient sphere
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(primaryColor, midColor, outerColor),
                    start = Offset(center.x - radius, center.y - radius),
                    end = Offset(center.x + radius, center.y + radius)
                ),
                radius = radius,
                center = center
            )

            // Inner soft highlight
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
                    radius = radius * 0.72f
                ),
                radius = radius * 0.72f,
                center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f)
            )
        }
    }
}
