// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qzxy.lite.core.EduAcademic
import java.util.Locale
import kotlin.math.roundToInt

internal fun String.score100(): Double? =
    trim().toDoubleOrNull()?.takeIf { it in 0.0..100.0 }

internal val scoreLabels = listOf("<60", "60段", "70段", "80段", "≥90")

internal fun Double.scoreBucket(): Int = when {
    this < 60 -> 0
    this < 70 -> 1
    this < 80 -> 2
    this < 90 -> 3
    else -> 4
}

@Composable
internal fun AcademicProgress(value: Float): State<Float> {
    val motion = LocalCampusMotion.current
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    return if (motion.intensity > 0f) animateFloatAsState(
        if (visible) value else 0f, motion.spec(Response.Container), label = "academicProgress"
    ) else rememberUpdatedState(value)
}

@Composable
internal fun AcademicRing(value: Float) {
    val progress = AcademicProgress(value.coerceIn(0f, 1f))
    Box(contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { progress.value.coerceIn(0f, 1f) },
            modifier = Modifier.size(84.dp),
            strokeWidth = 7.dp,
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = .12f),
        )
        Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
    }
}

private fun Double.oneDecimal() = String.format(Locale.ROOT, "%.1f", this)

@Composable
internal fun GradeDistribution(scores: List<Double>, range: Int, onRange: (Int) -> Unit) {
    val bins = remember(scores) {
        scoreLabels.indices.map { bucket -> scores.count { it.scoreBucket() == bucket }.toFloat() }
    }
    var selected by remember(scores) { mutableIntStateOf(bins.indices.maxByOrNull { bins[it] } ?: 0) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            MainCaption("平均分 · ${scores.size} 门百分制成绩")
            CampusAnimatedNumber(scores.average().oneDecimal(),
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary)
        }
        Column(horizontalAlignment = Alignment.End) {
            MainCaption("最高分")
            Text(scores.max().toString().removeSuffix(".0"), style = MaterialTheme.typography.titleLarge)
        }
    }
    val intervals = listOf("低于 60 分", "60 至不足 70 分", "70 至不足 80 分", "80 至不足 90 分", "90 分及以上")
    ChartPlot(bins, false, selected, { selected = it },
        scoreLabels.indices.joinToString("，") { "${intervals[it]} ${bins[it].toInt()} 门" })
    Row(Modifier.fillMaxWidth()) {
        scoreLabels.forEachIndexed { index, label ->
            TextButton(onClick = { selected = index }, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(0.dp)) {
                Text(label, color = if (selected == index) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${intervals[selected]} · ${bins[selected].toInt()} 门", Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium)
        FilledTonalButton(onClick = { onRange(if (range == selected) -1 else selected) }) {
            Text(if (range == selected) "显示全部" else "只看此段")
        }
    }
}

/** Only an expanded group has dated course records. No additional requests or inferred term dates. */
@Composable
internal fun CourseTrend(courses: List<EduAcademic.Course>) {
    val terms = remember(courses) {
        courses.filter { it.year.isNotBlank() && it.term.isNotBlank() && it.score.score100() != null }
            .groupBy { it.year to it.term }
            .toSortedMap(compareBy<Pair<String, String>> { it.first }.thenBy { it.second.toIntOrNull() ?: Int.MAX_VALUE }
                .thenBy { it.second })
            .map { (term, group) -> "${term.first} · ${term.second}" to group.mapNotNull { it.score.score100() }.average() }
    }
    if (terms.size < 2) return
    var selected by remember(terms) { mutableIntStateOf(terms.lastIndex) }
    MainCaption("本组学期均分 · 仅统计有学期的百分制成绩")
    ChartPlot(terms.map { it.second.toFloat() }, true, selected, { selected = it },
        terms.joinToString("，") { "${it.first} 均分 ${it.second.oneDecimal()}" })
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(enabled = selected > 0, onClick = { selected = (selected - 1).coerceAtLeast(0) }) { Text("上一期") }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            MainCaption(terms[selected].first)
            Text("${terms[selected].second.oneDecimal()} 分", style = MaterialTheme.typography.titleMedium)
        }
        TextButton(enabled = selected < terms.lastIndex, onClick = { selected = (selected + 1).coerceAtMost(terms.lastIndex) }) { Text("下一期") }
    }
}

@Composable
private fun ChartPlot(
    values: List<Float>, line: Boolean, selected: Int, select: (Int) -> Unit, description: String,
) {
    val height = AcademicProgress(1f)
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ceiling = if (line) 100f else values.max().coerceAtLeast(1f)
    val feedback = LocalHapticFeedback.current
    val haptics by rememberUpdatedState(LocalCampusMotion.current.haptics)
    val currentSelect by rememberUpdatedState(select)
    val lastIndex = remember { mutableIntStateOf(selected) }
    SideEffect { lastIndex.intValue = selected }
    fun pick(x: Float, width: Int) {
        if (width <= 0) return
        val next = (x / width * values.size).toInt().coerceIn(values.indices)
        if (lastIndex.intValue != next) {
            lastIndex.intValue = next
            if (haptics) feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            currentSelect(next)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(120.dp)
        .semantics { contentDescription = description }
        .pointerInput(values.size) { detectTapGestures { pick(it.x, size.width) } }
        .pointerInput(values.size) {
            detectHorizontalDragGestures(onDragStart = { pick(it.x, size.width) }) { change, _ ->
                change.consume()
                pick(change.position.x, size.width)
            }
        }) {
        val dx = size.width / values.size
        val bottom = size.height - 8.dp.toPx()
        val span = size.height - 16.dp.toPx()
        fun point(i: Int) = Offset((i + .5f) * dx, bottom - span * height.value.coerceIn(0f, 1f) * values[i] / ceiling)
        repeat(5) { step ->
            val y = bottom - span * step / 4
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        if (line) {
            val x = point(selected).x
            drawLine(color.copy(alpha = .24f), Offset(x, 0f), Offset(x, bottom), 2.dp.toPx())
            for (i in 1..values.lastIndex) drawLine(color, point(i - 1), point(i), 3.dp.toPx(), StrokeCap.Round)
            values.indices.forEach { drawCircle(color, 3.dp.toPx(), point(it)) }
            drawCircle(color.copy(alpha = .18f), 10.dp.toPx(), point(selected))
            drawCircle(color, 5.dp.toPx(), point(selected))
        } else {
            val width = minOf(dx * .62f, 48.dp.toPx())
            values.indices.forEach { index ->
                val p = point(index)
                drawRoundRect(if (index == selected) color else color.copy(alpha = .34f),
                    Offset(p.x - width / 2, p.y), Size(width, bottom - p.y), CornerRadius(8.dp.toPx()))
            }
        }
    }
}
