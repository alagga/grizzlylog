package com.grizzlylog.app

import android.content.Context
import android.util.AtomicFile
import com.grizzlylog.core.*
import java.io.*
import java.security.MessageDigest

/** App-private, disposable sidecar. Canonical grids remain authoritative.
 * Both input content and the relevant implementation revision must match.
 * No object deserialization, no backup inclusion, no remote access. */
class ProjectionCache(context:Context) {
    private val app=context.applicationContext
    private val diagnostics=Diagnostics(app)
    private val encoder=PlanCache(app)
    data class Result(val projection:PlanProjection,val statistics:StatsDataset?)
    companion object {
        private val lock=Any()
        private const val MAX=ProjectionCodec.MAX_BYTES+4096
    }
    private fun directory(sheet:String)=File(app.filesDir,"derived-plans/"+PlanParser.digest(sheet))
    private fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes)
    private fun key(p:CachedPlan):String {
        // Canonical snapshot representation includes every parser input, red
        // marks, date flags, names and merge/visibility metadata. Ignore the
        // fetch time and catalog: neither changes this block's projection.
        val encoded=encoder.encode(p)
        encoded.remove("fetchedAt");encoded.remove("tabs")
        return PlanParser.digest(encoded.toString())
    }
    fun get(p:CachedPlan,prebuilt:PlanProjection?=null,statistics:Boolean=false):Result {
        val key=runCatching { key(p) }.getOrNull()
        if(key==null) {
            diagnostics.event("projection_cache_key_failed")
            val projection=prebuilt ?: PlanProjection.build(p.data,p.names)
            return Result(projection,if(statistics) StatisticsProjection.build(emptyList(),p.sheet,
                listOf(ArchivedBlock(p.tab,projection,p.fetchedAt))) else null)
        }
        val file=AtomicFile(File(directory(p.sheet),p.tab.id.toString()+".bin"))
        val cached=synchronized(lock) {
            runCatching {
                if(!file.baseFile.exists()) return@runCatching null
                val size=file.baseFile.length()
                require(size in 1..MAX.toLong())
                DataInputStream(ByteArrayInputStream(file.readFully())).use { input->
                    if(input.readUTF()!=BuildConfig.PROJECTION_REVISION || input.readUTF()!=key) return@use null
                    val n=input.readInt();require(n in 1..ProjectionCodec.MAX_BYTES && n+32==input.available())
                    val checksum=ByteArray(32).also { input.readFully(it) }
                    val payload=ByteArray(n).also { input.readFully(it) }
                    require(MessageDigest.isEqual(checksum,digest(payload)))
                    ProjectionCodec.decode(payload)
                }
            }.getOrNull()
        }
        val projection=prebuilt ?: cached?.let { PlanProjection(it.discovery,it.days,it.review,it.blockDate) }
            ?: PlanProjection.build(p.data,p.names)
        val dataset=if(statistics) cached?.statistics ?: StatisticsProjection.build(emptyList(),p.sheet,
            listOf(ArchivedBlock(p.tab,projection,p.fetchedAt))) else cached?.statistics
        if(cached==null || (statistics && cached.statistics==null)) {
            diagnostics.event("projection_cache_miss")
            runCatching {
                val payload=ProjectionCodec.encode(CachedProjection(projection.discovery,projection.days,projection.review,projection.blockDate,dataset))
                synchronized(lock) {
                    file.baseFile.parentFile?.mkdirs()
                    val out=file.startWrite()
                    try {
                        val writer=DataOutputStream(out)
                        writer.writeUTF(BuildConfig.PROJECTION_REVISION);writer.writeUTF(key)
                        writer.writeInt(payload.size);writer.write(digest(payload));writer.write(payload);writer.flush()
                        file.finishWrite(out)
                    } catch(e:Throwable) { file.failWrite(out);throw e }
                }
            }.onFailure { diagnostics.event("projection_cache_save_failed") }
        } else diagnostics.event("projection_cache_hit")
        return Result(projection,dataset)
    }
    fun remove(sheet:String) = synchronized(lock) { directory(sheet).deleteRecursively() }
}
