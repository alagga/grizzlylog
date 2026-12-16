package com.grizzlylog.app

import com.grizzlylog.core.*
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class TestWriteRequest(val sheet:String,val tab:SheetTab,val candidate:ActualWriteCandidate,
    val sessionId:String,val actuals:Map<String,Actual>,val day:String,val week:String,val checked:Set<String> = emptySet(),val note:NoteWriteCandidate?=null)
enum class TestWriteResult { VERIFIED, CONFLICT, FAILED, UNCONFIRMED }

/** Explicit user-triggered copy-only test: empty actual cell or verified exercise note cells. No outbox or retries. */
class SheetWriteTest(private val token:String,private val timing:(String,Int)->Unit={_,_->}) {
    companion object { private val mutationLock=Any() }
    var verifiedGrid:ImportedGrid?=null
        private set
    private fun request(url:String,body:JSONObject?=null):JSONObject {
        val started=android.os.SystemClock.elapsedRealtime()
        val conn=URL(url).openConnection() as HttpURLConnection
        conn.requestMethod=if(body==null) "GET" else "POST"
        conn.instanceFollowRedirects=false
        conn.connectTimeout=15000
        conn.readTimeout=30000
        conn.setRequestProperty("Authorization","Bearer $token")
        try {
            if(body!=null) {
                conn.doOutput=true
                conn.setRequestProperty("Content-Type","application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status=conn.responseCode
            if(status !in 200..299) throw SheetsFailure(status)
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
        } finally {
            conn.disconnect()
            timing(if(body==null) "write_snapshot_ms" else "write_batch_ms",(android.os.SystemClock.elapsedRealtime()-started).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        }
    }
    private fun base(req:TestWriteRequest)="https://sheets.googleapis.com/v4/spreadsheets/"+req.sheet
    private data class Observed(val snapshot:CellSnapshot,val formatted:String,val dateFormatted:Boolean,val fixedWeightInput:Boolean,val effectiveNumber:String?)
    private data class Block(val window:GridReadWindow,val json:JSONObject) {
        fun cell(row:Int,col:Int):JSONObject = json.optJSONArray("rowData")?.optJSONObject(row-window.firstRow)
            ?.optJSONArray("values")?.optJSONObject(col-window.firstColumn) ?: JSONObject()
        fun hidden(key:String,index:Int):Boolean {
            val offset=if(key=="rowMetadata") window.firstRow else window.firstColumn
            return json.optJSONArray(key)?.optJSONObject(index-offset)?.let {
                it.optBoolean("hiddenByUser") || it.optBoolean("hiddenByFilter")
            }==true
        }
    }

    /** All guards and all raw target snapshots come from a single GET per preflight.
     * Returned GridData must match every requested range, never infer missing ranges. */
    private fun read(req:TestWriteRequest,windows:List<GridReadWindow>,targets:List<SyncCell>,cached:Grid?):List<Observed>? {
        val fields="sheets(properties(sheetId,title,sheetType,hidden,gridProperties(rowCount,columnCount)),protectedRanges(range,namedRangeId),merges(startRowIndex,endRowIndex,startColumnIndex,endColumnIndex),data(startRow,startColumn,rowData(values(userEnteredValue,effectiveValue,formattedValue,textFormatRuns,hyperlink,dataValidation,pivotTable,dataSourceTable,dataSourceFormula,effectiveFormat(numberFormat(type),textFormat(link)),userEnteredFormat(textFormat(link)))),rowMetadata(hiddenByUser,hiddenByFilter),columnMetadata(hiddenByUser,hiddenByFilter)))"
        val prefix="'"+req.tab.name.replace("'","''")+"'!"
        val started=android.os.SystemClock.elapsedRealtime()
        val response=try {
            timing(if(cached==null) "write_readback_cells" else "write_guard_cells",windows.sumOf { (it.lastRow-it.firstRow)*(it.lastColumn-it.firstColumn) })
            SheetsReader(token,timing).richRanges(req.sheet,windows.map { prefix+it.a1() },fields)
        } finally {
            timing(if(cached==null) "write_readback_ms" else "write_guard_ms",(android.os.SystemClock.elapsedRealtime()-started).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        }
        fun rejected(reason:String):List<Observed>? {
            timing("write_read_"+reason,targets.size)
            return null
        }
        val sheets=response.getJSONArray("sheets")
        if(sheets.length()!=1) return rejected("sheet_count")
        val sheet=sheets.getJSONObject(0)
        val prop=sheet.getJSONObject("properties")
        if(prop.getInt("sheetId")!=req.tab.id || prop.getString("title")!=req.tab.name ||
            prop.getString("sheetType")!="GRID" || prop.optBoolean("hidden")) return rejected("sheet_identity")
        val size=prop.getJSONObject("gridProperties")
        if(windows.any { it.lastRow>size.getInt("rowCount") || it.lastColumn>size.getInt("columnCount") }) return rejected("grid_size")
        val data=sheet.optJSONArray("data") ?: return rejected("missing_data")
        if(data.length()!=windows.size) return rejected("range_count")
        val returned=(0 until data.length()).map { data.getJSONObject(it) }
        val blocks=windows.map { w->
            val d=returned.singleOrNull { it.optInt("startRow")==w.firstRow && it.optInt("startColumn")==w.firstColumn } ?: return rejected("range_mapping")
            Block(w,d)
        }
        val merges=sheet.optJSONArray("merges")
        val regions=(0 until (merges?.length() ?: 0)).map { i->
            val m=merges!!.getJSONObject(i)
            MergeRegion(m.optInt("startRowIndex"),m.getInt("endRowIndex"),m.optInt("startColumnIndex"),m.getInt("endColumnIndex"))
        }
        fun date(cell:JSONObject)=cell.optJSONObject("effectiveFormat")?.optJSONObject("numberFormat")?.optString("type") in setOf("DATE","TIME","DATE_TIME")
        fun confirmed(cell:JSONObject):Boolean {
            val shown=cell.optString("formattedValue")
            val effective=cell.optJSONObject("effectiveValue")
            val displayed=PlanParser.decimal(shown)
            val numeric=effective?.opt("numberValue")?.toString()?.toBigDecimalOrNull()
            return (effective?.has("stringValue")==true && effective.optString("stringValue")==shown) ||
                (displayed!=null && numeric!=null && numeric.compareTo(displayed)==0 && numeric.abs()<=java.math.BigDecimal("10000"))
        }
        if(cached!=null) {
            val rows=MutableList(cached.rows.size) { mutableListOf<String>() }
            val hiddenRows=mutableSetOf<Int>();val hiddenCols=mutableSetOf<Int>()
            val dates=mutableSetOf<Pair<Int,Int>>();val nonDates=mutableSetOf<Pair<Int,Int>>();val literalRpe=mutableSetOf<Pair<Int,Int>>()
            for(b in blocks) {
                val w=b.window
                for(r in w.firstRow until w.lastRow) {
                    if(b.hidden("rowMetadata",r)) hiddenRows.add(r)
                    val row=rows[r]
                    while(row.size<w.lastColumn) row.add("")
                    for(c in w.firstColumn until w.lastColumn) {
                        if(b.hidden("columnMetadata",c)) hiddenCols.add(c)
                        val cell=b.cell(r,c)
                        row[c]=cell.optString("formattedValue")
                        val literal=cell.optJSONObject("userEnteredValue")?.optString("stringValue","").orEmpty()
                        if(literal==row[c] && ImportMeasurements.rpeScalar(literal)!=null) literalRpe.add(r to c)
                        if(date(cell)) {
                            dates.add(r to c)
                            if(confirmed(cell)) nonDates.add(r to c)
                        }
                    }
                }
            }
            val mismatch=WriteGuard.mismatchReason(cached,Grid(rows,hiddenRows,hiddenCols,regions,dates,nonDates,literalRpe),windows)
            if(mismatch!=null) return rejected("guard_"+mismatch)
        }
        return targets.map { t->
            val n=t.cell
            val b=blocks.singleOrNull { WriteGuard.contains(listOf(it.window),n.row,n.column) } ?: return rejected("target_mapping")
            val cell=b.cell(n.row,n.column)
            val rowEnd=n.merge?.lastRow ?: n.row+1
            fun intersects(r:JSONObject):Boolean {
                if(r.has("sheetId") && r.getInt("sheetId")!=req.tab.id) return false
                return n.row<r.optInt("endRowIndex",Int.MAX_VALUE) && rowEnd>r.optInt("startRowIndex",0) &&
                    n.column>=r.optInt("startColumnIndex",0) && n.column<r.optInt("endColumnIndex",Int.MAX_VALUE)
            }
            val protections=sheet.optJSONArray("protectedRanges")
            val protectedCell=(0 until (protections?.length() ?: 0)).any { i->
                val bounds=protections!!.getJSONObject(i).optJSONObject("range")
                bounds==null || intersects(bounds)
            }
            val overlapping=regions.filter { it.firstRow<rowEnd && it.lastRow>n.row && n.column in it.firstColumn until it.lastColumn }
            val mergeSafe=if(n.merge==null) overlapping.isEmpty() else overlapping==listOf(n.merge)
            // Covered rows are never write destinations; all physical rows must be visible.
            val hidden=(n.row until rowEnd).any { r->
                val block=blocks.singleOrNull { WriteGuard.contains(listOf(it.window),r,n.column) }
                block==null || block.hidden("rowMetadata",r) || block.hidden("columnMetadata",n.column)
            }
            val raw=cell.optJSONObject("userEnteredValue")
            val type=when {
                raw==null || raw.length()==0 -> "blank"
                raw.has("formulaValue")->"formula"
                raw.has("stringValue")->"string"
                raw.has("numberValue")->"number"
                raw.has("boolValue")->"bool"
                else->"unknown"
            }
            val value=when(type) {
                "string"->raw!!.getString("stringValue")
                "number"->raw!!.get("numberValue").toString()
                "bool"->raw!!.get("boolValue").toString()
                "formula"->raw!!.getString("formulaValue")
                else->null
            }
            val formatted=cell.optString("formattedValue")
            val derived=type=="blank" && (cell.optJSONObject("effectiveValue")?.length() ?: 0)>0
            val effective=cell.optJSONObject("effectiveValue")
            val dateFormatted=date(cell)
            val dateUnsafe=dateFormatted
            val fixedWeightInput=FixedWeightActualWrite.matchesRaw(t.cell.before,type,value,formatted,
                effective?.takeIf { it.has("stringValue") }?.getString("stringValue"),
                effective?.takeIf { it.has("numberValue") }?.get("numberValue")?.toString())
            val special=cell.has("dataValidation") || cell.has("pivotTable") || cell.has("dataSourceTable") || cell.has("dataSourceFormula") || dateUnsafe
            val rich=(cell.optJSONArray("textFormatRuns")?.length() ?: 0)>0 || cell.optString("hyperlink").isNotBlank() ||
                listOf("effectiveFormat","userEnteredFormat").any { cell.optJSONObject(it)?.optJSONObject("textFormat")?.optJSONObject("link")!=null }
            Observed(CellSnapshot(CellIdentity(req.sheet,req.tab.id,n.row,n.column,req.candidate.fingerprint),value,type,t.field,
                hidden,type=="formula" || derived,protectedCell,rich,mergeSafe && !special && !(type=="blank" && formatted.isNotBlank())),formatted,dateFormatted,fixedWeightInput,effective?.takeIf { it.has("numberValue") }?.get("numberValue")?.toString())
        }
    }

    fun execute(req:TestWriteRequest,cached:ImportedGrid):TestWriteResult {
        verifiedGrid=null
        return try {
            val c=req.candidate
            val day=GridDiscovery.discover(cached.grid).days.singleOrNull { it.headerRow==c.dayRow } ?: return TestWriteResult.CONFLICT
            val week=day.weeks.singleOrNull { it.startColumn==c.weekColumn } ?: return TestWriteResult.CONFLICT
            val plan=PlanParser.day(cached.grid,day,week,cached.redCells)
            val matches=plan.fingerprint==c.fingerprint && if(req.note!=null)
                NoteWritePreview.candidate(plan,req.note.key,req.note.text,req.note.baseline,cached.grid)==req.note
                else SheetWritePreview.candidates(plan,req.actuals,cached.grid,req.checked).count { it==c }==1
            if(!matches) return TestWriteResult.CONFLICT
            val targets=if(req.note!=null) req.note.baseline.cells.mapIndexed { i,n->SyncCell(n,req.note.values[i],AthleteField.NOTES) }
                else listOf(SyncCell(NoteCell(c.row,c.column,""),c.value,AthleteField.ACTUAL))
            return synchronized(mutationLock) { executeTargets(req,cached,plan,targets) {} }
        } catch(_:Exception) { TestWriteResult.FAILED }
    }

    /** Same guarded transport, but several verified destinations of one day/week in one batch. */
    internal fun executeAutomatic(req:TestWriteRequest,cached:ImportedGrid,plan:PlannedDay,targets:List<SyncCell>,
                                  beforeSend:()->Unit):TestWriteResult =
        synchronized(mutationLock) { executeTargets(req,cached,plan,targets,beforeSend) }

    private fun executeTargets(req:TestWriteRequest,cached:ImportedGrid,plan:PlannedDay,targets:List<SyncCell>,
                               beforeSend:()->Unit):TestWriteResult {
        var sent=false
        var stage="setup"
        verifiedGrid=null
        fun conflict(reason:String,count:Int=targets.size):TestWriteResult {
            timing("write_reject_"+reason,count)
            return TestWriteResult.CONFLICT
        }
        fun unconfirmed(reason:String,count:Int=targets.size):TestWriteResult {
            timing("write_unconfirmed_"+reason,count)
            return TestWriteResult.UNCONFIRMED
        }
        fun logSnapshots(snapshots:List<CellSnapshot>) {
            snapshots.flatMap(WriteDiagnostics::snapshotReasons).groupingBy { it }.eachCount().forEach { (reason,count)->
                timing("write_target_"+reason,count)
            }
        }
        return try {
            val c=req.candidate
            fun resultTarget(t:SyncCell):Boolean {
                val n=t.cell
                val offset=when(t.field) {
                    AthleteField.ACTUAL -> 2
                    AthleteField.VARIABLE_REPS -> 1
                    AthleteField.SET_RPE -> return false // reserved for coach prescriptions
                    AthleteField.FIXED_WEIGHT_ACTUAL, AthleteField.PRESERVE_TARGET_WEIGHT -> return true // validated together below
                    AthleteField.NOTES -> return n.column==plan.week.startColumn+5
                    AthleteField.SESSION_RPE -> return SessionRpeWrite.destination(plan,cached.grid)==n &&
                        SessionRpeWrite.score(t.after)?.let { SessionRpeWrite.format(n.before,it)==t.after }==true
                }
                return n.column==plan.week.startColumn+offset && n.merge==null &&
                    plan.exercises.any { e->
                        if(e.warmup) offset==2 && n.row==e.row
                        else !e.countMismatch && e.sets.any { s->s.row==n.row && s.resultOffset==offset &&
                            (if(offset==2) s.coachWeight.isBlank() else s.coachWeight.isNotBlank()) }
                    }
            }
            if(plan.fingerprint!=c.fingerprint || plan.day.headerRow!=c.dayRow || plan.week.startColumn!=c.weekColumn ||
                plan.week.legacy || targets.isEmpty() || targets.map { it.cell.row to it.cell.column }.distinct().size!=targets.size ||
                targets.any { !resultTarget(it) } || !FixedWeightActualWrite.validPairs(plan,targets)) return conflict("target_layout")
            val windows=WriteGuard.windows(cached.grid,plan) ?: return conflict("guard_windows")
            if(targets.any { !WriteGuard.contains(windows,it.cell.row,it.cell.column) }) return conflict("outside_guard")
            val readback=WriteGuard.readbackWindows(targets.map { it.cell }) ?: return conflict("readback_windows")
            fun before(t:SyncCell,o:Observed):Boolean {
                val s=o.snapshot
                return if(t.field==AthleteField.FIXED_WEIGHT_ACTUAL) s.field==t.field && o.fixedWeightInput && preflight(s,s)==WriteDecision.ALLOW
                else if(t.field==AthleteField.NOTES) NoteWritePreview.matchesExpected(s,t.cell.before)
                else if(t.cell.before.isEmpty()) s.field==t.field && s.rawType=="blank" && s.rawValue==null && preflight(s,s)==WriteDecision.ALLOW
                else s.field==t.field && s.rawType=="string" && s.rawValue==t.cell.before && preflight(s,s)==WriteDecision.ALLOW
            }
            stage="baseline"
            val baseline=read(req,windows,targets,cached.grid) ?: return conflict("baseline_read")
            val badBaseline=targets.indices.filter { !before(targets[it],baseline[it]) }
            if(badBaseline.isNotEmpty()) {
                logSnapshots(badBaseline.map { baseline[it].snapshot })
                timing("write_target_expected_mismatch",badBaseline.size)
                return conflict("baseline_target",badBaseline.size)
            }
            stage="fresh"
            val fresh=read(req,windows,targets,cached.grid) ?: return conflict("fresh_read")
            val badFresh=targets.indices.filter { i->!before(targets[i],fresh[i]) ||
                    preflight(baseline[i].snapshot,fresh[i].snapshot)!=WriteDecision.ALLOW }
            if(badFresh.isNotEmpty()) {
                logSnapshots(badFresh.map { fresh[it].snapshot })
                badFresh.flatMap { WriteDiagnostics.changedReasons(baseline[it].snapshot,fresh[it].snapshot) }
                    .groupingBy { it }.eachCount().forEach { (reason,count)->timing("write_target_"+reason,count) }
                return conflict("fresh_target",badFresh.size)
            }
            val changes=targets.filter { it.after!=it.cell.before }
            if(changes.isEmpty()) return conflict("no_changes")
            // Preserve a numeric source as a native numeric cell, not a string.
            // The paired source has already passed both exact raw/effective guards.
            val nativeTargets=targets.filter { it.field==AthleteField.PRESERVE_TARGET_WEIGHT }.mapNotNull { t->
                val index=targets.indexOfFirst { it.field==AthleteField.FIXED_WEIGHT_ACTUAL && it.cell.row==t.cell.row }
                val source=fresh[index].snapshot
                if(source.rawType=="number") t to requireNotNull(source.rawValue).toBigDecimal() else null
            }.toMap()
            val requests=JSONArray()
            for(t in changes) {
                val n=t.cell
                val range=JSONObject().put("sheetId",req.tab.id).put("rowIndex",n.row).put("columnIndex",n.column)
                val value=JSONObject()
                if(t.after.isNotEmpty()) {
                    val number=nativeTargets[t]
                    value.put("userEnteredValue",if(number==null) JSONObject().put("stringValue",t.after)
                        else JSONObject().put("numberValue",number))
                }
                val update=JSONObject().put("start",range).put("rows",JSONArray().put(JSONObject().put("values",JSONArray().put(value))))
                    .put("fields","userEnteredValue")
                requests.put(JSONObject().put("updateCells",update))
            }
            stage="journal"
            beforeSend()
            stage="send"
            sent=true
            request(base(req)+":batchUpdate",JSONObject().put("requests",requests))
            // One GET of disjoint affected destination ranges only, never a full-sheet reimport.
            stage="readback"
            val after=read(req,readback,targets,null) ?: return unconfirmed("readback_missing")
            val badReadback=targets.indices.filter { i->
                val t=targets[i];val s=after[i].snapshot
                !(if(t.field==AthleteField.NOTES) NoteWritePreview.matchesExpected(s,t.after)
                else if(t in nativeTargets) {
                    val number=nativeTargets.getValue(t)
                    s.rawType=="number" && s.rawValue?.toBigDecimalOrNull()?.compareTo(number)==0 &&
                        after[i].effectiveNumber?.toBigDecimalOrNull()?.compareTo(number)==0 &&
                        PlanParser.decimal(after[i].formatted)?.compareTo(number)==0 && preflight(s,s)==WriteDecision.ALLOW
                } else s.rawType=="string" && s.rawValue==t.after && preflight(s,s)==WriteDecision.ALLOW)
            }
            if(badReadback.isNotEmpty()) {
                logSnapshots(badReadback.map { after[it].snapshot })
                return unconfirmed("readback_mismatch",badReadback.size)
            }
            stage="patch"
            if(targets.indices.all { i->(after[i].formatted==targets[i].after || targets[i] in nativeTargets) &&
                    after[i].dateFormatted==((targets[i].cell.row to targets[i].cell.column) in cached.grid.dateCells) }) {
                verifiedGrid=VerifiedWritePatch.apply(cached.grid,changes.map { t->VerifiedCellChange(t.cell.row,t.cell.column,t.cell.before,after[targets.indexOf(t)].formatted,t.field) })
                    ?.let { cached.copy(grid=it.copy(literalRpeTextCells=it.literalRpeTextCells-nativeTargets.keys.map { t->t.cell.row to t.cell.column }.toSet())) }
            }
            if(verifiedGrid==null) timing("write_patch_unavailable",changes.size)
            TestWriteResult.VERIFIED
        } catch(e:Exception) {
            val kind=when(e) {
                is SheetsFailure -> "http"
                is java.net.SocketTimeoutException -> "timeout"
                is java.io.IOException -> "io"
                is org.json.JSONException -> "json"
                is SecurityException -> "security"
                is IllegalStateException -> "state"
                is IllegalArgumentException -> "argument"
                else -> "other"
            }
            timing("write_failure_"+stage+"_"+kind,if(e is SheetsFailure) e.status else targets.size)
            if(sent) TestWriteResult.UNCONFIRMED else TestWriteResult.FAILED
        }
    }
}
