package com.grizzlylog.app

import android.content.Context
import android.content.SharedPreferences
import com.grizzlylog.core.SpreadsheetLink
import org.json.JSONArray
import org.json.JSONObject

/** Portable, bounded, additive application backup. Never contains OAuth tokens,
 * signing material, video files or write ownership journals. Cached grids are
 * structured training snapshots, NOT full-fidelity native Excel workbooks. */
class PlanLibraryBackup(context:Context,private val settings:SharedPreferences) {
    private val cache=PlanCache(context)
    private val archive=BlockArchive(context)
    private val library=StatisticsArchive(context)
    private val local=LocalTraining(context)
    private val visibility=context.getSharedPreferences("plan_visibility_v1",Context.MODE_PRIVATE)
    private val statsUi=context.getSharedPreferences("statistics_ui",Context.MODE_PRIVATE)
    companion object { const val MAX_BYTES=48_000_000;private const val FORMAT="grizzlylog-full-v2" }
    private fun array(a:JSONArray)= (0 until a.length()).map { a.getJSONObject(it) }
    fun export(active:CachedPlan?,title:String):String {
        val records=library.retainedPlans().associateBy { it.id }.toMutableMap()
        if(active!=null) records[active.sheet]=library.connectedSnapshot(active,archive,title)
        val config=JSONObject()
        for(key in listOf("rest_enabled","rest_asked","custom_tabs","auto_sync_paused")) {
            if(settings.contains(key)) config.put(key,settings.getBoolean(key,false))
        }
        config.put("coverage_suppressed",statsUi.getBoolean("coverage_suppressed",false))
        val training=local.export()
        require(training.length<=12_000_000)
        val root=JSONObject().put("format",FORMAT).put("training",JSONObject(training)).put("settings",config)
            .put("active",active?.sheet ?: JSONObject.NULL).put("activeTab",active?.tab?.id ?: JSONObject.NULL)
            .put("sources",JSONArray(records.values.map { p->JSONObject().put("id",p.id).put("title",p.title).put("total",p.total)
                .put("enabled",!visibility.getBoolean(p.id,false)).put("snapshots",JSONArray(p.snapshots.map(cache::encode))) }))
        return root.toString().also { require(it.toByteArray(Charsets.UTF_8).size<=MAX_BYTES) }
    }
    /** Validate every source and workout before writing. Restore adds missing
     * records and never replaces an existing connected plan or cached block. */
    fun restore(raw:String,allowConnect:Boolean):Int {
        require(raw.toByteArray(Charsets.UTF_8).size<=MAX_BYTES)
        val root=JSONObject(raw)
        if(root.getString("format")=="grizzlylog-v1") return local.restore(raw)
        require(root.getString("format")==FORMAT)
        val training=root.getJSONObject("training");require(training.getString("format")=="grizzlylog-v1")
        val workouts=training.getJSONArray("sessions");require(workouts.length()<=5000)
        val sessions=array(workouts).map { LocalSession.read(it) };require(sessions.map { it.id }.distinct().size==sessions.size)
        if(training.has("competitions")) CompetitionStore.decode(training.getJSONArray("competitions"))
        val sourceArray=root.getJSONArray("sources");require(sourceArray.length()<=100)
        val sourceObjects=array(sourceArray)
        val records=sourceObjects.map { s->
            val id=s.getString("id");val title=s.getString("title");val total=s.getInt("total")
            require(SpreadsheetLink.parse(id)==id && title.isNotBlank() && title.length<=200 && total in 0..500)
            val a=s.getJSONArray("snapshots");require(a.length()<=total)
            val plans=array(a).map { o->
                val p=cache.decode(o)
                require(p.sheet==id && p.tab.id>=0 && p.tab.name.length in 1..200 &&
                    p.tabs.size<=500 && p.data.grid.rows.size<=20000 && p.data.grid.width<=1000 &&
                    p.tabs.any { it==p.tab })
                p
            }
            require(plans.map { it.tab.id }.distinct().size==plans.size)
            RetainedPlan(id,title,total,plans)
        }
        require(records.map { it.id }.distinct().size==records.size)
        val active=root.optString("active").takeIf { !root.isNull("active") && it.isNotBlank() }
        val selected=if(active!=null) {
            val record=records.single { it.id==active }
            record.snapshots.single { it.tab.id==root.getInt("activeTab") }
        } else null
        val config=root.getJSONObject("settings")
        for(key in listOf("rest_enabled","rest_asked","custom_tabs","coverage_suppressed"))
            if(config.has(key)) require(config.get(key) is Boolean)
        require(training.toString().length<=12_000_000)
        // All parsing completed. Non-destructive merges; a partial I/O failure
        // does not delete existing data or switch the active connection.
        for(record in records) library.retain(record,preferExisting=true)
        val count=local.restore(training.toString())
        val ve=visibility.edit()
        for(s in sourceObjects) if(!visibility.contains(s.getString("id")))
            ve.putBoolean(s.getString("id"),!s.optBoolean("enabled",true))
        check(ve.commit())
        val edit=settings.edit()
        for(key in listOf("rest_enabled","rest_asked","custom_tabs"))
            if(config.has(key)) edit.putBoolean(key,config.getBoolean(key))
        if(config.has("coverage_suppressed")) check(statsUi.edit().putBoolean("coverage_suppressed",config.getBoolean("coverage_suppressed")).commit())
        // Restore never grants write authority or imports a foreign journal.
        edit.putBoolean("auto_sync_paused",true)
        if(allowConnect && selected!=null) {
            val record=records.single { it.id==selected.sheet }
            for(p in record.snapshots) archive.save(p)
            cache.save(selected)
            edit.putString("sheet_link","https://docs.google.com/spreadsheets/d/"+selected.sheet+"/edit")
            edit.putString("connected_title",record.title)
        }
        check(edit.commit())
        return count
    }
}
