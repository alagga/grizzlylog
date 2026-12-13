package com.grizzlylog.core

data class SyncCell(val cell:NoteCell,val after:String,val field:AthleteField,val sharedWeightReplacement:Boolean=false)
data class SyncPlan(val cells:List<SyncCell>,val conflicts:Int=0,val reasons:Map<String,Int> = emptyMap(),
                    val sharedWeightConflicts:List<SyncCell> = emptyList()) {
    val changes get()=cells.filter { it.cell.before!=it.after }
}

/** Only confirmed local values, never prescriptions or defaults. Ownership receipts
 * authorize updates only to the exact previously verified literal actual cell. */
object AutoWritePlan {
    /** Explicitly approved scalar only: raw literal must equal the preview, never a formula or rounded number. */
    fun matchesSharedWeight(cell:SyncCell,snapshot:CellSnapshot):Boolean {
        if(!cell.sharedWeightReplacement || cell.field!=AthleteField.ACTUAL || snapshot.field!=AthleteField.ACTUAL ||
            snapshot.identity.row!=cell.cell.row || snapshot.identity.column!=cell.cell.column ||
            preflight(snapshot,snapshot)!=WriteDecision.ALLOW) return false
        val displayed=PlanParser.decimal(cell.cell.before) ?: return false
        if(displayed.signum()<0) return false
        val raw=snapshot.rawValue ?: return false
        return when(snapshot.rawType) {
            "string" -> raw==cell.cell.before
            "number" -> raw.toBigDecimalOrNull()?.compareTo(displayed)==0
            else -> false
        }
    }
    private fun canonical(a:Actual)=EntryCodec.encode(a,Prescription(null,null,null),Layout.GROUPED)
    private fun same(a:Actual?,b:Actual?)=a!=null && b!=null && canonical(a)==canonical(b)
    fun build(plan:PlannedDay,grid:Grid,actuals:Map<String,Actual>,checks:Set<String>,reopened:Set<String>,
              notes:Map<String,Pair<String,NoteBaseline>>,owned:Map<Pair<Int,Int>,String>,approvedSharedWeights:Set<SyncCell> = emptySet()):SyncPlan {
        if(plan.week.legacy || plan.week.publication!=Publication.AVAILABLE) return SyncPlan(emptyList())
        val cells=mutableListOf<SyncCell>()
        val sharedWeightConflicts=mutableListOf<SyncCell>()
        val reasons=linkedMapOf<String,Int>()
        var conflicts=0
        fun conflict(reason:String) { conflicts++;reasons[reason]=(reasons[reason] ?: 0)+1 }
        val col=plan.week.startColumn+2
        fun raw(r:Int,c:Int)=grid.rows.getOrNull(r)?.getOrNull(c).orEmpty()
        fun add(r:Int,value:String,already:Boolean=false,offset:Int=2) {
            val field=when(offset) {
                1 -> AthleteField.VARIABLE_REPS
                2 -> AthleteField.ACTUAL
                4 -> AthleteField.SET_RPE
                else -> { conflict("prescription");return }
            }
            val col=plan.week.startColumn+offset
            val p=r to col;val before=raw(r,col)
            if(before==value || already) return
            if(r !in grid.rows.indices || r in grid.hiddenRows || col in grid.hiddenColumns ||
                p in grid.dateCells || grid.merges.any { it.contains(r,col) }) { conflict("destination");return }
             if((before.isNotEmpty() && owned[p]!=before) || (before.isEmpty() && p in owned)) { conflict("destination");return }
            cells.add(SyncCell(NoteCell(r,col,before),value,field))
        }
        fun alternative(a:Actual,s:PlanSet):String {
            val full=canonical(a)
            return if(s.resultOffset==1 && PlanParser.decimal(s.coachWeight)?.compareTo(a.kg)==0)
                a.repsText+"@"+full.substringAfterLast('@') else full
        }
        for(e in plan.exercises) {
            val keys=if(e.warmup) listOf(WorkoutChecklist.key(e)) else e.sets.map { WorkoutChecklist.key(e,it) }
            if(keys.none { it !in reopened && (it in actuals || it in checks) }) continue
            if(e.warmup) {
                val k=keys.single()
                if(k in checks && k !in reopened) add(e.row,CompletionMarkers.CHECK,e.completionMarker)
                continue
            }
            if(e.countMismatch || e.sets.size!=e.count || e.sets.isEmpty()) { conflict("layout");continue }
            if(e.layout==Layout.INDIVIDUAL) {
                for(s in e.sets) {
                    val k=WorkoutChecklist.key(e,s)
                    if(k in reopened) continue
                    val a=actuals[k]
                    if(a!=null) {
                        if(same(s.actual,a)) continue
                        if(s.resultOffset==0) { conflict("prescription");continue }
                        val value=if(s.resultOffset==2) EntryCodec.encode(a,s.target,if(s.ambiguousReps) Layout.GROUPED else Layout.INDIVIDUAL) else alternative(a,s)
                        val decoded=if(s.resultOffset==2) ImportMeasurements.individual(value,s.target.reps) else ImportMeasurements.fixedWeightResults(value,s.coachWeight,1,s.resultOffset==1)?.singleOrNull()
                        if(!same(decoded?.editableActual,a)) { conflict("roundtrip");continue }
                        add(s.row,value,offset=s.resultOffset)
                    } else if(k in checks && s.measurement?.completionMarker!=true) add(s.row,CompletionMarkers.CHECK,offset=s.resultOffset)
                }
            } else {
                // Reopen does not erase the existing remote slot. Wait for reconfirmation.
                if(keys.any { it in reopened }) continue
                val offset=e.sets.map { it.resultOffset }.distinct().singleOrNull() ?: 0
                val slots=e.sets.map { s->
                    val k=WorkoutChecklist.key(e,s)
                    actuals[k]?.let { if(offset==2) canonical(it) else alternative(it,s) } ?: CompletionMarkers.CHECK.takeIf { k in checks }
                }
                if(slots.all { it==null }) continue
                val already=e.sets.indices.all { i->
                    val a=actuals[keys[i]];val s=e.sets[i]
                    if(a!=null) same(s.actual,a) else if(keys[i] in checks) s.measurement?.completionMarker==true else s.measurement==null
                }
                if(already) continue
                if(offset==0) { conflict("prescription");continue }
                if(e.sets.withIndex().any { (i,s)->actuals[keys[i]]!=null && (s.durationSeconds!=null || (s.ambiguousReps && !PlanParser.isRange(s.reps))) }) { conflict("prescription");continue }
                // Do not remove any measured/marked remote slot, even in a previously owned cell.
                if(e.sets.withIndex().any { (i,s)->slots[i]==null && s.measurement!=null }) { conflict("remote_slot");continue }
                val allNumeric=slots.all { it!=null && it!=CompletionMarkers.CHECK }
                val value=if(allNumeric && offset==2) EntryCodec.encodeGroup(keys.map { actuals.getValue(it) },Prescription(null,null,null))
                    else CompletionMarkers.encodeGroup(slots)
                val decoded=if(offset==2) ImportMeasurements.grouped(value,e.sets.first().reps,e.count)
                    else ImportMeasurements.fixedWeightResults(value,e.sets.first().coachWeight,e.count,offset==1)
                if(decoded==null || decoded.size!=e.count || decoded.indices.any { i->
                    val a=actuals[keys[i]];val m=decoded[i]
                    if(a!=null) !same(m?.editableActual,a) else if(keys[i] in checks) m?.completionMarker!=true else m!=null
                }) { conflict("roundtrip");continue }
                add(e.row,value,offset=offset)
            }
        }
        for((key,n) in notes) {
            val (text,baseline)=n
            val exercise=plan.exercises.singleOrNull { it.row==baseline.exerciseRow && ExerciseNames.key(it.name)==key }
            if(exercise==null || baseline.fingerprint!=plan.fingerprint) { conflict("note");continue }
            val fresh=NoteWritePreview.capture(plan,exercise,grid)
            if(fresh==null) { conflict("note");continue }
            val desired=NoteDistribution.split(text,fresh.cells.size)
            if(fresh.cells.map { it.before }==desired) continue
            // If a newer edit was made while our previous note batch was in flight,
            // rebase only the same physical anchors, and only onto exact verified own values.
            val safeBaseline=if(fresh==baseline) baseline else fresh.takeIf {
                fresh.cells.size==baseline.cells.size && fresh.cells.zip(baseline.cells).all { (now,old)->
                    now.row==old.row && now.column==old.column && now.merge==old.merge &&
                        (now.before==old.before || (now.row to now.column) in owned && owned[now.row to now.column]==now.before)
                }
            }
            val candidate=safeBaseline?.let { NoteWritePreview.candidate(plan,key,text,it,grid) }
            if(candidate==null) { conflict("note");continue }
            cells.addAll(candidate.baseline.cells.mapIndexed { i,c->SyncCell(c,candidate.values[i],AthleteField.NOTES) })
        }
        if(cells.map { it.cell.row to it.cell.column }.distinct().size!=cells.size) return SyncPlan(emptyList(),conflicts+1,reasons+("duplicate_destination" to 1))
        return SyncPlan(cells,conflicts,reasons,sharedWeightConflicts)
    }
}
