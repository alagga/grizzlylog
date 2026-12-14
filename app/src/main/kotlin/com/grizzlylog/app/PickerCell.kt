package com.grizzlylog.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.clipToBounds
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
    fun toggle(base:RepNotation,half:Boolean):Boolean {
        if(half && base.whole>=1000) return false
        change(base.swipe(half).text)
        return true
    }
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
            CustomAccessibilityAction(halfLabel) { RepNotation.parse(currentValue)?.let { toggle(it,true) } ?: false },
            CustomAccessibilityAction(roughLabel) { RepNotation.parse(currentValue)?.let { toggle(it,false) } ?: false })
    } else Modifier
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        if(!compact) Text(label,style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
        OutlinedCard(onClick={open=true},enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).then(gestures).semantics { contentDescription=label;stateDescription=value.ifBlank { "—" } },
            colors=CardDefaults.outlinedCardColors(containerColor=colors.surface,disabledContainerColor=colors.surfaceVariant,disabledContentColor=colors.onSurfaceVariant.copy(alpha=.65f))) {
            Column(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=3.dp,vertical=3.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                val notation=if(repGestures) RepNotation.parse(value) else null
                // Outside the picker show only the canonical recorded value,
                // never inactive modifier placeholders.
                Text((notation?.text ?: value).ifBlank { "—" },
                    style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center,
                    color=if(value.isBlank() || !enabled) colors.onSurfaceVariant else colors.onSurface)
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
                if(allowBlank) TextButton(onClick={onChange("");open=false},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),
                    contentPadding=PaddingValues(horizontal=8.dp,vertical=4.dp),colors=ButtonDefaults.textButtonColors(contentColor=colors.onSurfaceVariant)) {
                    Text(stringResource(R.string.picker_clear),style=MaterialTheme.typography.bodyMedium)
                }
                LazyColumn(state=state,modifier=Modifier.fillMaxWidth().heightIn(max=240.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                    items(options,key={it}) { choice->
                        val selected=PlanParser.decimal(choice)?.let { n->PlanParser.decimal(numericValue)?.compareTo(n)==0 }==true
                        if(repGestures && selected) {
                            val chosen=RepNotation.parse(value)
                            if(chosen!=null) SelectedRepRow(chosen,choice,halfLabel,roughLabel,threshold,
                                onWhole={onChange(choice);open=false},
                                onModifier={half->toggle(chosen,half);open=false})
                        } else {
                            // Other rows are plain numbers. Swiping one still
                            // selects its modifier, without displaying extra symbols.
                            val swipeChoice=if(repGestures) Modifier.pointerInput(choice,threshold) {
                                var dx=0f
                                detectHorizontalDragGestures(onDragStart={dx=0f},onDragEnd={
                                    if(kotlin.math.abs(dx)>=threshold) RepNotation.parse(choice)?.let {
                                        if(dx>=0f || it.whole<1000) { toggle(it,dx<0f);open=false }
                                    }
                                }) { pointer,amount->pointer.consume();dx+=amount }
                            } else Modifier
                            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).then(swipeChoice)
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
                    TextButton(onClick={open=false},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                        Text(stringResource(android.R.string.cancel),style=MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
/** Exactly three slots in a clipped viewport. The strip translates as a
 * single unit; nothing wraps into the newly exposed space. */
@Composable
private fun SelectedRepRow(notation:RepNotation,choice:String,halfLabel:String,roughLabel:String,threshold:Float,
                           onWhole:()->Unit,onModifier:(Boolean)->Unit) {
    val colors=MaterialTheme.colorScheme
    val currentModifier by rememberUpdatedState(onModifier)
    var dragPx by remember(choice) { mutableFloatStateOf(0f) }
    var dragging by remember(choice) { mutableStateOf(false) }
    var settling by remember(choice) { mutableStateOf<Boolean?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min=48.dp)
        .background(colors.onSurface.copy(alpha=.07f),RoundedCornerShape(8.dp))
        .clipToBounds()) {
        val slot=maxWidth/3
        val slotPx=with(LocalDensity.current) { slot.toPx() }
        val targetShift=when(settling) {
            true -> -slot
            false -> slot
            null -> with(LocalDensity.current) { dragPx.toDp() }
        }
        val shift by animateDpAsState(targetShift,
            animationSpec=if(dragging) snap() else tween(140),label="rep picker shift")
        LaunchedEffect(settling) {
            val half=settling ?: return@LaunchedEffect
            // Finish sliding the opposite modifier out before closing.
            delay(160)
            currentModifier(half)
        }
        Box(Modifier.fillMaxWidth().heightIn(min=48.dp)
            .pointerInput(choice,threshold,slotPx,notation.whole) {
                detectHorizontalDragGestures(
                    onDragStart={if(settling==null) { dragPx=0f;dragging=true }},
                    onDragCancel={if(settling==null) { dragging=false;dragPx=0f }},
                    onDragEnd={
                        if(settling==null) {
                            val dx=dragPx
                            dragging=false
                            if(kotlin.math.abs(dx)>=threshold && (dx>=0f || notation.whole<1000)) settling=dx<0f
                            else dragPx=0f
                        }
                    }
                ) { pointer,amount->
                    pointer.consume()
                    if(settling==null) dragPx=(dragPx+amount).coerceIn(-slotPx,slotPx)
                }
            }) {
            Row(Modifier.fillMaxWidth().absoluteOffset(x=shift),
                verticalAlignment=Alignment.CenterVertically) {
                RepModifierOption("~",roughLabel,notation.rough,settling==null,Modifier.weight(1f)) { onModifier(false) }
                Box(Modifier.weight(1f).heightIn(min=48.dp)
                    .selectable(selected=!notation.rough&&!notation.half,enabled=settling==null,
                        role=Role.RadioButton,onClick=onWhole),contentAlignment=Alignment.Center) {
                    Text(choice,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.SemiBold,
                        color=if(!notation.rough&&!notation.half) colors.primary else colors.onSurface)
                }
                RepModifierOption(",5",halfLabel,notation.half,settling==null&&notation.whole<1000,Modifier.weight(1f)) { onModifier(true) }
            }
        }
    }
}

@Composable
private fun RepModifierOption(symbol:String,label:String,active:Boolean,enabled:Boolean,modifier:Modifier=Modifier,onClick:()->Unit) {
    val colors=MaterialTheme.colorScheme
    Box(modifier.heightIn(min=48.dp)
        .semantics { contentDescription=label }
        .selectable(selected=active,enabled=enabled,role=Role.RadioButton,onClick=onClick),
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
