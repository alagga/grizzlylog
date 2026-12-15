package com.grizzlylog.app

import android.animation.ValueAnimator
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.TourPolicy
import kotlinx.coroutines.delay

/** A separate preferences file: reset never touches workouts, settings or ignored findings. */
object TourPreferences {
    private const val FILE="guided-tours"
    fun seen(context:Context,destination:String,version:Int)=context.getSharedPreferences(FILE,Context.MODE_PRIVATE)
        .getBoolean(TourPolicy.key(destination,version),false)
    fun finish(context:Context,destination:String,version:Int) {
        context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putBoolean(TourPolicy.key(destination,version),true).apply()
    }
    fun reset(context:Context) { context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().clear().apply() }
}

@Stable
class TourAnchors {
    private val bounds=mutableStateMapOf<String,Rect>()
    operator fun get(id:String?):Rect?=if(id==null) null else bounds[id]
    fun update(id:String,rect:Rect) { if(bounds[id]!=rect) bounds[id]=rect }
    fun remove(id:String) { bounds.remove(id) }
}
fun Modifier.tourAnchor(anchors:TourAnchors,id:String):Modifier=composed {
    DisposableEffect(anchors,id) { onDispose { anchors.remove(id) } }
    onGloballyPositioned { anchors.update(id,it.boundsInRoot()) }
}
data class GuidedStep(val anchor:String?,@StringRes val title:Int,@StringRes val text:Int)
enum class TourGesture { TAP, HOLD, SWIPE }

/** Reusable non-interacting spotlight. The live surface remains visible but cannot receive
 * pointer or accessibility actions; all demo content is independent of real state. */
@Composable
fun GuidedTourOverlay(step:GuidedStep,index:Int,count:Int,root:Rect?,anchor:Rect?,
                      onBack:()->Unit,onNext:()->Unit,onSkip:()->Unit,
                      fallbackDemonstration:(@Composable ()->Unit)?=null) {
    val density=LocalDensity.current
    val accent=MaterialTheme.colorScheme.primary
    val title=stringResource(step.title)
    val pane=stringResource(R.string.tour_progress,index+1,count)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx=with(density){maxWidth.toPx()}
        val heightPx=with(density){maxHeight.toPx()}
        val gutter=16.dp
        val padded=with(density){6.dp.toPx()}
        val local=if(root!=null && anchor!=null) {
            val left=(anchor.left-root.left-padded).coerceIn(0f,widthPx)
            val top=(anchor.top-root.top-padded).coerceIn(0f,heightPx)
            val right=(anchor.right-root.left+padded).coerceIn(left,widthPx)
            val bottom=(anchor.bottom-root.top+padded).coerceIn(top,heightPx)
            Rect(left,top,right,bottom).takeIf { it.width>12f && it.height>12f }
        } else null
        val above=local?.let { with(density){it.top.toDp()}-gutter*2 } ?: 0.dp
        val below=local?.let { maxHeight-with(density){it.bottom.toDp()}-gutter*2 } ?: 0.dp
        val desired=220.dp
        // At large font sizes or landscape fall back to a centered scrollable panel.
        val spotlight=local?.takeIf { maxOf(above,below)>=desired && density.fontScale<=1.3f }
        val panelAbove=spotlight!=null && above>below
        val available=if(spotlight==null) (maxHeight-gutter*2).coerceAtLeast(1.dp) else maxOf(above,below)
        val alignment=if(spotlight==null) Alignment.Center else if(panelAbove) Alignment.TopCenter else Alignment.BottomCenter
        Canvas(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while(true) { awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
            }
        }) {
            val path=Path().apply {
                fillType=PathFillType.EvenOdd
                addRect(Rect(Offset.Zero,size))
                spotlight?.let { addRoundRect(RoundRect(it,CornerRadius(12.dp.toPx()))) }
            }
            drawPath(path,Color.Black.copy(alpha=.74f))
            spotlight?.let {
                drawRoundRect(accent,topLeft=it.topLeft,size=Size(it.width,it.height),
                    cornerRadius=CornerRadius(12.dp.toPx()),style=Stroke(2.dp.toPx()))
            }
        }
        Surface(modifier=Modifier.align(alignment).padding(gutter).widthIn(max=440.dp).fillMaxWidth()
            .heightIn(max=available).semantics { paneTitle=pane },
            shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surface,
            tonalElevation=6.dp,shadowElevation=12.dp) {
            val scroll=key(index) { rememberScrollState() }
            Column(Modifier.verticalScroll(scroll).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(pane,style=MaterialTheme.typography.labelLarge,color=accent,modifier=Modifier.weight(1f))
                    TextButton(onClick=onSkip) { Text(stringResource(R.string.tour_skip)) }
                }
                LinearProgressIndicator(progress=(index+1).toFloat()/count,modifier=Modifier.fillMaxWidth(),
                    color=accent,trackColor=MaterialTheme.colorScheme.surfaceVariant)
                Text(title,style=MaterialTheme.typography.headlineSmall,modifier=Modifier.semantics { heading() })
                Text(stringResource(step.text),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(spotlight==null) fallbackDemonstration?.invoke()
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(index>0) OutlinedButton(onClick=onBack,modifier=Modifier.weight(1f)) { Text(stringResource(R.string.back)) }
                    else Spacer(Modifier.weight(1f))
                    Button(onClick=onNext,modifier=Modifier.weight(1f)) {
                        Text(stringResource(if(index==count-1) R.string.tour_finish else R.string.tour_next))
                    }
                }
            }
        }
    }
}

