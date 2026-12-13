package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** A real completed/total count within a named stage. Unknown work stays
 * indeterminate rather than inventing percentages or time estimates. */
data class OperationProgress(val stage:Int,val done:Int=0,val total:Int=0)

@Composable
fun OperationProgressBar(progress:OperationProgress,modifier:Modifier=Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset,vertical=6.dp),
        verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(progress.stage),modifier=Modifier.weight(1f),style=MaterialTheme.typography.labelMedium)
            if(progress.total>0) Text(stringResource(R.string.progress_count,progress.done.coerceIn(0,progress.total),progress.total),
                style=MaterialTheme.typography.labelMedium)
        }
        if(progress.total>0) LinearProgressIndicator(progress={progress.done.coerceIn(0,progress.total).toFloat()/progress.total},modifier=Modifier.fillMaxWidth())
        else LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
