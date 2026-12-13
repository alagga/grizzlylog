package com.grizzlylog.app

import android.content.Context
import com.grizzlylog.core.*
import org.json.JSONArray
import org.json.JSONObject

data class StatisticsSource(val id:String,val title:String,val tabs:List<SheetTab>,val total:Int,val data:StatsDataset,
    val blocks:List<ArchivedBlock> = emptyList())
data class RetainedPlan(val id:String,val title:String,val total:Int,val snapshots:List<CachedPlan>)

/** Disconnected read-only imports have a separate manifest and cache namespace.
 * They never enter the active plan, write candidate or background refresh catalog. */
class StatisticsArchive(context:Context) {
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences("statistics_sources_v1",Context.MODE_PRIVATE)
    private fun cache(id:String,tab:SheetTab)=PlanCache(app,"statistics-archive/"+PlanParser.digest(id)+"/"+tab.id+".json")
    private fun manifest(id:String,title:String,tabs:List<SheetTab>,total:Int)=JSONObject()
        .put("id",id).put("title",title).put("total",total)
        .put("tabs",JSONArray(tabs.map { JSONObject().put("id",it.id).put("name",it.name) }))
    private fun savedTabs(id:String):List<SheetTab> {
        val a=prefs.getString(id,null)?.let { JSONObject(it).getJSONArray("tabs") } ?: return emptyList()
        return (0 until a.length()).map { i->a.getJSONObject(i).let { SheetTab(it.getInt("id"),it.getString("name")) } }
    }
    /** Preserve cached blocks before switching connections. No remote call, no write to Sheets. */
    @Synchronized fun connectedSnapshot(active:CachedPlan,archive:BlockArchive,title:String):RetainedPlan {
        val candidates=PlanSelection.blocks(active.tabs.map { BlockEntry(it.id,it.name) })
            .mapNotNull { b->active.tabs.firstOrNull { it.id==b.id } }
        val prior=savedTabs(active.sheet).mapNotNull { tab->cache(active.sheet,tab).read()?.takeIf { it.sheet==active.sheet && it.tab==tab } }
        val snapshots=PlanLibraryPolicy.merge(prior,candidates.mapNotNull { archive.read(active.sheet,it) }+active,{ it.tab.id },{ it.fetchedAt },false)
        val old=prefs.getString(active.sheet,null)?.let { JSONObject(it) }
        return RetainedPlan(active.sheet,old?.optString("title")?.takeIf { it.isNotBlank() } ?: title,
            maxOf(candidates.size,old?.optInt("total") ?: 0,snapshots.size),snapshots)
    }
    @Synchronized fun retainedPlans():List<RetainedPlan> = prefs.all.map { (id,value)->
        val o=JSONObject(value as String)
        require(SpreadsheetLink.parse(id)==id && o.getString("id")==id)
        val snapshots=savedTabs(id).mapNotNull { tab->cache(id,tab).read()?.takeIf { it.sheet==id && it.tab==tab } }
        RetainedPlan(id,o.getString("title"),maxOf(o.getInt("total"),snapshots.size),snapshots)
    }
    /** Additive restore: existing local copies win; switch archival may update
     * only with a newer cached snapshot. Manifest published after all copies. */
    @Synchronized fun retain(plan:RetainedPlan,preferExisting:Boolean=false) {
        require(SpreadsheetLink.parse(plan.id)==plan.id && plan.title.isNotBlank())
        require(plan.total>=plan.snapshots.size && plan.snapshots.all { it.sheet==plan.id })
        val old=prefs.getString(plan.id,null)?.let { JSONObject(it) }
        val previous=savedTabs(plan.id).mapNotNull { tab->cache(plan.id,tab).read()?.takeIf { it.sheet==plan.id && it.tab==tab } }
        val selected=PlanLibraryPolicy.merge(previous,plan.snapshots,{ it.tab.id },{ it.fetchedAt },preferExisting)
        for(snapshot in selected) {
            val existing=previous.firstOrNull { it.tab.id==snapshot.tab.id }
            if(existing!==snapshot) cache(plan.id,snapshot.tab).save(snapshot)
        }
        val title=old?.optString("title")?.takeIf { it.isNotBlank() } ?: plan.title
        check(prefs.edit().putString(plan.id,manifest(plan.id,title,selected.map { it.tab },
            maxOf(plan.total,old?.optInt("total") ?: 0,selected.size)).toString()).commit())
    }
    @Synchronized fun load(onlyId:String?=null):List<StatisticsSource> {
        val sources=mutableListOf<StatisticsSource>()
        for((id,value) in prefs.all) {
            if(onlyId!=null && id!=onlyId) continue
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            try {
                val o=JSONObject(value as String)
                check(id==o.getString("id") && SpreadsheetLink.parse(id)==id)
                val arr=o.getJSONArray("tabs")
                val tabs=(0 until arr.length()).map { i->arr.getJSONObject(i).let { SheetTab(it.getInt("id"),it.getString("name")) } }
                var dataset=StatsDataset()
                val loaded=mutableListOf<SheetTab>()
                val blocks=mutableListOf<ArchivedBlock>()
                for(tab in tabs) {
                    if(Thread.currentThread().isInterrupted) throw InterruptedException()
                    val p=runCatching { cache(id,tab).read() }.getOrNull()?.takeIf { it.sheet==id && it.tab==tab } ?: continue
                    val block=ArchivedBlock(tab,PlanProjection.build(p.data,p.names),p.fetchedAt)
                    dataset=dataset.plus(StatisticsProjection.build(emptyList(),id,listOf(block)));loaded.add(tab);blocks.add(block)
                }
                sources.add(StatisticsSource(id,o.getString("title"),loaded,o.getInt("total"),dataset,blocks))
            } catch(e:InterruptedException) { throw e } catch(_:Exception) { /* isolate malformed source */ }
        }
        return sources.sortedBy { it.title.lowercase() }
    }
    @Synchronized fun review(source:StatisticsSource):ArchiveState {
        val blocks=mutableMapOf<Int,ArchivedBlock>()
        val failed=mutableSetOf<Int>()
        for(tab in source.tabs) {
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            val block=runCatching {
                val p=requireNotNull(cache(source.id,tab).read())
                require(p.sheet==source.id && p.tab==tab)
                ArchivedBlock(tab,PlanProjection.build(p.data,p.names),p.fetchedAt)
            }.getOrNull()
            if(block==null) failed.add(tab.id) else blocks[tab.id]=block
        }
        return ArchiveState(source.id,blocks,failed,source.total)
    }
    /** Explicit read-only full-block recheck within the detached cache namespace. */
    @Synchronized fun recheck(source:StatisticsSource,tabId:Int,token:String):Pair<StatisticsSource,ArchiveState> {
        val tab=source.tabs.single { it.id==tabId }
        val old=requireNotNull(cache(source.id,tab).read())
        require(old.sheet==source.id && old.tab==tab)
        val prior=review(source)
        require(prior.blocks.size==source.tabs.size)
        val grid=SheetsReader(token).grid(source.id,tab,compact=true)
        val projection=PlanProjection.build(grid,old.names)
        require(projection.days.isNotEmpty())
        val fetchedAt=System.currentTimeMillis()
        val block=ArchivedBlock(tab,projection,fetchedAt)
        val state=prior.copy(blocks=prior.blocks+(tabId to block))
        val dataset=state.blocks.values.fold(StatsDataset()) { result,b->
            result.plus(StatisticsProjection.build(emptyList(),source.id,listOf(b)))
        }
        // Complete parsing and dataset construction before replacing the one cached block.
        if(Thread.currentThread().isInterrupted) throw InterruptedException()
        cache(source.id,tab).save(CachedPlan(source.id,tab,old.tabs,grid,old.names,fetchedAt))
        return source.copy(data=dataset,blocks=state.blocks.values.toList()) to state
    }
    @Synchronized fun import(id:String,title:String,token:String,progress:(Int,Int)->Unit):StatisticsSource {
        val reader=SheetsReader(token)
        val tabs=reader.tabs(id)
        val candidates=PlanSelection.blocks(tabs.map { BlockEntry(it.id,it.name) }).mapNotNull { b->tabs.firstOrNull { it.id==b.id } }
        require(candidates.isNotEmpty())
        var data=StatsDataset()
        val loaded=mutableListOf<SheetTab>()
        val previous=prefs.getString(id,null)?.let { JSONObject(it).getJSONArray("tabs") }
        val priorTabs=(0 until (previous?.length() ?: 0)).map { i->previous!!.getJSONObject(i).let { SheetTab(it.getInt("id"),it.getString("name")) } }
        for((index,tab) in candidates.withIndex()) {
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            progress(index+1,candidates.size)
            try {
                val grid=reader.grid(id,tab,compact=true)
                val names=emptyMap<Pair<Int,Int>,String>()
                val projection=PlanProjection.build(grid,names)
                if(projection.days.isEmpty()) continue
                cache(id,tab).save(CachedPlan(id,tab,tabs,grid,names,System.currentTimeMillis()))
                data=data.plus(StatisticsProjection.build(emptyList(),id,listOf(ArchivedBlock(tab,projection,0))))
                loaded.add(tab)
            } catch(e:InterruptedException) { throw e }
            catch(_:Exception) {
                // A failed refresh never drops a previously readable snapshot.
                val old=priorTabs.firstOrNull { it==tab }?.let { runCatching { cache(id,it).read() }.getOrNull() }
                if(old!=null && old.sheet==id && old.tab==tab) {
                    val p=PlanProjection.build(old.data,old.names)
                    data=data.plus(StatisticsProjection.build(emptyList(),id,listOf(ArchivedBlock(tab,p,old.fetchedAt))))
                    loaded.add(tab)
                }
            }
        }
        check(loaded.isNotEmpty())
        // A refresh must not silently remove previously archived tabs.
        val retained=(loaded+priorTabs.filter { old->loaded.none { it.id==old.id } &&
            runCatching { cache(id,old).read()?.let { it.sheet==id && it.tab==old }==true }.getOrDefault(false) }).distinctBy { it.id }
        check(prefs.edit().putString(id,manifest(id,title,retained,maxOf(candidates.size,retained.size)).toString()).commit())
        return load(id).single()
    }
}
