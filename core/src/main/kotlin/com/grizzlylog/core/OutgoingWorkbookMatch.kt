package com.grizzlylog.core

/** A manually selected outgoing XLSX must match the fresh old plan, not an
 * incoming copy. Compare published day/week layout and visible training cells.
 * Date-formatted spreadsheet values can differ between Google and OOXML. */
object OutgoingWorkbookMatch {
    private fun equal(a:String,b:String):Boolean {
        if(a==b) return true
        val n=PlanParser.decimal(a);val m=PlanParser.decimal(b)
        return n!=null && m!=null && n.compareTo(m)==0
    }
    fun matches(old:Grid,exported:Grid):Boolean {
        val a=GridDiscovery.discover(old).days
        val b=GridDiscovery.discover(exported).days
        if(a.isEmpty() || a.size!=b.size) return false
        var compared=0
        for((i,d) in a.withIndex()) {
            val e=b[i]
            if(d.title.trim()!=e.title.trim() || d.headerRow!=e.headerRow) return false
            val aw=d.weeks.filter { it.publication==Publication.AVAILABLE }
            val bw=e.weeks.filter { it.publication==Publication.AVAILABLE }
            if(aw.map { it.number to it.startColumn }!=bw.map { it.number to it.startColumn }) return false
            val anchor=(0 until old.width).firstOrNull { old.cell(d.headerRow,it).equals("Order",true) } ?: return false
            val end=a.getOrNull(i+1)?.headerRow ?: old.rows.size
            for(w in aw) {
                val c=w.startColumn
                val other=bw.single { it.startColumn==c }
                if(w.visibleExerciseRows!=other.visibleExerciseRows) return false
                for(r in d.headerRow+2 until end) {
                    if(r in old.hiddenRows) continue
                    if(!equal(old.cell(r,anchor+1),exported.cell(r,anchor+1))) return false
                    for(k in c..c+4) {
                        val pos=r to k
                        if(k in old.hiddenColumns) continue
                        if(pos in old.dateCells && pos !in old.confirmedNonDateCells) continue
                        if(pos in exported.dateCells && pos !in old.dateCells) return false
                        val left=old.cell(r,k);val right=exported.cell(r,k)
                        if(!equal(left,right)) return false
                        if(left.isNotEmpty()) compared++
                    }
                }
            }
        }
        return compared>0
    }
}
