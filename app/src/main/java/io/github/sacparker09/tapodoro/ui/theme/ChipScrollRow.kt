package io.github.sacparker09.tapodoro.ui.theme

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A single line of chips that swipes sideways instead of wrapping. [bleed] is the page's side
 * padding: the row stretches into it so chips scroll right to the screen edge, and the cut-off
 * chip at the edge shows there's more to see.
 */
@Composable
fun ChipScrollRow(
    modifier: Modifier = Modifier,
    bleed: Dp = 20.dp,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val extra = bleed.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = constraints.maxWidth + extra * 2,
                        maxWidth = constraints.maxWidth + extra * 2
                    )
                )
                layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
            }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = bleed),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}
