// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Supplies Compose's owners without changing the legacy Page or taking over its back callback. */
internal class ComposeChangelog(
    activity: ChangelogActivity,
    saved: Bundle?,
    installed: String,
    code: Int,
) : ChangelogActivity.Renderer, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val state = SavedStateRegistryController.create(this)
    private val view = ComposeView(activity)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = state.savedStateRegistry

    init {
        state.performAttach()
        state.performRestore(saved?.getBundle(STATE_KEY))
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        if (Build.VERSION.SDK_INT >= 30) activity.window.setDecorFitsSystemWindows(false)
        view.id = R.id.changelog_compose
        // Page may insert a CardLayer between the ComposeView and the window recomposer.
        activity.window.decorView.setViewTreeLifecycleOwner(this)
        activity.window.decorView.setViewTreeSavedStateRegistryOwner(this)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        val entries = AppChangelog.released()
        val current = AppChangelog.current(installed)
        view.setContent {
            val width = LocalConfiguration.current.screenWidthDp
            val density = LocalDensity.current
            val side = remember(width, density) { with(density) { AppUi.side(activity, 14).toDp() } }
            CampusTheme {
                ChangelogScreen(installed, code, entries, current, activity::finish,
                    Modifier.padding(horizontal = side))
            }
        }
    }

    override fun view(): View = view
    override fun start() = registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    override fun resume() = registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    override fun pause() = registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    override fun stop() = registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    override fun destroy() = registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)

    override fun save(state: Bundle) {
        val contents = Bundle()
        this.state.performSave(contents)
        state.putBundle(STATE_KEY, contents)
    }

    private companion object {
        const val STATE_KEY = "campuskit.changelog.compose"
    }
}

@Composable
private fun ChangelogScreen(
    installed: String,
    code: Int,
    entries: Array<AppChangelog.Entry>,
    current: AppChangelog.Entry?,
    onBack: () -> Unit,
    contentPadding: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val text = MaterialTheme.typography
    val backColor = if (ColorUtils.calculateContrast(colors.primary.toArgb(), colors.background.toArgb()) >= 4.5)
        colors.primary else colors.onBackground
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.safeDrawingPadding().then(contentPadding).padding(top = UiTokens.SPACE_8.dp)) {
            TextButton(onClick = onBack, modifier = Modifier.heightIn(min = UiTokens.MIN_TOUCH.dp),
                contentPadding = PaddingValues(horizontal = UiTokens.SPACE_4.dp)) {
                Text("‹ 返回", color = backColor)
            }
            Text("更新日志", Modifier.semantics { heading() }, style = text.headlineMedium)
            Text(if (installed.isEmpty()) "每个正式版本改了什么"
                else "当前安装 $installed" + (if (code > 0) "（$code）" else "") + " · 按版本从新到旧",
                Modifier.padding(bottom = UiTokens.SPACE_12.dp), color = colors.onSurfaceVariant,
                style = text.bodySmall)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = UiTokens.SPACE_16.dp),
                verticalArrangement = Arrangement.spacedBy(UiTokens.SPACE_12.dp),
            ) {
                itemsIndexed(entries, key = { _, entry -> entry.version }) { index, entry ->
                    VersionCard(entry, entry === current, index == 0 || entry === current)
                }
                if (current == null && installed.isNotEmpty() && entries.isNotEmpty()) {
                    item {
                        Text("此版本尚未正式发布，下面是已发布版本中最新的一版（${entries[0].version}）。",
                            color = colors.onSurfaceVariant, style = text.bodySmall)
                    }
                }
                item {
                    Text("更新日志随安装包一起保存，不联网也能看。更早的版本没有留下带日期的发布记录，暂未收录。",
                        color = colors.onSurfaceVariant, style = text.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun VersionCard(entry: AppChangelog.Entry, current: Boolean, initiallyExpanded: Boolean) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val motion = MotionSpec.shouldAnimate(LocalContext.current)
    val duration = MotionSpec.LIST_TOGGLE_DURATION.toInt()
    val angle by animateFloatAsState(if (expanded) 180f else 0f,
        if (motion) tween(duration) else snap(), label = "changelog caret")
    val colors = MaterialTheme.colorScheme
    val text = MaterialTheme.typography
    Surface(shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colors.outline)) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = UiTokens.MIN_TOUCH.dp)
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
                    .padding(UiTokens.SPACE_16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("v${entry.version}", style = text.titleMedium)
                    Text(entry.date, color = colors.onSurfaceVariant, style = text.bodySmall)
                }
                if (current) {
                    Surface(color = colors.primaryContainer, shape = MaterialTheme.shapes.small) {
                        Text("当前版本", Modifier.padding(horizontal = UiTokens.SPACE_8.dp,
                            vertical = UiTokens.SPACE_4.dp), style = text.bodySmall)
                    }
                }
                ChangelogIcon("caret", if (expanded) colors.primary else colors.onSurfaceVariant,
                    Modifier.size(18.dp).rotate(angle))
            }
            AnimatedVisibility(
                visible = expanded,
                enter = if (motion) expandVertically(tween(duration)) else EnterTransition.None,
                exit = if (motion) shrinkVertically(tween(duration)) else ExitTransition.None,
            ) {
                Column(Modifier.padding(start = UiTokens.SPACE_16.dp, end = UiTokens.SPACE_16.dp,
                    bottom = UiTokens.SPACE_16.dp), verticalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp)) {
                    entry.items.forEach { item ->
                        val icon = when (item.kind) {
                            AppChangelog.Kind.ADDED -> "plus"
                            AppChangelog.Kind.IMPROVED -> "torch"
                            AppChangelog.Kind.FIXED -> "check"
                            else -> "info"
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp)) {
                            ChangelogIcon(icon, if (item.kind == AppChangelog.Kind.OTHER)
                                colors.onSurfaceVariant else colors.primary, Modifier.size(16.dp))
                            Text(item.text, style = text.bodyMedium)
                        }
                    }
                    if (entry.known.isNotEmpty()) {
                        Text("仍存在的问题", Modifier.semantics { heading() },
                            style = text.titleMedium)
                        entry.known.forEach { Text("· $it", color = colors.onSurfaceVariant, style = text.bodyMedium) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangelogIcon(name: String, color: Color, modifier: Modifier) {
    AndroidView(
        factory = { context -> ImageView(context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        } },
        modifier = modifier,
        update = { it.setImageDrawable(AppUi.icon(it.context, name, color.toArgb(), 16)) },
    )
}
