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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.CompanionAvatarSkin
import com.example.model.EdgeGlowMode
import com.example.ui.theme.AmberWarm
import com.example.ui.theme.CyanIris
import com.example.ui.theme.EmeraldZen
import com.example.ui.theme.IndigoNeural
import com.example.ui.theme.LocalAgentColors
import com.example.ui.theme.RoseQuartz
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VioletCyber
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class SpherePoint(val x: Float, val y: Float, val z: Float)

/**
 * Iconic 3D Fibonacci dot-matrix power sphere.
 * Press & hold toggles master Power ON/OFF with a progressive halo ring.
 * Short tap triggers voice interaction when powered on.
 */
@Composable
fun AnimatedDotBallOrb(
    isPoweredOn: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    isSpeaking: Boolean,
    rmsLevel: Float = 0f,
    onTap: () -> Unit,
    onHoldTogglePower: () -> Unit,
    size: Dp = 236.dp,
    modifier: Modifier = Modifier
) {
    val ext = LocalAgentColors.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var isPressing by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    val scaleState by animateFloatAsState(
        targetValue = when {
            isPressing -> 0.93f
            !isPoweredOn -> 0.92f
            isListening -> 1.05f + rmsLevel * 0.08f
            isSpeaking -> 1.04f
            else -> 1f
        },
        animationSpec = tween(180),
        label = "orbScale"
    )

    val powerBlend by animateFloatAsState(
        targetValue = if (isPoweredOn) 1f else 0f,
        animationSpec = tween(480),
        label = "powerBlend"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "dotOrbSpin")
    val spinRad by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    !isPoweredOn -> 24000
                    isThinking -> 3400
                    isSpeaking -> 5000
                    isListening -> 4200
                    else -> 11000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinRad"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dotPulse"
    )

    val spherePoints = remember {
        val count = 170
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        List(count) { i ->
            val t = (i + 0.5f) / count
            val phi = acos(1f - 2f * t)
            val theta = goldenAngle * i
            SpherePoint(
                x = sin(phi) * cos(theta),
                y = cos(phi),
                z = sin(phi) * sin(theta)
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .scale(scaleState)
            .pointerInput(isPoweredOn) {
                detectTapGestures(
                    onPress = {
                        isPressing = true
                        holdProgress = 0f
                        var toggled = false
                        val job = scope.launch {
                            val steps = 28
                            val stepDelay = 24L
                            for (step in 1..steps) {
                                delay(stepDelay)
                                holdProgress = step / steps.toFloat()
                            }
                            toggled = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onHoldTogglePower()
                            holdProgress = 0f
                        }
                        val released = tryAwaitRelease()
                        isPressing = false
                        job.cancel()
                        if (!toggled && released && holdProgress < 0.35f) {
                            onTap()
                        }
                        holdProgress = 0f
                    }
                )
            }
            .testTag("animated_dot_ball_orb")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (this.size.minDimension / 2f) * 0.72f
            val cx = center.x
            val cy = center.y

            // Subtle ambient radial glow
            val auraAlpha = if (isPoweredOn) {
                when {
                    isListening -> 0.28f + rmsLevel * 0.14f
                    isSpeaking || isThinking -> 0.26f
                    else -> 0.16f
                }
            } else {
                0.05f
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ext.accent.copy(alpha = auraAlpha),
                        ext.accentSecondary.copy(alpha = auraAlpha * 0.45f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = this.size.minDimension / 2f
                )
            )

            // Hold-to-power progress arc
            if (isPressing && holdProgress > 0.02f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(ext.accent, ext.accentSecondary, CyanIris, ext.accent),
                        center = center
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress,
                    useCenter = false,
                    topLeft = Offset(cx - radius - 14.dp.toPx(), cy - radius - 14.dp.toPx()),
                    size = Size((radius + 14.dp.toPx()) * 2, (radius + 14.dp.toPx()) * 2),
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Thin subtle outer orbital ring
            drawCircle(
                color = if (isPoweredOn) ext.accent.copy(alpha = 0.22f) else TextMuted.copy(alpha = 0.14f),
                radius = radius + 14.dp.toPx(),
                style = Stroke(width = 1.dp.toPx())
            )

            val cosY = cos(spinRad)
            val sinY = sin(spinRad)
            val tiltX = 0.32f
            val cosX = cos(tiltX)
            val sinX = sin(tiltX)

            spherePoints.forEachIndexed { idx, pt ->
                val rx = pt.x * cosY - pt.z * sinY
                val rz0 = pt.x * sinY + pt.z * cosY
                val ry = pt.y * cosX - rz0 * sinX
                val rz = pt.y * sinX + rz0 * cosX

                val depth = (rz + 1f) * 0.5f // 0 (back) .. 1 (front)
                val waveRipple = if (isPoweredOn && (isListening || isSpeaking || isThinking)) {
                    1f + 0.14f * sin(pulse * 2f + idx * 0.35f) + rmsLevel * 0.12f
                } else if (isPoweredOn) {
                    1f + 0.03f * sin(pulse + idx * 0.2f)
                } else {
                    0.95f
                }

                val px = cx + rx * radius * waveRipple
                val py = cy + ry * radius * waveRipple

                val baseDotRadius = (1.3f + depth * 2.5f).dp.toPx()
                val dotAlpha = (0.14f + depth * 0.84f) * (0.28f + 0.72f * powerBlend)

                val dotColor = when {
                    !isPoweredOn -> TextMuted
                    isListening -> if (idx % 3 == 0) EmeraldZen else CyanIris
                    isThinking -> if (idx % 2 == 0) VioletCyber else ext.accent
                    isSpeaking -> if (idx % 3 == 0) RoseQuartz else ext.accent
                    else -> if (idx % 4 == 0) ext.accentSecondary else ext.accent
                }

                drawCircle(
                    color = dotColor.copy(alpha = dotAlpha.coerceIn(0f, 1f)),
                    radius = baseDotRadius,
                    center = Offset(px, py)
                )
            }
        }
    }
}

@Composable
fun EdgeGlowOverlay(
    mode: EdgeGlowMode,
    modifier: Modifier = Modifier
) {
    val activeAlpha by animateFloatAsState(
        targetValue = if (mode == EdgeGlowMode.OFF) 0f else 1f,
        animationSpec = tween(320),
        label = "edgeGlowAlpha"
    )
    if (activeAlpha <= 0.01f) return

    val infiniteTransition = rememberInfiniteTransition(label = "edgeGlowSpin")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val colors = when (mode) {
        EdgeGlowMode.WAKE, EdgeGlowMode.LISTENING -> listOf(
            CyanIris, IndigoNeural, RoseQuartz, EmeraldZen, CyanIris
        )
        EdgeGlowMode.THINKING -> listOf(
            VioletCyber, IndigoNeural, CyanIris, VioletCyber
        )
        EdgeGlowMode.SPEAKING -> listOf(
            RoseQuartz, VioletCyber, CyanIris, RoseQuartz
        )
        EdgeGlowMode.ACTION -> listOf(
            EmeraldZen, CyanIris, AmberWarm, EmeraldZen
        )
        EdgeGlowMode.OFF -> listOf(Color.Transparent, Color.Transparent)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val strokeOuter = 22.dp.toPx() * pulse
        val strokeMid = 10.dp.toPx()
        val strokeCore = 3.dp.toPx()
        val radius = 34.dp.toPx()

        rotate(degrees = angle, pivot = center) {
            val brush = Brush.sweepGradient(colors = colors, center = center)
            drawRoundRect(
                brush = brush,
                topLeft = Offset(strokeCore, strokeCore),
                size = Size(size.width - strokeCore * 2, size.height - strokeCore * 2),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = strokeOuter),
                alpha = 0.22f * activeAlpha
            )
            drawRoundRect(
                brush = brush,
                topLeft = Offset(strokeCore, strokeCore),
                size = Size(size.width - strokeCore * 2, size.height - strokeCore * 2),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = strokeMid),
                alpha = 0.48f * activeAlpha
            )
            drawRoundRect(
                brush = brush,
                topLeft = Offset(strokeCore / 2f, strokeCore / 2f),
                size = Size(size.width - strokeCore, size.height - strokeCore),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = strokeCore),
                alpha = 0.92f * activeAlpha
            )
        }
    }
}

