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
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.unit.sp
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
    val items = remember(root, refresh) { snapshot(root, refresh).children }
    val stackedHeader = page is AccountInfoActivity || page is AccountActivity ||
        page is LifeLoginActivity || page is ScanActivity
    val scanActions = (page as? ScanActivity)?.k5ScanActions()
    val devicePresentation = page is AccountInfoActivity || page is ScanActivity ||
        page is LifeDeviceActivity || page is QzxyAlipayActivity
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().weight(1f)) {
                Row(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = if (stackedHeader) 14.dp else 10.dp)
                        .padding(top = if (stackedHeader) 8.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (stackedHeader) {
                        TextButton(onClick = page::onBackPressed,
                            contentPadding = PaddingValues(start = 2.dp, end = 12.dp),
                        ) { Text("‹ 返回", fontSize = 15.sp) }
                        Spacer(Modifier.weight(1f))
                    } else {
                        TextButton(onClick = page::onBackPressed) { Text("返回") }
                        Text(title, Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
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
                if (stackedHeader) {
                    Text(title, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                        .semantics { heading() },
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp, fontWeight = FontWeight.Bold))
                }
                key(root) {
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                        val top = if (devicePresentation && maxHeight >= 480.dp) 40.dp else 16.dp
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 16.dp, top = top, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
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
    val visible = remember(item, revision) { view.visibility == View.VISIBLE }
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
                CampusCard { components() }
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
                if (topLevel) Button(onClick = { action() }, modifier = Modifier.fillMaxWidth(), enabled = enabled) {
                    Text(label)
                } else OutlinedButton(onClick = { action() }, enabled = enabled) { Text(label) }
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
                val large = view.textSize / view.resources.displayMetrics.scaledDensity >= 18f
                val style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
                if (view.isTextSelectable) {
                    Surface(
                        Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        SelectionContainer(Modifier.padding(12.dp)) {
                            Text(value, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = style)
                        }
                    }
                } else Text(value, style = style)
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
