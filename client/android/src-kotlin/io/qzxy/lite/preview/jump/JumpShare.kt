// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.qzxy.lite.preview.R
import java.io.File
import kotlinx.coroutines.*

private class Postcard : SkyPainter() {
    fun make(context: Context, scene: CampusSky, skin: JumpSkin, score:Int, best:Int, round:JumpRound): Bitmap {
        val res=context.resources
        val img=Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888)
        val plate=CampusPlate(res,scene,1)
        val c=Canvas(img)
        c.save()
        c.drawBitmap(plate.clouds,null,Rect(0,0,1080,1920),paint)
        c.translate(0f,-84f)
        landscape(c,plate,1f,0f,0f,true,3)
        c.restore()
        weather(c,scene,1f,3)
        with(c) {
            sprite(res.decode(R.drawable.jump_pad_00),168f,887f,744f,744f,1f,null,plate.tint)
            val hero=res.decode(skin.atlas())
            val cell=hero.width/5
            src.set(2*cell,3*cell,3*cell,4*cell)
            sprite(hero,297f,731f,486f,486f,1f,src,plate.tint)
            paint.color=0xeb162f4c.toInt()
            drawRoundRect(66f,1436f,1014f,1836f,68f,68f,paint)
            val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign=Paint.Align.CENTER; typeface=Typeface.DEFAULT_BOLD }
            fun line(text:String,x:Float,y:Float,size:Float,color:Int=Color.WHITE){
                p.color=color
                p.textSize=size
                drawText(text,x,y,p)
            }
            val mint=0xff9fffe1.toInt()
            p.setShadowLayer(18f,0f,5f,0x88204a66.toInt())
            line("科信小助手   /   跳一跳",540f,128f,48f)
            line(scene.title,540f,205f,37f)
            p.clearShadowLayer()
            line("本局得分",316f,1535f,40f,mint)
            line("$score",316f,1702f,minOf(157f,615f/score.toString().length))
            line("历史最高   $best",316f,1778f,38f,mint)
            line("精准落地    ${round.precise}",752f,1568f,43f)
            line("最高连击    ${round.combo}",752f,1655f,43f)
            line("用时   ${durationLabel(round.duration)}",752f,1742f,43f)
        }
        return img
    }
}

@Composable
internal fun PosterPanel(scene:CampusSky,skin:JumpSkin,score:Int,best:Int,round:JumpRound,dismiss:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val image by produceState<Bitmap?>(null,round) {
        value=withContext(Dispatchers.Default) { Postcard().make(context,scene,skin,score,best,round) }
    }
    var busy by remember { mutableStateOf(false) }
    fun export(save:Boolean) {
        val bitmap=image ?: return
        if(busy) return
        busy=true
        scope.launch {
            try {
                val uri=withContext(Dispatchers.IO) {
                    val dir=if(save) context.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES)
                        else File(context.cacheDir,"jump-cards")
                    requireNotNull(dir).mkdirs()
                    if(!save) dir.listFiles()?.filter { it.lastModified()<System.currentTimeMillis()-86400000 }?.forEach { it.delete() }
                    val file=File.createTempFile("Kexin-", ".png",dir)
                    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
                    if(save) {
                        if(android.os.Build.VERSION.SDK_INT>=29) {
                            val resolver=context.contentResolver
                            val data=ContentValues().apply {
                                put(MediaStore.Images.Media.DISPLAY_NAME,file.name)
                                put(MediaStore.Images.Media.MIME_TYPE,"image/png")
                                put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/CampusKit")
                                put(MediaStore.Images.Media.IS_PENDING,1)
                            }
                            val dest=checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,data))
                            try {
                                checkNotNull(resolver.openOutputStream(dest)).use { output -> file.inputStream().use { it.copyTo(output) } }
                                data.clear()
                                data.put(MediaStore.Images.Media.IS_PENDING,0)
                                check(resolver.update(dest,data,null,null)>0)
                                file.delete()
                            } catch(e:Exception) {
                                resolver.delete(dest,null,null)
                                throw e
                            }
                        }
                        null
                    } else {
                        val authority=context.packageManager.getPackageInfo(context.packageName,PackageManager.GET_PROVIDERS)
                            .providers.orEmpty().single { it.authority.endsWith(".apk.jump") }.authority
                        FileProvider.getUriForFile(context,authority,file)
                    }
                }
                if(uri!=null) {
                    val intent=Intent(Intent.ACTION_SEND).apply {
                        type="image/png"
                        putExtra(Intent.EXTRA_STREAM,uri)
                        clipData=ClipData.newRawUri("跳一跳",uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent,"分享成绩"))
                } else Toast.makeText(context,if(android.os.Build.VERSION.SDK_INT>=29) "已保存到相册" else "已保存至应用图片目录",Toast.LENGTH_SHORT).show()
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { Toast.makeText(context,"导出失败，请稍后重试",Toast.LENGTH_SHORT).show() }
            finally { busy=false }
        }
    }
    GameSheet("成绩明信片",dismiss) {
        val bitmap=image
        if(bitmap!=null) Image(bitmap.asImageBitmap(),"成绩海报",Modifier.heightIn(max=420.dp).aspectRatio(9f/16f).clip(RoundedCornerShape(20.dp)))
        else Text("正在生成…")
        Action("分享图片",{export(false)})
        Row {
            Link("保存高清图") { export(true) }
            Link("返回",dismiss)
        }
    }
}
