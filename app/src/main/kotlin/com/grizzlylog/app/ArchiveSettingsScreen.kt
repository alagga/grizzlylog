package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.SpreadsheetLink

@Composable
fun ArchiveSettingsScreen(sources:List<StatisticsSource>,currentSheet:String?,loading:Boolean,importing:Boolean,
                          reviewLoading:Boolean,canImport:Boolean,onReview:(StatisticsSource)->Unit,modifier:Modifier=Modifier,
                          currentTitle:String="",currentBlock:String?=null,link:String="",hidden:Set<String> = emptySet(),
                          onVisible:(String,Boolean)->Unit={_,_->},onConnect:(String)->Unit={},onCurrentReview:()->Unit={},
                          onImportXlsx:()->Unit={},onExportCurrent:()->Unit={},
                          onDownloadOriginal:(StatisticsSource)->Unit={},onRemove:(StatisticsSource)->Unit={},currentArchive:ArchiveState?=null) {
    var connectOpen by rememberSaveable { mutableStateOf(false) }
    var connectLink by rememberSaveable { mutableStateOf("") }
    var removeId by rememberSaveable { mutableStateOf<String?>(null) }
    val enabled=canImport&&!importing&&!loading&&!reviewLoading
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),
        contentPadding=PaddingValues(GrizzlyLayout.pageInset,12.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(currentTitle.ifBlank { stringResource(R.string.plan_library_current) },style=MaterialTheme.typography.titleMedium)
                            Text(stringResource(if(currentSheet!=null) R.string.plan_library_connected else R.string.plan_library_disconnected),style=MaterialTheme.typography.bodySmall)
                            if(currentBlock!=null) Text(currentBlock,style=MaterialTheme.typography.labelMedium)
                        }
                        if(currentSheet!=null) {
                            var currentMenu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick={currentMenu=true},enabled=enabled) {
                                    Icon(painterResource(R.drawable.ic_more),stringResource(R.string.more_options))
                                }
                                DropdownMenu(expanded=currentMenu,onDismissRequest={currentMenu=false}) {
                                    DropdownMenuItem(text={Text(stringResource(R.string.xlsx_current_snapshot))},
                                        onClick={currentMenu=false;onExportCurrent()})
                                }
                            }
                        }
                    }
                    if(currentSheet!=null) {
                        currentArchive?.let { ArchiveSummary(it) }
                        OutlinedButton(onClick=onCurrentReview,enabled=!loading&&!importing&&!reviewLoading,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.review_title)) }
                    }
                    Button(onClick={connectLink="";connectOpen=true},enabled=enabled,modifier=Modifier.fillMaxWidth()) {
                        Text(stringResource(if(currentSheet==null) R.string.connect else R.string.plan_library_switch))
                    }
                }
            }
        }
        item {
            Text(stringResource(R.string.plan_library_archived),style=MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Button(onClick=onImportXlsx,enabled=enabled,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.xlsx_import)) }
         }
        if(sources.isEmpty()&&!loading) item { Text(stringResource(R.string.archives_empty)) }
        items(sources,key={it.id}) { source->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(source.title,style=MaterialTheme.typography.titleMedium)
                            Text(stringResource(if(source.id in hidden) R.string.plan_library_hidden else R.string.plan_library_saved),style=MaterialTheme.typography.bodySmall)
                        }
                        Checkbox(checked=source.id !in hidden,onCheckedChange={onVisible(source.id,it)},enabled=enabled)
                        IconButton(enabled=enabled,onClick={removeId=source.id}) {
                            Icon(painterResource(R.drawable.ic_plan_delete),stringResource(R.string.plan_remove),
                                tint=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=if(enabled) 1f else .38f))
                        }
                    }
                    Text(stringResource(R.string.stats_blocks,source.tabs.size,source.total),style=MaterialTheme.typography.bodySmall)
                    if(source.tabs.size<source.total) Text(stringResource(R.string.review_incomplete),color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick={onReview(source)},enabled=!loading&&!importing&&!reviewLoading,modifier=Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.review_title))
                    }
                    Text(stringResource(when {
                        WorkbookStore.isNative(source.id)->R.string.xlsx_native_copy
                        source.googleOriginal->R.string.xlsx_google_original
                        else->R.string.xlsx_cached_copy
                    }),style=MaterialTheme.typography.labelSmall)
                    if(!WorkbookStore.isNative(source.id) && !source.googleOriginal)
                        TextButton(onClick={onDownloadOriginal(source)},enabled=enabled,modifier=Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.xlsx_download_google))
                        }
                    if(source.googleOriginal && source.editedWorkbook) Text(stringResource(R.string.xlsx_google_edits_kept),style=MaterialTheme.typography.labelSmall)
 
 
                }
            }
        }
    }
    sources.firstOrNull { it.id==removeId }?.let { source->
        AlertDialog(onDismissRequest={removeId=null},title={Text(stringResource(R.string.plan_remove_title,source.title))},
            text={Text(stringResource(R.string.plan_remove_confirm))},
            confirmButton={TextButton(enabled=enabled,onClick={removeId=null;onRemove(source)}) {
                Text(stringResource(R.string.plan_remove),color=MaterialTheme.colorScheme.error)
            }},dismissButton={TextButton(onClick={removeId=null}) { Text(stringResource(android.R.string.cancel)) }})
    }
    if(connectOpen) AlertDialog(onDismissRequest={connectOpen=false},title={FeatureTitle(stringResource(R.string.plan_connection),R.string.help_archives)},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.faq_write_a),style=MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.picker_drive_hint),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(connectLink,{connectLink=it.take(1000)},label={Text(stringResource(R.string.sheet_link))},singleLine=true,
                modifier=Modifier.fillMaxWidth(),trailingIcon={
                    if(connectLink.isNotEmpty()) IconButton(onClick={connectLink=""}) {
                        Icon(painterResource(R.drawable.ic_workout_close),stringResource(R.string.plan_link_clear))
                    }
                })
        }},confirmButton={TextButton(enabled=enabled&&(connectLink.isBlank() || SpreadsheetLink.parse(connectLink)!=null),onClick={connectOpen=false;onConnect(connectLink)}) { Text(stringResource(R.string.picker_drive)) }},
        dismissButton={TextButton(onClick={connectOpen=false}) { Text(stringResource(android.R.string.cancel)) }})
}
