package com.grizzlylog.app

import com.grizzlylog.core.Grid
import com.grizzlylog.core.GridDiscovery
import com.grizzlylog.core.MergeRegion
import com.grizzlylog.core.ExerciseLinks
import com.grizzlylog.core.PlanParser
import com.grizzlylog.core.ImportMeasurements
import com.grizzlylog.core.GridReadWindow
import com.grizzlylog.core.ReadQuotaGate
import android.os.SystemClock
import java.io.IOException
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SheetTab(val id: Int,val name: String)
data class ImportedGrid(val grid: Grid, val redCells: Set<Pair<Int,Int>>, val links: Map<Pair<Int,Int>,List<String>> = emptyMap())
class SheetsFailure(val status: Int,val retryAfterSeconds:Long?=null): Exception("Sheets HTTP $status")

/** Cache only identities, never values. Manual refresh always rechecks the layout. */
class BlockStructureCache {
    private data class Snapshot(val id:String,val tabs:List<SheetTab>,val blocks:List<SheetTab>,val time:Long)
    @Volatile private var last:Snapshot?=null
    fun lookup(id:String,tabs:List<SheetTab>)=last?.takeIf {
        it.id==id && it.tabs==tabs && SystemClock.elapsedRealtime()-it.time<300_000L
    }?.blocks
    fun remember(id:String,tabs:List<SheetTab>,blocks:List<SheetTab>) {
        last=Snapshot(id,tabs,blocks,SystemClock.elapsedRealtime())
    }
    fun clear() { last=null }
}

