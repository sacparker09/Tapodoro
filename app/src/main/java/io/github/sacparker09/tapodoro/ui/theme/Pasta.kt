package io.github.sacparker09.tapodoro.ui.theme

import androidx.compose.ui.res.stringResource
import io.github.sacparker09.tapodoro.R

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val CookedPasta = Color(0xFFF6E0A0)
private val PastaShade = Color(0xFFC9973A)

/**
 * The long break: dinner. A plate with a nest of spaghetti, the cycle's sugo ladled on top,
 * a basil leaf and steam. With [serve], the sauce spreads onto the pasta when it first shows.
 */
@Composable
fun PastaPlate(
    outline: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    animated: Boolean = true,
    serve: Boolean = false
) {
    val motion = rememberMotion(animated)
    val clock = rememberLoopClock(motion)
    val sauce = remember { Animatable(if (serve && motion) 0f else 1f) }
    val plateDescription = stringResource(R.string.plate_description)
    LaunchedEffect(Unit) {
        if (sauce.value < 1f) {
            delay(600)
            sauce.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        }
    }
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = plateDescription }
    ) {
        drawPlate(outline, sauce.value, clock.value, motion)
    }
}

private fun DrawScope.drawPlate(outline: Color, sauce: Float, t: Float, motion: Boolean) {
    val w = size.width
    val h = size.height
    val stroke = w * 0.045f
    val tau = 2 * PI.toFloat()
    val cx = w * 0.5f

    // Plate: rim and inner well, seen from a little above
    val plate = Rect(cx - w * 0.47f, h * 0.51f, cx + w * 0.47f, h * 0.89f)
    drawOval(outline.copy(alpha = 0.14f), plate.topLeft, plate.size)
    drawOval(outline, plate.topLeft, plate.size, style = Stroke(width = stroke))
    val well = Rect(cx - w * 0.31f, h * 0.58f, cx + w * 0.31f, h * 0.82f)
    drawOval(outline.copy(alpha = 0.35f), well.topLeft, well.size, style = Stroke(width = stroke * 0.5f))

    // Nest of spaghetti: overlapping loops, darker edge under a lighter strand
    val nest = Offset(cx, h * 0.62f)
    val loops = listOf(
        Triple(0.27f, 0.13f, -8f), Triple(0.22f, 0.11f, 14f), Triple(0.25f, 0.10f, -22f),
        Triple(0.18f, 0.09f, 30f), Triple(0.24f, 0.12f, 5f), Triple(0.15f, 0.08f, -35f),
        Triple(0.20f, 0.07f, 48f)
    )
    loops.forEachIndexed { i, (rx, ry, angle) ->
        rotate(angle, nest) {
            val o = Offset(nest.x - w * rx, nest.y - h * ry - h * 0.02f * (i % 3))
            val sz = Size(w * rx * 2, h * ry * 2)
            drawArc(PastaShade, 200f + i * 20f, 300f, false, o, sz, style = Stroke(width = w * 0.034f, cap = StrokeCap.Round))
            drawArc(CookedPasta, 200f + i * 20f, 300f, false, o, sz, style = Stroke(width = w * 0.024f, cap = StrokeCap.Round))
        }
    }

    // Sugo on top: a soft blob that spreads out as it's served
    if (sauce > 0.01f) {
        val sc = Offset(cx, h * 0.55f)
        val r = w * 0.15f * sauce
        val blob = Path().apply {
            val steps = 28
            for (s in 0..steps) {
                val a = tau * s / steps
                // Gently uneven, like sauce settling on pasta
                val wobble = 1f + 0.06f * sin(a * 3f + 0.4f) + 0.035f * sin(a * 7f + 1.3f)
                val x = sc.x + cos(a) * r * wobble
                val y = sc.y + sin(a) * r * 0.62f * wobble
                if (s == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(blob, SauceRed)
        drawOval(SauceTop, Offset(sc.x - r * 0.55f, sc.y - r * 0.42f), Size(r * 0.7f, r * 0.32f))
        // A few splashes on the strands around the pool
        if (sauce > 0.6f) {
            val a = (sauce - 0.6f) / 0.4f
            drawOval(SauceRed.copy(alpha = a), Offset(sc.x + w * 0.17f, sc.y + h * 0.06f), Size(w * 0.06f, h * 0.03f))
            drawOval(SauceRed.copy(alpha = a), Offset(sc.x - w * 0.22f, sc.y + h * 0.075f), Size(w * 0.05f, h * 0.025f))
            drawOval(SauceRed.copy(alpha = a), Offset(sc.x - w * 0.04f, sc.y + h * 0.11f), Size(w * 0.045f, h * 0.022f))
        }
        // Basil leaf once the sauce is down
        if (sauce > 0.95f) {
            val lx = sc.x + w * 0.04f
            val ly = sc.y - h * 0.035f
            rotate(-25f, Offset(lx, ly)) {
                val leaf = Path().apply {
                    moveTo(lx - w * 0.09f, ly)
                    quadraticTo(lx, ly - h * 0.075f, lx + w * 0.09f, ly)
                    quadraticTo(lx, ly + h * 0.055f, lx - w * 0.09f, ly)
                    close()
                }
                drawPath(leaf, Basil)
                drawLine(BasilVein, Offset(lx - w * 0.07f, ly), Offset(lx + w * 0.07f, ly - h * 0.004f), strokeWidth = w * 0.010f)
            }
        }
    }

    // Steam off the hot plate
    val wisps = listOf(
        Wisp(0.38f, 0.00f, 1, rise = 0.30f, sway = 0.035f),
        Wisp(0.52f, 0.45f, 2, rise = 0.38f, sway = 0.045f),
        Wisp(0.65f, 0.80f, 1, rise = 0.26f, sway = 0.030f)
    )
    wisps.forEach { drawSteam(it, outline, 0.55f, stroke, if (motion) t else 0f, baseY = 0.46f) }
}

