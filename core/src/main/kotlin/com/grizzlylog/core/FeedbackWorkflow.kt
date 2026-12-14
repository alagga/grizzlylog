package com.grizzlylog.core

/** A film request on a grouped spreadsheet cell requires one chosen set, not every set. */
data class FeedbackSlot(val key:String,val exercise:String,val index:Int,val total:Int,val group:String,
                        val film:Boolean,val grouped:Boolean,val actual:Actual?=null)
data class FeedbackEntry(val key:String,val exercise:String,val index:Int,val total:Int,val actual:Actual,
                         val note:String="",val video:String?=null)
data class FeedbackPart(val id:String,val text:String,val video:String?=null,val missing:Boolean=false,val missingVideo:Boolean=false,val mediaRevision:String="") {
    val signature:String get()=PlanParser.digest(text.length.toString()+":"+text+"|"+video.orEmpty()+"|"+missing+(if(missingVideo) "|video-waived" else "")+(if(mediaRevision.isNotBlank()) "|trim:"+mediaRevision else ""))
}
data class FeedbackQueue(val parts:List<FeedbackPart>,val known:Boolean) {
    fun sent(part:FeedbackPart,receipts:Map<String,String>)=!part.missing && receipts[part.id]==part.signature
    fun complete(receipts:Map<String,String>)=known && parts.all { sent(it,receipts) }
}
data class PortableFeedbackReceipts(val receipts:Map<String,String>,val missingMedia:Set<String>)

/** Keep the original confirmation only for the same stable part and unchanged
 * message text when the device-local attachment URI is removed for backup. */
