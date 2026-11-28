package io.github.sacparker09.tapodoro.ui.theme

import androidx.compose.ui.res.stringResource
import io.github.sacparker09.tapodoro.R

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

internal val SauceRed = Color(0xFFC62E1F)
internal val SauceTop = Color(0xFFE5533B)
private val Bubble = Color(0xFFF58A6E)
internal val Basil = Color(0xFF3E8E41)
internal val BasilVein = Color(0xFF8BC48A)

/**
 * Sugo: the focus cycle's progress as a pot of tomato sauce. Each finished round adds a
 * level of sauce; a full pot (steaming, with a basil leaf) means the cycle is done and the
 * long break is on.
 *
 * When [animated], the sauce simmers: the surface ripples, bubbles rise (more as the pot
 * fills) and steam drifts up. With [fillFrom] set, the pot starts at that level and sauce
 * pours in up to [filled], for the moment a round lands in the pot. Motion is skipped when
 * the phone's animations are turned off.
 */
@Composable
fun SugoPot(
    filled: Int,
    total: Int,
    outline: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    animated: Boolean = true,
    fillFrom: Int? = null
) {
    val level = filled.coerceIn(0, total)
    val description = if (level >= total) stringResource(R.string.sugo_description_full, total)
                      else stringResource(R.string.sugo_description_partial, level, total)

    val context = LocalContext.current
    val motion = animated && remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }

    // Sauce height in rounds; animates up when a pour is asked for
    val fill = remember { Animatable((if (motion) fillFrom ?: level else level).toFloat()) }
    LaunchedEffect(level, motion) {
        if (!motion) { fill.snapTo(level.toFloat()); return@LaunchedEffect }
        if (fill.value != level.toFloat()) {
            delay(500)
            fill.animateTo(level.toFloat(), tween(1800, easing = FastOutSlowInEasing))
        }
    }

    val clock: State<Float> = if (motion) {
        rememberInfiniteTransition(label = "simmer").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart),
            label = "clock"
        )
    } else remember { mutableFloatStateOf(0f) }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description }
    ) {
        val t = clock.value
        val pouring = motion && fill.isRunning
        drawPot(
            level = fill.value,
            total = total,
            full = level >= total && total > 0 && !pouring,
            outline = outline,
            t = t,
            motion = motion,
            pouring = pouring
        )
    }
}

