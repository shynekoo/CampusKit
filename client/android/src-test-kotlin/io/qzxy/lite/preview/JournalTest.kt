// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import java.time.LocalDate

fun main() {
    val slices=mutableListOf<Pair<Int,Long>>()
    splitHours(java.time.ZonedDateTime.parse("2026-12-31T23:59:59+08:00"),3603000) { t,n ->
        slices.add(t.hour to n)
    }
    check(slices==listOf(23 to 1000L,0 to 3600000L,1 to 2000L))
    val d=LocalDate.of(2026,9,1)
    val b=Book(term(d),d,d.plusDays(139),emptyList())
    check(term(d)==term(LocalDate.of(2027,1,1)))
    check(letters.size==17 && letters.all { it.distinct().size==5 })
    for(kind in titles.indices) {
        val n=when(kind) {16->1;11->30;10->12;9,15->24;14->12;else->8}
        val rows=mutableListOf<Visit>()
        for(i in 0 until n) {
            val h=when(kind) {0->6;1->2;12->12;13->i+9;else->10+i%3}
            val day=d.plusDays((if(kind==9)i%4 else i).toLong())
            val v=Visit(day,h*60,i.toLong(),"",if(kind==9)1500 else 65000,"open",if(kind==8 || (kind==7 && i==0))i+1L else 0,if(kind==7)240 else 0)
            rows.add(v)
            val k=when(kind) {
                in 2..6 -> listOf("week","room","pay","scan","parcel")[kind-2]
                10 -> if(i<12) "key$i" else "key0"
                15 -> "key${i%6}"
                else -> ""
            }
            if(k!="") rows.add(v.copy(key=k,event="tap",duration=0))
        }
        if(kind==14) rows.add(0,rows.first().copy(date=d.minusYears(2)))
        val r=Report(b,rows,d.plusDays(29))
        check(r.personality==kind) { "$kind -> ${r.personality}" }
        check(r.hours.sum()==r.total && r.opens==n)
        check(r.days==if(kind==9)4 else n)
    }
    val a=CourseDay(d,1,"数学","A",1,1,"08:30")
    val split=b.copy(courses=listOf(a,a,a.copy(first=2,last=2),a.copy(date=b.to.plusDays(1))))
    val visits=listOf(Visit(d,1379,1,"week",60000,"open",0,0),
        Visit(d.plusDays(1),12,2,"week",20000,"open",0,0),
        Visit(d.plusDays(1),440,3,"room",30000,"open",0,0),
        Visit(b.to.plusDays(1),0,4,"room",12000,"open",0,0))
    val sample=Report(split,visits,b.to)
    check(sample.periods==2 && sample.lessons.size==1)
    check(sample.days==2 && sample.total==110000L && sample.longest==60000L)
    check(sample.latest=="00:12" && sample.earliest=="07:20")
    check(letters.flatten().distinct().size==85)
    check(letters.flatten().all { text -> text.count { it in '一'..'龥' } in 50..80 })
    println("17 journal profiles passed")
}
