package com.grizzlylog.core

/** Guarded read-only patch of a modern actual or set-count cell. Full-block freshness
 * is unchanged. Legacy, ambiguous identity and structural context changes fall back.
 * No partial data is a write preflight. */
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
            ReviewKind.MISSING_WEIGHT,ReviewKind.MISSING_REPS,ReviewKind.AMBIGUOUS_VALUE,ReviewKind.COUNT_MISMATCH)) return null
        val (p,e)=exercise(plans,f) ?: return null
        val r=f.row ?: return null
        val col=f.column ?: return null
        val countIssue=f.kind==ReviewKind.COUNT_MISMATCH
        if(p.week.legacy || col!=p.week.startColumn+(if(countIssue) 0 else 2) || r in grid.hiddenRows ||
            col in grid.hiddenColumns || grid.cell(r,col)!=f.cellValue || (e.countMismatch && !countIssue)) return null
        if(countIssue && (r!=e.row || !e.countMismatch)) return null
        val header=p.day.headerRow
        val next=GridDiscovery.discover(grid).days.firstOrNull { it.headerRow>header }?.headerRow
        // Include all week/exercise headers, set/merge context and the next day boundary.
        val occupied=grid.rows.indexOfLast { line->line.any { it.isNotBlank() } }+1
        val last=GridReadWindow.extent(grid.rows.size,occupied,grid.merges)
        val end=minOf(grid.rows.size,(next?.plus(2) ?: (last+2).coerceAtMost(grid.rows.size)))
        // Ignore formatting-only tail columns; keep all occupied columns and merge extents.
        val width=maxOf(grid.rows.maxOfOrNull { line->line.indexOfLast { it.isNotBlank() }+1 } ?: 0,
            grid.merges.maxOfOrNull { it.lastColumn } ?: 0).coerceAtMost(grid.width)
        if(header<0 || r !in header until end || col !in 0 until width ||
            (end-header).toLong()*width>GridReadWindow.MAX_CELLS) return null
        return GridReadWindow(header,end,0,width)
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
        if(f.prescriptionIssue || (f.kind.category==ReviewCategory.STRUCTURE && f.kind!=ReviewKind.COUNT_MISMATCH) || f.kind==ReviewKind.ORPHAN_QUALIFIER) return null
        val row=f.row ?: return null
        val col=f.column ?: return null
        val text=grid.cell(row,col)
        if(text.isBlank() || row in grid.hiddenRows || col in grid.hiddenColumns) return null
        val (p,e)=exercise(plans,f) ?: return null
        if(p.week.publication!=Publication.AVAILABLE) return null
        if(f.kind==ReviewKind.COUNT_MISMATCH) {
            // Confirm only a valid count at the original anchor, with matching physical slots.
            if(p.week.legacy || row!=e.row || col!=p.week.startColumn || e.countMismatch ||
                PlanParser.positiveInt(text)!=e.count || e.count!=e.sets.size ||
                findings.any { it.kind==f.kind && it.row==row && it.column==col }) return null
            return text.takeIf { it!=f.cellValue || (f.actualCount ?: e.count)<e.count }
        }
        if(text==f.cellValue || e.countMismatch) return null
        if(findings.any { it.kind==f.kind && (it.row==row && it.column==col && (f.set==null || it.set==f.set) ||
                it.week==f.week && it.day==f.day && it.exercise==f.exercise && it.detail==f.detail &&
                it.set==f.set && it.row==row) }) return null
        val measured=e.sets.filter { (f.set==null || it.index==f.set) && it.row==row }.mapNotNull { it.measurement }
        if(measured.isEmpty() || (f.set==null && measured.size!=e.sets.size) || measured.any {
                !it.recognizedNotation || !it.hasKnownValues || it.completionMarker ||
                it.repsDate || it.weightDate || it.rpeDate || when(f.kind) {
                    ReviewKind.MISSING_WEIGHT -> it.kg==null
                    ReviewKind.MISSING_REPS -> it.reps==null
                    ReviewKind.AMBIGUOUS_VALUE -> it.reps==null || it.kg==null || it.rpe==null
                    else -> it.reps==null || it.kg==null
                } }) return null
        return text
    }
}
