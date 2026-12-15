// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

// Only aggregate values from a user-initiated query. Never start a network request
// when displaying the launcher. No names, identifiers or balances go to preferences.
internal data class TileSummary(val headline: String, val caption: String, val bars: List<Int> = emptyList())

private data class Reading(val stamp: Long, val expires: Long, val data: TileSummary)
private val latest = mutableStateMapOf<String, Reading>()

private suspend fun stamp(context: Context, id: String) = withContext(Dispatchers.IO) {
    val file = when (id) {
        "scan" -> "account-session.bin"
        "water" -> "life798-session.bin"
        else -> "edu-account.bin"
    }
    File(context.noBackupFilesDir, file).lastModified()
}

@Composable
internal fun PublishSummary(id: String, data: TileSummary?) {
    val context = LocalContext.current
    LaunchedEffect(id, data) {
        val stamp = stamp(context, id)
        if (data == null || stamp == 0L) latest.remove(id)
        else latest[id] = Reading(stamp, SystemClock.elapsedRealtime() + 300000L, data)
    }
}

@Composable
internal fun PublishScores(scores: List<Double>) {
    val data = remember(scores) {
        if (scores.isEmpty()) null else TileSummary(
            String.format(Locale.CHINA, "均分 %.1f", scores.average()),
            "最近查询 · ${scores.size} 门百分制课程",
            (0..4).map { i -> scores.count { it.scoreBucket() == i } })
    }
    PublishSummary("score", data)
}

@Composable
internal fun recentSummary(id: String, revision: Int): TileSummary? {
    val context = LocalContext.current
    val reading = latest[id] ?: return null
    var result by remember(id, reading, revision) { mutableStateOf<TileSummary?>(null) }
    LaunchedEffect(id, reading, revision) {
        val remaining = reading.expires - SystemClock.elapsedRealtime()
        if (remaining > 0 && stamp(context, id) == reading.stamp) {
            result = reading.data
            delay(remaining)
        }
        if (latest[id] === reading) latest.remove(id)
    }
    return result
}
