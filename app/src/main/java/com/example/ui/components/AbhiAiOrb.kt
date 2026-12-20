package com.example.ui.components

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssistantState
import com.example.ui.theme.AbhiAquaGlow
import com.example.ui.theme.AbhiDeepBlue
import com.example.ui.theme.AbhiElectricBlue
import com.example.ui.theme.AbhiSkyCyan
import com.example.ui.theme.AbhiSoftCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AbhiAiOrb(
    state: AssistantState,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    orbSize: Dp = 216.dp,
    onClick: () -> Unit
) {
    val contentDesc = stringResource(R.string.cd_ai_orb)
    val transition = rememberInfiniteTransition(label = "abhi_orb")

    val slowOrbit by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing)
        ),
        label = "slow_orbit"
    )

    val fastOrbit by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing)
        ),
        label = "fast_orbit"
    )

    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing)
        ),
        label = "wave_phase"
    )

    val smoothedRms by animateFloatAsState(
        targetValue = if (state == AssistantState.LISTENING) rmsLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(stiffness = 260f, dampingRatio = 0.7f),
        label = "rms_smooth"
    )

    val stateScale by animateFloatAsState(
        targetValue = when (state) {
            AssistantState.IDLE -> 1f + pulse * 0.03f
            AssistantState.LISTENING -> 1.04f + smoothedRms * 0.12f
            AssistantState.THINKING -> 0.98f + pulse * 0.05f
            AssistantState.SPEAKING -> 1.03f + sin(wavePhase * 2f) * 0.045f
        },
        animationSpec = spring(stiffness = 180f, dampingRatio = 0.65f),
        label = "orb_scale"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(orbSize)
            .graphicsLayer {
                scaleX = stateScale
                scaleY = stateScale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = AbhiSkyCyan),
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = contentDesc }
            .testTag("ai_orb_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f
            val sphereRadius = maxRadius * 0.64f

            // Outer ambient halo glow
            val haloAlpha = when (state) {
                AssistantState.IDLE -> 0.22f + pulse * 0.08f
                AssistantState.LISTENING -> 0.36f + smoothedRms * 0.28f
                AssistantState.THINKING -> 0.34f + pulse * 0.16f
                AssistantState.SPEAKING -> 0.40f + 0.12f * sin(wavePhase * 2f)
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AbhiSkyCyan.copy(alpha = haloAlpha),
                        AbhiElectricBlue.copy(alpha = haloAlpha * 0.48f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            // Expanding state-reactive concentric ripples
            if (state == AssistantState.LISTENING || state == AssistantState.SPEAKING) {
                val rippleCount = 2
                for (i in 0 until rippleCount) {
                    val progress = ((wavePhase / (2f * PI.toFloat())) + i * 0.5f) % 1f
                    val r = sphereRadius + progress * (maxRadius - sphereRadius) *
                        (if (state == AssistantState.LISTENING) (0.75f + smoothedRms * 0.35f) else 0.9f)
                    val a = (1f - progress) * if (state == AssistantState.LISTENING) 0.55f else 0.48f
                    drawCircle(
                        color = if (i == 0) AbhiSoftCyan.copy(alpha = a) else AbhiElectricBlue.copy(alpha = a * 0.8f),
                        radius = r,
                        center = center,
                        style = Stroke(width = (3.dp.toPx() * (1f - progress * 0.5f)))
                    )
                }
            }

            // 3D sphere base with luminous electric-blue to cyan gradient
            val sphereOffset = Offset(
                center.x - sphereRadius * 0.28f,
                center.y - sphereRadius * 0.32f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White,
                        0.26f to AbhiAquaGlow,
                        0.58f to when (state) {
                            AssistantState.THINKING -> Color(0xFF2563EB)
                            AssistantState.LISTENING -> AbhiSoftCyan
                            else -> AbhiElectricBlue
                        },
                        0.92f to AbhiDeepBlue,
                        1.0f to Color(0xFF002B8A)
                    ),
                    center = sphereOffset,
                    radius = sphereRadius * 1.48f
                ),
                radius = sphereRadius,
                center = center
            )

            // Internal aurora energy ribbons rotating inside sphere
            val ribbonAngle = if (state == AssistantState.THINKING) fastOrbit * 1.4f else slowOrbit
            rotate(degrees = ribbonAngle, pivot = center) {
                drawOval(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.48f),
                            AbhiAquaGlow.copy(alpha = 0.65f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    topLeft = Offset(center.x - sphereRadius * 0.72f, center.y - sphereRadius * 0.30f),
                    size = Size(sphereRadius * 1.44f, sphereRadius * 0.60f),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Secondary tilted orbital ring for 3D depth
            val ringSpeed = when (state) {
                AssistantState.THINKING -> fastOrbit * 1.8f
                AssistantState.SPEAKING -> slowOrbit * 2.1f
                AssistantState.LISTENING -> slowOrbit * 1.4f
                AssistantState.IDLE -> slowOrbit
            }
            rotate(degrees = ringSpeed * 0.5f + 28f, pivot = center) {
                drawOval(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.88f),
                            AbhiSkyCyan.copy(alpha = 0.65f),
                            AbhiElectricBlue.copy(alpha = 0.35f),
                            AbhiSkyCyan.copy(alpha = 0.85f)
                        )
                    ),
                    topLeft = Offset(center.x - sphereRadius * 1.18f, center.y - sphereRadius * 0.38f),
                    size = Size(sphereRadius * 2.36f, sphereRadius * 0.76f),
                    style = Stroke(width = 2.4.dp.toPx())
                )
            }

            if (state == AssistantState.THINKING || state == AssistantState.SPEAKING) {
                rotate(degrees = -ringSpeed * 0.75f - 36f, pivot = center) {
                    drawOval(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                AbhiAquaGlow.copy(alpha = 0.8f),
                                Color.Transparent,
                                Color.White.copy(alpha = 0.75f)
                            )
                        ),
                        topLeft = Offset(center.x - sphereRadius * 1.14f, center.y - sphereRadius * 0.42f),
                        size = Size(sphereRadius * 2.28f, sphereRadius * 0.84f),
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                }
            }

            // Speaking harmonic wave ribbon inside the center
            if (state == AssistantState.SPEAKING || state == AssistantState.LISTENING) {
                val path = Path()
                val amp = if (state == AssistantState.LISTENING) {
                    sphereRadius * (0.09f + smoothedRms * 0.18f)
                } else {
                    sphereRadius * 0.16f
                }
                val startX = center.x - sphereRadius * 0.52f
                val endX = center.x + sphereRadius * 0.52f
                val steps = 32
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val x = startX + (endX - startX) * t
                    val envelope = sin(t * PI.toFloat())
                    val y = center.y + sin(t * 10f + wavePhase * 2f) * amp * envelope
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = 0.92f),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Orbiting luminous particles
            val particleCount = if (state == AssistantState.THINKING) 10 else 6
            for (i in 0 until particleCount) {
                val angleDeg = (if (i % 2 == 0) slowOrbit else fastOrbit) + (360f / particleCount) * i
                val rad = Math.toRadians(angleDeg.toDouble())
                val orbitR = sphereRadius * (1.14f + (i % 3) * 0.10f)
                val px = center.x + cos(rad).toFloat() * orbitR
                val py = center.y + sin(rad).toFloat() * orbitR * 0.68f
                val dotR = if (state == AssistantState.THINKING) 3.4.dp.toPx() else 2.5.dp.toPx()
                drawCircle(
                    color = if (i % 2 == 0) Color.White else AbhiSkyCyan,
                    radius = dotR,
                    center = Offset(px, py)
                )
            }

            // Glass specular highlight for authentic 3D sphere polish
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.72f),
                        Color.White.copy(alpha = 0.0f)
                    )
                ),
                topLeft = Offset(center.x - sphereRadius * 0.44f, center.y - sphereRadius * 0.76f),
                size = Size(sphereRadius * 0.88f, sphereRadius * 0.42f)
            )
        }
    }
}

