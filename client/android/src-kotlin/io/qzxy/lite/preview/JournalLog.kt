// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.app.*
import android.content.Context
import android.database.sqlite.*
import android.os.*
import java.time.*
import java.util.concurrent.Executors
import kotlinx.coroutines.*
import org.json.JSONArray
import java.io.*


private class LogDb(c:Context):SQLiteOpenHelper(c,"journal.db",null,1) {
    override fun onCreate(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE visits(d TEXT,m INTEGER,s INTEGER,k TEXT,t INTEGER,e TEXT,g INTEGER,p INTEGER)")
        db.execSQL("CREATE INDEX byDay ON visits(d)")
    }
    override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int) = error("Unsupported journal schema")
}

internal object JournalLog:Application.ActivityLifecycleCallbacks {
    private val queue = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob()+queue)
    private lateinit var db:LogDb
    private val active = mutableSetOf<Activity>()
    private var session=0L
    private var lastStop=-60000L
    private var tick=0L
    private var wall=0L
    private var zone=ZoneId.systemDefault()
    private var feature=""
    private var home=""
    private var round=0L
    private var playing=false
    private var points=0
    private val handler=Handler(Looper.getMainLooper())
    private val heartbeat=object:Runnable {
        override fun run() {
            if(active.isEmpty()) return
            flush()
            handler.postDelayed(this,30000)
        }
    }
    fun start(a:Activity) {
        if(!::db.isInitialized) {
            db=LogDb(a.applicationContext)
            a.application.registerActivityLifecycleCallbacks(this)
        }
        a.window.decorView.post { if(!a.isFinishing && !a.isDestroyed && a.window.decorView.isShown && a !in active) onActivityResumed(a) }
    }
    private fun insert(v:Visit) {
        db.writableDatabase.execSQL("INSERT INTO visits VALUES(?,?,?,?,?,?,?,?)",
            arrayOf<Any>(v.date.toString(),v.minute,v.session,v.key,v.duration,v.event,v.game,v.score))
    }
    private fun record(at:ZonedDateTime,ms:Long,event:String) {
        val row=Visit(at.toLocalDate(),at.hour*60+at.minute,session,feature,ms,event,
            if(playing || event=="game" || event=="score") round else 0,points)
        scope.launch { runCatching { insert(row) } }
    }
    fun flush(event:String="") {
        val now=SystemClock.elapsedRealtime()
        if(active.isNotEmpty()) {
            var left=(now-tick).coerceAtLeast(0)
            var at=Instant.ofEpochMilli(wall).atZone(zone)
            while(left>0) {
                val part=minOf(left,Duration.between(at,at.truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1)).toMillis().coerceAtLeast(1))
                record(at,part,"")
                left-=part
                at=at.plus(Duration.ofMillis(part))
            }
        }
        tick=now
        wall=System.currentTimeMillis()
        zone=ZoneId.systemDefault()
        if(event.isNotEmpty()) record(Instant.ofEpochMilli(wall).atZone(zone),0,event)
    }
    fun resetSession() {
        session=System.currentTimeMillis()
        flush("open")
    }
    fun enter(key:String) {
        flush()
        feature=key
        flush("tap")
        if(key in external) feature=home
    }
    fun tab(index:Int) {
        val next=listOf("today","week","account").getOrNull(index)?:""
        if(home!=next) {
            home=next
            if(next=="week") enter(next) else back()
        }
    }
    fun back() { flush(); feature=home }
    fun game(id:Long,running:Boolean,score:Int) {
        if(id==round && playing==running && points==score) return
        flush()
        val fresh=id!=round
        val changed=score!=points
        round=id
        points=score
        playing=running
        if(fresh || changed) flush(if(fresh) "game" else "score")
    }
    override fun onActivityResumed(a:Activity) {
        if(a in active) return
        if(active.isEmpty()) {
            flush()
            val fresh=tick-lastStop>30000 || session==0L
            if(fresh) session=System.currentTimeMillis()
            active.add(a)
            flush(if(fresh) "open" else "resume")
            handler.postDelayed(heartbeat,30000)
        } else active.add(a)
        if(a is TimetableActivity && feature!="journal") back()
    }
    override fun onActivityPaused(a:Activity) {
        if(a !in active) return
        flush()
        active.remove(a)
        if(active.isEmpty()) { lastStop=tick; handler.removeCallbacks(heartbeat) }
    }
    override fun onActivityDestroyed(a:Activity) { onActivityPaused(a) }
    override fun onActivityCreated(a:Activity,b:Bundle?) {}
    override fun onActivityStarted(a:Activity) {}
    override fun onActivityStopped(a:Activity) {}
    override fun onActivitySaveInstanceState(a:Activity,b:Bundle) {}

    suspend fun read()=withContext(queue) {
        buildList {
            db.readableDatabase.rawQuery("SELECT * FROM visits ORDER BY rowid",null).use { c ->
                while(c.moveToNext()) add(Visit(LocalDate.parse(c.getString(0)),c.getInt(1),c.getLong(2),
                    c.getString(3),c.getLong(4),c.getString(5),c.getLong(6),c.getInt(7)))
            }
        }
    }
    suspend fun manage(c:Context,action:String)=withContext(queue) {
        val file=android.util.AtomicFile(File(c.filesDir,"semester-v1.json"))
        if(action=="备份") {
            val rows=JSONArray()
            read().forEach { rows.put(JSONArray(listOf(it.date.toString(),it.minute,it.session,it.key,it.duration,it.event,it.game,it.score))) }
            val stream=file.startWrite()
            try { stream.write(rows.toString().toByteArray()); file.finishWrite(stream) }
            catch(e:Exception) { file.failWrite(stream); throw e }
        } else {
            val rows=if(action=="恢复") JSONArray(file.readFully().decodeToString()) else JSONArray()
            val sql=db.writableDatabase
            sql.beginTransaction()
            try {
                sql.delete("visits",null,null)
                for(i in 0 until rows.length()) {
                    val r=rows.getJSONArray(i)
                    insert(Visit(LocalDate.parse(r.getString(0)),r.getInt(1).also { require(it in 0..1439) },
                        r.getLong(2),r.getString(3),r.getLong(4),r.getString(5),r.getLong(6),r.getInt(7)))
                }
                sql.setTransactionSuccessful()
            } finally { sql.endTransaction() }
        }
    }
}
internal val external=setOf("pay","parcel","scan","school","globe")
