package com.grizzlylog.app

import android.content.Context
import com.grizzlylog.core.*
import org.json.JSONArray
import org.json.JSONObject

data class StatisticsSource(val id:String,val title:String,val tabs:List<SheetTab>,val total:Int,val data:StatsDataset,
    val blocks:List<ArchivedBlock> = emptyList(),val localWorkbook:Boolean=false,val googleOriginal:Boolean=false,val editedWorkbook:Boolean=false,
    val blockDatasets:Map<Int,StatsDataset> = emptyMap())
data class RetainedPlan(val id:String,val title:String,val total:Int,val snapshots:List<CachedPlan>)

/** Disconnected read-only imports have a separate manifest and canonical grid
 * cache. Exact XLSX files are retained independently for backup and editing.
 * Opening a review never decodes an unchanged workbook or repeats projection. */
class StatisticsArchive(context:Context) {
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences("statistics_sources_v1",Context.MODE_PRIVATE)
    fun hasRetainedSources():Boolean=prefs.all.isNotEmpty()
    private val canonical=app.getSharedPreferences("statistics_canonical_v2",Context.MODE_PRIVATE)
    private val workbooks=WorkbookStore(app)
    private val connected=BlockArchive(app)
    private val projectionCache=ProjectionCache(app)
    private val loaded=mutableMapOf<String,StatisticsSource>()

    private fun cache(id:String,tab:SheetTab)=PlanCache(app,"statistics-archive/"+PlanParser.digest(id)+"/"+tab.id+".json")
    private fun manifest(id:String,title:String,tabs:List<SheetTab>,total:Int)=JSONObject()
        .put("id",id).put("title",title).put("total",total)
        .put("tabs",JSONArray(tabs.map { JSONObject().put("id",it.id).put("name",it.name) }))
    private fun savedTabs(id:String):List<SheetTab> {
        val a=prefs.getString(id,null)?.let { JSONObject(it).getJSONArray("tabs") } ?: return emptyList()
        return (0 until a.length()).map { i->a.getJSONObject(i).let { SheetTab(it.getInt("id"),it.getString("name")) } }
    }
    private fun stored(id:String,tab:SheetTab)=cache(id,tab).read()?.takeIf { it.sheet==id && it.tab==tab }
    private fun markCanonical(id:String,value:Boolean=true) { check(canonical.edit().putBoolean(id,value).commit()) }

    private fun reconcile(old:CachedPlan?,fresh:CachedPlan):CachedPlan {
        if(old==null || old.tab!=fresh.tab || old.sheet!=fresh.sheet) return fresh
        val grid=ArchiveSnapshotPolicy.reconcile(old.data.grid,fresh.data.grid)
        return if(grid===old.data.grid) old else fresh.copy(data=fresh.data.copy(grid=grid),names=old.names)
    }

    /** One-time repair for old builds that projected Excel over already
     * verified Sheets caches. Keep real changed cells and existing local edits.
     * Never reach the network. Missing older caches cannot be invented. */
    private fun retained(id:String,repairProgress:(Int,Int)->Unit={_,_->}):RetainedPlan {
        val o=JSONObject(requireNotNull(prefs.getString(id,null)))
        var snapshots=savedTabs(id).mapNotNull { tab->stored(id,tab) }
        if(!canonical.getBoolean(id,false)) {
            val oldByTab=if(!WorkbookStore.isNative(id)) snapshots.associate { it.tab.id to connected.read(id,it.tab) } else emptyMap()
            val edited=workbooks.hasEdited(id)
            // Normally the old Sheets cache is complete and no Excel parsing is
            // needed. A restored pre-v64 backup may lack that cache. Re-read its
            // exact workbook once with corrected formatting; missing Google-only
            // metadata cannot be recreated from the XLSX.
            val needsWorkbook=edited || snapshots.any { oldByTab[it.tab.id]==null }
            val decoded=if(needsWorkbook) workbooks.working(id)?.let { XlsxWorkbook.read(it,repairProgress).associateBy { s->s.name } }.orEmpty() else emptyMap()
            snapshots=snapshots.map { cached->
                if(Thread.currentThread().isInterrupted) throw InterruptedException()
                val old=oldByTab[cached.tab.id]
                val repaired=reconcile(old,cached)
                val sheet=decoded[cached.tab.name]
                val result=when {
                    sheet==null -> repaired
                    old==null -> {
                        val normalized=cached.copy(data=ImportedGrid(sheet.grid,sheet.red,sheet.links))
                        if(edited) normalized else reconcile(normalized,cached)
                    }
                    edited -> reconcile(repaired,repaired.copy(data=ImportedGrid(sheet.grid,sheet.red,sheet.links),
                        fetchedAt=maxOf(repaired.fetchedAt,cached.fetchedAt)))
                    else -> repaired
                }
                if(result!=cached) cache(id,cached.tab).save(result)
                result
            }
            markCanonical(id)
        }
        return RetainedPlan(id,o.getString("title"),maxOf(o.getInt("total"),snapshots.size),snapshots)
    }
    @Synchronized fun retainedPlans():List<RetainedPlan> = prefs.all.keys.map { id->retained(id) }

