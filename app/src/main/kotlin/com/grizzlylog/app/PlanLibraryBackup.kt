package com.grizzlylog.app

import android.content.Context
import android.content.SharedPreferences
import com.grizzlylog.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

/** Portable additive backup. V3 ZIP contains a bounded JSON manifest and
 * exact original/working XLSX files; old v1/v2 JSON imports remain supported.
 * Never exports credentials, write-ownership journals or external video files. */
class PlanLibraryBackup(private val context:Context,private val settings:SharedPreferences) {
    private val cache=PlanCache(context)
    private val archive=BlockArchive(context)
    private val library=StatisticsArchive(context)
    private val local=LocalTraining(context)
    private val workbooks=WorkbookStore(context)
    private val visibility=context.getSharedPreferences("plan_visibility_v1",Context.MODE_PRIVATE)
    private val statsUi=HelpNoticePreferences.statistics(context)
    private fun prefs(name:String)=context.getSharedPreferences(name,Context.MODE_PRIVATE)
    companion object {
        const val MAX_BYTES=48_000_000
        private const val MAX_ARCHIVE=160_000_000L
        private const val V2="grizzlylog-full-v2"
        private const val V3="grizzlylog-full-v3"
        private const val V4="grizzlylog-full-v4"
        private val hash=Regex("[0-9a-f]{64}")
        private val planKey=Regex("plan_[0-9a-f]{64}_(seen|unread|manual_block)")
        private val workbookPath=Regex("workbooks/[0-9a-f]{64}/(original|edited|latest|legacy)\\.xlsx")
    }
    private fun array(a:JSONArray)= (0 until a.length()).map { a.getJSONObject(it) }
    private fun ids(a:JSONArray):Set<String> = (0 until a.length()).map { a.getString(it) }.toSet()
    private fun records(active:CachedPlan?,title:String):Map<String,RetainedPlan> {
        val records=library.retainedPlans().associateBy { it.id }.toMutableMap()
        if(active!=null) records[active.sheet]=library.connectedSnapshot(active,archive,title)
        return records
    }
    private fun localMetadata():JSONObject {
        val history=JSONObject()
        for((k,v) in prefs("history_observations_v1").all) if(hash.matches(k) && v is String) history.put(k,v)
        val ignored=JSONObject()
        for((k,v) in prefs("import-review").all) if(hash.matches(k) && v is Set<*>)
            ignored.put(k,JSONArray(v.filterIsInstance<String>()))
        val tours=JSONObject()
        for((k,v) in prefs("guided-tours").all) if(v is Boolean) tours.put(k,v)
        val plans=JSONObject()
        for((k,v) in settings.all) if(planKey.matches(k)) {
            if(v is String) plans.put(k,v)
            else if(v is Set<*>) plans.put(k,JSONArray(v.filterIsInstance<String>()))
        }
        return JSONObject().put("history",history).put("ignored",ignored).put("tours",tours).put("plans",plans)
            .put("diagnosticCapacity",prefs("diagnostics").getInt("capacity_mib",1).coerceIn(1,8))
    }
    private fun manifest(records:Map<String,RetainedPlan>,active:CachedPlan?,fileIds:List<String>,progress:(OperationProgress)->Unit):JSONObject {
        val config=JSONObject()
        for(key in listOf("rest_enabled","rest_asked","custom_tabs","auto_sync_paused")) {
            if(settings.contains(key)) config.put(key,settings.getBoolean(key,false))
        }
        config.put("coverage_suppressed",statsUi.getBoolean(HelpNoticePreferences.COVERAGE_SUPPRESSED,false))
        val training=local.export();require(training.length<=12_000_000)
        val totalBlocks=records.values.sumOf { it.snapshots.size }
        var done=0
        progress(OperationProgress(R.string.progress_backup_snapshots,0,totalBlocks))
        val sources=records.values.map { p->JSONObject().put("id",p.id).put("title",p.title).put("total",p.total)
            .put("enabled",!visibility.getBoolean(p.id,false)).put("snapshots",JSONArray(p.snapshots.map { snapshot->
                cache.encode(snapshot).also { progress(OperationProgress(R.string.progress_backup_snapshots,++done,totalBlocks)) }
            })) }
        return JSONObject().put("format",V4).put("canonicalSnapshots",true).put("training",JSONObject(training)).put("settings",config)
            .put("active",active?.sheet ?: JSONObject.NULL).put("activeTab",active?.tab?.id ?: JSONObject.NULL)
            .put("workbooks",JSONArray(fileIds)).put("googleOriginals",JSONArray(fileIds.filter { workbooks.hasGoogle(it) })).put("localMetadata",localMetadata())
            .put("sources",JSONArray(sources))
            .put("excludedPlanScopes",JSONArray(visibility.all.filter { (id,value)->value==true && id !in records && SpreadsheetLink.parse(id)==id }.keys.toList()))
    }
    fun exportZip(output:OutputStream,active:CachedPlan?,title:String,progress:(OperationProgress)->Unit={}) {
        progress(OperationProgress(R.string.progress_backup_prepare))
        val records=records(active,title)
        require(records.size<=100)
        val fileIds=records.keys.filter { workbooks.has(it) }
        val manifest=manifest(records,active,fileIds,progress).toString().toByteArray(Charsets.UTF_8)
        require(manifest.size<=MAX_BYTES)
        var total=0L
        var done=0
        val count=1+fileIds.sumOf(workbooks::backupEntryCount)
        progress(OperationProgress(R.string.progress_backup_write,0,count))
        ZipOutputStream(output).use { zip->
            fun add(path:String,bytes:ByteArray) {
                total+=bytes.size;require(total<=MAX_ARCHIVE)
                zip.putNextEntry(ZipEntry(path));zip.write(bytes);zip.closeEntry()
                progress(OperationProgress(R.string.progress_backup_write,++done,count))
            }
            add("manifest.json",manifest)
            for(id in fileIds) {
                val files=requireNotNull(workbooks.files(id))
                val prefix="workbooks/"+PlanParser.digest(id)+"/"
                add(prefix+"original.xlsx",files.original)
                files.edited?.let { add(prefix+"edited.xlsx",it) }
                files.latest?.let { add(prefix+"latest.xlsx",it) }
                files.legacy?.let { add(prefix+"legacy.xlsx",it) }
            }
            // Exact saved exports are already included above. Never manufacture
            // an original for a connected plan that has not been exported yet.
        }
    }
    private fun readLimited(input:InputStream,max:Int):ByteArray {
        val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
        while(true) { val n=input.read(buffer);if(n<0) break;require(out.size()+n<=max);out.write(buffer,0,n) }
        return out.toByteArray()
    }
    fun restoreFrom(input:InputStream,allowConnect:Boolean,progress:(OperationProgress)->Unit={}):Int {
        progress(OperationProgress(R.string.progress_backup_restore))
        val buffered=BufferedInputStream(input)
        buffered.mark(4);val a=buffered.read();val b=buffered.read();buffered.reset()
        if(a!=80 || b!=75) return restore(readLimited(buffered,MAX_BYTES).toString(Charsets.UTF_8),allowConnect)
        // Stage only validated, fixed-shape entry names; never extract to an
        // arbitrary path or replace app files before validation.
        val temp=File(context.cacheDir,"restore-"+java.util.UUID.randomUUID()).apply { check(mkdirs()) }
        val staged=mutableMapOf<String,File>();var total=0L
        try {
            ZipInputStream(buffered).use { zip->
                var count=0
                while(true) {
                    val entry=zip.nextEntry ?: break
                    val path=entry.name
                    require(++count<=402 && !entry.isDirectory && path !in staged &&
                        (path=="manifest.json" || path=="active-snapshot.xlsx" || workbookPath.matches(path)))
                    val max=if(path=="manifest.json") MAX_BYTES else XlsxWorkbook.MAX_FILE
                    val file=File(temp,count.toString())
                    file.outputStream().use { out->
                        val buffer=ByteArray(8192);var written=0
                        while(true) { val n=zip.read(buffer);if(n<0) break;written+=n;total+=n
                            require(written<=max && total<=MAX_ARCHIVE);out.write(buffer,0,n) }
                    }
                    staged[path]=file;zip.closeEntry()
                }
            }
            val root=JSONObject(requireNotNull(staged["manifest.json"]).readText(Charsets.UTF_8))
            val format=root.getString("format");require(format==V3 || format==V4)
            val fileIds=ids(root.getJSONArray("workbooks"));require(fileIds.size<=100)
            val googleIds=if(format==V4) ids(root.getJSONArray("googleOriginals")) else emptySet()
            require(googleIds.all { it in fileIds && !WorkbookStore.isNative(it) })
            val paths=mutableSetOf("manifest.json")
            if("active-snapshot.xlsx" in staged) { XlsxWorkbook.read(staged.getValue("active-snapshot.xlsx").readBytes());paths.add("active-snapshot.xlsx") }
            var validated=0
            progress(OperationProgress(R.string.progress_backup_validate,0,fileIds.size))
            for(id in fileIds) {
                require(SpreadsheetLink.parse(id)==id)
                val prefix="workbooks/"+PlanParser.digest(id)+"/"
                val original=requireNotNull(staged[prefix+"original.xlsx"]).readBytes()
                XlsxWorkbook.read(original)
                if(WorkbookStore.isNative(id)) require(WorkbookStore.nativeId(original)==id)
                paths.add(prefix+"original.xlsx")
                staged[prefix+"edited.xlsx"]?.let { XlsxWorkbook.read(it.readBytes());paths.add(prefix+"edited.xlsx") }
                if(id in googleIds) for(name in listOf("latest.xlsx","legacy.xlsx")) {
                    staged[prefix+name]?.let { XlsxWorkbook.read(it.readBytes());paths.add(prefix+name) }
                }
                progress(OperationProgress(R.string.progress_backup_validate,++validated,fileIds.size))
            }
            require(staged.keys==paths)
            return restoreRoot(root,allowConnect,fileIds,progress) { id->
                val prefix="workbooks/"+PlanParser.digest(id)+"/"
                WorkbookFiles(staged.getValue(prefix+"original.xlsx").readBytes(),staged[prefix+"edited.xlsx"]?.readBytes(),
                    id in googleIds,staged[prefix+"latest.xlsx"]?.readBytes(),staged[prefix+"legacy.xlsx"]?.readBytes())
            }
        } finally { temp.deleteRecursively() }
    }
    fun restore(raw:String,allowConnect:Boolean):Int {
        require(raw.toByteArray(Charsets.UTF_8).size<=MAX_BYTES)
        val root=JSONObject(raw)
        if(root.getString("format")=="grizzlylog-v1") return local.restore(raw)
        require(root.getString("format")==V2)
        return restoreRoot(root,allowConnect,emptySet()) { error("No workbook") }
    }
    private fun validateMetadata(root:JSONObject?):JSONObject? {
        if(root==null) return null
        fun entries(key:String,max:Int,block:(String,Any)->Unit) {
            val obj=root.optJSONObject(key) ?: return
            require(obj.length()<=max)
            for(k in obj.keys()) block(k,obj.get(k))
        }
        entries("history",100000) { k,v->
            require(hash.matches(k) && v is String && v.length<=10000)
            require(JSONObject(v).getString("name").length<=1000)
        }
        entries("ignored",100) { k,v->require(hash.matches(k) && v is JSONArray && v.length()<=100000 && ids(v).all(hash::matches)) }
        entries("tours",1000) { k,v->require(k.length in 1..200 && v is Boolean) }
        entries("plans",1000) { k,v->
            require(planKey.matches(k))
            if(k.endsWith("_manual_block")) require(v is String && v.toIntOrNull()!=null)
            else require(v is JSONArray && v.length()<=1000 && ids(v).all { it.toIntOrNull()!=null })
        }
        return root
    }
    private fun mergeMetadata(meta:JSONObject?) {
        if(meta==null) return
        for((key,name) in listOf("history" to "history_observations_v1","ignored" to "import-review","tours" to "guided-tours","plans" to "")) {
            val obj=meta.optJSONObject(key) ?: continue
            val target=if(name.isEmpty()) settings else prefs(name)
            val edit=target.edit()
            for(k in obj.keys()) if(!target.contains(k)) when(val value=obj.get(k)) {
                is String->edit.putString(k,value)
                is Boolean->edit.putBoolean(k,value)
                is JSONArray->edit.putStringSet(k,ids(value))
            }
            check(edit.commit())
        }
        if(!prefs("diagnostics").contains("capacity_mib"))
            check(prefs("diagnostics").edit().putInt("capacity_mib",meta.optInt("diagnosticCapacity",1).let { if(it==8)8 else 1 }).commit())
    }
    /** Validate all records first. Restore adds missing IDs/blocks/files; no
     * existing local data, connection, edited workbook or remote sheet is replaced. */
    private fun restoreRoot(root:JSONObject,allowConnect:Boolean,fileIds:Set<String>,progress:(OperationProgress)->Unit={},files:(String)->WorkbookFiles):Int {
        val training=root.getJSONObject("training");require(training.getString("format")=="grizzlylog-v1")
        val workouts=training.getJSONArray("sessions");require(workouts.length()<=5000)
        val sessions=array(workouts).map { LocalSession.read(it) };require(sessions.map { it.id }.distinct().size==sessions.size)
        if(training.has("competitions")) CompetitionStore.decode(training.getJSONArray("competitions"))
        val sourceArray=root.getJSONArray("sources");require(sourceArray.length()<=100)
        val sourceObjects=array(sourceArray)
        val records=sourceObjects.map { s->
            val id=s.getString("id");val title=s.getString("title");val total=s.getInt("total")
            require(SpreadsheetLink.parse(id)==id && title.isNotBlank() && title.length<=200 && total in 0..500)
            val a=s.getJSONArray("snapshots");require(a.length()<=total)
            val plans=array(a).map { o->
                val p=cache.decode(o)
                require(p.sheet==id && p.tab.id>=0 && p.tab.name.length in 1..200 &&
                    p.tabs.size<=500 && p.data.grid.rows.size<=20000 && p.data.grid.width<=1000 &&
                    p.tabs.any { it==p.tab })
                p
            }
            require(plans.map { it.tab.id }.distinct().size==plans.size)
            RetainedPlan(id,title,total,plans)
        }
        require(records.map { it.id }.distinct().size==records.size && fileIds.all { id->records.any { it.id==id } })
        require(records.filter { WorkbookStore.isNative(it.id) }.all { it.id in fileIds || workbooks.has(it.id) })
        val active=root.optString("active").takeIf { !root.isNull("active") && it.isNotBlank() }
        val selected=if(active!=null) {
            require(!WorkbookStore.isNative(active))
            val record=records.single { it.id==active }
            record.snapshots.single { it.tab.id==root.getInt("activeTab") }
        } else null
        val config=root.getJSONObject("settings")
        for(key in listOf("rest_enabled","rest_asked","custom_tabs","coverage_suppressed"))
            if(config.has(key)) require(config.get(key) is Boolean)
        require(training.toString().length<=12_000_000)
        val meta=validateMetadata(root.optJSONObject("localMetadata"))
        // Non-destructive multi-store merge; a failed I/O can leave additional
        // restored files, but no existing data is removed or overwritten.
        var done=0
        val total=fileIds.size+records.size+1
        progress(OperationProgress(R.string.progress_backup_merge,0,total))
        for(id in fileIds) {
            workbooks.restore(id,files(id),alreadyValidated=true)
            progress(OperationProgress(R.string.progress_backup_merge,++done,total))
        }
        for(record in records) {
            library.retain(record,preferExisting=true,canonicalInput=root.optBoolean("canonicalSnapshots",false))
            progress(OperationProgress(R.string.progress_backup_merge,++done,total))
        }
        val count=local.restore(training.toString())
        mergeMetadata(meta)
        val ve=visibility.edit()
        // Visibility for independently retained workouts from explicitly
        // removed plans survives full backup/restore without restoring the plan.
        val exclusions=root.optJSONArray("excludedPlanScopes")
        if(exclusions!=null) {
            for(i in 0 until minOf(exclusions.length(),10000)) {
                val id=exclusions.optString(i)
                if(SpreadsheetLink.parse(id)==id && id !in records.map { it.id } && !visibility.contains(id)) ve.putBoolean(id,true)
            }
        }
        for(s in sourceObjects) if(!visibility.contains(s.getString("id")))
            ve.putBoolean(s.getString("id"),!s.optBoolean("enabled",true))
        check(ve.commit())
        val edit=settings.edit()
        for(key in listOf("rest_enabled","rest_asked","custom_tabs"))
            if(config.has(key)) edit.putBoolean(key,config.getBoolean(key))
        if(config.has("coverage_suppressed")) check(statsUi.edit().putBoolean(HelpNoticePreferences.COVERAGE_SUPPRESSED,config.getBoolean("coverage_suppressed")).commit())
        edit.putBoolean("auto_sync_paused",true)
        if(allowConnect && selected!=null) {
            val record=records.single { it.id==selected.sheet }
            for(p in record.snapshots) archive.save(p)
            cache.save(selected)
            edit.putString("sheet_link","https://docs.google.com/spreadsheets/d/"+selected.sheet+"/edit")
            edit.putString("connected_title",record.title)
        }
        check(edit.commit())
        progress(OperationProgress(R.string.progress_backup_merge,total,total))
        return count
    }
}
