package com.grizzlylog.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource

data class WorkbookSheet(val id:Int,val name:String,val grid:Grid,val red:Set<Pair<Int,Int>> = emptySet(),
    val links:Map<Pair<Int,Int>,List<String>> = emptyMap(),val hidden:Boolean=false)

/** Bounded, local-only OOXML reader/writer. The original ZIP is never modified.
 * No formula evaluation, external relationship fetching, or ZIP extraction. */
object XlsxWorkbook {
    const val MAX_FILE=16_000_000
    private const val MAX_PART=16_000_000
    private const val MAX_UNPACKED=64_000_000
    private const val MAX_ROWS=20000
    private const val MAX_COLS=1000
    private const val NS="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PKG="http://schemas.openxmlformats.org/package/2006/relationships"
    private data class SheetRef(val id:Int,val name:String,val part:String,val hidden:Boolean)
    private data class Style(val date:Boolean,val red:Boolean,val format:String?=null)
    private val cellCoordinate=Regex("^([A-Za-z]{1,3})([1-9][0-9]{0,6})$")
    private val fullDate=DateTimeFormatter.ofPattern("dd.MM.uuuu",Locale.GERMANY)
    private val dateFormats=mapOf("d-m" to "d-M","dd-mm" to "dd-MM","d/m" to "d/M","dd/mm" to "dd/MM",
        "d.m" to "d.M","dd.mm" to "dd.MM","d m yyyy" to "d M uuuu","dd mm yyyy" to "dd MM uuuu",
        "d-m-yyyy" to "d-M-uuuu","d/m/yyyy" to "d/M/uuuu","d.m.yyyy" to "d.M.uuuu")
        .mapValues { DateTimeFormatter.ofPattern(it.value,Locale.GERMANY) }
    private fun number(raw:String):String {
        val n=raw.toBigDecimalOrNull() ?: return raw
        return if(n.precision()<=100 && n.scale() in -100..100) n.stripTrailingZeros().toPlainString() else raw
    }
    private fun Element.children(name:String)= (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.localName==name || it.nodeName==name }
    private fun Element.child(name:String):Element? {
        var node=firstChild
        while(node!=null) {
            if(node is Element && (node.localName==name || node.nodeName==name)) return node
            node=node.nextSibling
        }
        return null
    }
    private fun Element.attr(name:String)=getAttribute(name)
    private fun Element.flag(name:String)=attr(name) in setOf("1","true")
    private fun parse(bytes:ByteArray):Document {
        require(bytes.size<=MAX_PART)
        val raw=Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        // Reject all DTDs/entities before handing the input to the parser, including
        // encoded/foreign-character-set XML. Resolve no external entities.
        require(!raw.contains("<!DOCTYPE",true) && !raw.contains("<!ENTITY",true) && '\u0000' !in raw)
        val factory=DocumentBuilderFactory.newInstance().apply { isNamespaceAware=true;isExpandEntityReferences=false }
        val builder=factory.newDocumentBuilder()
        builder.setEntityResolver { _,_->throw IllegalArgumentException("External XML entity") }
        return builder.parse(InputSource(StringReader(raw)))
    }
    private fun xml(document:Document):ByteArray {
        val out=ByteArrayOutputStream()
        TransformerFactory.newInstance().newTransformer().apply { setOutputProperty(OutputKeys.ENCODING,"UTF-8") }
            .transform(DOMSource(document),StreamResult(out))
        return out.toByteArray()
    }
    private fun unpack(bytes:ByteArray):LinkedHashMap<String,ByteArray> {
        require(bytes.size in 1..MAX_FILE)
        val parts=linkedMapOf<String,ByteArray>();var total=0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip->
            val buffer=ByteArray(8192)
            var count=0
            while(true) {
                val e=zip.nextEntry ?: break
                require(++count<=1500)
                val path=e.name
                require(path.length in 1..500 && !path.startsWith("/") && '\\' !in path && path.split('/').none { it==".." || it=="." })
                if(!e.isDirectory) {
                    require(path !in parts)
                    val out=ByteArrayOutputStream()
                    while(true) {
                        val n=zip.read(buffer);if(n<0) break
                        total+=n;require(total<=MAX_UNPACKED && out.size()+n<=MAX_PART)
                        out.write(buffer,0,n)
                    }
                    parts[path]=out.toByteArray()
                }
                zip.closeEntry()
            }
        }
        require(parts.containsKey("[Content_Types].xml") && parts.containsKey("xl/workbook.xml"))
        val types=parse(parts.getValue("[Content_Types].xml")).documentElement
        require(types.children("Override").any { it.attr("PartName")=="/xl/workbook.xml" &&
            it.attr("ContentType")=="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml" })
        return parts
    }
    private fun pack(parts:Map<String,ByteArray>):ByteArray {
        val out=ByteArrayOutputStream()
        ZipOutputStream(out).use { zip->for((path,bytes) in parts) {
            zip.putNextEntry(ZipEntry(path).apply { time=0L });zip.write(bytes);zip.closeEntry()
            require(out.size()<=MAX_FILE)
        } }
        return out.toByteArray().also { require(it.size<=MAX_FILE) }
    }
    private fun resolve(base:String,target:String):String {
        require(target.isNotBlank() && '\\' !in target && ':' !in target && '?' !in target && '#' !in target && '%' !in target)
        val result=mutableListOf<String>()
        val path=if(target.startsWith("/")) target.removePrefix("/") else base.substringBeforeLast('/')+"/"+target
        for(segment in path.split('/')) when(segment) {
            "", "."->Unit
            ".."->{require(result.isNotEmpty());result.removeAt(result.lastIndex)}
            else->result.add(segment)
        }
        return result.joinToString("/")
    }
    private fun refs(parts:Map<String,ByteArray>):List<SheetRef> {
        val book=parse(parts.getValue("xl/workbook.xml")).documentElement
        require(book.namespaceURI==NS)
        val relationships=parse(parts.getValue("xl/_rels/workbook.xml.rels")).documentElement.children("Relationship")
            .filter { it.attr("Type").endsWith("/worksheet") && !it.attr("TargetMode").equals("External",true) }
            .associate { it.attr("Id") to resolve("xl/workbook.xml",it.attr("Target")) }
        return requireNotNull(book.child("sheets")).children("sheet").mapNotNull { s->
            val part=relationships[s.getAttributeNS(REL,"id")] ?: return@mapNotNull null
            val id=s.attr("sheetId").toInt()
            val name=s.attr("name")
            require(id>0 && name.length in 1..200 && part in parts)
            SheetRef(id,name,part,s.attr("state") in setOf("hidden","veryHidden"))
        }.also { require(it.isNotEmpty() && it.size<=500 && it.map { s->s.id }.distinct().size==it.size &&
            it.map { s->s.name }.distinct().size==it.size) }
    }
    private fun coord(s:String):Pair<Int,Int> {
        val m=cellCoordinate.matchEntire(s) ?: error("Invalid cell")
        val row=m.groupValues[2].toInt()-1
        val col=m.groupValues[1].uppercase(Locale.ROOT).fold(0) { n,c->n*26+(c-'A')+1 }-1
        require(row in 0 until 1_048_576 && col in 0 until 16384)
        return row to col
    }
    private fun range(s:String):MergeRegion {
        val cells=s.split(':');require(cells.size in 1..2)
        val a=coord(cells.first());val b=coord(cells.last())
        require(a.first<=b.first && a.second<=b.second)
        return MergeRegion(a.first,b.first+1,a.second,b.second+1)
    }
    private fun a1(r:Int,c:Int):String {
        var col=c+1;var letters=""
        while(col>0) { col--;letters=('A'+col%26)+letters;col/=26 }
        return letters+(r+1)
    }
    private fun rich(e:Element?):String=e?.let { it.child("t")?.textContent ?: it.children("r").joinToString("") { r->r.child("t")?.textContent.orEmpty() } }.orEmpty()
    private fun isDate(id:Int,custom:Map<Int,String>):Boolean {
        if(id in 14..22 || id in 27..36 || id in 45..47 || id in 50..58) return true
        val code=custom[id]?.lowercase(Locale.ROOT) ?: return false
        val clean=code.replace(Regex("\"[^\"]*\"|\\\\.|\\[[^]]*]"),"")
        return Regex("[dy]|m{2,}|h{1,2}:|s{2}").containsMatchIn(clean)
    }
    private fun styles(parts:Map<String,ByteArray>):List<Style> {
        val root=parts["xl/styles.xml"]?.let { parse(it).documentElement } ?: return listOf(Style(false,false))
        val formats=root.child("numFmts")?.children("numFmt").orEmpty().associate { it.attr("numFmtId").toInt() to it.attr("formatCode") }
        val fonts=root.child("fonts")?.children("font").orEmpty().map { f->
            val rgb=f.child("color")?.attr("rgb").orEmpty().takeLast(6)
            val color=rgb.toIntOrNull(16)
            color!=null && (color shr 16 and 255)>204 && (color shr 8 and 255)<64 && (color and 255)<64
        }
        return root.child("cellXfs")?.children("xf").orEmpty().map { xf->
            val formatId=xf.attr("numFmtId").toIntOrNull() ?: 0
            Style(isDate(formatId,formats),fonts.getOrNull(xf.attr("fontId").toIntOrNull() ?: 0)==true,formats[formatId])
        }.ifEmpty { listOf(Style(false,false)) }
    }
    private fun readParts(parts:Map<String,ByteArray>,onlySheet:String?=null,onProgress:(Int,Int)->Unit={_,_->}):List<WorkbookSheet> {
        val shared=parts["xl/sharedStrings.xml"]?.let { parse(it).documentElement.children("si").map(::rich) }.orEmpty()
        val styles=styles(parts)
        val date1904=parse(parts.getValue("xl/workbook.xml")).documentElement.child("workbookPr")?.flag("date1904")==true
        val epoch=LocalDate.of(if(date1904) 1904 else 1899,if(date1904) 1 else 12,if(date1904) 1 else 30)
        var gridCells=0L
        val selected=refs(parts).filter { onlySheet==null || it.name==onlySheet }
        require(selected.isNotEmpty())
        onProgress(0,selected.size)
        return selected.mapIndexed { index,ref->
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            val root=parse(parts.getValue(ref.part)).documentElement
            require(root.namespaceURI==NS && root.localName=="worksheet")
            val values=mutableMapOf<Pair<Int,Int>,String>();val red=mutableSetOf<Pair<Int,Int>>();val dates=mutableSetOf<Pair<Int,Int>>()
            val hiddenRows=mutableSetOf<Int>();val hiddenCols=mutableSetOf<Int>()
            for(column in root.child("cols")?.children("col").orEmpty()) if(column.flag("hidden")) {
                val first=column.attr("min").toInt()-1;val last=column.attr("max").toInt()-1
                require(first in 0..last && last<16384)
                for(c in first..minOf(last,MAX_COLS-1)) hiddenCols.add(c)
            }
            for(row in root.child("sheetData")?.children("row").orEmpty()) {
                val ri=row.attr("r").toInt()-1
                require(ri in 0 until 1_048_576)
                if(ri<MAX_ROWS && row.flag("hidden")) hiddenRows.add(ri)
                for(cell in row.children("c")) {
                    val pos=coord(cell.attr("r"));require(pos.first==ri)
                    val style=styles.getOrNull(cell.attr("s").toIntOrNull() ?: 0) ?: Style(false,false)
                    val raw=cell.child("v")?.textContent.orEmpty()
                    val type=cell.attr("t")
                    val value=when(type) {
                        "s"->shared.getOrNull(raw.toIntOrNull() ?: -1) ?: error("Invalid shared string")
                        "inlineStr"->rich(cell.child("is"))
                        "b"->if(raw=="1") "TRUE" else "FALSE"
                        else->if(style.date && type in setOf("","n") && raw.toDoubleOrNull()?.let { it.isFinite() && it in 0.0..200000.0 }==true) {
                            val days=raw.toDouble().toLong()
                            // Excel's fictitious 1900-02-29 cannot be a valid calendar date.
                            if(!date1904 && days==60L) raw else epoch.plusDays(days+if(!date1904 && days<60L) 1 else 0)
                                .format(dateFormats[style.format?.lowercase(Locale.ROOT)] ?: fullDate)
                        } else if(!style.date && type in setOf("","n")) number(raw) else raw
                    }
                    if(value.isNotEmpty()) {
                        require(pos.first<MAX_ROWS && pos.second<MAX_COLS && value.length<=50000)
                        require(values.put(pos,value)==null)
                        if(style.red) red.add(pos)
                        if(style.date || type=="d") dates.add(pos)
                    } else if(pos.first<MAX_ROWS && pos.second<MAX_COLS && style.red) red.add(pos)
                }
            }
            val merges=root.child("mergeCells")?.children("mergeCell").orEmpty().map { range(it.attr("ref")) }
                .filter { it.firstRow<MAX_ROWS && it.firstColumn<MAX_COLS }
            require(merges.size<=100000 && merges.all { it.lastRow<=MAX_ROWS && it.lastColumn<=MAX_COLS })
            val relPath=ref.part.substringBeforeLast('/')+"/_rels/"+ref.part.substringAfterLast('/')+".rels"
            val linkRefs=parts[relPath]?.let { parse(it).documentElement.children("Relationship") }.orEmpty()
                .filter { it.attr("Type").endsWith("/hyperlink") && it.attr("TargetMode").equals("External",true) }
                .mapNotNull { e->ExerciseLinks.safe(e.attr("Target"))?.let { e.attr("Id") to it } }.toMap()
            val links=root.child("hyperlinks")?.children("hyperlink").orEmpty().mapNotNull { e->
                val url=linkRefs[e.getAttributeNS(REL,"id")] ?: return@mapNotNull null
                val at=range(e.attr("ref"));(at.firstRow to at.firstColumn) to listOf(url)
            }.toMap()
            val maxRow=maxOf(values.keys.maxOfOrNull { it.first+1 } ?: 0,merges.maxOfOrNull { it.lastRow } ?: 0)
            val maxCol=maxOf(values.keys.maxOfOrNull { it.second+1 } ?: 0,merges.maxOfOrNull { it.lastColumn } ?: 0)
            val size=maxRow.toLong()*maxCol
            gridCells+=size
            require(size<=3_000_000 && gridCells<=5_000_000)
            val rows=List(maxRow) { r->List(maxCol) { c->values[r to c].orEmpty() }.dropLastWhile { it.isEmpty() } }
            WorkbookSheet(ref.id,ref.name,Grid(rows,hiddenRows,hiddenCols,merges,dates),red,links,ref.hidden)
                .also { onProgress(index+1,selected.size) }
        }
    }
    fun read(bytes:ByteArray,onProgress:(Int,Int)->Unit={_,_->}):List<WorkbookSheet> = readParts(unpack(bytes),onProgress=onProgress)
    fun readSheet(bytes:ByteArray,name:String):WorkbookSheet = readParts(unpack(bytes),onlySheet=name).single()

    /** Edit one existing/blank cell in a separate working package. Never evaluate or
     * replace formulas, merged continuations, hidden/protected cells. Text is
     * always inline (including strings beginning with '='); no formula injection. */
    fun edit(bytes:ByteArray,sheet:String,row:Int,col:Int,expected:String,value:String,expectedDate:Boolean=false):ByteArray {
        require(row in 0 until MAX_ROWS && col in 0 until MAX_COLS && value.length<=32767 &&
            value.all { it=='\n' || it=='\r' || it=='\t' || it>=' ' })
        val parts=unpack(bytes)
        val ref=refs(parts).single { it.name==sheet && !it.hidden }
        val data=readParts(parts,onlySheet=sheet).single()
        require(ArchiveSnapshotPolicy.equivalent(expected,data.grid.cell(row,col),expectedDate && (row to col) in data.grid.dateCells) &&
            row !in data.grid.hiddenRows && col !in data.grid.hiddenColumns)
        require(data.grid.merges.none { it.contains(row,col) && (it.firstRow!=row || it.firstColumn!=col) })
        val doc=parse(parts.getValue(ref.part));val root=doc.documentElement
        require(root.child("sheetProtection")==null)
        val sd=requireNotNull(root.child("sheetData"))
        val rows=sd.children("row")
        val r=rows.singleOrNull { it.attr("r").toInt()==row+1 } ?: doc.createElementNS(NS,"row").apply {
            setAttribute("r",(row+1).toString())
            sd.insertBefore(this,rows.firstOrNull { it.attr("r").toInt()>row+1 })
        }
        val cells=r.children("c")
        val cell=cells.singleOrNull { coord(it.attr("r"))==(row to col) } ?: doc.createElementNS(NS,"c").apply {
            setAttribute("r",a1(row,col))
            r.insertBefore(this,cells.firstOrNull { coord(it.attr("r")).second>col })
        }
        require(cell.child("f")==null)
        // If a date-formatted cell is corrected, keep its existing font, fill
        // and borders, but use Excel's text number format on this cell only.
        if((row to col) in data.grid.dateCells && parts.containsKey("xl/styles.xml")) {
            val stylesDoc=parse(parts.getValue("xl/styles.xml"))
            val xfs=requireNotNull(stylesDoc.documentElement.child("cellXfs"))
            val list=xfs.children("xf")
            val old=list.getOrNull(cell.attr("s").toIntOrNull() ?: 0) ?: error("Invalid cell style")
            val textStyle=old.cloneNode(true) as Element
            textStyle.setAttribute("numFmtId","49");textStyle.setAttribute("applyNumberFormat","1")
            val index=list.indexOfFirst { it.isEqualNode(textStyle) }.takeIf { it>=0 } ?: list.size.also {
                xfs.appendChild(textStyle);xfs.setAttribute("count",(list.size+1).toString())
                parts["xl/styles.xml"]=xml(stylesDoc)
            }
            cell.setAttribute("s",index.toString())
        }
        for(n in listOf("v","is")) cell.children(n).forEach { cell.removeChild(it) }
        cell.setAttribute("t","inlineStr")
        root.child("dimension")?.let { dimension->
            val old=range(dimension.attr("ref"))
            dimension.setAttribute("ref",a1(minOf(old.firstRow,row),minOf(old.firstColumn,col))+":"+a1(maxOf(old.lastRow-1,row),maxOf(old.lastColumn-1,col)))
        }
        val inline=doc.createElementNS(NS,"is")
        val text=doc.createElementNS(NS,"t");text.setAttributeNS("http://www.w3.org/XML/1998/namespace","xml:space","preserve")
        text.textContent=value;inline.appendChild(text);cell.appendChild(inline)
        // Existing cached formulas are not recalculated here. Request normal
        // full recalculation when the exported file is opened in Excel.
        val workbook=parse(parts.getValue("xl/workbook.xml"))
        workbook.documentElement.child("calcPr")?.setAttribute("fullCalcOnLoad","1")
        parts["xl/workbook.xml"]=xml(workbook)
        parts[ref.part]=xml(doc)
        val edited=pack(parts)
        require(readSheet(edited,sheet).grid.cell(row,col)==value.trim())
        return edited
    }

    private fun esc(s:String)=s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;")
    /** Values-only XLSX generated from cached Google training grids, not a
     * full original Drive export. Preserve the parser's relevant formatting. */
    fun generate(sheets:List<WorkbookSheet>):ByteArray {
        require(sheets.isNotEmpty() && sheets.size<=500 && sheets.map { it.name }.distinct().size==sheets.size)
        val parts=linkedMapOf<String,ByteArray>()
        fun put(path:String,xml:String) { parts[path]=xml.toByteArray(Charsets.UTF_8) }
        val override=sheets.indices.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet${it+1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" }
        put("[Content_Types].xml","<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>$override</Types>")
        put("_rels/.rels","<Relationships xmlns=\"$PKG\"><Relationship Id=\"rId1\" Type=\"$REL/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
        put("xl/workbook.xml","<workbook xmlns=\"$NS\" xmlns:r=\"$REL\"><sheets>"+sheets.mapIndexed { i,s->"<sheet name=\"${esc(s.name)}\" sheetId=\"${i+1}\" r:id=\"rId${i+1}\""+(if(s.hidden) " state=\"hidden\"" else "")+"/>" }.joinToString("")+"</sheets><calcPr calcId=\"0\" fullCalcOnLoad=\"1\"/></workbook>")
        put("xl/_rels/workbook.xml.rels","<Relationships xmlns=\"$PKG\">"+sheets.indices.joinToString("") { "<Relationship Id=\"rId${it+1}\" Type=\"$REL/worksheet\" Target=\"worksheets/sheet${it+1}.xml\"/>" }+"<Relationship Id=\"styles\" Type=\"$REL/styles\" Target=\"styles.xml\"/></Relationships>")
        put("xl/styles.xml","<styleSheet xmlns=\"$NS\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><sz val=\"11\"/><color rgb=\"FFFF0000\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"4\">"+(0..3).joinToString("") { "<xf numFmtId=\"${if(it>=2)14 else 0}\" fontId=\"${it%2}\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyNumberFormat=\"1\"/>" }+"</cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>")
        for((i,s) in sheets.withIndex()) {
            require(s.name.length in 1..31 && s.name.none { it in "[]:*?/\\" })
            val g=s.grid;require(g.rows.size<=MAX_ROWS && g.width<=MAX_COLS)
            val links=s.links.mapNotNull { (pos,urls)->urls.firstNotNullOfOrNull(ExerciseLinks::safe)?.let { pos to it } }
            val worksheet=buildString {
                append("<worksheet xmlns=\"$NS\" xmlns:r=\"$REL\">")
                if(g.hiddenColumns.isNotEmpty()) append("<cols>"+g.hiddenColumns.sorted().filter { it in 0 until MAX_COLS }.joinToString("") { "<col min=\"${it+1}\" max=\"${it+1}\" hidden=\"1\"/>" }+"</cols>")
                append("<sheetData>")
                for((r,row) in g.rows.withIndex()) {
                    append("<row r=\"${r+1}\""+(if(r in g.hiddenRows) " hidden=\"1\"" else "")+">")
                    for((c,v) in row.withIndex()) {
                        val pos=r to c;val style=(if(pos in s.red)1 else 0)+(if(pos in g.dateCells && pos !in g.confirmedNonDateCells)2 else 0)
                        if(v.isEmpty() && style==0) continue
                        append("<c r=\"${a1(r,c)}\" s=\"$style\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(v)}</t></is></c>")
                    }
                    append("</row>")
                }
                append("</sheetData>")
                if(g.merges.isNotEmpty()) append("<mergeCells count=\"${g.merges.size}\">"+g.merges.joinToString("") { "<mergeCell ref=\"${a1(it.firstRow,it.firstColumn)}:${a1(it.lastRow-1,it.lastColumn-1)}\"/>" }+"</mergeCells>")
                if(links.isNotEmpty()) append("<hyperlinks>"+links.mapIndexed { index,(pos,_)->"<hyperlink ref=\"${a1(pos.first,pos.second)}\" r:id=\"rId${index+1}\"/>" }.joinToString("")+"</hyperlinks>")
                append("</worksheet>")
            }
            put("xl/worksheets/sheet${i+1}.xml",worksheet)
            if(links.isNotEmpty()) put("xl/worksheets/_rels/sheet${i+1}.xml.rels","<Relationships xmlns=\"$PKG\">"+links.mapIndexed { j,(_,url)->"<Relationship Id=\"rId${j+1}\" Type=\"$REL/hyperlink\" Target=\"${esc(url)}\" TargetMode=\"External\"/>" }.joinToString("")+"</Relationships>")
        }
        return pack(parts).also { read(it) }
    }
}