    /** A projection is reused only when the corresponding immutable snapshot
     * was retained without changes. Otherwise build only that block once. */
    private fun source(plan:RetainedPlan,reuse:Map<Int,ArchivedBlock> = emptyMap(),progress:(Int,Int)->Unit={_,_->},
                       datasets:Map<Int,StatsDataset> = emptyMap()):StatisticsSource {
        var dataset=StatsDataset()
        val blocks=mutableListOf<ArchivedBlock>()
        val blockDatasets=mutableMapOf<Int,StatsDataset>()
        val count=plan.snapshots.size
        progress(0,count)
        for((index,p) in plan.snapshots.withIndex()) {
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            val retained=reuse[p.tab.id]?.takeIf { it.tab==p.tab && it.fetchedAt==p.fetchedAt }
            val retainedData=datasets[p.tab.id]?.takeIf { retained!=null }
            val cached=if(retained!=null && retainedData!=null) null else projectionCache.get(p,retained?.projection,statistics=true)
            val block=retained ?: ArchivedBlock(p.tab,requireNotNull(cached).projection,p.fetchedAt)
            val blockData=retainedData ?: requireNotNull(cached?.statistics)
            blockDatasets[p.tab.id]=blockData
            dataset=dataset.plus(blockData)
            blocks.add(block)
            progress(index+1,count)
        }
        return StatisticsSource(plan.id,plan.title,blocks.map { it.tab },plan.total,dataset,blocks,
            workbooks.has(plan.id),workbooks.hasGoogle(plan.id),workbooks.hasEdited(plan.id),blockDatasets)
    }
    @Synchronized fun importWorkbook(bytes:ByteArray,title:String,readProgress:(Int,Int)->Unit={_,_->},
                                     projectionProgress:(Int,Int)->Unit={_,_->},saving:()->Unit={}):StatisticsSource {
        val id=WorkbookStore.nativeId(bytes)
        if(prefs.contains(id) || workbooks.duplicate(bytes,id)) throw DuplicateWorkbookException()
        val sheets=XlsxWorkbook.read(bytes,readProgress).filter { !it.hidden && GridDiscovery.hasBlockStructure(it.grid) }
        val tabs=sheets.map { SheetTab(it.id,it.name) }
        val candidates=PlanSelection.blocks(tabs.map { BlockEntry(it.id,it.name) }).map { it.id }.toSet()
        require(candidates.isNotEmpty())
        val plans=sheets.filter { it.id in candidates }.map { sheet->
            CachedPlan(id,SheetTab(sheet.id,sheet.name),tabs,ImportedGrid(sheet.grid,sheet.red,sheet.links),emptyMap(),System.currentTimeMillis())
        }
        val plan=RetainedPlan(id,title.take(200).ifBlank { "Excel" },plans.size,plans)
        val result=source(plan,progress=projectionProgress)
        require(result.blocks.any { it.projection.discovery.days.isNotEmpty() })
        saving()
        workbooks.restore(id,WorkbookFiles(bytes),alreadyValidated=true)
        retain(plan,preferExisting=true)
        markCanonical(id)
        return result.copy(localWorkbook=true).also { loaded[id]=it }
    }
    @Synchronized fun ensureLocal(source:StatisticsSource):StatisticsSource {
        require(workbooks.has(source.id))
        return loaded[source.id] ?: source
    }
    @Synchronized fun exportWorkbook(source:StatisticsSource,original:Boolean):ByteArray {
        require(workbooks.has(source.id))
        val files=requireNotNull(workbooks.files(source.id))
        return if(original) files.original else files.edited ?: files.latest ?: files.original
    }
    @Synchronized fun localRecheck(source:StatisticsSource):Pair<StatisticsSource,ArchiveState> {
        val updated=ensureLocal(source)
        return updated to review(updated)
    }
    @Synchronized fun localCell(source:StatisticsSource,target:ReviewTarget):String {
        require(workbooks.has(source.id))
        val tab=source.tabs.single { it.id==target.tab }
        val finding=requireNotNull(target.finding)
        val row=requireNotNull(finding.row);val col=requireNotNull(finding.column)
        return requireNotNull(stored(source.id,tab)).data.grid.cell(row,col)
    }
    @Synchronized fun editLocal(source:StatisticsSource,target:ReviewTarget,before:String,value:String):Pair<StatisticsSource,ArchiveState> {
        val tab=source.tabs.single { it.id==target.tab }
        val f=requireNotNull(target.finding);val row=requireNotNull(f.row);val col=requireNotNull(f.column)
        val current=requireNotNull(stored(source.id,tab))
        val grid=ArchiveSnapshotPolicy.edit(current.data.grid,row,col,before,value)
        val next=current.copy(data=current.data.copy(grid=grid),fetchedAt=System.currentTimeMillis())
        val parsed=ArchivedBlock(tab,projectionCache.get(next).projection,next.fetchedAt)
        // If a crash happens after the XLSX edit but before the snapshot commit,
        // next load reconciles that edited workbook once and recovers the edit.
        markCanonical(source.id,false)
        loaded.remove(source.id)
        workbooks.edit(source.id,tab.name,row,col,before,value,(row to col) in current.data.grid.dateCells)
        cache(source.id,tab).save(next)
        markCanonical(source.id)
        val plan=retained(source.id)
        val reuse=source.blocks.associateBy { it.tab.id }+ (tab.id to parsed)
        val updated=this.source(plan,reuse,datasets=source.blockDatasets-tab.id).also { loaded[source.id]=it }
        return updated to review(updated)
    }

