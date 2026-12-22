package com.waketfu.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private val CobaltBrand = Color(0xFF1F44A8)
private val TerracottaBang = Color(0xFFE05324)

private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

private fun segmentProgress(t: Float, start: Float, end: Float): Float =
    clamp01((t - start) / (end - start))

private fun easeOutCubic(x: Float): Float {
    val inv = 1f - x
    return 1f - inv * inv * inv
}

private fun easeInOutCubic(x: Float): Float =
    if (x < 0.5f) 4f * x * x * x
    else {
        val f = -2f * x + 2f
        1f - (f * f * f) / 2f
    }

private fun easeOutBack(x: Float, overshoot: Float = 1.70158f): Float {
    val c3 = overshoot + 1f
    val xm1 = x - 1f
    return 1f + c3 * xm1 * xm1 * xm1 + overshoot * xm1 * xm1
}

private fun lerp(a: Float, b: Float, f: Float): Float = a + (b - a) * f

private fun isReducedMotionEnabled(context: android.content.Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

/**
 * Pure vector animation matching ic_launcher_foreground.xml on a 108x108 coordinate space.
 * The two bell arcs act as eyes and the white clock circle acts as a mouth that starts shut,
 * inhales briefly, pops open while shouting the terracotta "!", shakes, emits two faint ripples,
 * and settles identically onto the static launcher icon. Plays once per mount with zero replay.
 */
@Composable
fun ShoutingFaceIcon(
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
    showFaceCircle: Boolean = false,
    repeatCount: Int = 1,
    pauseMillis: Long = 250L,
    loopIndefinitely: Boolean = false,
    replayTrigger: Int = 0,
    onFirstRunComplete: (() -> Unit)? = null,
    onSequenceComplete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) }
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val currentOnFirstComplete = rememberUpdatedState(onFirstRunComplete)
    val currentOnComplete = rememberUpdatedState(onSequenceComplete)

    LaunchedEffect(reducedMotion, repeatCount, pauseMillis, loopIndefinitely, replayTrigger) {
        if (reducedMotion) {
            currentOnFirstComplete.value?.invoke()
            if (currentOnComplete.value != null) {
                delay(1200L)
                currentOnComplete.value?.invoke()
            }
            return@LaunchedEffect
        }
        if (loopIndefinitely) {
            var notifiedFirst = replayTrigger > 0
            while (true) {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1150, easing = LinearEasing)
                )
                if (!notifiedFirst) {
                    notifiedFirst = true
                    delay(250L)
                    currentOnFirstComplete.value?.invoke()
                }
                delay(pauseMillis)
            }
        } else {
            val runs = repeatCount.coerceAtLeast(1)
            for (i in 0 until runs) {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1150, easing = LinearEasing)
                )
                if (i == 0 && currentOnFirstComplete.value != null) {
                    currentOnFirstComplete.value?.invoke()
                }
                if (i < runs - 1) {
                    delay(pauseMillis)
                }
            }
            if (currentOnComplete.value != null) {
                delay(250L)
                currentOnComplete.value?.invoke()
            }
        }
    }

    val t = progress.value

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "WakeTFU! icon" }
    ) {
        val unit = this.size.minDimension / 108f

        // Phase timelines (0f..1f over 1150ms)
        val inhale = easeInOutCubic(segmentProgress(t, 0.00f, 0.22f))
        val inhaleRelease = easeOutCubic(segmentProgress(t, 0.22f, 0.34f))
        val mouthOpenRaw = segmentProgress(t, 0.22f, 0.44f)
        val mouthOpen = if (t < 0.22f) 0f else easeOutBack(mouthOpenRaw, overshoot = 1.9f)
        val eyeOpen = if (t < 0.20f) 0f else easeOutBack(segmentProgress(t, 0.20f, 0.42f), overshoot = 1.35f)
        val bangPop = if (t < 0.28f) 0f else easeOutBack(segmentProgress(t, 0.28f, 0.50f), overshoot = 2.1f)

        // Head bob + subtle squash during inhale
        val inhaleDip = inhale * (1f - inhaleRelease)
        val headOffsetY = inhaleDip * 3.0f
        val headScaleX = 1f + inhaleDip * 0.03f
        val headScaleY = 1f - inhaleDip * 0.045f

        // Tapering side-to-side shake right as the shout peaks
        val shakeT = segmentProgress(t, 0.34f, 0.90f)
        val shakeDecay = if (shakeT in 0.001f..0.999f) exp(-shakeT * 4.2f) * (1f - shakeT) else 0f
        val shakeWave = sin(shakeT * PI.toFloat() * 9.0f)
        val shakeX = shakeWave * shakeDecay * 4.6f
        val shakeRot = shakeWave * shakeDecay * 3.5f

        // Soft expanding white ripples behind the face
        val ripple1 = segmentProgress(t, 0.32f, 0.80f)
        val ripple2 = segmentProgress(t, 0.46f, 0.96f)
        val rippleCenterY = if (showFaceCircle) 54f else 58.75f
        val rippleStartR = if (showFaceCircle) 32f else 24f
        val rippleEndR1 = if (showFaceCircle) 50f else 50f
        val rippleEndR2 = if (showFaceCircle) 52.5f else 52f
        if (ripple1 > 0f && ripple1 < 1f) {
            val r = lerp(rippleStartR, rippleEndR1, easeOutCubic(ripple1)) * unit
            val a = (1f - ripple1) * if (showFaceCircle) 0.44f else 0.28f
            drawCircle(
                color = Color.White.copy(alpha = a),
                radius = r,
                center = Offset(54f * unit, rippleCenterY * unit),
                style = Stroke(width = lerp(3.4f, 1.0f, ripple1) * unit)
            )
        }
        if (ripple2 > 0f && ripple2 < 1f) {
            val r = lerp(rippleStartR, rippleEndR2, easeOutCubic(ripple2)) * unit
            val a = (1f - ripple2) * if (showFaceCircle) 0.32f else 0.20f
            drawCircle(
                color = Color.White.copy(alpha = a),
                radius = r,
                center = Offset(54f * unit, rippleCenterY * unit),
                style = Stroke(width = lerp(2.8f, 0.8f, ripple2) * unit)
            )
        }

        withTransform({
            translate(left = shakeX * unit, top = headOffsetY * unit)
            rotate(degrees = shakeRot, pivot = Offset(54f * unit, 54f * unit))
            scale(scaleX = headScaleX, scaleY = headScaleY, pivot = Offset(54f * unit, 58.75f * unit))
        }) {
            if (showFaceCircle) {
                // Single solid cobalt inner face circle (#1F44A8) — no outer rim or double tint
                drawCircle(
                    color = CobaltBrand,
                    radius = 32f * unit,
                    center = Offset(54f * unit, 54f * unit)
                )
            } else {
                // Subtle circular glow behind badge on solid cobalt welcome screen
                drawCircle(
                    color = Color.White.copy(alpha = 0.10f),
                    radius = 32f * unit,
                    center = Offset(54f * unit, 54f * unit)
                )
            }

            // Eyes (alarm bells): interpolate from flat sleepy lids into exact bell arcs
            val leftEyePath = Path().apply {
                val sx = lerp(31f, 31f, eyeOpen)
                val sy = lerp(36.5f + inhaleDip * 1.4f, 37f, eyeOpen)
                val cx = lerp(36.5f, 31.6f, eyeOpen)
                val cy = lerp(38.0f + inhaleDip * 1.6f, 27.6f, eyeOpen)
                val ex = lerp(42f, 42f, eyeOpen)
                val ey = lerp(36.5f + inhaleDip * 1.4f, 27f, eyeOpen)
                moveTo(sx * unit, sy * unit)
                quadraticTo(cx * unit, cy * unit, ex * unit, ey * unit)
            }
            val rightEyePath = Path().apply {
                val sx = lerp(77f, 77f, eyeOpen)
                val sy = lerp(36.5f + inhaleDip * 1.4f, 37f, eyeOpen)
                val cx = lerp(71.5f, 76.4f, eyeOpen)
                val cy = lerp(38.0f + inhaleDip * 1.6f, 27.6f, eyeOpen)
                val ex = lerp(66f, 66f, eyeOpen)
                val ey = lerp(36.5f + inhaleDip * 1.4f, 27f, eyeOpen)
                moveTo(sx * unit, sy * unit)
                quadraticTo(cx * unit, cy * unit, ex * unit, ey * unit)
            }
            val eyeStroke = Stroke(width = 5f * unit, cap = StrokeCap.Round)
            drawPath(path = leftEyePath, color = Color.White, style = eyeStroke)
            drawPath(path = rightEyePath, color = Color.White, style = eyeStroke)

            // Mouth (white clock face): starts as a shut horizontal pill, springs open into 48x48 circle
            val mouthCy = 58.75f
            val mouthHalfW = lerp(18.5f, 24f, mouthOpen.coerceIn(0f, 1.15f))
            val mouthHalfH = lerp(3.4f - inhaleDip * 1.1f, 24f, mouthOpen.coerceIn(0f, 1.15f))
            drawRoundRect(
                color = Color.White,
                topLeft = Offset((54f - mouthHalfW) * unit, (mouthCy - mouthHalfH) * unit),
                size = Size(mouthHalfW * 2f * unit, mouthHalfH * 2f * unit),
                cornerRadius = CornerRadius(mouthHalfH * unit, mouthHalfH * unit)
            )

            // Terracotta "!" popping out from inside the mouth
            if (bangPop > 0.01f) {
                val bangAlpha = clamp01(segmentProgress(t, 0.28f, 0.36f))
                val bangScale = bangPop.coerceAtLeast(0f)
                val bangLift = (1f - clamp01(segmentProgress(t, 0.28f, 0.46f))) * 8f
                withTransform({
                    translate(left = 0f, top = bangLift * unit)
                    scale(scaleX = bangScale, scaleY = bangScale, pivot = Offset(54f * unit, mouthCy * unit))
                }) {
                    // Exact stem path from ic_launcher_foreground.xml
                    val stemPath = Path().apply {
                        moveTo(54f * unit, 43.75f * unit)
                        cubicTo(56.76f * unit, 43.75f * unit, 59f * unit, 45.99f * unit, 59f * unit, 48.75f * unit)
                        lineTo(57.8f * unit, 61.75f * unit)
                        cubicTo(57.62f * unit, 63.75f * unit, 55.98f * unit, 65.25f * unit, 54f * unit, 65.25f * unit)
                        cubicTo(52.02f * unit, 65.25f * unit, 50.38f * unit, 63.75f * unit, 50.2f * unit, 61.75f * unit)
                        lineTo(49f * unit, 48.75f * unit)
                        cubicTo(49f * unit, 45.99f * unit, 51.24f * unit, 43.75f * unit, 54f * unit, 43.75f * unit)
                        close()
                    }
                    drawPath(path = stemPath, color = TerracottaBang.copy(alpha = bangAlpha))
                    drawCircle(
                        color = TerracottaBang.copy(alpha = bangAlpha),
                        radius = 4.3f * unit,
                        center = Offset(54f * unit, 73.25f * unit)
                    )
                }
            }
        }
    }
}

