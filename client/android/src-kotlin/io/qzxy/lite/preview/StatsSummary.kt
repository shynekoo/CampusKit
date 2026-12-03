// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import org.json.JSONObject
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Reads the aggregate summary of the usage statistics service.
 *
 * <p>Reachable only through the hidden gesture on the account screen; the endpoint itself carries
 * no credential, so a copy of the APK still shows an empty page until a read-only token is entered.
 * The token is kept in private preferences — it is never baked into an APK and never leaves the
 * phone except as the bearer header of this one request.</p>
 */
internal object StatsSummary {
    private val hex = Regex("^[0-9a-f]{64}$")
    private val endpoint: String get() = BuildConfig.STATS_SUMMARY_URL

    @JvmStatic fun available() = endpoint.isNotEmpty()

    @JvmStatic fun valid(token: String) = hex.matches(token.trim())

    @JvmStatic fun fetch(token: String): Report {
        if (!available()) throw IOException("统计入口未配置")
        if (!valid(token)) throw IOException("令牌格式不对，需要 64 位小写十六进制")
        val connection = URL(endpoint).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8_000
            connection.readTimeout = 12_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer " + token.trim())
            val body = """{"type":"summary"}""".toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val text = (if (code == 200) connection.inputStream else connection.errorStream)
                ?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            if (code != 200) {
                val reason = runCatching { JSONObject(text).optString("error") }.getOrDefault("")
                throw IOException(
                    when {
                        code == 401 -> "令牌无效，或云端没有配置只读令牌"
                        code == 503 -> "统计服务暂不可用"
                        reason.isNotEmpty() -> reason
                        else -> "读取失败（HTTP $code）"
                    }
                )
            }
            return parse(JSONObject(text))
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(root: JSONObject): Report {
        fun day(key: String): Day {
            val item = root.getJSONObject(key)
            return Day(item.optString("date"), item.optInt("active"), item.optInt("starts"),
                item.optInt("newInstalls"))
        }
        val trend = root.optJSONArray("trend")
        val days = ArrayList<Day>(trend?.length() ?: 0)
        for (index in 0 until (trend?.length() ?: 0)) {
            val item = trend!!.getJSONObject(index)
            days.add(Day(item.optString("date"), item.optInt("active"), item.optInt("starts"),
                item.optInt("newInstalls")))
        }
        val channels = root.optJSONObject("channels") ?: JSONObject()
        val versions = root.optJSONArray("versions")
        val list = ArrayList<Version>(versions?.length() ?: 0)
        for (index in 0 until (versions?.length() ?: 0)) {
            val item = versions!!.getJSONObject(index)
            list.add(Version(item.optString("versionName"), item.optLong("versionCode"),
                item.optInt("installs")))
        }
        return Report(
            updatedAt = root.optLong("updatedAt"),
            today = day("today"),
            yesterday = day("yesterday"),
            trend = days,
            wau = root.optInt("wau"),
            mau = root.optInt("mau"),
            totalInstalls = root.optInt("totalInstalls"),
            stable = channels.optInt("stable"),
            beta = channels.optInt("beta"),
            versions = list,
        )
    }

    data class Day(val date: String, val active: Int, val starts: Int, val newInstalls: Int)

    data class Version(val versionName: String, val versionCode: Long, val installs: Int)

    data class Report(
        val updatedAt: Long,
        val today: Day,
        val yesterday: Day,
        val trend: List<Day>,
        val wau: Int,
        val mau: Int,
        val totalInstalls: Int,
        val stable: Int,
        val beta: Int,
        val versions: List<Version>,
    )
}
