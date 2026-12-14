package com.grizzlylog.app

import android.content.Context
import com.grizzlylog.core.*

data class ArchivedBlock(val tab:SheetTab,val projection:PlanProjection,val fetchedAt:Long)
data class ArchiveState(val sheet:String="",val blocks:Map<Int,ArchivedBlock> = emptyMap(),
    val failed:Set<Int> = emptySet(),val total:Int=0,val syncing:Boolean=false)

/** Independent atomic per-block snapshots, scoped to the connected spreadsheet.
 * The active plan cache is deliberately separate; archive reads cannot replace it. */
class BlockArchive(context:Context) {
    private val app=context.applicationContext
    private val projectionCache=ProjectionCache(app)
    private fun cache(sheet:String,tab:Int)=PlanCache(app,"block-archive/"+PlanParser.digest(sheet)+"/"+tab+".json")
    @Synchronized fun read(sheet:String,tab:SheetTab):CachedPlan? =
        try { cache(sheet,tab.id).read()?.takeIf { it.sheet==sheet && it.tab==tab } }
        catch(_:Exception) { null }
    @Synchronized fun save(plan:CachedPlan,stillCurrent:()->Boolean={true}) {
        if(!stillCurrent()) return
        val store=cache(plan.sheet,plan.tab.id)
        val old=try { store.fetchedAt() } catch(_:Exception) { null }
        if(stillCurrent() && (old==null || old<=plan.fetchedAt)) store.save(plan)
    }
    /** A verified cell write is authoritative for the selected snapshot, but must not
     * upgrade the freshness of the rest of the block. The archive job is cancelled first. */
    @Synchronized fun saveConfirmed(plan:CachedPlan) {
        cache(plan.sheet,plan.tab.id).save(plan)
    }
    @Synchronized internal fun removeDetached(sheet:String):Boolean {
        require(SpreadsheetLink.parse(sheet)==sheet)
        return java.io.File(app.filesDir,"block-archive/"+PlanParser.digest(sheet)).deleteRecursively()
    }
    fun load(sheet:String,tabs:List<SheetTab>,cancelled:()->Boolean):Map<Int,ArchivedBlock> {
        val result=mutableMapOf<Int,ArchivedBlock>()
        for(tab in tabs) {
            if(cancelled()) break
            val p=read(sheet,tab) ?: continue
            runCatching { ArchivedBlock(tab,projectionCache.get(p).projection,p.fetchedAt) }
                .onSuccess { result[tab.id]=it }
        }
        return result
    }
}