/** Network-only read adapter. No mutation endpoints. Token never logged or persisted. */
class SheetsReader(private val token: String,private val timing:(String,Int)->Unit={_,_->}) {
    companion object {
        // Shared by active-plan, archive and write-preflight read adapters.
        private val quota=ReadQuotaGate()
    }
    private fun get(id:String,params:Map<String,String>,suffix:String="",ranges:List<String> = emptyList()):JSONObject {
        for(attempt in 0..3) {
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            try {
                val waitStart=SystemClock.elapsedRealtime()
                quota.acquire(SystemClock::elapsedRealtime,Thread::sleep)
                timing("sheets_quota_wait_ms",(SystemClock.elapsedRealtime()-waitStart).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                val readStart=SystemClock.elapsedRealtime()
                try { return getOnce(id,params,suffix,ranges) }
                finally { timing("sheets_read_ms",(SystemClock.elapsedRealtime()-readStart).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) }
            }
            catch(e:Exception) {
                val status=(e as? SheetsFailure)?.status
                val retry=status==429 || (status!=null && status in 500..599) || e is IOException
                timing("sheets_read_retry",attempt+1)
                if(status==429) quota.penalize(SystemClock.elapsedRealtime(),(e as? SheetsFailure)?.retryAfterSeconds)
                if(!retry || attempt==3 || Thread.currentThread().isInterrupted) throw e
                if(status!=429) {
                    val delay=(e as? SheetsFailure)?.retryAfterSeconds?.coerceIn(1,60)?.times(1000)
                        ?: (2000L shl attempt)
                    Thread.sleep(delay)
                }
            }
        }
        error("Unreachable")
    }
    private fun getOnce(id:String,params:Map<String,String>,suffix:String,ranges:List<String>):JSONObject {
        val query=(params.toList()+ranges.map { "ranges" to it }).joinToString("&") { (k,v) -> k+"="+URLEncoder.encode(v,"UTF-8") }
        val url=URL("https://sheets.googleapis.com/v4/spreadsheets/$id$suffix?$query")
        val conn=url.openConnection() as HttpURLConnection
        conn.requestMethod="GET"
        conn.instanceFollowRedirects=false
        conn.connectTimeout=15000
        conn.readTimeout=30000
        conn.setRequestProperty("Authorization","Bearer $token")
        try {
            val status=conn.responseCode
            if(status !in 200..299) throw SheetsFailure(status,conn.getHeaderField("Retry-After")?.toLongOrNull())
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
        } finally { conn.disconnect() }
    }
    /** Read disjoint rich ranges in one quota-governed request. No mutation. */
    internal fun richRanges(id:String,ranges:List<String>,fields:String):JSONObject =
        get(id,mapOf("fields" to fields),ranges=ranges)

    var workbookTitle:String?=null
        private set
    fun tabs(id:String,cache:BlockStructureCache?=null,force:Boolean=false):List<SheetTab> {
        val result=get(id,mapOf("fields" to "properties(title),sheets(properties(sheetId,title,sheetType,hidden,gridProperties(rowCount,columnCount)))"))
        workbookTitle=result.optJSONObject("properties")?.optString("title")?.takeIf { it.isNotBlank() }?.take(200)
        val sheets=result.getJSONArray("sheets")
        val windows=mutableMapOf<Int,GridReadWindow>()
        val candidates=(0 until sheets.length()).mapNotNull { i ->
            val p=sheets.getJSONObject(i).getJSONObject("properties")
            if (p.optBoolean("hidden") || p.optString("sheetType")!="GRID") null
            else SheetTab(p.getInt("sheetId"),p.getString("title")).also { tab->
                val grid=p.getJSONObject("gridProperties")
                val rows=grid.getInt("rowCount")
                val cols=grid.getInt("columnCount")
                if(rows>48 || cols>24) windows[tab.id]=GridReadWindow(0,minOf(48,rows),0,minOf(24,cols))
            }
        }
        if(!force) cache?.lookup(id,candidates)?.let { return it }
        val accepted=mutableSetOf<Int>()
        fun inspect(batch:List<SheetTab>,preview:Boolean) {
            val ranges=batch.map { tab->
                val title="'"+tab.name.replace("'","''")+"'"
                title+if(preview) windows[tab.id]?.let { "!"+it.a1() }.orEmpty() else ""
            }
            val resultRows=get(id,mapOf("valueRenderOption" to "FORMATTED_VALUE","majorDimension" to "ROWS"),
                "/values:batchGet",ranges).getJSONArray("valueRanges")
            check(resultRows.length()==batch.size)
            batch.forEachIndexed { index,tab->
                val values=resultRows.getJSONObject(index).optJSONArray("values") ?: return@forEachIndexed
                val rows=List(values.length()) { r->
                    val row=values.getJSONArray(r)
                    List(row.length()) { c->row.optString(c,"") }
                }
                if(GridDiscovery.hasBlockStructure(Grid(rows))) accepted.add(tab.id)
            }
        }
        candidates.chunked(16).forEach { inspect(it,true) }
        // Headers may start below or to the right of the preview. Fetch values only,
        // one unresolved tab at a time, keeping exact titles and workbook order.
        candidates.filter { it.id !in accepted && it.id in windows }.forEach { inspect(listOf(it),false) }
        val blocks=candidates.filter { it.id in accepted }
        if(blocks.isNotEmpty()) cache?.remember(id,candidates,blocks) else cache?.clear()
        return blocks
    }
    private fun red(format: JSONObject?): Boolean {
        val c=format?.optJSONObject("textFormat") ?: return false
        val rgb=c.optJSONObject("foregroundColorStyle")?.optJSONObject("rgbColor") ?: c.optJSONObject("foregroundColor") ?: return false
        return rgb.optDouble("red",0.0)>0.8 && rgb.optDouble("green",0.0)<0.25 && rgb.optDouble("blue",0.0)<0.25
    }
    private fun hidden(meta: JSONArray?, offset: Int): Set<Int> = (0 until (meta?.length() ?: 0)).filter { i ->
        meta?.optJSONObject(i)?.let { it.optBoolean("hiddenByUser") || it.optBoolean("hiddenByFilter") }==true
    }.map { it+offset }.toSet()
    fun grid(id:String,tab:SheetTab,compact:Boolean=false,reviewWindows:List<GridReadWindow>?=null,
             onProgress:(Int,Int)->Unit={_,_->}):ImportedGrid {
        val range="'"+tab.name.replace("'","''")+"'"
        val meta=get(id,mapOf("ranges" to range,"fields" to "sheets(properties(sheetId,title,sheetType,hidden,gridProperties(rowCount,columnCount)),merges(startRowIndex,endRowIndex,startColumnIndex,endColumnIndex))"))
            .getJSONArray("sheets").getJSONObject(0)
        val properties=meta.getJSONObject("properties")
        check(properties.getInt("sheetId")==tab.id && properties.optString("title")==tab.name &&
            properties.optString("sheetType")=="GRID" && !properties.optBoolean("hidden"))
        val size=properties.getJSONObject("gridProperties")
        val rowCount=size.getInt("rowCount")
        val columnCount=size.getInt("columnCount")
        val m=meta.optJSONArray("merges")
        val merges=(0 until (m?.length() ?: 0)).mapNotNull { i -> m?.optJSONObject(i)?.let {
            MergeRegion(it.optInt("startRowIndex"),it.optInt("endRowIndex"),it.optInt("startColumnIndex"),it.optInt("endColumnIndex"))
        } }
        // Values endpoint omits trailing empty rows; only historical archive reads use
        // this extent, with all anchored merges and a second extent check. Selected plan and write preflight also use compact reads.
        fun extent():Int {
            val encoded=URLEncoder.encode(range,"UTF-8").replace("+","%20")
            return get(id,mapOf("valueRenderOption" to "FORMATTED_VALUE","majorDimension" to "ROWS"),"/values/$encoded")
                .optJSONArray("values")?.length() ?: 0
        }
        val used=if(compact && reviewWindows==null) extent() else rowCount
        check(used in 0..rowCount)
        val limit=GridReadWindow.extent(rowCount,used,merges)
        if(reviewWindows==null) timing("sheets_grid_extent",limit)
        val windows=if(reviewWindows==null) GridReadWindow.partition(limit,columnCount) else {
            check(reviewWindows.isNotEmpty() && reviewWindows.all { it.firstRow>=0 && it.lastRow<=rowCount && it.firstColumn>=0 && it.lastColumn<=columnCount && it.lastRow>it.firstRow && it.lastColumn>it.firstColumn })
            check(reviewWindows.sumOf { (it.lastRow-it.firstRow).toLong()*(it.lastColumn-it.firstColumn) }<=GridReadWindow.MAX_CELLS)
            reviewWindows
        }
        val fields="sheets(properties(sheetId),data(startRow,startColumn,rowData(values(formattedValue,userEnteredValue(stringValue),effectiveValue(numberValue,stringValue),hyperlink,textFormatRuns(format(link)),effectiveFormat(numberFormat(type),textFormat(foregroundColor,foregroundColorStyle,link)),userEnteredFormat(textFormat(foregroundColor,foregroundColorStyle,link)))),rowMetadata(hiddenByUser,hiddenByFilter),columnMetadata(hiddenByUser,hiddenByFilter)))"
        val rows=mutableListOf<MutableList<String>>()
        val dates=mutableSetOf<Pair<Int,Int>>()
        val confirmedNonDates=mutableSetOf<Pair<Int,Int>>()
        val literalRpe=mutableSetOf<Pair<Int,Int>>()
        val red=mutableSetOf<Pair<Int,Int>>()
        val links=mutableMapOf<Pair<Int,Int>,List<String>>()
        val hiddenRows=mutableSetOf<Int>(); val hiddenCols=mutableSetOf<Int>()
        fun consume(batch:List<GridReadWindow>) {
            val sheet=get(id,mapOf("fields" to fields),ranges=batch.map { range+"!"+it.a1() }).getJSONArray("sheets").getJSONObject(0)
            check(sheet.getJSONObject("properties").getInt("sheetId")==tab.id)
            val data=sheet.optJSONArray("data") ?: throw IOException("Missing grid ranges")
            check(data.length()==batch.size)
            val remaining=batch.associateBy { it.firstRow to it.firstColumn }.toMutableMap()
            for(i in 0 until data.length()) {
                val d=data.getJSONObject(i); val sr=d.optInt("startRow"); val sc=d.optInt("startColumn")
                val window=remaining.remove(sr to sc) ?: throw IOException("Unexpected grid range")
                check((d.optJSONArray("rowMetadata")?.length() ?: 0)<=window.lastRow-sr &&
                    (d.optJSONArray("columnMetadata")?.length() ?: 0)<=window.lastColumn-sc &&
                    (d.optJSONArray("rowData")?.length() ?: 0)<=window.lastRow-sr)
                hiddenRows+=hidden(d.optJSONArray("rowMetadata"),sr); hiddenCols+=hidden(d.optJSONArray("columnMetadata"),sc)
                val rd=d.optJSONArray("rowData") ?: continue
                for (r in 0 until rd.length()) {
                    while(rows.size<=sr+r) rows.add(mutableListOf())
                    val target=rows[sr+r]; val cells=rd.optJSONObject(r)?.optJSONArray("values") ?: continue
                    check(cells.length()<=window.lastColumn-sc)
                    for (col in 0 until cells.length()) {
                        val cell=cells.optJSONObject(col) ?: continue
                        while(target.size<=sc+col) target.add("")
                        target[sc+col]=cell.optString("formattedValue","")
                        val literal=cell.optJSONObject("userEnteredValue")?.optString("stringValue","").orEmpty()
                        if(literal==target[sc+col] && ImportMeasurements.rpeScalar(literal)!=null)
                            literalRpe.add((sr+r) to (sc+col))
                        if(cell.optJSONObject("effectiveFormat")?.optJSONObject("numberFormat")?.optString("type") in setOf("DATE","DATE_TIME","TIME")) {
                            val pos=(sr+r) to (sc+col)
                            dates.add(pos)
                            val shown=target[sc+col]
                            val effective=cell.optJSONObject("effectiveValue")
                            val displayed=PlanParser.decimal(shown)
                            val numeric=effective?.opt("numberValue")?.toString()?.toBigDecimalOrNull()
                            // Verify a literal rendered number, not an actual date serial displayed as a day/month.
                            if((effective?.has("stringValue")==true && effective.optString("stringValue")==shown) ||
                                (displayed!=null && numeric!=null && numeric.compareTo(displayed)==0 &&
                                    numeric.abs()<=java.math.BigDecimal("10000"))) confirmedNonDates.add(pos)
                        }
                        val candidates=mutableListOf(cell.optString("hyperlink"))
                        for (format in listOf("effectiveFormat","userEnteredFormat")) candidates.add(cell.optJSONObject(format)?.optJSONObject("textFormat")?.optJSONObject("link")?.optString("uri").orEmpty())
                        val runs=cell.optJSONArray("textFormatRuns")
                        for (n in 0 until (runs?.length() ?: 0)) candidates.add(runs?.optJSONObject(n)?.optJSONObject("format")?.optJSONObject("link")?.optString("uri").orEmpty())
                        val safe=ExerciseLinks.collect(*candidates.toTypedArray())
                        if(safe.isNotEmpty()) links[(sr+r) to (sc+col)]=safe
                        if (red(cell.optJSONObject("effectiveFormat")) || red(cell.optJSONObject("userEnteredFormat"))) red.add((sr+r) to (sc+col))
                    }
                }
            }
        }
        if(reviewWindows!=null) {
            // All disjoint guards arrive in one rich data request.
            consume(windows);onProgress(1,1)
        } else for((index,window) in windows.withIndex()) {
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            consume(listOf(window))
            onProgress(index+1,windows.size)
        }
        // Detect a growing occupied extent during the compact read; don't publish a
        // partial historical snapshot when new rows appeared beyond the read window.
        if(compact && reviewWindows==null && extent()>limit) throw IOException("Sheet extent changed during read")
        return ImportedGrid(Grid(rows,hiddenRows,hiddenCols,merges,dates,confirmedNonDates,literalRpe),red,links)
    }
}
