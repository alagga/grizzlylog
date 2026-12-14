package com.grizzlylog.app

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.grizzlylog.core.VideoRetention
import com.grizzlylog.core.VideoTrim
import java.io.File

enum class VideoExportState { IDLE, PREPARING, READY, FAILED }

/** Application-scoped, one encoder at a time. Only the original URI is an input.
 * All calls and Media3 callbacks run on the main application looper; export work
 * itself is asynchronous. A killed process leaves only a disposable partial. */
@OptIn(UnstableApi::class)
class VideoExports private constructor(private val context:Context) {
    companion object {
        private var instance:VideoExports?=null
        fun get(context:Context):VideoExports=instance ?: VideoExports(context.applicationContext).also { instance=it }
    }
    private val dir=File(context.filesDir,"trimmed-videos")
    private val prefs=context.getSharedPreferences("video_exports_v1",Context.MODE_PRIVATE)
    private data class Job(val id:String,val trim:VideoTrim,val automatic:Boolean)
    private val queued=ArrayDeque<Job>()
    private var running:Job?=null
    private var transformer:Transformer?=null
    private val states=mutableStateMapOf<String,VideoExportState>()
    var revision by mutableIntStateOf(0)
        private set
    private fun finalFile(id:String)=File(dir,id+".mp4")
    private fun partial(id:String)=File(dir,id+".part.mp4")
    init {
        // Only our dedicated, non-exported directory; never touch a source URI.
        dir.listFiles()?.filter { it.name.matches(Regex("[0-9a-f]{64}\\.part\\.mp4")) }?.forEach { it.delete() }
    }
    fun status(id:String):VideoExportState {
        val state=states[id]
        return if(finalFile(id).let { it.isFile && it.length()>0 }) VideoExportState.READY
            else if(state==VideoExportState.READY) VideoExportState.IDLE else state ?: VideoExportState.IDLE
    }
    fun uri(id:String):Uri? {
        val f=finalFile(id)
        if(!f.isFile || f.length()<=0) return null
        return runCatching { FileProvider.getUriForFile(context,context.packageName+".diagnostics",f) }.getOrNull()
    }
    fun prepare(id:String,trim:VideoTrim,automatic:Boolean) {
        require(id.matches(Regex("[0-9a-f]{64}")))
        val state=status(id)
        if(state==VideoExportState.READY || state==VideoExportState.PREPARING || (automatic && state==VideoExportState.FAILED)) return
        states[id]=VideoExportState.PREPARING
        val job=Job(id,trim,automatic)
        if(automatic) queued.addLast(job) else queued.addFirst(job)
        pump()
    }
    private fun pump() {
        if(running!=null || queued.isEmpty()) return
        val job=queued.removeFirst()
        if(status(job.id)==VideoExportState.READY) { pump();return }
        running=job
        val output=partial(job.id)
        fun finish(success:Boolean) {
            if(running!==job) return
            val final=finalFile(job.id)
            val ok=success && output.isFile && output.length()>0 && output.renameTo(final)
            if(!ok) output.delete()
            if(ok) final.setLastModified(System.currentTimeMillis())
            states[job.id]=if(ok) VideoExportState.READY else VideoExportState.FAILED
            running=null;transformer=null;revision++;pump()
        }
        try {
            check(dir.isDirectory || dir.mkdirs())
            if(output.exists()) check(output.delete())
            val item=MediaItem.Builder().setUri(Uri.parse(job.trim.original))
                .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(job.trim.startMs).setEndPositionMs(job.trim.endMs).build()).build()
            val engine=Transformer.Builder(context)
                .experimentalSetTrimOptimizationEnabled(true)
                .addListener(object:Transformer.Listener {
                    override fun onCompleted(composition:Composition,exportResult:ExportResult) { finish(true) }
                    override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException) { finish(false) }
                }).build()
            transformer=engine
            engine.start(EditedMediaItem.Builder(item).build(),output.absolutePath)
        } catch(_:Exception) { finish(false) }
    }
    fun stopAutomatic() {
        val removed=queued.filter { it.automatic }
        queued.removeAll { it.automatic }
        removed.forEach { states.remove(it.id) }
        val active=running
        if(active?.automatic==true) {
            running=null
            runCatching { transformer?.cancel() }
            transformer=null;partial(active.id).delete();states.remove(active.id);revision++
        }
        pump()
    }
    /** Explicitly removed/replaced cuts no longer need encoder time or private
     * storage. Preserve the existing 24h handoff protection even after unlink. */
    fun discardUnreferenced(ids:Set<String>) {
        if(ids.isEmpty()) return
        require(ids.all { it.matches(Regex("[0-9a-f]{64}")) })
        queued.removeAll { it.id in ids }
        val active=running
        if(active!=null && active.id in ids) {
            running=null
            runCatching { transformer?.cancel() }
            transformer=null;partial(active.id).delete()
        }
        val now=System.currentTimeMillis()
        val edit=prefs.edit()
        for(id in ids) {
            states.remove(id)
            val shared=prefs.getLong(id,0).takeIf { it>0 }
            if(shared!=null && (now<shared || now-shared<VideoRetention.DAY_MS)) continue
            val file=finalFile(id)
            if(!file.exists() || file.delete()) edit.remove(id)
        }
        edit.apply();revision++;pump()
    }
    /** The chooser launch is not proof of delivery. Keep its file at least 24h. */
    fun handedOff(id:String) {
        check(prefs.edit().putLong(id,System.currentTimeMillis()).commit())
        revision++
    }
    fun bytes():Long=dir.listFiles()?.filter { it.name.matches(Regex("[0-9a-f]{64}\\.mp4")) }?.sumOf { it.length() } ?: 0L
    fun cleanup(referenced:Set<String>,pending:Set<String>,prepare:Boolean,days:Int,manual:Boolean=false) {
        val now=System.currentTimeMillis()
        val active=queued.map { it.id }.toSet()+listOfNotNull(running?.id)
        val edit=prefs.edit()
        for(f in dir.listFiles().orEmpty()) {
            if(!f.name.matches(Regex("[0-9a-f]{64}\\.mp4"))) continue
            val id=f.name.removeSuffix(".mp4")
            if(id in active) continue
            val shared=prefs.getLong(id,0).takeIf { it>0 }
            if(VideoRetention.expired(now,f.lastModified(),shared,id in referenced,id in pending,prepare,days,manual) && f.delete()) {
                states.remove(id);edit.remove(id)
            }
        }
        edit.apply();revision++
    }
}
