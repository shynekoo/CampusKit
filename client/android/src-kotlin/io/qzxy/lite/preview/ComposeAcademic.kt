// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.qzxy.lite.core.EduAcademic
import io.qzxy.lite.core.EduTableColumns

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AcademicScreen(page: AcademicActivity, revision: Int) {
    val controls = remember(revision) { page.controls.toList() }
    val rows = remember(revision) { page.resultRows.toList() }
    val grades = page.showsGrades()
    val loading = page.screenLoading
    K4Screen(if (grades) "成绩查询" else "空教室查询", page,
        page.message, loading, page::reload) {
        item("filters") {
            CampusCard {
                if (controls.isNotEmpty()) {
                    if (grades) {
                        K4Title("查询条件")
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            controls.forEach { control ->
                                Surface(
                                    onClick = { control.action.run() },
                                    enabled = !loading,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            MainCaption(control.label)
                                            Text(control.value, style = MaterialTheme.typography.titleMedium)
                                            if (control.note.isNotBlank()) MainCaption(control.note)
                                        }
                                        MainIcon("down")
                                    }
                                }
                            }
                        }
                    } else {
                        ClassroomFilters(controls, loading)
                    }
                }
                EduAccountActions(page::openAccount, page::openLogin, page::signOut)
                if (!grades) TextButton(onClick = page::openWebQuery) { Text("在教务网页查询") }
            }
        }
        itemsIndexed(rows) { _, row -> CampusCard { K4Value(row.title, row.detail, row.value) } }
    }
}

