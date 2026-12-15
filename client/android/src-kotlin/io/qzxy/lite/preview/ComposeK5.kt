// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView

internal object ComposeK5 {
    @JvmStatic
    fun create(page: K5Page, saved: Bundle?): SettingsPage.Renderer =
        CampusComposeRenderer(page, saved, R.id.k5_compose, "k5ComposeState") { revision ->
            CampusTheme(revision) { K5Screen(page, revision) }
        }
}

private data class K5Content(val view: View, val children: List<K5Content> = emptyList())

private fun snapshot(view: View, toolbarRefresh: View?): K5Content = when {
    view is LinearLayout && (0 until view.childCount).none { view.getChildAt(it) is SeekBar } ->
        K5Content(view, (0 until view.childCount).map { view.getChildAt(it) }
            .filter { it !== toolbarRefresh }.map { snapshot(it, toolbarRefresh) })
    view is ScrollView -> K5Content(view, (0 until view.childCount).map { snapshot(view.getChildAt(it), toolbarRefresh) })
    else -> K5Content(view)
}

@Composable
private fun K5Screen(page: K5Page, revision: Int) {
    val root = page.presentation()
    val title = page.k5Heading()
    val refresh = page.k5ToolbarRefresh()
    val items = remember(root, refresh) {
        // Strip only the native scroll host. The next level contains the actual
        // control groups and the device summary, each with its own visual weight.
        val tree = snapshot(root, refresh)
        val panel = tree.children.singleOrNull()
        if (root is ScrollView && panel != null && panel.children.isNotEmpty()) panel.children else tree.children
    }
    val stackedHeader = page is AccountInfoActivity || page is AccountActivity ||
        page is LifeLoginActivity || page is ScanActivity
    val scanActions = (page as? ScanActivity)?.k5ScanActions()
    val colors = MaterialTheme.colorScheme
    val symbol = when (page) {
        is ScanActivity -> "scan"
        is AccountInfoActivity, is AccountActivity, is LifeLoginActivity -> "user"
        is QzxyAlipayActivity, is UseCodeActivity -> "pay"
        else -> "water"
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().weight(1f)
                .background(Brush.verticalGradient(listOf(colors.primary.copy(alpha = .085f),
                    colors.background, colors.background, colors.background)))) {
                val scroll = key(root) { rememberScrollState() }
                val threshold = with(LocalDensity.current) { 64.dp.roundToPx() }
                val compactTitle by remember(scroll, threshold) {
                    derivedStateOf { scroll.value >= threshold }
                }
                Row(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = if (stackedHeader) 14.dp else 10.dp)
                        .padding(top = if (stackedHeader) 8.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(
                        onClick = page::onBackPressed,
                        modifier = Modifier.semantics { contentDescription = "返回" },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = colors.surface),
                    ) { MainIcon("back") }
                    if (stackedHeader) {
                        if (compactTitle) {
                            Text(title, Modifier.weight(1f).padding(horizontal = 8.dp),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium)
                        } else Spacer(Modifier.weight(1f))
                    } else {
                        Text(title, Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge)
                    }
                    if (refresh != null && refresh.visibility == View.VISIBLE) {
                        IconButton(
                            onClick = { if (refresh.isEnabled && refresh.visibility == View.VISIBLE) refresh.performClick() },
                            enabled = refresh.isEnabled,
                            modifier = Modifier.semantics { contentDescription = refresh.contentDescription.toString() },
                        ) {
                            val tint = if (refresh.isEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
                            MainIcon("refresh", tint.toArgb())
                        }
                    }
                }
                key(root) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(scroll)
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (stackedHeader) {
                                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(title, Modifier.weight(1f).semantics { heading() },
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.Bold)
                                    Box(Modifier.size(48.dp).background(colors.surface, CircleShape),
                                        contentAlignment = Alignment.Center) { MainIcon(symbol) }
                                }
                            }
                            items.forEach { item ->
                                if (item.view === scanActions) {
                                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        item.children.filter { it.view.visibility == View.VISIBLE }.forEach { action ->
                                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                K5Item(action, title, revision)
                                            }
                                        }
                                    }
                                } else {
                                    K5Item(item, title, revision, topLevel = true)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun K5Item(item: K5Content, heading: String, revision: Int, topLevel: Boolean = false) {
    val view = item.view
    val visible = remember(view, revision) { view.visibility == View.VISIBLE }
    if (!visible) return
    when {
        item.children.isNotEmpty() -> {
            val components = @Composable {
                item.children.forEach { K5Item(it, heading, revision) }
            }
            if (view is LinearLayout && view.orientation == LinearLayout.HORIZONTAL) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp), content = { components() })
            } else if (topLevel && view !is ScrollView) {
                ServicePanel { components() }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { components() }
            }
        }
        view is EditText || view is CompoundButton || view is LinearLayout -> {
            // Keep Android input filters, autofill and controller-bound consent/zoom widgets.
            NativeControl(view, Modifier.fillMaxWidth())
        }
        view is FrameLayout -> NativeControl(
            view,
            Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 480.dp).aspectRatio(.96f),
        )
        view is ProgressBar -> LinearProgressIndicator(Modifier.fillMaxWidth())
        view is Button -> {
            val label = remember(item, revision) { view.text.toString().ifBlank { view.contentDescription?.toString().orEmpty() } }
            val enabled = remember(item, revision) { view.isEnabled }
            if (label != "返回" && !label.startsWith("‹ 返回") && label.isNotBlank()) {
                val action = { if (view.isEnabled && view.visibility == View.VISIBLE) view.performClick() else false }
                ServiceButton(label, topLevel, enabled) { action() }
            }
        }
        view is TextView -> {
            val value = remember(item, revision) { view.text.toString() }
            if (value.isBlank() || value == heading || value.startsWith("‹ 返回")) return
            if (view.isClickable && !view.isTextSelectable) {
                TextButton(onClick = { if (view.isEnabled && view.visibility == View.VISIBLE) view.performClick() }) {
                    Text(value)
                }
            } else {
                val size = view.textSize / view.resources.displayMetrics.scaledDensity
                val style = when {
                    size >= 24 -> MaterialTheme.typography.titleLarge
                    size >= 18 -> MaterialTheme.typography.titleMedium
                    size <= 13 -> MaterialTheme.typography.bodySmall
                    else -> MaterialTheme.typography.bodyMedium
                }
                if (view.isTextSelectable) {
                    Surface(
                        Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        // A replacement code must invalidate the old selection immediately.
                        key(value) {
                            SelectionContainer(Modifier.padding(12.dp)) {
                                Text(value, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                                    style = if (size >= 24) style.copy(fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) else style)
                            }
                        }
                    }
                } else {
                    val wallet = remember(value, view) {
                        if (view.context is AccountInfoActivity || view.context is AccountActivity)
                            walletSuffix.find(value) else null
                    }
                    if (view.context is AccountInfoActivity && value == "已登录" &&
                        (view.context as AccountInfoActivity).intent.getBooleanExtra("life798", false)) {
                        PublishSummary("water", TileSummary("已登录", "慧生活 798 · 已核验"))
                    }
                    when {
                        wallet != null -> WalletSummary(value, wallet)
                        value == "已登录" || value == "尚未登录" || value.startsWith("正在") ||
                            value.startsWith("设备已就绪") || value.startsWith("请求已受理") ||
                            value.startsWith("登录已") || value.startsWith("已登录 · ") -> ServiceStatus(value)
                        else -> Text(value, style = style, color = if (view.currentTextColor == AppUi.MUTED)
                            MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeControl(view: View, modifier: Modifier) {
    AndroidView(
        factory = {
            (view.parent as? ViewGroup)?.removeView(view)
            view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            view
        },
        modifier = modifier,
    )
}

@Composable
private fun ServicePanel(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .55f)),
    ) {
        Column(Modifier.background(Brush.linearGradient(listOf(
            colors.primary.copy(alpha = .09f), colors.surface, colors.primary.copy(alpha = .025f),
        ))).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun ServiceButton(label: String, fullWidth: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val motion = LocalCampusMotion.current
    val host = LocalView.current
    val tap = {
        if (motion.haptics) host.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        onClick()
    }
    val scale = animateFloatAsState(if (pressed) 1f - .035f * motion.intensity else 1f,
        animationSpec = motion.spec(if (pressed) Response.Press else Response.Control), label = "servicePress")
    val width = if (fullWidth) Modifier.fillMaxWidth() else Modifier
    val modifier = width.heightIn(min = if (fullWidth) 52.dp else 48.dp).graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
    val destructive = label.startsWith("退出") || label.startsWith("清除")
    if (fullWidth && !destructive && !label.startsWith("补全") && !label.contains("获取验证码") && !label.endsWith("重新获取")) {
        Button(tap, modifier = modifier, enabled = enabled, interactionSource = source) {
            Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    } else {
        OutlinedButton(tap, modifier = modifier, enabled = enabled, interactionSource = source,
            colors = ButtonDefaults.outlinedButtonColors(contentColor =
                if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)) {
            Text(label, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ServiceStatus(value: String) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalCampusMotion.current
    val transition = Modifier.animateContentSize(motion.spec(Response.Layout))
    Surface(
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, shape = MaterialTheme.shapes.medium,
        color = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
    ) {
        Row(transition.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(7.dp).background(colors.primary, CircleShape))
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// Recognise only the complete wallet footer emitted by AccountProfile.walletText.
// Failure messages and any future formats stay verbatim in the regular text path.
private val walletSuffix = Regex(
    """(?:^|\n)余额 ¥ (-?[0-9]+\.[0-9]{2})\n(本金 ¥ -?[0-9]+\.[0-9]{2} · 赠送 ¥ -?[0-9]+\.[0-9]{2})$"""
)

@Composable
private fun WalletSummary(value: String, match: MatchResult) {
    val prefix = value.take(match.range.first).trimEnd()
    val amount = match.groupValues[1]
    PublishSummary("scan", TileSummary("¥ $amount", "上次查询余额"))
    val detail = match.groupValues[2]
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (prefix == "已登录") ServiceStatus(prefix)
        else if (prefix.isNotEmpty()) Text(prefix, style = MaterialTheme.typography.bodyMedium)
        HorizontalDivider(color = colors.outlineVariant)
        Text("余额", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum")
            val formatted = "¥ $amount"
            if (maxWidth.value < formatted.length * 24f * LocalDensity.current.fontScale) {
                Text(formatted, style = MaterialTheme.typography.titleLarge, color = colors.primary)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    Text("¥", Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium,
                        color = colors.primary)
                    CampusAnimatedNumber(amount, style = style, color = colors.primary)
                }
            }
        }
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}
