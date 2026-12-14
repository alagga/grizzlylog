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

    fun windows(grid:Grid,plans:List<PlannedDay>,f:ImportFinding):List<GridReadWindow>? {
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
        val anchor=(0 until grid.width).firstOrNull { grid.cell(header,it).equals("Order",true) } ?: return null
        val week=p.week.startColumn
        if(week<anchor+2 || week+6>grid.width || header+2>e.row) return null
        // Sparse guards: day/week headings, exercise identity and its own physical set rows.
        // Include neighboring name boundaries, not all other exercises or weeks.
        val next=GridDiscovery.discover(grid).days.firstOrNull { it.headerRow>header }?.headerRow ?: grid.rows.size
        val physicalEnd=maxOf(e.row+1,e.sets.maxOfOrNull { it.row+1 } ?: e.row+1,
            grid.merges.filter { it.firstRow==e.row &&
                (it.firstColumn==anchor+1 || it.firstColumn==week) }.maxOfOrNull { it.lastRow } ?: e.row+1)
        val start=maxOf(header+2,e.row-1)
        val end=minOf(next,grid.rows.size,physicalEnd+1)
        if(r !in start until end || e.row !in start until end || physicalEnd>end) return null
        val ranges=listOf(
            GridReadWindow(header,header+2,anchor,anchor+2),
            GridReadWindow(header,header+2,week,week+6),
            GridReadWindow(start,end,anchor,anchor+2),
            GridReadWindow(start,end,week,week+6)
        )
        return ranges.takeIf { it.sumOf { w->(w.lastRow-w.firstRow).toLong()*(w.lastColumn-w.firstColumn) }<=GridReadWindow.MAX_CELLS }
    }

    fun inside(window:GridReadWindow,pos:Pair<Int,Int>)=pos.first in window.firstRow until window.lastRow &&
        pos.second in window.firstColumn until window.lastColumn

    /** All other returned values and structural metadata must match the cached context.
     * Blank/removed/hidden cells are not evidence of repair. Unverified regions remain cached. */
    fun patch(old:Grid,fresh:Grid,windows:List<GridReadWindow>,row:Int,column:Int):Grid? {
        val target=row to column
        if(windows.none { inside(it,target) } || row !in old.rows.indices || column !in 0 until old.width ||
            fresh.cell(row,column).isBlank() || fresh.cell(row,column) in setOf("?","/","-","–","x") ||
            old.merges.toSet()!=fresh.merges.toSet()) return null
        for(window in windows) if(old.hiddenRows.filter { it in window.firstRow until window.lastRow }.toSet()!=fresh.hiddenRows.filter { it in window.firstRow until window.lastRow }.toSet() ||
            old.hiddenColumns.filter { it in window.firstColumn until window.lastColumn }.toSet()!=fresh.hiddenColumns.filter { it in window.firstColumn until window.lastColumn }.toSet()) return null
        fun raw(g:Grid,r:Int,c:Int)=g.rows.getOrNull(r)?.getOrNull(c).orEmpty()
        for(window in windows) for(r in window.firstRow until window.lastRow) for(c in window.firstColumn until window.lastColumn) {
            val pos=r to c
            if(pos!=target && (raw(old,r,c)!=raw(fresh,r,c) ||
                (pos in old.dateCells)!=(pos in fresh.dateCells) ||
                (pos in old.confirmedNonDateCells)!=(pos in fresh.confirmedNonDateCells) ||
                (pos in old.literalRpeTextCells)!=(pos in fresh.literalRpeTextCells))) return null
        }
        val updated=old.rows.toMutableList()
        val line=updated[row].toMutableList()
        while(line.size<=column) line.add("")
        line[column]=raw(fresh,row,column)
        updated[row]=line
        fun replaceFlag(oldFlags:Set<Pair<Int,Int>>,newFlags:Set<Pair<Int,Int>>)=
            if(target in newFlags) oldFlags+target else oldFlags-target
        return old.copy(rows=updated,dateCells=replaceFlag(old.dateCells,fresh.dateCells),
            confirmedNonDateCells=replaceFlag(old.confirmedNonDateCells,fresh.confirmedNonDateCells),
            literalRpeTextCells=replaceFlag(old.literalRpeTextCells,fresh.literalRpeTextCells))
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
