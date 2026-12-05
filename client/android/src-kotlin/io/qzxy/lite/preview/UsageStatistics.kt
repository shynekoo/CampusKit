// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

/** Counts cold process launches and records activity on each Shanghai calendar day. */
internal object UsageStatistics {
    private const val DAY = 86_400_000L
    private const val SHANGHAI = 28_800_000L
    private const val MAX_PENDING = 32
    private const val FLUSH_INTERVAL = 15 * 60_000L
    private val main = Handler(Looper.getMainLooper())
    private val storage = Executors.newSingleThreadExecutor()
    private val network = Executors.newSingleThreadExecutor()
    private var active = 0
    private var countedProcessStart = false
    private var seenDay = Long.MIN_VALUE
    private var nextAttempt = 0L
    private var sending = false
    private lateinit var app: Application
    private lateinit var file: AtomicFile

    private val tick = object : Runnable {
        override fun run() {
            sample()
            if (active > 0) main.postDelayed(this, 60_000)
        }
    }

    @JvmStatic fun available() = BuildConfig.USAGE_STATS_URL.isNotEmpty()

    @JvmStatic fun install(application: Application) {
        if (!available()) return
        app = application
        file = AtomicFile(File(application.noBackupFilesDir, "usage-statistics.json"))
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (active++ == 0) {
                    main.removeCallbacks(tick)
                    tick.run()
                }
            }
            override fun onActivityStopped(activity: Activity) {
                if (--active == 0) main.removeCallbacks(tick)
            }
            override fun onActivityCreated(a: Activity, state: android.os.Bundle?) = Unit
            override fun onActivityResumed(a: Activity) = Unit
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, state: android.os.Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = Unit
        })
    }

    private fun consent(context: Context) =
        context.getSharedPreferences("usage-consent", Context.MODE_PRIVATE)

    @JvmStatic fun hasChoice(context: Context) = consent(context).contains("accepted-v1")

    @JvmStatic fun choose(context: Context, accepted: Boolean) {
        if (!available()) return
        consent(context).edit().putBoolean("accepted-v1", accepted).apply()
        if (accepted) sample()
        else storage.execute { file.delete() }
    }

    private fun sample() {
        if (!available() || !consent(app).getBoolean("accepted-v1", false) || active == 0) return
        val now = System.currentTimeMillis()
        val today = day(now)
        val starts = if (countedProcessStart) 0 else 1
        val changedDay = today != seenDay
        if (!changedDay && starts == 0 && now < nextAttempt) return
        seenDay = today
        countedProcessStart = true
        nextAttempt = now + FLUSH_INTERVAL
        storage.execute { runCatching { enqueue(now, starts, changedDay) } }
    }

    private fun day(time: Long) = Math.floorDiv(time + SHANGHAI, DAY)

    private fun load(): JSONObject = try {
        JSONObject(file.readFully().toString(Charsets.UTF_8))
    } catch (_: java.io.FileNotFoundException) {
        JSONObject().put("id", UUID.randomUUID().toString()).put("queue", JSONArray())
    }

    private fun save(state: JSONObject) {
        val output = file.startWrite()
        try {
            output.write(state.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    private fun enqueue(now: Long, starts: Int, changedDay: Boolean) {
        if (!consent(app).getBoolean("accepted-v1", false)) return
        val state = load()
        val existing = state.getJSONArray("queue")
        val queue = MutableList(existing.length()) { existing.getJSONObject(it) }
        queue.removeAll { day(it.getLong("at")) < day(now) - 7 }
        val newDay = changedDay && state.optLong("seenDay", Long.MIN_VALUE) != day(now)
        if (newDay || starts > 0) {
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            val pending = queue.lastOrNull()?.takeIf {
                !it.optBoolean("sealed") && day(it.getLong("at")) == day(now) &&
                    it.getLong("versionCode") == info.longVersionCode && it.getInt("starts") + starts <= 50
            }
            if (pending == null) {
                queue.add(JSONObject()
                    .put("type", "launch")
                    .put("eventId", UUID.randomUUID().toString())
                    .put("installId", state.getString("id"))
                    .put("at", now).put("starts", starts)
                    .put("versionName", info.versionName)
                    .put("versionCode", info.longVersionCode)
                    .put("channel", if (BuildConfig.BUILD_TYPE == "beta") "beta" else "stable"))
            } else {
                pending.put("starts", pending.getInt("starts") + starts)
            }
            state.put("seenDay", day(now))
        }
        while (queue.size > MAX_PENDING) queue.removeAt(if (sending) 1 else 0)
        val head = queue.firstOrNull()
        val sendAfter = state.optLong("sendAfter").coerceAtMost(now + FLUSH_INTERVAL)
        val upload = head != null && !sending && (newDay || now >= sendAfter)
        if (upload) {
            head!!.put("sealed", true)
            head.put("attempts", head.optInt("attempts") + 1)
            state.put("sendAfter", now + FLUSH_INTERVAL)
        }
        state.put("queue", JSONArray(queue))
        save(state)
        if (upload) {
            sending = true
            val payload = JSONObject(head.toString()).apply {
                remove("sealed")
                remove("attempts")
            }.toString()
            val eventId = head.getString("eventId")
            network.execute {
                val status = if (consent(app).getBoolean("accepted-v1", false)) {
                    runCatching { post(payload) }.getOrDefault(0)
                } else 0
                storage.execute { runCatching { complete(eventId, status) } }
            }
        }
    }

    private fun complete(id: String, status: Int) {
        sending = false
        if (!consent(app).getBoolean("accepted-v1", false)) return
        val state = load()
        val queue = state.getJSONArray("queue")
        val head = queue.optJSONObject(0) ?: return
        if (head.optString("eventId") != id) return
        if (status == 200 || status in listOf(400, 409, 413) || head.optInt("attempts") >= 6) {
            queue.remove(0)
        }
        save(state)
    }

    private fun post(payload: String): Int {
        val connection = URL(BuildConfig.USAGE_STATS_URL).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            val bytes = payload.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }
}
