// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.graphics.*
import kotlin.math.*

private const val GOLD = 0xffffdf74.toInt()
private const val INK = 0xff173357.toInt()
private const val AQUA = 0xff8bffed.toInt()
private fun Float.sat() = coerceIn(0f,1f)

/** Orthographic camera matches the 37° Blender rig. Updating it never feeds back into JumpGame. */
internal class JumpRenderer : SkyPainter() {
    private var u = 1f
    private var ox = 0f
    private var oy = 0f
    private var focus = 0f
    private var zoom = 1f
    private var last = -1f
    private val shadow = RadialGradient(0f,0f,1f,INK,0x00173357,Shader.TileMode.CLAMP)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        setShadowLayer(6f,0f,3f,0xb5243055.toInt())
    }
    private fun x(p: GroundPoint) = ox + (p.x-p.z)*.707107f*u
    private fun y(p: GroundPoint, h: Float=0f) = oy - ((p.x+p.z)*.425548f+.798636f*h)*u

    fun draw(c: Canvas, g: JumpGame, models: Models, plate: CampusPlate, skin: JumpSkin,
             fx: Boolean, weather: Boolean, quality: Int, motion: Boolean, previous: CampusPlate?, mix: Float) = with(c) {
        val t = g.time
        val dt = (t-last).coerceIn(0f,.1f)
        val enter = if (motion) (1-t/1.05f).sat().pow(3) else 0f
        val travel = g.camera.x+g.camera.z
        val side = g.camera.x-g.camera.z
        if (previous!=null && mix<1f) {
            landscape(this,previous,t,travel,side,weather,quality,enter)
            saveLayerAlpha(0f,0f,width.toFloat(),height.toFloat(),(mix*255).toInt())
        }
        landscape(this,plate,t,travel,side,weather,quality,enter)
        if (previous!=null && mix<1f) restore()
        val fork = g.next.size>1
        val to = g.target.center-g.current.center
        val mid = if (fork) 0f else (to.x-to.z)*.35355f
        val fit = if (fork) .173f else .259f
        val blend = if (last<0 || !motion) 1f else 1-exp(-dt*9.2f)
        focus += (mid-focus)*blend
        zoom += (fit-zoom)*blend
        last=t
        val age = t-g.landedAt
        val bounce = if (motion && age<.42f) sin(age*21)*exp(-age*8) else 0f
        val breath = if (motion) .003f*sin(t*1.6f)+g.charge*.026f+bounce*.025f else 0f
        u = min(width*zoom,height*.16f)*(1+breath-enter*.35f)
        val airborne = g.phase==JumpPhase.AIRBORNE
        val fall = g.phase==JumpPhase.FALLING || g.phase==JumpPhase.FINISHED
        // Keep long misses on screen and carry camera momentum through the landing frame.
        val follow = when {
            !motion -> 0f
            airborne -> .42f*g.flightProgress*g.flightProgress
            fall -> if (g.takeoff?.platform === g.current) .42f else 0f
            else -> .42f*(1-age/.31f).sat()
        }
        ox = width*.5f-u*(side*.707107f+focus+follow*(g.position.x-g.position.z-side))
        oy = height*(.667f+enter*.096f)+u*(travel*.425548f+follow*(g.position.x+g.position.z-travel)*.425548f+bounce*.05f+
            if (motion && fall) g.height*.165f else 0f)
        val level = when {
            airborne || fall -> g.height
            g.current.kind==PlatformKind.BOUNCE -> JUMP_BOOT_OFFSETS.maxOf { g.membraneHeight(g.current,g.position+it) }
            else -> -g.platformDepth(g.current)
        }
        // Short jump: pass in front of the target, behind the departure deck.
        // Overshoot: pass behind the target. A broken deck has no occluding surface.
        val depth = g.position.x+g.position.z
        fun behind(p:JumpPlatform):Boolean {
            val pos=p.position(t)
            return fall && depth>pos.x+pos.z && p.solid(t) && g.fracture?.platform!==p
        }
        var drawn=false
        for (p in g.next) {
            if (!drawn && behind(p)) {
                hero(g,skin,level,plate,models,fx)
                drawn=true
            }
            platform(g,p,plate,models,fx)
        }
        if (!drawn && behind(g.current)) {
            hero(g,skin,level,plate,models,fx)
            drawn=true
        }
        platform(g,g.current,plate,models,fx)
        if (!drawn) hero(g,skin,level,plate,models,fx)
        g.previous?.let { if (age<1.15f) platform(g,it,plate,models,fx, (1.15f-age).sat()*.66f) }
        if (weather) this@JumpRenderer.weather(this,plate.scene,t,quality)
        g.reward?.let {
            if (age<.91f) {
                val caption = if (g.streak>1) "+${it.amount}  ·  ${g.streak} 连击" else "+${it.amount}"
                caption(caption,x(g.current.center),y(g.current.center,1.66f+age*.61f),.235f,
                    if (it.contact.centered) GOLD else Color.WHITE,((.91f-age)*3).sat())
            }
        }
    }

    private fun Canvas.caption(value:String,cx:Float,cy:Float,scale:Float,color:Int,alpha:Float=1f) {
        label.color=color
        label.alpha=(alpha*255).roundToInt()
        label.textSize=u*scale
        val margin=min(width*.48f,label.measureText(value)/2+4)
        drawText(value,cx.coerceIn(margin,width-margin),cy,label)
    }

    private fun Canvas.ellipse(cx:Float,cy:Float,r:Float,color:Int,alpha:Float,thickness:Float=.019f,sweep:Float=360f) {
        paint.color=color
        paint.alpha=(255*alpha.sat()).toInt()
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=max(1f,u*thickness)
        paint.strokeCap=Paint.Cap.ROUND
        drawArc(cx-r,cy-r*.602f,cx+r,cy+r*.602f,-90f,sweep,false,paint)
        paint.style=Paint.Style.FILL
    }

    private fun Canvas.shade(cx:Float,cy:Float,r:Float,alpha:Float) {
        save()
        translate(cx,cy)
        scale(r,r*.47f)
        paint.shader=shadow
        paint.alpha=(255*alpha.sat()).toInt()
        drawCircle(0f,0f,1f,paint)
        paint.shader=null
        restore()
    }

    private fun Canvas.platform(g:JumpGame,p:JumpPlatform,plate:CampusPlate,m:Models,fx:Boolean,opacity:Float=1f) {
        val t=g.time
        val pos=p.position(t)
        val depth=g.platformDepth(p)
        val age=t-p.visibleSince
        val current=p===g.current
        val target=p===g.target
        val idle=if (current || age<.37f) 0f else .014f*sin(t*2+pos.x)
        val cx=x(pos)
        val cy=y(pos,-depth+idle)
        val born=if (current || p===g.previous || age>.34f) 1f else 1-exp(-age*15)*cos(age*16)
        val r=p.half*u*born
        val size=3.4f*r
        if (size<1f || cx+size*.5f<0 || cx-size*.5f>width) return
        val alpha=if (p.kind==PlatformKind.PHANTOM) opacity*(.14f+.73f*p.phaseStrength(t)) else opacity
        val model=p.model(t)
        val bmp=m.pads[model]
        val broken=g.fracture
        if (broken!=null && broken.platform===p) {
            val d=t-broken.time
            repeat(12) { i ->
                val a=i%4
                val b=i/4
                src.set(bmp.width*a/4,bmp.height*b/3,bmp.width*(a+1)/4,bmp.height*(b+1)/3)
                save()
                translate(cx+(a-1.5f)*size*(.25f+d*.51f),cy+size*((b-1)*.333f+.14f+d*d*(1+i%3)))
                rotate(d*123*(a-1.5f))
                sprite(bmp,-size/8,-size/6,size/4,size/3,(1-2*d).sat(),src,plate.tint)
                restore()
            }
            return
        }
        val left=cx-size/2
        val top=cy-size*.36f
        val compression=depth*u*.799f
        shade(cx+r*.09f,cy+r*1.56f,r*1.487f,alpha*.215f)
        when {
            p.kind==PlatformKind.SPRING && depth!=0f -> {
                val seam=(bmp.height*.424f).toInt()
                src.set(0,seam,bmp.width,bmp.height)
                sprite(bmp,left,cy+size*.064f,size,size*.576f-compression,alpha,src,plate.tint)
                src.set(0,0,bmp.width,seam)
                sprite(bmp,left,top,size,size*.424f+1,alpha,src,plate.tint)
            }
            p.kind==PlatformKind.BOUNCE && depth!=0f -> {
                sprite(bmp,left,top-compression,size,size,alpha,null,plate.tint)
                ellipse(cx,cy,r*.51f,Color.WHITE,.94f)
                for(i in 0..15) {
                    val a=i*.392699f
                    paint.color=0x99ffb4de.toInt()
                    paint.strokeWidth=u*.011f
                    drawLine(cx+r*.49f*cos(a),cy+r*.291f*sin(a),cx+r*.92f*cos(a),cy+r*.554f*sin(a)-compression,paint)
                }
            }
            else -> sprite(bmp,left,top,size,size,alpha,null,plate.tint)
        }
        when (p.kind) {
            PlatformKind.PHANTOM -> if (p.phaseStrength(t)<1f) {
                ellipse(cx,cy,r*.89f,if(p.solid(t)) GOLD else Color.WHITE,.46f+.42f*sin(t*15))
            }
            PlatformKind.PORTAL,PlatformKind.TURNING -> {
                ellipse(cx,cy,r*(.54f+.36f*(t%1)),AQUA,1-t%1,.033f)
                if(fx) repeat(8) { i ->
                    val a=t*2+i*.7854f
                    light(cx+cos(a)*r*.87f,cy+sin(a)*r*.51f-r*((t+i*.392f)%1),.09f*r,.14f*r,.84f)
                }
            }
            PlatformKind.FRAGILE -> if (current) {
                val rest=(t-g.landedAt)/2.3f
                ellipse(cx,cy,r*.813f,Color.RED,rest,.022f,360*(1-rest).sat())
                repeat(6) { i ->
                    val a=i*1.0472f
                    paint.color=0xaf812e25.toInt()
                    paint.strokeWidth=u*.014f
                    drawLine(cx,cy,cx+cos(a)*r*rest,cy+sin(a)*r*rest*.61f,paint)
                }
            }
            else -> Unit
        }
        if (model==8 && depth>0f) ellipse(cx,cy,r*.38f,AQUA,depth*5,.024f)
        if (fx && model==13) repeat(4) {
            val f=(t*.72f+it*.23f)%1
            light(cx+(.22f*sin(5*f+it)+.49f)*r,cy-f*r,r*.113f,r*.29f,.69f*(1-f))
        }
        if (model==16) ellipse(cx,cy,r*(.8f+.36f*(t*2%1)),AQUA,1-t*2%1)
        if (target && p.solid(t)) {
            ellipse(cx,cy,r*.36f,INK,.27f,.044f)
            ellipse(cx,cy,r*.36f,Color.WHITE,.94f)
        }
        if (g.next.size>1 && p!==g.previous && !current) {
            caption((if (pos.x>g.current.center.x) "右" else "左") + if (p.bonus>0) " +3" else "",
                cx,cy-r*1.07f,.203f,if (target) GOLD else Color.WHITE)
        }
        val d=p.clearance(g.position,t)
        if (d>-.07f && p.solid(t) && g.height>=-.19f) {
            val h=g.height.coerceAtLeast(0f)
            shade(x(g.position)+h*u*.065f,y(g.position,-depth)+.023f*u,u*(.267f+h*.079f),
                alpha*(1-h*.59f).sat()*.85f*((d+.07f)*11).sat())
        }
    }

    private fun Canvas.hero(g:JumpGame,skin:JumpSkin,level:Float,plate:CampusPlate,m:Models,fx:Boolean) {
        val t=g.time
        val cx=x(g.position)
        val cy=y(g.position,level)
        val s=if (g.avatarFacingRight) 1f else -1f
        val air=g.phase==JumpPhase.AIRBORNE
        val q=g.charge
        val f=g.flightProgress
        val land=t-(g.touchdown?.time ?: -1f)
        val portal=t-(g.portalExit?.time ?: -1f)
        val falling=g.phase==JumpPhase.FALLING || g.phase==JumpPhase.FINISHED
        val squash=if(land<.32f) sin(land*27f)*exp(-land*10f)*.267f else 0f
        val entrance=(1-exp(-10*t)*cos(14*t)).coerceAtLeast(.04f)
        val stretch=.017f*sin(3.6f*t)-q*.303f-squash+if(air) .215f*exp(-f*6) else 0f
        // Depth is derived from the fixed-step trajectory, never from rendered frame count.
        val drop=if(falling) (-level/1.66f).sat() else 0f
        val edge=if(falling) g.edgeContact else null
        val tip=if(edge!=null) ((t-edge.time)/.23f).sat() else 0f
        val lean=tip*tip*(3-2*tip)
        val size=u*(if(skin==JumpSkin.ROBOT) 1.04f else 1.10f)*entrance
        val fade=((drop-.48f)/.52f).sat()
        val visibility=1-fade*fade*(3-2*fade)
        val warp=if (portal<.31f) (.1f+portal*3).sat() else 1f
        val robot=skin==JumpSkin.ROBOT
        val atlas=if (air) m.flips.getValue(skin) else m.heroes.getValue(skin)
        val frame=when {
            falling -> 18
            q>.5f -> 16
            land<.48f && g.touchdown?.centered==true -> 17
            air -> (16-(f*f*(3-2*f)*16).roundToInt())%16
            t%4.2f>4.041f -> 19
            t%5f in 2.6f..3.15f -> 1
            else -> 0
        }
        if (fx && g.phase==JumpPhase.SLIDING) {
            repeat(13) { i ->
                val v=(t*3f+i*.183f)%1
                val a=i*2.4f
                val px=cx-s*u*v*.504f+u*.192f*cos(a)
                val py=cy+u*(v*.281f+sin(a)*.094f)
                paint.color=0xffccffff.toInt()
                paint.alpha=(255*(1-v)).toInt()
                paint.strokeWidth=u*.016f
                drawLine(px,py,px+s*u*.052f,py-u*.043f,paint)
            }
        }
        if (g.canRelease) {
            val r=u*(.38f+.07f*q)
            ellipse(cx,cy,r,INK,.32f,.055f)
            ellipse(cx,cy,r,if(q>=.995f) GOLD else AQUA,1f,.039f,360*q)
            if(q>=.99f) light(cx,cy-u*.27f,u*.67f,u*.67f,.57f+.21f*sin(17*t))
            if(fx) repeat(16) { i ->
                val a=t*3+i*2.399f
                val v=(t*1.6f+i*.318f)%1
                light(cx+cos(a)*r*(1-v),cy-r*(sin(a)*.6f+v),u*.042f,u*.061f,q)
            }
        }
        if(fx && (air || g.phase==JumpPhase.SLIDING)) repeat(9) { i ->
            val d=(i+1)*.057f*u
            light(cx-s*d,cy+d*(if(air) 1-2*f else .21f),d*.18f,d*.18f,1-i*.1f)
        }
        if(air && robot && fx) for (i in 0..1)
            light(cx+(i-.5f)*u*.24f,cy+u*.04f,u*.112f,u*.27f,.965f)
        save()
        translate(cx,cy+u*drop*drop*.83f)
        if (falling) {
            // Roll off the rim around the contact foot, then tumble about the centre of mass.
            val direction=if (edge!=null && x(edge.position)<x(edge.platform.position(edge.time))) -1f
                else if(edge!=null) 1f else s
            val pivot=size*.168f*direction
            rotate(direction*(54f*lean-6f*sin(tip*6.283f)),pivot,0f)
            val centre=-size*.377f
            translate(0f,centre)
            rotate(direction*(if(edge!=null) 127f else 164f)*drop)
            val shrink=1-.61f*drop
            scale(s*shrink,shrink)
            translate(0f,-centre)
        } else {
            rotate(s*(if(air) 13f*sin(6.28f*f) else if(g.phase==JumpPhase.SLIDING) -14f else q*7))
            scale(s*(1-stretch*.463f)*warp,1+stretch)
        }
        val cols=if (air) 4 else 5
        val cell=atlas.width/cols
        val l=frame%cols*cell
        val b=frame/cols*cell
        src.set(l,b,l+cell,b+cell)
        sprite(atlas,-size/2,-size*.877f,size,size,visibility,src,plate.tint)
        restore()
        if (fx) {
            g.takeoff?.let { burst(it,t,false) }
            g.touchdown?.let { burst(it,t,true) }
            g.portalExit?.let { burst(it,t,true) }
        }
    }

    private fun Canvas.burst(hit: JumpContact,t:Float,landing:Boolean) {
        val a=(t-hit.time)/.54f
        if (a !in 0f..1f) return
        val cx=x(hit.position)
        val cy=y(hit.position)
        val special=hit.centered || hit.platform.kind==PlatformKind.PORTAL
        val color=if(special) GOLD else Color.WHITE
        ellipse(cx,cy,u*(.177f+.64f*a),color,(1-a)*.83f,.025f)
        repeat(if (special) 22 else 9) {i ->
            val theta=i*2.39996f
            val d=(.26f+a*(.332f+i%4*.084f))*u
            val px=cx+cos(theta)*d
            val py=cy+sin(theta)*d*.52f-u*a*(1-a)*(if(landing) 2.7f else .66f)
            paint.color=color
            paint.alpha=((1-a)*255).toInt()
            val r=u*(1-a)*.038f
            drawCircle(px,py,r,paint)
            if(special) {
                paint.strokeWidth=r*.474f
                drawLine(px,py-r*2.7f,px,py+r*2.7f,paint)
                drawLine(px-r*2,py,px+r*2,py,paint)
            }
        }
    }
}
