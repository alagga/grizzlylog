package com.grizzlylog.app

import android.content.Context
import com.grizzlylog.core.*
import org.json.JSONObject

/** Durable local sessions are desired state. The journal stores verified ownership
 * and an attempt marker before the POST; interrupted writes never retry blindly. */
class AutoSyncLedger(context:Context) {
    private val prefs=context.getSharedPreferences("auto_copy_sync_v1",Context.MODE_PRIVATE)
    companion object {
        private val lock=Any()
        private val active=mutableSetOf<String>()
    }
    data class State(val owned:Map<Pair<Int,Int>,String> = emptyMap(),val blocked:Boolean=false,val inFlight:Boolean=false)
    private fun key(sheet:String,tab:Int,s:LocalSession)=PlanParser.digest("$sheet|$tab|${s.id}|${s.context}|${s.fingerprint}")
    fun state(sheet:String,tab:Int,s:LocalSession):State=synchronized(lock) {
        val raw=prefs.getString(key(sheet,tab,s),null) ?: return@synchronized State()
        try {
            val o=JSONObject(raw);val values=o.getJSONObject("owned")
            State(values.keys().asSequence().associate { k->
                val p=k.split(':');require(p.size==2);(p[0].toInt() to p[1].toInt()) to values.getString(k)
            },o.optBoolean("blocked"),o.optBoolean("inFlight"))
        } catch(_:Exception) { State(blocked=true,inFlight=true) }
    }
    private fun put(sheet:String,tab:Int,s:LocalSession,state:State) {
        val values=JSONObject(state.owned.mapKeys { (p,_)->"${p.first}:${p.second}" })
        check(prefs.edit().putString(key(sheet,tab,s),JSONObject().put("owned",values).put("blocked",state.blocked).put("inFlight",state.inFlight).toString()).commit())
    }
    fun begin(sheet:String,tab:Int,s:LocalSession)=synchronized(lock) {
        val k=key(sheet,tab,s);val old=state(sheet,tab,s)
        check(!old.blocked && !old.inFlight && k !in active)
        put(sheet,tab,s,old.copy(inFlight=true));active.add(k);Unit
    }
    fun verified(sheet:String,tab:Int,s:LocalSession,cells:List<SyncCell>)=synchronized(lock) {
        val old=state(sheet,tab,s)
        val written=cells.associate { (it.cell.row to it.cell.column) to it.after }
        try { put(sheet,tab,s,State(old.owned+written)) }
        finally { active.remove(key(sheet,tab,s)) }
    }
    fun block(sheet:String,tab:Int,s:LocalSession)=synchronized(lock) {
        val old=state(sheet,tab,s)
        try { put(sheet,tab,s,old.copy(blocked=true)) }
        finally { active.remove(key(sheet,tab,s)) }
    }
    /** Explicit user-confirmed retry only; exact remote guard/preflight still required.
     * An older Activity may still be unwinding its HTTP request after recreation. */
    fun retry(sheet:String,tab:Int,s:LocalSession)=synchronized(lock) {
        val k=key(sheet,tab,s);check(k !in active)
        val old=state(sheet,tab,s);put(sheet,tab,s,old.copy(blocked=false,inFlight=false))
    }
}
