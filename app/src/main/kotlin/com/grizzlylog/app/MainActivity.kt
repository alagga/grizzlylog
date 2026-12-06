package com.grizzlylog.app

import android.os.Bundle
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
        setContent { Preview() }
    }
    private fun connect() {
        val id=SpreadsheetLink.parse(link)
        if(id==null) { status=R.string.link_error; return }
        busy=true; status=null; tabs=emptyList(); chosen=null; imported=null; token=null; sheetId=id
        val req=AuthorizationRequest.builder().setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/spreadsheets.readonly"))).build()
        Identity.getAuthorizationClient(this).authorize(req)
            .addOnSuccessListener(this) { result ->
                if(result.hasResolution()) {
                    val pending=result.pendingIntent
                    if(pending==null) { busy=false; status=R.string.auth_error }
                    else authLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else authorized(result.accessToken)
            }.addOnFailureListener(this) { busy=false; status=R.string.auth_error }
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
        executor.execute {
            try {
                val result=SheetsReader(value).tabs(id)
                runOnUiThread { if(!isDestroyed) { tabs=result; busy=false; status=if(result.isEmpty()) R.string.no_tabs else null } }
            } catch(e:Exception) { runOnUiThread { if(!isDestroyed) { busy=false; status=error(e) } } }
        }
    }
    private fun open(tab:SheetTab) {
        val id=sheetId ?: return
        val t=token ?: return
        busy=true; status=null; imported=null; chosen=tab
        executor.execute {
            try {
                val result=SheetsReader(t).grid(id,tab)
                runOnUiThread { if(!isDestroyed) { imported=result; busy=false } }
            } catch(e:Exception) { runOnUiThread { if(!isDestroyed) { busy=false; status=error(e) } } }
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
                val data=imported
                val discovery=remember(data) { data?.let { GridDiscovery.discover(it.grid) } }
                var weekColumn by remember(data) { mutableStateOf<Int?>(null) }
                val groups=discovery?.days?.flatMap { it.weeks }?.distinctBy { it.startColumn }.orEmpty()
                val visibleColumn=weekColumn ?: groups.firstOrNull { it.publication==Publication.AVAILABLE }?.startColumn ?: groups.firstOrNull()?.startColumn
                LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=16.dp)) {
                    item {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            Image(painterResource(R.drawable.ic_bear),contentDescription=null,modifier=Modifier.size(56.dp))
                            Column { Text(stringResource(R.string.app_name),style=MaterialTheme.typography.headlineMedium); Text(stringResource(R.string.status)) }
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
                                            Text(grid.cell(r,anchor+1),style=MaterialTheme.typography.titleMedium)
                                            val c=week.startColumn
                                            Text(stringResource(R.string.set_summary,grid.cell(r,c),grid.cell(r,c+1),grid.cell(r,c+3).ifBlank{"—"},grid.cell(r,c+4).ifBlank{"—"}))
                                            val actual=grid.cell(r,c+2)
                                            if(actual.isNotBlank()) Text(stringResource(R.string.actual,actual))
                                            if((r to c+1) in data.redCells || (r to c+2) in data.redCells)
                                                Text(stringResource(R.string.film),color=Color(0xFFE5484D))
                                            val notes=grid.cell(r,c+5)
                                            if(notes.isNotBlank()) Text(notes,style=MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text(stringResource(R.string.dev_body),style=MaterialTheme.typography.bodySmall)
                        Text("SHA-1: ${remember { fingerprint() }}",style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
