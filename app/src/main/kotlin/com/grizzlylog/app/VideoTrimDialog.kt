package com.grizzlylog.app

import android.net.Uri
import android.media.MediaPlayer
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.progressSemantics
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import kotlin.math.abs
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.LayoutDirection
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.grizzlylog.core.VideoTimelineWindow
import com.grizzlylog.core.VideoTrim
import com.grizzlylog.core.VideoRetention
import com.grizzlylog.core.VideoOptions
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToLong

private fun videoTime(ms:Long):String {
    val safe=ms.coerceAtLeast(0)
    return String.format(Locale.getDefault(),"%02d:%02d.%01d",safe/60000,(safe/1000)%60,(safe/100)%10)
}

/** The preview and handles are always in the original's timeline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoTrimDialog(original:String,prior:VideoTrim?,busy:Boolean,onApply:(VideoTrim?)->Unit,onLater:()->Unit) {
    val context=LocalContext.current
    var help by remember(original) { mutableStateOf(false) }
    var duration by remember(original) { mutableLongStateOf(0L) }
    var start by remember(original,prior) { mutableLongStateOf(prior?.startMs ?: 0L) }
    var end by remember(original,prior) { mutableLongStateOf(prior?.endMs ?: 0L) }
    var zoom by remember(original,prior) { mutableStateOf<VideoTimelineWindow?>(null) }
    var failed by remember(original) { mutableStateOf(false) }
    var position by remember(original,prior) { mutableLongStateOf(start) }
    var playing by remember(original) { mutableStateOf(false) }
    var view by remember(original) { mutableStateOf<VideoView?>(null) }
    var player by remember(original) { mutableStateOf<MediaPlayer?>(null) }
    var seeking by remember(original) { mutableStateOf(false) }
    var issued by remember(original) { mutableLongStateOf(-1L) }
    var scrubbing by remember(original) { mutableStateOf(false) }

    var leftTap by remember(original) { mutableStateOf(false) }
    fun pause() {
        playing=false
        view?.pause()
    }
    // Only one decoder seek at a time. Coalesce moves to the newest frame.
    fun seek(target:Long) {
        position=target
        val media=player ?: return
        if(seeking) return
        seeking=true
        issued=target
        media.seekTo(target,MediaPlayer.SEEK_CLOSEST)
    }
    fun play() {
        playing=true
        if(!seeking) view?.start()
    }
    fun rewind() {
        pause()
        seek(start)
    }
    DisposableEffect(original) { onDispose { player=null;view?.stopPlayback() } }
    LaunchedEffect(playing,seeking,view,start,end) {
        while(playing && !seeking) {
            val video=view ?: break
            val now=video.currentPosition.toLong()
            if(now>=end) {
                rewind()
                break
            }
            if(video.isPlaying) position=now.coerceIn(start,end)
            delay(33)
        }
    }
    AlertDialog(onDismissRequest={if(!busy) onLater()},
        modifier=Modifier.widthIn(max=560.dp).fillMaxWidth(.96f),
        properties=DialogProperties(usePlatformDefaultWidth=false),
        title={Row(verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.video_trim_title),modifier=Modifier.weight(1f))
            IconButton(onClick={pause();help=true}) {
                Icon(painterResource(R.drawable.ic_help),stringResource(R.string.help_title))
            }
        }},
        text={TrimContent(preview={
            if(!failed) AndroidView(factory={
                VideoView(context).also { v->
                    view=v
                    v.setOnPreparedListener { media->
                        player=media
                        seeking=false
                        media.setOnSeekCompleteListener { ready->
                            if(ready===player) {
                                seeking=false
                                if(position!=issued) seek(position)
                                else if(playing) v.start()
                            }
                        }
                        duration=media.duration.toLong().coerceAtLeast(0)
                        start=start.coerceIn(0,(duration-1).coerceAtLeast(0))
                        end=if(end<=start || end>duration) duration else end
                        if(duration>0) {
                            if(VideoTimelineWindow.full(duration).shouldZoom(start,end)) zoom=VideoTimelineWindow.around(duration,start,end)
                            seek(position.coerceIn(start,end-1))
                        } else failed=true
                    }
                    v.setOnErrorListener { _,_,_->player=null;failed=true;playing=false;true }
                    v.setOnCompletionListener { if(!seeking && playing) rewind() }
                    v.setVideoURI(Uri.parse(original))
                }
            },modifier=Modifier.fillMaxSize(),onReset=null,onRelease={it.stopPlayback()})
        }) {
            if(failed) Text(stringResource(R.string.video_error),color=MaterialTheme.colorScheme.error)
            else if(duration==0L) LinearProgressIndicator(Modifier.fillMaxWidth())
            else {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(videoTime(start),style=MaterialTheme.typography.labelLarge)
                    Text(videoTime(end-start),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelLarge)
                    Text(videoTime(end),style=MaterialTheme.typography.labelLarge)
                }
                val window=zoom ?: VideoTimelineWindow.full(duration)
                val rtl=LocalLayoutDirection.current==LayoutDirection.Rtl
                Column(Modifier.fillMaxWidth()) {
                val seekLabel=stringResource(R.string.video_position)
                val headColor=MaterialTheme.colorScheme.onSurfaceVariant
                Box(Modifier.fillMaxWidth().height(48.dp)
                    .semantics {
                        contentDescription=seekLabel
                        if(busy) disabled() else setProgress { value->
                            val resume=playing
                            pause()
                            seek(value.roundToLong().coerceIn(start,end-1))
                            if(resume) play()
                            true
                        }
                    }
                    .progressSemantics(position.toFloat(),start.toFloat()..end.toFloat())
                    .pointerInput(window,start,end,busy,rtl) {
                        if(busy) return@pointerInput
                        val inset=2.dp.toPx()
                        fun move(x:Float) {
                            val f=(x-inset)/(size.width-2*inset).coerceAtLeast(1f)
                            seek(window.scrub(if(rtl) 1f-f else f,start,end))
                        }
                        awaitEachGesture {
                            val down=awaitFirstDown()
                            val resume=playing
                            pause()
                            scrubbing=true
                            down.consume()
                            try {
                                move(down.position.x)
                                while(true) {
                                    val change=awaitPointerEvent().changes.firstOrNull { it.id==down.id } ?: break
                                    if(change.isConsumed) break
                                    if(change.position!=change.previousPosition) move(change.position.x)
                                    change.consume()
                                    if(!change.pressed) break
                                }
                            } finally {
                                scrubbing=false
                            }
                            if(resume) play()
                        }
                    }) {
                    Text(videoTime(position)+" / "+videoTime(duration),Modifier.align(Alignment.TopCenter),
                        style=MaterialTheme.typography.labelMedium,
                        color=if(scrubbing) MaterialTheme.colorScheme.primary else headColor)
                    Canvas(Modifier.matchParentSize().padding(horizontal=2.dp)) {
                        val f=window.fraction(position)
                        val x=size.width*(if(layoutDirection==LayoutDirection.Rtl) 1f-f else f)
                        val w=7.dp.toPx()
                        val y=size.height-12.dp.toPx()
                        val base=x.coerceIn(w,size.width.coerceAtLeast(2*w)-w)
                        val marker=Path().apply { moveTo(base-w,y);lineTo(base+w,y);lineTo(x,size.height);close() }
                        drawPath(marker,Color.Black.copy(alpha=.65f),style=Stroke(3.dp.toPx()))
                        drawPath(marker,Color.White)
                    }
                }
                Box(Modifier.fillMaxWidth().pointerInput(window,busy,rtl) {
                    if(busy) return@pointerInput
                    awaitEachGesture {
                        val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                        val x=if(rtl) size.width-down.position.x else down.position.x
                        val left=2.dp.toPx()+(size.width-4.dp.toPx())*window.fraction(start)
                        val right=2.dp.toPx()+(size.width-4.dp.toPx())*window.fraction(end)
                        leftTap=abs(x-left)<=minOf(20.dp.toPx(),abs(x-right))
                        if(leftTap) {
                            rewind()
                            try {
                                while(true) {
                                    val change=awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id==down.id } ?: break
                                    if(abs(change.position.x-down.position.x)>viewConfiguration.touchSlop) leftTap=false
                                    if(!change.pressed) {
                                        awaitPointerEvent(PointerEventPass.Final)
                                        break
                                    }
                                }
                            } finally { leftTap=false }
                        }
                    }
                }) {
                RangeSlider(value=start.toFloat()..end.toFloat(),valueRange=window.startMs.toFloat()..window.endMs.toFloat(),
                    onValueChange={ range->
                        val oldStart=start
                        val newStart=range.start.roundToLong().coerceIn(0,duration-1)
                        val newEnd=range.endInclusive.roundToLong().coerceIn(newStart+1,duration)
                        if(!leftTap && (newStart!=start || newEnd!=end)) {
                            pause()
                            start=newStart;end=newEnd
                            seek(if(oldStart!=start) start else end-1)
                        }
                    },onValueChangeFinished={
                        if(!leftTap && window.shouldZoom(start,end)) zoom=VideoTimelineWindow.around(duration,start,end)
                    },enabled=!busy)
                Canvas(Modifier.matchParentSize().padding(horizontal=2.dp)) {
                    val f=window.fraction(position)
                    val x=size.width*(if(layoutDirection==LayoutDirection.Rtl) 1f-f else f)
                    val top=Offset(x,0f)
                    val bottom=Offset(x,center.y+13.dp.toPx())
                    drawLine(Color.Black.copy(alpha=.65f),top,bottom,4.dp.toPx())
                    drawLine(Color.White,top,bottom,2.dp.toPx())
                }
                }
                Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                    IconButton(modifier=Modifier.align(Alignment.CenterEnd),
                        enabled=!busy && !scrubbing,
                        onClick={pause();start=0;end=duration;zoom=null;seek(0)}) {
                        Icon(painterResource(R.drawable.ic_trim_reset),stringResource(R.string.video_trim_reset),
                            modifier=Modifier.size(22.dp))
                    }
                    IconButton(enabled=!busy && !scrubbing,onClick={ if(playing) pause() else play() }) {
                        Icon(painterResource(if(playing) R.drawable.ic_trim_pause else R.drawable.ic_trim_play),
                            stringResource(if(playing) R.string.video_trim_pause else R.string.video_trim_play),
                            modifier=Modifier.size(28.dp))
                    }
                }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    Text(videoTime(window.startMs),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick={
                        zoom=if(zoom==null) VideoTimelineWindow.around(duration,start,end).takeIf { it.span<duration } else null
                    },enabled=!busy && (zoom!=null || (end-start)*2<duration)) {
                        Text(stringResource(if(zoom==null) R.string.video_zoom_selection else R.string.video_zoom_full))
                    }
                    Text(videoTime(window.endMs),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }},
        confirmButton={TextButton(enabled=!busy&&!failed&&duration>0&&end>start,onClick={
            view?.pause();playing=false
            onApply(if(start==0L&&end==duration) null else VideoTrim(original,start,end))
        }){Text(stringResource(R.string.video_trim_apply))}},
        dismissButton={TextButton(onClick=onLater,enabled=!busy){Text(stringResource(R.string.video_trim_later))}})
    if(help) GrizzlyHelpDialog(overview=R.string.video_trim_help,onClose={help=false})
}

/** Reserve the measured controls first, then fit the preview to the actual dialog body.
 * Scroll only when the controls plus a usable preview cannot fit together. */
