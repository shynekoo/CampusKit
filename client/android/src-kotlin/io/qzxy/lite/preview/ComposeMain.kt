// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.launch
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
    DisposableEffect(page) { JournalLog.start(page); onDispose {} }
    LaunchedEffect(tab) { JournalLog.tab(tab) }
    val floatingBar = remember(revision) { Theme.floatingBottomBar() }
    val stateHolder = rememberSaveableStateHolder()
    var previousTab by remember { mutableIntStateOf(tab) }
    val prefs = LocalCampusMotion.current
    val scroll = remember(tab) { mutableStateOf<ScrollState?>(null) }
    val editing = remember(tab) { mutableStateOf(false) }
    val threshold = with(LocalDensity.current) { 20.dp.toPx() }
    var compact by remember(tab) { mutableStateOf(false) }
    val watchScroll = remember(tab, threshold) {
        object : NestedScrollConnection {
            private var distance = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (distance * consumed.y < 0f) distance = 0f
                distance += consumed.y
                if (abs(distance) > threshold) compact = distance < 0f
                return Offset.Zero
            }
        }
    }
    val atTop by remember(scroll) { derivedStateOf { (scroll.value?.value ?: 0) == 0 } }
    val barScale by animateFloatAsState(
        if (compact && !atTop && !editing.value && MotionSpec.shouldAnimate(page)) 1f - .067f * prefs.intensity else 1f,
        animationSpec = spring(stiffness = 460f * prefs.speed * prefs.speed, dampingRatio = .86f),
        label = "bar compression")
    val backdrop = rememberGraphicsLayer()
    val blurBackdrop = floatingBar && prefs.glass && page.window.decorView.isHardwareAccelerated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var contentOrigin by remember { mutableStateOf(Offset.Zero) }
    var barHeight by remember { mutableIntStateOf(0) }
    val tabOffset = with(LocalDensity.current) { MotionSpec.TAB_OFFSET_DP.dp.toPx() }
    val tabOrder = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val bottomClearance = if (floatingBar) with(LocalDensity.current) { barHeight.toDp() } + 12.dp else 0.dp
    CompositionLocalProvider(LocalScrollTarget provides scroll, LocalMainEditing provides editing) {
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
                    Box(Modifier.fillMaxSize().clipToBounds().nestedScroll(watchScroll).then(capture).swipeIntoTimetable(page, tab)) {
                        stateHolder.SaveableStateProvider(tab) {
                            val entryDirection = remember { if (tab > previousTab) 1f else -1f }
                            val progress = remember {
                                val animate = previousTab != tab && MotionSpec.shouldAnimate(page) && prefs.intensity > 0
                                Animatable(if (animate) 0f else 1f)
                            }
                            LaunchedEffect(tab) {
                                if (progress.value < 1f) {
                                    val timing: androidx.compose.animation.core.TweenSpec<Float> = if (prefs.speed == 1f) tween(MotionSpec.TAB_ENTER_DURATION.toInt())
                                    else tween((MotionSpec.TAB_ENTER_DURATION / prefs.speed).roundToInt())
                                    progress.animateTo(1f, timing)
                                }
                            }
                            Column(Modifier.fillMaxSize().graphicsLayer {
                                alpha = 1f - .24f * (1f - progress.value) * prefs.intensity
                                scaleX = 1f - .025f * (1f - progress.value) * prefs.intensity
                                scaleY = scaleX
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
                        var lensSize by remember { mutableStateOf(IntSize.Zero) }
                        val radius = with(LocalDensity.current) { 10.dp.toPx() }
                        val blur = remember(radius, lensSize, blurBackdrop) {
                            val plain = BlurEffect(radius, radius, TileMode.Clamp)
                            if (blurBackdrop && Build.VERSION.SDK_INT >= 33 && lensSize != IntSize.Zero) {
                                runCatching { lensEffect(radius, lensSize.width, lensSize.height) }.getOrDefault(plain)
                            } else plain
                        }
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
                        val tint = if (!blurBackdrop) Brush.verticalGradient(listOf(glassBase, glassBase)) else Brush.verticalGradient(listOf(
                            glassBase.copy(alpha = if (dark) .82f else .78f),
                            glassBase.copy(alpha = if (dark) .65f else .54f),
                        ))
                        val rim = Brush.verticalGradient(listOf(
                            Color.White.copy(alpha = if (dark) .28f else .90f),
                            MaterialTheme.colorScheme.outline.copy(alpha = .28f),
                        ))
                        val shape = RoundedCornerShape(50)
                        Surface(
                            modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp)
                                .fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                                .graphicsLayer { scaleX = barScale; scaleY = barScale },
                            shape = shape,
                            color = Color.Transparent,
                            shadowElevation = 8.dp,
                        ) {
                            MainNavigation(page, tab, Color.Transparent,
                                Modifier.onSizeChanged { barHeight = it.height; lensSize = it }.clip(shape)
                                    .then(glassBackdrop).background(tint).border(1.dp, rim, shape), scroll, true)
                        }
                    }
                }
                if (!floatingBar) {
                    MainNavigation(page, tab, MaterialTheme.colorScheme.surface,
                        Modifier.widthIn(max = 960.dp).fillMaxWidth(), scroll, false)
                }
            }
        }
    }
}

