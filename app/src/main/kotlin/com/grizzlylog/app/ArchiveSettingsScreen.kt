package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.SpreadsheetLink

@Composable
fun ArchiveSettingsScreen(sources:List<StatisticsSource>,currentSheet:String?,loading:Boolean,importing:Boolean,progress:Pair<Int,Int>?,
                          reviewLoading:Boolean,canImport:Boolean,onImport:(String,String)->Unit,onReview:(StatisticsSource)->Unit,modifier:Modifier=Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    var url by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    val enabled=canImport&&!importing&&!loading&&!reviewLoading
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),
        contentPadding=PaddingValues(GrizzlyLayout.pageInset,12.dp)) {
        item {
            Text(stringResource(R.string.stats_import_info),style=MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Button(onClick={url="";title="";open=true},enabled=enabled,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.stats_import)) }
            if(loading || importing || reviewLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=8.dp))
            if(importing) progress?.let { Text(stringResource(R.string.stats_import_progress,it.first,it.second)) }
        }
        if(sources.isEmpty()&&!loading) item { Text(stringResource(R.string.archives_empty)) }
        items(sources,key={it.id}) { source->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(source.title,style=MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.stats_blocks,source.tabs.size,source.total),style=MaterialTheme.typography.bodySmall)
                    if(source.tabs.size<source.total) Text(stringResource(R.string.review_incomplete),color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick={onReview(source)},enabled=!loading&&!importing&&!reviewLoading,modifier=Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.review_title))
                    }
                    TextButton(onClick={onImport(source.id,source.title)},enabled=enabled,modifier=Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.archives_refresh))
                    }
                }
            }
        }
    }
    if(open) AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.stats_import))},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.stats_import_info))
            OutlinedTextField(title,{title=it.take(80)},label={Text(stringResource(R.string.stats_source_name))},singleLine=true)
            OutlinedTextField(url,{url=it.take(1000)},label={Text(stringResource(R.string.sheet_link))},singleLine=true)
        }},confirmButton={TextButton(enabled=enabled&&title.isNotBlank()&&SpreadsheetLink.parse(url)!=null&&SpreadsheetLink.parse(url)!=currentSheet,
            onClick={open=false;onImport(url,title);url="";title=""}) { Text(stringResource(R.string.stats_import)) }},
        dismissButton={TextButton(onClick={open=false}) { Text(stringResource(android.R.string.cancel)) }})
}
