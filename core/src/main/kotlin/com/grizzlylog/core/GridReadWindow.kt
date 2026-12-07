package com.grizzlylog.core

/** Zero-based, half-open windows: never build a rich JSON response for an entire large grid. */
data class GridReadWindow(val firstRow:Int,val lastRow:Int,val firstColumn:Int,val lastColumn:Int) {
    fun a1()=columnName(firstColumn)+(firstRow+1)+":"+columnName(lastColumn-1)+lastRow
    companion object {
        const val MAX_CELLS=6000
        private fun columnName(column:Int):String {
            require(column>=0)
            var n=column+1L
            val out=StringBuilder()
            while(n>0) { n--;out.append(('A'.code+(n%26).toInt()).toChar());n/=26 }
            return out.reverse().toString()
        }
        /** Include merges anchored in the occupied prefix, including continuation rows. */
        fun extent(rows:Int,used:Int,merges:List<MergeRegion>):Int {
            require(rows>=0 && used in 0..rows)
            return maxOf(used,merges.filter { it.firstRow<used }.maxOfOrNull { it.lastRow } ?: 0).coerceAtMost(rows)
        }
        fun partition(rows:Int,columns:Int,maxCells:Int=MAX_CELLS):List<GridReadWindow> {
            require(rows>=0 && columns>0 && maxCells>0)
            val result=mutableListOf<GridReadWindow>()
            val width=minOf(columns,maxCells)
            val height=maxOf(1,maxCells/width)
            var row=0
            while(row<rows) {
                val end=minOf(rows.toLong(),row.toLong()+height).toInt()
                var col=0
                while(col<columns) {
                    val right=minOf(columns.toLong(),col.toLong()+width).toInt()
                    result.add(GridReadWindow(row,end,col,right));col=right
                }
                row=end
            }
            return result
        }
    }
}
