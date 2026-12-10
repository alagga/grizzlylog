package com.grizzlylog.core

import java.util.Locale

/** Historical template with exercise and separate actual/target weight/RPE in each week.
 * Physical columns remain distinct, including repeated week labels. Read-only projection. */
object LegacyPlanReader {
    private val columns=listOf("übung","schema","ist gewicht","ziel gewicht","wdh","ist rpe","ziel rpe","erklärungen")
    private val week=Regex("^Woche\\s+(\\d+)(?:\\s.*)?$",RegexOption.IGNORE_CASE)
    private val day=Regex("^(?:Tag\\s+\\d+|Montag|Dienstag|Mittwoch|Donnerstag|Freitag|Samstag|Sonntag)(?:\\s.*)?$",RegexOption.IGNORE_CASE)
    private val schema=Regex("^(\\d+)\\s*[x×]\\s*(.+)$",RegexOption.IGNORE_CASE)
    private fun norm(s:String)=s.trim().lowercase(Locale.ROOT).replace(Regex("\\s+")," ").removeSuffix(".")
    private fun meaningful(s:String)=norm(s) !in setOf("","/","-","–","x","off","entfällt")
    private fun header(g:Grid,r:Int,c:Int)=columns.indices.all { norm(g.cell(r,c+it))==columns[it] }
    private fun title(g:Grid,r:Int,c:Int)=day.matches(g.cell(r,c))
    private fun end(g:Grid,r:Int,c:Int)=(r+1 until g.rows.size).firstOrNull { title(g,it,c)||header(g,it,c) } ?: g.rows.size
    private val exercisePrefix=Regex("^[A-Za-z]\\d+\\)")
    private val qualifier=Regex("^(?:wk[\\s-]*stil|wettkampfstil|(?:im|am|mit|ohne|auf|an|in)\\s+.+|\\d+(?:[.,]\\d+)?\\s*(?:sek\\.?|sekunden)\\s+.*pausiert|unilateral,?\\s+wenn\\s+möglich)$",RegexOption.IGNORE_CASE)
    fun isTechniqueQualifier(text:String)=qualifier.matches(text.trim())
    /** A technique label immediately below an ordered exercise with no independent
     * schema is part of that exercise. Its measured row remains a separate set. */
    private fun continuation(g:Grid,row:Int,c:Int):Boolean = row>0 && row-1 !in g.hiddenRows &&
        exercisePrefix.containsMatchIn(g.cell(row-1,c)) && qualifier.matches(g.cell(row,c)) && g.cell(row,c+1).isBlank()
    private fun boundaries(g:Grid,r:Int,c:Int,stop:Int):List<Int> =
        (r+1 until stop).filter { g.cell(it,c).isNotBlank() && !continuation(g,it,c) }
    private fun anchors(g:Grid,r:Int,c:Int):List<Int> {
        val stop=end(g,r,c)
        val boundaries=boundaries(g,r,c,stop)
        return boundaries.filterIndexed { index,i->
            i !in g.hiddenRows && meaningful(g.cell(i,c)) && !title(g,i,c) &&
                (i until (boundaries.getOrNull(index+1) ?: stop)).any { row->
                    row !in g.hiddenRows && (1..6).any { meaningful(g.cell(row,c+it)) }
                }
        }
    }
    fun discover(g:Grid):Discovery? {
        val width=g.width
        val headers=g.rows.indices.mapNotNull { r->
            val cols=(0 until width).filter { header(g,r,it) }
            if(cols.isEmpty()) null else r to cols
        }
        if(headers.isEmpty()) return null
        val first=headers.first().first
        val labels=headers.flatMap { it.second }.distinct().mapNotNull { c->
            val label=(0 until first).map { g.cell(it,c) }.firstOrNull { week.matches(it) } ?: return@mapNotNull null
            val num=week.matchEntire(label)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it>0 } ?: return@mapNotNull null
            Triple(c,label,num)
        }
        if(labels.isEmpty()) return null
        val days=headers.mapIndexedNotNull { idx,(r,cols)->
            val lower=if(idx==0) 0 else headers[idx-1].first+1
            val titles=cols.mapNotNull { c->(r-1 downTo lower).firstOrNull { title(g,it,c) }?.let { g.cell(it,c) } }
            val name=titles.firstOrNull() ?: return@mapIndexedNotNull null
            val weeks=labels.map { (c,label,num)->
                val heading=(r-1 downTo lower).firstOrNull { title(g,it,c) }
                val hidden=r in g.hiddenRows || heading in g.hiddenRows || (c..c+7).any { it in g.hiddenColumns }
                val rows=if(c in cols && !hidden && heading!=null && g.cell(heading,c).equals(name,true)) anchors(g,r,c) else emptyList()
                val status=when {
                    hidden -> Publication.HIDDEN
                    c !in cols || heading==null || !g.cell(heading,c).equals(name,true) -> Publication.NEEDS_REVIEW
                    rows.isEmpty() -> Publication.NOT_RELEASED
                    else -> Publication.AVAILABLE
                }
                WeekPreview(label,num,c,r,status,rows,null,legacy=true)
            }
            DayPreview(name,r,weeks)
        }
        return Discovery(days,if(days.isEmpty()) listOf("Historical headers without recognized days") else emptyList())
    }
    fun exercises(g:Grid,w:WeekPreview,red:Set<Pair<Int,Int>>):List<PlanExercise> {
        if(w.publication!=Publication.AVAILABLE || !w.legacy) return emptyList()
        val c=w.startColumn
        val end=end(g,w.headerRow,c)
        // Any nonblank exercise-column cell is a boundary, including disabled placeholders.
        val boundaries=boundaries(g,w.headerRow,c,end)
        return w.visibleExerciseRows.mapNotNull { row->
            val technique=if(row+1<end && row+1 !in g.hiddenRows && continuation(g,row+1,c)) g.cell(row+1,c) else ""
            val sourceName=listOf(g.cell(row,c),technique).filter { it.isNotBlank() }.joinToString(" ")
            val name=ExerciseNames.historicalDisplay(sourceName)
            val rawSchema=g.cell(row,c+1)
            val match=schema.matchEntire(rawSchema)
            val prescribedCount=match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..50 }
            val prescribedReps=match?.groupValues?.get(2).orEmpty()
            val next=boundaries.firstOrNull { it>row } ?: end
            val merge=g.merges.singleOrNull { it.firstRow==row && it.firstColumn==c && it.lastColumn==c+1 }
            val physical=(row until minOf(next,merge?.lastRow ?: next,end)).filter { i->
                i !in g.hiddenRows && (2..6).any { meaningful(g.cell(i,c+it)) }
            }
            // A total-reps or other text prescription is still an exercise, not zero data.
            val count=prescribedCount ?: physical.size
            val size=maxOf(count,physical.size).coerceAtMost(100)
            val sets=(0 until size).map { index->
                val sr=physical.getOrNull(index)
                val displayRow=sr ?: row
                // An explicitly merged weight is shared by its rows. Never infer from an ordinary blank.
                val weightRow=sr?.let { r->
                    if(g.cell(r,c+2).isNotBlank()) r else g.merges.singleOrNull { m->
                        m.firstColumn==c+2 && m.lastColumn==c+3 && m.firstRow>=row && m.lastRow<=next &&
                            m.firstRow !in g.hiddenRows && m.contains(r,c+2)
                    }?.firstRow ?: r
                }
                val weight=weightRow?.let { g.cell(it,c+2) }.orEmpty().takeUnless { weightRow!=sr && CompletionMarkers.isMarker(it) }.orEmpty()
                val performedReps=sr?.let { g.cell(it,c+4) }.orEmpty()
                val actualRpe=sr?.let { g.cell(it,c+5) }.orEmpty()
                val measurement=ImportMeasurements.legacy(performedReps,weight,actualRpe,
                    sr?.let { g.ambiguousDate(it,c+4) }==true,weightRow?.let { g.ambiguousDate(it,c+2) }==true,
                    sr?.let { g.ambiguousDate(it,c+5) }==true)
                val raw=measurement?.raw.orEmpty()
                PlanSet(index+1,displayRow,prescribedReps,
                    g.cell(displayRow,c+3),g.cell(displayRow,c+6),raw,measurement?.actual,
                    (displayRow to c+2) in red || (displayRow to c+4) in red,g.rows.getOrNull(displayRow)?.getOrNull(c+7).orEmpty(),
                    ambiguousReps=g.ambiguousDate(row,c+1),
                    importDetail=if(weightRow!=null && weightRow!=sr) weight else "",
                    ambiguousKg=g.ambiguousDate(displayRow,c+3),ambiguousRpe=g.ambiguousDate(displayRow,c+6),
                    identityAmbiguousReps=(row to c+1) in g.dateCells,measurement=measurement)
            }
            PlanExercise(name,row,count,if(physical.size>1) Layout.INDIVIDUAL else Layout.GROUPED,sets,
                prescriptionText=rawSchema.takeIf { it.isNotBlank() && prescribedCount==null }.orEmpty(),
                countMismatch=physical.size>count,notes=g.rows.getOrNull(row)?.getOrNull(c+7).orEmpty(),techniqueSuffix=technique)
        }
    }
}
