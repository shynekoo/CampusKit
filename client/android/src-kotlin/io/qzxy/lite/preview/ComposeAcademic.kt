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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun AcademicScreen(page: AcademicActivity, revision: Int) {
    val controls = remember(revision) { page.controls.toList() }
    val rows = remember(revision) { page.resultRows.toList() }
    val grades = page.showsGrades()
    val loading = page.screenLoading
    val scores = remember(rows, grades) {
        if (grades) rows.mapNotNull { it.value.score100() } else emptyList()
    }
    if (grades && !loading) PublishScores(scores)
    var selected by remember(rows) { mutableIntStateOf(-1) }
    rows.getOrNull(selected)?.let { row ->
        ModalBottomSheet(onDismissRequest = { selected = -1 }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(row.title, style = MaterialTheme.typography.headlineSmall)
                CampusAnimatedNumber(row.value.ifBlank { "—" }, style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary)
                if (row.detail.isNotBlank()) Text(row.detail)
                FilledTonalButton(onClick = { selected = -1; page.openWebQuery() },
                    modifier = Modifier.fillMaxWidth()) { Text("在教务网页查看分项成绩") }
            }
        }
    }
    var search by remember(rows) { mutableStateOf("") }
    var range by remember(rows) { mutableIntStateOf(-1) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    val matches = remember(rows, search, range, sort) {
        val found = rows.withIndex().filter { (_, row) ->
            (range == -1 || row.value.score100()?.scoreBucket() == range) &&
                (row.title.contains(search.trim(), true) || row.detail.contains(search.trim(), true))
        }
        when (sort) {
            1 -> found.sortedByDescending { it.value.value.score100() }
            2 -> found.sortedBy { it.value.value.score100() ?: Double.POSITIVE_INFINITY }
            else -> found
        }
    }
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
                TextButton(onClick = page::openWebQuery) { Text("在教务网页查询") }
            }
        }
        if (!loading && rows.isNotEmpty()) {
            if (scores.isNotEmpty()) item("distribution") {
                CampusCard { GradeDistribution(scores, range) { range = it } }
            }
            item("search") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search, onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        label = { Text(if (grades) "搜索课程" else "搜索教学楼、教室或座位数") },
                        trailingIcon = {
                            if (search.isNotEmpty()) TextButton(onClick = { search = "" }) { Text("清除") }
                        },
                    )
                    if (scores.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("原顺序", "高分优先", "低分优先").forEachIndexed { i, title ->
                            FilterChip(sort == i, onClick = { sort = i }, label = { Text(title) })
                        }
                    }
                    if (range >= 0) TextButton(onClick = { range = -1 }) {
                        Text("清除分段筛选 · ${scoreLabels[range]}")
                    }
                    if (matches.isEmpty()) MainCaption("没有匹配的结果，请调整筛选条件。")
                    else MainCaption(if (grades) "共 ${matches.size} 门课程" else "共 ${matches.size} 间空教室")
                }
            }
            itemsIndexed(matches, key = { _, entry -> "result-${entry.index}" }) { _, entry ->
                val row = entry.value
                Box(Modifier.animateItem().clickable(enabled = grades) { selected = entry.index }) {
                    CampusCard {
                        K4Value(row.title, row.detail, if (grades) row.value.ifBlank { "—" } else "空闲")
                        if (grades) row.value.score100()?.let { score ->
                            val progress = AcademicProgress((score / 100).toFloat())
                            LinearProgressIndicator(progress = { progress.value.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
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
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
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
                FilledTonalButton(
                    onClick = { control.action.run() }, enabled = !loading,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(control.label + " " + control.value, modifier = Modifier.weight(1f, fill = false))
                    MainIcon("down")
                }
            }
        }
    }
}

private data class CreditRow(val index: Int, val node: EduAcademic.Node, val hasChildren: Boolean)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AcademicStatusScreen(page: AcademicStatusActivity, revision: Int) {
    val report = remember(revision) { page.composeReport }
    PublishSummary("check", report?.let { TileSummary("GPA ${it.gpa.ifBlank { "—" }}", "最近查询 · 通过 ${it.passed} 门") })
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
                val group = report.nodes.firstOrNull { it.depth == 1 && (it.required.toFloatOrNull() ?: 0f) > 0f }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        MainCaption("平均学分绩点 · GPA")
                        CampusAnimatedNumber(report.gpa.ifBlank { "—" },
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary)
                    }
                    group?.let { node ->
                        val earned = node.earned.toFloatOrNull()
                        val required = node.required.toFloatOrNull()
                        if (earned != null && earned.isFinite() && required != null && required.isFinite()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                AcademicRing((earned / required).coerceIn(0f, 1f))
                                MainCaption("学分完成度")
                            }
                        }
                    }
                }
                group?.let { node ->
                    MainCaption("${node.name} · 已获 ${node.earned.ifBlank { "—" }} / ${node.required} 学分")
                }
                HorizontalDivider()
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
                    .padding(start = ((node.depth - 1).coerceIn(0, 4) * 16).dp)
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
                                else -> {
                                    CourseTrend(data.orEmpty())
                                    data.orEmpty().forEach {
                                        HorizontalDivider()
                                        val detail = listOf(it.kind, it.year, it.term,
                                            it.credit.takeIf(String::isNotBlank)?.let { v -> "学分 $v" },
                                            it.point.takeIf(String::isNotBlank)?.let { v -> "绩点 $v" })
                                            .filterNotNull().filter(String::isNotBlank).joinToString(" · ")
                                        K4Value(it.name, detail, it.score.ifBlank { it.statusLabel() })
                                    }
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
        val progress = AcademicProgress((earned / required).coerceIn(0f, 1f))
        LinearProgressIndicator(progress = { progress.value.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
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
            itemsIndexed(if (grades) table.rows else table.rows.take(200),
                key = { i, _ -> "table-$tableIndex-row-$i" }) { _, row ->
                CampusCard {
                    val extras = row.indices.any { it !in columns && !row[it].isNullOrBlank() }
                    var expanded by rememberSaveable { mutableStateOf(false) }
                    if (grades) {
                        K4Value(EduResultActivity.cell(row, columns[EduTableColumns.NAME]),
                            page.details(row, columns), EduResultActivity.cell(row, columns[EduTableColumns.SCORE]))
                        table.headers.getOrNull(columns[EduTableColumns.SCORE])
                            ?.takeIf { it.isNotBlank() }?.let { MainCaption(it) }
                        if (extras) TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "收起明细" else "查看成绩明细")
                        }
                    }
                    K4Disclosure(!grades || expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEachIndexed { index, cell ->
                                if (grades && index in columns) return@forEachIndexed
                                if (!cell.isNullOrBlank()) {
                                    val label = table.headers.getOrNull(index).orEmpty()
                                    if (label.isNotBlank()) MainCaption(label)
                                    Text(cell)
                                }
                            }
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
