package io.github.sacparker09.tapodoro.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val SauceRed = Color(0xFFC62E1F)
private val SauceTop = Color(0xFFE5533B)

/**
 * Sugo: the focus cycle's progress as a pot of tomato sauce. Each finished round adds a
 * level of sauce; a full pot (with steam) means the cycle is done and the long break is on.
 */
@Composable
fun SugoPot(
    filled: Int,
    total: Int,
    outline: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    val level = filled.coerceIn(0, total)
    val description = if (level >= total) "Sugo is ready: all $total rounds done"
                      else "Sugo: $level of $total rounds in the pot"
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description }
    ) {
        val w = this.size.width
        val h = this.size.height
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

        // Sauce, one level per finished round
        if (level > 0 && total > 0) {
            val sauceTop = bottom - (bottom - top) * level / total
            clipPath(body) {
                drawRect(SauceRed, topLeft = Offset(left, sauceTop), size = androidx.compose.ui.geometry.Size(right - left, bottom - sauceTop))
                drawRect(SauceTop, topLeft = Offset(left, sauceTop), size = androidx.compose.ui.geometry.Size(right - left, h * 0.04f))
            }
        }

        // Faint marks where each round's level will reach
        if (total > 1) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(w * 0.04f, w * 0.04f))
            for (i in 1 until total) {
                val y = bottom - (bottom - top) * i / total
                drawLine(
                    outline.copy(alpha = 0.3f), Offset(left + stroke, y), Offset(right - stroke, y),
                    strokeWidth = w * 0.02f, pathEffect = dash
                )
            }
        }

        drawPath(body, outline, style = Stroke(width = stroke))
        // Rim and handles
        drawLine(outline, Offset(w * 0.10f, top), Offset(w * 0.90f, top), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
        drawLine(outline, Offset(w * 0.03f, h * 0.50f), Offset(left, h * 0.50f), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
        drawLine(outline, Offset(right, h * 0.50f), Offset(w * 0.97f, h * 0.50f), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)

        // Steam once the pot is full
        if (level >= total && total > 0) {
            listOf(0.36f, 0.50f, 0.64f).forEach { x ->
                val steam = Path().apply {
                    moveTo(w * x, h * 0.30f)
                    quadraticTo(w * (x - 0.06f), h * 0.22f, w * x, h * 0.15f)
                    quadraticTo(w * (x + 0.06f), h * 0.08f, w * x, h * 0.02f)
                }
                drawPath(steam, outline.copy(alpha = 0.7f), style = Stroke(width = stroke * 0.7f, cap = StrokeCap.Round))
            }
        }
    }
}
