package com.grizzlylog.core

import kotlin.test.*

class XlsxWorkbookTest {
    @Test fun generatedRoundtripAndIsolatedEdit() {
        val original=WorkbookSheet(1,"Block 1",Grid(listOf(listOf("Datum","16.11.2026"),listOf("Squat","5x100@8"),listOf("Hidden","x")),
            hiddenRows=setOf(2),hiddenColumns=setOf(2),merges=listOf(MergeRegion(0,1,1,3)),dateCells=setOf(0 to 1)),
            red=setOf(1 to 1),links=mapOf((1 to 0) to listOf("https://example.com/demo")))
        val bytes=XlsxWorkbook.generate(listOf(original))
        val before=bytes.copyOf()
        val read=XlsxWorkbook.read(bytes).single()
        assertEquals("16.11.2026",read.grid.cell(0,1))
        assertTrue((0 to 1) in read.grid.dateCells)
        assertTrue((1 to 1) in read.red)
        assertTrue(2 in read.grid.hiddenRows)
        assertEquals(original.grid.merges,read.grid.merges)
        assertEquals(original.links,read.links)
        val edited=XlsxWorkbook.edit(bytes,"Block 1",1,1,"5x100@8","5x102,5@8")
        assertContentEquals(before,bytes)
        assertEquals("5x102,5@8",XlsxWorkbook.read(edited).single().grid.cell(1,1))
        assertEquals("5x100@8",XlsxWorkbook.read(bytes).single().grid.cell(1,1))
        val date=XlsxWorkbook.edit(bytes,"Block 1",0,1,"16.11.2026","5")
        assertFalse((0 to 1) in XlsxWorkbook.read(date).single().grid.dateCells)
        assertFails { XlsxWorkbook.edit(bytes,"Block 1",0,2,"","x") }
        assertFails { XlsxWorkbook.edit(bytes,"Block 1",2,1,"x","y") }
        assertFails { XlsxWorkbook.edit(bytes,"Block 1",1,1,"stale","new") }
    }
    private fun patch(bytes:ByteArray,change:(String,ByteArray)->ByteArray):ByteArray {
        val out=java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { writer->
            java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { reader->
                while(true) {
                    val entry=reader.nextEntry ?: break
                    writer.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    writer.write(change(entry.name,reader.readBytes()))
                    writer.closeEntry();reader.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }
    @Test fun formulaAndProtectedCellsAreNeverReplaced() {
        val bytes=XlsxWorkbook.generate(listOf(WorkbookSheet(1,"Block 1",Grid(listOf(listOf("3"))))))
        val formula=patch(bytes) { name,part->
            if(name!="xl/worksheets/sheet1.xml") part else part.toString(Charsets.UTF_8)
                .replace("t=\"inlineStr\"><is><t xml:space=\"preserve\">3</t></is>","t=\"n\"><f>1+2</f><v>3</v>")
                .toByteArray(Charsets.UTF_8)
        }
        assertEquals("3",XlsxWorkbook.read(formula).single().grid.cell(0,0))
        assertFails { XlsxWorkbook.edit(formula,"Block 1",0,0,"3","4") }
        val protected=patch(bytes) { name,part->
            if(name!="xl/worksheets/sheet1.xml") part else part.toString(Charsets.UTF_8)
                .replace("</sheetData>","</sheetData><sheetProtection sheet=\"1\"/>").toByteArray(Charsets.UTF_8)
        }
        assertFails { XlsxWorkbook.edit(protected,"Block 1",0,0,"3","4") }
        val dtd=patch(bytes) { name,part->
            if(name=="xl/workbook.xml") ("<!DOCTYPE workbook SYSTEM \"https://example.invalid/x\">"+part.toString(Charsets.UTF_8)).toByteArray(Charsets.UTF_8) else part
        }
        assertFails { XlsxWorkbook.read(dtd) }
    }
    @Test fun invalidZipAndFormulaLikeText() {
        assertFails { XlsxWorkbook.read(byteArrayOf(1,2,3)) }
        val bytes=XlsxWorkbook.generate(listOf(WorkbookSheet(1,"Block 1",Grid(listOf(listOf("a"))))))
        val result=XlsxWorkbook.edit(bytes,"Block 1",0,0,"a","=1+2")
        assertEquals("=1+2",XlsxWorkbook.read(result).single().grid.cell(0,0))
    }

    @Test fun excelNumericAndDateRangeDisplayAreNormalized() {
        val bytes=XlsxWorkbook.generate(listOf(WorkbookSheet(1,"Block 1",
            Grid(listOf(listOf("2","6-10","167.5")),dateCells=setOf(0 to 1)))))
        val patched=patch(bytes) { name,part->
            val xml=part.toString(Charsets.UTF_8)
            when(name) {
                "xl/styles.xml" -> xml.replace("<fonts count=", "<numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"d-m\"/></numFmts><fonts count=")
                    .replace("numFmtId=\"14\"","numFmtId=\"164\"").toByteArray(Charsets.UTF_8)
                "xl/worksheets/sheet1.xml" -> xml.replace("t=\"inlineStr\"><is><t xml:space=\"preserve\">2</t></is>","t=\"n\"><v>2.0</v>")
                    .replace("t=\"inlineStr\"><is><t xml:space=\"preserve\">6-10</t></is>","t=\"n\"><v>46301</v>")
                    .replace("t=\"inlineStr\"><is><t xml:space=\"preserve\">167.5</t></is>","t=\"n\"><v>167.500</v>")
                    .toByteArray(Charsets.UTF_8)
                else -> part
            }
        }
        val progress=mutableListOf<Pair<Int,Int>>()
        val grid=XlsxWorkbook.read(patched) { n,t->progress.add(n to t) }.single().grid
        assertEquals("2",grid.cell(0,0))
        assertEquals("6-10",grid.cell(0,1))
        assertEquals("167.5",grid.cell(0,2))
        assertTrue((0 to 1) in grid.dateCells)
        assertEquals(listOf(0 to 1,1 to 1),progress)
    }
}
