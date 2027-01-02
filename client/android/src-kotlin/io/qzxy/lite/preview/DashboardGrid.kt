// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.isActive

private data class Lift(val slot: HomeSlot, val originScroll: Int, val delta: Offset, val finger: Float)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DashboardGrid(
    items: List<HomeSlot>, editing: Boolean, scroll: ScrollState,
    commit: (List<HomeSlot>) -> Unit, edit: () -> Unit, select: (String) -> Unit,
    content: @Composable (HomeSlot) -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val prefs = LocalCampusMotion.current
    val animate = prefs.intensity > 0f
    val view = LocalView.current
    var lift by remember(editing) { mutableStateOf<Lift?>(null) }
    var top by remember { mutableFloatStateOf(0f) }
    val edge = with(density) { 84.dp.toPx() }
    LaunchedEffect(lift?.slot?.id) {
        if (lift == null) return@LaunchedEffect
        val window = android.graphics.Rect()
        view.getWindowVisibleDisplayFrame(window)
        var previous = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            val finger = lift?.finger ?: break
            val ratio = when {
                finger < window.top + edge -> (finger - window.top - edge) / edge
                finger > window.bottom - 2 * edge -> (finger - window.bottom + 2 * edge) / edge
                else -> 0f
            }
            if (ratio != 0f) scroll.scrollBy(ratio.coerceIn(-1f, 1f) * edge * 6f * (now - previous).coerceAtMost(40000000L) / 1e9f)
            previous = now
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().onGloballyPositioned { top = it.positionInWindow().y }) {
        val gap = 8.dp
        val dx = (maxWidth + gap) / 4
        val dy = dx.coerceIn(88.dp, 124.dp) + 28.dp * (density.fontScale - 1f).coerceIn(0f, 1f)
        val px = with(density) { dx.toPx() }
        val py = with(density) { dy.toPx() }
        val held = lift
        val delta = if (held == null) Offset.Zero else held.delta + Offset(0f, (scroll.value - held.originScroll).toFloat())
        val rows = items.maxOfOrNull { it.y + it.h } ?: 0
        val target = held?.slot?.let {
            it.copy(x = (it.x + (delta.x / px).roundToInt()).coerceIn(0, 4 - it.w),
                y = (it.y + (delta.y / py).roundToInt()).coerceIn(0, minOf(rows, 80)))
        }
        val preview = remember(items, target) { if (target == null) items else items.place(target) }
        val latest by rememberUpdatedState(preview)
        val latestCommit by rememberUpdatedState(commit)
        LaunchedEffect(target) {
            if (prefs.haptics && target != null && target != held?.slot) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        val bottom = maxOf(rows, preview.maxOfOrNull { it.y + it.h } ?: 0)
        Spacer(Modifier.height(dy * bottom))
        val shape = RoundedCornerShape(22.dp)
        if (target != null) Box(Modifier.offset(dx * target.x, dy * target.y)
            .size(dx * target.w - gap, dy * target.h - gap)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = .12f), shape)
            .border(1.dp, MaterialTheme.colorScheme.primary, shape))
        items.forEach { original ->
            key(original.id) {
                val anchor = remember { CampusAnchor() }
                val item = preview.first { it.id == original.id }
                val active = target?.id == original.id
                val position = if (active) Offset(original.x * px, original.y * py) + delta else Offset(item.x * px, item.y * py)
                val movement by animateOffsetAsState(position, if (active || !animate) snap() else prefs.spec(Response.Layout), label = "gridPlacement")
                val scale by animateFloatAsState(if (active && animate) 1.045f else 1f, prefs.spec(Response.Control), label = "lift")
                val drag = if (!editing) Modifier else Modifier.pointerInput(original, px, py, prefs.haptics) {
                    var startY = 0f
                    try {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { start ->
                                startY = top + original.y * py + start.y
                                lift = Lift(original, scroll.value, Offset.Zero, startY)
                                if (prefs.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = { latestCommit(latest); lift = null },
                            onDragCancel = { lift = null },
                        ) { change, amount ->
                            change.consume()
                            lift?.let { lift = it.copy(delta = it.delta + amount, finger = startY + it.delta.y + amount.y) }
                        }
                    } finally { if (lift?.slot?.id == original.id) lift = null }
                }
                val palette = MaterialTheme.colorScheme
                Surface(
                    modifier = Modifier.zIndex(if (active) 2f else 0f)
                        .offset {
                            val point = if (active) position else movement
                            IntOffset(point.x.roundToInt(), point.y.roundToInt())
                        }
                        .size(dx * item.w - gap, dy * item.h - gap)
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .glassPress(!editing)
                        .liquidGlass(shape, if (item.id == "today") palette.primaryContainer else palette.surface)
                        // 拖动中的卡片接近不透明，避免下面的内容透上来
                        .then(if (active) Modifier.background(palette.surface.copy(alpha = .9f)) else Modifier)
                        .then(anchor.modifier)
                        .then(drag)
                        .combinedClickable(onLongClick = if (editing) null else edit, onClick = { if (editing) select(item.id) else anchor.open(item.id) { select(item.id) } }),
                    shape = shape,
                    color = Color.Transparent, contentColor = palette.onSurface,
                    shadowElevation = 0.dp, // 半透明表面带投影会透出内部白块
                    border = BorderStroke(1.dp, if (editing) palette.primary.copy(alpha = .48f) else palette.outlineVariant.copy(alpha = .4f)),
                ) { content(item) }
            }
        }
    }
}
