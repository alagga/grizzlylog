package com.grizzlylog.app

import android.content.Context
import android.util.AtomicFile
import com.grizzlylog.core.*
import java.io.File

/** Native originals and exact Google exports are immutable. Legacy generated
 * originals remain separate; latest Google snapshot and edits are independent. */
data class WorkbookFiles(val original:ByteArray,val edited:ByteArray?=null,
    val googleOriginal:Boolean=false,val latest:ByteArray?=null,val legacy:ByteArray?=null)
class WorkbookStore(context:Context) {
    private val dir=File(context.filesDir,"workbooks-v1")
    companion object {
        private val lock=Any()
        fun nativeId(bytes:ByteArray)="xlsx_"+WorkbookIdentity.sha256(bytes)
        fun isNative(id:String?)=id?.matches(Regex("xlsx_[a-f0-9]{64}"))==true
    }
    private fun file(id:String,name:String):AtomicFile {
        require(SpreadsheetLink.parse(id)==id)
        return AtomicFile(File(dir,PlanParser.digest(id)+"/"+name))
    }
    private fun original(id:String)=file(id,"original/imported.xlsx")
    private fun google(id:String)=file(id,"original/google-export.xlsx")
    private fun latest(id:String)=file(id,"original/google-latest.xlsx")
    private fun edited(id:String)=file(id,"edited/working.xlsx")
    private fun exists(f:AtomicFile)=f.baseFile.exists() || File(f.baseFile.path+".bak").exists()
    private fun read(f:AtomicFile):ByteArray? {
        if(!exists(f)) return null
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
    internal fun removeDetached(id:String):Boolean=synchronized(lock) {
        require(SpreadsheetLink.parse(id)==id)
        File(dir,PlanParser.digest(id)).deleteRecursively()
    }
    fun hasGoogle(id:String):Boolean=synchronized(lock) { exists(google(id)) }
    fun has(id:String):Boolean=synchronized(lock) { exists(original(id)) || exists(google(id)) }
    fun hasEdited(id:String):Boolean=synchronized(lock) { exists(edited(id)) }
    fun backupEntryCount(id:String):Int=synchronized(lock) {
        val cloud=exists(google(id));val old=exists(original(id))
        if(!cloud && !old) 0 else 1+(if(exists(edited(id))) 1 else 0)+(if(exists(latest(id))) 1 else 0)+(if(cloud && old) 1 else 0)
    }
    fun files(id:String):WorkbookFiles?=synchronized(lock) {
        val cloud=read(google(id))
        val old=read(original(id))
        val first=cloud ?: old ?: return@synchronized null
        WorkbookFiles(first,read(edited(id)),cloud!=null,read(latest(id)),if(cloud!=null) old else null)
    }
    fun working(id:String):ByteArray?=synchronized(lock) { read(edited(id)) ?: read(latest(id)) ?: read(google(id)) ?: read(original(id)) }
    fun currentGoogle(id:String):ByteArray?=synchronized(lock) { read(latest(id)) ?: read(google(id)) }
    /** Exact equality across source namespaces and existing corrected copies.
     * Scan only on an explicit import, cheap length check before byte comparison. */
    fun duplicate(bytes:ByteArray,exceptId:String?=null):Boolean=synchronized(lock) {
        val skip=exceptId?.let(PlanParser::digest)
        val paths=listOf("original/imported.xlsx","original/google-export.xlsx","original/google-latest.xlsx","edited/working.xlsx")
        dir.listFiles()?.any { folder->
            folder.isDirectory && folder.name!=skip && paths.any { path->
                val f=AtomicFile(File(folder,path))
                (f.baseFile.length()==bytes.size.toLong() || File(f.baseFile.path+".bak").length()==bytes.size.toLong()) &&
                    read(f)?.let { WorkbookIdentity.same(it,bytes) }==true
            }
        }==true
    }
    /** Preserve Google's first exact response and most recent explicit export
     * independently of working edits. Never reserialize either response. */
    fun saveGoogle(id:String,bytes:ByteArray,alreadyValidated:Boolean=false) = synchronized(lock) {
        require(!isNative(id))
        if(!alreadyValidated) XlsxWorkbook.read(bytes)
        val existing=read(google(id))
        if(existing==null) write(google(id),bytes)
        else if(!existing.contentEquals(bytes)) {
            if(read(latest(id))?.contentEquals(bytes)!=true) write(latest(id),bytes)
        } else if(exists(latest(id))) write(latest(id),bytes)
    }
    fun restore(id:String,files:WorkbookFiles,alreadyValidated:Boolean=false) = synchronized(lock) {
        if(!alreadyValidated) XlsxWorkbook.read(files.original)
        if(isNative(id)) require(!files.googleOriginal && nativeId(files.original)==id)
        require(files.googleOriginal || (files.latest==null && files.legacy==null))
        if(!alreadyValidated) listOfNotNull(files.edited,files.latest,files.legacy).forEach { XlsxWorkbook.read(it) }
        val destination=if(files.googleOriginal) google(id) else original(id)
        val existing=read(destination)
        if(existing==null) write(destination,files.original)
        else if(!existing.contentEquals(files.original)) return@synchronized
        if(files.googleOriginal) {
            if(!exists(original(id))) files.legacy?.let { write(original(id),it) }
            if(!exists(latest(id))) files.latest?.let { write(latest(id),it) }
        }
        if(!exists(edited(id))) files.edited?.let { write(edited(id),it) }
    }
    fun ensureGenerated(plan:RetainedPlan) = synchronized(lock) {
        if(has(plan.id)) return@synchronized
        require(!isNative(plan.id))
        write(original(plan.id),generated(plan))
    }
    fun generated(plan:RetainedPlan):ByteArray=XlsxWorkbook.generate(plan.snapshots.map { p->
        WorkbookSheet(p.tab.id,p.tab.name,p.data.grid,p.data.redCells,p.data.links)
    })
    fun edit(id:String,tab:String,row:Int,col:Int,before:String,value:String,expectedDate:Boolean=false):ByteArray = synchronized(lock) {
        val old=requireNotNull(working(id))
        val next=XlsxWorkbook.edit(old,tab,row,col,before,value,expectedDate)
        write(edited(id),next)
        next
    }
}
