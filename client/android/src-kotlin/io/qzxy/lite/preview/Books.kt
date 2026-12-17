// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.content.Context
import java.time.LocalDate
import org.json.JSONArray

/** The active timetable wins when two plans describe the same semester. */
internal suspend fun books(c:Context,rows:List<Visit>,now:LocalDate):List<Book> {
    val prefs=c.getSharedPreferences("journal",0)
    val tables=TimetableStore.tables(c).sortedBy { it.id==TimetableStore.currentId(c) }
    val live=mutableMapOf<Int,Pair<LocalDate,String>>()
    for(table in tables) runCatching {
        val t=TimetableStore.open(c,table.id)
        val monday=LocalDate.parse(t.getString("monday",""))
        val raw=t.getString("courses","[]")?:"[]"
        require(JSONArray(raw).length()<=500)
        live[term(monday)]=monday to raw
    }
    val plans=JournalLog.archive(live)
    val ids=(rows.map { term(it.date) }+plans.keys+term(now)).toSet()
    val sorted=ids.sorted().map { id ->
        val plan=plans[id]
        val start=plan?.first?:LocalDate.of(id/2,if(id%2==1) 9 else 2,if(id%2==1) 1 else 16)
        val from=LocalDate.parse(prefs.getString("from$id",start.toString()))
        val to=LocalDate.parse(prefs.getString("to$id",start.plusDays(139).toString()))
        val courses=JSONArray(plan?.second?:"[]")
        val list=buildList {
            for(i in 0 until courses.length()) runCatching {
                val v=courses.getJSONObject(i)
                val first=v.getInt("first")
                for(w in 1..CoursePickers.LAST_WEEK) if(CourseWeeks.includes(v,w)) {
                    add(CourseDay(start.plusWeeks(w-1L).plusDays(v.getLong("day")),w,v.getString("name"),
                        v.optString("room").trim(),first,v.getInt("last"),ClassTimes.start(first)))
                }
            }
        }
        Book(id,from,to,list)
    }
    return sorted.mapIndexed { index,b ->
        val next=sorted.getOrNull(index+1)
        if(next!=null && b.to>=next.from) b.copy(to=next.from.minusDays(1)) else b
    }.sortedByDescending { it.id }.sortedByDescending {
        if(now in it.from..it.to) 2 else if(now>it.to) 1 else 0
    }
}
