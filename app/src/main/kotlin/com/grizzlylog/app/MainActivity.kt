package com.grizzlylog.app

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.grizzlylog.core.*
import java.util.concurrent.Executors
import java.security.MessageDigest

class MainActivity : ComponentActivity() {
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
    private var token: String?=null
    private var sheetId: String?=null
    private val executor=Executors.newSingleThreadExecutor()
    private val authLauncher=registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        try {
            val data=result.data
            if (data==null) { busy=false; status=R.string.auth_error }
            else authorized(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data).accessToken)
        } catch (_:Exception) { busy=false; status=R.string.auth_error }
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        diagnostics.event("app_start")
        setContent { Preview() }
    }
    private fun connect() {
        val id=SpreadsheetLink.parse(link)
        if(id==null) { status=R.string.link_error; return }
        diagnostics.event("connect_requested")
        busy=true; status=null; tabs=emptyList(); chosen=null; imported=null; token=null; sheetId=id
        val req=AuthorizationRequest.builder().setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/spreadsheets.readonly"))).build()
        Identity.getAuthorizationClient(this).authorize(req)
            .addOnSuccessListener(this) { result ->
                if(result.hasResolution()) {
                    val pending=result.pendingIntent
                    if(pending==null) { busy=false; status=R.string.auth_error }
                    else authLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else authorized(result.accessToken)
            }.addOnFailureListener(this) { diagnostics.event("authorization_failed"); busy=false; status=R.string.auth_error }
    }
    private fun error(e:Exception): Int = when((e as? SheetsFailure)?.status) {
        401 -> R.string.auth_error
        403,404 -> R.string.access_error
        else -> R.string.network_error
    }
    private fun authorized(value:String?) {
        if(value.isNullOrBlank()) { busy=false; status=R.string.auth_error; return }
        val id=sheetId ?: run { busy=false; status=R.string.link_error; return }
        token=value
        diagnostics.event("authorization_granted")
        executor.execute {
            try {
                val result=SheetsReader(value).tabs(id)
                diagnostics.event("tabs_loaded",result.size)
                runOnUiThread { if(!isDestroyed) { tabs=result; busy=false; status=if(result.isEmpty()) R.string.no_tabs else null } }
            } catch(e:Exception) { diagnostics.event("load_failed",(e as? SheetsFailure)?.status); runOnUiThread { if(!isDestroyed) { busy=false; status=error(e) } } }
        }
    }
    private fun open(tab:SheetTab) {
        val id=sheetId ?: return
        val t=token ?: return
        busy=true; status=null; imported=null; chosen=tab
        executor.execute {
            try {
                val result=SheetsReader(t).grid(id,tab)
                val names=history.capture(id,tab.id,result)
                diagnostics.event("grid_loaded",result.grid.rows.size)
                runOnUiThread { if(!isDestroyed) { historicalNames=names; imported=result; busy=false } }
            } catch(e:Exception) { diagnostics.event("load_failed",(e as? SheetsFailure)?.status); runOnUiThread { if(!isDestroyed) { busy=false; status=error(e) } } }
        }
    }
    override fun onDestroy() { executor.shutdownNow(); super.onDestroy() }
    @Suppress("DEPRECATION")
    private fun fingerprint():String = runCatching {
        val cert=packageManager.getPackageInfo(packageName,android.content.pm.PackageManager.GET_SIGNATURES).signatures!!.first().toByteArray()
        MessageDigest.getInstance("SHA-1").digest(cert).joinToString(":") { "%02X".format(it.toInt() and 255) }
    }.getOrDefault("—")
    @Composable private fun Preview() {
        val dark=isSystemInDarkTheme()
        val scheme=if(dark) darkColorScheme(primary=Color(0xFFF0C064),background=Color(0xFF121212),surface=Color(0xFF242424))
            else lightColorScheme(primary=Color(0xFF765600),background=Color(0xFFF5F5F5))
        MaterialTheme(colorScheme=scheme) {
            Surface(modifier=Modifier.fillMaxSize()) {
                if(settings) { SettingsView(); return@Surface }
                val data=imported
                val discovery=remember(data) { data?.let { GridDiscovery.discover(it.grid) } }
                var weekColumn by remember(data) { mutableStateOf<Int?>(null) }
                val groups=discovery?.days?.flatMap { it.weeks }?.distinctBy { it.startColumn }.orEmpty()
                val visibleColumn=weekColumn ?: groups.firstOrNull { it.publication==Publication.AVAILABLE }?.startColumn ?: groups.firstOrNull()?.startColumn
                LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=16.dp)) {
                    item {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            Image(painterResource(R.drawable.ic_bear),contentDescription=null,modifier=Modifier.size(56.dp))
                            Column(Modifier.weight(1f)) { Text(stringResource(R.string.app_name),style=MaterialTheme.typography.headlineMedium); Text(stringResource(R.string.status)) }
                            TextButton(onClick={settings=true}) { Text(stringResource(R.string.settings)) }
                        }
                    }
                    item {
                        OutlinedTextField(link,{link=it},Modifier.fillMaxWidth(),label={Text(stringResource(R.string.sheet_link))},singleLine=true,enabled=!busy)
                        Button(onClick={connect()},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.connect)) }
                        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        status?.let { Text(stringResource(it),color=MaterialTheme.colorScheme.error) }
                    }
                    if(tabs.isNotEmpty()) item { Text(stringResource(R.string.choose_block),style=MaterialTheme.typography.titleLarge) }
                    items(tabs,key={it.id}) { tab ->
                        if(chosen==tab) Button(onClick={open(tab)},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text(tab.name) }
                        else OutlinedButton(onClick={open(tab)},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text(tab.name) }
                    }
                    if(data!=null && discovery!=null) {
                        if(groups.isEmpty()) item { Text(stringResource(R.string.unsupported)) }
                        item { Text(stringResource(R.string.week),style=MaterialTheme.typography.titleLarge) }
                        items(groups,key={it.startColumn}) { group ->
                            FilterChip(selected=visibleColumn==group.startColumn,onClick={weekColumn=group.startColumn},label={Text(group.label)})
                        }
                        items(discovery.days,key={it.headerRow}) { day ->
                            val week=day.weeks.firstOrNull { it.startColumn==visibleColumn }
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Text(day.title,style=MaterialTheme.typography.titleLarge)
                                    if(week==null || week.publication!=Publication.AVAILABLE) {
                                        Text(stringResource(when(week?.publication) {
                                            Publication.HIDDEN -> R.string.hidden
                                            Publication.NEEDS_REVIEW -> R.string.unsupported
                                            else -> R.string.not_released
                                        }))
                                    } else {
                                        val grid=data.grid
                                        val anchor=(0 until grid.width).firstOrNull { grid.cell(day.headerRow,it).equals("Order",true) }
                                        if(anchor!=null) for(r in week.visibleExerciseRows) {
                                            HorizontalDivider()
                                            val coachName=grid.cell(r,anchor+1)
                                            val observed=historicalNames[r to week.startColumn] ?: coachName
                                            Text(observed,style=MaterialTheme.typography.titleMedium)
                                            if(observed!=coachName) Text(stringResource(R.string.original_name),style=MaterialTheme.typography.bodySmall)
                                            Links(data.links[r to anchor+1].orEmpty()+data.links[r to (week.startColumn+5)].orEmpty())
                                            val c=week.startColumn
                                            Text(stringResource(R.string.set_summary,grid.cell(r,c),grid.cell(r,c+1),grid.cell(r,c+3).ifBlank{"—"},grid.cell(r,c+4).ifBlank{"—"}))
                                            val actual=grid.cell(r,c+2)
                                            if(actual.isNotBlank()) Text(stringResource(R.string.actual,actual))
                                            PreviousExercises.find(grid,day,week,r,historicalNames)?.let { previous ->
                                                Surface(color=MaterialTheme.colorScheme.surfaceVariant,shape=MaterialTheme.shapes.small,modifier=Modifier.fillMaxWidth()) {
                                                    Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                                        Text(stringResource(if(previous.replacement) R.string.previous_replacement else R.string.previous_week),
                                                            style=MaterialTheme.typography.labelMedium,
                                                            color=if(previous.replacement) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                        if(previous.replacement) Text(previous.name,style=MaterialTheme.typography.titleSmall)
                                                        Text(previous.rawActual,style=MaterialTheme.typography.bodyMedium)
                                                        if(previous.prescribedReps.isNotBlank()) Text(stringResource(R.string.previous_target_reps,previous.prescribedReps),style=MaterialTheme.typography.bodySmall)
                                                        if(previous.replacement) Text(stringResource(R.string.replacement_explanation),style=MaterialTheme.typography.bodySmall)
                                                    }
                                                }
                                            }
                                            if((r to c+1) in data.redCells || (r to c+2) in data.redCells)
                                                Text(stringResource(R.string.film),color=Color(0xFFE5484D))
                                            val notes=grid.cell(r,c+5)
                                            if(notes.isNotBlank()) Text(notes,style=MaterialTheme.typography.bodySmall)
                                        }
                                        if(anchor!=null) {
                                            val end=discovery.days.firstOrNull{it.headerRow>day.headerRow}?.headerRow ?: grid.rows.size
                                            for(r in day.headerRow+2 until end) if(r !in grid.hiddenRows && r !in week.visibleExerciseRows && anchor+1 !in grid.hiddenColumns && data.links[r to anchor+1].orEmpty().isNotEmpty()) {
                                                Text(grid.cell(r,anchor+1),style=MaterialTheme.typography.titleMedium)
                                                Links(data.links[r to anchor+1].orEmpty())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text(stringResource(R.string.dev_body),style=MaterialTheme.typography.bodySmall)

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
    @Composable private fun SettingsView() {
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
        if(confirm!=0) AlertDialog(onDismissRequest={confirm=0},title={Text(stringResource(R.string.root_warning_title))},text={Text(stringResource(R.string.root_warning))},confirmButton={TextButton(onClick={val a=confirm;confirm=0;buffer(a)}){Text(stringResource(android.R.string.ok))}},dismissButton={TextButton(onClick={confirm=0}){Text(stringResource(android.R.string.cancel))}})
        LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item { TextButton(onClick={settings=false},enabled=!working){Text(stringResource(R.string.back))}; Text(stringResource(R.string.settings),style=MaterialTheme.typography.headlineMedium) }
            item { Text(stringResource(R.string.diagnostics),style=MaterialTheme.typography.titleLarge); Text(stringResource(R.string.diagnostics_info)) }
            item { Button(onClick={export(true)},enabled=!working,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.last_five))} }
            item { Row(verticalAlignment=Alignment.CenterVertically){Text(stringResource(R.string.record),Modifier.weight(1f)); Switch(checked=recording,onCheckedChange={diagnostics.recording(it);recording=it},enabled=!working)} }
            item { OutlinedButton(onClick={export(false)},enabled=!working,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.share_recording))} }
            item { Text(stringResource(R.string.app_buffer)); Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){ for(m in listOf(1,8)) FilterChip(selected=capacity==m,onClick={diagnostics.size(m);capacity=m},label={Text("$m MiB")}) } }
            item { HorizontalDivider(); Text(stringResource(R.string.system_buffer),style=MaterialTheme.typography.titleMedium); OutlinedButton(onClick={buffer(0)},enabled=!working){Text(stringResource(R.string.inspect_buffer))}; OutlinedButton(onClick={confirm=1},enabled=!working){Text(stringResource(R.string.increase_buffer))}; OutlinedButton(onClick={confirm=2},enabled=!working){Text(stringResource(R.string.restore_buffer))}; if(working) LinearProgressIndicator(); if(result.isNotBlank()) Text(result) }
            item { HorizontalDivider(); Text(stringResource(R.string.setup_info)); Text("SHA-1: ${fingerprint()}",style=MaterialTheme.typography.labelSmall) }
        }
    }
}
