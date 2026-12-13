package com.grizzlylog.core

enum class ReviewCategory { PATTERN, STRUCTURE, SOURCE }
enum class ReviewSeverity { ERROR, WARNING }
enum class ReviewPriority { PLAN, MAIN_LIFTS, OTHER, WARNING }
/** UI sections only: warnings do not become errors because of exercise relevance. */
enum class ReviewSection { PLAN, MAIN_LIFTS, OTHER, MAIN_WARNING, STRUCTURE_WARNING, MISSING_VALUES, UNCERTAIN_VALUES, IGNORED }
enum class ReviewKind(val category:ReviewCategory,val severity:ReviewSeverity=ReviewSeverity.WARNING) {
    UNKNOWN_PATTERN(ReviewCategory.PATTERN,ReviewSeverity.ERROR), ORPHAN_QUALIFIER(ReviewCategory.PATTERN,ReviewSeverity.ERROR),
    MISSING_ANCHOR(ReviewCategory.STRUCTURE,ReviewSeverity.ERROR), COUNT_MISMATCH(ReviewCategory.STRUCTURE),
    LAYOUT(ReviewCategory.STRUCTURE,ReviewSeverity.ERROR), DATE_VALUE(ReviewCategory.SOURCE,ReviewSeverity.ERROR),
    MISSING_WEIGHT(ReviewCategory.SOURCE), MISSING_REPS(ReviewCategory.SOURCE),
    AMBIGUOUS_VALUE(ReviewCategory.SOURCE)
}
/** Local evidence only. Physical zero-based coordinates, never raw diagnostic logs. */
data class ImportFinding(
    val kind:ReviewKind,val week:String,val day:String,val row:Int?,val column:Int?,
    val exercise:String="",val detail:String="",val set:Int?=null,val raw:String="",
    val legacy:Boolean=false,val grouped:Boolean=false,val timed:Boolean=false,
    val expectedCount:Int?=null,val actualCount:Int?=null,val cellValue:String?=null,
    val prescriptionIssue:Boolean=false
) {
    val family:LiftFamily? get()=ImportPolicy.family(listOf(exercise,detail).joinToString(" "))
    fun priority(currentBlock:Boolean):ReviewPriority = when {
        kind in setOf(ReviewKind.LAYOUT,ReviewKind.MISSING_ANCHOR,ReviewKind.ORPHAN_QUALIFIER) -> ReviewPriority.PLAN
        currentBlock && (prescriptionIssue || kind==ReviewKind.COUNT_MISMATCH) -> ReviewPriority.PLAN
        kind.severity==ReviewSeverity.WARNING -> ReviewPriority.WARNING
        family!=null -> ReviewPriority.MAIN_LIFTS
        else -> ReviewPriority.OTHER
    }
    fun section(currentBlock:Boolean):ReviewSection = when(priority(currentBlock)) {
        ReviewPriority.PLAN -> ReviewSection.PLAN
        ReviewPriority.MAIN_LIFTS -> ReviewSection.MAIN_LIFTS
        ReviewPriority.OTHER -> ReviewSection.OTHER
        ReviewPriority.WARNING -> when {
            kind==ReviewKind.COUNT_MISMATCH -> ReviewSection.STRUCTURE_WARNING
            family!=null -> ReviewSection.MAIN_WARNING
            kind==ReviewKind.MISSING_WEIGHT || kind==ReviewKind.MISSING_REPS -> ReviewSection.MISSING_VALUES
            else -> ReviewSection.UNCERTAIN_VALUES
        }
    }
    val proposedCorrection:String? get()=if(kind==ReviewKind.UNKNOWN_PATTERN) ImportMeasurements.correctionHint(raw) else null
    /** A changed value or location invalidates a prior acknowledgement. */
    fun acknowledgementKey(sheet:String,tab:Int):String=PlanParser.digest(listOf(sheet,tab.toString(),kind.name,week,day,row.toString(),column.toString(),exercise,detail,set.toString(),raw,cellValue.orEmpty(),expectedCount.toString(),actualCount.toString()).joinToString("") { it.length.toString()+":"+it })
    val cell:String get()=if(row!=null && column!=null) SheetWritePreview.a1(row,column) else ""
}

object ImportReview {
    /** The newest numbered block of each source is the review reference,
     * regardless of whether its connection is active. Offline status controls
     * editing and sync actions, never the severity of the same evidence. */
    fun referenceBlock(blocks:List<BlockEntry>):Int? = blocks
        .filter { PlanSelection.number(it.title)!=null }
        .sortedWith(compareByDescending<BlockEntry> { PlanSelection.number(it.title) ?: -1 }.thenBy { it.id })
        .firstOrNull()?.id

    /** Plan errors are never hidden by a stale acknowledgement. */
    fun isIgnored(finding:ImportFinding,reference:Boolean,acknowledged:Boolean):Boolean =
        acknowledged && finding.priority(reference)!=ReviewPriority.PLAN

