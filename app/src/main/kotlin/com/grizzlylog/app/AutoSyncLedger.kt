package com.grizzlylog.app

import android.content.Context
import com.grizzlylog.core.*
import org.json.JSONObject
import org.json.JSONArray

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
    private fun transitionKey(s:LocalSession)="transition:"+PlanParser.digest("${s.id}|${s.context}|${s.fingerprint}")
    private fun chain(s:LocalSession):List<String> {
        val raw=prefs.getString(transitionKey(s),null) ?: return emptyList()
        val a=JSONArray(raw)
        require(a.length() in 2..1000)
        return (0 until a.length()).map { a.getString(it) }.also {
            require(it.all { fp->fp.matches(Regex("[0-9a-f]{64}")) } && it.distinct().size==it.size)
        }
    }
    fun normalize(s:LocalSession):LocalSession=runCatching { s.withVerifiedFingerprint(chain(s)) }.getOrDefault(s)
    private fun put(sheet:String,tab:Int,s:LocalSession,state:State,transition:List<String>?=null) {
        val values=JSONObject(state.owned.mapKeys { (p,_)->"${p.first}:${p.second}" })
        val edit=prefs.edit().putString(key(sheet,tab,s),JSONObject().put("owned",values).put("blocked",state.blocked).put("inFlight",state.inFlight).toString())
        if(transition!=null) edit.putString(transitionKey(s),JSONArray(transition).toString())
        check(edit.commit())
    }
    /** Persist only a proven identity transition. No new cell ownership. */
    fun acceptRestoredTarget(sheet:String,tab:Int,s:LocalSession,expected:State,next:String):Boolean=synchronized(lock) {
        val current=state(sheet,tab,s)
        if(current!=expected || current.blocked || current.inFlight || key(sheet,tab,s) in active) return@synchronized false
        val prior=chain(s).ifEmpty { listOf(s.planFingerprint) }
        if(prior.last()!=s.planFingerprint || next in prior || prior.size>=1000) return@synchronized false
        put(sheet,tab,s,current,prior+next)
        true
    }
    fun begin(sheet:String,tab:Int,s:LocalSession)=synchronized(lock) {
        val k=key(sheet,tab,s);val old=state(sheet,tab,s)
        check(!old.blocked && !old.inFlight && k !in active)
        put(sheet,tab,s,old.copy(inFlight=true));active.add(k);Unit
    }
    fun verified(sheet:String,tab:Int,s:LocalSession,cells:List<SyncCell>,newFingerprint:String?=null)=synchronized(lock) {
        val old=state(sheet,tab,s)
        val written=cells.filter { it.field!=AthleteField.PRESERVE_TARGET_WEIGHT }.associate { (it.cell.row to it.cell.column) to it.after }
        try {
            val transition=newFingerprint?.let {
                val prior=chain(s).ifEmpty { listOf(s.planFingerprint) }
                check(prior.last()==s.planFingerprint && it !in prior)
                prior+it
            }
            put(sheet,tab,s,State(old.owned+written),transition)
        }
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
