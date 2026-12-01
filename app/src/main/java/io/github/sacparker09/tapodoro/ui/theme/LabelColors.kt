package io.github.sacparker09.tapodoro.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.sacparker09.tapodoro.R

/**
 * Round label colours: eight categorical hues in a fixed order, each stepped for the light
 * and dark themes. Checked with a colour-vision validator: on the dark cards every check
 * passes; on the light cards four hues are under 3:1, so a colour always sits next to its
 * label's name (chips, legends, bars with their names) and never carries meaning alone.
 */
object LabelColors {
    // blue, orange, aqua, yellow, magenta, green, violet, red
    private val light = listOf(
        Color(0xFF257DE0), Color(0xFFF47230), Color(0xFF00B894), Color(0xFFF2A600),
        Color(0xFFEE7FAC), Color(0xFF008A17), Color(0xFF6A4CE2), Color(0xFFEC4647)
    )
    private val dark = listOf(
        Color(0xFF338CED), Color(0xFFE76624), Color(0xFF00A888), Color(0xFFD28E05),
        Color(0xFFE24D8B), Color(0xFF0AAC23), Color(0xFF9887EF), Color(0xFFEB6263)
    )
    val NAMES = listOf(
        R.string.colour_blue, R.string.colour_orange, R.string.colour_aqua, R.string.colour_yellow,
        R.string.colour_pink, R.string.colour_green, R.string.colour_violet, R.string.colour_red
    )

    /** The dark-theme colour as an ARGB int, for views outside Compose (the always-dark cover). */
    fun darkArgb(slot: Int): Int = dark[slot.mod(dark.size)].toArgb()

    @Composable
    @ReadOnlyComposable
    fun of(slot: Int): Color {
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        return (if (isDark) dark else light)[slot.mod(dark.size)]
    }
}

/** A small round swatch for a label's colour. */
@Composable
fun LabelDot(color: Color, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    Box(modifier = modifier.size(size).background(color, CircleShape))
}