private val LocalScrollTarget = compositionLocalOf<MutableState<ScrollState?>?> { null }
internal val LocalMainEditing = compositionLocalOf { mutableStateOf(false) }

@Composable
internal fun registerMainScroll(scroll: ScrollState): ScrollState {
    val target = LocalScrollTarget.current
    DisposableEffect(scroll, target) {
        target?.value = scroll
        onDispose { if (target?.value === scroll) target?.value = null }
    }
    return scroll
}

@Composable
private fun MainNavigation(
    page: TimetableActivity,
    tab: Int,
    color: Color,
    modifier: Modifier,
    scroll: MutableState<ScrollState?>,
    floating: Boolean,
) {
    val prefs = LocalCampusMotion.current
    val animate = MotionSpec.shouldAnimate(page) && prefs.intensity > 0
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val position = remember { Animatable(tab.toFloat()) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var release by remember { mutableStateOf<Float?>(null) }
    var momentum by remember { mutableFloatStateOf(0f) }
    val pulse = LocalView.current
    val haptic = rememberUpdatedState(prefs.haptics)
    fun tick() {
        if (haptic.value) pulse.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }
    fun choose(index: Int) {
        if (index == tab) {
            scroll.value?.let { state ->
                scope.launch {
                    if (animate) state.animateScrollTo(0, tween((320 / prefs.speed).roundToInt()))
                    else state.scrollTo(0)
                }
            }
        } else {
            tick()
            page.openTab(index)
        }
    }
    LaunchedEffect(tab, drag == null) {
        if (drag != null) return@LaunchedEffect
        val start = release
        release = null
        if (start != null) position.snapTo(start)
        if (animate) {
            position.animateTo(tab.toFloat(), spring(
                dampingRatio = .94f - .16f * prefs.intensity,
                stiffness = 520f * prefs.speed * prefs.speed),
                initialVelocity = if (start == null) position.velocity else momentum)
        } else position.snapTo(tab.toFloat())
    }
    val focus by remember { derivedStateOf { (drag ?: position.value).roundToInt().coerceIn(0, 2) } }
    val track = colors.primary
    val line = colors.outlineVariant
    val highlight = remember(track, drag != null) {
        Brush.verticalGradient(listOf(
            track.copy(alpha = if (drag == null) .18f else .28f),
            track.copy(alpha = .095f)))
    }
    Row(
        modifier.fillMaxWidth().background(color).drawBehind {
            if (!floating) drawLine(line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
        }.padding(horizontal = if (floating) 6.dp else 12.dp, vertical = 5.dp)
            .selectableGroup()
            .pointerInput(tab, rtl) {
                fun step() = size.width.coerceAtLeast(1) / 3f
                fun point(x: Float): Float {
                    val raw = (if (rtl) size.width - x else x) / step() - .5f
                    return raw.coerceIn(0f, 2f)
                }
                val velocity = VelocityTracker()
                fun finish(commit: Boolean) {
                    val value = drag ?: return
                    val speed = if (commit) velocity.calculateVelocity().x / step() else 0f
                    momentum = (speed * if (rtl) -1 else 1).coerceIn(-6f, 6f)
                    release = value
                    drag = null
                    val next = (value + momentum * .036f).roundToInt().coerceIn(0, 2)
                    if (commit && next != tab) page.openTab(next)
                }
                try {
                    detectHorizontalDragGestures(
                        onDragStart = { velocity.resetTracking(); drag = point(it.x) },
                        onDragCancel = { finish(false) },
                        onDragEnd = { finish(true) },
                    ) { change, _ ->
                        change.consume()
                        velocity.addPosition(change.uptimeMillis, change.position)
                        val next = point(change.position.x)
                        if (next.roundToInt() != drag?.roundToInt()) tick()
                        drag = next
                    }
                } finally {
                    if (drag != null) finish(false)
                }
            }.drawBehind {
                val step = size.width / 3f
                val value = (drag ?: position.value).coerceIn(0f, 2f)
                val center = (.5f + if (rtl) 2f - value else value) * step
                val stretch = if (animate) abs(value - value.roundToInt()) * .22f * prefs.intensity else 0f
                val width = step * (if (floating) .94f else .78f) * (1f + stretch)
                val left = center - width / 2
                val corner = CornerRadius(size.height / 2)
                drawRoundRect(highlight, Offset(left, 0f), Size(width, size.height), corner)
                drawRoundRect(track.copy(alpha = .16f), Offset(left, 0f),
                    Size(width, size.height), corner, style = Stroke(1.dp.toPx()))
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabNames.forEachIndexed { index, title ->
            val highlighted = focus == index
            val tint by animateColorAsState(
                if (highlighted) colors.primary else colors.onSurfaceVariant,
                animationSpec = if (animate) tween(130) else snap(), label = "tab color")
            Column(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(50))
                    .selectable(selected = tab == index, role = Role.Tab, onClick = { choose(index) })
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.graphicsLayer {
                    val strength = if (animate) prefs.intensity else 0f
                    val proximity = 1f - abs((drag ?: position.value) - index).coerceIn(0f, 1f)
                    scaleX = 1 + .08f * proximity * strength
                    scaleY = scaleX
                    translationY = -1.dp.toPx() * proximity * strength
                }) { MainIcon(tabIcons[index], tint.toArgb()) }
                Text(title, color = tint, style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

// Sample a slightly wider strip around the capsule rim. Pixels inside the
// reading area retain the original blur so the icons remain optically stable.
@android.annotation.TargetApi(33)
private fun lensEffect(radius: Float, width: Int, height: Int): androidx.compose.ui.graphics.RenderEffect {
    val shader = android.graphics.RuntimeShader("""
        uniform shader page;
        uniform float2 halfSize;
        uniform float padding;
        half4 main(float2 p) {
            float2 q = p - halfSize - float2(padding);
            float r = min(halfSize.x, halfSize.y);
            float span = halfSize.x - r;
            float2 v = q - float2(clamp(q.x, -span, span), 0.0);
            float d = length(v);
            float edge = smoothstep(0.56*r, r, d);
            return page.eval(p - v * (0.135 * edge));
        }
    """.trimIndent())
    shader.setFloatUniform("halfSize", width / 2f, height / 2f)
    shader.setFloatUniform("padding", (radius * 3).roundToInt().toFloat())
    val refraction = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "page")
    val diffuse = android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP)
    return android.graphics.RenderEffect.createChainEffect(refraction, diffuse).asComposeRenderEffect()
}

@Composable
private fun Modifier.swipeIntoTimetable(page: TimetableActivity, tab: Int): Modifier {
    val editing = LocalMainEditing.current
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
                if (editing.value) break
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
internal fun MainIcon(name: String, tint: Int = MaterialTheme.colorScheme.primary.toArgb(), sizeDp: Int = 24) {
    AndroidView(
        modifier = Modifier.size(sizeDp.dp).clearAndSetSemantics {},
        factory = { context ->
            ImageView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        },
        update = { it.setImageDrawable(AppUi.icon(it.context, name, tint, sizeDp)) },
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
        Modifier.fillMaxWidth().verticalScroll(registerMainScroll(rememberScrollState())).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        listOf(entries.take(3), entries.drop(3)).forEach { group ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column {
                    group.forEachIndexed { index, entry ->
                        val anchor = remember { CampusAnchor() }
                        if (index > 0) HorizontalDivider(Modifier.padding(start = 68.dp))
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .then(anchor.modifier).clickable {
                                    anchor.open(if (entry.icon in listOf("scan", "water")) "account" else entry.icon) {
                                        JournalLog.enter(when(entry.icon) { "scan" -> "scanAccount"; "water" -> "waterAccount"; else -> entry.icon })
                                        entry.action.run()
                                    }
                                }.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { MainIcon(entry.icon) }
                            }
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
