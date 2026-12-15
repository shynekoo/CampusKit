// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.qzxy.lite.core.EduEvaluation
import io.qzxy.lite.core.EduEvaluationForm

private val evaluationFilters = listOf(
    "全部" to null,
    "未评" to EduEvaluation.UNEVALUATED,
    "暂存" to EduEvaluation.SAVED,
    "已评" to EduEvaluation.SUBMITTED,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EvaluationScreen(page: EvaluationActivity, revision: Int) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var limit by rememberSaveable { mutableIntStateOf(24) }
    val report = remember(revision) { page.report }
    val counts = remember(revision) { page.summary }
    val ordered = remember(report) {
        listOf(EduEvaluation.UNEVALUATED, EduEvaluation.SAVED, EduEvaluation.SUBMITTED, EduEvaluation.UNKNOWN)
            .flatMap { report?.withState(it).orEmpty() }
    }
    val filtered = remember(ordered, filter) {
        val state = evaluationFilters[filter].second
        if (state == null) ordered else ordered.filter { it.state == state }
    }
    K4Screen("学生评价", page, page.message, page.screenLoading, page::reload) {
        item("account") { EduAccountActions(page::openAccount, page::openLogin, page::signOut) }
        if (ordered.isNotEmpty()) {
            item("filters") {
                CampusCard {
                    val submitted = ordered.count { it.done() }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            K4Title("评价进度")
                            CampusAnimatedNumber("$submitted / ${ordered.size}", style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary)
                            MainCaption("已提交 · 暂存后仍可修改")
                        }
                        AcademicRing(submitted.toFloat() / ordered.size)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        evaluationFilters.forEachIndexed { index, (label, state) ->
                            val count = if (state == null) ordered.size else ordered.count { it.state == state }
                            FilterChip(filter == index, onClick = { filter = index; limit = 24 },
                                label = { Text("$label $count") })
                        }
                    }
                    counts?.note?.takeIf { it.isNotBlank() }?.let { MainCaption(it) }
                }
            }
            if (filtered.isEmpty()) item("empty") { MainCaption("这个状态下没有课程。") }
            itemsIndexed(filtered.take(limit), key = { index, _ -> "eval-$filter-$index" }) { _, item ->
                Box(Modifier.animateItem()) {
                    EvaluationCard(page, item, enabled = !page.screenLoading)
                }
            }
            if (filtered.size > limit) item("more") {
                OutlinedButton(onClick = { limit += 24 }, Modifier.fillMaxWidth()) { Text("显示更多课程") }
            }
        }
    }
}

@Composable
private fun EvaluationCard(page: EvaluationActivity, item: EduEvaluation.Item, enabled: Boolean) {
    var expanded by remember(item) { mutableStateOf(false) }
    CampusCard {
        K4Value(item.course.ifBlank { "学生评价" }, page.face(item), item.statusWord.ifBlank {
            when {
                item.done() -> "已评"
                item.saved() -> "暂存"
                item.state == EduEvaluation.UNEVALUATED -> "未评"
                else -> "状态未知"
            }
        })
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "收起详情" else "展开详情")
            }
            Spacer(Modifier.weight(1f))
            FilledTonalButton(onClick = { page.openForm(item) }, enabled = enabled) {
                Text(if (item.done()) "查看评价" else if (item.saved()) "继续评价" else "开始评价")
            }
        }
        K4Disclosure(expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.department.isNotBlank()) MainCaption("开课单位 · ${item.department}")
                if (item.score.isNotBlank()) MainCaption("评价分数 · ${item.score}")
                if (item.done()) MainCaption("已提交，本页可回看学校记录的答案。")
                else if (item.saved()) MainCaption("已暂存，确认后请提交。")
                else if (item.department.isBlank() && item.score.isBlank()) MainCaption("暂无其他详情。")
            }
        }
    }
}

private data class FormPanel(val panel: EduEvaluationForm.Panel, val firstQuestion: Int, val comment: Int?)