/**
 * First-run solid cobalt greeting screen: plays the shouting face alone first, reveals
 * "Wake The F*ck Up!" and "Get started" after the first shout + short beat, then keeps both
 * visible while slowly looping (2.8s pause). Tapping the face triggers an immediate replay.
 */
@Composable
fun GreetingOverlay(onGetStarted: () -> Unit) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) }
    var revealed by remember { mutableStateOf(reducedMotion) }
    var replayCount by remember { mutableIntStateOf(0) }

    val textAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = LinearEasing),
        label = "greeting_text_alpha"
    )
    val textOffsetY by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (revealed) 0f else 18f,
        animationSpec = tween(durationMillis = 380),
        label = "greeting_text_offset"
    )
    val buttonAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 420, delayMillis = 90, easing = LinearEasing),
        label = "greeting_btn_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CobaltBrand)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp, vertical = 32.dp)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { /* absorb touches behind overlay */ }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            ShoutingFaceIcon(
                size = 200.dp,
                loopIndefinitely = true,
                pauseMillis = 2800L,
                replayTrigger = replayCount,
                onFirstRunComplete = { revealed = true },
                modifier = Modifier.clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) {
                    if (revealed) replayCount += 1
                }
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Wake The F*ck Up!",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha
                    translationY = textOffsetY
                }
            )
        }

        Button(
            onClick = onGetStarted,
            enabled = revealed,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = CobaltBrand,
                disabledContainerColor = Color.White,
                disabledContentColor = CobaltBrand
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
                .widthIn(min = 220.dp)
                .height(54.dp)
                .graphicsLayer { alpha = buttonAlpha }
        ) {
            Text(
                text = "Get started",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp
            )
        }
    }
}

/**
 * Plays the shouting icon twice over a dimmed backdrop with a short pause between,
 * then smoothly fades out automatically. Tapping does not exit or restart it.
 */
@Composable
fun EasterEggOverlay(onDismiss: () -> Unit) {
    val overlayAlpha = remember { Animatable(1f) }
    val sequenceDone = remember { androidx.compose.runtime.mutableStateOf(false) }

    LaunchedEffect(sequenceDone.value) {
        if (sequenceDone.value) {
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 250, easing = LinearEasing)
            )
            onDismiss()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { /* absorb touches without exiting */ }
            .semantics { contentDescription = "WakeTFU! animation" },
        contentAlignment = Alignment.Center
    ) {
        ShoutingFaceIcon(
            size = 200.dp,
            showFaceCircle = true,
            repeatCount = 2,
            pauseMillis = 250L,
            onSequenceComplete = { sequenceDone.value = true }
        )
    }
}
