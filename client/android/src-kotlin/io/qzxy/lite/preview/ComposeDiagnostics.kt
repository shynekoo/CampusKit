// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.qzxy.lite.core.DiagCatalog
import io.qzxy.lite.core.DiagEvent

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiagnosticScreen(page: DiagActivity, revision: Int) {
    val entries = remember(revision) { page.filtered.takeLast(page.shown) }
    val hidden = remember(revision) { page.filtered.size - entries.size }
    val running = remember(revision) { Diag.enabled() }
    val size = remember(revision) { DiagActivity.kilobytes(Diag.bytes()) }
    K4Screen("诊断日志", page, extra = {
        TextButton(onClick = page::openReport) { Text("故障报告") }
    }) {
        item("recording") {
            CampusCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(
                        if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) { K4Title(if (running) "正在记录" else "记录已暂停") }
                    Switch(running, page::changeRecording,
                        Modifier.semantics { contentDescription = "诊断记录" })
                }
                MainCaption("日志大小 · $size")
                MainCaption("日志保存在本机。分享前请检查设备环境和错误信息。")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = page::copyLogs) { Text("复制日志") }
                    TextButton(onClick = page::exportFile) { Text("导出文件") }
                    TextButton(onClick = page::confirmClear) {
                        Text("清空", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        item("filters") {
            CampusCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { K4Title("筛选记录") }
                    if (page.levelFilter != 0 || !page.moduleFilter.isNullOrEmpty()) {
                        TextButton(onClick = {
                            if (page.levelFilter != 0) page.selectLevel(0)
                            if (!page.moduleFilter.isNullOrEmpty()) page.selectModule(null)
                        }) { Text("重置") }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("全部等级" to 0, "错误" to DiagEvent.ERROR, "警告" to DiagEvent.WARN, "信息" to DiagEvent.INFO)
                        .forEach { (label, value) ->
                            FilterChip(page.levelFilter == value, { page.selectLevel(value) }, { Text(label) })
                        }
                }
                ModuleChoice(
                    page.moduleFilter.orEmpty(),
                    listOf("" to "全部模块") + DiagCatalog.MODULES.map { it to DiagCatalog.module(it) },
                ) { page.selectModule(it.ifEmpty { null }) }
                MainCaption("显示 ${page.filtered.size} 条 · 共 ${page.totalRecords} 条")
            }
        }
        if (hidden > 0) item("earlier") {
            OutlinedButton(onClick = page::showEarlier, Modifier.fillMaxWidth()) { Text("显示更早的记录") }
        }
        if (entries.isEmpty()) item("empty") {
            MainCaption(when {
                page.totalRecords > 0 -> "当前筛选条件下没有记录。"
                running -> "还没有记录。复现问题后再查看。"
                else -> "遇到问题时可开启记录，复现后回到这里。"
            })
        }
        itemsIndexed(entries, key = { index, _ -> hidden + index }) { _, entry -> DiagnosticCard(page, entry) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagnosticCard(page: DiagActivity, entry: Diag.Entry) {
    var expanded by remember(entry.event.line) { mutableStateOf(false) }
    val event = entry.event
    CampusCard {
        val colors = MaterialTheme.colorScheme
        val accent = when {
            event.atLeast(DiagEvent.ERROR) -> colors.error
            event.atLeast(DiagEvent.WARN) -> colors.tertiary
            else -> colors.primary
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(DiagEvent.name(event.level),
                Modifier.background(accent.copy(alpha = .10f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium, color = accent)
            Text("${DiagCatalog.module(event.module)} · ${event.time}",
                Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant)
        }
        Text(DiagCatalog.summary(event), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起详情" else "查看详情") }
        K4Disclosure(expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val details = remember(entry) {
                    buildString {
                        append(event.line)
                        event.fields().forEach { (key, value) -> append("\n$key = $value") }
                        if (entry.detail().isNotEmpty()) append("\n").append(entry.detail())
                    }
                }
                SelectionContainer {
                    Text(details, Modifier.fillMaxWidth()
                        .background(colors.onSurface.copy(alpha = .05f), RoundedCornerShape(16.dp))
                        .padding(12.dp), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
                if (event.atLeast(DiagEvent.ERROR)) MainCaption(page.stageOf(event))
                TextButton(onClick = { page.copyEntry(entry) }) { Text("复制这一条") }
            }
        }
    }
}

@Composable
internal fun DiagnosticReportScreen(page: DiagReportActivity, revision: Int) {
    val selected = remember(revision) { page.module }
    val draft = remember(revision) { page.draftDescription }
    K4Screen("故障报告", page) {
        item("description") {
            CampusCard {
                K4Title("问题描述")
                ModuleChoice(selected, DiagReportActivity.MODULES.map { it[0] to it[1] }, page::selectModule)
                OutlinedTextField(
                    draft, page::changeDescription, Modifier.fillMaxWidth(),
                    label = { Text("当时是什么情况") },
                    placeholder = { Text("例如：自动导入提示网络超时") },
                    minLines = 4, maxLines = 8, shape = RoundedCornerShape(16.dp),
                )
            }
        }
        item("sharing") {
            CampusCard {
                K4Title("分享前请检查")
                MainCaption("报告包含应用版本、系统版本、设备型号、所选模块、问题描述、最近 ${DiagReportActivity.MAX_RECORDS} 条脱敏记录和最近一次异常。")
                MainCaption("请勿在问题描述中填写个人信息。报告由你自行复制或导出。")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = page::copyReport, modifier = Modifier.weight(1f)) { Text("复制报告") }
                    Button(onClick = page::export, modifier = Modifier.weight(1f)) { Text("导出报告") }
                }
            }
        }
    }
}

@Composable
private fun ModuleChoice(selected: String, options: List<Pair<String, String>>, select: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text("模块 · " + options.firstOrNull { it.first == selected }?.second.orEmpty())
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (key, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    expanded = false
                    select(key)
                })
            }
        }
    }
}
