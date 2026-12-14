package com.grizzlylog.core

import java.io.*
import java.math.BigDecimal
import java.time.LocalDate

/** Disposable computed data, never a backup format or an input to Sheets.
 * Explicit schema, bounded fields and no polymorphic/object deserialization. */
data class CachedProjection(val discovery:Discovery,val days:List<Pair<Int,PlannedDay>>,
    val review:List<ImportFinding>,val blockDate:StatsBlockDate?,val statistics:StatsDataset?=null)

object ProjectionCodec {
    const val SCHEMA=1
    /** Canonical grid semantics; ordering of unordered metadata is immaterial.
     * Trailing empty columns are omitted by the existing snapshot format. */
    fun inputKey(sheet:String,tab:Int,title:String,grid:Grid,red:Set<Pair<Int,Int>>,
                 links:Map<Pair<Int,Int>,List<String>>,names:Map<Pair<Int,Int>,String>):String =
        PlanParser.digest(buildString {
            fun token(value:String) { append(value.length);append(':');append(value) }
            fun number(value:Int)=token(value.toString())
            fun coords(value:Pair<Int,Int>) { number(value.first);number(value.second) }
            val order=compareBy<Pair<Int,Int>> { it.first }.thenBy { it.second }
            fun pairs(values:Set<Pair<Int,Int>>) { number(values.size);values.sortedWith(order).forEach { coords(it) } }
            fun ints(values:Set<Int>) { number(values.size);values.sorted().forEach { number(it) } }
            token(sheet);number(tab);token(title);number(grid.rows.size)
            for(row in grid.rows) {
                val n=row.indexOfLast { it.isNotEmpty() }+1
                number(n);for(i in 0 until n) token(row[i])
            }
            ints(grid.hiddenRows);ints(grid.hiddenColumns)
            number(grid.merges.size)
            for(m in grid.merges) { number(m.firstRow);number(m.lastRow);number(m.firstColumn);number(m.lastColumn) }
            pairs(grid.dateCells);pairs(grid.confirmedNonDateCells);pairs(grid.literalRpeTextCells);pairs(red)
            number(links.size)
            for(k in links.keys.sortedWith(order)) {
                coords(k);val values=links.getValue(k);number(values.size);values.forEach { token(it) }
            }
            number(names.size)
            for(k in names.keys.sortedWith(order)) { coords(k);token(names.getValue(k)) }
        })