@Composable
internal fun EvaluationFormScreen(page: EvaluationFormActivity, revision: Int) {
    val form = remember(revision) { page.form }
    val editable = remember(revision) { page.editable() }
    val panels = remember(form) {
        var question = 0
        form?.panels.orEmpty().mapIndexed { index, panel ->
            FormPanel(panel, question, index.takeIf { panel.comment }).also { question += panel.count() }
        }
    }
    val writable = remember(form) {
        form?.questions().orEmpty().withIndex().filter {
            it.value.supported() && !it.value.shown() && !it.value.readOnly
        }
    }
    val answered = remember(revision, writable) {
        writable.count { it.value.answered(page.answerAt(it.index)) }
    }
    K4Screen(page.value(EvaluationFormActivity.EXTRA_TITLE).ifBlank { "学生评价" }, page,
        page.message, page.screenLoading, if (page.canReload()) page::reload else null) {
        if (!page.readOnly && writable.isNotEmpty()) item("form-progress") {
            CampusCard {
                K4Value("填写进度", "提交前可先暂存", "$answered / ${writable.size}")
                val progress = AcademicProgress(answered.toFloat() / writable.size)
                LinearProgressIndicator(progress = { progress.value.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            }
        }
        panels.forEachIndexed { panelIndex, entry ->
            item("panel-$panelIndex") { K4Title(entry.panel.name()) }
            val questions = entry.panel.groups.flatten()
            itemsIndexed(questions, key = { i, _ -> "question-$panelIndex-$i" }) { i, question ->
                FormQuestion(page, question, entry.firstQuestion + i, editable, revision)
            }
            entry.comment?.let { index ->
                item("comment-$panelIndex") {
                    val value = remember(revision) { page.commentAt(index) }
                    CampusCard {
                        if (page.readOnly) {
                            K4Title("评语")
                            MainCaption(value.ifBlank { "学校没有记录评语" })
                        } else {
                            OutlinedTextField(value, { page.changeComment(index, it) }, Modifier.fillMaxWidth(),
                                enabled = editable, minLines = 2, label = { Text("评语（选填）") })
                        }
                    }
                }
            }
        }
        if (form != null && !form.empty() && !page.readOnly) item("actions") {
            if (writable.isNotEmpty()) {
                MainCaption("已填写 $answered / ${writable.size} 项 · 提交后不可修改")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { page.write(false) }, modifier = Modifier.weight(1f), enabled = editable) {
                    Text("暂存")
                }
                Button(onClick = { page.write(true) }, modifier = Modifier.weight(1f), enabled = editable) {
                    Text("提交")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormQuestion(
    page: EvaluationFormActivity,
    question: EduEvaluationForm.Question,
    index: Int,
    editable: Boolean,
    revision: Int,
) {
    val answer = page.answerAt(index)
    val selected = remember(revision, question) { answer.pick to answer.picks.toSet() }
    val text = remember(revision, question) { answer.text }
    val enabled = editable && !question.readOnly
    CampusCard {
        val title = question.title.ifBlank { "评价项" }
        K4Title("${index + 1}. $title")
        if (!page.readOnly && !question.readOnly && question.supported() && !question.shown()) {
            val requirement = if (question.required) "必填" else "选填"
            MainCaption(if (question.answered(answer)) "$requirement · 已填写" else requirement)
        }
        when {
            question.kind == EduEvaluationForm.CHOICE || question.kind == EduEvaluationForm.MULTI -> {
                val multiple = question.kind == EduEvaluationForm.MULTI
                if (!multiple && question.field == EduEvaluationForm.FIELD_SCORE) {
                    MainCaption("选择分数")
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = 5,
                    ) {
                        question.options.forEachIndexed { optionIndex, option ->
                            val checked = selected.first == option.value
                            Surface(
                                selected = checked, onClick = { page.chooseOption(index, optionIndex) },
                                enabled = enabled, shape = MaterialTheme.shapes.medium,
                                color = if (checked) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).padding(8.dp),
                                    contentAlignment = Alignment.Center) {
                                    Text(option.label.ifBlank { option.value })
                                }
                            }
                        }
                    }
                } else {
                    MainCaption(if (multiple) "多选" else "单选")
                    Column(if (!multiple) Modifier.selectableGroup() else Modifier,
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        question.options.forEachIndexed { optionIndex, option ->
                            val checked = if (multiple) option.value in selected.second else selected.first == option.value
                            val act = { page.chooseOption(index, optionIndex) }
                            val interaction = if (multiple) Modifier.toggleable(checked, enabled = enabled,
                                role = Role.Checkbox, onValueChange = { act() })
                            else Modifier.selectable(checked, enabled = enabled, role = Role.RadioButton, onClick = act)
                            val tint by animateColorAsState(
                                if (checked) MaterialTheme.colorScheme.primary.copy(alpha = .10f) else Color.Transparent,
                                animationSpec = LocalCampusMotion.current.spec(Response.Control), label = "choiceTint",
                            )
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.medium).background(tint)
                                .then(interaction).padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                if (multiple) Checkbox(checked, onCheckedChange = null, enabled = enabled)
                                else RadioButton(checked, onClick = null, enabled = enabled)
                                Text(option.label)
                            }
                        }
                    }
                }
            }
            question.shown() -> Text(question.options.firstOrNull()?.label.orEmpty()
                .ifBlank { "学校没有记录这一项的答案" })
            question.kind == EduEvaluationForm.TEXT -> {
                val writing = question.field == EduEvaluationForm.FIELD_TEXT
                if (page.readOnly || question.readOnly) Text(text.ifBlank { "学校没有记录这一项的答案" })
                else OutlinedTextField(
                    text, { page.changeAnswer(index, it) }, Modifier.fillMaxWidth(), enabled = enabled,
                    singleLine = !writing, minLines = if (writing) 2 else 1,
                    label = { Text(if (writing) "填写评价" else "填写分数") },
                    keyboardOptions = KeyboardOptions(keyboardType = if (writing) KeyboardType.Text else KeyboardType.Decimal),
                )
            }
            else -> Text("这一项需在教务网页中完成。", color = MaterialTheme.colorScheme.error)
        }
    }
}
