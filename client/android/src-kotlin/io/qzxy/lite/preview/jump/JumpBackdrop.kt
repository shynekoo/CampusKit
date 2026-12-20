// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.graphics.*
import android.content.res.Resources
import io.qzxy.lite.preview.R
import kotlin.math.*

internal enum class CampusSky(val title: String, val sky: Int, val island: Int, val district:Int, val tint: Int) {
    DAWN("晨光校园", R.drawable.jump_sky0, R.drawable.jump_isle0, R.drawable.jump_district0, 0xfffada),
    DAY("晴空夏日", R.drawable.jump_sky1, R.drawable.jump_isle1, R.drawable.jump_district1, 0xffffff),
    SUNSET("落日余晖", R.drawable.jump_sky2, R.drawable.jump_isle2, R.drawable.jump_district2, 0xffc4b8),
    NIGHT("星夜校园", R.drawable.jump_sky3, R.drawable.jump_isle3, R.drawable.jump_district3, 0xbfcaff),
    BLOOM("樱花春日", R.drawable.jump_sky4, R.drawable.jump_isle4, R.drawable.jump_district4, 0xffeafa),
    SNOW("冬日初雪", R.drawable.jump_sky5, R.drawable.jump_isle5, R.drawable.jump_district5, 0xe3f6ff);

    companion object {
        fun current(hour: Int) = when (hour) {
            in 5..7 -> DAWN
            in 8..16 -> DAY
            in 17..18 -> SUNSET
            else -> NIGHT
        }
        fun select(key: String?, hour: Int, month: Int, surprise: CampusSky) = when (key) {
            "RANDOM" -> surprise
            "SEASON" -> when (month) {
                in 3..5 -> BLOOM
                in 6..8 -> DAY
                in 9..11 -> SUNSET
                else -> SNOW
            }
            else -> entries.firstOrNull { it.name == key } ?: current(hour)
        }
    }
}

internal fun Resources.decode(id: Int, sample: Int = 1): Bitmap =
    BitmapFactory.decodeResource(this, id, BitmapFactory.Options().apply { inScaled = false; inSampleSize = sample })

internal class CampusPlate(res: Resources, val scene: CampusSky, sample: Int) {
    val clouds = res.decode(scene.sky, sample)
    val island = res.decode(scene.island, sample)
    val satellite = res.decode(scene.district, sample)
    val tint = LightingColorFilter(scene.tint or Color.BLACK, 0)
}

// Scratch buffers belong to one Canvas client. Game, photo and preview never share mutable paints.
internal open class SkyPainter {
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    protected val dst = RectF()
    protected val src = Rect()
    protected val path = Path()
    private val glow = RadialGradient(0f, 0f, 1f, Color.WHITE, 0x00ffffff, Shader.TileMode.CLAMP)
    protected fun Canvas.sprite(bitmap: Bitmap, x: Float, y: Float, w: Float, h: Float,
                                alpha: Float = 1f, crop: Rect? = null, filter: ColorFilter? = null) {
        if (w <= 0 || h <= 0 || alpha <= 0 || x > width || x+w < 0 || y > height || y+h < 0) return
        dst.set(x,y,x+w,y+h)
        paint.colorFilter = filter
        paint.alpha = (255*alpha).roundToInt().coerceIn(0,255)
        drawBitmap(bitmap,crop,dst,paint)
        paint.colorFilter = null
    }

    protected fun Canvas.light(x: Float, y: Float, w: Float, h: Float, opacity: Float) {
        save()
        translate(x,y)
        scale(w,h)
        paint.shader = glow
        paint.alpha = (opacity*255).toInt().coerceIn(0,255)
        drawCircle(0f,0f,1f,paint)
        paint.shader = null
        restore()
    }

