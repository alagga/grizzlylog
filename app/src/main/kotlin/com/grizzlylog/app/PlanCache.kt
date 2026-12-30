package com.grizzlylog.app

import android.content.Context
import android.util.AtomicFile
import com.grizzlylog.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class CachedPlan(val sheet:String,val tab:SheetTab,val tabs:List<SheetTab>,val data:ImportedGrid,val names:Map<Pair<Int,Int>,String>,val fetchedAt:Long=0L)
class PlanCache(context:Context,path:String="last-plan-v1.json") {
    private val file=AtomicFile(File(context.filesDir,path).apply { parentFile?.mkdirs() })
    private fun pairs(v:Set<Pair<Int,Int>>)=JSONArray(v.map { JSONArray(listOf(it.first,it.second)) })
    fun encode(p:CachedPlan):JSONObject {
        val g=p.data.grid
        return JSONObject().put("fetchedAt",p.fetchedAt).put("sheet",p.sheet).put("tab",JSONObject().put("id",p.tab.id).put("name",p.tab.name))
            .put("structureChecked",true)
            .put("tabs",JSONArray(p.tabs.map { JSONObject().put("id",it.id).put("name",it.name) }))
            .put("rows",JSONArray(g.rows.map { JSONArray(it.dropLastWhile { v->v.isEmpty() }) }))
            .put("hiddenRows",JSONArray(g.hiddenRows.toList())).put("hiddenColumns",JSONArray(g.hiddenColumns.toList()))
            .put("merges",JSONArray(g.merges.map { JSONArray(listOf(it.firstRow,it.lastRow,it.firstColumn,it.lastColumn)) }))
            .put("dates",pairs(g.dateCells)).put("confirmedNonDates",pairs(g.confirmedNonDateCells)).put("literalRpeText",pairs(g.literalRpeTextCells)).put("red",pairs(p.data.redCells))
            .put("links",JSONArray(p.data.links.map { (k,v)->JSONArray(listOf(k.first,k.second,JSONArray(v))) }))
            .put("names",JSONArray(p.names.map { (k,v)->JSONArray(listOf(k.first,k.second,v)) }))
    }
    @Synchronized fun save(p:CachedPlan) {
        val o=encode(p)
        val out=file.startWrite()
        try { out.write(o.toString().toByteArray(Charsets.UTF_8));file.finishWrite(out) }
        catch(e:Throwable) { file.failWrite(out);throw e }
    }
    @Synchronized fun fetchedAt():Long? {
        if(!file.baseFile.exists()) return null
        return android.util.JsonReader(file.openRead().reader(Charsets.UTF_8)).use { r->
            r.beginObject()
            if(r.hasNext() && r.nextName()=="fetchedAt") r.nextLong() else null
        }
    }
    @Synchronized fun read():CachedPlan? {
        if(!file.baseFile.exists()) return null
        return decode(JSONObject(file.readFully().toString(Charsets.UTF_8)))
    }
    fun decode(o:JSONObject):CachedPlan {
        fun list(k:String)=o.getJSONArray(k).let { a->(0 until a.length()).map { a.get(it) } }
        fun ints(k:String)=list(k).map { (it as Number).toInt() }.toSet()
        fun pairs(k:String)=list(k).map { it as JSONArray }.map { it.getInt(0) to it.getInt(1) }.toSet()
        fun tab(v:JSONObject)=SheetTab(v.getInt("id"),v.getString("name"))
        val grid=Grid(list("rows").map { (it as JSONArray).let { a->(0 until a.length()).map { a.getString(it) } } },
            ints("hiddenRows"),ints("hiddenColumns"),list("merges").map { it as JSONArray }.map { MergeRegion(it.getInt(0),it.getInt(1),it.getInt(2),it.getInt(3)) },pairs("dates"),if(o.has("confirmedNonDates")) pairs("confirmedNonDates") else emptySet(),if(o.has("literalRpeText")) pairs("literalRpeText") else emptySet())
        val links=list("links").map { it as JSONArray }.associate { a->
            (a.getInt(0) to a.getInt(1)) to a.getJSONArray(2).let { x->(0 until x.length()).map { x.getString(it) } }.mapNotNull(ExerciseLinks::safe)
        }
        val names=list("names").map { it as JSONArray }.associate { (it.getInt(0) to it.getInt(1)) to it.getString(2) }
        val active=tab(o.getJSONObject("tab"))
        val tabs=list("tabs").map { tab(it as JSONObject) }
        // Old snapshots contain unfiltered workbook tabs. Preserve known offline blocks
        // until the first structural refresh, without promoting unknown helper sheets.
        val checked=if(o.optBoolean("structureChecked")) tabs else tabs.filter {
            it.id==active.id || PlanSelection.number(it.name)!=null ||
                it.name.trim().equals("Post Wettkampf",true) || it.name.trim().equals("Übergangswoche",true)
        }
        return CachedPlan(o.getString("sheet"),active,checked,ImportedGrid(grid,pairs("red"),links),names,o.optLong("fetchedAt",0))
    }
}
