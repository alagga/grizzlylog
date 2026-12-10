package com.grizzlylog.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.SheetWritePreview
import com.grizzlylog.core.SpreadsheetLink

@Composable
fun SheetWriteTestDialog(options:List<TestWriteRequest>,currentLink:String,blocked:Boolean,
                         onDismiss:()->Unit,onConfirm:(TestWriteRequest,String)->Unit) {
    var selected by remember { mutableStateOf<TestWriteRequest?>(null) }
    var copyLink by remember { mutableStateOf("") }
    var confirmed by remember { mutableStateOf(false) }
    val choice=selected?.takeIf { it in options }
    AlertDialog(onDismissRequest=onDismiss,title={Text(stringResource(R.string.write_test_title))},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.write_test_info),style=MaterialTheme.typography.bodySmall)
            if(options.isEmpty()) Text(stringResource(R.string.write_test_no_candidates))
            else LazyColumn(Modifier.fillMaxWidth().heightIn(max=180.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                items(options,key={it.sessionId+":"+it.candidate.row+":"+it.candidate.column}) { req->
                    Row(Modifier.fillMaxWidth().clickable { selected=req;confirmed=false },verticalAlignment=Alignment.CenterVertically) {
                        RadioButton(selected=choice==req,onClick={selected=req;confirmed=false})
                        Column(Modifier.weight(1f)) {
                            Text(req.candidate.exercise+" · "+req.week+" · "+req.day,style=MaterialTheme.typography.labelLarge)
                            if(req.note==null) Text(SheetWritePreview.a1(req.candidate.row,req.candidate.column)+" → "+req.candidate.value,style=MaterialTheme.typography.bodySmall)
                            else Text(stringResource(R.string.write_test_note_cells,req.note.changedIndices().size),style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if(choice!=null) {
                Text(choice.tab.name+" / "+SheetWritePreview.a1(choice.candidate.row,choice.candidate.column),color=MaterialTheme.colorScheme.primary)
                choice.note?.let { note->
                    Text(stringResource(R.string.write_test_note_warning),style=MaterialTheme.typography.bodySmall)
                    Column(Modifier.fillMaxWidth().heightIn(max=140.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        for(i in note.changedIndices()) {
                            val cell=note.baseline.cells[i]
                            Text(SheetWritePreview.a1(cell.row,cell.column),style=MaterialTheme.typography.labelMedium)
                            Text(stringResource(R.string.write_test_note_before,cell.before.ifEmpty { "—" }),style=MaterialTheme.typography.bodySmall)
                            Text(stringResource(R.string.write_test_note_after,note.values[i].ifEmpty { "—" }),style=MaterialTheme.typography.bodySmall)
                            HorizontalDivider()
                        }
                    }
                }
                OutlinedTextField(copyLink,{copyLink=it;confirmed=false},label={Text(stringResource(R.string.write_test_copy_link))},singleLine=true,modifier=Modifier.fillMaxWidth())
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(checked=confirmed,onCheckedChange={confirmed=it})
                    Text(stringResource(R.string.write_test_confirm_copy),style=MaterialTheme.typography.bodySmall)
                }
            }
        }},
        confirmButton={TextButton(enabled=!blocked && choice!=null && confirmed && SpreadsheetLink.parse(copyLink)==choice?.sheet &&
            SpreadsheetLink.parse(currentLink)==choice?.sheet,onClick={choice?.let { onConfirm(it,copyLink) }}) {Text(stringResource(R.string.write_test_execute))}},
        dismissButton={TextButton(onClick=onDismiss){Text(stringResource(android.R.string.cancel))}})
}
