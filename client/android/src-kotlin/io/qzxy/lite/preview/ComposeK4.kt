// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.os.Bundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal object ComposeK4 {
    @JvmStatic
    fun create(page: K4Page, saved: Bundle?): SettingsPage.Renderer =
        CampusComposeRenderer(page, saved, R.id.k4_compose, "k4ComposeState") { revision ->
            CampusTheme(revision) {
                when (page) {
                    is AcademicActivity -> AcademicScreen(page, revision)
                    is AcademicStatusActivity -> AcademicStatusScreen(page, revision)
                    is EduResultActivity -> EduResultScreen(page)
                    is EvaluationActivity -> EvaluationScreen(page, revision)
                    is EvaluationFormActivity -> EvaluationFormScreen(page, revision)
                    is DiagActivity -> DiagnosticScreen(page, revision)
                    is DiagReportActivity -> DiagnosticReportScreen(page, revision)
                }
            }
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun K4Screen(
    title: String,
    page: K4Page,
    message: String = "",
    loading: Boolean = false,
    reload: (() -> Unit)? = null,
    extra: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    val compact = maxWidth < 340.dp || LocalDensity.current.fontScale >= 1.3f
                    val actions: @Composable () -> Unit = {
                        if (reload != null) TextButton(onClick = reload, enabled = !loading) { Text("重新读取") }
                        extra()
                    }
                    Column {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = page::onBackPressed) { Text("返回") }
                            Text(title, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleLarge)
                            if (!compact) actions()
                        }
                        if (compact) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { actions() }
                        }
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (message.isNotBlank()) item("status") {
                        Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    content()
                }
            }
        }
    }
}

@Composable
internal fun K4Title(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun K4Disclosure(expanded: Boolean, content: @Composable () -> Unit) {
    if (MotionSpec.shouldAnimate(LocalContext.current)) {
        val duration = MotionSpec.LIST_TOGGLE_DURATION.toInt()
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = tween(duration)) + fadeIn(animationSpec = tween(duration)),
            exit = shrinkVertically(animationSpec = tween(duration)) + fadeOut(animationSpec = tween(duration)),
        ) { content() }
    } else if (expanded) content()
}

@Composable
internal fun K4Value(title: String, detail: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail.isNotBlank()) MainCaption(detail)
        }
        if (value.isNotBlank()) Text(value, color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EduAccountActions(account: () -> Unit, login: () -> Unit, signOut: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = account) { Text("教务账号") }
        TextButton(onClick = login) { Text("网页登录") }
        TextButton(onClick = signOut) { Text("退出登录") }
    }
}