/** Reusable, isolated gesture stage for an actual list position, or a compact-screen
 * fallback. The supplied content must be inert synthetic UI, never live callbacks.
 * The stage measures its full card and status area; only the card translates. */
@Composable
fun TourGestureStage(gesture:TourGesture,modifier:Modifier=Modifier,
                     swipeAction:String,swipeDone:String,
                     content:@Composable ()->Unit) {
    val context=LocalContext.current
    val motion=remember(context) { ValueAnimator.areAnimatorsEnabled() &&
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled!=true }
    val progress=remember(gesture) { Animatable(if(motion) 0f else 1f) }
    LaunchedEffect(gesture,motion) {
        if(motion) {
            delay(300)
            if(gesture==TourGesture.SWIPE) {
                // Repeat only the synthetic demonstration while this step is composed.
                // Leave time to read the original card, the action and the result.
                while(true) {
                    progress.snapTo(0f)
                    delay(1200)
                    progress.animateTo(.55f,tween(650))
                    delay(750)
                    progress.animateTo(1f,tween(350))
                    delay(1800)
                }
            } else repeat(2) {
                progress.snapTo(0f)
                progress.animateTo(1f,tween(if(gesture==TourGesture.TAP) 360 else 900))
                delay(550)
                progress.animateTo(0f,tween(180))
                delay(180)
            }
        }
    }
    val p=progress.value
    val accent=MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))) {
            if(gesture==TourGesture.SWIPE) {
                Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surfaceVariant)) {
                    if(p<.98f) Row(Modifier.align(Alignment.CenterEnd).padding(horizontal=14.dp),
                        horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_review_archive),null,Modifier.size(20.dp))
                        Text(swipeAction,style=MaterialTheme.typography.labelLarge)
                    } else Row(Modifier.align(Alignment.Center).padding(12.dp),
                        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_done),null,tint=accent,modifier=Modifier.size(22.dp))
                        Text(swipeDone,style=MaterialTheme.typography.bodyMedium,color=accent)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().offset(x=if(gesture==TourGesture.SWIPE) -maxWidth*p else 0.dp)) {
                content()
            }
            if(gesture!=TourGesture.SWIPE) Canvas(Modifier.matchParentSize()) {
                val point=Offset(size.width*.72f,size.height*.52f)
                val radius=(10f+12f*p).dp.toPx()
                drawCircle(accent.copy(alpha=.10f+.12f*p),radius,point)
                drawCircle(accent.copy(alpha=.65f+.25f*p),radius,point,style=Stroke(2.dp.toPx()))
                drawCircle(accent,5.dp.toPx(),point)
            }
        }
        Text(stringResource(when(gesture) {
            TourGesture.TAP->R.string.tour_demo_tap
            TourGesture.HOLD->R.string.tour_demo_hold
            TourGesture.SWIPE->R.string.tour_demo_swipe
        }),style=MaterialTheme.typography.labelSmall,color=accent,modifier=Modifier.padding(horizontal=4.dp))
    }
}

// Compact non-blocking guide for an interactive, exclusively synthetic surface.
// Unlike a spotlight, it deliberately allows the demo controls to receive taps.
@Composable
fun GuidedTourInstruction(step:GuidedStep,index:Int,count:Int,ready:Boolean,
                          onBack:()->Unit,onNext:()->Unit,onSkip:()->Unit) {
    val progress=stringResource(R.string.tour_progress,index+1,count)
    val maxGuideHeight=(LocalConfiguration.current.screenHeightDp.dp*.40f).coerceIn(144.dp,280.dp)
    Surface(color=MaterialTheme.colorScheme.surfaceContainer,shape=RoundedCornerShape(16.dp),
        modifier=Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset,vertical=4.dp).heightIn(max=maxGuideHeight)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(progress,modifier=Modifier.weight(1f),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                TextButton(onClick=onSkip,contentPadding=PaddingValues(horizontal=4.dp)) {Text(stringResource(R.string.tour_skip))}
            }
            LinearProgressIndicator(progress={ (index+1).toFloat()/count },modifier=Modifier.fillMaxWidth())
            Text(stringResource(step.title),style=MaterialTheme.typography.titleMedium,modifier=Modifier.semantics {heading()})
            Text(stringResource(step.text),style=MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically) {
                if(index>0) TextButton(onClick=onBack) {Text(stringResource(R.string.back))}
                TextButton(onClick=onNext,enabled=ready) {Text(stringResource(if(index==count-1) R.string.tour_finish else R.string.tour_next))}
            }
        }
    }
}
