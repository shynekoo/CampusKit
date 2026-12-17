// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import java.time.LocalDate

fun main() {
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
    println("17 journal profiles passed")
}
