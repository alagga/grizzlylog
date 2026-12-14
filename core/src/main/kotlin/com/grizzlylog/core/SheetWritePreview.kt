package com.grizzlylog.core

/** A deliberately narrow test write: fill exactly one empty actual cell. No overwrite or clear. */
data class ActualWriteCandidate(val fingerprint:String,val dayRow:Int,val weekColumn:Int,
    val exerciseRow:Int,val row:Int,val column:Int,val exercise:String,val setIndices:List<Int>,val value:String)

object SheetWritePreview {
    fun candidates(plan:PlannedDay,local:Map<String,Actual>,grid:Grid,checked:Set<String> = emptySet()):List<ActualWriteCandidate> {
        if(plan.week.legacy || plan.week.publication!=Publication.AVAILABLE) return emptyList()
        val c=plan.week.startColumn+2
        fun empty(r:Int)=r !in grid.hiddenRows && c !in grid.hiddenColumns &&
            (r to c) !in grid.dateCells && grid.cell(r,c).isBlank() &&
            grid.merges.none { it.contains(r,c) }
        return plan.exercises.flatMap { e->
            if(e.warmup) {
                if(WorkoutChecklist.key(e) in checked && e.raw.isBlank() && empty(e.row))
                    listOf(ActualWriteCandidate(plan.fingerprint,plan.day.headerRow,plan.week.startColumn,e.row,e.row,c,e.name,listOf(0),CompletionMarkers.CHECK))
                else emptyList()
            } else if(e.countMismatch || e.raw.isNotBlank() || e.sets.size!=e.count || e.sets.isEmpty()) emptyList()
            else if(e.layout==Layout.INDIVIDUAL) e.sets.mapNotNull { s->
                val k=WorkoutChecklist.key(e,s)
                val a=local[k]
                val marker=k in checked && a==null
                if((a==null && !marker) || s.resultOffset!=2 || s.completed || s.rawActual.isNotBlank() || !empty(s.row)) return@mapNotNull null
                ActualWriteCandidate(plan.fingerprint,plan.day.headerRow,plan.week.startColumn,e.row,s.row,c,e.name,listOf(s.index),
                    if(marker) CompletionMarkers.CHECK else EntryCodec.encodeSheet(requireNotNull(a),s.target,if(s.ambiguousReps) Layout.GROUPED else Layout.INDIVIDUAL))
            } else {
                val values=e.sets.map { local[WorkoutChecklist.key(e,it)] }
                val markers=e.sets.map { WorkoutChecklist.key(e,it) in checked && local[WorkoutChecklist.key(e,it)]==null }
                val slots=values.mapIndexed { i,a->if(markers[i]) CompletionMarkers.CHECK else a?.let { EntryCodec.encodeSheet(it,Prescription(null,null,null),Layout.GROUPED) } }
                // Do not fill a partially completed grouped cell: empty-only sync cannot safely append later.
                if(!empty(e.row) || slots.any { it==null } || e.sets.any { it.completed || it.rawActual.isNotBlank() } || e.sets.withIndex().any { (i,s)->!markers[i] && (s.durationSeconds!=null || (s.ambiguousReps && !PlanParser.isRange(s.reps))) }) emptyList()
                else listOf(ActualWriteCandidate(plan.fingerprint,plan.day.headerRow,plan.week.startColumn,e.row,e.row,c,e.name,e.sets.map { it.index },
                    if(markers.any { it }) CompletionMarkers.encodeGroup(slots) else EntryCodec.encodeSheetGroup(values.filterNotNull(),Prescription(null,null,null))))
            }
        }.groupBy { it.row to it.column }.values.filter { it.size==1 }.map { it.single() }
    }
    fun canFill(baseline:CellSnapshot,fresh:CellSnapshot)=
        baseline.field==AthleteField.ACTUAL && fresh.field==AthleteField.ACTUAL &&
        baseline.rawType=="blank" && baseline.rawValue==null &&
        preflight(baseline,fresh)==WriteDecision.ALLOW
    fun a1(row:Int,column:Int):String {
        require(row>=0 && column>=0)
        var x=column+1
        val b=StringBuilder()
        while(x>0) { x--;b.append(('A'.code+x%26).toChar());x/=26 }
        return b.reverse().toString()+(row+1)
    }
}
