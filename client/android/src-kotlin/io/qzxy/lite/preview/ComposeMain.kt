// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs

internal val campusDays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val tabNames = listOf("今日", "课表", "账号")
private val tabIcons = listOf("home", "calendar", "user")

internal object ComposeMain {
    @JvmStatic
    fun create(page: TimetableActivity, saved: Bundle?): SettingsPage.Renderer =
        CampusComposeRenderer(page, saved, R.id.main_compose, "mainComposeState") { revision ->
            CampusTheme(revision) { MainScreen(page, revision) }
        }
}

@Composable
private fun MainScreen(page: TimetableActivity, revision: Int) {
    val tab = remember(revision) { page.selectedTab() }
    val floatingBar = remember(revision) { Theme.floatingBottomBar() }
    val stateHolder = rememberSaveableStateHolder()
    var previousTab by remember { mutableIntStateOf(tab) }
    val backdrop = rememberGraphicsLayer()
    val blurBackdrop = floatingBar && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var contentOrigin by remember { mutableStateOf(Offset.Zero) }
    var barHeight by remember { mutableIntStateOf(0) }
    val tabOffset = with(LocalDensity.current) { MotionSpec.TAB_OFFSET_DP.dp.toPx() }
    val tabOrder = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val bottomClearance = if (floatingBar) with(LocalDensity.current) { barHeight.toDp() } + 12.dp else 0.dp
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.widthIn(max = 960.dp).fillMaxWidth().weight(1f)) {
                val capture = if (blurBackdrop) Modifier
                    .onGloballyPositioned { contentOrigin = it.positionInRoot() }
                    .drawWithContent {
                        backdrop.record { this@drawWithContent.drawContent() }
                        drawLayer(backdrop)
                    } else Modifier
                Box(Modifier.fillMaxSize().clipToBounds().then(capture).swipeIntoTimetable(page, tab)) {
                    stateHolder.SaveableStateProvider(tab) {
                        val entryDirection = remember { if (tab > previousTab) 1f else -1f }
                        val progress = remember {
                            val animate = previousTab != tab && MotionSpec.shouldAnimate(page)
                            Animatable(if (animate) 0f else 1f)
                        }
                        LaunchedEffect(tab) {
                            if (progress.value < 1f) {
                                progress.animateTo(1f, tween(MotionSpec.TAB_ENTER_DURATION.toInt()))
                            }
                        }
                        Column(Modifier.fillMaxSize().graphicsLayer {
                            alpha = .68f + .32f * progress.value
                            translationX = tabOffset * tabOrder * entryDirection * (1f - progress.value)
                        }) {
                            when (tab) {
                                0 -> TodayScreen(page, revision, bottomClearance)
                                1 -> ComposeWeek(page, revision, bottomClearance)
                                2 -> CampusAccountScreen(page, revision, bottomClearance)
                            }
                        }
                    }
                    SideEffect { previousTab = tab }
                }
                if (floatingBar) {
                    val frost = rememberGraphicsLayer()
                    var glassOrigin by remember { mutableStateOf(Offset.Zero) }
                    val radius = with(LocalDensity.current) { 16.dp.toPx() }
                    val blur = remember(radius) { BlurEffect(radius, radius, TileMode.Clamp) }
                    val glassBase = MaterialTheme.colorScheme.surface
                    val glassBackdrop = if (blurBackdrop) Modifier
                        .onGloballyPositioned { glassOrigin = it.positionInRoot() }
                        .drawBehind {
                            // Record only the glass region plus an apron for the blur kernel.
                            val apron = (radius * 3).roundToInt()
                            val delta = contentOrigin - glassOrigin
                            frost.renderEffect = blur
                            frost.record(size = IntSize(size.width.roundToInt() + apron * 2,
                                size.height.roundToInt() + apron * 2)) {
                                drawRect(color = glassBase)
                                translate(delta.x + apron, delta.y + apron) { drawLayer(backdrop) }
                            }
                            translate(-apron.toFloat(), -apron.toFloat()) { drawLayer(frost) }
                        } else Modifier
                    val dark = Theme.dark()
                    val tint = Brush.verticalGradient(listOf(
                        glassBase.copy(alpha = if (dark) .82f else .78f),
                        glassBase.copy(alpha = if (dark) .65f else .54f),
                    ))
                    val rim = Brush.verticalGradient(listOf(
                        Color.White.copy(alpha = if (dark) .28f else .90f),
                        MaterialTheme.colorScheme.outline.copy(alpha = .28f),
                    ))
                    val shape = RoundedCornerShape(30.dp)
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp)
                            .fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = shape,
                        color = Color.Transparent,
                        shadowElevation = 8.dp,
                    ) {
                        MainNavigation(page, tab, Color.Transparent,
                            Modifier.onSizeChanged { barHeight = it.height }.clip(shape)
                                .then(glassBackdrop).background(tint).border(1.dp, rim, shape))
                    }
                }
            }
            if (!floatingBar) {
                MainNavigation(page, tab, MaterialTheme.colorScheme.surface,
                    Modifier.widthIn(max = 960.dp).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun MainNavigation(page: TimetableActivity, tab: Int, color: Color, modifier: Modifier) {
    NavigationBar(
        modifier = modifier,
        containerColor = color,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        tabNames.forEachIndexed { index, title ->
            val selected = index == tab
            NavigationBarItem(
                selected = selected,
                onClick = { page.openTab(index) },
                icon = {
                    MainIcon(
                        tabIcons[index],
                        if (selected) MaterialTheme.colorScheme.primary.toArgb()
                        else MaterialTheme.colorScheme.onSurfaceVariant.toArgb(),
                    )
                },
                label = { Text(title, maxLines = 1) },
            )
        }
    }
}

private fun Modifier.swipeIntoTimetable(page: TimetableActivity, tab: Int): Modifier {
    val direction = when (tab) {
        0 -> 1 // Today: swipe right to open the current week.
        2 -> -1 // Account: swipe left to reopen the selected week.
        else -> return this
    }
    return pointerInput(page, tab) {
        val distance = 48.dp.toPx()
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var horizontal = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pointer = event.changes.singleOrNull() ?: break
                if (pointer.id != down.id || pointer.isConsumed) break
                val delta = pointer.position - down.position
                val travel = direction * delta.x
                if (!pointer.pressed) {
                    if (horizontal && travel >= distance && travel > abs(delta.y)) {
                        pointer.consume()
                        if (tab == 0) page.showCurrentSchedule() else page.openTab(1)
                    }
                    break
                }
                // Claim the drag before a child tap or scroller, after the axis is clear.
                if (!horizontal) {
                    if (travel <= -slop || (abs(delta.y) >= slop && abs(delta.y) >= abs(delta.x))) break
                    horizontal = travel >= slop && travel > abs(delta.y)
                }
                if (horizontal) pointer.consume()
            }
        }
    }
}