/** 空教室查询的主条件：周次、星期、节次决定结果，其余是缩小范围的可选项。 */
private val PRIMARY_ROOM_FILTERS = listOf("周次", "星期", "节次")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassroomFilters(controls: List<AcademicActivity.Control>, loading: Boolean) {
    val primary = PRIMARY_ROOM_FILTERS.mapNotNull { name -> controls.firstOrNull { it.label == name } }
    val secondary = controls.filter { it.label !in PRIMARY_ROOM_FILTERS }
    K4Title("查询条件")
    if (primary.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            primary.forEach { control ->
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 84.dp)
                        .clickable(enabled = !loading) { control.action.run() },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(control.label, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            control.value,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                        if (control.note.isNotBlank()) {
                            Text(control.note, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
    if (secondary.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            secondary.forEach { control ->
                Text(
                    control.label + " " + control.value,
                    modifier = Modifier
                        .clickable(enabled = !loading) { control.action.run() }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class CreditRow(val index: Int, val node: EduAcademic.Node, val hasChildren: Boolean)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AcademicStatusScreen(page: AcademicStatusActivity, revision: Int) {
    val report = remember(revision) { page.composeReport }
    var collapsed by rememberSaveable { mutableStateOf(arrayListOf<Int>()) }
    var opened by rememberSaveable { mutableStateOf(arrayListOf<Int>()) }
    val visible = remember(report, collapsed) {
        val nodes = report?.nodes.orEmpty()
        var hiddenBelow: Int? = null
        buildList {
            nodes.forEachIndexed { index, node ->
                val boundary = hiddenBelow
                if (boundary != null && node.depth > boundary) return@forEachIndexed
                hiddenBelow = null
                val hasChildren = nodes.getOrNull(index + 1)?.let { it.depth > node.depth } == true
                add(CreditRow(index, node, hasChildren))
                if (hasChildren && index in collapsed) hiddenBelow = node.depth
            }
        }
    }
    K4Screen("学业情况", page, page.message, page.screenLoading, page::reload) {
        item("account") {
            EduAccountActions(page::openAccount, page::openLogin, page::signOut)
        }
        if (report != null) item("summary") {
            CampusCard {
                K4Title("课程修读情况")
                K4Value("平均学分绩点", "数据来自学校教务系统", report.gpa.ifBlank { "—" })
                report.nodes.firstOrNull { it.depth <= 1 && (it.required.toFloatOrNull() ?: 0f) > 0f }
                    ?.let { CreditProgress(it) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    listOf("计划课程" to report.plan, "通过" to report.passed, "在读" to report.studying,
                        "未修" to report.unread, "未通过" to report.failed, "计划外通过" to report.extra)
                        .forEach { (name, value) -> MainCaption("$name ${value.ifBlank { "—" }}") }
                }
            }
        }
        itemsIndexed(visible, key = { _, row -> "credit-${row.index}" }) { _, row ->
            val node = row.node
            val expanded = if (row.hasChildren) row.index !in collapsed else row.index in opened
            Box(
                Modifier
                    .padding(start = ((node.depth - 1).coerceIn(0, 4) * 10).dp)
                    .animateItem(),
            ) {
                CampusCard {
                    TextButton(onClick = {
                        if (row.hasChildren) {
                            collapsed = if (expanded) ArrayList(collapsed + row.index)
                            else ArrayList(collapsed - row.index)
                        } else {
                            opened = if (expanded) ArrayList(opened - row.index) else ArrayList(opened + row.index)
                            if (!expanded) page.fetchCourses(node)
                        }
                    }) { Text((if (expanded) "▾ " else "▸ ") + node.name) }
                    CreditProgress(node)
                    if (!row.hasChildren) K4Disclosure(expanded) {
                        // Restored expansion may outlive the in-memory course cache.
                        LaunchedEffect(node.id) {
                            if (page.groupCourses(node.id) == null && node.id !in page.courseErrors) {
                                page.fetchCourses(node)
                            }
                        }
                        val data = remember(revision, node.id) { page.groupCourses(node.id) }
                        val error = remember(revision, node.id) { page.courseErrors[node.id] }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            when {
                                page.groupLoading(node.id) -> MainCaption("正在读取课程…")
                                error != null -> {
                                    MainCaption(error)
                                    if (node.id !in page.expiredGroups) {
                                        TextButton(onClick = { page.fetchCourses(node) }) { Text("重试") }
                                    }
                                }
                                data?.isEmpty() == true -> MainCaption("这个课组还没有课程记录。")
                                else -> data.orEmpty().forEach {
                                    HorizontalDivider()
                                    K4Value(it.name, "学分 ${it.credit}", it.score.ifBlank { it.statusLabel() })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditProgress(node: EduAcademic.Node) {
    if (node.earned.isBlank() && node.required.isBlank()) return
    MainCaption("已获 ${node.earned.ifBlank { "—" }} · 要求 ${node.required.ifBlank { "—" }} 学分")
    val required = node.required.toFloatOrNull()
    val earned = node.earned.toFloatOrNull()
    if (required != null && earned != null && required > 0f && earned.isFinite()) {
        LinearProgressIndicator(progress = { (earned / required).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun EduResultScreen(page: EduResultActivity) {
    val result = page.resultPage
    K4Screen(result?.title?.ifBlank { "教务查询结果" } ?: "教务查询结果",
        page, if (result == null) page.resultError.orEmpty().ifBlank { "没有读到表格" }
        else EduResultActivity.host(result.url)) {
        if (result == null) item {
            MainCaption("请在教务页面进入查询结果，再点「读取本页」。")
        } else if (result.tables.isEmpty()) item {
            MainCaption("没有可显示的表格。")
        } else result.tables.forEachIndexed { tableIndex, table ->
            val columns = EduTableColumns.grade(table.headers)
            val grades = EduTableColumns.usable(columns)
            item("table-$tableIndex") {
                K4Title(table.caption.ifBlank { if (grades) "成绩（${table.rows.size} 门）" else "查询结果（${table.rows.size} 行）" })
            }
            itemsIndexed(if (grades) table.rows else table.rows.take(200)) { _, row ->
                CampusCard {
                    if (grades) K4Value(EduResultActivity.cell(row, columns[EduTableColumns.NAME]),
                        page.details(row, columns), EduResultActivity.cell(row, columns[EduTableColumns.SCORE]))
                    row.forEachIndexed { index, cell ->
                        if (grades && index == columns[EduTableColumns.SCORE]) {
                            table.headers.getOrNull(index)?.takeIf { it.isNotBlank() }?.let { MainCaption(it) }
                        }
                        if (grades && index in columns) return@forEachIndexed
                        if (!cell.isNullOrBlank()) {
                            val label = table.headers.getOrNull(index).orEmpty()
                            if (label.isNotBlank()) MainCaption(label)
                            Text(cell)
                        }
                    }
                }
            }
            if (!grades && table.rows.size > 200) item("limit-$tableIndex") {
                MainCaption("仅显示前 200 行，共 ${table.rows.size} 行。")
            }
        }
    }
}
