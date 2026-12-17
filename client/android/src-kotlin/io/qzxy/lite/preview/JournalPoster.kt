// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.content.*
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.*

internal val inks=listOf(0xc85436,0x304b84,0x327363,0x715590,0xb74e23,0x16777a,0xb44869,0x225fa0,
    0x97651a,0x356e90,0x487041,0xb2393a,0x81518f,0x805037,0x995a21,0x1e706b,0x995871).map { it or Color.BLACK }
internal fun lengthText(ms:Long):String = when {
    ms<60000 -> "${ms/1000} 秒"
    ms<3600000 -> "${ms/60000} 分 ${ms/1000%60} 秒"
    else -> "${ms/3600000} 小时 ${ms/60000%60} 分"
}
internal fun Bitmap.tile(i:Int,cols:Int=4,rows:Int=5):Bitmap {
    val x=i%cols*width/cols+3
    val y=i/cols*height/rows+height/100+2
    return Bitmap.createBitmap(this,x,y,width/cols-6,height/rows-height/50-4)
}
internal fun poster(r:Report,picture:Bitmap,letter:String,style:Int,fields:Set<Int>,top:String,scale:Float):Bitmap {
    val result=Bitmap.createBitmap((1080*scale).toInt(),(1920*scale).toInt(),Bitmap.Config.ARGB_8888)
    val c=Canvas(result)
    c.scale(scale,scale)
    val ink=inks[r.personality]
    val p=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun text(s:String,x:Int,y:Int,size:Int,color:Int=ink,bold:Boolean=false,width:Int=912) {
        p.color=color
        p.typeface=if(bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        p.textSize=size.toFloat()
        val l=StaticLayout.Builder.obtain(s,0,s.length,p,width).setIncludePad(false).setLineSpacing(4f,1f).build()
        c.save()
        c.translate(x.toFloat(),y.toFloat())
        l.draw(c)
        c.restore()
    }
    fun panel(rect:RectF,radius:Float,color:Int) {
        p.color=color
        c.drawRoundRect(rect,radius,radius,p)
    }
    c.drawColor(if(style==2) 0xfff4e4c6.toInt() else 0xfffaf8f3.toInt())
    if(style==1) {
        c.drawColor(ink)
        p.alpha=30
        c.drawBitmap(picture,null,RectF(-420f,0f,1500f,1920f),p)
        p.alpha=255
        c.drawColor(0x55ffffff)
        panel(RectF(44f,40f,1036f,1876f),68f,0xeaffffff.toInt())
    }
    if(style==2) {
        p.color=0x22452a16
        for(i in 0..42) c.drawLine(0f,i*46f,1080f,i*46f,p)
        c.rotate(-4f,540f,550f)
        panel(RectF(180f,150f,900f,903f),4f,Color.WHITE)
    }
    val side=if(style==0) 760f else 670f
    val rect=RectF(540-side/2,175f,540+side/2,175+side)
    c.save()
    c.clipPath(Path().apply { addRoundRect(rect,if(style==1) 120f else 22f,if(style==1) 120f else 22f,Path.Direction.CW) })
    p.alpha=255
    c.drawBitmap(picture,null,rect,p)
    c.restore()
    if(style==2) {
        panel(RectF(405f,134f,675f,192f),2f,0xaad9ac62.toInt())
        c.rotate(4f,540f,550f)
    }
    text("科信小助手   /   学期手账",84,76,31,width=420)
    text(r.book.label,588,76,30,width=415)
    text(titles[r.personality],84,960,80,ink,true)
    text(letter,84,1090,40,0xff343239.toInt())
    p.color=ink
    p.alpha=72
    p.strokeWidth=2f
    c.drawLine(84f,1314f,996f,1314f,p)
    val data=listOf("相伴时光" to "${r.span} 天","见面日" to "${r.days} 天","一起度过" to lengthText(r.total),
        "常用功能" to top,"计划课时" to if(r.periods>0) r.periods.toString() else "—","跳一跳最高分" to (r.scores.maxOrNull()?.toString()?:"—"))
    fields.sorted().forEachIndexed { n,i ->
        val x=84+n%2*460
        val y=1360+n/2*136
        text(data[i].first,x,y,30)
        text(data[i].second,x,y+43,40,0xff292636.toInt(),true,446)
    }
    text("K E X I N    /    C A M P U S      •      留住此刻的光",84,1800,28)
    return result
}
internal fun Context.savePoster(bitmap:Bitmap):Uri {
    val name="Kexin-${System.currentTimeMillis()}.png"
    val values=ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME,name)
        put(MediaStore.Images.Media.MIME_TYPE,"image/png")
        if(Build.VERSION.SDK_INT>=29) {
            put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/CampusKit")
            put(MediaStore.Images.Media.IS_PENDING,1)
        }
    }
    val uri=checkNotNull(contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
    try {
        checkNotNull(contentResolver.openOutputStream(uri)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
        if(Build.VERSION.SDK_INT>=29) contentResolver.update(uri,ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING,0) },null,null)
        return uri
    } catch(e:Exception) { contentResolver.delete(uri,null,null); throw e }
}
