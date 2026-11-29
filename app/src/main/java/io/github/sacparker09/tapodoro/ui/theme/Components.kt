package io.github.sacparker09.tapodoro.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

/**
 * FilterChip whose selected state doesn't rely on colour alone (WCAG 1.4.1 / 1.4.11):
 * the default selected fill differs from the card by under 1.5:1, so the selected chip
 * also gets a 2dp primary-colour border and, unless [showCheck] is false (tight rows
 * like the days of the week), a check mark. TalkBack announces the selected state either way.
 */
@Composable
fun TapodoroChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showCheck: Boolean = true,
    // A round label's colour, shown as a dot (after the check when selected)
    dotColor: androidx.compose.ui.graphics.Color? = null
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = if ((selected && showCheck) || dotColor != null) {
            {
                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selected && showCheck) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    }
                    if (dotColor != null) LabelDot(dotColor)
                }
            }
        } else null,
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outline,
            selectedBorderColor = MaterialTheme.colorScheme.primary,
            // Locked (during a session) but still clearly the chosen one
            disabledSelectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
            borderWidth = 1.dp,
            selectedBorderWidth = 2.dp
        )
    )
}

/**
 * A switch that still reads as on or off when it's locked during a session. Material's
 * disabled colours make on and off look nearly the same grey; here a locked "on" keeps a
 * faded primary track and its thumb on the right.
 */
@Composable
fun TapodoroSwitch(
    checked: Boolean,
    // null when the row around it handles taps (and screen readers), as in a settings row
    onCheckedChange: ((Boolean) -> Unit)?,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            disabledCheckedTrackColor = scheme.primary.copy(alpha = 0.45f),
            disabledCheckedThumbColor = scheme.onPrimary.copy(alpha = 0.85f),
            disabledCheckedBorderColor = scheme.primary.copy(alpha = 0.45f),
            disabledUncheckedTrackColor = scheme.surfaceVariant.copy(alpha = 0.5f),
            disabledUncheckedThumbColor = scheme.outline.copy(alpha = 0.6f),
            disabledUncheckedBorderColor = scheme.outline.copy(alpha = 0.6f)
        )
    )
}

/**
 * Full-screen column, vertically centred, that scrolls when its content outgrows the
 * screen (large system font sizes) so buttons are never pushed off-screen.
 */
@Composable
fun CenteredScrollColumn(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 32.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(contentPadding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content
        )
    }
}

/**
 * Text size that ignores the system font scale. Only for the giant countdown digits, which
 * are already far above any readability need and would overflow the width if scaled.
 */
@Composable
fun Dp.fixedTextSize(): TextUnit = with(LocalDensity.current) { this@fixedTextSize.toSp() }
