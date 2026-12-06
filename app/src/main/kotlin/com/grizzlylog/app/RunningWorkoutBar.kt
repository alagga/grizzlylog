package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun RunningWorkoutBar(session:LocalSession,progress:Pair<Int,Int>?,onOpen:()->Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.id,session.timing) {
        now=System.currentTimeMillis()
        while(session.timing.running && !session.timing.paused) { delay(1000);now=System.currentTimeMillis() }
    }
    val color=MaterialTheme.colorScheme.primary
    OutlinedCard(onClick=onOpen,modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=5.dp),
        shape=RoundedCornerShape(14.dp),border=BorderStroke(1.dp,color.copy(alpha=.45f)),
        colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(horizontal=12.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_nav_training),null,tint=color,modifier=Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(if(session.timing.paused) R.string.workout_paused else R.string.workout_running_title),style=MaterialTheme.typography.labelLarge,color=color)
                    Text(session.day+" · "+session.week,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                Text(formatWorkoutTime(session.timing.elapsed(now)),style=MaterialTheme.typography.titleMedium,color=color)
                Icon(painterResource(R.drawable.ic_chevron_right),stringResource(R.string.resume_workout),tint=color)
            }
            if(progress!=null && progress.second>0) {
                LinearProgressIndicator(progress={progress.first.toFloat()/progress.second},modifier=Modifier.fillMaxWidth())
                Text(stringResource(R.string.progress_sets,progress.first,progress.second),style=MaterialTheme.typography.labelSmall)
            }
        }
    }
}
