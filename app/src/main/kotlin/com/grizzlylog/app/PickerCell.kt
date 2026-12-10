package com.grizzlylog.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.PlanParser

@Composable
fun FilmIcon(grouped:Boolean) {
    Icon(painterResource(R.drawable.ic_workout_camera),
        stringResource(if(grouped) R.string.film_group else R.string.film),
        modifier=Modifier.size(20.dp),tint=MaterialTheme.colorScheme.error)
}

/** A scrollable selection, no keyboard. Selecting an item updates the local editor
 * only; the existing explicit set-save button is still required. */
@Composable
fun PickerCell(value:String,onChange:(String)->Unit,label:String,target:String,choices:List<String>,
               enabled:Boolean,modifier:Modifier=Modifier,allowBlank:Boolean=false,compact:Boolean=false) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors=MaterialTheme.colorScheme
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        if(!compact) Text(label,style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
        OutlinedCard(onClick={open=true},enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).semantics { contentDescription=label },
            colors=CardDefaults.outlinedCardColors(containerColor=colors.surface,disabledContainerColor=colors.surfaceVariant,disabledContentColor=colors.onSurfaceVariant.copy(alpha=.65f))) {
            Box(Modifier.fillMaxWidth().heightIn(min=48.dp),contentAlignment=Alignment.Center) {
                Text(value.ifBlank { "—" },style=if(compact) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,color=if(value.isBlank() || !enabled) colors.onSurfaceVariant else colors.onSurface)
            }
        }
        if(!compact) {
            if(target.isNotBlank()) Text(stringResource(R.string.target_field,target),style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant,textAlign=TextAlign.Center)
            else Text("—",style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
        }
    }
    LaunchedEffect(enabled) { if(!enabled) open=false }
    if(open && enabled) {
        val options=remember(choices,value) {
            val current=PlanParser.decimal(value)
            if(current!=null && choices.none { PlanParser.decimal(it)?.compareTo(current)==0 })
                (choices+value).sortedBy { PlanParser.decimal(it) }
            else choices
        }
        val index=options.indexOfFirst { PlanParser.decimal(it)?.let { n->PlanParser.decimal(value)?.compareTo(n)==0 }==true }.coerceAtLeast(0)
        val state=rememberLazyListState((index-2).coerceAtLeast(0))
        AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.picker_select,label))},text={
            Column {
                if(allowBlank) TextButton(onClick={onChange("");open=false},modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.picker_clear)) }
                LazyColumn(state=state,modifier=Modifier.fillMaxWidth().height(260.dp)) {
                    items(options,key={it}) { choice->
                        val selected=PlanParser.decimal(choice)?.let { PlanParser.decimal(value)?.compareTo(it)==0 }==true
                        ListItem(headlineContent={Text(choice,modifier=Modifier.fillMaxWidth(),textAlign=TextAlign.Center,
                            style=MaterialTheme.typography.titleLarge)},
                            trailingContent={if(selected) Icon(painterResource(R.drawable.ic_done),null,tint=colors.primary)},
                            modifier=Modifier.fillMaxWidth().clickable { onChange(choice);open=false },
                            colors=ListItemDefaults.colors(containerColor=if(selected) colors.primaryContainer else ColorTransparent()))
                    }
                }
            }
        },confirmButton={TextButton(onClick={open=false}){Text(stringResource(android.R.string.cancel))}})
    }
}
private fun ColorTransparent()=androidx.compose.ui.graphics.Color.Transparent
