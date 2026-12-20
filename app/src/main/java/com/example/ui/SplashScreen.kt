package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AbhiAquaGlow
import com.example.ui.theme.AbhiElectricBlue
import com.example.ui.theme.AbhiIce
import com.example.ui.theme.AbhiPearl
import com.example.ui.theme.AbhiSkyCyan
import com.example.ui.theme.AbhiSoftCyan
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    onPlayWelcomeSound: () -> Unit
) {
    val entranceScale = remember { Animatable(0.76f) }
    val entranceAlpha = remember { Animatable(0f) }

    val transition = rememberInfiniteTransition(label = "splash_anim")
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = LinearEasing)
        ),
        label = "splash_orbit"
    )
    val glowPulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splash_pulse"
    )

    LaunchedEffect(Unit) {
        entranceAlpha.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
        entranceScale.animateTo(1f, animationSpec = tween(750, easing = FastOutSlowInEasing))
        delay(1750L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.White, AbhiPearl, AbhiIce)
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onPlayWelcomeSound()
                onFinished()
            }
            .statusBarsPadding()
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .graphicsLayer {
                    alpha = entranceAlpha.value
                    scaleX = entranceScale.value
                    scaleY = entranceScale.value
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(260.dp),
                contentAlignment = Alignment.Center
            ) {
                // Orbiting glowing blue particles + rotating 3D sphere rings
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AbhiSkyCyan.copy(alpha = 0.30f),
                                AbhiElectricBlue.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius * glowPulse
                        ),
                        radius = radius * glowPulse,
                        center = center
                    )

                    rotate(degrees = orbitAngle, pivot = center) {
                        drawOval(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    AbhiElectricBlue.copy(alpha = 0.72f),
                                    AbhiAquaGlow.copy(alpha = 0.85f),
                                    Color.Transparent
                                )
                            ),
                            topLeft = Offset(center.x - radius * 0.92f, center.y - radius * 0.34f),
                            size = Size(radius * 1.84f, radius * 0.68f),
                            style = Stroke(width = 2.6.dp.toPx())
                        )
                    }

                    rotate(degrees = -orbitAngle * 1.25f + 42f, pivot = center) {
                        drawOval(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    AbhiSoftCyan.copy(alpha = 0.8f),
                                    Color.White,
                                    Color.Transparent
                                )
                            ),
                            topLeft = Offset(center.x - radius * 0.86f, center.y - radius * 0.30f),
                            size = Size(radius * 1.72f, radius * 0.60f),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Glowing blue particles
                    for (i in 0 until 12) {
                        val angle = Math.toRadians((orbitAngle * 0.8 + i * 30.0))
                        val pr = radius * (0.76f + (i % 3) * 0.08f)
                        val px = center.x + cos(angle).toFloat() * pr
                        val py = center.y + sin(angle).toFloat() * pr
                        drawCircle(
                            color = if (i % 2 == 0) AbhiElectricBlue.copy(alpha = 0.78f) else AbhiSkyCyan,
                            radius = if (i % 3 == 0) 4.dp.toPx() else 2.5.dp.toPx(),
                            center = Offset(px, py)
                        )
                    }
                }

                // Generated 3D glass sphere artwork
                Image(
                    painter = painterResource(id = R.drawable.img_abhi_orb_hero_1797737728356),
                    contentDescription = "ABHI AI 3D orb emblem",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(164.dp)
                        .clip(CircleShape)
                        .graphicsLayer {
                            rotationZ = orbitAngle * 0.04f
                        }
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "ABHI AI",
                style = MaterialTheme.typography.displayLarge.copy(
                    letterSpacing = 3.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = AbhiElectricBlue,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.tagline),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
