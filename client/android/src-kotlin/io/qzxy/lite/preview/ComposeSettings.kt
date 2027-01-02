// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.content.Intent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.qzxy.lite.core.UpdateSources
import io.qzxy.lite.preview.jump.JumpScreen
import io.qzxy.lite.preview.jump.EXTRA_JUMP_GAME

internal object ComposeSettings {
    @JvmStatic
    fun create(page: SettingsPage, saved: Bundle?): SettingsPage.Renderer =
        CampusComposeRenderer(page, saved, R.id.settings_compose, "campuskit.settings.compose") { revision ->
            CampusTheme(revision) {
                when (page) {
                    is MoreActivity -> {
                        if (page.intent.getBooleanExtra(EXTRA_JUMP_GAME, false)) {
                            val preview = page.packageName == "io.qzxy.lite.statstest" &&
                                page.intent.getBooleanExtra("campuskit.jump.platform_preview", false)
                            JumpScreen(page, platformPreview = preview)
                        }
                        else MoreScreen(page)
                    }
                    is AppearanceActivity -> AppearanceScreen(page, revision)
                    is PrivacyActivity -> PrivacyScreen(page, revision)
                    is NoticeActivity -> SettingsScreen("使用公告", "个人开发的第三方客户端", page::finish) {
                        LegalSections(LegalText.NOTICE)
                    }
                    is StatisticsActivity -> StatisticsScreen(page, revision)
                }
            }
        }
}

@Composable
internal fun SettingsScreen(
    title: String,
    subtitle: String,
    back: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val collapsed by remember { derivedStateOf { scroll.value > 90 } }
    val motion = LocalCampusMotion.current
    val header by animateFloatAsState(if (collapsed) 1f else 0f, motion.spec(), label = "collapse")
    Box(Modifier.fillMaxSize().liquidBackdrop()) {
        Column(Modifier.fillMaxWidth().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 600.dp).fillMaxWidth()
                .background(colors.surface.copy(alpha = header * if (motion.glass) .83f else 1f))
                .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = back, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("‹ 返回")
                }
                if (collapsed) Text(title, Modifier.graphicsLayer { alpha = header }
                    .clickable { scope.launch { scroll.animateScrollTo(0) } }.padding(12.dp),
                    style = MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text(subtitle, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant)
                }
                content()
                Box(Modifier.size(UiTokens.SPACE_8.dp))
            }
        }
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp)) {
        Text(title, Modifier.padding(horizontal = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
        Surface(Modifier.fillMaxWidth().liquidGlass(CampusContour(22)), shape = CampusContour(22),
            color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
            Column { content() }
        }
    }
}

@Composable
private fun RowIcon(name: String) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(34.dp).background(colors.surfaceVariant, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center) {
        AndroidView(factory = { ImageView(it).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        } }, modifier = Modifier.size(20.dp),
            update = { it.setImageDrawable(AppUi.icon(it.context, name, colors.primary.toArgb(), 20)) })
    }
}

