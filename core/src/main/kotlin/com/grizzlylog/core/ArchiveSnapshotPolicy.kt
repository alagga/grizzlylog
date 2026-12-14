package com.grizzlylog.core

/** Preserve verified display values and metadata when an exported workbook
 * differs only in its representation. Real changes remain visible. */
object ArchiveSnapshotPolicy {
    private val dateText=Regex("^(\\d{1,2})[-./ ](\\d{1,2})(?:[-./ ](\\d{4}))?$")
    fun equivalent(a:String,b:String,dateFormatted:Boolean=false):Boolean {
        val x=a.trim();val y=b.trim()
        if(x==y) return true
        val n=PlanParser.decimal(x);val m=PlanParser.decimal(y)
        if(n!=null && m!=null && n.compareTo(m)==0) return true
        if(!dateFormatted) return false
        val d=dateText.matchEntire(x)?.groupValues ?: return false
        val e=dateText.matchEntire(y)?.groupValues ?: return false
        return d[1].toInt()==e[1].toInt() && d[2].toInt()==e[2].toInt() &&
            (d[3].isEmpty() || e[3].isEmpty() || d[3]==e[3])
    }
    fun reconcile(previous:Grid,exported:Grid):Grid {
        val rows=maxOf(previous.rows.size,exported.rows.size)
        var changed=false
        val dates=exported.dateCells.toMutableSet()
        val nonDates=exported.confirmedNonDateCells.toMutableSet()
        val literal=exported.literalRpeTextCells.toMutableSet()
        val merged=List(rows) { r->
            List(maxOf(previous.rows.getOrNull(r)?.size ?: 0,exported.rows.getOrNull(r)?.size ?: 0)) { c->
                val pos=r to c
                val old=previous.rows.getOrNull(r)?.getOrNull(c).orEmpty()
                val fresh=exported.rows.getOrNull(r)?.getOrNull(c).orEmpty()
                val same=equivalent(old,fresh,pos in previous.dateCells && pos in exported.dateCells)
                if(same) {
                    if(pos in previous.dateCells) dates.add(pos)
                    if(pos in previous.confirmedNonDateCells) nonDates.add(pos)
                    if(pos in previous.literalRpeTextCells) literal.add(pos)
                    old
                } else { changed=true;fresh }
            }.dropLastWhile { it.isEmpty() }
        }
        // Keep the entire previously reviewed snapshot for equivalent values:
        // visibility, formatting flags, merged ranges and identity are not
        // reinterpreted from Excel in this case.
        return if(!changed) previous else exported.copy(rows=merged,dateCells=dates,confirmedNonDateCells=nonDates,literalRpeTextCells=literal)
    }
    fun edit(grid:Grid,row:Int,col:Int,before:String,value:String):Grid {
        require(row in grid.rows.indices && col in 0 until 1000 && grid.cell(row,col)==before.trim())
        require(row !in grid.hiddenRows && col !in grid.hiddenColumns)
        require(grid.merges.none { it.contains(row,col) && (it.firstRow!=row || it.firstColumn!=col) })
        val rows=grid.rows.toMutableList()
        val old=rows[row]
        rows[row]=List(maxOf(old.size,col+1)) { c->if(c==col) value.trim() else old.getOrNull(c).orEmpty() }.dropLastWhile { it.isEmpty() }
        val pos=row to col
        return grid.copy(rows=rows,dateCells=grid.dateCells-pos,confirmedNonDateCells=grid.confirmedNonDateCells-pos,literalRpeTextCells=grid.literalRpeTextCells-pos)
    }
}
