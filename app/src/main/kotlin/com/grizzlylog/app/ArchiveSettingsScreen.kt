package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.SpreadsheetLink

@Composable
fun ArchiveSettingsScreen(sources:List<StatisticsSource>,currentSheet:String?,loading:Boolean,importing:Boolean,progress:Pair<Int,Int>?,
                          reviewLoading:Boolean,canImport:Boolean,onImport:(String,String)->Unit,onReview:(StatisticsSource)->Unit,modifier:Modifier=Modifier,
                          currentTitle:String="",currentBlock:String?=null,link:String="",hidden:Set<String> = emptySet(),
                          onVisible:(String,Boolean)->Unit={_,_->},onConnect:(String)->Unit={},onCurrentReview:()->Unit={},
                          onImportXlsx:()->Unit={},onExport:(StatisticsSource,Boolean)->Unit={_,_->},onExportCurrent:()->Unit={},
                          onDownloadOriginal:(StatisticsSource)->Unit={}) {
    var open by rememberSaveable { mutableStateOf(false) }
    var url by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var connectOpen by rememberSaveable { mutableStateOf(false) }
    var connectLink by rememberSaveable { mutableStateOf("") }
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
                        if(currentSheet!=null) Checkbox(checked=true,onCheckedChange=null,enabled=false)
                    }
                    if(currentSheet!=null) {
                        OutlinedButton(onClick=onCurrentReview,enabled=!loading&&!importing&&!reviewLoading,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.review_title)) }
                        TextButton(onClick=onExportCurrent,enabled=enabled,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.xlsx_current_snapshot)) }
                    }
                    Button(onClick={connectLink=link;connectOpen=true},enabled=enabled,modifier=Modifier.fillMaxWidth()) {
                        Text(stringResource(if(currentSheet==null) R.string.connect else R.string.plan_library_switch))
                    }
                }
            }
        }
        item {
            Text(stringResource(R.string.plan_library_archived),style=MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.stats_import_info),style=MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Button(onClick={url="";title="";open=true},enabled=enabled,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.stats_import)) }
            OutlinedButton(onClick=onImportXlsx,enabled=enabled,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.xlsx_import)) }
            if(loading || importing || reviewLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=8.dp))
            if(importing) progress?.let { Text(stringResource(R.string.stats_import_progress,it.first,it.second)) }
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
                        Checkbox(checked=source.id !in hidden,onCheckedChange={onVisible(source.id,it)},enabled=!importing&&!reviewLoading)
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
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick={onExport(source,true)},enabled=enabled,modifier=Modifier.weight(1f)) { Text(stringResource(R.string.xlsx_export_original)) }
                        OutlinedButton(onClick={onExport(source,false)},enabled=enabled,modifier=Modifier.weight(1f)) { Text(stringResource(R.string.xlsx_export_edited)) }
                    }
 
                }
            }
        }
    }
    if(connectOpen) AlertDialog(onDismissRequest={connectOpen=false},title={Text(stringResource(R.string.plan_connection))},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.plan_library_switch_info))
            OutlinedTextField(connectLink,{connectLink=it.take(1000)},label={Text(stringResource(R.string.sheet_link))},singleLine=true)
        }},confirmButton={TextButton(enabled=enabled&&SpreadsheetLink.parse(connectLink)!=null,onClick={connectOpen=false;onConnect(connectLink)}) { Text(stringResource(R.string.connect)) }},
        dismissButton={TextButton(onClick={connectOpen=false}) { Text(stringResource(android.R.string.cancel)) }})
    if(open) AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.stats_import))},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.stats_import_info))
            OutlinedTextField(title,{title=it.take(80)},label={Text(stringResource(R.string.stats_source_name))},singleLine=true)
            OutlinedTextField(url,{url=it.take(1000)},label={Text(stringResource(R.string.sheet_link))},singleLine=true)
        }},confirmButton={TextButton(enabled=enabled&&title.isNotBlank()&&SpreadsheetLink.parse(url)!=null,
            onClick={open=false;onImport(url,title);url="";title=""}) { Text(stringResource(R.string.stats_import)) }},
        dismissButton={TextButton(onClick={open=false}) { Text(stringResource(android.R.string.cancel)) }})
}
