package com.grizzlylog.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import com.grizzlylog.core.RepNotation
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.PlanParser
import com.grizzlylog.core.TrainingInputs
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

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
               enabled:Boolean,modifier:Modifier=Modifier,allowBlank:Boolean=false,compact:Boolean=false,repGestures:Boolean=false) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors=MaterialTheme.colorScheme
    val currentValue by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    var preferHalf by rememberSaveable { mutableStateOf(false) }
    fun toggle(base:RepNotation,half:Boolean) {
        preferHalf=half
        change(base.swipe(half).text)
    }
    fun center(n:RepNotation?):Int=when {
        n==null -> 1
        n.half && n.rough -> if(preferHalf) 2 else 0
        n.half -> 2
        n.rough -> 0
        else -> 1
    }
    fun slots(center:Int)=listOf((center+2)%3,center,(center+1)%3)
    val threshold=with(LocalDensity.current) { 28.dp.toPx() }
    val halfLabel=stringResource(R.string.half_rep)
    val roughLabel=stringResource(R.string.rough_rep)
    val gestures=if(repGestures && enabled) Modifier.pointerInput(threshold) {
        var dx=0f
        detectHorizontalDragGestures(onDragStart={dx=0f},onDragEnd={
            if(kotlin.math.abs(dx)>=threshold) RepNotation.parse(currentValue)?.let { toggle(it,dx<0f) }
        }) { pointer,amount->pointer.consume();dx+=amount }
    }.semantics {
        customActions=listOf(
            CustomAccessibilityAction(halfLabel) { RepNotation.parse(currentValue)?.let { toggle(it,true);true } ?: false },
            CustomAccessibilityAction(roughLabel) { RepNotation.parse(currentValue)?.let { toggle(it,false);true } ?: false })
    } else Modifier
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        if(!compact) Text(label,style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
        OutlinedCard(onClick={open=true},enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).then(gestures).semantics { contentDescription=label;stateDescription=value.ifBlank { "—" } },
            colors=CardDefaults.outlinedCardColors(containerColor=colors.surface,disabledContainerColor=colors.surfaceVariant,disabledContentColor=colors.onSurfaceVariant.copy(alpha=.65f))) {
            Column(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=3.dp,vertical=3.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                val notation=if(repGestures) RepNotation.parse(value) else null
                if(repGestures && notation!=null) {
                    // A continuous strip: moving right brings the left symbol
                    // into the centre, moving left brings the right symbol.
                    // Duplicated edge slots are clipped; only one whole number.
                    BoxWithConstraints(Modifier.fillMaxWidth().clipToBounds().clearAndSetSemantics {}) {
                        val slotWidth=maxWidth/3
                        val shift by animateDpAsState(-slotWidth*center(notation),label="rep strip")
                        listOf(2,0,1,2,0).forEachIndexed { index,slot ->
                            val active=when(slot) { 0->notation.rough;2->notation.half;else->true }
                            Box(Modifier.offset(x=shift+slotWidth*index).width(slotWidth).heightIn(min=28.dp),
                                contentAlignment=Alignment.Center) {
                                Text(when(slot) { 0->"~";2->",5";else->notation.whole.toString() },
                                    textAlign=TextAlign.Center,maxLines=1,overflow=TextOverflow.Clip,
                                    style=if(slot==1) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                                    fontWeight=if(active && slot!=1) FontWeight.Bold else FontWeight.Normal,
                                    color=when {
                                        !active -> colors.onSurfaceVariant.copy(alpha=.45f)
                                        enabled && slot!=1 -> colors.primary
                                        enabled -> colors.onSurface
                                        else -> colors.onSurfaceVariant
                                    })
                            }
                        }
                    }
                } else Text(value.ifBlank { "—" },style=MaterialTheme.typography.titleMedium,color=if(value.isBlank() || !enabled) colors.onSurfaceVariant else colors.onSurface)
                FieldTarget(target)
            }
        }
    }
    LaunchedEffect(enabled) { if(!enabled) open=false }
    if(open && enabled) {
        val numericValue=if(repGestures) RepNotation.parse(value)?.whole?.toString().orEmpty() else value
        val options=remember(choices,numericValue,repGestures) {
            val current=PlanParser.decimal(numericValue)
            if(current!=null && choices.none { PlanParser.decimal(it)?.compareTo(current)==0 })
                (choices+numericValue).sortedBy { PlanParser.decimal(it) }
            else choices
        }
        val index=TrainingInputs.pickerStartIndex(options,target,numericValue)
        val state=rememberLazyListState((index-2).coerceIn(0,(options.size-5).coerceAtLeast(0)))
        Dialog(onDismissRequest={open=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
            Surface(modifier=Modifier.padding(horizontal=16.dp).widthIn(max=224.dp).fillMaxWidth(),
                shape=MaterialTheme.shapes.extraLarge,color=colors.surface,tonalElevation=0.dp) {
                Column(Modifier.padding(horizontal=12.dp,vertical=10.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.picker_select,label),style=MaterialTheme.typography.titleMedium,
                        modifier=Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=4.dp),textAlign=TextAlign.Center)
                    FieldTarget(target)
                    if(repGestures) Text(stringResource(R.string.rep_swipe_hint),style=MaterialTheme.typography.labelSmall,
                        textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth(),color=colors.onSurfaceVariant)
                if(allowBlank) TextButton(onClick={onChange("");open=false},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),
                    contentPadding=PaddingValues(horizontal=8.dp,vertical=4.dp),colors=ButtonDefaults.textButtonColors(contentColor=colors.onSurfaceVariant)) {
                    Text(stringResource(R.string.picker_clear),style=MaterialTheme.typography.bodyMedium)
                }
                LazyColumn(state=state,modifier=Modifier.fillMaxWidth().heightIn(max=240.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                    items(options,key={it}) { choice->
                        val selected=PlanParser.decimal(choice)?.let { n->PlanParser.decimal(numericValue)?.compareTo(n)==0 }==true
                        val swipeChoice=if(repGestures) Modifier.pointerInput(choice,threshold) {
                            var dx=0f
                            detectHorizontalDragGestures(onDragStart={dx=0f},onDragEnd={
                                if(kotlin.math.abs(dx)>=threshold) RepNotation.parse(choice)?.let {
                                    val base=RepNotation.parse(currentValue)?.takeIf { old->old.whole==it.whole } ?: it
                                    toggle(base,dx<0f);open=false
                                }
                            }) { pointer,amount->pointer.consume();dx+=amount }
                        } else Modifier
                        if(repGestures) {
                            val base=RepNotation.parse(choice)
                            val chosen=RepNotation.parse(currentValue)?.takeIf { it.whole==base?.whole }
                            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).then(swipeChoice)
                                .background(if(selected) colors.onSurface.copy(alpha=.07f) else Color.Transparent,RoundedCornerShape(8.dp)),
                                verticalAlignment=Alignment.CenterVertically) {
                                for(slot in slots(center(chosen))) when(slot) {
                                    0 -> RepModifierOption("~",roughLabel,chosen?.rough==true,base!=null,Modifier.weight(1f)) {
                                        base?.let { toggle(chosen ?: it,false);open=false }
                                    }
                                    2 -> RepModifierOption(",5",halfLabel,chosen?.half==true,base!=null && base.whole<1000,Modifier.weight(1f)) {
                                        base?.let { toggle(chosen ?: it,true);open=false }
                                    }
                                    else -> Box(Modifier.weight(1f).heightIn(min=48.dp)
                                        .selectable(selected=selected && chosen?.rough!=true && chosen?.half!=true,role=Role.RadioButton,onClick={onChange(choice);open=false}),contentAlignment=Alignment.Center) {
                                        Text(choice,style=MaterialTheme.typography.bodyLarge,fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color=if(selected && chosen?.rough!=true && chosen?.half!=true) colors.primary else colors.onSurface)
                                    }
                                }
                            }
                        } else Row(Modifier.fillMaxWidth().heightIn(min=48.dp).then(swipeChoice)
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
                    TextButton(onClick={open=false},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                        Text(stringResource(android.R.string.cancel),style=MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
@Composable
private fun RepModifierOption(symbol:String,label:String,active:Boolean,enabled:Boolean,modifier:Modifier=Modifier,onClick:()->Unit) {
    val colors=MaterialTheme.colorScheme
    Box(modifier.heightIn(min=48.dp)
        .semantics { contentDescription=label }
        .selectable(selected=active,enabled=enabled,role=Role.Checkbox,onClick=onClick),
        contentAlignment=Alignment.Center) {
        Text(symbol,style=MaterialTheme.typography.bodyMedium,
            fontWeight=if(active) FontWeight.Bold else FontWeight.Normal,
            color=if(active) colors.primary else colors.onSurfaceVariant.copy(alpha=if(enabled) .7f else .38f))
    }
}

/** Shared target label: only a real prescription is displayed, never a placeholder. */
@Composable
internal fun FieldTarget(target:String) {
    if(target.isNotBlank()) Text(stringResource(R.string.target_field,target),
        style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign=TextAlign.Center)
}
