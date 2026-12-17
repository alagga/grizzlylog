package com.grizzlylog.app

import android.net.Uri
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
import androidx.compose.ui.platform.LocalConfiguration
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
    return String.format(Locale.ROOT,"%d:%02d.%01d",safe/60000,(safe/1000)%60,(safe/100)%10)
}

/** The preview and handles are always in the original's timeline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoTrimDialog(original:String,prior:VideoTrim?,busy:Boolean,onApply:(VideoTrim?)->Unit,onLater:()->Unit) {
    val context=LocalContext.current
    val previewHeight=(LocalConfiguration.current.screenHeightDp.dp*.48f).coerceIn(220.dp,440.dp)
    var help by remember(original) { mutableStateOf(false) }
    var duration by remember(original) { mutableLongStateOf(0L) }
    var start by remember(original,prior) { mutableLongStateOf(prior?.startMs ?: 0L) }
    var end by remember(original,prior) { mutableLongStateOf(prior?.endMs ?: 0L) }
    var zoom by remember(original,prior) { mutableStateOf<VideoTimelineWindow?>(null) }
    var failed by remember(original) { mutableStateOf(false) }
    var position by remember(original,prior) { mutableLongStateOf(start) }
    var playing by remember(original) { mutableStateOf(false) }
    var view by remember(original) { mutableStateOf<VideoView?>(null) }
    DisposableEffect(original) { onDispose { view?.stopPlayback() } }
    LaunchedEffect(playing,view,start,end) {
        while(playing) {
            val video=view ?: break
            position=video.currentPosition.toLong().coerceIn(start,end)
            if(position>=end || !video.isPlaying) {
                video.pause();position=start;video.seekTo(start.toInt());playing=false;break
            }
            delay(33)
        }
    }
    AlertDialog(onDismissRequest={if(!busy) onLater()},
        modifier=Modifier.widthIn(max=560.dp).fillMaxWidth(.96f),
        properties=DialogProperties(usePlatformDefaultWidth=false),
        title={Row(verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.video_trim_title),modifier=Modifier.weight(1f))
            IconButton(onClick={view?.pause();playing=false;help=true}) {
                Icon(painterResource(R.drawable.ic_help),stringResource(R.string.help_title))
            }
        }},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(!failed) AndroidView(factory={
                VideoView(context).also { v->
                    view=v
                    v.setOnPreparedListener { player->
                        duration=player.duration.toLong().coerceAtLeast(0)
                        start=start.coerceIn(0,(duration-1).coerceAtLeast(0))
                        end=if(end<=start || end>duration) duration else end
                        if(duration>0) {
                            if(VideoTimelineWindow.full(duration).shouldZoom(start,end)) zoom=VideoTimelineWindow.around(duration,start,end)
                            position=start;v.seekTo(start.toInt())
                        } else failed=true
                    }
                    v.setOnErrorListener { _,_,_->failed=true;playing=false;true }
                    v.setOnCompletionListener { playing=false;position=start;v.seekTo(start.toInt()) }
                    v.setVideoURI(Uri.parse(original))
                }
            },modifier=Modifier.fillMaxWidth().height(previewHeight),onReset=null,onRelease={it.stopPlayback()})
            if(failed) Text(stringResource(R.string.video_error),color=MaterialTheme.colorScheme.error)
            else if(duration==0L) LinearProgressIndicator(Modifier.fillMaxWidth())
            else {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(videoTime(start),style=MaterialTheme.typography.labelLarge)
                    Text(videoTime(end-start),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelLarge)
                    Text(videoTime(end),style=MaterialTheme.typography.labelLarge)
                }
                val window=zoom ?: VideoTimelineWindow.full(duration)
                Box(Modifier.fillMaxWidth()) {
                RangeSlider(value=start.toFloat()..end.toFloat(),valueRange=window.startMs.toFloat()..window.endMs.toFloat(),
                    onValueChange={ range->
                        val oldStart=start
                        val newStart=range.start.roundToLong().coerceIn(0,duration-1)
                        val newEnd=range.endInclusive.roundToLong().coerceIn(newStart+1,duration)
                        view?.pause();playing=false;start=newStart;end=newEnd
                        position=if(oldStart!=start) start else (end-1).coerceAtLeast(start)
                        view?.seekTo(position.toInt())
                    },onValueChangeFinished={
                        if(window.shouldZoom(start,end)) zoom=VideoTimelineWindow.around(duration,start,end)
                    },enabled=!busy)
                Canvas(Modifier.matchParentSize().padding(horizontal=2.dp)) {
                    val f=window.fraction(position)
                    val x=size.width*(if(layoutDirection==LayoutDirection.Rtl) 1f-f else f)
                    val top=Offset(x,center.y-13.dp.toPx())
                    val bottom=Offset(x,center.y+13.dp.toPx())
                    drawLine(Color.Black.copy(alpha=.65f),top,bottom,4.dp.toPx())
                    drawLine(Color.White,top,bottom,2.dp.toPx())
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
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    OutlinedButton(onClick={
                        val v=view ?: return@OutlinedButton
                        if(playing) {v.pause();position=v.currentPosition.toLong().coerceIn(start,end);playing=false} else {position=start;v.seekTo(start.toInt());v.start();playing=true}
                    },enabled=!busy) {Text(stringResource(if(playing) R.string.video_trim_pause else R.string.video_trim_play))}
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick={view?.pause();playing=false;start=0;position=0;end=duration;zoom=null;view?.seekTo(0)},enabled=!busy) {
                        Text(stringResource(R.string.video_trim_reset))
                    }
                }
            }
            TextButton(onClick={onApply(null)},enabled=!busy,modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.video_use_original))}
        }},
        confirmButton={TextButton(enabled=!busy&&!failed&&duration>0&&end>start,onClick={
            view?.pause();playing=false
            onApply(if(start==0L&&end==duration) null else VideoTrim(original,start,end))
        }){Text(stringResource(R.string.video_trim_apply))}},
        dismissButton={TextButton(onClick=onLater,enabled=!busy){Text(stringResource(R.string.video_trim_later))}})
    if(help) GrizzlyHelpDialog(overview=R.string.video_trim_help,onClose={help=false})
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
    AlertDialog(onDismissRequest=onLater,title={Text(stringResource(R.string.video_setup_title))},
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
