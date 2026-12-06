package com.grizzlylog.app

import android.content.Context
import com.grizzlylog.core.*
import org.json.JSONObject
import java.security.MessageDigest

/** First observed completed cell names, independent of later plan refresh. Preview only.
 * Coordinates are not stable IDs. Exact value match is required; changed observations are
 * retained separately rather than overwritten. Full Room history and manual review follow.
 */
class HistoryStore(context: Context) {
    private val prefs=context.getSharedPreferences("history_observations_v1",Context.MODE_PRIVATE)
    private fun hash(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
    fun capture(sheet:String, tab:Int, data:ImportedGrid): Map<Pair<Int,Int>,String> {
        val result=mutableMapOf<Pair<Int,Int>,String>()
        val edit=prefs.edit()
        val grid=data.grid
        for(day in GridDiscovery.discover(grid).days) {
            val anchor=(0 until grid.width).firstOrNull { grid.cell(day.headerRow,it).equals("Order",true) } ?: continue
            for(week in day.weeks) for(row in week.visibleExerciseRows) {
                val name=grid.cell(row,anchor+1); val actual=grid.cell(row,week.startColumn+2)
                if(actual.isBlank() || name.isBlank()) continue
                val key=hash("$sheet|$tab|${day.headerRow}|${week.startColumn}|$row|$actual")
                val previous=prefs.getString(key,null)?.let { runCatching { JSONObject(it).getString("name") }.getOrNull() }
                val observed=previous ?: name
                if(previous==null) edit.putString(key,JSONObject().put("name",name).toString())
                result[row to week.startColumn]=observed
            }
        }
        check(edit.commit()) { "History observation persistence failed" }
        return result
    }
}
