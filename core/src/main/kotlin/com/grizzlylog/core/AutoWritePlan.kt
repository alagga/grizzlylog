package com.grizzlylog.core

import java.math.BigDecimal

data class SyncCell(val cell:NoteCell,val after:String,val field:AthleteField)
/** Display only. Never use a diagnostic address to authorize a write. */
data class SyncIssue(val reason:String,val exercise:String="",val setNumber:Int?=null,val range:String="") {
    companion object {
        fun address(row:Int,column:Int):String {
            if(row<0 || column<0) return ""
            var c=column+1
            var letters=""
            while(c>0) { c--;letters=('A'+c%26)+letters;c/=26 }
            return letters+(row+1)
        }
    }
}
data class SyncPlan(val cells:List<SyncCell>,val conflicts:Int=0,val reasons:Map<String,Int> = emptyMap(),val issues:List<SyncIssue> = emptyList()) {
    val changes get()=cells.filter { it.cell.before!=it.after }
}

/** Only confirmed local values, never prescriptions or defaults. Ownership receipts
 * authorize updates only to the exact previously verified literal actual cell. */
object AutoWritePlan {
    private fun canonical(a:Actual)=EntryCodec.encode(a,Prescription(null,null,null),Layout.GROUPED)
    private fun same(a:Actual?,b:Actual?)=a!=null && b!=null && canonical(a)==canonical(b)
    fun build(plan:PlannedDay,grid:Grid,actuals:Map<String,Actual>,checks:Set<String>,reopened:Set<String>,
              notes:Map<String,Pair<String,NoteBaseline>>,owned:Map<Pair<Int,Int>,String>,sessionRpe:BigDecimal?=null):SyncPlan {
        if(plan.week.legacy || plan.week.publication!=Publication.AVAILABLE) return SyncPlan(emptyList())
        val cells=mutableListOf<SyncCell>()
        val reasons=linkedMapOf<String,Int>()
        var conflicts=0
        val issues=mutableListOf<SyncIssue>()
        var exerciseName=""
        var setNumber:Int?=null
        var row=plan.day.headerRow
        var column:Int?=null
        fun conflict(reason:String,detail:String=reason) {
            conflicts++;reasons[reason]=(reasons[reason] ?: 0)+1
            val start=plan.week.startColumn
            val range=column?.let { SyncIssue.address(row,it) }
                ?: (SyncIssue.address(row,start)+":"+SyncIssue.address(row,start+5))
            issues.add(SyncIssue(detail,exerciseName,setNumber,range))
        }
        fun raw(r:Int,c:Int)=grid.rows.getOrNull(r)?.getOrNull(c).orEmpty()
        fun add(r:Int,value:String,already:Boolean=false,offset:Int=2,fixed:Pair<PlanExercise,PlanSet>?=null) {
            row=r
            column=if(offset in listOf(1,2,4)) plan.week.startColumn+offset else null
            val field=when(offset) {
                1 -> AthleteField.VARIABLE_REPS
                4 -> AthleteField.SET_RPE
                2 -> if(fixed==null) AthleteField.ACTUAL else AthleteField.FIXED_WEIGHT_ACTUAL
                else -> { conflict("prescription");return }
            }
            val col=plan.week.startColumn+offset
            val p=r to col;val before=raw(r,col)
            if(before==value || already) return
            if(r !in grid.rows.indices || r in grid.hiddenRows || col in grid.hiddenColumns ||
                p in grid.dateCells || grid.merges.any { it.contains(r,col) }) { conflict("destination");return }
            if(fixed!=null) {
                val decision=FixedWeightActualWrite.decision(fixed.first,fixed.second,before,value)
                if((p in owned && owned[p]!=before) || decision==null) { conflict("destination");return }
                decision.preserveTarget?.let { original->
                    val targetCol=col+1;val target=r to targetCol
                    if(raw(r,targetCol).isNotEmpty() || targetCol in grid.hiddenColumns ||
                        target in grid.dateCells || target in owned || grid.merges.any { it.contains(r,targetCol) }) {
                        column=targetCol;conflict("destination","target_weight");return
                    }
                    cells.add(SyncCell(NoteCell(r,targetCol,""),original,AthleteField.PRESERVE_TARGET_WEIGHT))
                }
            } else if((before.isNotEmpty() && owned[p]!=before) || (before.isEmpty() && p in owned)) { conflict("destination");return }
            val proposed=SyncCell(NoteCell(r,col,before),value,field)
            if(offset==4 && ((r to col-1) in owned || !FreeRpeResult.valid(plan,grid,proposed))) {
                conflict("destination");return
            }
            cells.add(proposed)
        }
        fun alternative(a:Actual,s:PlanSet):String {
            val full=EntryCodec.encodeSheet(a,Prescription(null,null,null),Layout.GROUPED)
            val sameWeight=PlanParser.decimal(s.coachWeight)?.compareTo(a.kg)==0
            val score=a.rpe?.stripTrailingZeros()?.toPlainString()?.replace('.',',')
            return when {
                s.resultOffset==1 && sameWeight && score!=null -> a.repsText+"@"+score
                else -> full
            }
        }
        fun alternateRead(value:String,s:PlanSet,count:Int)=ImportMeasurements.fixedWeightResults(value,s.coachWeight,count,s.resultOffset==1,
            prescribedReps=s.target.reps,literalScalar=s.kg.isBlank())
        for(e in plan.exercises) {
            exerciseName=e.name;setNumber=null;row=e.row;column=null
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
                    setNumber=s.index;row=s.row
                    column=if(s.resultOffset in listOf(1,2,4)) plan.week.startColumn+s.resultOffset else null
                    val k=WorkoutChecklist.key(e,s)
                    if(k in reopened) continue
                    val a=actuals[k]
                    if(a!=null) {
                        if(same(s.actual,a)) continue
                        if(s.resultOffset !in listOf(1,2,4)) { conflict("prescription");continue }
                        val value=if(s.resultOffset==2) EntryCodec.encodeSheet(a,s.target,if(s.ambiguousReps) Layout.GROUPED else Layout.INDIVIDUAL) else alternative(a,s)
                        val decoded=if(s.resultOffset==2) ImportMeasurements.individual(value,s.target.reps) else alternateRead(value,s,1)?.singleOrNull()
                        if(!same(decoded?.editableActual,a)) { conflict("roundtrip");continue }
                        add(s.row,value,offset=s.resultOffset,fixed=(e to s).takeIf { s.resultOffset==2 && s.coachWeight.isNotBlank() })
                    } else if(k in checks && s.measurement?.completionMarker!=true) add(s.row,CompletionMarkers.CHECK,offset=s.resultOffset)
                }
            } else {
                // Reopen does not erase the existing remote slot. Wait for reconfirmation.
                if(keys.any { it in reopened }) continue
                val offset=e.sets.map { it.resultOffset }.distinct().singleOrNull() ?: 0
                val slots=e.sets.map { s->
                    val k=WorkoutChecklist.key(e,s)
                    actuals[k]?.let { if(offset==2) EntryCodec.encodeSheet(it,Prescription(null,null,null),Layout.GROUPED) else alternative(it,s) } ?: CompletionMarkers.CHECK.takeIf { k in checks }
                }
                if(slots.all { it==null }) continue
                val already=e.sets.indices.all { i->
                    val a=actuals[keys[i]];val s=e.sets[i]
                    if(a!=null) same(s.actual,a) else if(keys[i] in checks) s.measurement?.completionMarker==true else s.measurement==null
                }
                if(already) continue
                if(offset !in listOf(1,2,4)) { conflict("prescription");continue }
                column=plan.week.startColumn+offset
                val unclear=e.sets.withIndex().firstOrNull { (i,s)->actuals[keys[i]]!=null && (s.durationSeconds!=null || (s.ambiguousReps && !PlanParser.isRange(s.reps))) }
                if(unclear!=null) {
                    setNumber=unclear.value.index
                    column=plan.week.startColumn+1
                    conflict("prescription",if(unclear.value.durationSeconds!=null) "duration" else "ambiguous")
                    continue
                }
                // Do not remove any measured/marked remote slot, even in a previously owned cell.
                if(e.sets.withIndex().any { (i,s)->slots[i]==null && s.measurement!=null }) { conflict("remote_slot");continue }
                val allNumeric=slots.all { it!=null && it!=CompletionMarkers.CHECK }
                val fixed=e.sets.firstOrNull()?.takeIf { offset==2 && it.coachWeight.isNotBlank() }
                // A shared prefilled load is still needed for unsaved sets. Wait
                // for the complete measured group rather than destroy the target.
                if(fixed!=null && !allNumeric) continue
                val value=if(allNumeric && offset==2) EntryCodec.encodeSheetGroup(keys.map { actuals.getValue(it) },Prescription(null,null,null))
                    else CompletionMarkers.encodeGroup(slots)
                val decoded=if(offset==2) ImportMeasurements.grouped(value,e.sets.first().reps,e.count)
                    else alternateRead(value,e.sets.first(),e.count)
                if(decoded==null || decoded.size!=e.count || decoded.indices.any { i->
                    val a=actuals[keys[i]];val m=decoded[i]
                    if(a!=null) !same(m?.editableActual,a) else if(keys[i] in checks) m?.completionMarker!=true else m!=null
                }) { conflict("roundtrip");continue }
                add(e.row,value,offset=offset,fixed=fixed?.let { e to it })
            }
        }
        // A finished session's score has its own exact header-cell role.
        // Never create a header or overwrite an external nonempty score.
        if(sessionRpe!=null) {
            val target=SessionRpeWrite.destination(plan,grid)
            exerciseName="Session RPE";setNumber=null;row=plan.day.headerRow;column=target?.column
            val value=target?.let { SessionRpeWrite.format(it.before,sessionRpe) }
            if(target==null || value==null) conflict("session_rpe_destination")
            else {
                val pos=target.row to target.column
                val old=SessionRpeWrite.score(target.before)
                if(old?.compareTo(sessionRpe)!=0) {
                    if((old!=null && owned[pos]!=target.before) || (pos in owned && owned[pos]!=target.before))
                        conflict("session_rpe_conflict")
                    else cells.add(SyncCell(target,value,AthleteField.SESSION_RPE))
                }
            }
        }
        for((key,n) in notes) {
            val (text,baseline)=n
            val exercise=plan.exercises.singleOrNull { it.row==baseline.exerciseRow && ExerciseNames.key(it.name)==key }
            exerciseName=exercise?.name.orEmpty();setNumber=null
            row=exercise?.row ?: plan.day.headerRow;column=exercise?.let { plan.week.startColumn+5 }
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
        if(!FixedWeightActualWrite.validPairs(plan,cells)) return SyncPlan(emptyList(),conflicts+1,reasons+("invalid_target_pair" to 1))
        return SyncPlan(cells,conflicts,reasons,issues)
    }
}

