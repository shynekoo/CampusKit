// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.content.SharedPreferences
import android.os.SystemClock

internal fun durationLabel(ms: Long) = "%02d:%02d".format(ms / 60000, ms / 1000 % 60)

// PR #7 owns JournalLog. Resolve once so either branch can ship independently.
private object JournalBridge {
    private val logger = runCatching {
        val type = Class.forName("io.qzxy.lite.preview.JournalLog")
        type.getField("INSTANCE").get(null) to type.getMethod("game",
            Long::class.javaPrimitiveType!!, Boolean::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!)
    }.getOrNull()

    fun report(id: Long, running: Boolean, score: Int) {
        logger?.let { (instance, method) -> runCatching { method.invoke(instance, id, running, score) } }
    }
}

internal class JumpRound(private val prefs: SharedPreferences, private val preview: Boolean) {
    private val id = System.nanoTime()
    val previousBest = prefs.getInt("best", 0)
    private val count = prefs.getInt("runs", 0)
    private val oldSum = prefs.getLong("run_sum", 0L)
    private val oldTime = prefs.getLong("run_ms", 0L)
    private val oldJumps = prefs.getInt("landings", 0)
    private val oldPrecise = prefs.getInt("precise_count", 0)
    private val tracked = prefs.getInt("precise_sample", 0)
    private val history = prefs.getString("recent", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.takeLast(29)
    private var since = -1L
    private var elapsed = 0L
    private var saved = 0L
    private var points = 0
    var started = false
        private set
    var jumps = 0
        private set
    var precise = 0
        private set
    var combo = 0
        private set
    val duration get() = elapsed + if (since < 0) 0L else SystemClock.elapsedRealtime() - since

    fun begin() {
        if (started || preview) return
        started = true
        running(true)
    }

    fun running(enabled: Boolean) {
        if (!started || enabled == (since >= 0)) return
        elapsed = duration
        since = if (enabled) SystemClock.elapsedRealtime() else -1L
        save()
        JournalBridge.report(id, enabled, points)
    }

    fun tick(score: Int, streak: Int) {
        if (!started) return
        if (points != score) {
            points = score
            jumps++
            if (streak > 0) precise++
            combo = maxOf(combo, streak)
            JournalBridge.report(id, true, score)
            save()
        } else if (duration - saved >= 10000) save()
    }

    private fun save() {
        saved = duration
        prefs.edit().putInt("runs", count + 1).putLong("run_sum", oldSum + points)
            .putLong("run_ms", oldTime + saved).putInt("landings", oldJumps + jumps)
            .putInt("precise_count", oldPrecise + precise).putInt("precise_sample", tracked + jumps)
            .putInt("combo", maxOf(combo, prefs.getInt("combo", 0)))
            .putString("recent", (history + points).joinToString(",")).apply()
    }
}
