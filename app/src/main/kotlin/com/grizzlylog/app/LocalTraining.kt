package com.grizzlylog.app

import android.content.Context
import com.grizzlylog.core.*
import org.json.JSONObject
import org.json.JSONArray
import java.util.UUID

data class LocalSet(val key:String,val name:String,val number:Int,val total:Int,val actual:Actual,val note:String="",val video:String?=null,val sent:Boolean=false) {
    fun caption()=SetSnapshot(key,name,number,total,Prescription(null,null,null),actual,false,note).caption().orEmpty()
    fun json()=JSONObject().put("key",key).put("name",name).put("number",number).put("total",total)
        .put("actual",EntryCodec.encode(actual,Prescription(null,null,null),Layout.GROUPED))
        .put("note",note).put("video",video ?: JSONObject.NULL).put("sent",sent)
    companion object {
        fun read(o:JSONObject)=LocalSet(o.getString("key"),o.getString("name"),o.getInt("number"),o.getInt("total"),
            requireNotNull(EntryCodec.decode(o.getString("actual"),null,Layout.GROUPED)),o.optString("note"),
            if(o.isNull("video")) null else o.optString("video").takeIf { it.startsWith("content://") },o.optBoolean("sent")).also {
                require(it.number in 1..it.total && it.total<=100 && it.name.isNotBlank() && it.note.length<=10000)
            }
    }
}
data class PersonalNote(val text:String,val updated:Long,val sources:Set<String> = emptySet(),val writeBaseline:NoteBaseline?=null) {
    fun json()=JSONObject().put("text",text).put("updated",updated).put("sources",JSONArray(sources.toList()))
        .put("writeBaseline",writeBaseline?.let { b->JSONObject().put("fingerprint",b.fingerprint).put("exerciseRow",b.exerciseRow)
            .put("cells",JSONArray(b.cells.map { cell->JSONObject().put("row",cell.row).put("column",cell.column).put("before",cell.before)
                .put("merge",cell.merge?.let { m->JSONArray(listOf(m.firstRow,m.lastRow,m.firstColumn,m.lastColumn)) } ?: JSONObject.NULL) })) } ?: JSONObject.NULL)
    companion object {
        fun read(o:JSONObject):PersonalNote {
            val array=o.optJSONArray("sources")
            val keys=(0 until (array?.length() ?: 0)).map { array!!.getString(it) }.toSet()
            require(keys.size<=1000 && keys.all { it.matches(Regex("[0-9a-f]{64}")) })
            val baseline=o.optJSONObject("writeBaseline")?.let { b->
                val fp=b.getString("fingerprint");require(fp.matches(Regex("[0-9a-f]{64}")))
                val er=b.getInt("exerciseRow");require(er>=0)
                val arr=b.getJSONArray("cells");require(arr.length() in 1..100)
                val cells=(0 until arr.length()).map { i->
                    val c=arr.getJSONObject(i);val row=c.getInt("row");val col=c.getInt("column");val before=c.getString("before")
                    require(row>=0 && col>=0 && before.length<=50000)
                    val merge=c.optJSONArray("merge")?.let { m->require(m.length()==4);MergeRegion(m.getInt(0),m.getInt(1),m.getInt(2),m.getInt(3)) }
                    NoteCell(row,col,before,merge)
                }
                require(cells.map { it.row to it.column }.distinct().size==cells.size && cells.sumOf { it.before.length }<=50000)
                NoteBaseline(fp,er,cells)
            }
            return PersonalNote(o.getString("text"),o.getLong("updated"),keys,baseline).also { require(it.text.length<=10000 && it.updated>=0) }
        }
        fun merged(note:PersonalNote?,source:List<String>):Pair<String,Set<String>> {
            val lines=source.filter(String::isNotBlank).distinct()
            val seen=note?.sources.orEmpty()
            val incoming=lines.filter { PlanParser.digest(it) !in seen && note?.text?.contains(it)!=true }
            return (listOfNotNull(note?.text?.takeIf { it.isNotBlank() })+incoming).joinToString("\n") to (seen+lines.map(PlanParser::digest))
        }
    }
}
data class LocalSession(val id:String,val context:String,val fingerprint:String,val block:String,val week:String,val day:String,val dayNumber:Int,
    val sets:Map<String,LocalSet> = emptyMap(),val notes:String="",val exerciseNotes:Map<String,String> = emptyMap(),
    val rpe:String="",val finished:Boolean=false,val changed:Long=System.currentTimeMillis(),
    val sheetScope:String="",val personalNotes:Map<String,PersonalNote> = emptyMap(),
    val timing:WorkoutTiming=WorkoutTiming(),
    val feedbackSlots:List<FeedbackSlot>?=null,val receipts:Map<String,String> = emptyMap(),val checkedItems:Set<String> = emptySet(),
    val progressKeys:Set<String>?=null,val importedKeys:Set<String> = emptySet(),
    val reopenedKeys:Set<String> = emptySet(),val restHiddenFor:Long?=null,
    val feedbackReviews:Map<String,String> = emptyMap(),val noteRevisions:Map<String,List<PersonalNote>> = emptyMap(),
    val feedbackArchived:Boolean=false,val videoDrafts:Map<String,String> = emptyMap(),
    val filmMoves:Map<String,String> = emptyMap(),val restoredMediaReceipts:Set<String> = emptySet(),
    val videoTrims:Map<String,VideoTrim> = emptyMap(),
    val setFeedbackDrafts:Map<String,String> = emptyMap(),val legacyFeedbackOrder:Set<String> = emptySet(),val currentPlanFingerprint:String?=null) {
    val planFingerprint get()=currentPlanFingerprint ?: fingerprint
    fun withVerifiedFingerprint(chain:List<String>):LocalSession {
        val next=chain.lastOrNull() ?: return this
        if(planFingerprint !in chain) return this
        if(planFingerprint==next && personalNotes.values.none { note->note.writeBaseline?.let { it.fingerprint in chain && it.fingerprint!=next }==true }) return this
        return copy(currentPlanFingerprint=next,personalNotes=personalNotes.mapValues { (_,note)->
            val b=note.writeBaseline
            if(b!=null && b.fingerprint in chain) note.copy(writeBaseline=b.copy(fingerprint=next)) else note
        })
    }
    // Only confirmed outbound data participates in sync scheduling; timer, media
    // and feedback changes must not restart the debounce or trigger a write scan.
    val writeIntent by lazy(LazyThreadSafetyMode.PUBLICATION) {
        listOf(context,planFingerprint,sheetScope,sets.mapValues { (_,v)->listOf(v.name,v.number,v.total,v.actual) },
            checkedItems,reopenedKeys,personalNotes.mapValues { (_,v)->v.text to v.writeBaseline },rpe.takeIf { finished })
    }
    fun saveNote(key:String,note:PersonalNote):LocalSession {
        val prior=personalNotes[key]
        val revisions=if(prior!=null && prior.text!=note.text) noteRevisions+(key to (noteRevisions[key].orEmpty()+prior)) else noteRevisions
        return copy(personalNotes=personalNotes+(key to note),noteRevisions=revisions)
    }
    fun checked(key:String)=key in checkedItems
    fun setComplete(key:String,imported:Boolean=false)=WorkoutChecklist.isDone(key,sets.keys,checkedItems,if(imported) setOf(key) else importedKeys,reopenedKeys)
    fun reopenSet(key:String,name:String)=copy(reopenedKeys=reopenedKeys+key,checkedItems=checkedItems-key,feedbackReviews=feedbackReviews-name)
    fun videoFor(key:String):String?=sets[key]?.video ?: videoDrafts[key]
    fun withVideo(key:String,uri:String?):LocalSession {
        val old=sets[key]
        val trims=if(uri==videoFor(key)) videoTrims else videoTrims-key
        return if(old!=null) copy(sets=sets+(key to old.copy(video=uri,sent=false)),videoDrafts=videoDrafts-key,videoTrims=trims)
        else copy(videoDrafts=if(uri==null) videoDrafts-key else videoDrafts+(key to uri),videoTrims=trims)
    }
    val effectiveFeedbackSlots:List<FeedbackSlot>? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        feedbackSlots?.let { FeedbackWorkflow.effectiveSlots(it,filmMoves) }
    }
    fun confirmSet(key:String,value:LocalSet?,name:String)=copy(
        sets=if(value==null) sets else sets+(key to value.copy(video=value.video ?: videoFor(key),note=setFeedbackDrafts[key] ?: value.note)),
        videoDrafts=if(value==null) videoDrafts else videoDrafts-key,
        setFeedbackDrafts=if(value==null) setFeedbackDrafts else setFeedbackDrafts-key,
        checkedItems=if(value==null) checkedItems+key else checkedItems-key,
        reopenedKeys=reopenedKeys-key,feedbackReviews=feedbackReviews-name)
    fun pendingExerciseFeedback(forSharing:Boolean=false):List<String> = feedbackSlots.orEmpty().filter { it.film }.map { it.exercise }.distinct().filter { name->
        val slots=feedbackSlots.orEmpty().filter { it.exercise==name };slots.isNotEmpty() && (forSharing || finished || slots.all { setComplete(it.key,it.actual!=null) }) && feedbackReviews[name] !in setOf("confirmed","declined")
    }
    fun toggleCheck(key:String)=if(setComplete(key)) copy(checkedItems=checkedItems-key,reopenedKeys=reopenedKeys+key) else copy(checkedItems=checkedItems+key,reopenedKeys=reopenedKeys-key)
    fun abort()=copy(timing=WorkoutTiming(),finished=false,rpe="",restHiddenFor=null)
    fun withPlan(plan:PlannedDay):LocalSession {
        val done=WorkoutChecklist.importedKeys(plan)
        if(feedbackSlots!=null && progressKeys!=null) return if(importedKeys==done) this else copy(importedKeys=done)
        val keys=plan.exercises.flatMap { e->if(e.warmup) listOf(WorkoutChecklist.key(e)) else e.sets.map { WorkoutChecklist.key(e,it) } }.toSet()
        return copy(feedbackSlots=feedbackSlots ?: FeedbackWorkflow.slots(plan),progressKeys=progressKeys ?: keys,
            importedKeys=done)
    }
    fun progress():Pair<Int,Int>?=progressKeys?.let { keys->keys.count { setComplete(it) } to keys.size }
    fun setFeedback(key:String)=setFeedbackDrafts[key] ?: sets[key]?.note.orEmpty()
    fun isRequiredFeedbackKey(key:String):Boolean {
        val slots=effectiveFeedbackSlots.orEmpty()
        return key in FeedbackWorkflow.requiredKeys(slots,slots.filter { videoFor(it.key)!=null }.map { it.key }.toSet(),
            slots.filter { setFeedback(it.key).isNotBlank() }.map { it.key }.toSet(),
            slots.filter { it.key !in reopenedKeys && (it.key in sets || it.actual!=null) }.map { it.key }.toSet())
    }
    fun feedbackEditorSlots(name:String):List<FeedbackSlot> {
        val source=effectiveFeedbackSlots.orEmpty()
        val sourceKeys=source.map { it.key }.toSet()
        val all=source+sets.values.filter { it.key !in sourceKeys }.map {
            FeedbackSlot(it.key,it.name,it.number,it.total,it.key.substringBefore(':'),false,false,it.actual)
        }
        val slots=all.filter { it.exercise==name }
        return FeedbackWorkflow.editorSlots(slots,slots.filter { videoFor(it.key)!=null }.map { it.key }.toSet(),
            slots.filter { setFeedback(it.key).isNotBlank() }.map { it.key }.toSet(),
            slots.filter { it.key !in reopenedKeys && (it.key in sets || it.actual!=null) }.map { it.key }.toSet())
    }
    fun hasExerciseFeedback(name:String)=exerciseNotes[name].orEmpty().isNotBlank() || feedbackEditorSlots(name).any { setFeedback(it.key).isNotBlank() }
    fun saveExerciseFeedback(name:String,overall:String,notesBySet:Map<String,String>,status:String?):LocalSession {
        val valid=feedbackEditorSlots(name).map { it.key }.toSet()
        val edited=notesBySet.filterKeys { it in valid }.mapValues { it.value.take(10000) }
        val updatedSets=sets.mapValues { (key,set)->edited[key]?.let { set.copy(note=it) } ?: set }
        val drafts=(setFeedbackDrafts+edited.filterKeys { it !in sets }).filterValues { it.isNotBlank() }
        return copy(sets=updatedSets,setFeedbackDrafts=drafts,exerciseNotes=exerciseNotes+(name to overall.take(10000)),
            feedbackReviews=if(status==null) feedbackReviews-name else feedbackReviews+(name to status),
            legacyFeedbackOrder=legacyFeedbackOrder-name)
    }
    private val feedbackQueue by lazy(LazyThreadSafetyMode.PUBLICATION) { FeedbackWorkflow.queue(day,dayNumber,effectiveFeedbackSlots,sets.values.map {
        FeedbackEntry(it.key,it.name,it.number,it.total,it.actual,it.note,it.video)
    },exerciseNotes,notes,exerciseFeedback=true,reopened=reopenedKeys,draftNotes=setFeedbackDrafts,draftVideos=videoDrafts,legacyOrder=legacyFeedbackOrder) }
    fun trimFor(key:String):VideoTrim?=videoTrims[key]?.takeIf { videoFor(key)==it.original }
    private val trimmedQueue by lazy(LazyThreadSafetyMode.PUBLICATION) {
        feedbackQueue.copy(parts=feedbackQueue.parts.map { part->
            val key=part.id.removePrefix("set:")
            val trim=trimFor(key)?.takeIf { part.video==it.original }
            if(trim==null) part else part.copy(mediaRevision=trim.revision)
        })
    }
    fun queue()=trimmedQueue
    /** Video URI permissions are device-local. Preserve feedback content and
     * only carry forward a sent receipt when the portable text is identical. */
    fun portableSnapshot():LocalSession {
        val portable=copy(sets=sets.mapValues { (_,v)->v.copy(video=null) },videoDrafts=emptyMap(),videoTrims=emptyMap())
        val status=FeedbackBackup.portable(queue(),portable.queue(),receipts,restoredMediaReceipts)
        return portable.copy(receipts=status.receipts,restoredMediaReceipts=status.missingMedia)
    }
    private val feedbackDone by lazy(LazyThreadSafetyMode.PUBLICATION) { finished && queue().complete(receipts) }
    fun feedbackComplete()=feedbackDone && pendingExerciseFeedback().isEmpty()
    fun packet():String=buildString {
        append("Tag $dayNumber Training:")
        if(notes.isNotBlank()) append("\n").append(notes)
        exerciseNotes.filterValues { it.isNotBlank() }.forEach { (k,v)->append("\n").append(k).append(": ").append(v) }
        sets.values.filter { it.note.isNotBlank() }.forEach { append("\n").append(it.caption()) }
        if(rpe.isNotBlank()) append("\nSession RPE: ").append(rpe)
    }
    fun json()=JSONObject().put("id",id).put("context",context).put("fingerprint",fingerprint).put("currentPlanFingerprint",currentPlanFingerprint ?: JSONObject.NULL).put("block",block).put("week",week)
        .put("day",day).put("dayNumber",dayNumber).put("sets",JSONArray(sets.values.map { it.json() })).put("notes",notes)
        .put("exerciseNotes",JSONObject(exerciseNotes)).put("rpe",rpe).put("finished",finished).put("changed",changed)
        .put("sheetScope",sheetScope).put("personalNotes",JSONObject(personalNotes.mapValues { it.value.json() }))
        .put("startedAt",timing.startedAt ?: JSONObject.NULL).put("endedAt",timing.endedAt ?: JSONObject.NULL)
        .put("pausedAt",timing.pausedAt ?: JSONObject.NULL).put("pausedMillis",timing.pausedMillis)
        .put("progressKeys",progressKeys?.let { JSONArray(it.toList()) } ?: JSONObject.NULL).put("importedKeys",JSONArray(importedKeys.toList()))
        .put("reopenedKeys",JSONArray(reopenedKeys.toList())).put("restHiddenFor",restHiddenFor ?: JSONObject.NULL)
        .put("noteRevisions",JSONObject(noteRevisions.mapValues { (_,v)->JSONArray(v.map { it.json() }) }))
        .put("setFeedbackDrafts",JSONObject(setFeedbackDrafts)).put("legacyFeedbackOrder",JSONArray(legacyFeedbackOrder.toList()))
        .put("videoTrims",JSONObject(videoTrims.mapValues { (_,v)->JSONObject().put("original",v.original).put("start",v.startMs).put("end",v.endMs) }))
        .put("videoDrafts",JSONObject(videoDrafts)).put("filmMoves",JSONObject(filmMoves)).put("restoredMediaReceipts",JSONArray(restoredMediaReceipts.toList())).put("feedbackArchived",feedbackArchived).put("feedbackReviews",JSONObject(feedbackReviews)).put("feedbackSlots",feedbackSlots?.let { slots->JSONArray(slots.map { s->
            JSONObject().put("key",s.key).put("exercise",s.exercise).put("index",s.index).put("total",s.total)
                .put("group",s.group).put("film",s.film).put("grouped",s.grouped)
                .put("actual",s.actual?.let { EntryCodec.encode(it,Prescription(null,null,null),Layout.GROUPED) } ?: JSONObject.NULL)
        }) } ?: JSONObject.NULL).put("receipts",JSONObject(receipts)).put("checkedItems",JSONArray(checkedItems.toList()))
    companion object {
        fun context(sheet:String,tab:Int,p:PlannedDay)=PlanParser.digest("$sheet|$tab|"+p.day.headerRow+"|"+p.week.startColumn)
        fun fresh(context:String,block:String,dayNumber:Int,p:PlannedDay)=LocalSession(UUID.randomUUID().toString(),context,p.fingerprint,block,p.week.label,p.day.title,dayNumber,feedbackSlots=FeedbackWorkflow.slots(p)).withPlan(p)
        private fun readStringMap(o:JSONObject,name:String):Map<String,String> {
            val obj=o.optJSONObject(name) ?: return emptyMap()
            require(obj.length()<=1000)
            return obj.keys().asSequence().associateWith { obj.getString(it) }
        }
        fun read(o:JSONObject):LocalSession {
            val a=o.getJSONArray("sets");require(a.length()<=1000)
            val sets=(0 until a.length()).map { LocalSet.read(a.getJSONObject(it)) }
            require(sets.map { it.key }.distinct().size==sets.size)
            val e=o.optJSONObject("exerciseNotes") ?: JSONObject()
            val p=o.optJSONObject("personalNotes") ?: JSONObject()
            val receipts=o.optJSONObject("receipts") ?: JSONObject()
            val reviews=o.optJSONObject("feedbackReviews") ?: JSONObject()
            val revisions=o.optJSONObject("noteRevisions") ?: JSONObject()
            fun keys(name:String):Set<String>?=o.optJSONArray(name)?.let { a->
                require(a.length()<=1000)
                (0 until a.length()).map { a.getString(it) }.toSet().also { ks->require(ks.all { it.matches(Regex("[0-9]+:[0-9]+")) }) }
            }
            val checked=keys("checkedItems").orEmpty()
            val slots=o.optJSONArray("feedbackSlots")?.let { arr->
                require(arr.length()<=1000)
                (0 until arr.length()).map { i->
                    val s=arr.getJSONObject(i)
                    FeedbackSlot(s.getString("key"),s.getString("exercise"),s.getInt("index"),s.getInt("total"),s.getString("group"),
                        s.getBoolean("film"),s.getBoolean("grouped"),if(s.isNull("actual")) null else requireNotNull(EntryCodec.decode(s.getString("actual"),null,Layout.GROUPED))).also {
                        require(it.key.length<=160 && it.exercise.isNotBlank() && it.index in 1..it.total && it.total<=100)
                    }
                }.also { require(it.map { s->s.key }.distinct().size==it.size) }
            }
            return LocalSession(o.getString("id"),o.getString("context"),o.getString("fingerprint"),o.getString("block"),o.getString("week"),
                o.getString("day"),o.getInt("dayNumber"),sets.associateBy { it.key },o.optString("notes"),
                e.keys().asSequence().associateWith { e.getString(it) },o.optString("rpe"),o.optBoolean("finished"),o.getLong("changed"),o.optString("sheetScope"),p.keys().asSequence().associateWith { PersonalNote.read(p.getJSONObject(it)) },
                WorkoutTiming(o.optLong("startedAt",0).takeIf { it>0 },o.optLong("endedAt",0).takeIf { it>0 },o.optLong("pausedAt",0).takeIf { it>0 },o.optLong("pausedMillis",0)),slots,receipts.keys().asSequence().associateWith { receipts.getString(it) },checked,keys("progressKeys"),keys("importedKeys").orEmpty(),keys("reopenedKeys").orEmpty(),o.optLong("restHiddenFor",0).takeIf { it>0 },reviews.keys().asSequence().associateWith { reviews.getString(it) },revisions.keys().asSequence().associateWith { k->
                    val a=revisions.getJSONArray(k);require(a.length()<=1000);(0 until a.length()).map { PersonalNote.read(a.getJSONObject(it)) }
                },o.optBoolean("feedbackArchived",false),readStringMap(o,"videoDrafts"),readStringMap(o,"filmMoves"),
                    o.optJSONArray("restoredMediaReceipts")?.let { a->
                        require(a.length()<=3000);(0 until a.length()).map { a.getString(it) }.toSet()
                    }.orEmpty(),o.optJSONObject("videoTrims")?.let { trims->
                        require(trims.length()<=1000)
                        trims.keys().asSequence().associateWith { key->
                            require(key.matches(Regex("[0-9]+:[0-9]+")))
                            val v=trims.getJSONObject(key)
                            VideoTrim(v.getString("original"),v.getLong("start"),v.getLong("end"))
                        }
                    }.orEmpty(),readStringMap(o,"setFeedbackDrafts"),o.optJSONArray("legacyFeedbackOrder")?.let { a->
                        require(a.length()<=1000);(0 until a.length()).map { a.getString(it) }.toSet()
                    } ?: if(receipts.length()>0) (
                        slots.orEmpty().filter { receipts.has("set:"+it.key) }.map { it.exercise }+
                        sets.filter { receipts.has("set:"+it.key) }.map { it.name }+
                        e.keys().asSequence().filter { receipts.has("exercise:"+PlanParser.digest(it)) }.toList()
                    ).toSet() else emptySet(),o.optString("currentPlanFingerprint").takeIf { !o.isNull("currentPlanFingerprint") }).also {
                    require(it.setFeedbackDrafts.all { (key,note)->key.length in 1..160 && note.length<=10000 })
                    require(it.legacyFeedbackOrder.size<=1000)
                    require(it.id.length in 1..100 && it.dayNumber in 1..100 && it.notes.length<=20000)
                    require(it.context.matches(Regex("[0-9a-f]{64}")) && it.fingerprint.matches(Regex("[0-9a-f]{64}")))
                    require(it.currentPlanFingerprint==null || it.currentPlanFingerprint.matches(Regex("[0-9a-f]{64}")))
                    require(it.sheetScope.isBlank() || it.sheetScope.matches(Regex("[0-9a-f]{64}")))
                    require(it.checkedItems.size<=1000 && it.checkedItems.all { k->k.matches(Regex("[0-9]+:[0-9]+")) })
                    require(it.receipts.size<=3000 && it.receipts.values.all { v->v.matches(Regex("[0-9a-f]{64}")) })
                    require(it.restoredMediaReceipts.size<=3000 && it.restoredMediaReceipts.all { key->key.length in 1..300 && key in it.receipts })
                    require(it.noteRevisions.size<=1000 && it.noteRevisions.values.sumOf { r->r.size }<=1000)
                    require(it.videoDrafts.size<=1000 && it.videoDrafts.all { (k,v)->k.matches(Regex("[0-9]+:[0-9]+")) && v.startsWith("content://") && v.length<=8192 })
                    require(it.filmMoves.size<=1000 && it.filmMoves.all { (k,v)->k.matches(Regex("[0-9]+:[0-9]+")) && v.matches(Regex("[0-9]+:[0-9]+")) })
                    require(it.feedbackReviews.size<=1000 && it.feedbackReviews.values.all { v->v in setOf("later","confirmed","declined") })
                    require(it.personalNotes.size<=1000 && it.personalNotes.keys.all { k->k.length in 1..1000 })
                    require(!it.finished || !it.timing.running)
                    require(!it.finished || SessionDraft(it.id,it.dayNumber,sessionRpe=PlanParser.decimal(it.rpe)).canFinish())
                }.let { session->
                    // Do not reopen already-sent legacy feedback purely because the schema changed.
                    if(o.has("feedbackReviews") || !session.finished || session.receipts.isEmpty()) session
                    else {
                        val legacy=FeedbackWorkflow.queue(session.day,session.dayNumber,session.feedbackSlots,session.sets.values.map {
                            FeedbackEntry(it.key,it.name,it.number,it.total,it.actual,it.note,it.video)
                        },session.exerciseNotes,session.notes)
                        if(!legacy.complete(session.receipts)) session
                        else session.copy(feedbackReviews=session.feedbackSlots.orEmpty().filter { it.film }.map { it.exercise }.distinct().associateWith { "confirmed" })
                    }
                }
        }
    }
}
/** Each saved session is a standalone snapshot. A changed plan creates a new draft rather than replacing old records. */
class LocalTraining(context:Context) {
    private val prefs=context.getSharedPreferences("local_training_v1",Context.MODE_PRIVATE)
    private val competitionStore=CompetitionStore(context)
    private val ledger=AutoSyncLedger(context)
    fun normalize(s:LocalSession)=ledger.normalize(s)
    companion object {
        private val lock=Any()
        // Shared by Activity and notification receiver; bounded to current stored IDs.
        private val decoded=mutableMapOf<String,Pair<String,LocalSession>>()
        private fun decode(id:String,raw:String):LocalSession {
            decoded[id]?.takeIf { it.first==raw }?.let { return it.second }
            return LocalSession.read(JSONObject(raw)).also { decoded[id]=raw to it }
        }
    }
    fun observe(listener:android.content.SharedPreferences.OnSharedPreferenceChangeListener)=prefs.registerOnSharedPreferenceChangeListener(listener)
    fun unobserve(listener:android.content.SharedPreferences.OnSharedPreferenceChangeListener)=prefs.unregisterOnSharedPreferenceChangeListener(listener)
    fun <T> withActive(block:(LocalSession?)->T):T=synchronized(lock) { block(all().firstOrNull { it.timing.running }) }
    fun all():List<LocalSession> = synchronized(lock) {
        val stored=prefs.all
        decoded.keys.retainAll(stored.keys)
        stored.mapNotNull { (id,v)->(v as? String)?.let { normalize(decode(id,it)) } }.sortedByDescending { it.changed }
    }
    fun save(input:LocalSession,timingChange:Boolean=false):LocalSession = synchronized(lock) {
        val s=normalize(input)
        val old=prefs.getString(s.id,null)?.let { decode(s.id,it) }
        val current=when {
            old==null -> s
            !timingChange -> s.copy(timing=old.timing,finished=old.finished,rpe=old.rpe)
            s.finished && old.timing.running -> s.copy(timing=old.timing.finish(System.currentTimeMillis()))
            else -> s
        }
        if(current.timing.running) check(all().none { it.id!=current.id && it.timing.running })
        val updated=current.copy(changed=System.currentTimeMillis(),feedbackArchived=old?.feedbackArchived ?: current.feedbackArchived)
        val raw=updated.json().toString()
        val validated=LocalSession.read(JSONObject(raw))
        check(prefs.edit().putString(updated.id,raw).commit())
        decoded[updated.id]=raw to validated
        updated
    }
    /** UI-only disposition: preserve actuals, timing, timestamps and sent receipts. */
    fun attachVideo(id:String,key:String,uri:String):Boolean=synchronized(lock) {
        val raw=prefs.getString(id,null) ?: return@synchronized false
        val current=decode(id,raw)
        if(key !in current.sets && current.feedbackSlots.orEmpty().none { it.key==key }) return@synchronized false
        save(current.withVideo(key,uri))
        true
    }
    /** Persist only a trim belonging to the currently attached original. */
    fun setVideoTrim(id:String,key:String,original:String,trim:VideoTrim?):Boolean=synchronized(lock) {
        val raw=prefs.getString(id,null) ?: return@synchronized false
        val current=decode(id,raw)
        if(current.videoFor(key)!=original || (trim!=null && trim.original!=original)) return@synchronized false
        val next=if(trim==null) current.videoTrims-key else current.videoTrims+(key to trim)
        if(next!=current.videoTrims) save(current.copy(videoTrims=next,receipts=current.receipts-("set:"+key),
            restoredMediaReceipts=current.restoredMediaReceipts-("set:"+key)))
        true
    }
    fun setFeedbackArchived(id:String,archived:Boolean):Boolean = synchronized(lock) {
        val raw=prefs.getString(id,null) ?: return@synchronized false
        val current=decode(id,raw)
        if(archived && current.timing.running) return@synchronized false
        if(current.feedbackArchived==archived) return@synchronized true
        val updated=current.copy(feedbackArchived=archived)
        val encoded=updated.json().toString()
        val validated=LocalSession.read(JSONObject(encoded))
        check(prefs.edit().putString(id,encoded).commit())
        decoded[id]=encoded to validated
        true
    }
    fun changeTiming(id:String,started:Long,pause:Boolean):LocalSession? = synchronized(lock) {
        val current=all().singleOrNull { it.id==id && it.timing.running && it.timing.startedAt==started } ?: return@synchronized null
        if(current.timing.paused==pause) return@synchronized null
        val next=if(pause) current.timing.pause(System.currentTimeMillis()) else current.timing.resume(System.currentTimeMillis())
        save(current.copy(timing=next),true)
    }
    fun export():String=JSONObject().put("format","grizzlylog-v1").put("sessions",JSONArray(all().map { s ->
        s.portableSnapshot().json()
    })).put("competitions",CompetitionStore.encode(competitionStore.all())).toString()
    fun restore(raw:String):Int = synchronized(lock) {
        require(raw.length<=12000000)
        val root=JSONObject(raw);require(root.getString("format")=="grizzlylog-v1")
        val a=root.getJSONArray("sessions");require(a.length()<=5000)
        val rows=(0 until a.length()).map { LocalSession.read(a.getJSONObject(it)) }
        require(rows.map { it.id }.distinct().size==rows.size)
        val meetRows=if(root.has("competitions")) CompetitionStore.decode(root.getJSONArray("competitions")) else emptyList()
        require((competitionStore.all().map { it.id }+meetRows.map { it.id }).distinct().size<=1000)
        val edit=prefs.edit();var count=0
        var hasRunning=all().any { it.timing.running }
        for(s in rows) if(!prefs.contains(s.id)) {
            val restored=if(s.timing.running && hasRunning) s.abort() else s
            if(restored.timing.running) hasRunning=true
            edit.putString(s.id,restored.portableSnapshot().json().toString());count++
        }
        check(edit.commit())
        if(meetRows.isNotEmpty()) competitionStore.merge(meetRows)
        count
    }
}
