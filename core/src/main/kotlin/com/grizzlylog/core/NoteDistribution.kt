package com.grizzlylog.core

/** Keep delimiters in the preceding cell so our own distributed text is reversible. */
object NoteDistribution {
    private val boundary=Regex("(?:\\r\\n|\\r|\\n)+|(?<=[.!?])[ \\t]+")
    fun split(text:String,capacity:Int):List<String> {
        require(capacity>0)
        if(capacity==1) return listOf(text)
        val out=mutableListOf<String>()
        var start=0
        for(m in boundary.findAll(text)) {
            if(out.size>=capacity-1) break
            val stop=m.range.last+1
            if(stop==text.length) break
            if(text.substring(start,stop).isNotBlank()) { out.add(text.substring(start,stop));start=stop }
        }
        out.add(text.substring(start))
        while(out.size<capacity) out.add("")
        return out
    }
    fun join(cells:List<String>):String=buildString {
        for(cell in cells.filter { it.isNotEmpty() }) {
            if(isNotEmpty() && !last().isWhitespace() && !cell.first().isWhitespace()) append('\n')
            append(cell)
        }
    }
}

data class NoteCell(val row:Int,val column:Int,val before:String,val merge:MergeRegion?=null)
data class NoteBaseline(val fingerprint:String,val exerciseRow:Int,val cells:List<NoteCell>)
data class NoteWriteCandidate(val baseline:NoteBaseline,val key:String,val text:String,val values:List<String>) {
    fun changedIndices()=values.indices.filter { values[it]!=baseline.cells[it].before }
}

/** Only an unambiguous modern exercise and verified note column are eligible. */
object NoteWritePreview {
    fun capture(plan:PlannedDay,e:PlanExercise,grid:Grid):NoteBaseline? {
        if(plan.week.legacy || plan.week.publication!=Publication.AVAILABLE || e.countMismatch ||
            plan.exercises.count { ExerciseNames.key(it.name)==ExerciseNames.key(e.name) }!=1) return null
        val col=plan.week.startColumn+5
        if(!grid.cell(plan.day.headerRow+1,col).equals("Notizen",true) || col in grid.hiddenColumns) return null
        if(!e.warmup && (e.sets.isEmpty() || e.sets.size!=e.count)) return null
        val rows=(listOf(e.row)+e.sets.map { it.row }).distinct().sorted()
        if(rows.any { it in grid.hiddenRows || it !in grid.rows.indices || (it to col) in grid.dateCells }) return null
        fun raw(row:Int)=grid.rows[row].getOrNull(col).orEmpty() // sparse trailing blank; raw preflight must still verify
        if(plan.exercises.any { it.row!=e.row && (it.row in rows || it.sets.any { s->s.row in rows }) }) return null
        val cells=mutableListOf<NoteCell>()
        for(row in rows) {
            val matches=grid.merges.filter { it.contains(row,col) }
            if(matches.size>1) return null
            val merge=matches.singleOrNull()
            if(merge!=null) {
                if(merge.firstColumn!=col || merge.lastColumn!=col+1 ||
                    (merge.firstRow until merge.lastRow).any { it !in rows }) return null
                if(row!=merge.firstRow) {
                    if(raw(row).isNotEmpty()) return null
                    continue
                }
            }
            cells.add(NoteCell(row,col,raw(row),merge))
        }
        return cells.takeIf { it.isNotEmpty() && it.sumOf { cell->cell.before.length }<=50000 }?.let { NoteBaseline(plan.fingerprint,e.row,it) }
    }
    fun candidate(plan:PlannedDay,key:String,text:String,baseline:NoteBaseline,grid:Grid):NoteWriteCandidate? {
        if(text.length>10000 || baseline.fingerprint!=plan.fingerprint) return null
        val e=plan.exercises.singleOrNull { it.row==baseline.exerciseRow && ExerciseNames.key(it.name)==key } ?: return null
        if(capture(plan,e,grid)!=baseline) return null
        val values=NoteDistribution.split(text,baseline.cells.size)
        return NoteWriteCandidate(baseline,key,text,values).takeIf { it.changedIndices().isNotEmpty() }
    }
    fun matchesExpected(cell:CellSnapshot,expected:String):Boolean =
        cell.field==AthleteField.NOTES && preflight(cell,cell)==WriteDecision.ALLOW &&
            if(expected.isEmpty()) (cell.rawType=="blank" && cell.rawValue==null) || (cell.rawType=="string" && cell.rawValue=="")
            else cell.rawType=="string" && cell.rawValue==expected
}
