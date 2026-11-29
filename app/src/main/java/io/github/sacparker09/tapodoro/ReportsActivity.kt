@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sacparker09.tapodoro.ui.theme.ChipScrollRow
import io.github.sacparker09.tapodoro.ui.theme.LabelColors
import io.github.sacparker09.tapodoro.ui.theme.LabelDot
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import io.github.sacparker09.tapodoro.ui.theme.TapodoroChip
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme

/**
 * Where the focus time went: totals, focus time per day, time per round label and which
 * blocked apps were tried. Built from the history kept on the phone (FocusStats).
 */
class ReportsActivity : ComponentActivity() {

    // Export: the user picks where the CSV goes; nothing leaves the phone otherwise
    private val exportLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri ?: return@registerForActivityResult
        val ok = runCatching {
            contentResolver.openOutputStream(uri)?.use { it.write(FocusStats.exportCsv(this).toByteArray()) }
                ?: error("no output stream")
        }.isSuccess
        android.widget.Toast.makeText(
            this, if (ok) R.string.reports_export_done else R.string.reports_export_failed, android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun export() {
        if (!FocusStats.hasHistory(this)) {
            android.widget.Toast.makeText(this, R.string.reports_export_nothing, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        exportLauncher.launch("tapodoro-history-$today.csv")
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TapodoroTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(stringResource(R.string.main_reports)) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                                }
                            },
                            actions = {
                                IconButton(onClick = ::export) {
                                    Icon(
                                        Icons.Filled.Download,
                                        contentDescription = stringResource(R.string.reports_export)
                                    )
                                }
                            }
                        )
                    }
                ) { padding ->
                    ReportsScreen(modifier = Modifier.padding(padding))
                }
            }
        }
    }
}

// Days, plus the year shown month by month
private const val YEAR = 365
private val RANGES = listOf(7, 30, YEAR)

