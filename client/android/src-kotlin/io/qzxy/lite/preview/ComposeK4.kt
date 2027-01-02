// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.ui.graphics.Color
import android.os.Bundle
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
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
    Surface(Modifier.fillMaxSize().liquidBackdrop(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                val scroll = rememberLazyListState()
                val scope = rememberCoroutineScope()
                val hasScrolled by remember(scroll) {
                    derivedStateOf { scroll.firstVisibleItemIndex > 0 || scroll.firstVisibleItemScrollOffset > 0 }
                }
                val animate = LocalCampusMotion.current.intensity > 0f
                BoxWithConstraints(Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = if (hasScrolled) .94f else .52f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)) {
                    val compact = maxWidth < 340.dp || LocalDensity.current.fontScale >= 1.3f
                    val actions: @Composable () -> Unit = {
                        if (reload != null) {
                            IconButton(onClick = reload, enabled = !loading,
                                modifier = Modifier.semantics { contentDescription = "重新读取" }) {
                                MainIcon("refresh", if (loading) AppUi.MUTED else AppUi.ACCENT)
                            }
                        }
                        extra()
                    }
                    Column {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalIconButton(
                                onClick = page::onBackPressed,
                                modifier = Modifier.semantics { contentDescription = "返回" },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer),
                            ) { MainIcon("back") }
                            Text(title, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleLarge)
                            if (hasScrolled && reload == null && !compact) {
                                TextButton(onClick = {
                                    scope.launch {
                                        if (animate) scroll.animateScrollToItem(0) else scroll.scrollToItem(0)
                                    }
                                }) { Text("顶部") }
                            }
                            if (!compact) actions()
                        }
                        if (compact) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { actions() }
                        }
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(
                    state = scroll,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (loading && page is AcademicActivity && page.resultRows.isEmpty()) item("loading") {
                        CampusSkeleton()
                    }
                    if (message.isNotBlank()) item("status") {
                        Surface(
                            Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                MainIcon("info")
                                Text(message, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    content()
                }
            }
        }
    }
}

@Composable
internal fun K4Title(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(4.dp, 16.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun K4Disclosure(expanded: Boolean, content: @Composable () -> Unit) {
    val motion = LocalCampusMotion.current
    if (motion.intensity > 0f) {
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = motion.spec(Response.Layout)) + fadeIn(animationSpec = motion.spec(Response.Layout)),
            exit = shrinkVertically(animationSpec = motion.spec(Response.Layout)) + fadeOut(animationSpec = motion.spec(Response.Layout)),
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
        TextButton(onClick = signOut) { Text("退出登录", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
internal fun CampusSkeleton() {
    val colors = MaterialTheme.colorScheme
    val motion = LocalCampusMotion.current
    val alpha = if (motion.reduced) .55f else {
        val cycle = androidx.compose.animation.core.rememberInfiniteTransition(label = "loading")
        cycle.animateFloat(.38f, .86f, androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(820), androidx.compose.animation.core.RepeatMode.Reverse),
            label = "pulse").value
    }
    CampusCard {
        repeat(2) { row ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(if (row == 0) .68f else .49f).height(16.dp)
                        .background(colors.outlineVariant.copy(alpha = alpha), CircleShape))
                    Box(Modifier.fillMaxWidth(.85f).height(12.dp)
                        .background(colors.outlineVariant.copy(alpha = alpha), CircleShape))
                }
                Box(Modifier.size(44.dp, 24.dp).background(colors.outlineVariant.copy(alpha = alpha), CircleShape))
            }
        }
    }
}
