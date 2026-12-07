package com.grizzlylog.core

/** A deliberately narrow test write: fill exactly one empty actual cell. No overwrite or clear. */
data class ActualWriteCandidate(val fingerprint:String,val dayRow:Int,val weekColumn:Int,
    val exerciseRow:Int,val row:Int,val column:Int,val exercise:String,val setIndices:List<Int>,val value:String)

object SheetWritePreview {
    fun candidates(plan:PlannedDay,local:Map<String,Actual>,grid:Grid):List<ActualWriteCandidate> {
        if(plan.week.legacy || plan.week.publication!=Publication.AVAILABLE) return emptyList()
        val c=plan.week.startColumn+2
        fun empty(r:Int)=r !in grid.hiddenRows && c !in grid.hiddenColumns &&
            (r to c) !in grid.dateCells && grid.cell(r,c).isBlank() &&
            grid.merges.none { it.contains(r,c) }
        return plan.exercises.flatMap { e->
            if(e.warmup || e.countMismatch || e.raw.isNotBlank() || e.sets.size!=e.count || e.sets.isEmpty()) emptyList()
            else if(e.layout==Layout.INDIVIDUAL) e.sets.mapNotNull { s->
                val a=local[WorkoutChecklist.key(e,s)] ?: return@mapNotNull null
                if(s.ambiguousReps || s.actual!=null || s.rawActual.isNotBlank() || !empty(s.row)) return@mapNotNull null
                ActualWriteCandidate(plan.fingerprint,plan.day.headerRow,plan.week.startColumn,e.row,s.row,c,e.name,listOf(s.index),
                    EntryCodec.encode(a,s.target,Layout.INDIVIDUAL))
            } else {
                val values=e.sets.map { local[WorkoutChecklist.key(e,it)] }
                if(!empty(e.row) || values.any { it==null } || e.sets.any { it.actual!=null || it.ambiguousReps || it.rawActual.isNotBlank() }) emptyList()
                else listOf(ActualWriteCandidate(plan.fingerprint,plan.day.headerRow,plan.week.startColumn,e.row,e.row,c,e.name,e.sets.map { it.index },
                    EntryCodec.encodeGroup(values.filterNotNull(),Prescription(null,null,null))))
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
