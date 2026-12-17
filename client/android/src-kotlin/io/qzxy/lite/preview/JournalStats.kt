// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import java.time.*
import java.time.temporal.ChronoUnit
import kotlin.math.*

/** Assign elapsed time along the instant timeline, including repeated DST hours. */
internal inline fun splitHours(start:ZonedDateTime,elapsed:Long,emit:(ZonedDateTime,Long)->Unit) {
    var left=elapsed
    var at=start
    while(left>0) {
        val next=at.truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1)
        val part=minOf(left,Duration.between(at,next).toMillis().coerceAtLeast(1))
        emit(at,part)
        left-=part
        at=at.plus(Duration.ofMillis(part))
    }
}

internal data class Visit(val date:LocalDate, val minute:Int, val session:Long, val key:String,
    val duration:Long, val event:String, val game:Long, val score:Int)

internal val titles="晨光追逐者 深夜漫游者 时间规划师 自习室常客 干饭急先锋 沐浴艺术家 快递收藏家 跳跃大师 快乐至上主义者 效率至上主义者 校园探索家 全勤陪伴者 规律生活家 随性自由人 默契老朋友 六边形战士 初来乍到的新朋友".split(" ")
internal data class CourseDay(val date:LocalDate,val week:Int,val name:String,val room:String,val first:Int,val last:Int,val start:String)
internal data class Book(val id:Int,val from:LocalDate,val to:LocalDate,val courses:List<CourseDay>) {
    val fall=id%2==1
    private val year=(id-1)/2
    val label="$year—${year+1} 学年 · 第${if(fall) "一" else "二"}学期"
}
internal fun term(d:LocalDate)=2*d.year+when(d.monthValue) { 1 -> -1; in 2..7 -> 0; else -> 1 }
internal data class Rank(val key:String,val count:Int,val ms:Long)

internal class Report(val book:Book,all:List<Visit>,today:LocalDate) {
    private val visits=all.filter { it.date in book.from..book.to }
    val first=all.minOfOrNull { it.date }?.takeIf { it<=minOf(book.to,today) }
    val span=first?.let { ChronoUnit.DAYS.between(it,minOf(book.to,today))+1 }?:0
    val dates=visits.map { it.date }.toSet()
    val days=dates.size
    val elapsed=(ChronoUnit.DAYS.between(book.from,minOf(today,book.to))+1).coerceAtLeast(1)
    val total=visits.sumOf { it.duration }
    val sessions=visits.groupBy { it.session }
    val opens=visits.count { it.event=="open" }
    val longest=sessions.values.maxOfOrNull { list -> list.sumOf { it.duration } }?:0
    val hours=LongArray(24).apply { visits.forEach { this[it.minute/60]+=it.duration } }
    val peak=hours.indices.maxByOrNull { hours[it] }?:0
    private val starts=visits.filter { it.event=="open" || it.event=="resume" }.map { it.minute }.sortedBy { (it+1200)%1440 }
    fun clock(m:Int?)=if(m==null) "—" else "%02d:%02d".format(m/60,m%60)
    val earliest=clock(starts.firstOrNull())
    val latest=clock(starts.lastOrNull())
    val ranks=visits.filter { it.key !in setOf("","today","account","journal") }.groupBy { it.key }.map { (key,v) ->
        Rank(key,v.count { it.event=="tap" },v.sumOf { it.duration })
    }.sortedByDescending { it.count }
    val games=visits.filter { it.game!=0L }.groupBy { it.game }
    val gameTime=games.values.flatten().sumOf { it.duration }
    val scores=games.values.map { list -> list.maxOf { it.score } }
    val best=scores.maxOrNull()?:0
    val lessons=book.courses.filter { it.date in book.from..book.to }.distinct()
        .sortedWith(compareBy({ it.date },{ it.name },{ it.room },{ it.first }))
        .fold(mutableListOf<CourseDay>()) { acc,v ->
            val prev=acc.lastOrNull()
            if(prev!=null && prev.date==v.date && prev.name==v.name && prev.room==v.room &&
                v.first<=prev.last+1 && v.first !in listOf(5,9)) {
                acc[acc.lastIndex]=prev.copy(last=maxOf(prev.last,v.last))
            } else acc.add(v)
            acc
        }
    val periods=lessons.sumOf { it.last-it.first+1 }
    val busy=lessons.groupBy { it.week }.maxByOrNull { (_,v)->v.sumOf { it.last-it.first+1 } }?.key
    val room=lessons.map { it.room }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    val personality by lazy { score() }
    private fun score():Int {
        if(days<3 || starts.size<5) return 16
        val weights=DoubleArray(16)
        fun offer(i:Int,eligible:Boolean,value:Double) { if(eligible) weights[i]=value.coerceIn(0.0,1.0) }
        fun frequency(range:IntRange)=starts.count { it/60 in range }.toDouble()/starts.size
        val morning=frequency(5..8)
        val night=frequency(22..23)+frequency(0..3)
        val sample=min(1.0,starts.size/30.0)
        offer(0,morning>=.4,.85*morning+.15*sample)
        offer(1,night>=.4,.85*night+.15*sample)
        val taps=ranks.sumOf { it.count }.coerceAtLeast(1)
        listOf("week","room","pay","scan","parcel").forEachIndexed { i,k ->
            val n=ranks.find { it.key==k }?.count?:0
            offer(i+2,n>=4,.8*n/taps+.2*min(1.0,n/20.0))
        }
        offer(7,best>=60,.65+.25*min(1.0,best/200.0)+.1*min(1.0,games.size/10.0))
        offer(8,gameTime>=60000,.85*gameTime/total.coerceAtLeast(1)+.15*min(1.0,games.size/8.0))
        val mean=total/sessions.size.coerceAtLeast(1)
        offer(9,opens>=15 && mean in 1..30000,.65*min(1.0,opens/(4.0*days))+.35*(1-mean/30000.0))
        val mix=ranks.filter { it.count>0 }
        offer(10,mix.size>=6,.6*min(1.0,mix.size/12.0)+.25*sample)
        val density=days.toDouble()/elapsed
        offer(11,elapsed>=14 && density>=.65,.8*density+.12*sample)
        val regular=(0..23).maxOf { frequency(it..it) }
        offer(12,days>=5 && regular>=.45,.72*regular+.12*sample)
        val variety=starts.map { it/60 }.distinct().size
        offer(13,variety>=4,.35+.4*min(1.0,variety/16.0)+.1*(1-regular))
        offer(14,span>=180 && days>=10,.5+.32*min(1.0,span/500.0)+.18*density)
        val entropy=-mix.sumOf { val p=it.count.toDouble()/taps; p*ln(p) }
        offer(15,mix.size>=6 && taps>=18,.8*entropy/ln(mix.size.coerceAtLeast(2).toDouble())+.15*sample)
        return weights.indices.maxByOrNull { weights[it] }?.takeIf { weights[it]>0 }?:13
    }
}