    const val MAX_BYTES=32*1024*1024
    private const val MAX_ITEMS=100_000
    private const val MAX_STRING=1_048_576
    fun encode(value:CachedProjection):ByteArray {
        val out=ByteArrayOutputStream()
        DataOutputStream(out).use { stream->
            Writer(stream).apply {
                int(SCHEMA)
                discovery(value.discovery)
                list(value.days) { int(it.first);plannedDay(it.second) }
                list(value.review) { importFinding(it) }
                optional(value.blockDate) { statsBlockDate(it) }
                optional(value.statistics) { dataset(it) }
            }
        }
        return out.toByteArray().also { require(it.size<=MAX_BYTES) }
    }
    fun decode(bytes:ByteArray):CachedProjection {
        require(bytes.size in 1..MAX_BYTES)
        return DataInputStream(ByteArrayInputStream(bytes)).use { stream->
            Reader(stream).run {
                require(int()==SCHEMA)
                val result=CachedProjection(discovery(),list { int() to plannedDay() },
                    list { importFinding() },optional { statsBlockDate() },optional { dataset() })
                require(stream.read()==-1)
                result
            }
        }
    }
    private class Writer(val out:DataOutputStream) {
        fun int(v:Int)=out.writeInt(v)
        fun bool(v:Boolean)=out.writeBoolean(v)
        fun double(v:Double)=out.writeDouble(v)
        fun str(v:String) { val b=v.toByteArray(Charsets.UTF_8);require(b.size<=MAX_STRING);int(b.size);out.write(b) }
        fun decimal(v:BigDecimal)=str(v.toString())
        fun date(v:LocalDate)=out.writeLong(v.toEpochDay())
        fun <T> optional(v:T?,write:(T)->Unit) { bool(v!=null);if(v!=null) write(v) }
        fun <T> list(v:Collection<T>,write:(T)->Unit) { require(v.size<=MAX_ITEMS);int(v.size);v.forEach(write) }
        fun numericInterval(v:NumericInterval) {
            decimal(v.first)
            decimal(v.last)
        }
        fun actual(v:Actual) {
            int(v.reps)
            decimal(v.kg)
            optional(v.rpe) { decimal(it) }
            bool(v.half)
            bool(v.rough)
        }
        fun importedMeasurement(v:ImportedMeasurement) {
            str(v.raw)
            str(v.repsText)
            str(v.weightText)
            str(v.rpeText)
            optional(v.reps) { decimal(it) }
            optional(v.kg) { decimal(it) }
            optional(v.rpe) { decimal(it) }
            optional(v.rpeRange) { numericInterval(it) }
            str(v.annotation)
            bool(v.repsFromPrescription)
            bool(v.repsDate)
            bool(v.weightDate)
            bool(v.rpeDate)
            bool(v.durationLoad)
            optional(v.rpeSides) { numericInterval(it) }
        }
        fun planSet(v:PlanSet) {
            int(v.index)
            int(v.row)
            str(v.reps)
            str(v.kg)
            str(v.rpe)
            str(v.rawActual)
            optional(v.actual) { actual(it) }
            bool(v.film)
            str(v.notes)
            bool(v.ambiguousReps)
            str(v.importDetail)
            bool(v.ambiguousKg)
            bool(v.ambiguousRpe)
            bool(v.identityAmbiguousReps)
            optional(v.measurement) { importedMeasurement(it) }
            str(v.coachWeight)
            int(v.resultOffset)
        }
        fun planExercise(v:PlanExercise) {
            str(v.name)
            int(v.row)
            int(v.count)
            str(v.layout.name)
            list(v.sets) { planSet(it) }
            str(v.raw)
            bool(v.countMismatch)
            str(v.notes)
            bool(v.warmup)
            str(v.prescriptionText)
            str(v.techniqueSuffix)
        }
        fun weekPreview(v:WeekPreview) {
            str(v.label)
            int(v.number)
            int(v.startColumn)
            int(v.headerRow)
            str(v.publication.name)
            list(v.visibleExerciseRows) { int(it) }
            optional(v.sessionRpeLabelColumn) { int(it) }
            bool(v.legacy)
            str(v.sessionRpeText)
        }
        fun dayPreview(v:DayPreview) {
            str(v.title)
            int(v.headerRow)
            list(v.weeks) { weekPreview(it) }
        }
        fun discovery(v:Discovery) {
            list(v.days) { dayPreview(it) }
            list(v.warnings) { str(it) }
        }
        fun plannedDay(v:PlannedDay) {
            dayPreview(v.day)
            weekPreview(v.week)
            list(v.exercises) { planExercise(it) }
            list(v.previous) { planExercise(it) }
        }
        fun importFinding(v:ImportFinding) {
            str(v.kind.name)
            str(v.week)
            str(v.day)
            optional(v.row) { int(it) }
            optional(v.column) { int(it) }
            str(v.exercise)
            str(v.detail)
            optional(v.set) { int(it) }
            str(v.raw)
            bool(v.legacy)
            bool(v.grouped)
            bool(v.timed)
            optional(v.expectedCount) { int(it) }
            optional(v.actualCount) { int(it) }
            optional(v.cellValue) { str(it) }
            bool(v.prescriptionIssue)
        }
        fun statsBlockDate(v:StatsBlockDate) {
            optional(v.start) { date(it) }
            optional(v.weeks) { int(it) }
        }
        fun statsMoment(v:StatsMoment) {
            str(v.id)
            str(v.block)
            str(v.week)
            str(v.day)
            optional(v.weekNumber) { int(it) }
            optional(v.dayNumber) { int(it) }
            optional(v.weekColumn) { int(it) }
            optional(v.date) { date(it) }
            bool(v.estimatedDate)
        }
        fun statsSet(v:StatsSet) {
            str(v.id)
            str(v.name)
            statsMoment(v.moment)
            optional(v.reps) { double(it) }
            optional(v.kg) { double(it) }
            optional(v.rpe) { double(it) }
            bool(v.clean)
            bool(v.timed)
            bool(v.comparable)
        }
        fun statsSession(v:StatsSession) {
            statsMoment(v.moment)
            double(v.rpe)
        }
        fun dataset(v:StatsDataset) {
            list(v.sets) { statsSet(it) }
            list(v.sessions) { statsSession(it) }
            list(v.blocks) { str(it) }
            int(v.excluded)
            list(v.blockDates.entries) { str(it.key);statsBlockDate(it.value) }
        }
    }
    private class Reader(val input:DataInputStream) {
        fun int()=input.readInt()
        fun bool()=input.readBoolean()
        fun double()=input.readDouble()
        fun str():String {
            val n=int();require(n in 0..MAX_STRING && n<=input.available())
            return ByteArray(n).also { input.readFully(it) }.toString(Charsets.UTF_8)
        }
        fun decimal()=str().toBigDecimal()
        fun date()=LocalDate.ofEpochDay(input.readLong())
        fun <T> optional(read:()->T):T?=if(bool()) read() else null
        fun <T> list(read:()->T):List<T> { val n=int();require(n in 0..MAX_ITEMS && n<=input.available());return List(n) { read() } }
        fun numericInterval():NumericInterval = NumericInterval(
            first=decimal(),
            last=decimal()
        )
        fun actual():Actual = Actual(
            reps=int(),
            kg=decimal(),
            rpe=optional { decimal() },
            half=bool(),
            rough=bool()
        )
        fun importedMeasurement():ImportedMeasurement = ImportedMeasurement(
            raw=str(),
            repsText=str(),
            weightText=str(),
            rpeText=str(),
            reps=optional { decimal() },
            kg=optional { decimal() },
            rpe=optional { decimal() },
            rpeRange=optional { numericInterval() },
            annotation=str(),
            repsFromPrescription=bool(),
            repsDate=bool(),
            weightDate=bool(),
            rpeDate=bool(),
            durationLoad=bool(),
            rpeSides=optional { numericInterval() }
        )
        fun planSet():PlanSet = PlanSet(
            index=int(),
            row=int(),
            reps=str(),
            kg=str(),
            rpe=str(),
            rawActual=str(),
            actual=optional { actual() },
            film=bool(),
            notes=str(),
            ambiguousReps=bool(),
            importDetail=str(),
            ambiguousKg=bool(),
            ambiguousRpe=bool(),
            identityAmbiguousReps=bool(),
            measurement=optional { importedMeasurement() },
            coachWeight=str(),
            resultOffset=int()
        )
        fun planExercise():PlanExercise = PlanExercise(
            name=str(),
            row=int(),
            count=int(),
            layout=Layout.valueOf(str()),
            sets=list { planSet() },
            raw=str(),
            countMismatch=bool(),
            notes=str(),
            warmup=bool(),
            prescriptionText=str(),
            techniqueSuffix=str()
        )
        fun weekPreview():WeekPreview = WeekPreview(
            label=str(),
            number=int(),
            startColumn=int(),
            headerRow=int(),
            publication=Publication.valueOf(str()),
            visibleExerciseRows=list { int() },
            sessionRpeLabelColumn=optional { int() },
            legacy=bool(),
            sessionRpeText=str()
        )
        fun dayPreview():DayPreview = DayPreview(
            title=str(),
            headerRow=int(),
            weeks=list { weekPreview() }
        )
        fun discovery():Discovery = Discovery(
            days=list { dayPreview() },
            warnings=list { str() }
        )
        fun plannedDay():PlannedDay = PlannedDay(
            day=dayPreview(),
            week=weekPreview(),
            exercises=list { planExercise() },
            previous=list { planExercise() }
        )
        fun importFinding():ImportFinding = ImportFinding(
            kind=ReviewKind.valueOf(str()),
            week=str(),
            day=str(),
            row=optional { int() },
            column=optional { int() },
            exercise=str(),
            detail=str(),
            set=optional { int() },
            raw=str(),
            legacy=bool(),
            grouped=bool(),
            timed=bool(),
            expectedCount=optional { int() },
            actualCount=optional { int() },
            cellValue=optional { str() },
            prescriptionIssue=bool()
        )
        fun statsBlockDate():StatsBlockDate = StatsBlockDate(
            start=optional { date() },
            weeks=optional { int() }
        )
        fun statsMoment():StatsMoment = StatsMoment(
            id=str(),
            block=str(),
            week=str(),
            day=str(),
            weekNumber=optional { int() },
            dayNumber=optional { int() },
            weekColumn=optional { int() },
            date=optional { date() },
            estimatedDate=bool()
        )
        fun statsSet():StatsSet = StatsSet(
            id=str(),
            name=str(),
            moment=statsMoment(),
            reps=optional { double() },
            kg=optional { double() },
            rpe=optional { double() },
            clean=bool(),
            timed=bool(),
            comparable=bool()
        )
        fun statsSession():StatsSession = StatsSession(
            moment=statsMoment(),
            rpe=double()
        )
        fun dataset()=StatsDataset(list { statsSet() },list { statsSession() },list { str() }.toSet(),
            int(),list { str() to statsBlockDate() }.toMap())
    }
}