    fun landscape(c: Canvas, plate: CampusPlate, time: Float, progress: Float, drift: Float,
                  weather: Boolean, quality: Int, intro: Float = 0f) = with(c) {
        val s = plate.scene
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = min(w,h*.61f)
        val zoom = 1.065f - intro*.06f
        val pan = sin(drift*.27f)
        sprite(plate.clouds,w*((1-zoom)/2+pan*.024f),h*(1-zoom)*.25f,w*zoom,h*zoom)
        if (s == CampusSky.NIGHT) {
            repeat(100) { i ->
                val x = w*(i*.618034f%1)
                val y = h*(i*.3371f%1)*.266f
                val pulse = .52f+.42f*sin(time*2+i)
                paint.color = Color.WHITE
                paint.alpha = (pulse*255).toInt()
                drawCircle(x,y,unit*(.001f+.0023f*pulse),paint)
            }
            val a = time%9f
            if (weather && a<1f) {
                paint.color = 0xafffffff.toInt()
                paint.strokeWidth = unit*.002f
                drawLine(w*(.82f-a*.63f),h*(.07f+a*.18f),w*(.91f-a*.63f),h*(.044f+a*.18f),paint)
            }
        }
        // Parallax wrap happens beyond the viewport. The hero island stays clear of the launch arc.
        val beat = sin(time*.87f)
        val iw = unit*(.604f+intro*.32f)
        val ix = w*(.612f+pan*.085f-.061f*sin(progress*.13f))-iw*.5f
        val iy = h*(.303f+intro*.113f)+beat*unit*.012f-iw*.45f
        if (quality>0) {
            val far = unit*.322f
            sprite(plate.satellite, w*(.009f-pan*.049f),h*.264f+beat*unit*.006f,far,far*.893f,.42f)
        }
        sprite(plate.island,ix,iy,iw,iw*.893f,.96f)
        if (weather && quality>0) {
            repeat(9) { i ->
                val f = (time*1.34f+i*.234f)%1
                light(ix+iw*(.414f+.025f*sin(i*12f)),iy+iw*(.754f+.18f*f),
                    unit*.011f,unit*.028f,.65f*(1-f))
            }
            if (s==CampusSky.SUNSET || s==CampusSky.NIGHT || s==CampusSky.SNOW) {
                for (x in 0..1) light(ix+iw*(.265f+.333f*x),iy+iw*.495f,iw*.085f,iw*.085f,.37f+.11f*beat)
            }
        }
        if (quality>=2) {
            val side = unit*.668f
            val k = (progress*.046f+.176f)%2
            repeat(2) { i ->
                val phase = (k+i)%2
                val x = if (i==0) -.432f else .829f
                sprite(plate.satellite,w*(x+pan*.088f),h*(.737f+.166f*phase)+unit*.024f*beat,
                    side,side*.875f,.58f*min(1f,min(phase,2-phase)*6f))
            }
        }
        if (weather && (s==CampusSky.DAY || s==CampusSky.DAWN || s==CampusSky.SUNSET)) {
            val plane = s == CampusSky.DAY
            repeat(if (plane) 1 else 5) { i ->
                val x = w*(((time*.042f+i*.049f)%1f)*1.34f-.17f)
                val y = h*(.19f+.018f*sin(time*.97f+i)+.016f*i)
                val a = unit*if (plane) .045f else .013f
                path.reset()
                path.moveTo(x+a,y-a*.32f)
                path.lineTo(x,y+a*.47f)
                path.lineTo(x-a,y-a*(if (plane) .5f else sin(time*6+i)*.68f))
                path.lineTo(x,y)
                path.close()
                paint.color = if (plane) Color.WHITE else 0x99645163.toInt()
                drawPath(path,paint)
            }
        }
    }

    fun weather(c: Canvas, s: CampusSky, time: Float, quality: Int) = with(c) {
        val petal = s == CampusSky.BLOOM
        val snow = s == CampusSky.SNOW
        val floating = !petal && !snow
        val count = (quality+1)*(if (floating) 9 else 22)
        repeat(count) { i ->
            val t = time*(.025f+i%7*.006f)
            val y = (i*.7137f+t)%1f
            val cy = height*if (floating) 1f-y else y
            val cx = width*((i*.61803f+.076f*sin(i+time*.66f)+1f)%1)
            val r = width*(.0017f+i%6*.00114f)
            val pulse = sin(time*1.57f+i)
            val opacity = if (cy>height*.415f && cy<height*.73f) .34f else .9f
            if (floating || i%5==0) light(cx,cy,r*4,r*4,opacity*.287f)
            paint.color = when {
                petal -> if (i%2==0) 0xfffc73a4.toInt() else 0xffffdbea.toInt()
                snow || s==CampusSky.DAY -> Color.WHITE
                else -> 0xffffe780.toInt()
            }
            paint.alpha=(opacity*(165+78*pulse)).toInt()
            if (petal) {
                save()
                rotate(140*pulse,cx,cy)
                drawOval(cx-r,cy-r*.55f,cx+r,cy+r*.55f,paint)
                restore()
            } else drawCircle(cx,cy,if (floating) r*.66f else r,paint)
        }
    }
}
