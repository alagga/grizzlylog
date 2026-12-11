package com.grizzlylog.core

/** Bounded modern-day write guards. Coordinates alone are not authorization.
 * Read the day/week headers, name/order anchors and selected week's physical rows.
 * Earlier warm-up rows also depend on other week counts. No whole-block download. */
object WriteGuard {
    fun windows(grid:Grid,plan:PlannedDay):List<GridReadWindow>? {
        if(plan.week.legacy || plan.week.publication!=Publication.AVAILABLE) return null
        val h=plan.day.headerRow
        val c=plan.week.startColumn
        val anchor=(0 until grid.width).filter { grid.cell(h,it).equals("Order",true) }.singleOrNull() ?: return null
        if(h<0 || h+2>=grid.rows.size || c<anchor+2 || c+6>grid.width) return null
        val end=(h+2 until grid.rows.size).firstOrNull { grid.cell(it,anchor).equals("Order",true) } ?: grid.rows.size
        val discoveredEnd=GridDiscovery.discover(grid).days.firstOrNull { it.headerRow>h }?.headerRow ?: grid.rows.size
        if(end!=discoveredEnd || plan.exercises.any { e->e.row !in h+2 until end || e.sets.any { it.row !in h+2 until end } }) return null
        val first=plan.week.visibleExerciseRows.firstOrNull()?.takeIf { it in h+2 until end } ?: return null
        val out=mutableListOf(GridReadWindow(h,first,0,grid.width))
        out.add(GridReadWindow(first,end,anchor,anchor+2))
        out.add(GridReadWindow(first,end,c,c+6))
        if(end<grid.rows.size) out.add(GridReadWindow(end,minOf(end+2,grid.rows.size),anchor,anchor+2))
        return out.takeIf { it.sumOf { w->(w.lastRow-w.firstRow).toLong()*(w.lastColumn-w.firstColumn) }<=GridReadWindow.MAX_CELLS }
    }
    fun contains(windows:List<GridReadWindow>,row:Int,column:Int)=
        windows.any { row in it.firstRow until it.lastRow && column in it.firstColumn until it.lastColumn }
    private fun intersects(w:GridReadWindow,m:MergeRegion)=w.firstRow<m.lastRow && w.lastRow>m.firstRow &&
        w.firstColumn<m.lastColumn && w.lastColumn>m.firstColumn

    /** Exact cached values, date evidence, visibility and merge topology in all guards.
     * Unread regions are NOT considered fresh; a changed guard requires explicit refresh. */
    fun matches(cached:Grid,fresh:Grid,windows:List<GridReadWindow>):Boolean {
        if(windows.isEmpty()) return false
        fun merges(g:Grid)=g.merges.filter { m->windows.any { intersects(it,m) } }.toSet()
        if(merges(cached)!=merges(fresh)) return false
        fun raw(g:Grid,r:Int,c:Int)=g.rows.getOrNull(r)?.getOrNull(c).orEmpty()
        for(w in windows) {
            for(r in w.firstRow until w.lastRow) {
                if((r in cached.hiddenRows)!=(r in fresh.hiddenRows)) return false
                for(c in w.firstColumn until w.lastColumn) {
                    val p=r to c
                    if((c in cached.hiddenColumns)!=(c in fresh.hiddenColumns) || raw(cached,r,c)!=raw(fresh,r,c) ||
                        (p in cached.dateCells)!=(p in fresh.dateCells) ||
                        (p in cached.confirmedNonDateCells)!=(p in fresh.confirmedNonDateCells)) return false
                }
            }
        }
        return true
    }

    /** Single-column destination range, including the physical area of any merged note anchor. */
    fun readback(cells:List<NoteCell>):GridReadWindow? {
        if(cells.isEmpty() || cells.map { it.row to it.column }.distinct().size!=cells.size) return null
        val col=cells.map { it.column }.distinct().singleOrNull() ?: return null
        val first=cells.minOf { it.row }
        val end=cells.maxOf { it.merge?.lastRow ?: it.row+1 }
        if(col<0 || first<0 || end<=first || end-first>GridReadWindow.MAX_CELLS) return null
        return GridReadWindow(first,end,col,col+1)
    }
}