@Composable
private fun ReportsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var range by rememberSaveable { mutableIntStateOf(7) }
    val report = remember(range) {
        if (range == YEAR) FocusStats.monthReport(context, 12) else FocusStats.report(context, range)
    }
    val streak = remember { FocusStats.streak(context) }
    val goal = remember { AppSettings.weeklyGoal(context) }
    // Every label in this range gets its colour, including ones since removed from the list
    val labelColors = remember(report) { RoundLabels.colorsIncluding(context, report.byLabel.map { it.first }) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ChipScrollRow {
            RANGES.forEach { days ->
                TapodoroChip(
                    selected = range == days,
                    onClick = { range = days },
                    label = {
                        Text(
                            if (days == YEAR) stringResource(R.string.reports_last_months, 12)
                            else stringResource(R.string.reports_last_days, days)
                        )
                    }
                )
            }
        }

        // Headline numbers
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(stringResource(R.string.reports_focus_time), FocusStats.formatMinutes(context, report.minutes), Modifier.weight(1f))
            StatTile(stringResource(R.string.reports_rounds), "${report.rounds}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                stringResource(R.string.reports_daily_average),
                FocusStats.formatMinutes(context, report.minutes / report.periodDays.coerceAtLeast(1)),
                Modifier.weight(1f)
            )
            StatTile(
                stringResource(R.string.reports_streak),
                pluralStringResource(R.plurals.days_count, streak, streak),
                Modifier.weight(1f)
            )
        }

        if (goal > 0) WeeklyGoalCard(goal)

        if (report.rounds == 0) {
            ReportCard(stringResource(R.string.reports_nothing_yet)) {
                Text(
                    stringResource(R.string.reports_nothing_yet_help),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        DayChartCard(report, labelColors)
        LabelCard(report, labelColors)
        if (report.shiftMinutes > 0 || report.rests > 0 || report.meals > 0) ShiftCard(report)
        DistractionCard(report)
    }
}

/** This week's rounds against the weekly goal set in Settings. */
@Composable
private fun WeeklyGoalCard(goal: Int) {
    val context = LocalContext.current
    val rounds = remember { FocusStats.thisWeekRounds(context) }
    ReportCard(stringResource(R.string.reports_weekly_goal), stringResource(R.string.reports_weekly_goal_help)) {
        WeeklyGoalRow(rounds, goal)
    }
}

@Composable
private fun StatTile(title: String, value: String, modifier: Modifier = Modifier) {
    ElevatedCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ReportCard(title: String, caption: String? = null, content: @Composable () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                if (caption != null) {
                    Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
        }
    }
}

/**
 * Focus minutes per day as bars, each split by label colour (time without a label at the
 * bottom, in grey). Tap a day to see its numbers. Starts on today.
 */
@Composable
private fun DayChartCard(report: FocusStats.Report, labelColors: Map<String, Int>) {
    val days = report.days
    var selected by remember(days) { mutableIntStateOf(days.lastIndex) }
    val day = days[selected]
    val maxMinutes = days.maxOf { it.minutes }.coerceAtLeast(1)
    val empty = MaterialTheme.colorScheme.outlineVariant
    val unlabeled = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val highlight = MaterialTheme.colorScheme.surfaceVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val best = days.maxBy { it.minutes }
    // Label order (fixed, by colour slot) so a label sits in the same place in every bar
    val order = labelColors.entries.sortedBy { it.value }.map { it.key }
    val colorOf = labelColors.mapValues { LabelColors.of(it.value) }
    val anyLabels = report.byLabel.isNotEmpty()

    val context = LocalContext.current
    ReportCard(
        stringResource(if (report.monthly) R.string.reports_per_month else R.string.reports_per_day),
        stringResource(if (report.monthly) R.string.reports_per_month_help else R.string.reports_per_day_help)
    ) {
        // The tapped day's numbers stand in for a tooltip
        val dayLabels = report.byDayAndLabel[day.key].orEmpty()
        val separator = stringResource(R.string.list_separator)
        Text(
            text = day.dateLabel + "\n" +
                (if (day.rounds == 0) stringResource(R.string.reports_no_rounds)
                else listOfNotNull(
                    roundsText(day.rounds),
                    FocusStats.formatMinutes(context, day.minutes),
                    if (day.blocked > 0) pluralStringResource(R.plurals.today_blocked, day.blocked, day.blocked) else null
                ).joinToString(separator)) +
                dayLabels.entries.sortedByDescending { it.value }.joinToString("") {
                    "\n" + context.getString(R.string.label_colon_value, it.key, FocusStats.formatMinutes(context, it.value))
                },
            style = MaterialTheme.typography.bodyMedium
        )
        val chartDescription = stringResource(
            if (report.monthly) R.string.reports_chart_description_months else R.string.reports_chart_description,
            days.size, best.dateLabel, FocusStats.formatMinutes(context, best.minutes)
        )
        // Each day's (or month's) numbers, for its slot over the chart
        fun summary(d: FocusStats.Day): String {
            val numbers = if (d.rounds == 0) context.getString(R.string.reports_no_rounds)
            else listOfNotNull(
                context.resources.getQuantityString(R.plurals.rounds_count, d.rounds, d.rounds),
                FocusStats.formatMinutes(context, d.minutes),
                if (d.blocked > 0) context.resources.getQuantityString(R.plurals.today_blocked, d.blocked, d.blocked) else null
            ).joinToString(separator)
            return context.getString(R.string.label_colon_value, d.dateLabel, numbers)
        }
        Box(modifier = Modifier.fillMaxWidth().height(140.dp)) {
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .semantics { contentDescription = chartDescription }
        ) {
            val slot = size.width / days.size
            val barWidth = (slot * if (days.size > 10) 0.7f else 0.5f).coerceAtLeast(2.dp.toPx())
            val radius = minOf(4.dp.toPx(), barWidth / 2)
            val chartTop = 4.dp.toPx()
            val baseline = size.height - 1.dp.toPx()
            // Selected day's column, behind its bar
            drawRoundRect(
                highlight,
                topLeft = Offset(slot * selected, 0f),
                size = Size(slot, size.height),
                cornerRadius = CornerRadius(6.dp.toPx())
            )
            val perMinute = (baseline - chartTop) / maxMinutes
            val gap = 2.dp.toPx()
            days.forEachIndexed { i, d ->
                val x = slot * i + (slot - barWidth) / 2
                if (d.minutes == 0) {
                    // A stub keeps empty days visible on the axis
                    drawRect(empty, Offset(x, baseline - 2.dp.toPx()), Size(barWidth, 2.dp.toPx()))
                } else {
                    val top = baseline - perMinute * d.minutes
                    // The whole bar's shape, rounded on top; segments are clipped to it
                    val shape = Path().apply {
                        addRoundRect(
                            RoundRect(
                                x, top, x + barWidth, baseline,
                                topLeftCornerRadius = CornerRadius(radius),
                                topRightCornerRadius = CornerRadius(radius)
                            )
                        )
                    }
                    val byLabel = report.byDayAndLabel[d.key].orEmpty()
                    val labeled = byLabel.values.sum()
                    val segments = buildList {
                        if (d.minutes > labeled) add(unlabeled to (d.minutes - labeled))
                        order.forEach { label -> byLabel[label]?.let { add((colorOf[label] ?: unlabeled) to it) } }
                    }
                    clipPath(shape) {
                        var y = baseline
                        segments.forEachIndexed { s, (color, minutes) ->
                            val h = perMinute * minutes
                            drawRect(color, Offset(x, y - h), Size(barWidth, h))
                            y -= h
                            // A thin line of the card's colour between segments
                            if (s < segments.lastIndex) drawRect(surface, Offset(x, y - gap / 2), Size(barWidth, gap))
                        }
                    }
                }
            }
            drawLine(empty, Offset(0f, baseline), Offset(size.width, baseline), strokeWidth = 1.dp.toPx())
            }
            // A slot per bar: tapping selects it, and a screen reader can step through them
            // like a table, hearing each one's numbers (the bars themselves are only drawn)
            Row(modifier = Modifier.matchParentSize()) {
                days.forEachIndexed { i, d ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(
                                selected = i == selected,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { selected = i }
                            )
                            .semantics { contentDescription = summary(d) }
                    )
                }
            }
            }
            // Day initials for a week, month initials for a year; for 30 days, every seventh day
        // counting back from today
        val everyLabel = days.size <= 12
        Row(modifier = Modifier.fillMaxWidth()) {
            days.forEachIndexed { i, d ->
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    val show = everyLabel || (days.lastIndex - i) % 7 == 0
                    if (show) {
                    Text(
                    if (everyLabel) d.label else d.key.takeLast(2).trimStart('0'),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (i == selected) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        // Legend: the colours always come with names
        if (anyLabels) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                order.filter { label -> report.byLabel.any { it.first == label } }.forEach { label ->
                    LegendItem(colorOf.getValue(label), label)
                }
                if (report.minutes > report.byLabel.sumOf { it.second }) LegendItem(unlabeled, stringResource(R.string.reports_no_label))
            }
        }
    }
}

/** Work shifts in the range: their time and the rests and main breaks taken (see WorkShift). */
@Composable
private fun ShiftCard(report: FocusStats.Report) {
    val context = LocalContext.current
    ReportCard(stringResource(R.string.reports_shifts)) {
        Text(
            stringResource(R.string.reports_shift_time, FocusStats.formatMinutes(context, report.shiftMinutes)),
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            stringResource(R.string.reports_shift_breaks, report.rests, report.meals),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LegendItem(color: Color, name: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LabelDot(color)
        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LabelCard(report: FocusStats.Report, labelColors: Map<String, Int>) {
    val unlabeled = report.minutes - report.byLabel.sumOf { it.second }
    val noLabel = stringResource(R.string.reports_no_label)
    val rows = report.byLabel + if (unlabeled > 0) listOf(noLabel to unlabeled) else emptyList()
    val context = LocalContext.current
    val grey = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    ReportCard(
        stringResource(R.string.reports_by_label),
        stringResource(R.string.reports_by_label_help)
    ) {
        val max = rows.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        rows.forEach { (label, minutes) ->
            BarRow(
                label, FocusStats.formatMinutes(context, minutes), minutes / max.toFloat(),
                // "No label" is the one row whose name isn't a label
                color = (if (label == noLabel) null else labelColors[label])?.let { LabelColors.of(it) } ?: grey
            )
        }
    }
}

@Composable
private fun DistractionCard(report: FocusStats.Report) {
    val context = LocalContext.current
    ReportCard(
        stringResource(R.string.reports_distractions),
        if (report.blocked == 0) stringResource(R.string.reports_distractions_none)
        else stringResource(R.string.reports_distractions_count, report.blocked)
    ) {
        val max = report.blockedByApp.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        report.blockedByApp.take(6).forEach { (pkg, count) ->
            BarRow(
                remember(pkg) { DistractionLog.appLabel(context, pkg) },
                "$count",
                count / max.toFloat()
            )
        }
    }
}

/** A name, its value, and a thin bar showing its share of the largest row. */
@Composable
private fun BarRow(name: String, value: String, fraction: Float, color: Color = MaterialTheme.colorScheme.primary) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(8.dp)
                    .background(color, RoundedCornerShape(4.dp))
            )
        }
    }
}
