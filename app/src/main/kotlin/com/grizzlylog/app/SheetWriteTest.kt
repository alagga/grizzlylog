package com.grizzlylog.app

import com.grizzlylog.core.*
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TestWriteRequest(val sheet:String,val tab:SheetTab,val candidate:ActualWriteCandidate,
    val sessionId:String,val actuals:Map<String,Actual>,val day:String,val week:String,val checked:Set<String> = emptySet())
enum class TestWriteResult { VERIFIED, CONFLICT, FAILED, UNCONFIRMED }

/** Explicit user-triggered, one-cell, empty-only write test. No outbox, retries, or arbitrary write API. */
class SheetWriteTest(private val token:String) {
    private fun request(url:String,body:JSONObject?=null):JSONObject {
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
        } finally { conn.disconnect() }
    }
    private fun base(req:TestWriteRequest)="https://sheets.googleapis.com/v4/spreadsheets/"+req.sheet
    private fun snapshot(req:TestWriteRequest):CellSnapshot {
        val c=req.candidate
        val range="'"+req.tab.name.replace("'","''")+"'!"+SheetWritePreview.a1(c.row,c.column)
        val fields="sheets(properties(sheetId,sheetType,hidden),protectedRanges(range,namedRangeId),merges(startRowIndex,endRowIndex,startColumnIndex,endColumnIndex),data(startRow,startColumn,rowData(values(userEnteredValue,effectiveValue,formattedValue,textFormatRuns,hyperlink,dataValidation,pivotTable,dataSourceTable,dataSourceFormula,effectiveFormat(numberFormat(type)))),rowMetadata(hiddenByUser,hiddenByFilter),columnMetadata(hiddenByUser,hiddenByFilter)))"
        val query=mapOf("ranges" to range,"fields" to fields).entries.joinToString("&") { (k,v)->k+"="+URLEncoder.encode(v,"UTF-8") }
        val sheets=request(base(req)+"?"+query).getJSONArray("sheets")
        require(sheets.length()==1)
        val sheet=sheets.getJSONObject(0)
        val prop=sheet.getJSONObject("properties")
        require(prop.getInt("sheetId")==req.tab.id && prop.getString("sheetType")=="GRID")
        fun intersects(r:JSONObject):Boolean {
            if(r.has("sheetId") && r.getInt("sheetId")!=req.tab.id) return false
            return c.row>=r.optInt("startRowIndex",0) && c.row<r.optInt("endRowIndex",Int.MAX_VALUE) &&
                c.column>=r.optInt("startColumnIndex",0) && c.column<r.optInt("endColumnIndex",Int.MAX_VALUE)
        }
        val protected=sheet.optJSONArray("protectedRanges")
        val protectedCell=(0 until (protected?.length() ?: 0)).any { i->
            val entry=protected!!.getJSONObject(i)
            val bounds=entry.optJSONObject("range")
            bounds==null || intersects(bounds)
        }
        val merges=sheet.optJSONArray("merges")
        val merged=(0 until (merges?.length() ?: 0)).any { intersects(merges!!.getJSONObject(it)) }
        val data=sheet.getJSONArray("data")
        require(data.length()==1)
        val d=data.getJSONObject(0)
        require(d.optInt("startRow")==c.row && d.optInt("startColumn")==c.column)
        val cell=d.optJSONArray("rowData")?.optJSONObject(0)?.optJSONArray("values")?.optJSONObject(0) ?: JSONObject()
        fun hidden(key:String)=d.optJSONArray(key)?.optJSONObject(0)?.let { it.optBoolean("hiddenByUser") || it.optBoolean("hiddenByFilter") }==true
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
        val derived=type=="blank" && (cell.optJSONObject("effectiveValue")?.length() ?: 0)>0
        val special=cell.has("dataValidation") || cell.has("pivotTable") || cell.has("dataSourceTable") || cell.has("dataSourceFormula") ||
            cell.optJSONObject("effectiveFormat")?.optJSONObject("numberFormat")?.optString("type") in setOf("DATE","TIME","DATE_TIME")
        return CellSnapshot(CellIdentity(req.sheet,req.tab.id,c.row,c.column,c.fingerprint),value,type,AthleteField.ACTUAL,
            prop.optBoolean("hidden") || hidden("rowMetadata") || hidden("columnMetadata"),
            type=="formula" || derived,protectedCell,
            (cell.optJSONArray("textFormatRuns")?.length() ?: 0)>0 || cell.optString("hyperlink").isNotBlank(),
            !merged && !special && !(type=="blank" && cell.optString("formattedValue").isNotBlank()))
    }
    private fun structureMatches(req:TestWriteRequest):Boolean {
        val reader=SheetsReader(token)
        val tab=reader.tabs(req.sheet).singleOrNull { it.id==req.tab.id && it.name==req.tab.name } ?: return false
        val data=reader.grid(req.sheet,tab)
        val c=req.candidate
        val day=GridDiscovery.discover(data.grid).days.singleOrNull { it.headerRow==c.dayRow } ?: return false
        val week=day.weeks.singleOrNull { it.startColumn==c.weekColumn } ?: return false
        val plan=PlanParser.day(data.grid,day,week,data.redCells)
        return plan.fingerprint==c.fingerprint && SheetWritePreview.candidates(plan,req.actuals,data.grid,req.checked).count { it==c }==1
    }
    fun execute(req:TestWriteRequest):TestWriteResult {
        var sent=false
        return try {
            // Compare cached mapping to fresh visible layout; read raw cell twice, then write once.
            if(!structureMatches(req)) return TestWriteResult.CONFLICT
            val baseline=snapshot(req)
            if(!SheetWritePreview.canFill(baseline,baseline)) return TestWriteResult.CONFLICT
            if(!structureMatches(req)) return TestWriteResult.CONFLICT
            val fresh=snapshot(req)
            if(!SheetWritePreview.canFill(baseline,fresh)) return TestWriteResult.CONFLICT
            val c=req.candidate
            val range=JSONObject().put("sheetId",req.tab.id).put("rowIndex",c.row).put("columnIndex",c.column)
            val value=JSONObject().put("userEnteredValue",JSONObject().put("stringValue",c.value))
            val update=JSONObject().put("start",range).put("rows",JSONArray().put(JSONObject().put("values",JSONArray().put(value))))
                .put("fields","userEnteredValue")
            val body=JSONObject().put("requests",JSONArray().put(JSONObject().put("updateCells",update)))
            // UpdateCells addresses sheet ID, not a potentially renamed tab. Only userEnteredValue is touched.
            sent=true
            request(base(req)+":batchUpdate",body)
            val after=snapshot(req)
            if(after.rawType=="string" && after.rawValue==c.value) TestWriteResult.VERIFIED else TestWriteResult.UNCONFIRMED
        } catch(_:Exception) { if(sent) TestWriteResult.UNCONFIRMED else TestWriteResult.FAILED }
    }
}