    /** Preserve cached blocks before switching connections. No remote call,
     * no XLSX decoding, no write to Sheets. */
    @Synchronized fun connectedSnapshot(active:CachedPlan,archive:BlockArchive,title:String):RetainedPlan {
        val candidates=PlanSelection.blocks(active.tabs.map { BlockEntry(it.id,it.name) })
            .mapNotNull { b->active.tabs.firstOrNull { it.id==b.id } }
        val prior=if(prefs.contains(active.sheet)) retained(active.sheet).snapshots else emptyList()
        val snapshots=PlanLibraryPolicy.merge(listOf(active)+prior,candidates.mapNotNull { archive.read(active.sheet,it) },{ it.tab.id },{ it.fetchedAt },false)
        val old=prefs.getString(active.sheet,null)?.let { JSONObject(it) }
        return RetainedPlan(active.sheet,old?.optString("title")?.takeIf { it.isNotBlank() } ?: title,
            maxOf(candidates.size,old?.optInt("total") ?: 0,snapshots.size),snapshots)
    }
    /** Additive restore: existing local copies win. Manifest published after
     * all snapshots. Invalidate only the modified source's in-memory result. */
    @Synchronized fun retain(plan:RetainedPlan,preferExisting:Boolean=false,replaceKnown:Boolean=false,canonicalInput:Boolean=false) {
        require(SpreadsheetLink.parse(plan.id)==plan.id && plan.title.isNotBlank())
        require(plan.total>=plan.snapshots.size && plan.snapshots.all { it.sheet==plan.id })
        val old=prefs.getString(plan.id,null)?.let { JSONObject(it) }
        val previous=savedTabs(plan.id).mapNotNull { tab->stored(plan.id,tab) }
        val selected=if(replaceKnown) PlanLibraryPolicy.merge(plan.snapshots,previous,{it.tab.id},{it.fetchedAt},true)
            else PlanLibraryPolicy.merge(previous,plan.snapshots,{ it.tab.id },{ it.fetchedAt },preferExisting)
        loaded.remove(plan.id)
        for(snapshot in selected) {
            val existing=previous.firstOrNull { it.tab.id==snapshot.tab.id }
            if(existing!==snapshot) cache(plan.id,snapshot.tab).save(snapshot)
        }
        val title=old?.optString("title")?.takeIf { it.isNotBlank() } ?: plan.title
        check(prefs.edit().putString(plan.id,manifest(plan.id,title,selected.map { it.tab },
            maxOf(plan.total,old?.optInt("total") ?: 0,selected.size)).toString()).commit())
        if(canonicalInput && (old==null || canonical.getBoolean(plan.id,false))) markCanonical(plan.id)
    }
    @Synchronized fun contains(id:String):Boolean=prefs.contains(id)

    /** Explicit removal affects only this detached source. The manifest is
     * removed first so even an I/O failure cannot resurrect an incomplete plan.
     * Independent training/feedback stores and the active plan are untouched. */
    @Synchronized fun remove(id:String,active:String?,configured:String?):Boolean {
        require(PlanLibraryPolicy.canRemove(id,active,configured,prefs.contains(id)))
        require(SpreadsheetLink.parse(id)==id)
        check(prefs.edit().remove(id).commit())
        loaded.remove(id)
        val marker=canonical.edit().remove(id).commit()
        val snapshots=java.io.File(app.filesDir,"statistics-archive/"+PlanParser.digest(id)).deleteRecursively()
        val files=workbooks.removeDetached(id)
        val cache=connected.removeDetached(id)
        val derived=projectionCache.remove(id)
        return marker && snapshots && files && cache && derived
    }

