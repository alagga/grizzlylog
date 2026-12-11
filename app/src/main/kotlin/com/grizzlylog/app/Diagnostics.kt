package com.grizzlylog.app

import android.content.Context
import android.util.Log
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Only fixed event codes, counts, numeric import coordinates and HTTP statuses. Never log names, sheet IDs, URLs, tokens or feedback. */
class Diagnostics(private val context:Context) {
    companion object { private val fileLock=Any() }
    private val prefs=context.getSharedPreferences("diagnostics",Context.MODE_PRIVATE)
    private val events=File(context.filesDir,"diagnostics-events.txt")
    private val recorded=File(context.filesDir,"diagnostics-recorded.txt")
    private val eventPattern=Regex("[a-z_]{1,60}")
    val capacity:Int get()=prefs.getInt("capacity_mib",1).coerceIn(1,8)
    val recording:Boolean get()=prefs.getBoolean("recording",false)
    val hasRecording:Boolean get()=recorded.exists() && recorded.length()>0
    fun size(mib:Int) = synchronized(fileLock) { require(mib==1 || mib==8); prefs.edit().putInt("capacity_mib",mib).apply(); trim(events,capacity); trim(recorded,capacity) }
    fun recording(on:Boolean) = synchronized(fileLock) {
        if(on==recording) return@synchronized
        if(on) {
            recorded.delete()
            check(prefs.edit().putBoolean("recording",true).commit())
            event("record_start")
        } else {
            event("record_stop")
            check(prefs.edit().putBoolean("recording",false).commit())
        }
    }
    fun event(code:String,count:Int?=null,column:Int?=null,block:Int?=null):Unit = synchronized(fileLock) {
        require(code.matches(eventPattern))
        require(column==null || (count!=null && column>0 && (code.startsWith("archive_") || (count>0 && code.startsWith("import_")))))
        require(block==null || (block>0 && column!=null && code.startsWith("import_")))
        val line="${System.currentTimeMillis()} $code"+(count?.let{" $it"} ?: "")+(column?.let{" $it"} ?: "")+(block?.let{" $it"} ?: "")+"\n"
        Log.i("GrizzlyLog",line.trim())
        runCatching {
            events.appendText(line); trim(events,capacity)
            if(recording) { recorded.appendText(line); trim(recorded,capacity) }
        }
    }
    private fun trim(file:File,mib:Int) {
        val limit=mib*1024L*1024L
        if(!file.exists() || file.length()<=limit) return
        // Leave 25% headroom; once full, do not rewrite nearly the entire log
        // for every single appended event.
        val retained=limit*3/4
        val bytes=java.io.RandomAccessFile(file,"r").use { r ->
            r.seek((r.length()-retained).coerceAtLeast(0)); r.readLine(); ByteArray((r.length()-r.filePointer).toInt()).also { r.readFully(it) }
        }
        val tmp=File(file.parentFile,file.name+".tmp"); tmp.writeBytes(bytes)
        check(tmp.renameTo(file))
    }
    fun export(lastFive:Boolean): Intent {
        val now=System.currentTimeMillis()
        val (lines,limit)=synchronized(fileLock) {
            val source=if(lastFive) events else recorded
            val snapshot=if(source.exists()) source.readLines().filter {
                !lastFive || (it.substringBefore(' ').toLongOrNull() ?: 0)>=now-300_000
            } else emptyList()
            snapshot to capacity
        }
        val dir=File(context.cacheDir,"diagnostics").apply{mkdirs()}
        val out=File(dir,"grizzlylog-${if(lastFive) "last-5min" else "recording"}-$now.zip")
        ZipOutputStream(out.outputStream()).use { z ->
            fun entry(name:String,content:String) { z.putNextEntry(ZipEntry(name)); z.write(content.toByteArray()); z.closeEntry() }
            entry("capture-info.txt","Export: ${Instant.ofEpochMilli(now)}\nScope: GrizzlyLog app events only\nRequested: ${if(lastFive) "last five minutes" else "recorded events"}\nLines: ${lines.size}\nFirst: ${lines.firstOrNull()?.substringBefore(' ')?.toLongOrNull()?.let{Instant.ofEpochMilli(it)} ?: "none"}\nLast: ${lines.lastOrNull()?.substringBefore(' ')?.toLongOrNull()?.let{Instant.ofEpochMilli(it)} ?: "none"}\nCapacity: $limit MiB; older events may have rotated out.\n")
            entry("grizzlylog-events.txt",lines.joinToString("\n"))
        }
        dir.listFiles()?.sortedByDescending{it.lastModified()}?.drop(5)?.forEach{it.delete()}
        val uri=FileProvider.getUriForFile(context,"${context.packageName}.diagnostics",out)
        return Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

/** Explicit, optional system-wide main Logcat buffer controls. Root only for mutation. */
class SystemLogBuffer(context:Context) {
    private val prefs=context.getSharedPreferences("system_log_buffer",Context.MODE_PRIVATE)
    private fun run(vararg args:String):String {
        val p=ProcessBuilder(*args).redirectErrorStream(true).start()
        try {
            check(p.waitFor(10,TimeUnit.SECONDS)) { "timeout" }
            val s=p.inputStream.bufferedReader().use{it.readText()}
            check(p.exitValue()==0) { "command failed" }; return s
        } finally { p.destroyForcibly() }
    }
    fun inspect():String=run("logcat","-b","main,system,crash","-g")
    private fun mainBytes():Long {
        val m=Regex("(?m)^\\s*main:\\s*ring buffer is\\s+(\\d+)\\s+(B|KiB|MiB)\\b").find(inspect()) ?: error("unknown capacity")
        return m.groupValues[1].toLong()*when(m.groupValues[2]){"MiB"->1048576L;"KiB"->1024L;else->1L}
    }
    private fun valid(v:Long)=v in 65536..67108864 && v%1024==0L
    fun increase():String {
        val before=mainBytes(); check(valid(before))
        if(before>=8388608L) return inspect()
        val old=prefs.getLong("original",0); val applied=prefs.getLong("applied",0)
        check(old==0L || before==old || before==applied) { "externally changed" }
        check(run("su","-c","id -u").trim()=="0")
        check(prefs.edit().putLong("original",if(old!=0L) old else before).remove("applied").commit())
        run("su","-c","logcat -b main -G 8M")
        val after=mainBytes(); check(valid(after) && after>before && after<=8388608L)
        check(prefs.edit().putLong("applied",after).commit()); return inspect()
    }
    fun restore():String {
        val old=prefs.getLong("original",0); val applied=prefs.getLong("applied",0); val current=mainBytes()
        check(valid(old))
        if(current!=old) {
            check(valid(applied) && current==applied) { "externally changed or unknown" }
            check(run("su","-c","id -u").trim()=="0")
            run("su","-c","logcat -b main -G ${old/1024}K"); check(mainBytes()==old)
        }
        check(prefs.edit().clear().commit()); return inspect()
    }
}