/** Narrow, same-cell Session RPE header contract. Coordinates alone are not authorization. */
object SessionRpeWrite {
    private val label=Regex("^Session\\s+RPE\\s*(?::\\s*([0-9]+(?:[.,][0-9]+)?)?\\s*)?$",RegexOption.IGNORE_CASE)
    fun score(text:String):BigDecimal?=label.matchEntire(text.trim())?.groupValues?.get(1)?.let(ImportMeasurements::rpeScalar)
    fun format(before:String,score:BigDecimal):String? {
        if(label.matchEntire(before.trim())==null || score !in BigDecimal.ZERO..BigDecimal.TEN) return null
        return before.substringBefore(':').trim()+": "+score.stripTrailingZeros().toPlainString().replace('.',',')
    }
    fun destination(plan:PlannedDay,grid:Grid):NoteCell? {
        if(plan.week.legacy || plan.week.publication!=Publication.AVAILABLE) return null
        val r=plan.day.headerRow
        if(r!=plan.week.headerRow || r !in grid.rows.indices || r in grid.hiddenRows) return null
        val candidates=(plan.week.startColumn until plan.week.startColumn+6).filter { col->
            grid.cell(r,col).startsWith("Session RPE",ignoreCase=true)
        }
        val c=candidates.singleOrNull()?.takeIf { it==plan.week.sessionRpeLabelColumn && it in 0 until grid.width } ?: return null
        val pos=r to c
        if(c in grid.hiddenColumns || pos in grid.dateCells || grid.merges.any { it.contains(r,c) }) return null
        val before=grid.rows[r].getOrNull(c).orEmpty()
        val match=label.matchEntire(before.trim()) ?: return null
        if(match.groupValues[1].isNotEmpty() && score(before)==null) return null
        return NoteCell(r,c,before)
    }
}