    /** Read the export once; use cached Google display data and projections
     * for equivalent blocks. Missing blocks and real differences are parsed.
     * Keep official XLSX bytes separate from canonical snapshots. */
    @Synchronized fun retainCloud(plan:RetainedPlan,bytes:ByteArray,tabs:List<SheetTab>,rejectDuplicate:Boolean=false,
                                  reviewed:Map<Int,ArchivedBlock> = emptyMap(),
                                  readProgress:(Int,Int)->Unit={_,_->},projectionProgress:(Int,Int)->Unit={_,_->},saving:()->Unit={},
                                  validatedSheets:List<WorkbookSheet>?=null):StatisticsSource {
        require(!WorkbookStore.isNative(plan.id))
        if(rejectDuplicate && (prefs.contains(plan.id) || workbooks.duplicate(bytes,plan.id))) throw DuplicateWorkbookException()
        val sheets=(validatedSheets ?: XlsxWorkbook.read(bytes,readProgress)).filterNot { it.hidden }.associateBy { it.name }
        val candidates=PlanSelection.blocks(tabs.map { BlockEntry(it.id,it.name) })
        val known=plan.snapshots.associateBy { it.tab.id }
        val oldEdited=if(workbooks.hasEdited(plan.id) && prefs.contains(plan.id)) retained(plan.id).snapshots.associateBy { it.tab.id } else emptyMap()
        val snapshots=candidates.mapNotNull { b->
            val sheet=sheets[b.title]?.takeIf { GridDiscovery.hasBlockStructure(it.grid) } ?: return@mapNotNull null
            val tab=tabs.single { it.id==b.id }
            oldEdited[tab.id]?.takeIf { it.tab==tab } ?: reconcile(known[tab.id],CachedPlan(plan.id,tab,tabs,
                ImportedGrid(sheet.grid,sheet.red,sheet.links),known[tab.id]?.names.orEmpty(),System.currentTimeMillis()))
        }
        require(snapshots.isNotEmpty())
        val combined=PlanLibraryPolicy.merge(snapshots,plan.snapshots,{it.tab.id},{it.fetchedAt},true)
        val retainedPlan=plan.copy(total=maxOf(plan.total,candidates.size,combined.size),snapshots=combined)
        val reusable=reviewed.filter { (id,_)->combined.any { it===known[id] && it.tab.id==id } }
        val result=source(retainedPlan,reusable,projectionProgress)
        saving()
        workbooks.saveGoogle(plan.id,bytes,alreadyValidated=true)
        retain(retainedPlan,replaceKnown=true)
        markCanonical(plan.id)
        return result.copy(localWorkbook=true,googleOriginal=true,editedWorkbook=workbooks.hasEdited(plan.id)).also { loaded[plan.id]=it }
    }
    @Synchronized fun upgradeCloud(id:String,title:String,bytes:ByteArray,tabs:List<SheetTab>,
        readProgress:(Int,Int)->Unit={_,_->},projectionProgress:(Int,Int)->Unit={_,_->},saving:()->Unit={}):StatisticsSource =
        retainCloud(if(prefs.contains(id)) retained(id) else RetainedPlan(id,title,0,emptyList()),bytes,tabs,
            readProgress=readProgress,projectionProgress=projectionProgress,saving=saving)
    @Synchronized fun retainConnected(plan:RetainedPlan) { retain(plan) }
    @Synchronized fun load(onlyId:String?=null,progress:(Int,Int)->Unit={_,_->},repairProgress:(Int,Int)->Unit={_,_->}):List<StatisticsSource> {
        val sources=mutableListOf<StatisticsSource>()
        val ids=prefs.all.keys.filter { onlyId==null || it==onlyId }
        val counts=ids.associateWith { runCatching { savedTabs(it).size }.getOrDefault(0) }
        val total=counts.values.sum()
        var completed=0
        progress(0,total)
        for(id in ids) {
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            try {
                check(SpreadsheetLink.parse(id)==id)
                val cached=loaded[id]
                if(cached!=null) sources.add(cached)
                else {
                    val plan=retained(id,repairProgress)
                    val built=source(plan,progress={ n,_->progress(completed+n,total) })
                    loaded[id]=built;sources.add(built)
                }
            } catch(e:InterruptedException) { throw e } catch(_:Exception) { /* isolate malformed source */ }
            completed+=counts[id] ?: 0
            progress(completed,total)
        }
        return sources.sortedBy { it.title.lowercase() }
    }
    /** Already computed on import or the first source load. No I/O. */
    fun review(source:StatisticsSource):ArchiveState =
        ArchiveState(source.id,source.blocks.associateBy { it.tab.id },source.tabs.map { it.id }.toSet()-source.blocks.map { it.tab.id }.toSet(),source.total)
}