@Composable
private fun TrimContent(preview:@Composable ()->Unit,controls:@Composable ()->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available=constraints.maxHeight
        Layout(modifier=Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),content={
            Box(contentAlignment=Alignment.Center) { preview() }
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(2.dp)) { controls() }
        }) { children,limits->
            val panel=children[1].measure(limits.copy(minHeight=0))
            val gap=6.dp.roundToPx()
            val height=(available-panel.height-gap).coerceIn(112.dp.roundToPx(),440.dp.roundToPx())
            val video=children[0].measure(limits.copy(minHeight=0,maxHeight=height))
            val offset=if(video.height==0) 0 else video.height+gap
            layout(limits.maxWidth,offset+panel.height) {
                video.placeRelative(0,0)
                panel.placeRelative(0,offset)
            }
        }
    }
}

@Composable
private fun VideoPreferenceControls(offer:Boolean,prepare:Boolean,days:Int,onOffer:(Boolean)->Unit,
                                    onPrepare:(Boolean)->Unit,onDays:(Int)->Unit) {
    var menu by remember { mutableStateOf(false) }
    fun label(value:Int):Int=when(value) {
        1->R.string.video_retention_day;2->R.string.video_retention_two;3->R.string.video_retention_three
        7->R.string.video_retention_week;30->R.string.video_retention_month;else->R.string.video_retention_forever
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        SettingsToggle(stringResource(R.string.video_offer_trim),stringResource(R.string.video_offer_trim_info),offer,onChange=onOffer)
        SettingsToggle(stringResource(R.string.video_prepare),stringResource(R.string.video_prepare_info),prepare,onChange=onPrepare)
        if(prepare) {
            Text(stringResource(R.string.video_retention),style=MaterialTheme.typography.labelLarge)
            Box {
                OutlinedButton(onClick={menu=true},modifier=Modifier.fillMaxWidth()) {
                    Text(stringResource(label(days)))
                }
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                    VideoRetention.days.forEach { v->DropdownMenuItem(text={Text(stringResource(label(v)))},onClick={menu=false;onDays(v)}) }
                }
            }
        } else Text(stringResource(R.string.video_prepare_off_info),style=MaterialTheme.typography.bodySmall)
    }
}