@Composable
fun CompanionAvatarOrb(
    skin: CompanionAvatarSkin,
    isSpeaking: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    size: Dp = 108.dp,
    modifier: Modifier = Modifier
) {
    val ext = LocalAgentColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "avatarPulse")
    val breathe by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSpeaking) 450 else 2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isThinking) 1800 else 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringRot"
    )

    val ringColors = when {
        isListening -> listOf(CyanIris, EmeraldZen, IndigoNeural, CyanIris)
        isSpeaking -> listOf(ext.accent, RoseQuartz, ext.accentSecondary, ext.accent)
        isThinking -> listOf(VioletCyber, CyanIris, IndigoNeural, VioletCyber)
        else -> listOf(ext.accent.copy(alpha = 0.8f), ext.accentSecondary.copy(alpha = 0.65f), ext.accent.copy(alpha = 0.8f))
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size + 22.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val glowRadius = (this.size.minDimension / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ext.accent.copy(alpha = if (isSpeaking || isListening) 0.34f else 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = glowRadius
                )
            )
            rotate(ringRotation, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(ringColors, center = center),
                    radius = (size.toPx() / 2f) + 4.dp.toPx(),
                    style = Stroke(width = if (isSpeaking || isListening || isThinking) 3.dp.toPx() else 1.8.dp.toPx())
                )
            }
        }

        Image(
            painter = painterResource(id = skin.drawableRes),
            contentDescription = "${skin.title} companion avatar",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .scale(if (isSpeaking) breathe else 1f + (breathe - 1f) * 0.4f)
                .clip(CircleShape)
                .border(1.dp, ext.hairlineStrong, CircleShape)
        )
    }
}

@Composable
fun VoiceWaveformBars(
    isActive: Boolean,
    barCount: Int = 18,
    color: Color = LocalAgentColors.current.accent,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(28.dp)
    ) {
        for (i in 0 until barCount) {
            val factor = if (isActive) {
                0.28f + 0.72f * ((sin(phase + i * 0.65f) + 1f) / 2f)
            } else {
                0.18f
            }
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((26f * factor).dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = if (isActive) 0.9f else 0.35f))
            )
        }
    }
}
