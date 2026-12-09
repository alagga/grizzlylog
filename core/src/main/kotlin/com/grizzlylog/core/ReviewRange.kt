package com.grizzlylog.core

/** A guarded, read-only patch of a modern historical actual cell. The cached full-block
 * timestamp must not be advanced. Structural, legacy, oversized and active-plan
 * cases use the normal full block refresh. No partial data is a write preflight. */
object ReviewRange {
    private fun exercise(plans:List<PlannedDay>,f:ImportFinding):Pair<PlannedDay,PlanExercise>? {
        val row=f.row ?: return null
        return plans.filter { it.day.title==f.day && it.week.label==f.week }.flatMap { p->
            p.exercises.filter { e->e.label.title==f.exercise && e.label.detail==f.detail &&
                (e.row==row || e.sets.any { it.row==row }) &&
                (f.set==null || e.sets.any { it.index==f.set }) }.map { p to it }
        }.singleOrNull()
    }

    fun window(grid:Grid,plans:List<PlannedDay>,f:ImportFinding):GridReadWindow? {
        if(f.legacy || f.prescriptionIssue || f.kind !in setOf(ReviewKind.UNKNOWN_PATTERN,ReviewKind.DATE_VALUE,
            ReviewKind.MISSING_WEIGHT,ReviewKind.MISSING_REPS,ReviewKind.AMBIGUOUS_VALUE)) return null
        val (p,e)=exercise(plans,f) ?: return null
        val r=f.row ?: return null
        val col=f.column ?: return null
        if(p.week.legacy || col!=p.week.startColumn+2 || r in grid.hiddenRows ||
            col in grid.hiddenColumns || grid.cell(r,col)!=f.cellValue || e.countMismatch) return null
        val header=p.day.headerRow
        val next=GridDiscovery.discover(grid).days.firstOrNull { it.headerRow>header }?.headerRow
        // Include all week/exercise headers, set/merge context and the next day boundary.
        val end=minOf(grid.rows.size,(next?.plus(2) ?: grid.rows.size))
        if(header<0 || r !in header until end || col !in 0 until grid.width ||
            (end-header).toLong()*grid.width>GridReadWindow.MAX_CELLS) return null
        return GridReadWindow(header,end,0,grid.width)
    }

    fun inside(window:GridReadWindow,pos:Pair<Int,Int>)=pos.first in window.firstRow until window.lastRow &&
        pos.second in window.firstColumn until window.lastColumn

    /** All other returned values and structural metadata must match the cached context.
     * Blank/removed/hidden cells are not evidence of repair. Unverified regions remain cached. */
    fun patch(old:Grid,fresh:Grid,window:GridReadWindow,row:Int,column:Int):Grid? {
        val target=row to column
        if(!inside(window,target) || row !in old.rows.indices || column !in 0 until old.width ||
            fresh.cell(row,column).isBlank() || fresh.cell(row,column) in setOf("?","/","-","–","x") ||
            old.merges.toSet()!=fresh.merges.toSet()) return null
        if(old.hiddenRows.filter { it in window.firstRow until window.lastRow }.toSet()!=fresh.hiddenRows.filter { it in window.firstRow until window.lastRow }.toSet() ||
            old.hiddenColumns.filter { it in window.firstColumn until window.lastColumn }.toSet()!=fresh.hiddenColumns.filter { it in window.firstColumn until window.lastColumn }.toSet()) return null
        fun raw(g:Grid,r:Int,c:Int)=g.rows.getOrNull(r)?.getOrNull(c).orEmpty()
        for(r in window.firstRow until window.lastRow) for(c in window.firstColumn until window.lastColumn) {
            val pos=r to c
            if(pos!=target && (raw(old,r,c)!=raw(fresh,r,c) ||
                (pos in old.dateCells)!=(pos in fresh.dateCells) ||
                (pos in old.confirmedNonDateCells)!=(pos in fresh.confirmedNonDateCells))) return null
        }
        val updated=old.rows.toMutableList()
        val line=updated[row].toMutableList()
        while(line.size<=column) line.add("")
        line[column]=raw(fresh,row,column)
        updated[row]=line
        fun replaceFlag(oldFlags:Set<Pair<Int,Int>>,newFlags:Set<Pair<Int,Int>>)=
            if(target in newFlags) oldFlags+target else oldFlags-target
        return old.copy(rows=updated,dateCells=replaceFlag(old.dateCells,fresh.dateCells),
            confirmedNonDateCells=replaceFlag(old.confirmedNonDateCells,fresh.confirmedNonDateCells))
    }

    /** Do not label a hidden, removed, shifted or still ambiguous observation "fixed".
     * A recognized nonblank measurement must remain at the same exercise/set location. */
    fun correctedValue(grid:Grid,plans:List<PlannedDay>,findings:List<ImportFinding>,f:ImportFinding):String? {
        if(f.prescriptionIssue || f.kind.category==ReviewCategory.STRUCTURE || f.kind==ReviewKind.ORPHAN_QUALIFIER) return null
        val row=f.row ?: return null
        val col=f.column ?: return null
        val text=grid.cell(row,col)
        if(text.isBlank() || text==f.cellValue || row in grid.hiddenRows || col in grid.hiddenColumns) return null
        val (p,e)=exercise(plans,f) ?: return null
        if(p.week.publication!=Publication.AVAILABLE || e.countMismatch) return null
        if(findings.any { it.row==row && it.column==col ||
                it.week==f.week && it.day==f.day && it.exercise==f.exercise && it.detail==f.detail &&
                it.set==f.set && it.row==row }) return null
        val measured=e.sets.filter { (f.set==null || it.index==f.set) && it.row==row }.mapNotNull { it.measurement }
        if(measured.isEmpty() || (f.set==null && measured.size!=e.sets.size) || measured.any {
                !it.recognizedNotation || it.reps==null || it.kg==null || it.completionMarker ||
                it.repsDate || it.weightDate || it.rpeDate }) return null
        return text
    }
}