/** No preference or video mutation until the user explicitly saves the draft. */
@Composable
fun VideoSetupDialog(initial:VideoOptions,onSave:(VideoOptions)->Unit,onLater:()->Unit) {
    var offer by rememberSaveable { mutableStateOf(initial.offer) }
    var prepare by rememberSaveable { mutableStateOf(initial.prepare) }
    var days by rememberSaveable { mutableIntStateOf(initial.days) }
    AlertDialog(onDismissRequest=onLater,title={FeatureTitle(stringResource(R.string.video_setup_title),R.string.help_settings_training)},
        text={Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            VideoPreferenceControls(offer,prepare,days,{offer=it},{prepare=it},{days=it})
            Text(stringResource(R.string.video_setup_settings_hint),style=MaterialTheme.typography.bodySmall,
                color=MaterialTheme.colorScheme.onSurfaceVariant)
        }},
        confirmButton={TextButton(onClick={onSave(VideoOptions(offer,prepare,days))}) {Text(stringResource(R.string.video_setup_save))}},
        dismissButton={TextButton(onClick=onLater){Text(stringResource(R.string.video_setup_ask_later))}})
}

@Composable
fun VideoSettings(offer:Boolean,prepare:Boolean,days:Int,bytes:Long,onOffer:(Boolean)->Unit,onPrepare:(Boolean)->Unit,
                  onDays:(Int)->Unit,onClear:()->Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.video_settings),style=MaterialTheme.typography.titleMedium)
        VideoPreferenceControls(offer,prepare,days,onOffer,onPrepare,onDays)
        Text(stringResource(R.string.video_cache_size,bytes/1048576.0),style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick={confirm=true},enabled=bytes>0,modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.video_cache_clear))}
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text(stringResource(R.string.video_cache_clear))},
        text={Text(stringResource(R.string.video_cache_clear_info))},
        confirmButton={TextButton(onClick={confirm=false;onClear()}) {Text(stringResource(android.R.string.ok))}},
        dismissButton={TextButton(onClick={confirm=false}){Text(stringResource(android.R.string.cancel))}})
}