    fun collect(grid:Grid,discovery:Discovery,plans:List<PlannedDay>):List<ImportFinding> {
        val out=mutableListOf<ImportFinding>()
        for(warning in discovery.warnings) out.add(ImportFinding(ReviewKind.LAYOUT,"","",null,null,raw=warning))
        for(d in discovery.days) for(w in d.weeks.filter { it.publication==Publication.NEEDS_REVIEW })
            out.add(ImportFinding(ReviewKind.LAYOUT,w.label,d.title,w.headerRow,w.startColumn,raw=grid.cell(w.headerRow,w.startColumn),legacy=w.legacy))
        for(p in plans) {
            val w=p.week;val c=w.startColumn
            fun add(kind:ReviewKind,row:Int,col:Int,e:PlanExercise?=null,s:PlanSet?=null,raw:String=grid.cell(row,col),
                    expected:Int?=null,actual:Int?=null,prescription:Boolean=false) {
                out.add(ImportFinding(kind,w.label,p.day.title,row,col,e?.label?.title.orEmpty(),e?.label?.detail.orEmpty(),
                    s?.index,raw,w.legacy,e?.layout==Layout.GROUPED,s?.durationSeconds!=null || e?.sets?.any { it.durationSeconds!=null }==true,expected,actual,grid.cell(row,col),prescription))
            }
            for(row in w.visibleExerciseRows) if(p.exercises.none { it.row==row }) {
                val nameCol=if(w.legacy)c else (0 until grid.width).firstOrNull { grid.cell(p.day.headerRow,it).equals("Order",true) }?.plus(1)
                val name=nameCol?.let { grid.cell(row,it) }.orEmpty()
                val label=ExerciseNames.presentation(name)
                out.add(ImportFinding(ReviewKind.MISSING_ANCHOR,w.label,p.day.title,row,c,label.title,label.detail,
                    raw=grid.cell(row,c),legacy=w.legacy,cellValue=grid.cell(row,c)))
            }
            for(e in p.exercises) {
                val ac=c+2
                if(e.countMismatch) add(ReviewKind.COUNT_MISMATCH,e.row,c+(if(w.legacy) 1 else 0),e,expected=e.count,actual=e.sets.size)
                if(LegacyPlanReader.isTechniqueQualifier(e.name)) {
                    val nameCol=if(w.legacy)c else (0 until grid.width).firstOrNull { grid.cell(p.day.headerRow,it).equals("Order",true) }?.plus(1) ?: c
                    add(ReviewKind.ORPHAN_QUALIFIER,e.row,nameCol,e)
                }
                if(e.raw.isNotBlank() && e.sharedWeight==null && !e.completionMarker && e.sets.none { it.measurement!=null }) {
                    val kind=if(grid.ambiguousDate(e.row,ac)) ReviewKind.DATE_VALUE else ReviewKind.UNKNOWN_PATTERN
                    add(kind,e.row,ac,e,raw=e.raw)
                }
                for(s in e.sets) {
                    val r=s.row;val m=s.measurement
                    if(s.ambiguousReps && s.reps.isNotBlank() && !PlanParser.isRange(s.reps))
                        add(ReviewKind.DATE_VALUE,if(w.legacy)e.row else r,c+1,e,s,raw=s.reps,prescription=true)
                    if(s.ambiguousKg && s.kg.isNotBlank() && !PlanParser.isRange(s.kg)) add(ReviewKind.DATE_VALUE,r,c+3,e,s,raw=s.kg,prescription=true)
                    if(s.ambiguousRpe && s.rpe.isNotBlank() && !PlanParser.isRange(s.rpe)) add(ReviewKind.DATE_VALUE,r,c+(if(w.legacy)6 else 4),e,s,raw=s.rpe,prescription=true)
                    if(m==null || m.completionMarker || m.raw.trim()=="?") continue
                    if(m.repsDate) add(ReviewKind.DATE_VALUE,r,c+(if(w.legacy)4 else 2),e,s,raw=m.repsText.ifBlank { m.raw })
                    if(m.weightDate) {
                        val weightRow=if(w.legacy && s.importDetail.isNotBlank()) grid.merges.firstOrNull { it.firstColumn==ac && it.contains(r,ac) }?.firstRow ?: r else r
                        add(ReviewKind.DATE_VALUE,weightRow,ac,e,s,raw=m.weightText.ifBlank { m.raw })
                    }
                    if(m.rpeDate) add(ReviewKind.DATE_VALUE,r,c+(if(w.legacy)5 else 2),e,s,raw=m.rpeText.ifBlank { m.raw })
                    if(m.repsDate || m.weightDate || m.rpeDate) continue
                    if(!m.recognizedNotation) {
                        add(ReviewKind.UNKNOWN_PATTERN,r,ac,e,s,raw=m.raw)
                        continue
                    }
                    if(m.kg==null) add(if(m.weightText.isBlank()) ReviewKind.MISSING_WEIGHT else ReviewKind.AMBIGUOUS_VALUE,r,ac,e,s,raw=m.raw)
                    if(m.reps==null && !m.durationLoad) add(if(m.repsText.isBlank()) ReviewKind.MISSING_REPS else ReviewKind.AMBIGUOUS_VALUE,r,c+(if(w.legacy)4 else 2),e,s,raw=m.raw)
                    if(m.rpe==null && m.rpeRange==null && m.rpeSides==null && m.rpeText.isNotBlank() && m.rpeText!="?")
                        add(ReviewKind.AMBIGUOUS_VALUE,r,c+(if(w.legacy)5 else 2),e,s,raw=m.raw)
                }
            }
        }
        return out.distinct()
    }
}