private fun DrawScope.drawPot(
    level: Float,
    total: Int,
    full: Boolean,
    outline: Color,
    t: Float,
    motion: Boolean,
    pouring: Boolean
) {
    val w = size.width
    val h = size.height
    val stroke = w * 0.055f

    val left = w * 0.16f
    val right = w * 0.84f
    val top = h * 0.38f
    val bottom = h * 0.90f
    val body = Path().apply {
        addRoundRect(
            RoundRect(
                left, top, right, bottom,
                topLeftCornerRadius = CornerRadius(w * 0.02f),
                topRightCornerRadius = CornerRadius(w * 0.02f),
                bottomLeftCornerRadius = CornerRadius(w * 0.16f),
                bottomRightCornerRadius = CornerRadius(w * 0.16f)
            )
        )
    }
    val tau = 2 * PI.toFloat()

    // Inside of the pot, faintly, so an empty pot still reads as a pot
    drawPath(body, outline.copy(alpha = 0.08f))

    val sauceTop = if (total > 0) bottom - (bottom - top) * (level / total).coerceIn(0f, 1f) else bottom
    if (level > 0.01f && total > 0) {
        // A ripple on the surface: gentle while simmering, choppier while sauce pours in
        val amp = if (!motion) 0f else h * (if (pouring) 0.022f else 0.010f)
        val surface = Path().apply {
            moveTo(left, bottom)
            lineTo(left, sauceTop)
            val steps = 24
            for (s in 0..steps) {
                val x = left + (right - left) * s / steps
                val y = sauceTop + amp * sin(tau * (s / steps.toFloat() * 1.5f + t * 2f))
                lineTo(x, y)
            }
            lineTo(right, bottom)
            close()
        }
        clipPath(body) {
            drawPath(surface, SauceRed)
            // Lighter band along the top of the sauce
            drawRect(SauceTop, Offset(left, sauceTop - amp), Size(right - left, h * 0.035f + amp))

            // Bubbles rise from the bottom and pop at the surface; more as the pot fills
            if (motion) {
                val count = (1 + level * 1.5f).toInt().coerceAtMost(7)
                for (i in 0 until count) {
                    val speed = 1f + (i % 3) * 0.6f
                    val p = (t * speed + i * 0.37f) % 1f
                    val depth = bottom - sauceTop
                    if (depth < h * 0.05f) continue
                    val baseX = left + (right - left) * (0.18f + 0.64f * ((i * 0.618f) % 1f))
                    val x = baseX + w * 0.015f * sin(tau * (p * 2f + i * 0.3f))
                    val y = bottom - h * 0.03f - p * (depth - h * 0.03f)
                    val r = w * (0.012f + 0.018f * p)
                    val alpha = if (p > 0.85f) (1f - p) / 0.15f else 0.85f
                    drawCircle(Bubble.copy(alpha = alpha), r, Offset(x, y))
                }
            }
        }
    }

    // Faint marks where each round's level will reach
    if (total > 1) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(w * 0.04f, w * 0.04f))
        for (i in 1 until total) {
            val y = bottom - (bottom - top) * i / total
            if (y < sauceTop - h * 0.01f || level < 0.01f) {
                drawLine(
                    outline.copy(alpha = 0.3f), Offset(left + stroke, y), Offset(right - stroke, y),
                    strokeWidth = w * 0.02f, pathEffect = dash
                )
            } else {
                // Under the sauce the marks show as faint lighter lines
                drawLine(
                    Color.White.copy(alpha = 0.18f), Offset(left + stroke, y), Offset(right - stroke, y),
                    strokeWidth = w * 0.02f, pathEffect = dash
                )
            }
        }
    }

    // A basil leaf floats on a full pot
    if (full) {
        val bob = if (motion) h * 0.012f * sin(tau * t * 2f) else 0f
        val cx = w * 0.42f
        val cy = sauceTop + h * 0.035f + bob
        rotate(-20f, Offset(cx, cy)) {
            val leaf = Path().apply {
                moveTo(cx - w * 0.11f, cy)
                quadraticTo(cx, cy - h * 0.09f, cx + w * 0.11f, cy)
                quadraticTo(cx, cy + h * 0.07f, cx - w * 0.11f, cy)
                close()
            }
            drawPath(leaf, Basil)
            drawLine(BasilVein, Offset(cx - w * 0.09f, cy), Offset(cx + w * 0.09f, cy - h * 0.005f), strokeWidth = w * 0.012f)
        }
    }

    drawPath(body, outline, style = Stroke(width = stroke))
    // Rim and handles
    drawLine(outline, Offset(w * 0.10f, top), Offset(w * 0.90f, top), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
    drawLine(outline, Offset(w * 0.03f, h * 0.50f), Offset(left, h * 0.50f), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
    drawLine(outline, Offset(right, h * 0.50f), Offset(w * 0.97f, h * 0.50f), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)

    // A ladle tips in from the side and pours while the level rises
    if (pouring) drawPour(sauceTop, outline, stroke, t, body)

    // Steam: soft wisps that sway, widen and fade as they rise. A full pot steams hard;
    // a part-filled one gives off a faint wisp or two
    val wisps = when {
        // Each wisp its own height, sway and timing so they don't move as a set
        full -> listOf(
            Wisp(0.34f, 0.00f, 1, rise = 0.26f, sway = 0.035f),
            Wisp(0.50f, 0.45f, 2, rise = 0.33f, sway = 0.050f),
            Wisp(0.66f, 0.80f, 1, rise = 0.22f, sway = 0.030f)
        )
        motion && level >= 1f && !pouring ->
            if (level >= 2f) listOf(
                Wisp(0.40f, 0.10f, 1, rise = 0.24f, sway = 0.040f),
                Wisp(0.62f, 0.60f, 2, rise = 0.18f, sway = 0.030f)
            ) else listOf(Wisp(0.50f, 0.20f, 1, rise = 0.22f, sway = 0.040f))
        else -> emptyList()
    }
    val strength = if (full) 0.6f else 0.3f
    wisps.forEach { drawSteam(it, outline, strength, stroke, if (motion) t else 0f) }
}

internal class Wisp(val x: Float, val phase: Float, val speed: Int, val rise: Float, val sway: Float)

/**
 * One wisp: a smooth line swaying on a wave that travels upward, swinging wider as it rises.
 * A wide faint stroke under a thin brighter one makes it soft; a gradient fades it in just
 * above the rim and out toward the top. [Wisp.speed] is a whole number so the loop of [t]
 * (0..1) repeats without a jump.
 */
internal fun DrawScope.drawSteam(wisp: Wisp, color: Color, strength: Float, stroke: Float, t: Float, baseY: Float = 0.33f) {
    val w = size.width
    val h = size.height
    val tau = 2 * PI.toFloat()
    val base = h * baseY
    val rise = h * wisp.rise
    // The whole wisp breathes a little, so they don't pulse in step
    val breath = 0.8f + 0.2f * sin(tau * (t + wisp.phase))
    val steps = 24
    val path = Path()
    for (i in 0..steps) {
        val s = i / steps.toFloat()
        val sway = w * wisp.sway * s.pow(0.8f) * sin(tau * (s * 1.2f - t * wisp.speed + wisp.phase))
        val x = w * wisp.x + sway
        val y = base - rise * s
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    val a = strength * breath
    // Bottom of the wisp is at startY; transparent at the rim, strongest low down, gone at the top
    fun fade(alpha: Float) = Brush.verticalGradient(
        0f to color.copy(alpha = 0f),
        0.45f to color.copy(alpha = alpha * 0.6f),
        0.8f to color.copy(alpha = alpha),
        1f to color.copy(alpha = 0f),
        startY = base - rise,
        endY = base
    )
    drawPath(path, fade(a * 0.3f), style = Stroke(width = stroke * 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, fade(a), style = Stroke(width = stroke * 0.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A tipped ladle with a tapering stream of sauce and a small splash where it lands. */
private fun DrawScope.drawPour(sauceTop: Float, outline: Color, stroke: Float, t: Float, body: Path) {
    val w = size.width
    val h = size.height
    val tau = 2 * PI.toFloat()

    // Ladle: a bowl of sauce tipped toward the pot, handle reaching up and out
    val cx = w * 0.80f
    val cy = h * 0.15f
    val r = w * 0.10f
    val tilt = -35f
    rotate(tilt, Offset(cx, cy)) {
        val bowl = Path().apply {
            arcTo(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r), 0f, 180f, true)
            close()
        }
        drawPath(bowl, SauceRed)
        drawPath(bowl, outline, style = Stroke(width = stroke * 0.7f))
        drawLine(outline, Offset(cx + r, cy), Offset(cx + r + w * 0.13f, cy - h * 0.09f), strokeWidth = stroke * 0.8f, cap = StrokeCap.Round)
    }
    // Where the bowl's low edge ends up after the tilt
    val a = Math.toRadians(tilt.toDouble())
    val lip = Offset(cx - r * kotlin.math.cos(a).toFloat(), cy - r * kotlin.math.sin(a).toFloat())

    // The stream curves down from the lip and thins as it falls
    val land = Offset(w * 0.60f, sauceTop)
    val ctrl = Offset(lip.x - w * 0.01f, lip.y + (land.y - lip.y) * 0.25f)
    val steps = 14
    var prev = lip
    for (i in 1..steps) {
        val s = i / steps.toFloat()
        val u = 1 - s
        val wobble = w * 0.003f * sin(tau * (t * 8f + s * 2f)) * s
        val p = Offset(
            u * u * lip.x + 2 * u * s * ctrl.x + s * s * land.x + wobble,
            u * u * lip.y + 2 * u * s * ctrl.y + s * s * land.y
        )
        drawLine(SauceRed, prev, p, strokeWidth = w * (0.062f - 0.026f * s), cap = StrokeCap.Round)
        prev = p
    }

    // Splash: a ring spreading on the surface and a few drops hopping up
    clipPath(body) {
        val ringP = (t * 4f) % 1f
        drawOval(
            SauceTop.copy(alpha = 1f - ringP),
            topLeft = Offset(land.x - w * (0.03f + 0.08f * ringP), land.y - h * 0.012f),
            size = androidx.compose.ui.geometry.Size(w * (0.06f + 0.16f * ringP), h * 0.024f),
            style = Stroke(width = w * 0.012f)
        )
    }
    for (i in 0 until 3) {
        val p = (t * 6f + i / 3f) % 1f
        val dx = (i - 1) * w * 0.07f * p + w * 0.01f
        val dy = -sin(PI.toFloat() * p) * h * 0.06f
        drawCircle(SauceTop.copy(alpha = 1f - p * 0.5f), w * 0.013f, Offset(land.x + dx, land.y + dy))
    }
}

/** False when the caller asks for a still picture or the phone's animations are off. */
@Composable
internal fun rememberMotion(animated: Boolean): Boolean {
    val context = LocalContext.current
    return animated && remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}

/** A 0..1 value that loops every [millis] while [motion] is on, else stays at 0. */
@Composable
internal fun rememberLoopClock(motion: Boolean, millis: Int = 4000): State<Float> =
    if (motion) {
        rememberInfiniteTransition(label = "loop").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart),
            label = "clock"
        )
    } else remember { mutableFloatStateOf(0f) }

/**
 * The pot as a still picture, for places that can't run Compose (the home-screen widget).
 * Same drawing as [SugoPot], without the motion.
 */
fun sugoPotBitmap(sizePx: Int, filled: Int, total: Int, outline: Color): android.graphics.Bitmap {
    val bitmap = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
    val level = filled.coerceIn(0, total)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
        androidx.compose.ui.unit.Density(1f),
        androidx.compose.ui.unit.LayoutDirection.Ltr,
        androidx.compose.ui.graphics.Canvas(bitmap.asImageBitmap()),
        androidx.compose.ui.geometry.Size(sizePx.toFloat(), sizePx.toFloat())
    ) {
        drawPot(
            level = level.toFloat(),
            total = total,
            full = level >= total && total > 0,
            outline = outline,
            t = 0f,
            motion = false,
            pouring = false
        )
    }
    return bitmap
}
