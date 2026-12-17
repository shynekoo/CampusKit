// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.content.Context
import java.time.LocalDate
import org.json.JSONArray

internal fun books(c:Context,rows:List<Visit>,now:LocalDate):List<Book> {
    val prefs=c.getSharedPreferences("journal",0)
    val tables=TimetableStore.tables(c).sortedBy { it.id==TimetableStore.currentId(c) }
    val plans=mutableMapOf<Int,Pair<LocalDate,List<CourseDay>>>()
    for(table in tables) runCatching {
        val t=TimetableStore.open(c,table.id)
        val monday=LocalDate.parse(t.getString("monday",""))
        val courses=JSONArray(t.getString("courses","[]"))
        val list=buildList {
            for(i in 0 until courses.length()) {
                val v=courses.getJSONObject(i)
                val first=v.getInt("first")
                for(w in 1..CoursePickers.LAST_WEEK) if(CourseWeeks.includes(v,w)) {
                    add(CourseDay(monday.plusWeeks(w-1L).plusDays(v.getLong("day")),w,v.getString("name"),
                        v.optString("room").trim(),first,v.getInt("last"),ClassTimes.start(first)))
                }
            }
        }
        plans[term(monday)]=monday to list
    }
    val ids=(rows.map { term(it.date) }+plans.keys+term(now)).toSet()
    return ids.sortedDescending().map { id ->
        val plan=plans[id]
        val start=plan?.first?:LocalDate.of(id/2,if(id%2==1) 9 else 2,if(id%2==1) 1 else 16)
        val from=LocalDate.parse(prefs.getString("from$id",start.toString()))
        val to=LocalDate.parse(prefs.getString("to$id",start.plusDays(139).toString()))
        Book(id,from,to,plan?.second.orEmpty())
    }.sortedByDescending { if(now in it.from..it.to) 2 else if(now>it.to) 1 else 0 }
}