object FeedbackBackup {
    fun portable(before:FeedbackQueue,after:FeedbackQueue,receipts:Map<String,String>,priorMedia:Set<String>):PortableFeedbackReceipts {
        val sent=before.parts.filter { before.sent(it,receipts) }.associateBy { it.id }
        val matches=after.parts.filter { p->!p.missing && sent[p.id]?.text==p.text }
        val rebound=matches.associate { it.id to it.signature }
        val media=matches.filter { sent[it.id]?.video!=null }.map { it.id }.toSet()
        return PortableFeedbackReceipts(receipts+rebound,priorMedia+media)
    }
}
object FeedbackWorkflow {
    /** Local explicit substitutions, never change the coach's source film flags.
     * Each original individual requirement maps to one unused slot of the same exercise. */
    fun effectiveSlots(slots:List<FeedbackSlot>,moves:Map<String,String>):List<FeedbackSlot> {
        val byKey=slots.associateBy { it.key }
        val safe=moves.filter { (from,to)->
            val a=byKey[from];val b=byKey[to]
            a!=null && b!=null && a.film && !a.grouped && !b.film && !b.grouped &&
                a.group==b.group && a.exercise==b.exercise && moves.values.count { it==to }==1
        }
        val targets=safe.values.toSet()
        return slots.map { if(it.key in safe) it.copy(film=false) else if(it.key in targets) it.copy(film=true) else it }
    }
    fun slots(plan:PlannedDay)=plan.exercises.filter { !it.warmup }.flatMap { e->
        e.sets.map { s->FeedbackSlot(e.row.toString()+":"+s.index,e.name,s.index,e.sets.size,e.row.toString(),
            s.film,e.layout==Layout.GROUPED,s.actual) }
    }
    fun caption(entry:FeedbackEntry,exerciseNote:String=""):String {
        val head=SetSnapshot(entry.key,entry.exercise,entry.index,entry.total,Prescription(null,null,null),entry.actual,false,entry.note.trim()).caption().orEmpty().trimEnd()
        return if(exerciseNote.isBlank()) head else head+"\n\n"+exerciseNote.trim()
    }
    /** New workflow: film requirements and exercise feedback review are independent.
     * Legacy set notes remain in captions, but new text is never required per set. */
    private fun exerciseQueue(day:String,dayNumber:Int,slots:List<FeedbackSlot>?,entries:List<FeedbackEntry>,exerciseNotes:Map<String,String>,general:String,reopened:Set<String>):FeedbackQueue {
        val source=slots.orEmpty()
        val byKey=entries.associateBy { it.key }
        val ordered=(source.map { it.key }+entries.map { it.key }).distinct()
        val exercises=(source.map { it.exercise }+entries.map { it.exercise }+exerciseNotes.keys).distinct()
        val body=mutableListOf<FeedbackPart>()
        for(name in exercises) {
            val es=source.filter { it.exercise==name }
            fun entry(key:String):FeedbackEntry? = if(key in reopened) null else byKey[key]?.takeIf { it.exercise==name } ?: es.firstOrNull { it.key==key }?.let { s->
                s.actual?.let { FeedbackEntry(s.key,s.exercise,s.index,s.total,it) }
            }
            val groups=es.filter { it.grouped && it.film }.map { it.group }.distinct()
            val chosen=groups.associateWith { g->
                val candidates=es.filter { it.group==g }.mapNotNull { entry(it.key) }
                (candidates.firstOrNull { !it.video.isNullOrBlank() } ?: candidates.firstOrNull { it.note.isNotBlank() } ?: candidates.firstOrNull())?.key
            }
            val required=es.filter { it.film && !it.grouped }.map { it.key }.toSet()+chosen.values.filterNotNull()
            val shareable=ordered.mapNotNull(::entry).filter { it.key in required || it.note.isNotBlank() || !it.video.isNullOrBlank() }
            val exNote=exerciseNotes[name].orEmpty()
            val attach=(shareable.firstOrNull { !it.video.isNullOrBlank() } ?: shareable.firstOrNull())?.key
            for(key in ordered) {
                val slot=es.firstOrNull { it.key==key }
                val item=entry(key)
                if((key in required || (key in reopened && byKey[key]?.let { it.exercise==name && (it.note.isNotBlank() || !it.video.isNullOrBlank()) }==true)) && item==null) {
                    body.add(FeedbackPart("set:"+key,name+" · "+(slot?.index ?: 1),missing=true))
                } else if(item!=null && item in shareable) {
                    val text=if(item.note.isNotBlank()) caption(item,if(key==attach) exNote else "")
                        else caption(item).trimEnd().removeSuffix(":")+(if(key==attach && exNote.isNotBlank()) ": "+exNote.trim() else "")
                    body.add(FeedbackPart("set:"+key,text,item.video,missingVideo=key in required && item.video.isNullOrBlank()))
                }
            }
            for(g in groups) if(chosen[g]==null) body.add(FeedbackPart("group:"+g,name,missing=true))
            if(exNote.isNotBlank() && attach==null) body.add(FeedbackPart("exercise:"+PlanParser.digest(name),ExerciseNames.feedbackName(name)+": "+exNote.trim()))
        }
        if(general.isNotBlank()) body.add(FeedbackPart("day",general.trim()))
        if(body.isEmpty()) return FeedbackQueue(emptyList(),slots!=null)
        val heading=if(day.isNotBlank()) "$day Training:" else "Tag $dayNumber Training:"
        return FeedbackQueue(listOf(FeedbackPart("heading",heading))+body,slots!=null)
    }
    fun queue(day:String,dayNumber:Int,slots:List<FeedbackSlot>?,entries:List<FeedbackEntry>,exerciseNotes:Map<String,String>,general:String,exerciseFeedback:Boolean=false,reopened:Set<String> = emptySet()):FeedbackQueue {
        if(exerciseFeedback) return exerciseQueue(day,dayNumber,slots,entries,exerciseNotes,general,reopened)
        val source=slots.orEmpty()
        val byKey=entries.associateBy { it.key }
        val ordered=(source.map { it.key }+entries.map { it.key }).distinct()
        val exercises=(source.map { it.exercise }+entries.map { it.exercise }+exerciseNotes.keys).distinct()
        val body=mutableListOf<FeedbackPart>()
        for(name in exercises) {
            val es=source.filter { it.exercise==name }
            val groupKeys=es.filter { it.grouped && it.film }.map { it.group }.distinct()
            val chosen=groupKeys.associateWith { g->
                val candidates=es.filter { it.group==g }.mapNotNull { byKey[it.key] }.filter { it.note.isNotBlank() }
                (candidates.firstOrNull { !it.video.isNullOrBlank() } ?: candidates.firstOrNull())?.key
            }
            val req=es.filter { it.film && !it.grouped }.map { it.key }.toSet()
            val optional=ordered.mapNotNull { byKey[it] }.filter { it.exercise==name && (it.note.isNotBlank() || !it.video.isNullOrBlank() || it.key in req) }
            val requiredKeys=req+chosen.values.filterNotNull()
            val exNote=exerciseNotes[name].orEmpty()
            // Attach exercise feedback once to the first shareable set, preferentially a video.
            val attach=optional.firstOrNull { !it.video.isNullOrBlank() && (it.key !in requiredKeys || it.note.isNotBlank()) }?.key
                ?: optional.firstOrNull { it.key !in requiredKeys || it.note.isNotBlank() }?.key
            for(key in ordered) {
                val slot=es.firstOrNull { it.key==key }
                val entry=byKey[key]?.takeIf { it.exercise==name }
                if(key in requiredKeys && (entry==null || entry.note.isBlank())) {
                    body.add(FeedbackPart("set:"+key,name+" · "+(slot?.index ?: entry?.index ?: 1),missing=true))
                } else if(entry!=null && (entry in optional || key in chosen.values)) {
                    body.add(FeedbackPart("set:"+key,caption(entry,if(key==attach) exNote else ""),entry.video,
                        missingVideo=key in requiredKeys && entry.video.isNullOrBlank()))
                }
            }
            for(g in groupKeys) if(chosen[g]==null) body.add(FeedbackPart("group:"+g,name,missing=true))
            if(exNote.isNotBlank() && attach==null) body.add(FeedbackPart("exercise:"+PlanParser.digest(name),ExerciseNames.feedbackName(name)+": "+exNote.trim()))
        }
        if(general.isNotBlank()) body.add(FeedbackPart("day",general.trim()))
        if(body.isEmpty()) return FeedbackQueue(emptyList(),slots!=null)
        val heading=if(day.matches(Regex("(?i)^tag\\s+\\d+$"))) "$day Training:" else if(day.isNotBlank()) "$day Training:" else "Tag $dayNumber Training:"
        return FeedbackQueue(listOf(FeedbackPart("heading",heading))+body,slots!=null)
    }
}
