package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*

@Composable
fun ArchiveSummary(state:ArchiveState,selected:Int?,recheck:ReviewRecheck?,onRecheck:(ReviewTarget)->Unit,onExternal:(ReviewTarget)->Unit,allowTour:Boolean,operationProgress:OperationProgress?=null) {
    if(state.total==0) return
    var reviewOpen by rememberSaveable(state.sheet) { mutableStateOf(false) }
    if(reviewOpen) ImportReviewDialog(state,recheck,onRecheck,onExternal,allowTour,operationProgress=operationProgress) { reviewOpen=false }
    val count=state.blocks.size.coerceAtMost(state.total)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            Text(stringResource(R.string.review_import_count,count,state.total),style=MaterialTheme.typography.bodyMedium,modifier=Modifier.weight(1f))
            TextButton(onClick={reviewOpen=true}) {
                Text(stringResource(R.string.review_title));Icon(painterResource(R.drawable.ic_chevron_right),null,Modifier.size(18.dp))
            }
        }
        if(state.syncing) Text(stringResource(R.string.archive_syncing),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(!state.syncing && count<state.total) Text(pluralStringResource(R.plurals.archive_incomplete,state.total-count,state.total-count),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
        if(state.failed.isNotEmpty()) Text(pluralStringResource(R.plurals.archive_failed_count,state.failed.size,state.failed.size),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
    }
}
