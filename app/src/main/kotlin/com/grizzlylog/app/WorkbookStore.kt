package com.grizzlylog.app

import android.content.Context
import android.util.AtomicFile
import com.grizzlylog.core.*
import java.io.File
import java.security.MessageDigest

/** Immutable original and separate atomic working copy, both app-private.
 * For Google imports, "original" means the first locally generated values-only
 * workbook snapshot; for a native import it means the exact input bytes. */
data class WorkbookFiles(val original:ByteArray,val edited:ByteArray?=null)
class WorkbookStore(context:Context) {
    private val dir=File(context.filesDir,"workbooks-v1")
    companion object {
        private val lock=Any()
        fun nativeId(bytes:ByteArray)="xlsx_"+MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
        fun isNative(id:String?)=id?.matches(Regex("xlsx_[a-f0-9]{64}"))==true
    }
    private fun file(id:String,edited:Boolean):AtomicFile {
        require(SpreadsheetLink.parse(id)==id)
        return AtomicFile(File(dir,PlanParser.digest(id)+"/"+(if(edited) "edited/working.xlsx" else "original/imported.xlsx")))
    }
    private fun read(f:AtomicFile):ByteArray? {
        if(!f.baseFile.exists() && !File(f.baseFile.path+".bak").exists()) return null
        return f.openRead().use { input->
            val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true) { val n=input.read(buffer);if(n<0) break;require(out.size()+n<=XlsxWorkbook.MAX_FILE);out.write(buffer,0,n) }
            out.toByteArray().also { require(it.isNotEmpty()) }
        }
    }
    private fun write(f:AtomicFile,bytes:ByteArray) {
        require(bytes.size in 1..XlsxWorkbook.MAX_FILE)
        f.baseFile.parentFile?.mkdirs()
        val out=f.startWrite()
        try { out.write(bytes);f.finishWrite(out) } catch(e:Throwable) { f.failWrite(out);throw e }
    }
    fun has(id:String):Boolean=synchronized(lock) { file(id,false).baseFile.exists() }
    fun files(id:String):WorkbookFiles?=synchronized(lock) {
        val original=read(file(id,false)) ?: return@synchronized null
        WorkbookFiles(original,read(file(id,true)))
    }
    fun working(id:String):ByteArray?=synchronized(lock) { read(file(id,true)) ?: read(file(id,false)) }
    fun restore(id:String,files:WorkbookFiles) = synchronized(lock) {
        XlsxWorkbook.read(files.original)
        if(isNative(id)) require(nativeId(files.original)==id)
        files.edited?.let { XlsxWorkbook.read(it) }
        // Original is authoritative; edited copy can be absent, never overwrite
        // any existing native/edited file during additive backup restore.
        val existing=read(file(id,false))
        if(existing==null) write(file(id,false),files.original)
        else if(!existing.contentEquals(files.original)) return@synchronized
        if(read(file(id,true))==null) files.edited?.let { write(file(id,true),it) }
    }
    fun ensureGenerated(plan:RetainedPlan) = synchronized(lock) {
        if(has(plan.id)) return@synchronized
        require(!isNative(plan.id))
        val bytes=generated(plan)
        write(file(plan.id,false),bytes)
    }
    fun generated(plan:RetainedPlan):ByteArray=XlsxWorkbook.generate(plan.snapshots.map { p->
        WorkbookSheet(p.tab.id,p.tab.name,p.data.grid,p.data.redCells,p.data.links)
    })
    fun edit(id:String,tab:String,row:Int,col:Int,before:String,value:String):ByteArray = synchronized(lock) {
        val old=requireNotNull(working(id))
        val next=XlsxWorkbook.edit(old,tab,row,col,before,value)
        write(file(id,true),next)
        next
    }
}
