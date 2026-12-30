package com.grizzlylog.app

import android.os.Bundle
import android.os.Build
import android.Manifest
import android.content.SharedPreferences
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.grizzlylog.core.*
import java.util.concurrent.Executors
import java.security.MessageDigest

class MainActivity : ComponentActivity() {
    private val local by lazy { LocalTraining(this) }
    private val cache by lazy { PlanCache(this) }
    private val projectionCache by lazy { ProjectionCache(this) }
    private val competitionStore by lazy { CompetitionStore(this) }
    private var calendarMeets by mutableStateOf<List<Competition>?>(null)
    private var calendarBusy by mutableStateOf(false)
    private var calendarLoadFailed by mutableStateOf(false)
    private fun loadCompetitions() {
        if(calendarBusy || calendarMeets!=null || isDestroyed) return
        calendarBusy=true;calendarLoadFailed=false
        sessionExecutor.execute {
            val result=runCatching { competitionStore.all() }
            runOnUiThread { if(!isDestroyed) {
                calendarBusy=false
                result.onSuccess { calendarMeets=it }.onFailure { calendarLoadFailed=true;diagnostics.event("calendar_load_failed") }
            } }
        }
    }
    private fun mutateCompetition(action:()->List<Competition>,onResult:(Boolean)->Unit) {
        if(calendarBusy || calendarMeets==null || isDestroyed) { onResult(false);return }
        calendarBusy=true
        sessionExecutor.execute {
            val result=runCatching(action)
            runOnUiThread { if(!isDestroyed) {
                calendarBusy=false
                result.onSuccess { calendarMeets=it;diagnostics.event("calendar_saved");onResult(true) }
                    .onFailure { diagnostics.event("calendar_save_failed");toast(R.string.local_save_error);onResult(false) }
            } }
        }
    }
    private var sessions by mutableStateOf<List<LocalSession>>(emptyList())
    private var screen by mutableIntStateOf(1)
    private var appIntroOpen by mutableStateOf(false)
    private var appIntroInitial=false
    private fun canOpenAppIntro():Boolean=cacheReady && !workoutOpen && sessions.none { it.timing.running } &&
        !saving && !actionsBlocked && !busy && !autoWriting && pendingWrite==null && trimTarget==null &&
        !statisticsImporting && !statisticsLoading && !detachedReviewLoading && !archiveState.syncing &&
        requestedWorkout==null
    private fun openAppIntro(initial:Boolean=false) {
        if(!canOpenAppIntro()) return
        appIntroInitial=initial;appIntroOpen=true
    }
    private fun closeAppIntro(connect:Boolean) {
        TourPreferences.finish(this,AppIntroPolicy.DESTINATION,AppIntroPolicy.VERSION)
        appIntroOpen=false
        if(appIntroInitial || connect) { screen=0;detailContext=null;workoutOpen=false }
        appIntroInitial=false
        if(connect) openPlanLibraryFromPlan()
    }
    private var connectedTitle by mutableStateOf("")
    private var backupBusy by mutableStateOf(false)
    private var backupExporting by mutableStateOf(false)
    private var backupProgress by mutableStateOf<OperationProgress?>(null)
    private var switchProgress by mutableStateOf<OperationProgress?>(null)
    private var statisticsOperation by mutableStateOf<OperationProgress?>(null)
    private var archiveProgress by mutableStateOf<OperationProgress?>(null)
    private fun longOperation():OperationProgress? = backupProgress ?: switchProgress ?: statisticsOperation ?:
        archiveProgress?.takeIf { archiveState.syncing }
    private fun backupStep(step:OperationProgress) = runOnUiThread { if(!isDestroyed && backupBusy) backupProgress=step }
    private fun statsStep(generation:Long,step:OperationProgress) = runOnUiThread {
        if(!isDestroyed && statisticsGeneration==generation && (statisticsImporting || statisticsLoading)) statisticsOperation=step
    }
    private val planVisibility by lazy { getSharedPreferences("plan_visibility_v1",MODE_PRIVATE) }
    private var hiddenPlans by mutableStateOf<Set<String>>(emptySet())
    private fun loadVisibility() { hiddenPlans=planVisibility.all.filterValues { it==true }.keys.toSet() }
    private fun setPlanVisible(id:String,visible:Boolean) {
        if(id==sheetId || backupBusy) return
        if(planVisibility.edit().putBoolean(id,!visible).commit()) loadVisibility()
        else toast(R.string.local_save_error)
    }
    private fun removeArchivedPlan(source:StatisticsSource) {
        val id=source.id
        val active=sheetId
        val configured=SpreadsheetLink.parse(link)
        if(!backupAllowed || !PlanLibraryPolicy.canRemove(id,active,configured,statisticsSources.any { it.id==id })) return
        // Preserve independent sessions but exclude the removed source's scope
        // from statistics/history/calendar, just like hiding an archived plan.
        val wasHidden=id in hiddenPlans
        if(!planVisibility.edit().putBoolean(id,true).commit()) { toast(R.string.local_save_error);return }
        loadVisibility()
        statisticsImporting=true;statisticsOperation=OperationProgress(R.string.progress_remove_plan)
        val generation=++statisticsGeneration
        statisticsJob=statisticsExecutor.submit {
            val result=runCatching { statisticsArchive.remove(id,active,configured) }
            val removed=!statisticsArchive.contains(id)
            runOnUiThread {
                if(isDestroyed || generation!=statisticsGeneration) return@runOnUiThread
                statisticsImporting=false;statisticsOperation=null
                if(removed) {
                    statisticsSources=statisticsSources.filterNot { it.id==id }
                    if(detachedReview?.sheet==id) closeDetachedReview()
                    diagnostics.event("archive_removed")
                    toast(if(result.getOrDefault(false)) R.string.plan_removed else R.string.plan_remove_cleanup)
                } else {
                    if(!wasHidden) planVisibility.edit().remove(id).commit()
                    loadVisibility()
                    diagnostics.event("archive_remove_failed")
                    toast(R.string.plan_remove_failed)
                }
                scheduleAutoSync()
            }
        }
    }
    private fun activeSnapshot():CachedPlan? {
        val sid=sheetId ?: return null;val tab=chosen ?: return null;val grid=imported ?: return null
        return CachedPlan(sid,tab,tabs,grid,historicalNames,selectedFetchedAt)
    }
    private val backupAllowed:Boolean get()=cacheReady && !backupBusy && !busy && !autoWriting && !saving &&
        !archiveState.syncing && !statisticsImporting && !statisticsLoading && !detachedReviewLoading && !calendarBusy &&
        pendingWrite==null && !workoutOpen && sessions.none { it.timing.running }
    private var statsCoverageRequest by mutableLongStateOf(0L)
    private var settingsSection by mutableStateOf(SettingsSection.ROOT)
    private var plansOpenedFromPlan by mutableStateOf(false)
    private fun openPlanLibraryFromPlan() {
        plansOpenedFromPlan=true;settingsSection=SettingsSection.ARCHIVES;settings=true
    }
    private var detailContext by mutableStateOf<String?>(null)
    private var blockPicker by mutableStateOf(false)
    private var manualBlockId:Int?=null
    private var newBlocks by mutableStateOf<Set<Int>>(emptySet())
    private var cacheReady=false
    private var resumed=false
    private var lastAttempt=0L
    private var deferredRefresh=false
    private val refreshIntervalMs=300_000L
    private val refreshHandler=Handler(Looper.getMainLooper())
    private val refreshTick=object:Runnable {
        override fun run() {
            if(resumed) {
                refresh()
                refreshHandler.postDelayed(this,refreshIntervalMs)
            }
        }
    }
    private data class RefreshRequest(val url:String,val id:String,val interactive:Boolean,val target:Int?,val freeze:Boolean,val driveExport:Boolean=false,
        val manualExport:ByteArray?=null)
    private data class SwitchRecovery(val url:String,val oldId:String,val message:Int)
    private var switchRecovery by mutableStateOf<SwitchRecovery?>(null)
    private var manualSwitchTarget:SwitchRecovery?=null
    private val outgoingXlsx=registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri->
        val recovery=manualSwitchTarget;manualSwitchTarget=null
        if(uri!=null && recovery!=null && sheetId==recovery.oldId && backupAllowed) {
            backupBusy=true
            executor.execute {
                val loaded=runCatching {
                    val bytes=contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(XlsxWorkbook.MAX_FILE+1) }
                    require(bytes.size in 1..XlsxWorkbook.MAX_FILE)
                    XlsxWorkbook.read(bytes);bytes
                }
                runOnUiThread {
                    if(isDestroyed) return@runOnUiThread
                    backupBusy=false
                    loaded.onSuccess { bytes->
                        if(sheetId==recovery.oldId && switchRecovery==recovery && backupAllowed) {
                            refresh(recovery.url,true,manualExport=bytes)
                        } else toast(R.string.plan_library_busy)
                    }.onFailure { toast(R.string.xlsx_error);diagnostics.event("plan_switch_manual_invalid") }
                }
            }
        } else if(uri!=null) toast(R.string.plan_library_busy)
    }
    private fun openOutgoingDownload(recovery:SwitchRecovery) {
        if(sheetId!=recovery.oldId) return
        val url="https://docs.google.com/spreadsheets/d/"+recovery.oldId+"/export?format=xlsx"
        runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }
            .onFailure { toast(R.string.network_error) }
    }
    private fun chooseOutgoingWorkbook(recovery:SwitchRecovery) {
        if(!backupAllowed || sheetId!=recovery.oldId) { toast(R.string.plan_library_busy);return }
        manualSwitchTarget=recovery
        runCatching { outgoingXlsx.launch(arrayOf(DriveWorkbookExport.MIME,"application/octet-stream")) }
            .onFailure { manualSwitchTarget=null;toast(R.string.xlsx_error) }
    }
    private var autoPaused by mutableStateOf(false)
    private var autoWriting by mutableStateOf(false)
    private data class SyncWarning(val sheet:String,val tab:SheetTab,val label:String,val issue:SyncIssue)
    private var syncWarnings by mutableStateOf<List<SyncWarning>>(emptyList())
    private fun warning(sheet:String,tab:SheetTab,plan:PlannedDay,issue:SyncIssue)=
        SyncWarning(sheet,tab,listOf(tab.name,plan.week.label,plan.day.title,issue.exercise).filter { it.isNotBlank() }.joinToString(" · "),issue)
    private var autoStatus by mutableStateOf<Int?>(null)
    private var autoFailures=0
    private var autoRetryAt=0L
    private var autoDirtySince=0L
    private var writeRevision=0L
    private var cleanRevision=-1L
    private var cleanGrid:ImportedGrid?=null
    private var cleanTab:Int?=null
    private var cleanSheet:String?=null
    private var cleanStatus=R.string.auto_sync_idle
    private val syncLedger by lazy { AutoSyncLedger(this) }
    private val autoEnabled:Boolean get()=sheetId!=null && !autoPaused
    private data class AutoJob(val sheet:String,val tab:SheetTab,val session:LocalSession,val plan:PlannedDay,
        val cached:ImportedGrid,val batch:SyncPlan,val tabs:List<SheetTab>,val stamp:Long)
    private var autoJob:AutoJob?=null
    private val autoTask=Runnable { runAutoSync() }
    private var autoDeferred by mutableStateOf(false)
    private var autoAuthRequired=false
    private var autoNetworkCallback:ConnectivityManager.NetworkCallback?=null
    private var autoNetworkReady=false

    private fun validatedOnline():Boolean {
        val cm=getSystemService(ConnectivityManager::class.java) ?: return false
        val caps=cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
    private fun observeAutoNetwork() {
        if(!resumed || !autoEnabled || autoNetworkCallback!=null) return
        val cm=getSystemService(ConnectivityManager::class.java) ?: return
        autoNetworkReady=validatedOnline()
        val callback=object:ConnectivityManager.NetworkCallback() {
            private fun changed() {
                refreshHandler.post {
                    if(isDestroyed || !resumed || !autoEnabled || autoNetworkCallback!==this) return@post
                    val ready=validatedOnline()
                    val recovered=ready && !autoNetworkReady
                    autoNetworkReady=ready
                    if(!ready && autoStatus==R.string.auto_sync_wait) {
                        refreshHandler.removeCallbacks(autoTask)
                        autoStatus=R.string.auto_sync_offline
                    }
                    if(recovered && !autoWriting &&
                        autoStatus in setOf(R.string.auto_sync_offline,R.string.auto_sync_wait,R.string.auto_sync_pending)) {
                        diagnostics.event("auto_sync_network_recovered")
                        scheduleAutoSync(flush=true)
                    }
                }
            }
            override fun onAvailable(network:Network) { changed() }
            override fun onCapabilitiesChanged(network:Network,networkCapabilities:NetworkCapabilities) { changed() }
            override fun onLost(network:Network) { changed() }
        }
        autoNetworkCallback=callback
        runCatching { cm.registerDefaultNetworkCallback(callback) }.onFailure {
            autoNetworkCallback=null;diagnostics.event("auto_sync_network_observer_failed")
        }
    }
    private fun stopAutoNetwork() {
        val callback=autoNetworkCallback ?: return
        autoNetworkCallback=null
        runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) }
    }
    /** One-shot backoff only for a known pending batch; no repeating idle scan. */
    private fun scheduleAutoRetry() {
        refreshHandler.removeCallbacks(autoTask)
        if(!resumed || !autoEnabled || autoAuthRequired) return
        if(!validatedOnline()) { autoStatus=R.string.auto_sync_offline;return }
        refreshHandler.postDelayed(autoTask,(autoRetryAt-SystemClock.elapsedRealtime()).coerceAtLeast(0L))
    }
    private val autoAuthLauncher=registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result->
        if(autoJob!=null) {
            val value=if(result.resultCode==RESULT_OK && result.data!=null)
                runCatching { Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(result.data!!).accessToken }.getOrNull()
                else null
            if(value.isNullOrBlank()) autoAuthFailed() else autoAuthorized(value)
        }
    }
    private fun autoAuthFailed(transient:Boolean=false) {
        autoJob=null;autoWriting=false
        if(transient) {
            diagnostics.event("auto_sync_auth_transient")
            autoFailures++;autoRetryAt=SystemClock.elapsedRealtime()+AutoSyncSchedule.retryDelay(autoFailures)
            autoStatus=R.string.auto_sync_wait;autoDirtySince=0;autoDeferred=false
            scheduleAutoRetry()
            return
        }
        autoStatus=R.string.auto_sync_auth
        autoAuthRequired=true;autoDirtySince=0;autoDeferred=false
        refreshHandler.removeCallbacks(autoTask)
        diagnostics.event("auto_sync_auth_needed")
    }
    private fun setAutoEnabled(enabled:Boolean) {
        if(autoWriting) return
        if(!getPreferences(MODE_PRIVATE).edit().putBoolean("auto_sync_paused",!enabled).commit()) {
            toast(R.string.local_save_error);return
        }
        autoPaused=!enabled;autoFailures=0;autoRetryAt=0;autoDirtySince=0;autoAuthRequired=false;autoDeferred=false
        cleanGrid=null
        refreshHandler.removeCallbacks(autoTask)
        if(enabled) observeAutoNetwork() else stopAutoNetwork()
        autoStatus=if(enabled) R.string.auto_sync_pending else null
        diagnostics.event(if(enabled) "auto_sync_enabled" else "auto_sync_disabled")
        if(enabled) runAutoSync(interactive=true)
    }
    private fun scheduleAutoSync(flush:Boolean=false) {
        if(backupBusy || !autoEnabled || isDestroyed || autoAuthRequired) return
        val now=SystemClock.elapsedRealtime()
        if(autoDirtySince==0L) autoDirtySince=now
        if(autoWriting) return // the completed batch drains newer durable changes
        if(now<autoRetryAt) { scheduleAutoRetry();return }
        autoStatus=R.string.auto_sync_pending
        refreshHandler.removeCallbacks(autoTask)
        val wait=AutoSyncSchedule.delay(autoDirtySince,now,flush)
        if(wait==0L) runAutoSync()
        else if(resumed) refreshHandler.postDelayed(autoTask,wait)
    }
    private fun retryAutoSync() {
        if(!autoEnabled || autoWriting || actionsBlocked || saving) return
        val sid=sheetId ?: return;val tab=chosen ?: return
        val rows=autoSessions(sid,tab)
        // User explicitly inspected Sheets/refreshed. Never automatically clear uncertain attempts.
        try { rows.forEach { (s,_)->syncLedger.retry(sid,tab.id,s) } }
        catch(_:Exception) { toast(R.string.local_save_error);return }
        autoRetryAt=0;autoFailures=0;autoDirtySince=0;cleanGrid=null
        runAutoSync(interactive=true)
    }
    private fun autoSessions(sid:String,tab:SheetTab):List<Pair<LocalSession,PlannedDay>> {
        val data=imported ?: return emptyList()
        val plans=projection?.days.orEmpty().map { it.second }
        val scope=PlanParser.digest(sid)
        val candidates=sessions.filter { it.sheetScope==scope && (it.sets.isNotEmpty() || it.checkedItems.isNotEmpty() || it.personalNotes.isNotEmpty() || (it.finished && it.rpe.isNotBlank())) }.groupBy { it.context }
        return plans.mapNotNull { p->
            if(p.week.legacy || p.week.publication!=Publication.AVAILABLE) return@mapNotNull null
            val ctx=LocalSession.context(sid,tab.id,p)
            val s=candidates[ctx]?.singleOrNull { it.planFingerprint==p.fingerprint } ?: return@mapNotNull null
            // Use raw source identity, not a historical display-name substitution.
            val raw=PlanParser.day(data.grid,p.day,p.week,data.redCells)
            if(raw.fingerprint!=s.planFingerprint) null else s to raw
        }.sortedWith(compareByDescending<Pair<LocalSession,PlannedDay>> { it.first.timing.running }.thenByDescending { it.first.changed })
    }
    private var restoringTarget=false
    private fun restoreFinishedTarget(sid:String,tab:SheetTab,data:ImportedGrid,s:LocalSession) {
        if(restoringTarget || !s.finished || s.reopenedKeys.isNotEmpty() ||
            sessions.count { it.context==s.context && it.sheetScope==s.sheetScope }!=1) return
        val projected=projection?.days.orEmpty().map { it.second }.singleOrNull {
            LocalSession.context(sid,tab.id,it)==s.context
        } ?: return
        val p=PlanParser.day(data.grid,projected.day,projected.week,data.redCells)
        if(p.fingerprint!=projected.fingerprint) return
        val state=syncLedger.state(sid,tab.id,s)
        if(state.blocked || state.inFlight || state.owned.any { (pos,value)->data.grid.cell(pos.first,pos.second)!=value }) return
        val row=FixedWeightActualWrite.restoredTarget(p,data.grid,s.planFingerprint,state.owned) ?: return
        val group=p.exercises.singleOrNull { it.row==row } ?: return
        val actuals=p.exercises.flatMap { e->e.sets.mapNotNull { set->
            val k=WorkoutChecklist.key(e,set)
            s.sets[k]?.takeIf { it.name==e.name && it.number==set.index && it.total==e.sets.size }?.let { k to it.actual }
        } }.toMap()
        if(actuals.keys!=s.sets.keys || group.sets.any { WorkoutChecklist.key(group,it) !in actuals }) return
        val adjusted=s.withVerifiedFingerprint(listOf(s.planFingerprint,p.fingerprint))
        if(adjusted.personalNotes.values.any { it.writeBaseline==null && it.text.isNotBlank() }) return
        val notes=adjusted.personalNotes.mapNotNull { (k,n)->n.writeBaseline?.let { k to (n.text to it) } }.toMap()
        val dry=AutoWritePlan.build(p,data.grid,actuals,s.checkedItems-s.sets.keys,emptySet(),notes,state.owned,
            sessionRpe=PlanParser.decimal(s.rpe))
        if(dry.conflicts!=0 || dry.changes.isNotEmpty()) return
        restoringTarget=true
        sessionExecutor.execute {
            val accepted=runCatching { syncLedger.acceptRestoredTarget(sid,tab.id,s,state,p.fingerprint) }.getOrDefault(false)
            runOnUiThread {
                restoringTarget=false
                if(!isDestroyed && accepted) {
                    diagnostics.event("auto_sync_target_restored")
                    publishSessions(sessions,schedule=false)
                    cleanGrid=null
                    scheduleAutoSync(flush=true)
                }
            }
        }
    }
    private fun runAutoSync(interactive:Boolean=false) {
        if(backupBusy || !autoEnabled || !cacheReady || isDestroyed || autoWriting) return
        if(interactive) autoAuthRequired=false
        if(autoAuthRequired) return
        refreshHandler.removeCallbacks(autoTask)
        if(actionsBlocked || saving) { autoDeferred=true;return }
        autoDeferred=false
        val now=SystemClock.elapsedRealtime()
        if(!interactive && now<autoRetryAt) { scheduleAutoRetry();return }
        val sid=sheetId ?: return;val tab=chosen ?: return;val data=imported ?: return
        if(SpreadsheetLink.parse(link)!=sid) return
        autoDirtySince=0
        // Navigation/lifecycle triggers with an unchanged desired state and cache
        // reuse the previous no-work result, rather than reparsing all days.
        if(!interactive && cleanGrid===data && cleanRevision==writeRevision && cleanTab==tab.id && cleanSheet==sid) {
            autoStatus=cleanStatus;return
        }
        val matched=autoSessions(sid,tab)
        val contexts=projection?.days.orEmpty().map { LocalSession.context(sid,tab.id,it.second) }.toSet()
        val matchedIds=matched.map { it.first.id }.toSet()
        val unmatched=sessions.filter { s->s.sheetScope==PlanParser.digest(sid) && s.context in contexts && s.id !in matchedIds &&
            (s.sets.isNotEmpty() || s.checkedItems.isNotEmpty() || s.personalNotes.isNotEmpty() || (s.finished && s.rpe.isNotBlank())) }
        val warnings=mutableListOf<SyncWarning>()
        val identityConflicts=unmatched.size
        var conflicts=identityConflicts>0
        unmatched.forEach { s->
            restoreFinishedTarget(sid,tab,data,s)
            warnings.add(SyncWarning(sid,tab,listOf(tab.name,s.week,s.day).joinToString(" · "),SyncIssue("identity")))
        }
        if(conflicts) diagnostics.event("auto_sync_plan_session_identity",identityConflicts)
        var job:AutoJob?=null
        for((s,p) in matched) {
            val state=syncLedger.state(sid,tab.id,s)
            if(state.blocked || state.inFlight) { warnings.add(warning(sid,tab,p,SyncIssue("journal")));conflicts=true;diagnostics.event("auto_sync_plan_journal");continue }
            val actuals=p.exercises.flatMap { e->e.sets.mapNotNull { set->
                val k=WorkoutChecklist.key(e,set)
                s.sets[k]?.takeIf { k !in s.reopenedKeys && it.name==e.name && it.number==set.index && it.total==e.sets.size }?.let { k to it.actual }
            } }.toMap()
            if(s.personalNotes.values.any { it.writeBaseline==null && it.text.isNotBlank() }) {
                warnings.add(warning(sid,tab,p,SyncIssue("note")));conflicts=true;diagnostics.event("auto_sync_plan_note_baseline")
            }
            val notes=s.personalNotes.mapNotNull { (k,n)->n.writeBaseline?.let { k to (n.text to it) } }.toMap()
            val batch=AutoWritePlan.build(p,data.grid,actuals,s.checkedItems-s.sets.keys,s.reopenedKeys,notes,state.owned,sessionRpe=s.rpe.takeIf { s.finished }?.let(PlanParser::decimal))
            if(batch.conflicts>0) {
                conflicts=true
                batch.issues.ifEmpty { listOf(SyncIssue("layout")) }.forEach { issue->
                    warnings.add(warning(sid,tab,p,issue))
                    if(issue.reason in setOf("duration","ambiguous","prescription")) diagnostics.event("auto_sync_detail_"+issue.reason)
                }
                batch.reasons.forEach { (reason,count)->diagnostics.event("auto_sync_plan_"+reason,count) }
            }
            if(batch.changes.isNotEmpty()) { job=AutoJob(sid,tab,s,p,data,batch,tabs,selectedFetchedAt);break }
        }
        if(job==null) {
            syncWarnings=warnings.distinct()
            cleanGrid=data;cleanRevision=writeRevision;cleanTab=tab.id;cleanSheet=sid
            cleanStatus=if(conflicts) R.string.auto_sync_conflict else R.string.auto_sync_idle
            autoStatus=cleanStatus;return
        }
        cleanGrid=null
        if(!validatedOnline()) { autoStatus=R.string.auto_sync_offline;return }
        supersedeBackgroundRead();pauseArchiveForWrite()
        val current:AutoJob=job
        autoJob=current;autoWriting=true;autoStatus=R.string.auto_sync_running
        diagnostics.event("auto_sync_requested",current.batch.changes.size)
        val auth=fileAuthorization()
        // Non-Activity-scoped listeners allow a final flush on leaving the screen.
        Identity.getAuthorizationClient(this).authorize(auth).addOnSuccessListener { result->
            runOnUiThread {
                if(isDestroyed || autoJob!==current) return@runOnUiThread
                if(result.hasResolution()) {
                    val p=result.pendingIntent
                    if(interactive && resumed && p!=null) {
                        runCatching { autoAuthLauncher.launch(IntentSenderRequest.Builder(p.intentSender).build()) }.onFailure { autoAuthFailed() }
                    } else autoAuthFailed()
                } else {
                    val value=result.accessToken
                    if(value.isNullOrBlank()) autoAuthFailed() else autoAuthorized(value)
                }
            }
        }.addOnFailureListener { failure-> runOnUiThread {
            if(!isDestroyed && autoJob===current) {
                val code=(failure as? com.google.android.gms.common.api.ApiException)?.statusCode
                if(code!=null) diagnostics.event("auto_sync_auth_status",code)
                else diagnostics.event("auto_sync_auth_other")
                autoAuthFailed(!validatedOnline() || code in setOf(7,8,15))
            }
        } }
    }
    private fun autoAuthorized(value:String) {
        val j=autoJob ?: return
        if(!autoEnabled || sheetId!=j.sheet || chosen!=j.tab || imported!==j.cached) {
            diagnostics.event("auto_sync_auth_context_changed")
            autoAuthFailed();return
        }
        writeExecutor.execute {
            val started=SystemClock.elapsedRealtime()
            val first=j.batch.changes.first()
            val p=j.plan
            val candidate=ActualWriteCandidate(p.fingerprint,p.day.headerRow,p.week.startColumn,first.cell.row,
                first.cell.row,first.cell.column,"",emptyList(),first.after)
            val req=TestWriteRequest(j.sheet,j.tab,candidate,j.session.id,emptyMap(),p.day.title,p.week.label)
            val test=SheetWriteTest(value) { code,ms->diagnostics.event(code,ms) }
            var result=try {
                test.executeAutomatic(req,j.cached,p,j.batch.cells) { syncLedger.begin(j.sheet,j.tab.id,j.session) }
            } catch(_:Throwable) { diagnostics.event("auto_sync_writer_unexpected");TestWriteResult.UNCONFIRMED }
            if(result==TestWriteResult.VERIFIED) {
                try {
                    val transfers=j.batch.changes.filter { it.field==AthleteField.PRESERVE_TARGET_WEIGHT }
                    val next=if(transfers.isEmpty()) null else {
                        val verified=requireNotNull(test.verifiedGrid)
                        val targetValues=transfers.associate { it.cell.row to verified.grid.cell(it.cell.row,it.cell.column) }
                        val expected=FixedWeightActualWrite.transitionedFingerprint(p,targetValues)
                        check(PlanParser.day(verified.grid,p.day,p.week,verified.redCells).fingerprint==expected)
                        expected
                    }
                    syncLedger.verified(j.sheet,j.tab.id,j.session,j.batch.changes,next)
                }
                catch(_:Exception) { diagnostics.event("auto_sync_journal_verify_failed");result=TestWriteResult.UNCONFIRMED }
            }
            if(result==TestWriteResult.CONFLICT || result==TestWriteResult.UNCONFIRMED) {
                runCatching { syncLedger.block(j.sheet,j.tab.id,j.session) }.onFailure { diagnostics.event("auto_sync_journal_failed") }
            }
            val patched=if(result==TestWriteResult.VERIFIED) test.verifiedGrid?.let { grid->
                runCatching {
                    val names=history.capture(j.sheet,j.tab.id,grid)
                    val snapshot=CachedPlan(j.sheet,j.tab,j.tabs,grid,names,j.stamp)
                    val parsed=projectionCache.get(snapshot).projection
                    Triple(snapshot,parsed,grid)
                }.onFailure { diagnostics.event("auto_sync_projection_failed") }.getOrNull()
            } else null
            diagnostics.event("auto_sync_ms",(SystemClock.elapsedRealtime()-started).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            diagnostics.event(when(result) {
                TestWriteResult.VERIFIED->"auto_sync_verified"
                TestWriteResult.CONFLICT->"auto_sync_conflict"
                TestWriteResult.FAILED->"auto_sync_failed"
                TestWriteResult.UNCONFIRMED->"auto_sync_unconfirmed"
            },j.batch.changes.size)
            runOnUiThread {
                if(isDestroyed || autoJob!==j) return@runOnUiThread
                autoJob=null;autoWriting=false
                if(result==TestWriteResult.VERIFIED && patched!=null && sheetId==j.sheet && chosen==j.tab && imported===j.cached) {
                    val (snapshot,parsed,grid)=patched
                    publishSessions(sessions,schedule=false)
                    imported=grid;historicalNames=snapshot.names;projection=parsed
                    archiveState=archiveState.copy(blocks=archiveState.blocks+(j.tab.id to ArchivedBlock(j.tab,parsed,j.stamp)))
                    executor.execute {
                        runCatching { cache.save(snapshot);archive.saveConfirmed(snapshot) }.onFailure { diagnostics.event("cache_save_failed") }
                    }
                    autoFailures=0;autoRetryAt=0
                    autoStatus=R.string.auto_sync_idle
                    diagnostics.event("auto_sync_local_projection",j.batch.changes.size)
                    // Drain another matching session / newer confirmed edits after this batch.
                    if(resumed) scheduleAutoSync(flush=true)
                    if(!autoWriting && deferredRefresh && !workoutOpen && sessions.none { it.timing.running }) { lastAttempt=0;refresh() }
                } else {
                    if(result==TestWriteResult.FAILED) {
                        autoFailures++;autoRetryAt=SystemClock.elapsedRealtime()+AutoSyncSchedule.retryDelay(autoFailures)
                        autoStatus=R.string.auto_sync_wait
                        scheduleAutoRetry()
                    } else {
                        syncWarnings=j.batch.changes.map { change->
                            warning(j.sheet,j.tab,j.plan,SyncIssue("unverified",range=SyncIssue.address(change.cell.row,change.cell.column)))
                        }
                        autoStatus=R.string.auto_sync_conflict
                        // A verified but unpatchable result requires refresh; do not loop on old cache.
                        if(result==TestWriteResult.VERIFIED) {
                            diagnostics.event("auto_sync_verified_refresh_needed")
                            runCatching { syncLedger.block(j.sheet,j.tab.id,j.session) }.onFailure { diagnostics.event("auto_sync_journal_failed") }
                        }
                    }
                    autoDirtySince=0
                }
            }
        }
    }
    private var request by mutableStateOf<RefreshRequest?>(null)
    private var pendingWrite by mutableStateOf<TestWriteRequest?>(null)
    private var refreshJob:java.util.concurrent.Future<*>?=null
    // A cancelled HTTP read may still be unwinding; one replacement can start independently.
    private val refreshExecutor=Executors.newFixedThreadPool(2)
    private val writeExecutor=Executors.newSingleThreadExecutor()
    private val backgroundRead:Boolean get()=request?.let {
        RefreshInteraction.interruptible(busy,true,it.interactive,it.id==sheetId,it.target!=null,imported!=null && projection!=null)
    }==true
    private val actionsBlocked:Boolean get()=backupBusy || RefreshInteraction.blocksActions(busy,backgroundRead)
    private fun supersedeBackgroundRead() {
        if(!backgroundRead) return
        request=null;busy=false;refreshJob?.cancel(true);refreshJob=null
        diagnostics.event("auto_refresh_superseded")
    }
    private fun pauseArchiveForWrite() {
        if(!archiveState.syncing) return
        archiveGeneration=++archiveEpoch;archiveJob?.cancel(true);archiveJob=null
        archiveState=archiveState.copy(syncing=false);archiveProgress=null;diagnostics.event("archive_paused_for_write")
    }
    private val writeAuthLauncher=registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result->
        val data=result.data
        if(data==null || result.resultCode!=RESULT_OK) failWriteAuthorization()
        else try { writeAuthorized(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data).accessToken) }
        catch(_:Exception) { failWriteAuthorization() }
    }
    private fun failWriteAuthorization() {
        pendingWrite=null;busy=false
        diagnostics.event("write_test_auth_failed")
        toast(R.string.write_test_auth_error)
    }
    private fun writeStillValid(req:TestWriteRequest):Boolean=!(saving || workoutOpen || sessions.any { it.timing.running } ||
            sheetId!=req.sheet || chosen!=req.tab || SpreadsheetLink.parse(link)!=req.sheet ||
            sessions.none { it.id==req.sessionId && it.planFingerprint==req.candidate.fingerprint &&
                req.actuals.all { (key,a)->key !in it.reopenedKeys && it.sets[key]?.actual==a } && req.checked.all { key->key in it.checkedItems && key !in it.reopenedKeys && key !in it.sets } &&
                (req.note==null || it.personalNotes[req.note.key]?.let { n->n.text==req.note.text && n.writeBaseline==req.note.baseline }==true) })
    private fun beginWrite(req:TestWriteRequest) {
        if(autoWriting || actionsBlocked || !writeStillValid(req)) { toast(R.string.write_test_conflict);return }
        if(!online()) { toast(R.string.offline_sync);return }
        supersedeBackgroundRead();pauseArchiveForWrite()
        pendingWrite=req;busy=true
        diagnostics.event("write_test_requested")
        val auth=fileAuthorization()
        Identity.getAuthorizationClient(this).authorize(auth).addOnSuccessListener(this) { result->
            if(isDestroyed || pendingWrite!==req) return@addOnSuccessListener
            if(result.hasResolution()) {
                val p=result.pendingIntent
                if(p==null) failWriteAuthorization() else writeAuthLauncher.launch(IntentSenderRequest.Builder(p.intentSender).build())
            } else writeAuthorized(result.accessToken)
        }.addOnFailureListener(this) { if(!isDestroyed && pendingWrite===req) failWriteAuthorization() }
    }
    private fun writeAuthorized(value:String?) {
        val req=pendingWrite ?: return
        if(value.isNullOrBlank()) { failWriteAuthorization();return }
        if(!writeStillValid(req)) { pendingWrite=null;busy=false;toast(R.string.write_test_conflict);return }
        val cached=imported ?: run { pendingWrite=null;busy=false;toast(R.string.write_test_conflict);return }
        val stamp=selectedFetchedAt
        val available=tabs
        writeExecutor.execute {
            val started=SystemClock.elapsedRealtime()
            val test=SheetWriteTest(value) { code,ms->diagnostics.event(code,ms) }
            val result=try { test.execute(req,cached) } catch(_:OutOfMemoryError) { TestWriteResult.UNCONFIRMED }
            val patched=if(result==TestWriteResult.VERIFIED) test.verifiedGrid?.let { grid->
                runCatching {
                    val names=history.capture(req.sheet,req.tab.id,grid)
                    val snapshot=CachedPlan(req.sheet,req.tab,available,grid,names,stamp)
                    val parsed=projectionCache.get(snapshot).projection
                    Triple(snapshot,parsed,grid)
                }.getOrNull()
            } else null
            diagnostics.event("write_test_ms",(SystemClock.elapsedRealtime()-started).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            diagnostics.event(when(result) {
                TestWriteResult.VERIFIED->"write_test_verified"
                TestWriteResult.CONFLICT->"write_test_conflict"
                TestWriteResult.FAILED->"write_test_failed"
                TestWriteResult.UNCONFIRMED->"write_test_unconfirmed"
            })
            runOnUiThread {
                if(isDestroyed) return@runOnUiThread
                pendingWrite=null;busy=false
                toast(when(result) {
                    TestWriteResult.VERIFIED->R.string.write_test_verified
                    TestWriteResult.CONFLICT->R.string.write_test_conflict
                    TestWriteResult.FAILED->R.string.write_test_failed
                    TestWriteResult.UNCONFIRMED->R.string.write_test_unconfirmed
                })
                if(result==TestWriteResult.VERIFIED && patched!=null && sheetId==req.sheet && chosen==req.tab && !workoutOpen && !saving && sessions.none { it.timing.running }) {
                    val (snapshot,parsed,grid)=patched
                    publishSessions(sessions,schedule=false)
                    imported=grid;historicalNames=snapshot.names;projection=parsed
                    // A readback of specific cells does not make the entire block newly fresh.
                    archiveState=archiveState.copy(blocks=archiveState.blocks+(req.tab.id to ArchivedBlock(req.tab,parsed,stamp)))
                    executor.execute {
                        runCatching { cache.save(snapshot);archive.saveConfirmed(snapshot) }.onFailure { diagnostics.event("cache_save_failed") }
                    }
                    lastAttempt=SystemClock.elapsedRealtime()
                    deferredRefresh=false
                    diagnostics.event("write_test_local_projection")
                    parsed.log(diagnostics)
                } else if(result==TestWriteResult.VERIFIED || result==TestWriteResult.UNCONFIRMED) {
                    // Unknown or unusual formatted readback: no blind retry or full-sheet download.
                    diagnostics.event("write_test_refresh_needed")
                    status=R.string.write_test_refresh_needed
                    lastAttempt=SystemClock.elapsedRealtime()
                }
            }
        }
    }
    private var workoutOpen by mutableStateOf(false)
    private var workoutId by mutableStateOf<String?>(null)
    private var trainingWeek by mutableStateOf<Int?>(null)
    private var selectedDay by mutableStateOf<Int?>(null)
    private var workoutColumn by mutableStateOf<Int?>(null)
    private var offline by mutableStateOf(false)
    private var saving by mutableStateOf(false)
    private var videoTarget:Pair<String,String>?=null
    private data class TrimTarget(val session:String,val key:String,val original:String)
    private var trimTarget by mutableStateOf<TrimTarget?>(null)
    private val videoExports by lazy { VideoExports.get(this) }
    private var offerVideoTrim by mutableStateOf(true)
    private var prepareVideos by mutableStateOf(true)
    private var videoRetentionDays by mutableIntStateOf(VideoRetention.DEFAULT_DAYS)
    private var videoSetupConfirmed by mutableStateOf(false)
    private var videoSetupPending by mutableStateOf(false)
    private var videoTrimExplicit by mutableStateOf(false)
    private fun currentVideoOptions()=VideoOptions(offerVideoTrim,prepareVideos,videoRetentionDays)
    private fun applyVideoOptions(value:VideoOptions,confirmSetup:Boolean=false) {
        val old=currentVideoOptions()
        val preparationChanged=old.prepare!=value.prepare
        offerVideoTrim=value.offer;prepareVideos=value.prepare;videoRetentionDays=value.days
        if(confirmSetup) videoSetupConfirmed=true
        getPreferences(MODE_PRIVATE).edit().putBoolean("video_offer_trim",value.offer)
            .putBoolean("video_prepare",value.prepare).putInt("video_retention_days",value.days)
            .putBoolean("video_setup_confirmed",videoSetupConfirmed).apply()
        if(preparationChanged && !value.prepare) videoExports.stopAutomatic()
        if(cacheReady && (preparationChanged || old.days!=value.days))
            maintainVideoCache(preload=preparationChanged && value.prepare)
    }
    private fun openVideoTrim(s:LocalSession,key:String,explicit:Boolean) {
        if(saving || pendingWrite!=null) return
        val current=sessions.singleOrNull { it.id==s.id } ?: return
        val original=current.videoFor(key) ?: return
        val action=VideoFirstUse.action(videoSetupConfirmed,offerVideoTrim,explicit)
        if(action==VideoOpenAction.NONE) return
        trimTarget=TrimTarget(current.id,key,original)
        videoTrimExplicit=explicit
        videoSetupPending=action==VideoOpenAction.SETUP
    }
    private fun editVideoTrim(s:LocalSession,key:String)=openVideoTrim(s,key,true)
    private fun finishVideoSetup(options:VideoOptions?) {
        if(!videoSetupPending || trimTarget==null) return
        if(options!=null) applyVideoOptions(options,confirmSetup=true)
        // Later/back leaves the stored settings and confirmation unchanged.
        videoSetupPending=false
        if(VideoFirstUse.afterSetup(offerVideoTrim,videoTrimExplicit)==VideoOpenAction.NONE) trimTarget=null
    }
    private fun maintainVideoCache(preload:Boolean=false,manual:Boolean=false) {
        val references=linkedMapOf<String,VideoTrim>()
        val pending=linkedSetOf<String>()
        for(s in sessions) {
            for((key,_) in s.videoTrims) {
                val trim=s.trimFor(key) ?: continue
                val id=trim.cacheKey(s.id,key)
                references[id]=trim
                val part=s.queue().parts.firstOrNull { it.id=="set:"+key }
                if(part==null || !s.queue().sent(part,s.receipts)) pending.add(id)
            }
        }
        videoExports.cleanup(references.keys,pending,prepareVideos,videoRetentionDays,manual)
        if(preload && prepareVideos && !manual) for(id in pending) references[id]?.let { videoExports.prepare(id,it,true) }
    }
    private fun saveVideoTrim(target:TrimTarget,trim:VideoTrim?) {
        if(saving || pendingWrite!=null || trimTarget!=target) return
        saving=true
        sessionExecutor.execute {
            val result=runCatching { check(local.setVideoTrim(target.session,target.key,target.original,trim));local.all() }
            runOnUiThread { if(!isDestroyed) {
                saving=false
                result.onSuccess {
                    publishSessions(it,schedule=false)
                    trimTarget=null
                    maintainVideoCache()
                    if(trim!=null && prepareVideos) videoExports.prepare(trim.cacheKey(target.session,target.key),trim,true)
                    diagnostics.event("video_trim_saved")
                }.onFailure { toast(R.string.local_save_error);diagnostics.event("video_trim_save_failed") }
            } }
        }
    }
    private fun videoStatus(s:LocalSession,part:FeedbackPart):VideoExportState? {
        val key=part.id.removePrefix("set:")
        val trim=s.trimFor(key)?.takeIf { it.original==part.video } ?: return null
        return videoExports.status(trim.cacheKey(s.id,key))
    }
    private var requestedWorkout by mutableStateOf<Pair<String,Long>?>(null)
    private var requestedEnd by mutableStateOf(false)
    private var finishTarget by mutableStateOf<String?>(null)
    private val notificationPermission=registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed->
        WorkoutNotification.sync(this)
        if(!allowed) toast(R.string.workout_notification_denied)
    }
    private fun ensureWorkoutNotification() {
        sessionExecutor.execute { WorkoutNotification.sync(this) }
        if(Build.VERSION.SDK_INT>=33 && !WorkoutNotification.allowed(this) &&
            !getPreferences(MODE_PRIVATE).getBoolean("workout_notification_asked",false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("workout_notification_asked",true).apply()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    private fun publishSessions(input:List<LocalSession>,schedule:Boolean=true):Boolean {
        val rows=input.map(local::normalize)
        val changed=sessions.associate { it.id to it.writeIntent }!=rows.associate { it.id to it.writeIntent }
        if(sessions!=rows) {
            // Derivative keys are unique to session/slot/original/range. Only
            // discard on a real removed reference; never scan files on timer edits.
            fun trimIds(list:List<LocalSession>)=list.flatMap { s->
                s.videoTrims.keys.mapNotNull { key->s.trimFor(key)?.cacheKey(s.id,key) }
            }.toSet()
            val oldTrims=trimIds(sessions)
            sessions=rows
            if(oldTrims.isNotEmpty()) {
                val removed=oldTrims-trimIds(rows)
                if(removed.isNotEmpty()) videoExports.discardUnreferenced(removed)
            }
        }
        if(changed) {
            writeRevision++;cleanGrid=null
            if(schedule && resumed) scheduleAutoSync()
        }
        return changed
    }
    private val sessionObserver=SharedPreferences.OnSharedPreferenceChangeListener { _,_->
        if(!isDestroyed) sessionExecutor.execute {
            val result=runCatching { local.all() }
            runOnUiThread { if(!isDestroyed) result.onSuccess { publishSessions(it) } }
        }
    }
    private fun receiveWorkoutIntent(intent:Intent?) {
        val action=intent?.action ?: return
        if(action !in listOf(WorkoutNotification.OPEN,WorkoutNotification.END)) return
        val id=intent.getStringExtra(WorkoutNotification.SESSION) ?: return
        val started=intent.getLongExtra(WorkoutNotification.STARTED,-1)
        if(started<=0) return
        appIntroOpen=false;appIntroInitial=false
        settings=false
        requestedEnd=action==WorkoutNotification.END
        requestedWorkout=id to started
    }
    override fun onNewIntent(intent:Intent) { super.onNewIntent(intent);setIntent(intent);receiveWorkoutIntent(intent) }
    private fun changeWorkoutPause(s:LocalSession) {
        if(saving || !s.timing.running) return
        val started=s.timing.startedAt ?: return
        saving=true
        sessionExecutor.execute {
            val result=runCatching { local.changeTiming(s.id,started,!s.timing.paused);local.all() }
            WorkoutNotification.sync(this)
            runOnUiThread { saving=false;result.onSuccess { publishSessions(it);diagnostics.event(if(s.timing.paused) "workout_resumed" else "workout_paused") }.onFailure { toast(R.string.local_save_error) } }
        }
    }
    private val pickVideo=registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target=videoTarget;videoTarget=null
        if(uri!=null && target!=null) {
            try {
                contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                saving=true
                sessionExecutor.execute {
                    val result=runCatching { check(local.attachVideo(target.first,target.second,uri.toString()));local.all() }
                    runOnUiThread { if(!isDestroyed) {
                        saving=false
                        result.onSuccess { rows->
                            publishSessions(rows,schedule=false);diagnostics.event("video_selected")
                            maintainVideoCache()
                            rows.singleOrNull { it.id==target.first }?.let { openVideoTrim(it,target.second,false) }
                        }.onFailure { diagnostics.event("video_reference_save_failed");toast(R.string.local_save_error) }
                    } }
                }
            } catch(_:Exception) { saving=false;diagnostics.event("video_permission_failed");toast(R.string.video_error) }
        }
    }
    private val exportBackup=registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if(uri!=null && backupAllowed) {
            backupBusy=true;backupExporting=true;backupProgress=OperationProgress(R.string.progress_backup_prepare)
            val active=activeSnapshot();val title=connectedTitle.ifBlank { getString(R.string.plan_library_current) }
            executor.execute {
                val success=runCatching {
                    contentResolver.openOutputStream(uri,"wt")!!.use { out->
                        PlanLibraryBackup(this,getPreferences(MODE_PRIVATE)).exportZip(out,active,title,::backupStep)
                    }
                }.isSuccess
                diagnostics.event(if(success) "backup_exported" else "backup_export_failed")
                runOnUiThread { if(!isDestroyed) { backupBusy=false;backupExporting=false;backupProgress=null;toast(if(success) R.string.backup_saved else R.string.backup_error);scheduleAutoSync() } }
            }
        } else if(uri!=null) toast(R.string.plan_library_busy)
    }
    // Preserve the lightweight v1 workout export for daily device tests.
    private val exportTrainingBackup=registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri->
        if(uri!=null && backupAllowed) {
            backupBusy=true
            executor.execute {
                val success=runCatching { contentResolver.openOutputStream(uri,"wt")!!.use { it.write(local.export().toByteArray(Charsets.UTF_8)) } }.isSuccess
                runOnUiThread { if(!isDestroyed) { backupBusy=false;toast(if(success) R.string.backup_saved else R.string.backup_error);scheduleAutoSync() } }
            }
        } else if(uri!=null) toast(R.string.plan_library_busy)
    }
    private val importBackup=registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null && backupAllowed) {
            backupBusy=true;backupProgress=OperationProgress(R.string.progress_backup_restore)
            val allowConnect=sheetId==null && link.isBlank()
            // Restored records may be new write intents. Pause first and require
            // an explicit user decision to resume; never restore ownership journals.
            if(!getPreferences(MODE_PRIVATE).edit().putBoolean("auto_sync_paused",true).commit()) {
                backupBusy=false;backupProgress=null;toast(R.string.backup_error);return@registerForActivityResult
            }
            autoPaused=true;refreshHandler.removeCallbacks(autoTask);stopAutoNetwork()
            executor.execute {
                val result=runCatching {
                    contentResolver.openInputStream(uri)!!.use { input->
                        PlanLibraryBackup(this,getPreferences(MODE_PRIVATE)).restoreFrom(input,allowConnect,::backupStep)
                    }
                }
                runOnUiThread { if(!isDestroyed) {
                    backupBusy=false;backupProgress=null
                    result.onSuccess { count->
                        diagnostics.event("backup_imported",count)
                        toast(R.string.backup_restored_paused)
                        recreate()
                    }.onFailure { diagnostics.event("backup_import_failed");toast(R.string.backup_error);statisticsLoaded=false;loadVisibility() }
                } }
            }
        } else if(uri!=null) toast(R.string.plan_library_busy)
    }
    private fun java.io.InputStream.readNBytesCompat(max:Int):ByteArray {
        val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
        while(out.size()<max) {
            val n=read(buffer,0,minOf(buffer.size,max-out.size()));if(n<=0) break;out.write(buffer,0,n)
        }
        return out.toByteArray()
    }
    private fun toast(id:Int) { Toast.makeText(this,getString(id),Toast.LENGTH_SHORT).show() }
    private fun copyText(value:String) { (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("GrizzlyLog",value));toast(R.string.copied) }
    private fun archiveFeedback(id:String,archived:Boolean,onResult:(Boolean)->Unit) {
        if(saving || pendingWrite!=null) { onResult(false);return }
        saving=true
        sessionExecutor.execute {
            val result=runCatching { check(local.setFeedbackArchived(id,archived));local.all() }
            runOnUiThread { if(!isDestroyed) {
                saving=false
                result.onSuccess { publishSessions(it,schedule=false);onResult(true) }
                    .onFailure { toast(R.string.local_save_error);onResult(false) }
            } }
        }
    }
    private fun saveSession(s:LocalSession,onResult:(Boolean)->Unit={})=persistSession(s,false,onResult)
    private fun saveTimingSession(s:LocalSession,onResult:(Boolean)->Unit={})=persistSession(s,true,onResult)
    private fun persistSession(s:LocalSession,timingChange:Boolean,onResult:(Boolean)->Unit) {
        if(backupBusy || saving || pendingWrite!=null) { onResult(false);return }
        saving=true
        sessionExecutor.execute {
            val started=SystemClock.elapsedRealtime()
            val result=runCatching { local.save(s,timingChange);local.all() }
            runOnUiThread { if(!isDestroyed) { saving=false;result.onSuccess { val changed=publishSessions(it,schedule=false);diagnostics.event("local_session_saved",s.sets.size);diagnostics.event("local_save_ms",(SystemClock.elapsedRealtime()-started).coerceAtMost(Int.MAX_VALUE.toLong()).toInt());onResult(true);if(changed || (timingChange && !s.timing.running)) scheduleAutoSync(flush=timingChange && !s.timing.running) }.onFailure { diagnostics.event("local_save_failed");toast(R.string.local_save_error);onResult(false) } } }
            if(result.isSuccess) WorkoutNotification.sync(this)
        }
    }
    private fun selectVideoKey(s:LocalSession,key:String) {
        if(saving || pendingWrite!=null) return
        videoTarget=s.id to key
        runCatching { pickVideo.launch(arrayOf("video/*")) }.onFailure { videoTarget=null;toast(R.string.video_error) }
    }
    private fun selectVideo(s:LocalSession,v:LocalSet)=selectVideoKey(s,v.key)
    private fun shareFeedback(s:LocalSession,part:FeedbackPart):Boolean {
        if(part.missing) return false
        val key=part.id.removePrefix("set:")
        val current=sessions.singleOrNull { it.id==s.id } ?: return false
        val trim=current.trimFor(key)?.takeIf { it.original==part.video }
        if(part.mediaRevision!=trim?.revision.orEmpty()) { toast(R.string.video_trim_changed);return false }
        if(part.video!=null && current.videoFor(key)!=part.video) { toast(R.string.video_trim_changed);return false }
        val cacheId=trim?.cacheKey(s.id,key)
        val prepared=cacheId?.let(videoExports::uri)
        if(trim!=null && prepared==null) {
            videoExports.prepare(requireNotNull(cacheId),trim,false)
            toast(R.string.video_prepare_wait)
            return false
        }
        return runCatching {
            val intent=Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT,part.text)
            val video=part.video
            if(video!=null) {
                val uri=prepared ?: Uri.parse(video)
                require(uri.scheme=="content")
                contentResolver.openFileDescriptor(uri,"r")!!.close()
                intent.type="video/*"
                intent.putExtra(Intent.EXTRA_STREAM,uri)
                intent.clipData=ClipData.newRawUri("video",uri)
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else intent.type="text/plain"
            // Protect the derivative before granting access to the recipient.
            if(cacheId!=null) videoExports.handedOff(cacheId)
            startActivity(Intent.createChooser(intent,null))
        }.onSuccess { diagnostics.event("feedback_share_opened") }
            .onFailure { diagnostics.event("feedback_share_failed");toast(if(part.video!=null) R.string.video_error else R.string.feedback_share_failed) }.isSuccess
    }
    private fun shareVideo(s:LocalSet) {
        val uri=s.video?.let(Uri::parse) ?: return
        runCatching {
            contentResolver.openFileDescriptor(uri,"r")!!.close()
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/*").putExtra(Intent.EXTRA_STREAM,uri)
                .putExtra(Intent.EXTRA_TEXT,s.caption()).apply { clipData=ClipData.newRawUri("video",uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) },null))
        }.onSuccess { diagnostics.event("video_share_opened") }.onFailure { diagnostics.event("video_share_failed");toast(R.string.video_error) }
    }
    private val diagnostics by lazy { Diagnostics(this) }
    private val history by lazy { HistoryStore(this) }
    private val systemBuffer by lazy { SystemLogBuffer(this) }
    private var historicalNames by mutableStateOf<Map<Pair<Int,Int>,String>>(emptyMap())
    private var settings by mutableStateOf(false)
    private var link by mutableStateOf("")
    private var busy by mutableStateOf(false)
    private var status by mutableStateOf<Int?>(null)
    private var tabs by mutableStateOf<List<SheetTab>>(emptyList())
    private var chosen by mutableStateOf<SheetTab?>(null)
    private var imported by mutableStateOf<ImportedGrid?>(null)
    private var projection by mutableStateOf<PlanProjection?>(null)
    private var token: String?=null
    private var sheetId: String?=null
    private val executor=Executors.newSingleThreadExecutor()
    private val sessionExecutor=Executors.newSingleThreadExecutor()
    private var restEnabled by mutableStateOf(true)
    private var restAsked by mutableStateOf(false)
    private var customTabs by mutableStateOf(false)
    private fun setRestPreference(enabled:Boolean) { restEnabled=enabled;restAsked=true;getPreferences(MODE_PRIVATE).edit().putBoolean("rest_enabled",enabled).putBoolean("rest_asked",true).apply() }
    private fun openExerciseLink(url:String) {
        val uri=Uri.parse(url);if(uri.scheme !in setOf("http","https")) return
        runCatching { if(customTabs) androidx.browser.customtabs.CustomTabsIntent.Builder().build().launchUrl(this,uri) else startActivity(Intent(Intent.ACTION_VIEW,uri)) }
            .recoverCatching { startActivity(Intent(Intent.ACTION_VIEW,uri)) }.onFailure { toast(R.string.network_error) }
    }
    private val archive by lazy { BlockArchive(this) }
    private val archiveExecutor=Executors.newSingleThreadExecutor { task -> Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);task.run() },"GrizzlyLogArchive") }
    private var archiveState by mutableStateOf(ArchiveState())
    private val statisticsArchive by lazy { StatisticsArchive(this) }
    private val statisticsExecutor=Executors.newSingleThreadExecutor { task->
        Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);task.run() },"GrizzlyLogStatistics")
    }
    private var statisticsSources by mutableStateOf<List<StatisticsSource>>(emptyList())
    private var statisticsLoaded by mutableStateOf(false)
    private var statisticsLoading by mutableStateOf(false)
    private var statisticsImporting by mutableStateOf(false)
    private var statisticsJob:java.util.concurrent.Future<*>?=null
    private var statisticsGeneration=0L
    private data class StatisticsRequest(val id:String,val title:String,val exportAfter:Boolean=false)
    private var statisticsRequest:StatisticsRequest?=null
    private var detachedReview by mutableStateOf<ArchiveState?>(null)
    private var detachedRecheck by mutableStateOf<ReviewRecheck?>(null)
    private var detachedReviewLoading by mutableStateOf(false)
    private data class LocalCellEdit(val source:StatisticsSource,val target:ReviewTarget,val before:String)
    private var localCellEdit by mutableStateOf<LocalCellEdit?>(null)
    private var workbookExportTarget:Pair<String,Boolean>?=null
    private fun publishArchive(source:StatisticsSource) {
        statisticsSources=(statisticsSources.filter { it.id!=source.id }+source).sortedBy { it.title.lowercase() }
    }
    private val importXlsx=registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri->
        if(uri!=null && backupAllowed) {
            statisticsImporting=true;statisticsOperation=OperationProgress(R.string.progress_xlsx_read)
            val generation=++statisticsGeneration
            statisticsJob=statisticsExecutor.submit {
                val result=runCatching {
                    val title=contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { c->
                        if(c.moveToFirst()) c.getString(0) else null
                    }?.substringBeforeLast('.')?.take(200).orEmpty().ifBlank { getString(R.string.xlsx_import) }
                    val bytes=contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(XlsxWorkbook.MAX_FILE+1) }
                    require(bytes.size<=XlsxWorkbook.MAX_FILE)
                    statisticsArchive.importWorkbook(bytes,title,
                        readProgress={n,total->statsStep(generation,OperationProgress(R.string.progress_xlsx_read,n,total))},
                        projectionProgress={n,total->statsStep(generation,OperationProgress(R.string.progress_projection,n,total))},
                        saving={statsStep(generation,OperationProgress(R.string.progress_archive_save))})
                }
                runOnUiThread { if(!isDestroyed && generation==statisticsGeneration) {
                    statisticsImporting=false;statisticsOperation=null
                    result.onSuccess { publishArchive(it);diagnostics.event("xlsx_imported") }
                        .onFailure { toast(if(it is DuplicateWorkbookException) R.string.xlsx_duplicate else R.string.xlsx_error);diagnostics.event(if(it is DuplicateWorkbookException) "xlsx_duplicate" else "xlsx_import_failed") }
                } }
            }
        } else if(uri!=null) toast(R.string.plan_library_busy)
    }
    private val exportXlsx=registerForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri->
        val target=workbookExportTarget;workbookExportTarget=null
        if(uri!=null && target!=null && backupAllowed) {
            val current=activeSnapshot()?.takeIf { it.sheet==target.first }
            val source=statisticsSources.firstOrNull { it.id==target.first }
            backupBusy=true
            statisticsExecutor.execute {
                val result=runCatching {
                    val bytes=if(current!=null) requireNotNull(WorkbookStore(this).currentGoogle(current.sheet))
                        else statisticsArchive.exportWorkbook(requireNotNull(source),target.second)
                    contentResolver.openOutputStream(uri,"wt")!!.use { it.write(bytes) }
                    if(current==null && source!=null) statisticsArchive.load(source.id).single() else null
                }
                runOnUiThread { if(!isDestroyed) {
                    backupBusy=false
                    result.onSuccess { updated->updated?.let(::publishArchive);toast(R.string.xlsx_saved) }
                        .onFailure { toast(R.string.xlsx_error);diagnostics.event("xlsx_export_failed") }
                    scheduleAutoSync()
                } }
            }
        } else if(uri!=null) toast(R.string.plan_library_busy)
    }
    private fun downloadGoogleOriginal(id:String,title:String,exportAfter:Boolean=false) {
        if(!backupAllowed || WorkbookStore.isNative(id)) return
        // Explicit active export or migration of an existing legacy archive only.
        if(id!=sheetId && !statisticsArchive.contains(id)) return
        if(!validatedOnline()) {
            if(exportAfter && id==sheetId && WorkbookStore(this).hasGoogle(id)) launchWorkbookExport(id,title,true)
            else toast(R.string.xlsx_google_failed)
            return
        }
        authorizeStatistics(StatisticsRequest(id,title,exportAfter=exportAfter))
    }
    private fun launchWorkbookExport(id:String,title:String,original:Boolean) {
        if(!backupAllowed) return
        workbookExportTarget=id to original
        val safe=title.replace(Regex("[^\\p{L}\\p{N} _.-]"),"_").take(80).ifBlank { "GrizzlyLog" }
        exportXlsx.launch(safe+(if(id==sheetId) "-snapshot" else if(original) "-original" else "-edited")+".xlsx")
    }
    private fun editDetachedCell(target:ReviewTarget) {
        val state=detachedReview ?: return
        val source=statisticsSources.singleOrNull { it.id==state.sheet } ?: return
        if(!source.localWorkbook || target.finding?.row==null || target.finding.column==null || statisticsImporting || detachedReviewLoading || backupBusy) {
            toast(R.string.xlsx_cell_unavailable);return
        }
        val generation=detachedReviewGeneration
        detachedReviewLoading=true
        statisticsExecutor.execute {
            val result=runCatching { statisticsArchive.localCell(source,target) }
            runOnUiThread { if(!isDestroyed && generation==detachedReviewGeneration) {
                detachedReviewLoading=false
                result.onSuccess { localCellEdit=LocalCellEdit(source,target,it) }
                    .onFailure { toast(R.string.xlsx_cell_unavailable) }
            } }
        }
    }
    private fun saveDetachedCell(edit:LocalCellEdit,value:String) {
        if(statisticsImporting || detachedReviewLoading || backupBusy || edit.source.id==sheetId || detachedReview?.sheet!=edit.source.id) return
        localCellEdit=null
        statisticsImporting=true;statisticsOperation=OperationProgress(R.string.progress_local_edit)
        val generation=++statisticsGeneration
        val before=detachedReview?.blocks?.get(edit.target.tab)?.projection?.review?.size
        detachedRecheck=ReviewRecheck(edit.source.id,edit.target.tab,running=true)
        statisticsJob=statisticsExecutor.submit {
            val result=runCatching { statisticsArchive.editLocal(edit.source,edit.target,edit.before,value) }
            runOnUiThread { if(!isDestroyed && generation==statisticsGeneration) {
                statisticsImporting=false;statisticsOperation=null
                result.onSuccess { (updated,state)->
                    publishArchive(updated)
                    if(detachedReview?.sheet==updated.id) detachedReview=state
                    val finding=edit.target.finding
                    val remaining=state.blocks[edit.target.tab]?.projection?.review.orEmpty()
                    val fixed=finding!=null && remaining.none { it.kind==finding.kind && it.row==finding.row && it.column==finding.column && it.set==finding.set }
                    detachedRecheck=ReviewRecheck(updated.id,edit.target.tab,before=before,after=remaining.size,
                        target=if(fixed) finding else null,corrected=if(fixed) value else null)
                    diagnostics.event("xlsx_cell_edited")
                }.onFailure {
                    detachedRecheck=ReviewRecheck(edit.source.id,edit.target.tab,message=R.string.xlsx_cell_error)
                    statisticsLoaded=false
                    diagnostics.event("xlsx_cell_edit_failed")
                }
            } }
        }
    }
    private var detachedReviewGeneration=0L
    private fun openDetachedReview(source:StatisticsSource) {
        if(detachedReviewLoading || statisticsImporting || source.id==sheetId || source.id==SpreadsheetLink.parse(link)) return
        detachedReviewGeneration++;detachedRecheck=null
        detachedReview=statisticsArchive.review(source)
        diagnostics.event("archive_review_cached",source.blocks.size)
        val findings=source.blocks.flatMap { it.projection.review }
        diagnostics.event("archive_review_findings",findings.size)
        diagnostics.event("archive_review_errors",findings.count { it.kind.severity==ReviewSeverity.ERROR })
        diagnostics.event("archive_review_main_lift_findings",findings.count { it.priority(false)==ReviewPriority.MAIN_LIFTS })
        diagnostics.event("archive_review_warnings",findings.count { it.kind.severity==ReviewSeverity.WARNING })
    }
    private fun closeDetachedReview() {
        detachedReviewGeneration++;detachedReviewLoading=false;detachedReview=null;detachedRecheck=null;localCellEdit=null
        // Global imports and explicit local edits continue when leaving a dialog.
    }
    private fun recheckDetached(target:ReviewTarget) {
        val state=detachedReview ?: return
        if(statisticsImporting || detachedReviewLoading) return
        val count=state.blocks[target.tab]?.projection?.review?.size ?: return
        detachedRecheck=ReviewRecheck(state.sheet,target.tab,before=count,after=count)
    }
    private val statisticsAuth=registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result->
        val req=statisticsRequest
        if(req!=null) {
            val token=if(result.resultCode==RESULT_OK && result.data!=null)
                runCatching { Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(result.data!!).accessToken }.getOrNull()
                else null
            if(token.isNullOrBlank()) failStatisticsImport() else readStatisticsSource(req,token)
        }
    }
    private fun loadStatisticsSources() {
        if(backupBusy || statisticsLoaded || statisticsLoading || isDestroyed) return
        statisticsLoading=true
        val generation=statisticsGeneration
        statisticsExecutor.execute {
            val started=SystemClock.elapsedRealtime()
            val r=runCatching { statisticsArchive.load(
                progress={ n,total->if(SystemClock.elapsedRealtime()-started>=400L) statsStep(generation,OperationProgress(R.string.progress_projection,n,total)) },
                repairProgress={ n,total->statsStep(generation,OperationProgress(R.string.progress_xlsx_read,n,total)) }) }
            diagnostics.event("statistics_cache_load_ms",(SystemClock.elapsedRealtime()-started).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            runOnUiThread { if(!isDestroyed) {
                statisticsLoading=false;statisticsOperation=null
                r.onSuccess { statisticsSources=it;statisticsLoaded=true }
                    .onFailure { toast(R.string.stats_import_error) }
            } }
        }
    }
    private fun failStatisticsImport() {
        statisticsRequest=null;statisticsImporting=false;statisticsOperation=null
        toast(R.string.xlsx_google_failed)
        diagnostics.event("statistics_import_failed")
    }
    private fun authorizeStatistics(req:StatisticsRequest) {
        statisticsRequest=req;statisticsImporting=true;statisticsOperation=OperationProgress(R.string.progress_authorize)
        val auth=fileAuthorization()
        Identity.getAuthorizationClient(this).authorize(auth).addOnSuccessListener { result->
            runOnUiThread {
                if(isDestroyed || statisticsRequest!==req) return@runOnUiThread
                if(result.hasResolution()) {
                    val p=result.pendingIntent
                    if(p==null) failStatisticsImport()
                    else runCatching { statisticsAuth.launch(IntentSenderRequest.Builder(p.intentSender).build()) }.onFailure { failStatisticsImport() }
                } else {
                    val token=result.accessToken
                    if(token.isNullOrBlank()) failStatisticsImport() else readStatisticsSource(req,token)
                }
            }
        }.addOnFailureListener { runOnUiThread { if(!isDestroyed && statisticsRequest===req) failStatisticsImport() } }
    }
    private fun readStatisticsSource(req:StatisticsRequest,token:String) {
        if(statisticsRequest!==req || (req.id!=sheetId && !statisticsArchive.contains(req.id))) { failStatisticsImport();return }
        val generation=++statisticsGeneration
        statisticsOperation=OperationProgress(R.string.progress_xlsx_download)
        run {
            val current=req.id==sheetId
            statisticsJob=statisticsExecutor.submit {
                val result=runCatching {
                    val bytes=DriveWorkbookExport.download(req.id,token)
                    if(current) {
                        XlsxWorkbook.read(bytes) { n,total->statsStep(generation,OperationProgress(R.string.progress_xlsx_read,n,total)) }
                        statsStep(generation,OperationProgress(R.string.progress_archive_save))
                        WorkbookStore(this).saveGoogle(req.id,bytes,alreadyValidated=true)
                        null
                    } else {
                        val tabs=SheetsReader(token).tabs(req.id)
                        statisticsArchive.upgradeCloud(req.id,req.title,bytes,tabs,
                            readProgress={n,total->statsStep(generation,OperationProgress(R.string.progress_xlsx_read,n,total))},
                            projectionProgress={n,total->statsStep(generation,OperationProgress(R.string.progress_projection,n,total))},
                            saving={statsStep(generation,OperationProgress(R.string.progress_archive_save))})
                    }
                }
                runOnUiThread {
                    if(isDestroyed || generation!=statisticsGeneration) return@runOnUiThread
                    statisticsRequest=null;statisticsImporting=false;statisticsOperation=null
                    result.onSuccess { updated->
                        updated?.let(::publishArchive)
                        diagnostics.event("drive_xlsx_saved")
                        if(req.exportAfter) launchWorkbookExport(req.id,req.title,true)
                        else toast(R.string.xlsx_saved)
                    }.onFailure { e->
                        diagnostics.event("drive_xlsx_failed",(e as? DriveExportFailure)?.status)
                        if(e is DriveExportFailure) diagnostics.event("drive_export_"+e.reason.code,e.status)
                        toast((e as? DriveExportFailure)?.reason?.message ?: R.string.xlsx_google_failed)
                    }
                }
            }
            return
        }
    }
    private var archiveEpoch=0L
    @Volatile private var archiveGeneration=0L
    private var archiveJob:java.util.concurrent.Future<*>?=null
    private val structureCache=BlockStructureCache()
    private var fullArchiveRequested=false
    private var archiveJobNetwork=false
    private var archiveJobTabs:List<SheetTab> = emptyList()
    private var selectedFetchedAt=0L
    private var reviewRecheck by mutableStateOf<ReviewRecheck?>(null)
    private var pendingReviewLink:Pair<String,ReviewTarget>?=null

    private fun reviewLinkOpened(target:ReviewTarget) { sheetId?.let { pendingReviewLink=it to target } }

    /** Fresh targeted read; never switches the selected plan or mutates a source cell. */
    private fun recheckReview(target:ReviewTarget) {
        val tabId=target.tab
        val sheet=sheetId ?: return
        val tab=catalog(tabs).firstOrNull { it.id==tabId } ?: return
        if(pendingReviewLink==(sheet to target)) pendingReviewLink=null
        if(autoWriting || actionsBlocked || saving || archiveState.syncing || workoutOpen || sessions.any { it.timing.running }) {
            reviewRecheck=ReviewRecheck(sheet,tabId,message=R.string.review_recheck_busy);return
        }
        if(!online()) { reviewRecheck=ReviewRecheck(sheet,tabId,message=R.string.review_recheck_failed);return }
        supersedeBackgroundRead()
        val oldBlock=archiveState.blocks[tabId]
        val before=oldBlock?.projection?.review?.size ?: 0
        val available=tabs
        val selected=chosen?.id==tabId
        val selectedCache=if(selected) imported?.let { CachedPlan(sheet,tab,available,it,historicalNames,selectedFetchedAt) } else null
        val start=SystemClock.elapsedRealtime()
        diagnostics.event("review_recheck_started")
        busy=true
        reviewRecheck=ReviewRecheck(sheet,tabId,running=true,target=target.finding)
        fun failed(message:Int) {
            if(isDestroyed) return
            busy=false
            reviewRecheck=ReviewRecheck(sheet,tabId,message=message)
            diagnostics.event("review_recheck_failed")
        }
        val req=fileAuthorization()
        Identity.getAuthorizationClient(this).authorize(req).addOnSuccessListener(this) { result ->
            val access=result.accessToken
            if(result.hasResolution() || access.isNullOrBlank()) { failed(R.string.reconnect_needed);return@addOnSuccessListener }
            archiveExecutor.execute {
                try {
                    val fetched=System.currentTimeMillis()
                    val reader=SheetsReader(access)
                    // grid() validates the tab's id, name, visibility and GRID type with its metadata read.
                    val finding=target.finding
                    val old=if(finding!=null && oldBlock!=null) (selectedCache ?: archive.read(sheet,tab))?.takeIf { it.fetchedAt==oldBlock.fetchedAt } else null
                    val row=finding?.row;val col=finding?.column
                    val windows=if(old!=null && finding!=null && oldBlock!=null) ReviewRange.windows(old.data.grid,oldBlock.projection.days.map { it.second },finding) else null
                    // If the exercise was renamed after recording, prefer the existing full read path.
                    val partial=if(old!=null && windows!=null && row!=null && col!=null) {
                        diagnostics.event("review_requested_cells",windows.sumOf { (it.lastRow-it.firstRow)*(it.lastColumn-it.firstColumn) })
                        val fresh=try { reader.grid(sheet,tab,reviewWindows=windows) }
                            catch(_:IllegalStateException) { null }
                            catch(_:IllegalArgumentException) { null }
                            catch(e:SheetsFailure) { if(e.status==400) null else throw e }
                        val candidate=fresh?.let { ReviewRange.patch(old.data.grid,it.grid,windows,row,col) }
                        val identityMatches=oldBlock?.projection?.days.orEmpty().map { it.second }.filter { p->
                            p.day.title==finding.day && p.week.label==finding.week
                        }.flatMap { p->p.exercises.filter { e->e.label.title==finding.exercise && e.label.detail==finding.detail &&
                            (e.row==row || e.sets.any { it.row==row }) }.map { p to it } }.singleOrNull()?.let { (p,e)->
                                val anchor=(0 until old.data.grid.width).firstOrNull { old.data.grid.cell(p.day.headerRow,it).equals("Order",true) }
                                anchor!=null && old.data.grid.cell(e.row,anchor+1)==e.name
                            }==true
                        val formatSame=fresh!=null && old.data.redCells.filter { windows.any { w->ReviewRange.inside(w,it) } }.toSet()==fresh.redCells.filter { windows.any { w->ReviewRange.inside(w,it) } }.toSet() &&
                            old.data.links.filterKeys { windows.any { w->ReviewRange.inside(w,it) } }==fresh.links.filterKeys { windows.any { w->ReviewRange.inside(w,it) } }
                        if(candidate!=null && formatSame && identityMatches) old.data.copy(grid=candidate) else null
                    } else null
                    if(partial==null) diagnostics.event("review_range_fallback",when { finding==null->1;old==null->2;windows==null->3;else->4 })
                    val grid=partial ?: reader.grid(sheet,tab,compact=!selected)
                    val names=if(partial!=null && old!=null) old.names else history.capture(sheet,tab.id,grid)
                    // A partial refresh cannot make other cached rows current.
                    val stamp=if(partial!=null && old!=null) old.fetchedAt else fetched
                    val cached=CachedPlan(sheet,tab,available,grid,names,stamp)
                    val parsed=projectionCache.get(cached).projection
                    val corrected=finding?.let { ReviewRange.correctedValue(grid.grid,parsed.days.map { p->p.second },parsed.review,it) }
                    archive.save(cached)
                    if(selected) cache.save(cached)
                    runOnUiThread {
                        if(isDestroyed) return@runOnUiThread
                        busy=false
                        if(sheetId!=sheet) { reviewRecheck=null;return@runOnUiThread }
                        if(selected && chosen?.id==tabId) {
                            imported=grid;historicalNames=names;projection=parsed;selectedFetchedAt=stamp
                        }
                        archiveState=archiveState.copy(blocks=archiveState.blocks+(tabId to ArchivedBlock(tab,parsed,stamp)),failed=if(partial==null) archiveState.failed-tabId else archiveState.failed)
                        reviewRecheck=ReviewRecheck(sheet,tabId,before=before,after=parsed.review.size,target=finding,corrected=corrected,partial=partial!=null)
                        diagnostics.event(if(partial!=null) "review_range_read" else "review_full_read")
                        diagnostics.event("review_recheck_completed",parsed.review.size)
                        diagnostics.event("review_recheck_ms",(SystemClock.elapsedRealtime()-start).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                        diagnostics.event("review_fix_confirmed",if(corrected!=null) 1 else 0)
                    }
                } catch(e:OutOfMemoryError) { runOnUiThread { failed(R.string.review_recheck_failed) } }
                  catch(e:Exception) { runOnUiThread { failed(R.string.review_recheck_failed) } }
            }
        }.addOnFailureListener(this) { failed(R.string.review_recheck_failed) }
    }

    private fun loadArchive(sheet:String,available:List<SheetTab>,accessToken:String?,force:Boolean=false) {
        if(isDestroyed) return
        val blocks=catalog(available)
        val active=chosen
        val activeProjection=projection
        val activeSnapshot=if(active!=null && activeProjection!=null) ArchivedBlock(active,activeProjection,selectedFetchedAt) else null
        val priorFailures=if(archiveState.sheet==sheet) archiveState.failed.intersect(blocks.map { it.id }.toSet()) else emptySet()
        val retained=(if(archiveState.sheet==sheet) archiveState.blocks.filter { (id,b)->blocks.any { it.id==id && it==b.tab } } else emptyMap()).toMutableMap()
        if(activeSnapshot!=null) retained[activeSnapshot.tab.id]=activeSnapshot
        if(!force && archiveState.sheet==sheet && archiveState.syncing && archiveJobTabs==blocks) {
            archiveState=archiveState.copy(blocks=retained)
            // A foreground response can race the initial disk restore. Queue one
            // continuation on the single archive executor after its final UI post.
            if(accessToken!=null && !archiveJobNetwork) {
                archiveJobNetwork=true
                val expected=archiveGeneration
                archiveExecutor.execute {
                    runOnUiThread {
                        if(!isDestroyed && expected==archiveGeneration && sheetId==sheet &&
                            catalog(tabs)==blocks && !autoWriting) loadArchive(sheet,tabs,accessToken)
                    }
                }
            }
            return
        }
        val now=System.currentTimeMillis()
        if(!force && archiveState.sheet==sheet && blocks.all { tab->
                (tab.id==activeSnapshot?.tab?.id) || !ArchiveRefresh.shouldFetch(false,
                    tab.id in priorFailures,retained[tab.id]?.fetchedAt,now)
            }) {
            archiveState=archiveState.copy(blocks=retained,failed=emptySet(),total=blocks.size,syncing=false)
            archiveProgress=null
            return
        }
        val generation=++archiveEpoch
        archiveGeneration=generation
        archiveJob?.cancel(true)
        archiveJobNetwork=accessToken!=null;archiveJobTabs=blocks
        val forceAll=ArchiveRefresh.forceAll(force,blocks.size,retained.size,priorFailures.size)
        archiveState=ArchiveState(sheet,retained,priorFailures,blocks.size,true)
        archiveProgress=null
        archiveJob=archiveExecutor.submit {
            val cacheStarted=SystemClock.elapsedRealtime()
            diagnostics.event(if(accessToken==null) "archive_restore_started" else "archive_sync_started",blocks.size)
            fun cancelled()=Thread.currentThread().isInterrupted || archiveGeneration!=generation
            fun step(stage:Int,done:Int,total:Int) = runOnUiThread {
                if(!isDestroyed && archiveGeneration==generation && sheetId==sheet)
                    archiveProgress=OperationProgress(stage,done,total)
            }
            val results=retained.toMutableMap()
            val failed=priorFailures.toMutableSet()
            var traversed=false
            fun memory(ordinal:Int) {
                val rt=Runtime.getRuntime()
                diagnostics.event("archive_heap_used_mib",((rt.totalMemory()-rt.freeMemory())/1048576L).toInt(),ordinal)
                diagnostics.event("archive_heap_max_mib",(rt.maxMemory()/1048576L).toInt(),ordinal)
            }
            fun failure(tab:SheetTab,ordinal:Int,e:Throwable) {
                failed.add(tab.id)
                diagnostics.event("archive_block_failed",ordinal)
                when(e) {
                    is OutOfMemoryError -> diagnostics.event("archive_failure_oom",ordinal)
                    is SheetsFailure -> diagnostics.event("archive_failure_http",e.status,ordinal)
                    is java.net.SocketTimeoutException -> diagnostics.event("archive_failure_timeout",ordinal)
                    is java.io.IOException -> diagnostics.event("archive_failure_io",ordinal)
                    is org.json.JSONException -> diagnostics.event("archive_failure_json",ordinal)
                    is IllegalStateException -> diagnostics.event("archive_failure_state",ordinal)
                    is IllegalArgumentException -> diagnostics.event("archive_failure_argument",ordinal)
                    else -> diagnostics.event("archive_failure_other",ordinal)
                }
                memory(ordinal)
            }
            fun publish(syncing:Boolean) {
                val snapshot=ArchiveState(sheet,results.toMap(),failed.toSet(),blocks.size,syncing)
                runOnUiThread {
                    if(!isDestroyed && archiveGeneration==generation && sheetId==sheet) {
                        val currentTab=chosen;val currentProjection=projection
                        val merged=snapshot.blocks.toMutableMap()
                        // A selected block can be refreshed while the archive job is active.
                        // Never let an older job replace a newer snapshot after switching tabs.
                        for((id,b) in archiveState.blocks) if(blocks.any { it==b.tab } &&
                            (merged[id]?.fetchedAt ?: -1)<b.fetchedAt) merged[id]=b
                        if(currentTab!=null && currentProjection!=null && blocks.any { it==currentTab }) {
                            merged[currentTab.id]=ArchivedBlock(currentTab,currentProjection,selectedFetchedAt)
                        }
                        archiveState=snapshot.copy(blocks=merged)
                        if(!syncing) archiveProgress=null
                    }
                }
            }
            try {
                for((index,tab) in blocks.withIndex()) {
                    if(cancelled()) return@submit

                    if(tab.id==active?.id && activeProjection!=null) {
                        results[tab.id]=ArchivedBlock(tab,activeProjection,activeSnapshot?.fetchedAt ?: 0L)
                        continue
                    }
                    if(tab.id in results) continue
                    try {
                        val cached=archive.read(sheet,tab) ?: continue
                        results[tab.id]=ArchivedBlock(tab,projectionCache.get(cached).projection,cached.fetchedAt)
                    } catch(e:OutOfMemoryError) { failure(tab,index+1,e) }
                      catch(e:Exception) { if(cancelled()) return@submit;failure(tab,index+1,e) }
                }

                diagnostics.event("archive_cache_load_ms",(SystemClock.elapsedRealtime()-cacheStarted).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                if(accessToken==null) return@submit
                val at=System.currentTimeMillis()
                val pending=blocks.withIndex().filter { (_,tab)->
                    tab.id!=activeSnapshot?.tab?.id && ArchiveRefresh.shouldFetch(forceAll,
                        tab.id in failed,results[tab.id]?.takeIf { it.tab==tab }?.fetchedAt,at)
                }
                activeSnapshot?.let { failed.remove(it.tab.id) }
                diagnostics.event("archive_fetch_count",pending.size)
                if(pending.isEmpty()) { traversed=true;return@submit }
                publish(true)
                val reader=SheetsReader(accessToken)
                for((done,entry) in pending.withIndex()) {
                    val (index,tab)=entry
                    if(cancelled()) return@submit
                    step(R.string.progress_archive_blocks,done,pending.size)
                    val ordinal=index+1
                    diagnostics.event("archive_block_number",PlanSelection.number(tab.name) ?: 0,ordinal)
                    val started=System.currentTimeMillis()
                    memory(ordinal)
                    try {
                        val grid=reader.grid(sheet,tab,compact=true) { part,total->
                            if(part==1) diagnostics.event("archive_chunk_count",total,ordinal)
                            diagnostics.event("archive_chunk_loaded",part,ordinal)
                        }
                        diagnostics.event("archive_grid_ready",ordinal)
                        if(cancelled()) return@submit
                        val names=history.capture(sheet,tab.id,grid)
                        val snapshot=CachedPlan(sheet,tab,available,grid,names,started)
                        val parsed=projectionCache.get(snapshot).projection
                        diagnostics.event("archive_projection_ready",ordinal)
                        if(cancelled()) return@submit
                        archive.save(snapshot) { !cancelled() }
                        if(cancelled()) return@submit
                        results[tab.id]=ArchivedBlock(tab,parsed,started)
                        failed.remove(tab.id)
                        parsed.log(diagnostics,ordinal)
                        diagnostics.event("archive_block_loaded",ordinal)
                    } catch(e:OutOfMemoryError) {
                        if(cancelled()) return@submit
                        failure(tab,ordinal,e)
                    } catch(e:Exception) {
                        if(cancelled()) return@submit
                        failure(tab,ordinal,e)
                    }
                    publish(true)
                }
                step(R.string.progress_archive_blocks,pending.size,pending.size)
                traversed=true
            } catch(e:OutOfMemoryError) {
                diagnostics.event("archive_sync_oom",results.size)
            } catch(e:Exception) {
                if(!cancelled()) diagnostics.event("archive_sync_error",results.size)
            } finally {
                if(cancelled()) diagnostics.event("archive_sync_cancelled",results.size)
                else {
                    val outcome=ArchiveRefresh.outcome(accessToken!=null,traversed,results.size,blocks.size,failed.size)
                    if(accessToken!=null && !traversed) failed.addAll(blocks.map { it.id }.filter { it !in results })
                    diagnostics.event(when(outcome) {
                        ArchiveRefresh.Outcome.CACHED -> "archive_cache_loaded"
                        ArchiveRefresh.Outcome.COMPLETE -> "archive_sync_finished"
                        ArchiveRefresh.Outcome.INCOMPLETE -> "archive_sync_incomplete"
                        ArchiveRefresh.Outcome.ABORTED -> "archive_sync_aborted"
                    },results.size,blocks.size.takeIf { it>0 })
                    publish(false)
                }
            }
        }
    }

    private fun refreshArchive() {
        if(autoWriting || actionsBlocked || saving || archiveState.syncing || workoutOpen || sessions.any { it.timing.running }) return
        supersedeBackgroundRead()
        fullArchiveRequested=true
        lastAttempt=0L
        refresh(interactive=true)
    }

    private fun archiveAfterRefresh(sheet:String,available:List<SheetTab>,value:String) {
        val force=fullArchiveRequested
        fullArchiveRequested=false
        loadArchive(sheet,available,value,force)
    }

    private fun cacheArchive(p:CachedPlan) {
        runCatching { archive.save(p) }.onFailure { diagnostics.event("archive_cache_failed") }
    }
    private fun fileAuthorization(picker:Boolean=false):AuthorizationRequest {
        val builder=AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveWorkbookExport.SCOPE)))
            .setOptOutIncludingGrantedScopes(true)
        if(picker) {
            builder.setPrompt(AuthorizationRequest.Prompt.CONSENT)
                .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_OAUTH_TRIGGER,"true")
                .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_MIMETYPES,
                    "application/vnd.google-apps.spreadsheet")
        }
        return builder.build()
    }

    private var picking=false
    private fun endPick(error:Boolean=false) {
        if(!picking) return
        picking=false;busy=false
        if(error) toast(R.string.picker_drive_failed)
    }
    private fun acceptPick(result:com.google.android.gms.auth.api.identity.AuthorizationResult) {
        if(!picking || isDestroyed) return
        val id=result.tokenResponseParams?.getString("picked_file_ids")
        val access=result.accessToken
        if(id.isNullOrBlank() || access.isNullOrBlank() ||
            SpreadsheetLink.parse(id)!=id || id.contains('/')) {
            endPick(true);return
        }
        endPick()
        if(!backupAllowed) { toast(R.string.plan_library_busy);return }
        refresh("https://docs.google.com/spreadsheets/d/"+id+"/edit",true,pickedAccess=access)
    }
    private val pickerLauncher=registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result->
        if(picking) {
            val data=result.data
            if(result.resultCode!=RESULT_OK || data==null) endPick()
            else runCatching { acceptPick(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data)) }
                .onFailure { endPick(true) }
        }
    }
    private fun pickSpreadsheet() {
        if(!backupAllowed || picking) { toast(R.string.plan_library_busy);return }
        if(!online()) { toast(R.string.offline_sync);return }
        picking=true;busy=true
        runCatching {
            Identity.getAuthorizationClient(this).authorize(fileAuthorization(true))
                .addOnSuccessListener { result->
                    if(!isDestroyed && picking) runCatching {
                        if(result.hasResolution()) {
                            val intent=requireNotNull(result.pendingIntent)
                            pickerLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
                        } else acceptPick(result)
                    }.onFailure { endPick(true) }
                }.addOnFailureListener { if(!isDestroyed) endPick(true) }
        }.onFailure { endPick(true) }
    }

    private val authLauncher=registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        try {
            val data=result.data
            if(data==null) failRefresh(R.string.auth_error)
            else authorized(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data).accessToken)
        } catch (_:Exception) { failRefresh(R.string.auth_error) }
    }
    private fun catalog(input:List<SheetTab>):List<SheetTab> =
        PlanSelection.blocks(input.map { BlockEntry(it.id,it.name) }).mapNotNull { b->input.firstOrNull { it.id==b.id } }
    private fun preferenceKey(id:String,suffix:String)="plan_"+PlanParser.digest(id)+"_"+suffix
    private fun updateBlockNotice(id:String,available:List<SheetTab>,baseline:List<SheetTab>) {
        val p=getPreferences(MODE_PRIVATE)
        val seenKey=preferenceKey(id,"seen")
        val unreadKey=preferenceKey(id,"unread")
        val seen=p.getStringSet(seenKey,null)?.mapNotNull { it.toIntOrNull() }?.toSet()
            ?: catalog(baseline).map { it.id }.toSet()
        val known=catalog(available).map { it.id }.toSet()
        val found=PlanSelection.newBlocks(seen,available.map { BlockEntry(it.id,it.name) })
        val unread=(p.getStringSet(unreadKey,emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()+found).intersect(known)
        p.edit().putStringSet(seenKey,(seen+known).map { it.toString() }.toSet()).putStringSet(unreadKey,unread.map { it.toString() }.toSet()).apply()
        newBlocks=unread
        if(found.isNotEmpty()) diagnostics.event("new_blocks_detected",found.size)
    }
    private fun acknowledgeBlocks() {
        sheetId?.let { getPreferences(MODE_PRIVATE).edit().remove(preferenceKey(it,"unread")).apply() }
        newBlocks=emptySet()
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putBoolean("app_intro_open",appIntroOpen)
        outState.putBoolean("app_intro_initial",appIntroInitial)
        videoTarget?.let { outState.putString("video_session",it.first);outState.putString("video_key",it.second) }
        trimTarget?.let {
            outState.putString("trim_session",it.session);outState.putString("trim_key",it.key)
            outState.putString("trim_original",it.original)
            outState.putBoolean("trim_setup_pending",videoSetupPending)
            outState.putBoolean("trim_explicit",videoTrimExplicit)
        }
        workbookExportTarget?.let { (id,original)->outState.putString("workbook_export_id",id);outState.putBoolean("workbook_export_original",original) }
        super.onSaveInstanceState(outState)
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString("workbook_export_id")?.let { workbookExportTarget=it to (savedInstanceState?.getBoolean("workbook_export_original") ?: false) }
        val videoSession=savedInstanceState?.getString("video_session")
        val videoKey=savedInstanceState?.getString("video_key")
        if(videoSession!=null && videoKey!=null) videoTarget=videoSession to videoKey
        val trimSession=savedInstanceState?.getString("trim_session")
        val trimKey=savedInstanceState?.getString("trim_key")
        val trimOriginal=savedInstanceState?.getString("trim_original")
        if(trimSession!=null && trimKey!=null && trimOriginal!=null) {
            trimTarget=TrimTarget(trimSession,trimKey,trimOriginal)
            videoSetupPending=savedInstanceState?.getBoolean("trim_setup_pending")==true
            videoTrimExplicit=savedInstanceState?.getBoolean("trim_explicit")==true
        }
        diagnostics.event("app_start")
        receiveWorkoutIntent(intent)
        local.observe(sessionObserver)
        link=getPreferences(MODE_PRIVATE).getString("sheet_link","").orEmpty()
        connectedTitle=getPreferences(MODE_PRIVATE).getString("connected_title","").orEmpty()
        loadVisibility()
        autoPaused=getPreferences(MODE_PRIVATE).getBoolean("auto_sync_paused",false)
        restEnabled=getPreferences(MODE_PRIVATE).getBoolean("rest_enabled",true)
        restAsked=getPreferences(MODE_PRIVATE).getBoolean("rest_asked",false)
        customTabs=getPreferences(MODE_PRIVATE).getBoolean("custom_tabs",false)
        offerVideoTrim=getPreferences(MODE_PRIVATE).getBoolean("video_offer_trim",true)
        prepareVideos=getPreferences(MODE_PRIVATE).getBoolean("video_prepare",true)
        videoSetupConfirmed=getPreferences(MODE_PRIVATE).getBoolean("video_setup_confirmed",false)
        if(videoSetupConfirmed) videoSetupPending=false
        videoRetentionDays=getPreferences(MODE_PRIVATE).getInt("video_retention_days",VideoRetention.DEFAULT_DAYS)
            .takeIf { it in VideoRetention.days } ?: VideoRetention.DEFAULT_DAYS
        val resumeIntro=savedInstanceState?.getBoolean("app_intro_open")==true
        val resumeInitial=savedInstanceState?.getBoolean("app_intro_initial")==true
        executor.execute {
            val saved=runCatching { local.all() }
            val hasArchives=runCatching { statisticsArchive.hasRetainedSources() }.getOrDefault(true)
            val cachedResult=runCatching { cache.read()?.let { it to projectionCache.get(it).projection } }
            val cachedPair=cachedResult.getOrNull()
            val cached=cachedPair?.first
            runOnUiThread {
                if(isDestroyed) return@runOnUiThread
                saved.onSuccess { publishSessions(it,schedule=false);maintainVideoCache(preload=true) }.onFailure { toast(R.string.local_save_error) }
                if(cached!=null && (link.isBlank() || SpreadsheetLink.parse(link)==cached.sheet)) {
                    sheetId=cached.sheet;chosen=cached.tab;tabs=cached.tabs;imported=cached.data;historicalNames=cached.names;projection=cachedPair?.second;selectedFetchedAt=cached.fetchedAt;offline=!online()
                    if(link.isBlank()) link="https://docs.google.com/spreadsheets/d/"+cached.sheet+"/edit"
                    newBlocks=getPreferences(MODE_PRIVATE).getStringSet(preferenceKey(cached.sheet,"unread"),emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
                    manualBlockId=getPreferences(MODE_PRIVATE).getString(preferenceKey(cached.sheet,"manual_block"),null)?.toIntOrNull()
                }
                cacheReady=true
                val existingData=link.isNotBlank() || cached!=null || sessions.isNotEmpty() || hasArchives
                val seen=TourPreferences.seen(this,AppIntroPolicy.DESTINATION,AppIntroPolicy.VERSION)
                val safeLoad=saved.isSuccess && cachedResult.isSuccess
                // After a skipped or finished demo, first-time users still need
                // the connection action. Keep the training default for existing data.
                if(safeLoad && !existingData && screen==1 && !workoutOpen) screen=0
                if(safeLoad && canOpenAppIntro()) {
                    if(resumeIntro) openAppIntro(resumeInitial)
                    else if(AppIntroPolicy.shouldAutoStart(seen,true,existingData,sessions.any { it.timing.running })) openAppIntro(true)
                }
                sheetId?.let { loadArchive(it,tabs,null) }
                sessionExecutor.execute { WorkoutNotification.sync(this) }
                if(resumed) { if(sessions.any { it.timing.running }) ensureWorkoutNotification();if(autoEnabled) { observeAutoNetwork();scheduleAutoSync(flush=true) };refresh() }
            }
        }
        setContent { Preview() }
    }
    override fun onResume() {
        super.onResume()
        resumed=true
        refreshHandler.removeCallbacks(refreshTick)
        if(cacheReady) { sessionExecutor.execute { WorkoutNotification.sync(this) };maintainVideoCache() }
        val pending=pendingReviewLink
        pendingReviewLink=null
        if(pending!=null && pending.first==sheetId) recheckReview(pending.second) else refresh()
        refreshHandler.postDelayed(refreshTick,refreshIntervalMs)
        if(cacheReady && autoEnabled) { observeAutoNetwork();scheduleAutoSync(flush=true) }
    }
    override fun onPause() {
        resumed=false
        refreshHandler.removeCallbacks(refreshTick);refreshHandler.removeCallbacks(autoTask)
        stopAutoNetwork()
        if(autoEnabled && !autoWriting) scheduleAutoSync(flush=true)
        super.onPause()
    }
    private fun online():Boolean {
        val cm=getSystemService(ConnectivityManager::class.java)
        return cm?.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)==true
    }
    private fun failRefresh(message:Int) {
        if(settings && request?.interactive==true) toast(message)
        busy=false;request=null;token=null;fullArchiveRequested=false;switchProgress=null;status=message;offline=imported!=null && !online()
        diagnostics.event("refresh_failed")
    }
    private fun refresh(url:String=link,interactive:Boolean=false,target:Int?=null,manualExport:ByteArray?=null,pickedAccess:String?=null) {
        if(backupBusy || !cacheReady || actionsBlocked || saving || url.isBlank()) return
        if(autoWriting || busy && !interactive) return
        // The archive already uses the network; automatic polling must not compete for quota.
        if(!interactive && archiveState.syncing && archiveJobNetwork) return
        val id=SpreadsheetLink.parse(url)?.takeUnless { WorkbookStore.isNative(it) }
        if(id==null) { if(interactive) status=R.string.picker_drive_failed;return }
        if(id!=sheetId && (statisticsImporting || statisticsLoading || detachedReviewLoading || archiveState.syncing)) {
            if(interactive) toast(R.string.plan_library_busy)
            return
        }
        if((workoutOpen || sessions.any { it.timing.running }) && imported!=null && (id!=sheetId || (target!=null && target!=chosen?.id))) {
            if(interactive) toast(R.string.finish_active_first);return
        }
        val now=SystemClock.elapsedRealtime()
        if(!interactive && lastAttempt>0 && now-lastAttempt<refreshIntervalMs) return
        // Active workouts intentionally use a frozen plan. Defer routine coach reads
        // until finish/abort; explicit refresh can still inspect the tab catalog.
        if(!interactive && id==sheetId && imported!=null && (workoutOpen || sessions.any { it.timing.running })) {
            deferredRefresh=true;return
        }
        if(!online()) { fullArchiveRequested=false;offline=imported!=null;status=R.string.offline_sync;return }
        if(interactive) supersedeBackgroundRead()
        lastAttempt=now
        val freeze=id==sheetId && imported!=null && (workoutOpen || sessions.any { it.timing.running })
        val priorId=sheetId ?: SpreadsheetLink.parse(link)
        // The connected source is already durable in Sheets. Export only
        // when replacing it, never on first connection or ordinary refresh.
        val replacing=priorId!=null && priorId!=id
        if(replacing && !interactive) return
        if(manualExport!=null && (!replacing || switchRecovery?.oldId!=priorId || switchRecovery?.url!=url)) return
        if(interactive && manualExport==null) switchRecovery=null
        val read=RefreshRequest(url,id,interactive,target,freeze,driveExport=replacing,manualExport=manualExport)
        request=read
        diagnostics.event(if(interactive) "connect_requested" else "auto_refresh_requested")
        busy=true;status=null
        if(interactive && (replacing || priorId==null)) switchProgress=OperationProgress(R.string.progress_authorize)
        if(pickedAccess!=null) { authorized(pickedAccess);return }
        val req=fileAuthorization()
        Identity.getAuthorizationClient(this).authorize(req)
            .addOnSuccessListener(this) { result ->
                if(request!==read || isDestroyed) return@addOnSuccessListener
                if(result.hasResolution()) {
                    val pending=result.pendingIntent
                    if(pending==null || request?.interactive!=true) failRefresh(R.string.reconnect_needed)
                    else authLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else authorized(result.accessToken)
            }.addOnFailureListener(this) { if(request===read && !isDestroyed) { diagnostics.event("authorization_failed");failRefresh(R.string.reconnect_needed) } }
    }
    private fun error(e:Exception): Int = when((e as? SheetsFailure)?.status) {
        401 -> R.string.reconnect_needed
        403,404 -> R.string.access_error
        else -> R.string.network_error
    }
    private fun authorized(value:String?) {
        val req=request ?: return
        if(value.isNullOrBlank()) { failRefresh(R.string.reconnect_needed);return }
        token=value
        diagnostics.event("authorization_granted")
        if(switchProgress!=null) switchProgress=OperationProgress(R.string.progress_plan_read)
        fun switchStep(stage:Int,n:Int=0,total:Int=0) = runOnUiThread {
            if(!isDestroyed && request===req && switchProgress!=null) switchProgress=OperationProgress(stage,n,total)
        }
        val same=req.id==sheetId
        val baseline=if(same) tabs else emptyList()
        val previousGrid=if(same) imported else null
        val previousTab=if(same) chosen else null
        val previousProjection=if(same) projection else null
        val previousNames=historicalNames
        val previousLink=link
        val previousSnapshot=if(!same) activeSnapshot() else null
        val reviewed=if(!same && archiveState.sheet==sheetId) archiveState.blocks.toMap() else emptyMap()
        val previousId=(sheetId ?: SpreadsheetLink.parse(link))?.takeIf { it!=req.id }
        val previousTitle=connectedTitle.ifBlank { getString(R.string.plan_library_current)+" · "+(previousSnapshot?.tab?.name ?: "") }
        val hadDeferred=deferredRefresh
        val manual=if(same) manualBlockId else null
        refreshJob=refreshExecutor.submit {
            val started=SystemClock.elapsedRealtime()
            try {
                val reader=SheetsReader(value) { code,ms->diagnostics.event(code,ms) }
                val result=reader.tabs(req.id,structureCache,req.interactive)
                val newTitle=reader.workbookTitle
                if(Thread.currentThread().isInterrupted) return@submit
                val blocks=catalog(result)
                if(blocks.isEmpty()) { runOnUiThread { if(!isDestroyed && request===req) failRefresh(R.string.no_tabs) };return@submit }
                diagnostics.event("tabs_loaded",result.size)
                val target=blocks.firstOrNull { it.id==(req.target ?: manual) } ?: blocks.first()
                if(req.freeze) {
                    runOnUiThread {
                        if(isDestroyed || request!==req) return@runOnUiThread
                        updateBlockNotice(req.id,result,baseline);tabs=result;busy=false;request=null;status=null;offline=false
                        deferredRefresh=true;diagnostics.event("refresh_grid_deferred")
                        if(!workoutOpen && sessions.none { it.timing.running }) refreshAfterWorkout()
                        else if(req.interactive) toast(R.string.refresh_deferred)
                        if(req.id==sheetId) archiveAfterRefresh(req.id,result,value)
                    }
                    return@submit
                }
                val fetchedAt=System.currentTimeMillis()
                val grid=reader.grid(req.id,target,compact=true)
                if(!GridDiscovery.hasBlockStructure(grid.grid)) {
                    structureCache.clear()
                    runOnUiThread { if(!isDestroyed && request===req) failRefresh(R.string.no_tabs) }
                    return@submit
                }
                if(Thread.currentThread().isInterrupted) return@submit
                if(!hadDeferred && req.target==null && req.url==previousLink && previousProjection!=null && grid==previousGrid && target==previousTab && result==baseline) {
                    if(req.interactive) previousProjection.log(diagnostics)
                    if(Thread.currentThread().isInterrupted) return@submit
                    val snapshot=CachedPlan(req.id,target,result,grid,previousNames,fetchedAt)
                    runOnUiThread {
                        if(isDestroyed || request!==req) return@runOnUiThread
                        busy=false;offline=false;request=null;status=null
                        selectedFetchedAt=fetchedAt
                        if(newTitle!=null) {
                            connectedTitle=newTitle
                            getPreferences(MODE_PRIVATE).edit().putString("connected_title",newTitle).apply()
                        }
                        executor.execute { cacheArchive(snapshot) }
                        diagnostics.event("refresh_unchanged")
                        archiveAfterRefresh(req.id,result,value)
                    }
                    return@submit
                }
                val names=history.capture(req.id,target.id,grid)
                val snapshot=CachedPlan(req.id,target,result,grid,names,fetchedAt)
                val parsed=projectionCache.get(snapshot).projection
                parsed.log(diagnostics)
                if(Thread.currentThread().isInterrupted) return@submit
                var archivedSource:StatisticsSource?=null
                if(req.driveExport) {
                    // Only the outgoing workbook is exported. Validate the incoming
                    // plan above, then retain the outgoing original before switching.
                    val oldId=requireNotNull(previousId)
                    switchStep(R.string.progress_xlsx_download)
                    diagnostics.event("plan_switch_outgoing_export_start")
                    val oldBytes=req.manualExport ?: DriveWorkbookExport.download(oldId,value)
                    diagnostics.event("plan_switch_outgoing_export_ready")
                    val oldTabs=reader.tabs(oldId)
                    var validatedSheets:List<WorkbookSheet>?=null
                    if(req.manualExport!=null) {
                        val prior=previousSnapshot?.takeIf { it.sheet==oldId } ?: throw ManualExportMismatch()
                        val freshOld=reader.grid(oldId,prior.tab,compact=true)
                        val decoded=XlsxWorkbook.read(oldBytes) { n,total->switchStep(R.string.progress_xlsx_read,n,total) }
                        validatedSheets=decoded
                        val book=decoded.filterNot { it.hidden }
                        val oldBlockNames=catalog(oldTabs).map { it.name }.toSet()
                        val match=book.singleOrNull { it.name==prior.tab.name }
                        if(!book.map { it.name }.toSet().containsAll(oldBlockNames) || match==null ||
                            !OutgoingWorkbookMatch.matches(freshOld.grid,match.grid)) throw ManualExportMismatch()
                        diagnostics.event("plan_switch_manual_verified")
                    }
                    if(Thread.currentThread().isInterrupted) return@submit
                    switchStep(R.string.progress_xlsx_read)
                    archivedSource=if(previousSnapshot!=null && previousSnapshot.sheet==oldId) {
                        statisticsArchive.retainCloud(statisticsArchive.connectedSnapshot(previousSnapshot,archive,previousTitle),oldBytes,oldTabs,
                            reviewed=reviewed,readProgress={n,total->switchStep(R.string.progress_xlsx_read,n,total)},
                            projectionProgress={n,total->switchStep(R.string.progress_projection,n,total)},
                            saving={switchStep(R.string.progress_archive_save)},validatedSheets=validatedSheets)
                    } else {
                        statisticsArchive.upgradeCloud(oldId,reader.workbookTitle ?: previousTitle,oldBytes,oldTabs,
                            readProgress={n,total->switchStep(R.string.progress_xlsx_read,n,total)},
                            projectionProgress={n,total->switchStep(R.string.progress_projection,n,total)},
                            saving={switchStep(R.string.progress_archive_save)})
                    }
                    switchStep(R.string.progress_plan_activate)
                    diagnostics.event("plan_library_archived")
                    diagnostics.event(if(req.manualExport==null) "drive_xlsx_saved" else "manual_xlsx_saved")
                } else if(previousId!=null) {
                    throw IllegalStateException("Plan switch requires explicit export")
                }
                if(Thread.currentThread().isInterrupted) return@submit
                diagnostics.event("grid_loaded",grid.grid.rows.size)
                runOnUiThread {
                    if(isDestroyed || request!==req) return@runOnUiThread
                    executor.execute { cacheArchive(snapshot) }
                    if(same && (workoutOpen || saving || sessions.any { it.timing.running })) {
                        updateBlockNotice(req.id,result,baseline);tabs=result;busy=false;request=null;status=null;offline=false
                        deferredRefresh=true;diagnostics.event("refresh_grid_deferred")
                        archiveAfterRefresh(req.id,result,value)
                        return@runOnUiThread
                    }
                    executor.execute { runCatching { cache.save(snapshot) }.onFailure { diagnostics.event("cache_save_failed") } }
                    updateBlockNotice(req.id,result,baseline)
                    if(!same || chosen?.id!=target.id) {
                        selectedDay=null;trainingWeek=null;workoutOpen=false;workoutId=null;detailContext=null;workoutColumn=null
                    }
                    manualBlockId=if(req.target!=null) target.id else if(same) manual?.takeIf { id->blocks.any { it.id==id } } else null
                    if(!same) switchRecovery=null
                    sheetId=req.id;link=req.url;tabs=result;chosen=target;historicalNames=names;imported=grid;projection=parsed;selectedFetchedAt=fetchedAt
                    connectedTitle=newTitle ?: if(same) connectedTitle else ""
                    if(!same) {
                        archivedSource?.let(::publishArchive)
                        if(settings && settingsSection==SettingsSection.ARCHIVES || screen==3) loadStatisticsSources()
                    }
                    if(!same || !autoEnabled) {
                        autoStatus=null;autoDeferred=false;autoAuthRequired=false;autoFailures=0;autoRetryAt=0;autoDirtySince=0
                        cleanGrid=null
                        refreshHandler.removeCallbacks(autoTask);stopAutoNetwork()
                    }
                    if(autoEnabled) {
                        if(req.interactive) autoAuthRequired=false
                        observeAutoNetwork()
                    }
                    getPreferences(MODE_PRIVATE).edit().putString("sheet_link",link).putString("connected_title",connectedTitle).putString(preferenceKey(req.id,"manual_block"),manualBlockId?.toString()).apply()
                    if(req.target!=null) { blockPicker=false }
                    busy=false;offline=false;request=null;status=null;deferredRefresh=false;switchProgress=null
                    if(req.target!=null) acknowledgeBlocks()
                    diagnostics.event("refresh_completed")
                    archiveAfterRefresh(req.id,result,value)
                    if(resumed && autoEnabled) scheduleAutoSync()
                }
            } catch(e:InterruptedException) {
                diagnostics.event("refresh_cancelled")
                runOnUiThread { if(!isDestroyed && request===req) failRefresh(R.string.network_error) }
            }
              catch(e:OutOfMemoryError) {
                diagnostics.event("load_oom")
                runOnUiThread { if(!isDestroyed && request===req) failRefresh(R.string.network_error) }
            } catch(e:Exception) {
                diagnostics.event("load_failed",(e as? SheetsFailure)?.status ?: (e as? DriveExportFailure)?.status)
                if(e is DriveExportFailure) diagnostics.event("drive_export_"+e.reason.code,e.status)
                if(e is ManualExportMismatch) diagnostics.event("plan_switch_manual_mismatch")
                runOnUiThread { if(!isDestroyed && request===req) {
                    if(req.driveExport && previousId!=null && (e is DriveExportFailure || e is ManualExportMismatch)) {
                        val message=when(e) {
                            is DriveExportFailure -> e.reason.message
                            else -> R.string.xlsx_manual_mismatch
                        }
                        switchRecovery=SwitchRecovery(req.url,previousId,message)
                        failRefresh(message)
                    } else failRefresh(error(e))
                } }
            } finally { diagnostics.event("refresh_ms",(SystemClock.elapsedRealtime()-started).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) }
        }
    }
    private fun open(tab:SheetTab) {
        if(autoWriting) return
        if(online()) { refresh(interactive=true,target=tab.id);return }
        if(actionsBlocked || saving || workoutOpen || sessions.any { it.timing.running }) return
        supersedeBackgroundRead()
        val sid=sheetId ?: return
        busy=true
        executor.execute {
            val result=runCatching {
                val p=archive.read(sid,tab) ?: error("No cached block")
                val parsed=projectionCache.get(p).projection
                cache.save(p)
                p to parsed
            }
            runOnUiThread {
                if(isDestroyed) return@runOnUiThread
                busy=false
                if(sheetId!=sid) return@runOnUiThread
                result.onSuccess { (p,parsed)->
                    chosen=p.tab;imported=p.data;historicalNames=p.names;projection=parsed;selectedFetchedAt=p.fetchedAt
                    selectedDay=null;trainingWeek=null;detailContext=null;workoutColumn=null;workoutId=null;workoutOpen=false
                    manualBlockId=tab.id;blockPicker=false;offline=true;status=null
                    getPreferences(MODE_PRIVATE).edit().putString(preferenceKey(sid,"manual_block"),tab.id.toString()).apply()
                    diagnostics.event("archive_block_opened_offline")
                    cleanGrid=null
                    if(autoEnabled) scheduleAutoSync()
                    loadArchive(sid,tabs,null)
                }.onFailure { toast(R.string.archive_not_cached) }
            }
        }
    }
    private fun refreshAfterWorkout() { scheduleAutoSync(flush=true);if(deferredRefresh) { lastAttempt=0;refresh() } }
    override fun onDestroy() { local.unobserve(sessionObserver);refreshHandler.removeCallbacks(refreshTick);refreshHandler.removeCallbacks(autoTask);stopAutoNetwork();archiveGeneration=++archiveEpoch;archiveJob?.cancel(true);archiveExecutor.shutdownNow();statisticsGeneration++;statisticsJob?.cancel(true);statisticsExecutor.shutdownNow();refreshJob?.cancel(true);refreshExecutor.shutdownNow();writeExecutor.shutdownNow();executor.shutdownNow();sessionExecutor.shutdown();super.onDestroy() }
    @Suppress("DEPRECATION")
    private fun fingerprint():String = runCatching {
        val cert=packageManager.getPackageInfo(packageName,android.content.pm.PackageManager.GET_SIGNATURES).signatures!!.first().toByteArray()
        MessageDigest.getInstance("SHA-1").digest(cert).joinToString(":") { "%02X".format(it.toInt() and 255) }
    }.getOrDefault("—")
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun Preview() {
        // Resume a pending sync when a competing local save or network action releases
        // its state. No timer is required to poll the busy flags.
        LaunchedEffect(autoDeferred,actionsBlocked,saving,autoWriting) {
            if(autoDeferred && !actionsBlocked && !saving && !autoWriting && resumed) runAutoSync()
        }
        LaunchedEffect(autoStatus,autoEnabled) {
            if(autoEnabled && (autoStatus==R.string.auto_sync_conflict || autoStatus==R.string.auto_sync_auth))
                autoStatus?.let { Toast.makeText(this@MainActivity,getString(it),Toast.LENGTH_LONG).show() }
        }
        val dark=isSystemInDarkTheme()
        val scheme=if(dark) darkColorScheme(primary=Color(0xFFF0C064),onPrimary=Color(0xFF251B08),background=Color(0xFF202226),surface=Color(0xFF202226),surfaceVariant=Color(0xFF30333A),onSurfaceVariant=Color(0xFFC9CBD1),outline=Color(0xFF858891),outlineVariant=Color(0xFF50535C),surfaceContainer=Color(0xFF292C32),surfaceContainerHigh=Color(0xFF30333A),surfaceContainerHighest=Color(0xFF393D45))
            else lightColorScheme(primary=Color(0xFF765600),background=Color(0xFFF5F6F8),surface=Color(0xFFF5F6F8),surfaceVariant=Color(0xFFFFFFFF),outlineVariant=Color(0xFFDADCE2),surfaceContainer=Color(0xFFEBEDF1),surfaceContainerHigh=Color(0xFFE7E9EE),surfaceContainerHighest=Color(0xFFDFE2E8))
        MaterialTheme(colorScheme=scheme) {
            val appState=rememberSaveableStateHolder()
            if(appIntroOpen) {
                // Real screens are not composed under the guide. Only the
                // isolated sample receives input; a live workout takes priority.
                LaunchedEffect(sessions) {
                    if(sessions.any { it.timing.running }) { appIntroOpen=false;appIntroInitial=false }
                }
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) { AppIntro(::closeAppIntro) }
            } else appState.SaveableStateProvider("real-app") {
            Surface(modifier=Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
                trimTarget?.let { target->
                    val s=sessions.singleOrNull { it.id==target.session }
                    if(s!=null && s.videoFor(target.key)==target.original) {
                        if(videoSetupPending) VideoSetupDialog(currentVideoOptions(),onSave={finishVideoSetup(it)},onLater={finishVideoSetup(null)})
                        else VideoTrimDialog(target.original,s.trimFor(target.key),saving,
                            onApply={ saveVideoTrim(target,it) },onLater={ trimTarget=null })
                    }
                }
                val archiveSettings=settings && settingsSection==SettingsSection.ARCHIVES
                LaunchedEffect(screen,settings,settingsSection) {
                    if(!archiveSettings) closeDetachedReview()
                    if((screen==3 && !settings) || archiveSettings) loadStatisticsSources()
                    if(screen==4) loadCompetitions()
                }
                val stateHolder=rememberSaveableStateHolder()
                var feedbackDay by rememberSaveable { mutableStateOf<String?>(null) }
                var calendarWorkoutId by rememberSaveable { mutableStateOf<String?>(null) }
                fun navigateUp() {
                    when {
                        settings -> {
                            if(settingsSection==SettingsSection.ARCHIVES && plansOpenedFromPlan) {
                                plansOpenedFromPlan=false;settingsSection=SettingsSection.ROOT;settings=false
                            } else if(settingsSection==SettingsSection.ROOT) settings=false
                            else settingsSection=SettingsSection.ROOT
                        }
                        screen==2 && feedbackDay!=null -> feedbackDay=null
                        screen==4 && calendarWorkoutId!=null -> calendarWorkoutId=null
                        detailContext!=null -> detailContext=null
                        screen==1 && workoutOpen -> workoutOpen=false
                        screen==0 && blockPicker -> blockPicker=false
                        else -> { screen=1;workoutOpen=false }
                    }
                    scheduleAutoSync(flush=true)
                }
                BackHandler(settings || detailContext!=null || (screen==1 && workoutOpen) || screen!=1) { navigateUp() }
                if(settings) { SettingsView(::navigateUp); return@Surface }
                val data=imported
                val discovery=projection?.discovery
                val groups=remember(discovery) { discovery?.days?.flatMap { it.weeks }?.groupBy { it.startColumn }?.values?.map { list->list.firstOrNull { it.publication==Publication.AVAILABLE } ?: list.first() }.orEmpty() }
                val allDays=projection?.days.orEmpty()
                val sessionIndex=remember(sessions) { sessions.groupBy { it.context to it.planFingerprint } }
                val allItems=remember(allDays,sessionIndex,chosen,sheetId) {
                    val sid=sheetId;val tab=chosen
                    if(sid==null || tab==null) emptyList() else allDays.map { (n,p)->
                        val ctx=LocalSession.context(sid,tab.id,p)
                        TrainingDayItem(p,ctx,n,sessionIndex[ctx to p.fingerprint]?.firstOrNull()?.withPlan(p))
                    }
                }
                val visibleSessions=remember(sessions,hiddenPlans,sheetId) {
                    val hiddenScopes=hiddenPlans.filter { it!=sheetId }.map(PlanParser::digest).toSet()
                    sessions.filter { it.timing.running || it.sheetScope !in hiddenScopes }
                }
                val feedbackSessions=remember(sessions,allItems) {
                    val index=allItems.mapNotNull { it.session }.associateBy { it.id }
                    sessions.map { index[it.id] ?: it }
                }
                val defaultWeek=remember(groups) { PlanSelection.newestWeek(groups) }
                val activeNumber=groups.firstOrNull { it.startColumn==defaultWeek }?.number
                val weekStatuses=remember(groups,discovery,allItems,chosen,tabs,activeNumber) {
                    val items=allItems.associateBy { it.plan.day.headerRow to it.plan.week.startColumn }
                    val olderBlock=catalog(tabs).indexOfFirst { it.id==chosen?.id }>0
                    groups.associate { w->
                    val evidence=discovery?.days.orEmpty().map { d->
                        val pub=d.publicationAt(w.startColumn)
                        items[d.headerRow to w.startColumn]?.evidence ?: DayEvidence(pub)
                    }
                    w.startColumn to WeekStatusPolicy.status(evidence,olderBlock || (activeNumber!=null && w.number<activeNumber))
                }
                }
                val itemsByWeek=remember(allItems) { allItems.groupBy { it.plan.week.startColumn } }
                val publicationsByWeek=remember(discovery,groups) { groups.associate { w->
                    w.startColumn to discovery?.days.orEmpty().map { d->d.title to (d.publicationAt(w.startColumn)) }
                } }
                val sortedGroups=remember(groups) { groups.sortedWith(compareByDescending<WeekPreview>{it.number}.thenByDescending{it.startColumn}) }
                val trainingColumn=trainingWeek?.takeIf { c->groups.any { it.startColumn==c } } ?: defaultWeek
                val weekItems=itemsByWeek[trainingColumn].orEmpty()
                val running=remember(sessions) { sessions.filter { it.timing.running } }
                val day=discovery?.days?.firstOrNull { it.headerRow==selectedDay }
                val week=day?.weeks?.firstOrNull { it.startColumn==workoutColumn && it.publication==Publication.AVAILABLE }
                val plan=remember(allDays,day,week) { allDays.firstOrNull { (_,p)->p.day.headerRow==day?.headerRow && p.week.startColumn==week?.startColumn }?.second }
                val context=remember(plan,chosen,sheetId) { if(plan!=null && chosen!=null && sheetId!=null) LocalSession.context(sheetId!!,chosen!!.id,plan) else null }
                val scope=remember(sheetId) { sheetId?.let(PlanParser::digest).orEmpty() }
                val saved=if(context!=null && plan!=null) sessions.firstOrNull { it.context==context && it.planFingerprint==plan.fingerprint && (workoutId==null || it.id==workoutId) } else null
                val fresh=remember(context,plan?.fingerprint) { if(context!=null && plan!=null) LocalSession.fresh(context,chosen!!.name,(discovery!!.days.indexOf(day)+1).coerceAtLeast(1),plan) else null }
                val active=remember(saved,fresh,workoutId,plan,scope) { (saved ?: fresh?.takeIf { workoutId==null })?.let { if(plan!=null) it.withPlan(plan) else it }?.let { if(it.sheetScope.isBlank()) it.copy(sheetScope=scope) else it } }
                val historyOrder=remember(tabs) { HistoryBlockOrder(tabs.map { BlockEntry(it.id,it.name) }) }
                var workoutHistory by remember(sheetId) { mutableStateOf<List<HistoryEntry>>(emptyList()) }
                var workoutNotes by remember(sheetId) { mutableStateOf<List<WorkoutNoteHistory>>(emptyList()) }
                LaunchedEffect(workoutOpen,sessions,sheetId,chosen,projection,archiveState.blocks) {
                    if(workoutOpen) {
                        val map=if(archiveState.sheet==sheetId) archiveState.blocks.toMutableMap() else mutableMapOf()
                        val selected=chosen;val projected=projection
                        if(selected!=null && projected!=null) map[selected.id]=ArchivedBlock(selected,projected,0)
                        val snapshot=sessions;val sid=sheetId
                        val (entries,notes)=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { historyEntries(snapshot,sid,map.values.toList()) to workoutNoteEntries(snapshot,sid,map.values.toList()) }
                        workoutHistory=entries;workoutNotes=notes
                    } else { workoutHistory=emptyList();workoutNotes=emptyList() }
                }
                val priorActuals=remember(plan,allItems) {
                    if(plan==null || plan.previous.isEmpty()) emptyMap() else {
                        val prior=allItems.singleOrNull { it.plan.day.headerRow==plan.day.headerRow && it.plan.week.number==plan.week.number-1 }
                        val oldSession=prior?.session
                        if(oldSession==null) emptyMap() else plan.exercises.flatMap { e->
                            val old=plan.prior(e)?.takeIf { ExerciseNames.sameExercise(it.name,e.name) && it.layout==e.layout && !it.countMismatch && !e.countMismatch }
                            if(old==null || plan.exercises.count { ExerciseNames.sameExercise(it.name,e.name) }!=1 || plan.previous.count { ExerciseNames.sameExercise(it.name,e.name) }!=1) emptyList()
                            else e.sets.mapNotNull { s->
                                val previous=old.sets.getOrNull(s.index-1) ?: return@mapNotNull null
                                val key=WorkoutChecklist.key(old,previous)
                                if(key in oldSession.reopenedKeys) WorkoutChecklist.key(e,s) to null
                                else oldSession.sets[key]?.takeIf { ExerciseNames.sameExercise(it.name,e.name) && it.number==s.index && it.total==old.sets.size }?.let { WorkoutChecklist.key(e,s) to it.actual }
                            }
                        }.toMap()
                    }
                }
                val persistentNotes=remember(sessions,scope,active) {
                    (sessions.filter { scope.isNotBlank() && it.sheetScope==scope }+listOfNotNull(active)).flatMap { it.personalNotes.entries }.groupBy { it.key }.mapValues { (_,entries)->entries.maxBy { it.value.updated }.value }
                }
                var planMenu by remember { mutableStateOf(false) }
                var autoRetry by remember { mutableStateOf(false) }
                var readNotice by remember { mutableStateOf<Int?>(null) }
                var help by remember { mutableStateOf(false) }
                var abortTarget by remember { mutableStateOf<LocalSession?>(null) }
 
                
                val detail=allItems.firstOrNull { it.context==detailContext }
                val startBlocked=saving || actionsBlocked
                fun startItem(item:TrainingDayItem) {
                    if(startBlocked || item.plan.week.legacy) return
                    val previous=item.session
                    val baseSession=(previous ?: LocalSession.fresh(item.context,chosen?.name.orEmpty(),item.dayNumber,item.plan)).let { if(it.sheetScope.isBlank()) it.copy(sheetScope=scope) else it }
                    fun show(id:String?) {
                        selectedDay=item.plan.day.headerRow;workoutColumn=item.plan.week.startColumn
                        workoutId=id;workoutOpen=true;detailContext=null;screen=1
                    }
                    if(item.complete || item.importedFull || baseSession.timing.running) show(previous?.id)
                    else if(running.isEmpty()) saveTimingSession(baseSession.withPlan(item.plan).copy(timing=baseSession.timing.start(System.currentTimeMillis()))) { ok->
                        if(ok) { diagnostics.event("workout_started");show(baseSession.id);ensureWorkoutNotification() }
                    }
                }
                fun reopen(s:LocalSession) {
                    val item=allItems.firstOrNull { it.session?.id==s.id }
                    settings=false;screen=1;detailContext=null;blockPicker=false
                    if(item!=null) {
                        trainingWeek=item.plan.week.startColumn
                        selectedDay=item.plan.day.headerRow;workoutColumn=item.plan.week.startColumn
                        workoutId=s.id;workoutOpen=true
                    } else { workoutOpen=false;workoutId=null }
                }
                LaunchedEffect(requestedWorkout,sessions,allItems,cacheReady) {
                    val req=requestedWorkout ?: return@LaunchedEffect
                    if(!cacheReady) return@LaunchedEffect
                    val target=sessions.firstOrNull { it.id==req.first && it.timing.running && it.timing.startedAt==req.second }
                    if(target!=null) {
                        reopen(target)
                        if(requestedEnd) finishTarget=target.id
                        val match=allItems.firstOrNull { it.session?.id==target.id }
                        if(target.progressKeys==null && match!=null && !saving) saveSession(target.withPlan(match.plan))
                    }
                    requestedWorkout=null;requestedEnd=false
                }
                val finishing=sessions.firstOrNull { it.id==finishTarget && it.timing.running }
                if(finishing!=null) {
                    var rpe by remember(finishing.id) { mutableStateOf(finishing.rpe) }
                    val valid=SessionDraft(finishing.id,finishing.dayNumber,sessionRpe=PlanParser.decimal(rpe)).canFinish()
                    AlertDialog(onDismissRequest={finishTarget=null},title={FeatureTitle(stringResource(R.string.finish_session),R.string.help_training)},
                        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            val progress=allItems.firstOrNull { it.session?.id==finishing.id }?.let { it.recorded to it.total } ?: finishing.progress()
                            if(progress!=null && progress.first<progress.second) Text(stringResource(R.string.incomplete_session),color=MaterialTheme.colorScheme.error)
                            OutlinedTextField(rpe,{rpe=it.take(6)},label={Text("Session RPE")},singleLine=true)
                        }},confirmButton={TextButton(enabled=valid&&!saving,onClick={
                            saveTimingSession(finishing.copy(rpe=rpe,finished=true,timing=finishing.timing.finish(System.currentTimeMillis()))) { ok->
                                if(ok){finishTarget=null;workoutOpen=false;workoutId=null;diagnostics.event("session_finished");refreshAfterWorkout()}
                            }
                        }){Text(stringResource(R.string.save))}},
                        dismissButton={TextButton(onClick={finishTarget=null}){Text(stringResource(android.R.string.cancel))}})
                }
                if(autoRetry) {
                    AlertDialog(onDismissRequest={autoRetry=false},title={FeatureTitle(stringResource(R.string.sync_details),R.string.help_train_sync_body)},
                        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            val current=syncWarnings.filter { it.sheet==sheetId && it.tab==chosen }
                            if(current.isEmpty()) Text(stringResource(R.string.sync_unknown))
                            current.forEach { item->
                                val issue=item.issue
                                val suffix=if(issue.setNumber!=null) stringResource(R.string.sync_set_number,issue.setNumber.toString()) else ""
                                Text(item.label+if(suffix.isEmpty()) "" else " "+suffix,style=MaterialTheme.typography.titleSmall)
                                Text(stringResource(when(issue.reason) {
                                    "duration" -> R.string.sync_duration
                                    "ambiguous" -> R.string.sync_ambiguous
                                    "prescription" -> R.string.sync_prescription
                                    "roundtrip" -> R.string.sync_format
                                    "target_weight" -> R.string.sync_weight
                                    "remote_slot" -> R.string.sync_group
                                    "session_rpe_destination","session_rpe_conflict" -> R.string.sync_score
                                    "note" -> R.string.sync_note
                                    "layout" -> R.string.sync_layout
                                    "identity" -> R.string.sync_identity
                                    "destination" -> R.string.sync_destination
                                    else -> R.string.sync_unknown
                                }))
                                if(issue.range.isNotEmpty()) TextButton(onClick={
                                    val uri=Uri.parse("https://docs.google.com/spreadsheets/d/"+item.sheet+"/edit#gid="+item.tab.id+"&range="+issue.range)
                                    runCatching { startActivity(Intent(Intent.ACTION_VIEW,uri)) }.onFailure { toast(R.string.network_error) }
                                }) { Text(stringResource(R.string.sync_open_range,issue.range)) }
                            }
                            Text(stringResource(R.string.auto_sync_retry_info),style=MaterialTheme.typography.bodySmall)
                            TextButton(enabled=!autoWriting && !actionsBlocked && !saving,onClick={autoRetry=false;refresh(interactive=true)}) {
                                Text(stringResource(R.string.refresh_plan))
                            }
                        }},
                        confirmButton={TextButton(enabled=!autoWriting && !actionsBlocked && !saving,onClick={autoRetry=false;retryAutoSync()}) {
                            Text(stringResource(R.string.auto_sync_now))
                        }},
                        dismissButton={TextButton(onClick={autoRetry=false}){Text(stringResource(android.R.string.cancel))}})
                }
                if(help) GrizzlyHelpDialog(overview=when(screen){0->R.string.help_plan;1->R.string.help_training;2->R.string.help_feedback;3->R.string.help_statistics;4->R.string.help_calendar;else->R.string.help_plan},onClose={help=false})
                abortTarget?.let { s->AlertDialog(onDismissRequest={abortTarget=null},title={Text(stringResource(R.string.abort_workout))},text={Text(stringResource(R.string.abort_workout_info))},confirmButton={TextButton(enabled=!saving,onClick={saveTimingSession(s.abort()) { ok->if(ok){abortTarget=null;workoutOpen=false;workoutId=null;detailContext=null;diagnostics.event("workout_aborted");refreshAfterWorkout()} }}){Text(stringResource(R.string.abort_workout),color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={abortTarget=null}){Text(stringResource(android.R.string.cancel))}}) }
                val changed=context!=null && plan!=null && sessions.any { it.context==context && it.planFingerprint!=plan.fingerprint }
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    val isWorkout=screen==1 && workoutOpen && plan!=null && active!=null && data!=null
                    val isDetail=screen==1 && detail!=null
                    val isBlockPicker=screen==0 && blockPicker
                    val feedbackDetail=if(screen==2) feedbackSessions.firstOrNull { it.id==feedbackDay } else null
                    val calendarWorkout=if(screen==4) sessions.firstOrNull { it.id==calendarWorkoutId && it.finished && it.timing.endedAt!=null } else null
                    val nested=isWorkout || isDetail || isBlockPicker || feedbackDetail!=null || calendarWorkout!=null
                    val title=when {
                        calendarWorkout!=null -> calendarWorkout.day
                        feedbackDetail!=null -> feedbackDetail.day
                        isDetail -> detail!!.plan.day.title
                        isWorkout -> plan!!.day.title
                        isBlockPicker -> stringResource(R.string.training_blocks)
                        screen==0 -> chosen?.name ?: stringResource(R.string.nav_plan)
                        screen==1 -> stringResource(R.string.nav_training)
                        screen==2 -> stringResource(R.string.feedback)
                        screen==3 -> stringResource(R.string.stats_title)
                        screen==4 -> stringResource(R.string.calendar_title)
                        else -> stringResource(R.string.history)
                    }
                    // Keep the compact Offline subtitle on the root. Nested screens
                    // and connection errors use an on-demand notice, not a banner.
                    val offlineSubtitle=!nested && !chosen?.name.isNullOrBlank() && offline
                    val readIssue=status?.takeUnless { it==R.string.offline_sync && offlineSubtitle }
                        ?: R.string.offline_sync.takeIf { offline && !offlineSubtitle }
                    readNotice?.let { message ->
                        AlertDialog(onDismissRequest={readNotice=null},title={FeatureTitle(stringResource(R.string.plan_connection),R.string.help_archives)},
                            text={Text(stringResource(message))},
                            confirmButton={TextButton(onClick={readNotice=null}) { Text(stringResource(android.R.string.ok)) }})
                    }
                    GrizzlyTopBar(title,onUp=if(nested) ::navigateUp else null,branded=!nested,blockName=chosen?.name,offline=offline) {
                        if(readIssue!=null) {
                            IconButton(onClick={readNotice=readIssue}) {
                                Icon(painterResource(R.drawable.ic_review_warning),stringResource(readIssue),
                                    tint=if(readIssue==R.string.offline_sync) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                            }
                        }
                        val syncIssue=autoStatus
                        if(autoEnabled && (screen==0 || screen==1) && (syncIssue==R.string.auto_sync_conflict || syncIssue==R.string.auto_sync_auth)) {
                            IconButton(enabled=!autoWriting && !actionsBlocked && !saving,onClick={
                                if(syncIssue==R.string.auto_sync_conflict) autoRetry=true
                                else { autoRetryAt=0;runAutoSync(interactive=true) }
                            }) {
                                Icon(painterResource(R.drawable.ic_review_warning),stringResource(syncIssue!!),tint=MaterialTheme.colorScheme.error)
                            }
                        }
                        if(screen==0 && !isBlockPicker && chosen!=null) IconButton(onClick={blockPicker=true}) {
                            Icon(painterResource(R.drawable.ic_layers),stringResource(R.string.choose_block))
                        }
                        Box {
                            IconButton(onClick={planMenu=true}) { Icon(painterResource(R.drawable.ic_more),stringResource(R.string.more_options)) }
                            DropdownMenu(expanded=planMenu,onDismissRequest={planMenu=false}) {
                                if(screen==0 || screen==1) {
                                    DropdownMenuItem(text={Text(stringResource(R.string.refresh_plan))},onClick={planMenu=false;refresh(interactive=true)},enabled=link.isNotBlank()&&!autoWriting&&!actionsBlocked&&!saving)
                                    DropdownMenuItem(text={Text(stringResource(R.string.archive_refresh))},onClick={planMenu=false;refreshArchive()},enabled=link.isNotBlank()&&!autoWriting&&!actionsBlocked&&!saving && !archiveState.syncing && running.isEmpty() && !workoutOpen)
                                     
                                    if(autoEnabled) DropdownMenuItem(text={Text(stringResource(R.string.auto_sync_now))},
                                        onClick={planMenu=false;if(autoStatus==R.string.auto_sync_conflict) autoRetry=true else {autoRetryAt=0;runAutoSync(interactive=true)}},
                                        enabled=!autoWriting && !actionsBlocked && !saving)
                                    HorizontalDivider()
                                }
                                if(isWorkout && active?.timing?.running==true) DropdownMenuItem(text={Text(stringResource(if(active.timing.paused) R.string.workout_resume else R.string.workout_pause))},onClick={planMenu=false;changeWorkoutPause(active)},enabled=!saving)
                                if(isWorkout && active?.timing?.running==true) DropdownMenuItem(text={Text(stringResource(R.string.abort_workout),color=MaterialTheme.colorScheme.error)},onClick={planMenu=false;abortTarget=active},enabled=!saving)
                                if(screen==3) DropdownMenuItem(text={Text(stringResource(R.string.stats_data_info))},onClick={planMenu=false;statsCoverageRequest=SystemClock.elapsedRealtime().coerceAtLeast(1L)})
                                DropdownMenuItem(text={Text(stringResource(R.string.help_title))},onClick={planMenu=false;help=true})
                                DropdownMenuItem(text={Text(stringResource(R.string.intro_title))},enabled=canOpenAppIntro(),
                                    onClick={planMenu=false;openAppIntro()})
                                DropdownMenuItem(text={Text(stringResource(R.string.settings))},onClick={planMenu=false;plansOpenedFromPlan=false;settingsSection=SettingsSection.ROOT;settings=true})
                            }
                        }
                    }
                    if(!isWorkout) running.firstOrNull()?.let { s->
                        val progress=allItems.firstOrNull { it.session?.id==s.id }?.let { it.recorded to it.total } ?: s.progress()
                        RunningWorkoutBar(s,progress) { reopen(s) }
                    }
                    val pullEnabled=screen in 0..1 && !nested && link.isNotBlank()
                    val operation=longOperation()
                    if(operation!=null) OperationProgressBar(operation)
                    else if(backgroundRead || pendingWrite!=null || (busy && (imported==null || (request?.interactive==true && !pullEnabled)))) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    PlanRefreshContainer(enabled=pullEnabled,refreshing=busy && request?.interactive==true,
                        onRefresh={if(!autoWriting && !actionsBlocked && !saving) refresh(interactive=true)},modifier=Modifier.weight(1f).fillMaxWidth()) {
                    stateHolder.SaveableStateProvider(if(screen==4 && calendarWorkout!=null) "calendar-detail" else screen) {
                    when {
                        screen==1 && detail!=null -> PlanDayDetail(detail,startBlocked,running.any { it.id!=detail.session?.id },
                            {startItem(detail)})
                        screen==1 && workoutOpen && plan!=null && active!=null && data!=null -> WorkoutScreen(plan,active,data.links,persistentNotes,changed,saving,{ s->saveSession(s) },{ s,done->saveSession(s,done) },{ s,done->saveTimingSession(s,done) },
                            ::openExerciseLink,
                            ::selectVideoKey,{ feedbackDay=active.id;screen=2;workoutOpen=false;scheduleAutoSync(flush=true) },::copyText,{ event->diagnostics.event(event) },{changeWorkoutPause(active)},
                            {workoutOpen=false;workoutId=null;refreshAfterWorkout()},Modifier.fillMaxSize().padding(horizontal=12.dp),restEnabled,restAsked,::setRestPreference,workoutHistory,workoutNotes,priorActuals,chosen?.id,data.grid,historyOrder)
                        screen==1 -> TrainingWeekScreen(chosen?.name.orEmpty(),groups,trainingColumn,weekItems,running,saving||actionsBlocked,
                            {col->trainingWeek=col},
                            {item->detailContext=item.context;workoutOpen=false},
                            {screen=0},
                            {s,rpe->saveTimingSession(s.copy(rpe=rpe,finished=true,timing=s.timing.finish(System.currentTimeMillis()))) { if(it) {diagnostics.event("session_finished");refreshAfterWorkout()} }},
                            {s->abortTarget=s},Modifier.fillMaxSize(),weekStatuses)
                        screen==2 -> FeedbackScreen(feedbackSessions,saving||pendingWrite!=null,feedbackDay,{feedbackDay=it},::archiveFeedback,{ s,done->saveSession(s,done) },::selectVideo,::editVideoTrim,::videoStatus,::shareFeedback,::copyText,Modifier.fillMaxSize())
                         screen==4 && calendarWorkout!=null -> CalendarWorkoutDetail(calendarWorkout,Modifier.fillMaxSize())
                        screen==4 -> CalendarScreen(visibleSessions,calendarMeets,calendarBusy,calendarLoadFailed,::loadCompetitions,{calendarWorkoutId=it},
                            {meet,done->mutateCompetition({competitionStore.save(meet)},done)},
                            {id,done->mutateCompetition({competitionStore.delete(id)},done)},Modifier.fillMaxSize())
                        screen==3 -> StatisticsScreen(visibleSessions,sheetId,chosen,projection,archiveState,statisticsSources.filter { PlanLibraryPolicy.visible(it.id,sheetId,hiddenPlans) },statisticsLoading,Modifier.fillMaxSize(),statsCoverageRequest)
                        else -> LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) {
                            if(data==null && tabs.isEmpty()) item {
                                EmptyPlanContent(::openPlanLibraryFromPlan,enabled=!autoWriting&&!actionsBlocked)
                            }
                            if(tabs.isNotEmpty() && (blockPicker || chosen==null)) {
                                item {
                                    Column(Modifier.padding(horizontal=12.dp)) {
                                        TextButton(onClick={
                                            manualBlockId=null
                                            sheetId?.let { getPreferences(MODE_PRIVATE).edit().remove(preferenceKey(it,"manual_block")).apply() }
                                            blockPicker=false;lastAttempt=0;refresh(interactive=true)
                                        },enabled=!autoWriting&&!actionsBlocked&&running.isEmpty()) {Text(stringResource(R.string.auto_latest_block))}
                                    }
                                }
                                items(catalog(tabs),key={"block:"+it.id},contentType={"block"}) { tab->
                                    Card(onClick={
                                        if(tab.id==chosen?.id) { manualBlockId=tab.id;sheetId?.let { getPreferences(MODE_PRIVATE).edit().putString(preferenceKey(it,"manual_block"),tab.id.toString()).apply() };blockPicker=false;acknowledgeBlocks() }
                                        else open(tab)
                                    },enabled=!autoWriting&&!actionsBlocked&&(running.isEmpty()||chosen?.id==tab.id),modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp)) {
                                        Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                                            Text(tab.name,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                                            if(tab.id==chosen?.id) Icon(painterResource(R.drawable.ic_done),null,tint=MaterialTheme.colorScheme.primary)
                                            if(tab.id in newBlocks) Badge()
                                            Icon(painterResource(R.drawable.ic_chevron_right),null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            } else if(data!=null && discovery!=null && chosen!=null) {
                                item {
                                    PlanRootHeader(chosen?.name.orEmpty(),connectedTitle,newBlocks.size,::openPlanLibraryFromPlan)
                                }
                                if(groups.isEmpty()) item { Text(stringResource(R.string.unsupported),modifier=Modifier.padding(horizontal=12.dp)) }
                                items(sortedGroups,key={"week:"+it.startColumn},contentType={"week"}) { w->
                                    val ds=itemsByWeek[w.startColumn].orEmpty()
                                    val pubs=publicationsByWeek[w.startColumn].orEmpty()
                                    Box(Modifier.padding(horizontal=12.dp)) {
                                        WeekCard(w,ds,pubs,weekStatuses[w.startColumn] ?: WeekStatus.UPCOMING,w.startColumn==defaultWeek) {
                                            trainingWeek=w.startColumn
                                            detailContext=null;workoutOpen=false;workoutId=null
                                            screen=1
                                            diagnostics.event("plan_week_opened",w.number)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                    }
                    if(!nested) GrizzlyBottomNavigation(screen,onSelect={index->
                        detailContext=null;feedbackDay=null;calendarWorkoutId=null
                        if(index==1 && screen==1) workoutOpen=false
                        if(index==0){if(screen!=0){blockPicker=false};acknowledgeBlocks();workoutOpen=false}
                        screen=index;diagnostics.event("navigation_changed",index);scheduleAutoSync(flush=true)
                    },newBlocks=newBlocks.size)
                }
            }
            }
        }
    }

    @Composable private fun Links(urls:List<String>) {
        for(url in urls.distinct()) TextButton(onClick={
            runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }
                .onSuccess { diagnostics.event("exercise_link_opened") }
                .onFailure { diagnostics.event("exercise_link_failed") }
        }) { Text(stringResource(R.string.open_link)) }
    }
    @Composable private fun SettingsView(onUp:()->Unit) {
        var settingsHelp by rememberSaveable { mutableStateOf(false) }
        var activeReview by rememberSaveable { mutableStateOf(false) }
        var restoreConfirm by rememberSaveable { mutableStateOf(false) }
        switchRecovery?.takeIf { settingsSection==SettingsSection.ARCHIVES && !busy && !backupBusy }?.let { recovery->
            AlertDialog(onDismissRequest={switchRecovery=null},title={FeatureTitle(stringResource(R.string.plan_switch_export_error),R.string.help_archives)},
                text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(recovery.message))
                    Text(stringResource(R.string.plan_switch_manual_help))
                    OutlinedButton(onClick={openOutgoingDownload(recovery)},modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.plan_switch_download_old)) }
                    OutlinedButton(onClick={chooseOutgoingWorkbook(recovery)},enabled=backupAllowed,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.plan_switch_choose_old)) }
                }},
                confirmButton={TextButton(enabled=backupAllowed,onClick={refresh(recovery.url,true)}) { Text(stringResource(R.string.plan_switch_retry)) }},
                dismissButton={TextButton(onClick={switchRecovery=null}) { Text(stringResource(android.R.string.cancel)) }})
        }
        if(backupBusy && !backupExporting) AlertDialog(onDismissRequest={},title={Text(stringResource(R.string.backup_working))},
            text={backupProgress?.let { OperationProgressBar(it) } ?: LinearProgressIndicator(Modifier.fillMaxWidth())},confirmButton={})
        if(restoreConfirm) AlertDialog(onDismissRequest={restoreConfirm=false},title={Text(stringResource(R.string.backup_import))},
            text={Text(stringResource(R.string.backup_restore_confirm))},
            confirmButton={TextButton(enabled=backupAllowed,onClick={restoreConfirm=false;importBackup.launch(arrayOf("application/zip","application/json","text/plain","application/octet-stream"))}){Text(stringResource(R.string.backup_import))}},
            dismissButton={TextButton(onClick={restoreConfirm=false}){Text(stringResource(android.R.string.cancel))}})
        var capacity by remember { mutableIntStateOf(diagnostics.capacity) }
        var recording by remember { mutableStateOf(diagnostics.recording) }
        var result by remember { mutableStateOf("") }
        var confirm by remember { mutableIntStateOf(0) }
        var working by remember { mutableStateOf(false) }
        val failed=stringResource(R.string.diagnostic_error)
        fun export(five:Boolean) {
            working=true
            executor.execute {
                val share=runCatching { diagnostics.export(five) }
                runOnUiThread { working=false; share.onSuccess { startActivity(Intent.createChooser(it,null)) }.onFailure { result=failed } }
            }
        }
        fun buffer(action:Int) {
            working=true
            executor.execute {
                val value=runCatching { when(action){1->systemBuffer.increase();2->systemBuffer.restore();else->systemBuffer.inspect()} }.getOrDefault(failed)
                runOnUiThread { working=false; result=value }
            }
        }
        if(confirm==3) AlertDialog(onDismissRequest={confirm=0},title={Text(stringResource(R.string.new_recording_title))},text={Text(stringResource(R.string.new_recording_warning))},confirmButton={TextButton(onClick={diagnostics.recording(true);recording=true;confirm=0}) {Text(stringResource(R.string.start_recording))}},dismissButton={TextButton(onClick={confirm=0}) {Text(stringResource(android.R.string.cancel))}})
        if(confirm==1||confirm==2) AlertDialog(onDismissRequest={confirm=0},title={Text(stringResource(R.string.root_warning_title))},text={Text(stringResource(R.string.root_warning))},confirmButton={TextButton(onClick={val a=confirm;confirm=0;buffer(a)}){Text(stringResource(android.R.string.ok))}},dismissButton={TextButton(onClick={confirm=0}){Text(stringResource(android.R.string.cancel))}})
        var faq by rememberSaveable { mutableStateOf(false) }
        if(faq) FrequentlyAskedQuestions { faq=false }
        if(settingsHelp) GrizzlyHelpDialog(overview=when(settingsSection) { SettingsSection.ROOT->R.string.help_settings;SettingsSection.TRAINING->R.string.help_settings_training;SettingsSection.GENERAL->R.string.help_settings_general;SettingsSection.ARCHIVES->R.string.help_archives;SettingsSection.DIAGNOSTICS->R.string.diagnostics_info;SettingsSection.BACKUP->R.string.help_backup;SettingsSection.HELP->R.string.help_settings_help;SettingsSection.DEVELOPER->R.string.help_developer },onClose={settingsHelp=false})
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            GrizzlyTopBar(stringResource(when(settingsSection) {
                SettingsSection.ROOT -> R.string.settings
                SettingsSection.TRAINING -> R.string.nav_training
                SettingsSection.GENERAL -> R.string.settings_general
                SettingsSection.ARCHIVES -> R.string.settings_archives
                SettingsSection.DIAGNOSTICS -> R.string.diagnostics
                SettingsSection.BACKUP -> R.string.backup_title
                SettingsSection.HELP -> R.string.help_title
                SettingsSection.DEVELOPER -> R.string.developer_settings
            }),onUp=onUp) { IconButton(onClick={settingsHelp=true}) { Icon(painterResource(R.drawable.ic_help),stringResource(R.string.help_title)) } }
            longOperation()?.let { OperationProgressBar(it) }
            if(settingsSection==SettingsSection.ROOT) LazyColumn(Modifier.fillMaxSize(),
                contentPadding=PaddingValues(horizontal=GrizzlyLayout.pageInset,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                item { SettingsDestination(stringResource(R.string.nav_training),stringResource(R.string.settings_training_summary),R.drawable.ic_nav_training) { settingsSection=SettingsSection.TRAINING } }
                item { SettingsDestination(stringResource(R.string.settings_general),stringResource(R.string.settings_general_summary),R.drawable.ic_external_link) { settingsSection=SettingsSection.GENERAL } }
                item { SettingsDestination(stringResource(R.string.settings_archives),stringResource(R.string.settings_archives_summary),R.drawable.ic_layers) { plansOpenedFromPlan=false;settingsSection=SettingsSection.ARCHIVES } }
                item { SettingsDestination(stringResource(R.string.help_title),stringResource(R.string.settings_help_summary),R.drawable.ic_help) { settingsSection=SettingsSection.HELP } }
                item { SettingsDestination(stringResource(R.string.diagnostics),stringResource(R.string.settings_diagnostics_summary),R.drawable.ic_nav_feedback) { settingsSection=SettingsSection.DIAGNOSTICS } }
                item { SettingsDestination(stringResource(R.string.backup_title),stringResource(R.string.settings_backup_summary),R.drawable.ic_nav_plan) { settingsSection=SettingsSection.BACKUP } }
                item { SettingsDestination(stringResource(R.string.developer_settings),stringResource(R.string.settings_developer_summary),R.drawable.ic_settings) { settingsSection=SettingsSection.DEVELOPER } }
            } else if(settingsSection==SettingsSection.ARCHIVES) {
                val canImport=backupAllowed
                ArchiveSettingsScreen(statisticsSources.filter { it.id!=sheetId && it.id!=SpreadsheetLink.parse(link) },sheetId,statisticsLoading,statisticsImporting,detachedReviewLoading,canImport,
                    ::openDetachedReview,Modifier.fillMaxSize(),
                    currentTitle=connectedTitle,currentBlock=chosen?.name,hidden=hiddenPlans,onVisible=::setPlanVisible,
                    currentArchive=archiveState.takeIf { it.sheet==sheetId },
                    onConnect=::pickSpreadsheet,onCurrentReview={activeReview=true},
                    onImportXlsx={importXlsx.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","application/octet-stream"))},
                     onExportCurrent={sheetId?.let { downloadGoogleOriginal(it,connectedTitle.ifBlank { getString(R.string.plan_library_current) },true) }},
                    onDownloadOriginal={source->downloadGoogleOriginal(source.id,source.title)},onRemove=::removeArchivedPlan)
                if(activeReview && sheetId!=null) ImportReviewDialog(archiveState,reviewRecheck,::recheckReview,::reviewLinkOpened,!autoWriting && !actionsBlocked && !saving && sessions.none { it.timing.running } && !workoutOpen,operationProgress=archiveProgress,onClose={activeReview=false})
                detachedReview?.let { state->
                    ImportReviewDialog(state,detachedRecheck,::recheckDetached,{},false,historicalOnly=true,
                        onLocalEdit=::editDetachedCell,operationProgress=statisticsOperation,onClose=::closeDetachedReview)
                }
                localCellEdit?.let { edit->
                    var text by remember(edit) { mutableStateOf(edit.before) }
                    AlertDialog(onDismissRequest={localCellEdit=null},title={FeatureTitle(stringResource(R.string.xlsx_edit_cell,edit.target.finding?.cell.orEmpty()),R.string.help_xlsx_review)},
                        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.xlsx_edit_info))
                            Text(stringResource(R.string.xlsx_original_value,edit.before))
                            OutlinedTextField(text,{text=it.take(32767)},label={Text(stringResource(R.string.xlsx_new_value))},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=5)
                        }},confirmButton={TextButton(enabled=text!=edit.before && !statisticsImporting,onClick={saveDetachedCell(edit,text)}) { Text(stringResource(R.string.xlsx_save_cell)) }},
                        dismissButton={TextButton(onClick={localCellEdit=null}){Text(stringResource(android.R.string.cancel))}})
                }
            } else LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=GrizzlyLayout.pageInset,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                when(settingsSection) {
                    SettingsSection.TRAINING -> {
                        item { SettingsToggle(stringResource(R.string.rest_timer),stringResource(R.string.rest_timer_setting_summary),restEnabled,onChange=::setRestPreference) }
                        item {
                            SettingsToggle(stringResource(R.string.auto_sync_setting),stringResource(R.string.auto_sync_setting_info),!autoPaused,
                                enabled=!autoWriting && !actionsBlocked && !saving,onChange=::setAutoEnabled)
                        }
                        if(autoEnabled) item {
                            Text(stringResource(autoStatus ?: R.string.auto_sync_idle),style=MaterialTheme.typography.bodySmall,
                                color=if(autoStatus==R.string.auto_sync_conflict || autoStatus==R.string.auto_sync_auth) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        item {
                            val bytes=remember(videoExports.revision) { videoExports.bytes() }
                            VideoSettings(offerVideoTrim,prepareVideos,videoRetentionDays,bytes,
                                onOffer={ value->applyVideoOptions(currentVideoOptions().copy(offer=value)) },
                                onPrepare={ value->applyVideoOptions(currentVideoOptions().copy(prepare=value)) },
                                onDays={ value->applyVideoOptions(currentVideoOptions().copy(days=value)) },
                                onClear={if(cacheReady) maintainVideoCache(manual=true)})
                        }
                    }
                    SettingsSection.GENERAL -> {
                        item { SettingsToggle(stringResource(R.string.browser_internal),stringResource(R.string.browser_external_default),customTabs) {
                            customTabs=it;getPreferences(MODE_PRIVATE).edit().putBoolean("custom_tabs",it).apply()
                        } }
                    }
                    SettingsSection.HELP -> {
                        item { SettingsDestination(stringResource(R.string.faq_title),stringResource(R.string.faq_summary),
                            R.drawable.ic_help) { faq=true } }
                        item { SettingsDestination(stringResource(R.string.intro_title),stringResource(R.string.settings_intro_summary),
                            R.drawable.ic_help,enabled=canOpenAppIntro()) { openAppIntro() } }
                        item { SettingsDestination(stringResource(R.string.settings_notice_reset_title),stringResource(R.string.settings_notice_reset_summary),
                            R.drawable.ic_review_sync,navigates=false) {
                            HelpNoticePreferences.reset(this@MainActivity)
                            toast(R.string.settings_notice_reset_done)
                        } }
                    }
                    SettingsSection.DIAGNOSTICS -> {
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Text(stringResource(R.string.help_diagnostics_record_title),style=MaterialTheme.typography.titleMedium)
                                    Text(stringResource(if(recording) R.string.recording_active else if(diagnostics.hasRecording) R.string.recording_available else R.string.recording_idle),style=MaterialTheme.typography.bodyMedium)
                                    Button(onClick={if(recording){diagnostics.recording(false);recording=false}else if(diagnostics.hasRecording){confirm=3}else{diagnostics.recording(true);recording=true}},enabled=!working,modifier=Modifier.fillMaxWidth()) {
                                        Text(stringResource(if(recording) R.string.stop_recording else R.string.start_recording))
                                    }
                                    OutlinedButton(onClick={export(false)},enabled=!working&&diagnostics.hasRecording,modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.share_recording))}
                                    OutlinedButton(onClick={export(true)},enabled=!working,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.last_five))}
                                    Text(stringResource(R.string.diagnostics_share_summary),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Text(stringResource(R.string.app_buffer),style=MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                        for(m in listOf(1,8)) FilterChip(selected=capacity==m,onClick={diagnostics.size(m);capacity=m},label={Text("$m MiB")})
                                    }
                                }
                            }
                        }
                        item {
                            OutlinedButton(onClick={exportTrainingBackup.launch("GrizzlyLog-training-backup.json")},enabled=backupAllowed,modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.backup_training_only))}
                            if(working) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if(result.isNotBlank()) Text(result,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    SettingsSection.BACKUP -> {
                        item {
                            Text(stringResource(R.string.backup_info),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Button(onClick={exportBackup.launch("GrizzlyLog-full-backup.zip")},enabled=backupAllowed,modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.backup_export))}
                                    Text(stringResource(R.string.backup_included_short),style=MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick={restoreConfirm=true},enabled=backupAllowed,modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.backup_import))}
                                    Text(stringResource(R.string.backup_restore_short),style=MaterialTheme.typography.bodySmall)
                                }
                            }

                        }
                    }
                    SettingsSection.DEVELOPER -> {
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Text(stringResource(R.string.system_buffer),style=MaterialTheme.typography.titleMedium)
                                    OutlinedButton(onClick={buffer(0)},enabled=!working,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.inspect_buffer))}
                                    OutlinedButton(onClick={confirm=1},enabled=!working,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.increase_buffer))}
                                    OutlinedButton(onClick={confirm=2},enabled=!working,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.restore_buffer))}
                                    if(working) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    if(result.isNotBlank()) Text(result,style=MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Text(stringResource(R.string.setup_info),style=MaterialTheme.typography.titleMedium)
                                    Text("SHA-1: ${fingerprint()}",style=MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    SettingsSection.ROOT,SettingsSection.ARCHIVES -> Unit
                }
            }
        }
    }
}