@Composable
private fun LinkRow(icon: String, title: String, summary: String, action: () -> Unit) {
    val anchor = remember { CampusAnchor() }
    val source = remember { MutableInteractionSource() }
    val held by source.collectIsPressedAsState()
    val motion = LocalCampusMotion.current
    val view = LocalView.current
    val scale by animateFloatAsState(if (held) 1f - .025f * motion.intensity else 1f,
        motion.spec(Response.Press), label = "press")
    SettingsRow(icon, title, summary, Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (held) .055f else 0f))
        .then(anchor.modifier).clickable(source, indication = null, role = Role.Button, onClick = {
            if (motion.haptics) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            anchor.open(when (title) {
                "更新日志" -> "changelog"
                "数据与隐私" -> "privacy"
                "诊断日志" -> "diag"
                else -> ""
            }, action)
        })) {
        Text("›", Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(icon: String, title: String, summary: String, checked: Boolean, action: (Boolean) -> Unit) {
    val view = LocalView.current
    val haptics = LocalCampusMotion.current.haptics
    SettingsRow(icon, title, summary, Modifier.toggleable(checked, role = Role.Switch, onValueChange = {
        if (haptics) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        action(it)
    })) {
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsRow(
    icon: String,
    title: String,
    summary: String,
    interaction: Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).then(interaction)
        .padding(horizontal = UiTokens.SPACE_16.dp, vertical = UiTokens.SPACE_8.dp),
        horizontalArrangement = Arrangement.spacedBy(UiTokens.SPACE_12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RowIcon(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
private fun MoreScreen(page: MoreActivity) {
    var revision by remember { mutableIntStateOf(0) }
    val changed: () -> Unit = { revision++ }
    val source = remember(revision) {
        MoreActivity.sourceCaption(UpdateSources.indexOf(UpdateCheck.source(page)))
    }
    val beta = remember(revision) { UpdateCheck.betaEnabled(page) }
    SettingsScreen("更多", "科信小助手 ${AppUi.version(page)}", page::finish) {
        Section("版本与更新") {
            LinkRow("refresh", "更新日志", "查看版本更新与历史记录") {
                page.startActivity(Intent(page, ChangelogActivity::class.java))
            }
            HorizontalDivider()
            LinkRow("globe", "更新渠道", source) { page.chooseSource(changed) }
            HorizontalDivider()
            SwitchRow("beaker", "接收预览版更新", "提前体验新功能，可能存在不稳定情况", beta) { enabled ->
                page.changePreview(enabled, changed, {})
            }
        }
        Section("隐私与诊断") {
            LinkRow("info", "数据与隐私", "了解本机数据与清除选项", page::openPrivacy)
            if (BuildFlags.DIAG_BASIC || BuildFlags.DIAGNOSTICS) {
                HorizontalDivider()
                LinkRow("today", "诊断日志", "遇到问题时记录，可导出给开发者") {
                    page.startActivity(Intent(page, DiagActivity::class.java))
                }
            }
        }
        Section("关于项目") {
            LinkRow("globe", "本项目 GitHub 仓库", "github.com/shynekoo/CampusKit", page::openRepository)
            HorizontalDivider()
            LinkRow("score", "开源许可", "MPL-2.0", page::showLicence)
        }
    }
}

@Composable
private fun AppearanceScreen(page: AppearanceActivity, revision: Int) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    SettingsScreen("外观与主题", "只影响这台手机上的显示", page::finish) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("应用主题", "课表外观").forEachIndexed { index, label ->
                val colors = MaterialTheme.colorScheme
                val motion = MotionSpec.shouldAnimate(LocalContext.current)
                val fill by animateColorAsState(if (tab == index) colors.primaryContainer else colors.surface,
                    if (motion) tween(MotionSpec.LIST_TOGGLE_DURATION.toInt()) else snap(), label = "settings tab")
                Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.medium, color = fill,
                    border = BorderStroke(1.dp, colors.outline)) {
                    Box(Modifier.selectable(tab == index, role = Role.Tab, onClick = { tab = index })
                        .heightIn(min = UiTokens.MIN_TOUCH.dp).padding(8.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = colors.onSurface)
                    }
                }
            }
        }
        if (tab == 1) {
            key(revision) { AndroidView(factory = { page.scheduleSettings() }, modifier = Modifier.fillMaxWidth()) }
        } else {
            val mode = remember(revision) { Theme.mode() }
            val accent = remember(revision) { Theme.accentChoice() }
            val slide = remember(revision) { Theme.slide() }
            val floatingBottomBar = remember(revision) { Theme.floatingBottomBar() }
            Section("明暗模式") {
                Column(Modifier.selectableGroup()) {
                    listOf(Theme.AUTO to "跟随系统", Theme.LIGHT to "浅色", Theme.DARK to "深色")
                        .forEach { (option, label) ->
                            Row(Modifier.fillMaxWidth().heightIn(min = UiTokens.MIN_TOUCH.dp)
                                .selectable(mode == option, role = Role.RadioButton, onClick = { page.setAppMode(option) })
                                .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                RadioButton(selected = mode == option, onClick = null)
                                Text(label)
                            }
                        }
                }
            }
            Section("主题色") {
                LinkRow("theme", "选择颜色",
                    if (accent == 0) "默认 #0964D9" else String.format("#%06X", accent and 0xffffff),
                    page::pickAccent)
                if (accent != 0) TextButton(page::resetAppAccent) { Text("恢复默认主题色") }
            }
            Section("底栏样式") {
                Column(Modifier.selectableGroup()) {
                    listOf(false to "贴底", true to "悬浮玻璃").forEach { (floating, label) ->
                        val selected = floating == floatingBottomBar
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = UiTokens.MIN_TOUCH.dp)
                                .selectable(selected, role = Role.RadioButton, onClick = { page.setFloatingBottomBar(floating) })
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(label)
                        }
                    }
                }
            }
            val prefs = LocalCampusMotion.current
            val store = page.motionStore()
            Section("材质与动效") {
                SwitchRow("theme", "液态玻璃", "在支持的设备上让悬浮底栏透出背景", prefs.glass) {
                    store.edit().putBoolean("glass", it).apply()
                }
                SwitchRow("info", "触觉反馈", "点按、导航切换与首页编辑", prefs.haptics) {
                    store.edit().putBoolean("haptics", it).apply()
                }
                SwitchRow("today", "减弱动态效果", "减少位移、缩放与数字滚动", store.getBoolean("reduce", false)) {
                    store.edit().putBoolean("reduce", it).apply()
                }
                MotionSlider("动画速度", prefs.speed, .7f..1.4f) { store.edit().putFloat("speed", it).apply() }
                MotionSlider("动画强度", prefs.strength, .3f..1.5f) { store.edit().putFloat("strength", it).apply() }
            }
            Section("交互") {
                SwitchRow("info", "返回手势动画", "系统支持时跟手缩成卡片", slide, page::setBackAnimation)
            }
        }
    }
}

