// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.widget.Toast
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.*

internal suspend fun shareRound(context: Context, scene: CampusSky, score: Int, best: Int, round: JumpRound) {
    try {
        val uri = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "jump-cards").apply { mkdirs() }
            dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86400000 }?.forEach { it.delete() }
            val file = File.createTempFile("campus-", ".png", dir)
            val image = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(image)
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.shader = LinearGradient(0f, 0f, 0f, 1920f, scene.sky.toArgb(), scene.sun.toArgb(), Shader.TileMode.CLAMP)
                canvas.drawPaint(p)
                p.shader = null
                p.color = 0x55ffffff
                canvas.drawCircle(872f, 230f, 294f, p)
                canvas.drawCircle(56f, 1680f, 362f, p)
                p.color = 0xe6192d48.toInt()
                canvas.drawRoundRect(74f, 106f, 1006f, 1808f, 86f, 86f, p)
                p.textAlign = Paint.Align.CENTER
                fun line(value: String, y: Float, size: Float, color: Int = Color.WHITE) {
                    p.textSize = size
                    p.color = color
                    p.isFakeBoldText = size > 60
                    canvas.drawText(value, 540f, y, p)
                }
                val mint = 0xffa0eedc.toInt()
                line("科信小助手    /    跳一跳", 260f, 46f, mint)
                line(scene.title + "  ·  本局得分", 506f, 50f)
                line(score.toString(), 824f, minOf(280f, 1260f / score.toString().length))
                line("历史最高   $best", 965f, 56f, mint)
                p.strokeWidth = 3f
                canvas.drawLine(184f, 1070f, 896f, 1070f, p)
                line("成功跳跃   ${round.jumps}     精准落地   ${round.precise}", 1230f, 50f)
                line("最高连击   ${round.combo}     用时   ${durationLabel(round.duration)}", 1360f, 50f)
                line("下一跳，校园见", 1650f, 64f, mint)
                file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally { image.recycle() }
            val authority = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PROVIDERS)
                .providers.orEmpty().single { it.authority.endsWith(".apk.jump") }.authority
            FileProvider.getUriForFile(context, authority, file)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("跳一跳", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享成绩"))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (e: Exception) {
        Toast.makeText(context, "无法分享成绩，请稍后重试", Toast.LENGTH_SHORT).show()
    }
}
