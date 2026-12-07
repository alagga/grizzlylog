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
    private val qualifier=Regex("^(?:wk\\s*stil|wettkampfstil|(?:im|am|mit|ohne|auf|an|in)\\s+.+)$",RegexOption.IGNORE_CASE)
    private fun continuation(g:Grid,row:Int,c:Int):Boolean = row>0 && row-1 !in g.hiddenRows &&
        exercisePrefix.containsMatchIn(g.cell(row-1,c)) && qualifier.matches(g.cell(row,c)) && g.cell(row,c+1).isBlank()
    private fun anchors(g:Grid,r:Int,c:Int):List<Int> = (r+1 until end(g,r,c)).filter { i->
        i !in g.hiddenRows && meaningful(g.cell(i,c)) && !title(g,i,c) && !continuation(g,i,c) &&
            (1..6).any { meaningful(g.cell(i,c+it)) }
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
        val boundaries=(w.headerRow+1 until end).filter { g.cell(it,c).isNotBlank() && !continuation(g,it,c) }
        return w.visibleExerciseRows.mapNotNull { row->
            val name=g.cell(row,c)+if(row+1<end && row+1 !in g.hiddenRows && continuation(g,row+1,c)) " "+g.cell(row+1,c) else ""
            val rawSchema=g.cell(row,c+1)
            val match=schema.matchEntire(rawSchema)
            val prescribedCount=match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..50 }
            val prescribedReps=match?.groupValues?.get(2).orEmpty()
            val next=boundaries.firstOrNull { it>row } ?: end
            val merge=g.merges.singleOrNull { it.firstRow==row && it.firstColumn==c && it.lastColumn==c+1 }
            val physical=(row until minOf(next,merge?.lastRow ?: next,end)).filter { i->
                i !in g.hiddenRows && (2..6).any { meaningful(g.cell(i,c+it)) }
            }
            val count=prescribedCount ?: physical.size.takeIf { it>0 } ?: return@mapNotNull null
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
                val weight=weightRow?.let { g.cell(it,c+2) }.orEmpty()
                val performedReps=sr?.let { g.cell(it,c+4) }.orEmpty()
                val actualRpe=sr?.let { g.cell(it,c+5) }.orEmpty()
                val kg=weightRow?.takeUnless { g.ambiguousDate(it,c+2) }?.let { PlanParser.decimal(weight) }?.takeIf { it.signum()>=0 }
                val reps=sr?.takeUnless { g.ambiguousDate(it,c+4) }?.let { PlanParser.positiveInt(performedReps) }
                val rpe=sr?.takeUnless { g.ambiguousDate(it,c+5) }?.let { PlanParser.decimal(actualRpe) }?.takeIf { it>=java.math.BigDecimal.ONE && it<=java.math.BigDecimal.TEN }
                val a=if(kg!=null && reps!=null) Actual(reps,kg,rpe) else null
                val raw=if(weight.isNotBlank() || actualRpe.isNotBlank()) listOf(performedReps,weight,actualRpe).joinToString(" | ") else ""
                PlanSet(index+1,displayRow,prescribedReps.ifBlank { if(weight.isBlank()) performedReps else "" },
                    g.cell(displayRow,c+3),g.cell(displayRow,c+6),raw,a,
                    (displayRow to c+2) in red || (displayRow to c+4) in red,g.cell(displayRow,c+7),
                    ambiguousReps=g.ambiguousDate(displayRow,c+4),
                    importDetail=if(weightRow!=null && weightRow!=sr) weight else "",
                    ambiguousKg=g.ambiguousDate(displayRow,c+3),ambiguousRpe=g.ambiguousDate(displayRow,c+6),
                    identityAmbiguousReps=(displayRow to c+4) in g.dateCells)
            }
            PlanExercise(name,row,count,if(physical.size>1) Layout.INDIVIDUAL else Layout.GROUPED,sets,
                raw=rawSchema.takeIf { it.isNotBlank() && match==null }.orEmpty(),
                countMismatch=physical.size>count,notes=g.cell(row,c+7))
        }
    }
}