@Composable
internal fun MainIcon(name: String, tint: Int = MaterialTheme.colorScheme.primary.toArgb()) {
    AndroidView(
        modifier = Modifier.size(24.dp).clearAndSetSemantics {},
        factory = { context ->
            ImageView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        },
        update = { it.setImageDrawable(AppUi.icon(it.context, name, tint, 24)) },
    )
}

@Composable
internal fun MainCaption(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier = modifier, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun MainHeading(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.headlineMedium,
    action: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, Modifier.semantics { heading() }, style = titleStyle)
            MainCaption(subtitle)
        }
        action?.invoke()
    }
}

@Composable
private fun CampusAccountScreen(page: TimetableActivity, revision: Int, bottomClearance: Dp) {
    val entries = remember(page) { page.campusEntries() }
    val showBack = remember(revision) { page.inCampusDetail() }
    MainHeading(
        "账号", "校园服务账号", modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
        titleStyle = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
    ) {
        if (showBack) TextButton(onClick = page::leaveCampusDetail) { Text("返回") }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        listOf(entries.take(3), entries.drop(3)).forEach { group ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column {
                    group.forEachIndexed { index, entry ->
                        if (index > 0) HorizontalDivider(Modifier.padding(start = 56.dp))
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clickable { entry.action.run() }.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MainIcon(entry.icon)
                            Column(Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.titleMedium)
                                MainCaption(entry.subtitle)
                            }
                            Text("›", Modifier.clearAndSetSemantics {})
                        }
                    }
                }
            }
        }
        MainCaption(
            "科信小助手 ${AppUi.version(page)} · 第三方校园客户端",
            Modifier.pointerInput(page) {
                detectTapGestures(onTap = {
                    if (StatsGate.tap()) page.startActivity(Intent(page, StatisticsActivity::class.java))
                })
            },
        )
        Spacer(Modifier.height(4.dp + bottomClearance))
    }
}