@Composable
fun VoiceWaveform(
    state: AssistantState,
    rmsLevel: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing)
        ),
        label = "wave_tick"
    )

    val bars = 15
    Row(
        modifier = modifier.height(34.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until bars) {
            val centerFactor = 1f - kotlin.math.abs(i - (bars - 1) / 2f) / ((bars - 1) / 2f + 1f)
            val waveValue = (sin(phase + i * 0.65f) * 0.5f + 0.5f)
            val barHeightFraction = when (state) {
                AssistantState.IDLE -> 0.18f + 0.10f * centerFactor * waveValue
                AssistantState.LISTENING -> (0.22f + (0.68f * rmsLevel.coerceIn(0.18f, 1f) * waveValue)) * centerFactor + 0.12f
                AssistantState.THINKING -> 0.25f + 0.45f * waveValue * centerFactor
                AssistantState.SPEAKING -> 0.20f + 0.78f * waveValue * centerFactor
            }.coerceIn(0.16f, 1f)

            Canvas(
                modifier = Modifier
                    .width(4.dp)
                    .height(30.dp)
            ) {
                val h = size.height * barHeightFraction
                val top = (size.height - h) / 2f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = when (state) {
                            AssistantState.IDLE -> listOf(
                                AbhiElectricBlue.copy(alpha = 0.4f),
                                AbhiSoftCyan.copy(alpha = 0.4f)
                            )
                            AssistantState.LISTENING -> listOf(AbhiSoftCyan, AbhiElectricBlue)
                            AssistantState.THINKING -> listOf(AbhiElectricBlue, AbhiAquaGlow)
                            AssistantState.SPEAKING -> listOf(AbhiSkyCyan, AbhiElectricBlue)
                        }
                    ),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width / 2f, size.width / 2f)
                )
            }
        }
    }
}