@Composable
private fun LegalSections(sections: Array<out Array<out String>>) {
    sections.forEach { section ->
        val heading = section.firstOrNull().orEmpty()
        if (heading.isEmpty()) LegalParagraphs(section.asList())
        else Section(heading) {
            Column(Modifier.padding(UiTokens.SPACE_16.dp)) { LegalParagraphs(section.drop(1)) }
        }
    }
}

@Composable
private fun LegalParagraphs(lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp)) {
        lines.filter { !it.isNullOrBlank() }.forEach { line ->
            when {
                line.startsWith("#") -> Text(line.drop(1), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium)
                else -> Text(if (line.startsWith("- ")) "•  ${line.drop(2)}" else line,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 22.sp))
            }
        }
    }
}

@Composable
private fun PrivacyScreen(page: PrivacyActivity, revision: Int) {
    val busy = remember(revision) { page.isClearing() }
    val status = remember(revision) { page.clearingStatus() }
    SettingsScreen("数据与隐私", "本机存了什么、发到哪里、怎么删", page::finish) {
        LegalSections(LegalText.PRIVACY)
        Section("清除本机数据") {
            Column(Modifier.padding(UiTokens.SPACE_16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(PrivacyActivity.CLEARING_EXPLANATION)
                OutlinedButton({ page.confirm(false) }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    enabled = !busy) { Text("清除登录状态", color = MaterialTheme.colorScheme.onSurface) }
                OutlinedButton({ page.confirm(true) }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    enabled = !busy) { Text("清除全部本机数据", color = MaterialTheme.colorScheme.onSurface) }
                if (status.isNotEmpty()) Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        Section("使用公告") {
            LinkRow("info", "阅读使用公告", "随时查看完整公告") {
                page.startActivity(Intent(page, NoticeActivity::class.java))
            }
        }
    }
}

@Composable
private fun MotionSlider(name: String, saved: Float, range: ClosedFloatingPointRange<Float>, save: (Float) -> Unit) {
    var value by remember(saved) { mutableFloatStateOf(saved) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            CampusAnimatedNumber("${kotlin.math.round(value * 100).toInt()}%",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value, { value = it }, valueRange = range, enabled = !LocalCampusMotion.current.reduced,
            onValueChangeFinished = { save(value) })
    }
}
