// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 使用统计汇总页：今日 / 昨日活跃安装实例、近 7 日趋势、WAU/MAU、版本分布。
 *
 * <p>页面不采样、不上报，只读一次 summary；令牌由使用者在本机填写，保存在应用私有偏好里，
 * 换版本覆盖安装不会丢。入口是账号页版本号上的隐藏手势（见 [StatsGate]），不在任何菜单里露出；
 * 没有令牌时只剩令牌输入框，看不到数字。</p>
 */
internal object ComposeStatistics {
    @JvmStatic
    fun create(page: StatisticsActivity, saved: android.os.Bundle?): SettingsPage.Renderer =
        CampusComposeRenderer(page, saved, R.id.settings_compose, "campuskit.statistics.compose") { revision ->
            CampusTheme(revision) { StatisticsScreen(page, revision) }
        }
}

@Composable
internal fun StatisticsScreen(page: StatisticsActivity, revision: Int) {
    var token by remember(revision) { mutableStateOf(page.storedToken()) }
    var draft by remember(revision) { mutableStateOf(token) }
    var report by remember(revision) { mutableStateOf<StatsSummary.Report?>(null) }
    var error by remember(revision) { mutableStateOf("") }
    var loading by remember(revision) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(token, attempt) {
        if (token.isEmpty()) return@LaunchedEffect
        loading = true
        error = ""
        val outcome = withContext(Dispatchers.IO) { runCatching { StatsSummary.fetch(token) } }
        outcome.onSuccess { report = it }.onFailure { error = it.message ?: "读取失败" }
        loading = false
    }

    SettingsScreen("使用统计", "本机只读 · 北京时间", page::finish) {
        if (token.isEmpty()) {
            Section("只读令牌") {
                Column(Modifier.padding(UiTokens.SPACE_16.dp),
                    verticalArrangement = Arrangement.spacedBy(UiTokens.SPACE_12.dp)) {
                    Text("用云端的只读令牌读取汇总；令牌只存本机，不写进安装包。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("64 位十六进制令牌") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            if (StatsSummary.valid(draft)) {
                                page.saveToken(draft.trim())
                                token = draft.trim()
                            } else {
                                error = "令牌必须是 64 位小写十六进制"
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = UiTokens.MIN_TOUCH.dp),
                    ) { Text("保存并读取") }
                    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            return@SettingsScreen
        }

        val data = report
        if (data == null) {
            Section("汇总") {
                Column(Modifier.padding(UiTokens.SPACE_16.dp),
                    verticalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp)) {
                    Text(if (loading) "正在读取…" else "还没有数据",
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp)) {
                        TextButton({ attempt++ }, Modifier.heightIn(min = UiTokens.MIN_TOUCH.dp)) { Text("重试") }
                        TextButton({
                            page.clearToken(); token = ""; draft = ""; error = ""
                        }, Modifier.heightIn(min = UiTokens.MIN_TOUCH.dp)) { Text("更换令牌") }
                    }
                }
            }
            return@SettingsScreen
        }

        Section("活跃安装实例") {
            Row(Modifier.fillMaxWidth().padding(UiTokens.SPACE_16.dp),
                horizontalArrangement = Arrangement.spacedBy(UiTokens.SPACE_16.dp)) {
                Figure("今日", data.today.active)
                Figure("昨日", data.yesterday.active)
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(UiTokens.SPACE_16.dp),
                horizontalArrangement = Arrangement.spacedBy(UiTokens.SPACE_16.dp)) {
                Metric("今日启动", data.today.starts.toString())
                Metric("今日新增", data.today.newInstalls.toString())
            }
        }

        Section("近 7 日") {
            val days = data.trend.takeLast(7)
            val peak = maxOf(1, days.maxOfOrNull { it.active } ?: 1)
            var selected by remember(days) { mutableIntStateOf(days.lastIndex) }
            val colors = MaterialTheme.colorScheme
            val motion = MotionSpec.shouldAnimate(LocalContext.current)
            var entered by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { entered = true }
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                val day = days.getOrNull(selected)
                Text(if (day == null) "暂无活跃数据" else "${day.date}  ·  活跃 ${day.active}",
                    style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom) {
                    days.forEachIndexed { index, point ->
                        val fraction = (point.active.toFloat() / peak).coerceIn(0f, 1f)
                        val height by animateFloatAsState(if (entered) fraction else 0f,
                            spring(dampingRatio = 1f, stiffness = 180f), label = "daily active")
                        Column(Modifier.weight(1f).clickable { selected = index }
                            .semantics { contentDescription = "${point.date}，活跃 ${point.active}" }
                            .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.fillMaxWidth(.7f).height((3 + 80 * if (motion) height else fraction).dp)
                                .background(colors.primary.copy(alpha = if (selected == index) 1f else .24f),
                                    RoundedCornerShape(10.dp)))
                            Text(point.date.takeLast(2), style = MaterialTheme.typography.bodySmall,
                                color = if (selected == index) colors.primary else colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        Section("周期与累计") {
            Column(Modifier.padding(UiTokens.SPACE_16.dp),
                verticalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UiTokens.SPACE_16.dp)) {
                    Metric("WAU", data.wau.toString())
                    Metric("MAU", data.mau.toString())
                }
                Text("累计参与安装实例 ${data.totalInstalls}（重新安装可能产生新实例，不等于人数）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("渠道：正式 ${data.stable} · 预览 ${data.beta}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (data.versions.isNotEmpty()) {
            Section("版本分布（近 30 日活跃）") {
                data.versions.take(8).forEachIndexed { index, version ->
                    if (index > 0) HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(horizontal = UiTokens.SPACE_16.dp,
                        vertical = UiTokens.SPACE_8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("${version.versionName}（${version.versionCode}）",
                            style = MaterialTheme.typography.bodyMedium)
                        Text(version.installs.toString(), style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        Surface(Modifier.fillMaxWidth().liquidGlass(MaterialTheme.shapes.medium), shape = MaterialTheme.shapes.medium,
            color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.padding(UiTokens.SPACE_16.dp),
                verticalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp)) {
                Text("更新于 ${stamp(data.updatedAt)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(UiTokens.SPACE_8.dp)) {
                    TextButton({ attempt++ }, Modifier.heightIn(min = UiTokens.MIN_TOUCH.dp),
                        enabled = !loading) { Text(if (loading) "读取中…" else "刷新") }
                    TextButton({
                        page.clearToken(); token = ""; draft = ""; report = null; error = ""
                    }, Modifier.heightIn(min = UiTokens.MIN_TOUCH.dp)) { Text("更换令牌") }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Figure(label: String, value: Int) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.toString(), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RowScope.Metric(label: String, value: String) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

private fun stamp(millis: Long): String =
    if (millis <= 0) "—" else SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(millis))
