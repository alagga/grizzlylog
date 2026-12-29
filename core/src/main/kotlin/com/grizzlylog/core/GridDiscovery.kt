package com.grizzlylog.core

import java.util.Locale

/** Read-only projection. Coordinates are zero-based, matching Sheets grid indices.
 * The future adapter must resolve formatted values, hiddenByUser/hiddenByFilter
 * and fetch the complete section, not truncate to visible cells.
 */
data class MergeRegion(val firstRow:Int,val lastRow:Int,val firstColumn:Int,val lastColumn:Int) {
    fun contains(row:Int,column:Int)=row in firstRow until lastRow && column in firstColumn until lastColumn
}
data class Grid(
    val rows: List<List<String>>,
    val hiddenRows: Set<Int> = emptySet(),
    val hiddenColumns: Set<Int> = emptySet(),
    val merges: List<MergeRegion> = emptyList(),
    val dateCells: Set<Pair<Int,Int>> = emptySet(),
    // Retain original format flags for identity/write guards; separately verify display values.
    val confirmedNonDateCells: Set<Pair<Int,Int>> = emptySet(),
    // Literal decimal strings (0–10) verified from source userEnteredValue;
    // a formatted numeric coach target or a formula is not this evidence.
    val literalRpeTextCells:Set<Pair<Int,Int>> = emptySet()
) {
    val width: Int = rows.maxOfOrNull { it.size } ?: 0
    fun cell(row: Int, column: Int): String =
        rows.getOrNull(row)?.getOrNull(column)?.trim().orEmpty()
    fun ambiguousDate(row:Int,column:Int):Boolean =
        cell(row,column).isNotBlank() && (row to column) in dateCells && (row to column) !in confirmedNonDateCells
}
enum class Publication { AVAILABLE, NOT_RELEASED, HIDDEN, NEEDS_REVIEW }
data class WeekPreview(
    val label: String,
    val number: Int,
    val startColumn: Int,
    val headerRow: Int,
    val publication: Publication,
    val visibleExerciseRows: List<Int>,
    val sessionRpeLabelColumn: Int?,
    val legacy:Boolean=false,
    val sessionRpeText:String=""
)
data class DayPreview(val title: String, val headerRow: Int, val weeks: List<WeekPreview>) {
    fun publicationAt(column:Int):Publication = weeks.firstOrNull { it.startColumn==column }?.publication
        ?: if(weeks.isNotEmpty() && weeks.all { it.publication==Publication.HIDDEN }) Publication.HIDDEN else Publication.NOT_RELEASED
}
data class Discovery(val days: List<DayPreview>, val warnings: List<String>)

object GridDiscovery {
    private val week = Regex("^Woche\\s+(\\d+)(?:\\s.*)?$", RegexOption.IGNORE_CASE)
    private val columns = listOf("sätze", "wdh", "ist-kg", "ziel-kg", "rpe", "notizen")
    private val whitespace=Regex("\\s+")
    private fun norm(text: String) = text.trim().lowercase(Locale.ROOT).replace(whitespace, " ")
    private fun Grid.isHeader(row: Int, column: Int): Boolean =
        cell(row,column).equals("Order",ignoreCase=true) &&
            cell(row,column+1).isNotBlank() &&
            norm(cell(row+1,column)) == "nr" &&
            norm(cell(row+1,column+1)) == "übung"
    private fun positiveCount(text: String): Boolean =
        text.replace(',', '.').toBigDecimalOrNull()?.let { it.signum() > 0 && it.stripTrailingZeros().scale() <= 0 } == true
    private fun meaningful(text: String): Boolean = text.trim().lowercase(Locale.ROOT) !in
        setOf("", "/", "-", "–", "x", "off", "entfällt")

    private fun validColumns(grid:Grid,row:Int,col:Int)=
        columns.indices.all { norm(grid.cell(row+1,col+it))==columns[it] }

    /** Header evidence only. Hidden days are boundaries, never evidence of a published workout. */
    fun hasBlockStructure(grid:Grid):Boolean {
        var modern=false
        var legacy=false
        for((r,cells) in grid.rows.withIndex()) for(c in cells.indices) {
            val value=cells[c].trim()
            if(value.equals("Übung",true)) legacy=true
            if(!value.equals("Order",true) || !grid.isHeader(r,c)) continue
            modern=true
            for(col in c+2 until cells.size) {
                val match=week.matchEntire(grid.cell(r,col)) ?: continue
                if((match.groupValues[1].toIntOrNull() ?: 0)>0 && validColumns(grid,r,col)) return true
            }
        }
        return !modern && legacy && LegacyPlanReader.discover(grid)?.days.orEmpty().any { day->
            day.weeks.any { it.publication!=Publication.NEEDS_REVIEW }
        }
    }

    fun discover(grid: Grid): Discovery {
        val width=grid.width
        val headers = grid.rows.indices.flatMap { row ->
            (0 until width).filter { grid.isHeader(row,it) }.map { row to it }
        }
        if(headers.isEmpty()) LegacyPlanReader.discover(grid)?.let { return it }
        val warnings = mutableListOf<String>()
        val days = headers.mapIndexed { index, (row, anchor) ->
            val end = headers.getOrNull(index+1)?.first ?: grid.rows.size
            val weeks = (anchor+2 until grid.width).mapNotNull { col ->
                val label = grid.cell(row,col)
                val match = week.matchEntire(label) ?: return@mapNotNull null
                val number = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                val valid = validColumns(grid,row,col)
                val headerHidden = row in grid.hiddenRows || row+1 in grid.hiddenRows ||
                    anchor in grid.hiddenColumns || anchor+1 in grid.hiddenColumns ||
                    (col until col+columns.size).any { it in grid.hiddenColumns }
                // Identify only exercise anchors, not merged continuation or warmup-only rows.
                val exerciseRows = if (valid && !headerHidden) (row+2 until end).filter { r ->
                    r !in grid.hiddenRows && grid.cell(r,anchor+1).isNotBlank() &&
                        positiveCount(grid.cell(r,col)) &&
                        (meaningful(grid.cell(r,col+1)) || meaningful(grid.cell(r,col+2)) || meaningful(grid.cell(r,col+3)) ||
                         meaningful(grid.cell(r,col+4)))
                } else emptyList()
                val status = when {
                    headerHidden -> Publication.HIDDEN
                    !valid -> Publication.NEEDS_REVIEW
                    exerciseRows.isNotEmpty() -> Publication.AVAILABLE
                    else -> Publication.NOT_RELEASED
                }
                if (!valid) warnings += "Unrecognized week columns at row $row, column $col"
                val rpeLabel = (col until minOf(col+columns.size,grid.width)).firstOrNull {
                    norm(grid.cell(row,it)).let { it=="session rpe" || it.startsWith("session rpe:") }
                }
                val sessionRpeText=rpeLabel?.let { grid.cell(row,it).substringAfter(':',"").trim() }.orEmpty()
                WeekPreview(label,number,col,row,status,exerciseRows,rpeLabel,sessionRpeText=sessionRpeText)
            }
            if (weeks.isEmpty()) warnings += "No week groups at row $row"
            DayPreview(grid.cell(row,anchor+1),row,weeks)
        }
        if (days.isEmpty()) warnings += "No supported day headers"
        return Discovery(days,warnings)
    }
}
