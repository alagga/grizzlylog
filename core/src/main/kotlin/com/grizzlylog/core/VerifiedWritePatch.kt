package com.grizzlylog.core

/** Local projection only, never a write preflight. Use exact confirmed literal text. */
data class VerifiedCellChange(val row:Int,val column:Int,val before:String,val after:String,val field:AthleteField?=null)
object VerifiedWritePatch {
    fun apply(grid:Grid,changes:List<VerifiedCellChange>):Grid? {
        if(changes.isEmpty() || changes.map { it.row to it.column }.distinct().size!=changes.size) return null
        val rows=grid.rows.toMutableList()
        val literal=grid.literalRpeTextCells.toMutableSet()
        for(change in changes) {
            val r=change.row;val c=change.column
            if(r !in rows.indices || c !in 0 until grid.width || r in grid.hiddenRows || c in grid.hiddenColumns ||
                (r to c) in grid.dateCells || rows[r].getOrNull(c).orEmpty()!=change.before) return null
            if(change.field==AthleteField.SET_RPE) {
                val t=SyncCell(NoteCell(r,c,change.before),change.after,AthleteField.SET_RPE)
                if(GridDiscovery.discover(grid).days.none { d->d.weeks.any { w->
                    w.startColumn+4==c && FreeRpeResult.valid(PlanParser.day(grid,d,w),grid,t)
                } }) return null
            }
            val merge=grid.merges.filter { it.contains(r,c) }
            if(merge.size>1 || merge.any { it.firstRow!=r || it.firstColumn!=c }) return null
            val row=rows[r].toMutableList()
            while(row.size<=c) row.add("")
            row[c]=change.after;rows[r]=row
            if(ImportMeasurements.rpeScalar(change.after)!=null) literal.add(r to c) else literal.remove(r to c)
        }
        return grid.copy(rows=rows,literalRpeTextCells=literal)
    }
}
