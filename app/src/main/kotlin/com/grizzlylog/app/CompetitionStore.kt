package com.grizzlylog.app

import android.content.Context
import com.grizzlylog.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Local-only meet records. Separate from session and Sheets state; explicit, durable saves. */
class CompetitionStore(context:Context) {
    private val prefs=context.getSharedPreferences("competitions_v1",Context.MODE_PRIVATE)
    companion object {
        private val lock=Any()
        fun encode(meets:List<Competition>)=JSONArray(meets.map { meet->
            JSONObject().put("id",meet.id).put("name",meet.name).put("date",meet.date.toString())
                .put("attempts",JSONArray(meet.attempts.map { a->
                    JSONObject().put("kg",a.kg?.toPlainString() ?: JSONObject.NULL).put("result",a.result.name)
                }))
        })
        fun decode(array:JSONArray):List<Competition> {
            require(array.length()<=1000)
            return (0 until array.length()).map { i->
                val o=array.getJSONObject(i);val attempts=o.getJSONArray("attempts")
                require(attempts.length()==9)
                Competition(o.getString("id"),o.getString("name"),LocalDate.parse(o.getString("date")),
                    (0 until 9).map { j->val a=attempts.getJSONObject(j)
                        MeetAttempt(if(a.isNull("kg")) null else a.getString("kg").toBigDecimal(),AttemptResult.valueOf(a.getString("result")))
                    })
            }.also { require(it.map { m->m.id }.distinct().size==it.size) }
        }
    }
    fun all():List<Competition> = synchronized(lock) { decode(JSONArray(prefs.getString("meets","[]"))) }
    private fun persist(rows:List<Competition>):List<Competition> {
        require(rows.size<=1000)
        val sorted=rows.sortedWith(compareBy<Competition>{it.date}.thenBy{it.id})
        val raw=encode(sorted).toString()
        check(prefs.edit().putString("meets",raw).commit())
        return sorted
    }
    fun save(meet:Competition):List<Competition> = synchronized(lock) { persist(all().filter { it.id!=meet.id }+meet) }
    fun delete(id:String):List<Competition> = synchronized(lock) { persist(all().filter { it.id!=id }) }
    fun merge(rows:List<Competition>) = synchronized(lock) {
        val old=all();val ids=old.map { it.id }.toSet()
        val additions=rows.filter { it.id !in ids }
        if(additions.isNotEmpty()) persist(old+additions) else old
    }
}
