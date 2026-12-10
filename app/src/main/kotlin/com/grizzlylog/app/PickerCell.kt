package com.grizzlylog.app

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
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
            Column(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=3.dp,vertical=3.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Text(value.ifBlank { "—" },style=MaterialTheme.typography.titleMedium,color=if(value.isBlank() || !enabled) colors.onSurfaceVariant else colors.onSurface)
                FieldTarget(target)
            }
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
        AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.picker_select,label),style=MaterialTheme.typography.titleMedium)},
            containerColor=colors.surface,text={
            Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
                if(allowBlank) TextButton(onClick={onChange("");open=false},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),
                    contentPadding=PaddingValues(horizontal=8.dp,vertical=4.dp),colors=ButtonDefaults.textButtonColors(contentColor=colors.onSurfaceVariant)) {
                    Text(stringResource(R.string.picker_clear),style=MaterialTheme.typography.bodyMedium)
                }
                LazyColumn(state=state,modifier=Modifier.fillMaxWidth().heightIn(max=240.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                    items(options,key={it}) { choice->
                        val selected=PlanParser.decimal(choice)?.let { n->PlanParser.decimal(value)?.compareTo(n)==0 }==true
                        Row(Modifier.fillMaxWidth().heightIn(min=48.dp)
                            .background(if(selected) colors.onSurface.copy(alpha=.07f) else Color.Transparent,RoundedCornerShape(8.dp))
                            .selectable(selected=selected,role=Role.RadioButton,onClick={onChange(choice);open=false})
                            .padding(horizontal=10.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.width(20.dp)) {
                                if(selected) Icon(painterResource(R.drawable.ic_done),null,Modifier.size(18.dp),tint=colors.primary)
                            }
                            Text(choice,modifier=Modifier.weight(1f),textAlign=TextAlign.Center,
                                style=MaterialTheme.typography.bodyLarge,fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Normal,
                                color=colors.onSurface)
                            Spacer(Modifier.width(20.dp))
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick={open=false}){Text(stringResource(android.R.string.cancel),style=MaterialTheme.typography.bodyMedium)}})
    }
}
/** Shared target label: only a real prescription is displayed, never a placeholder. */
@Composable
internal fun FieldTarget(target:String) {
    if(target.isNotBlank()) Text(stringResource(R.string.target_field,target),
        style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign=TextAlign.Center)
}
