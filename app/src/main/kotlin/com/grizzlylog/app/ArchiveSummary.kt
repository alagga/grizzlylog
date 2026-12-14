package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp

/** Coverage only. Import review has a single entry in the shared plan library. */
@Composable
fun ArchiveSummary(state:ArchiveState) {
    if(state.total==0) return
    val count=state.blocks.size.coerceAtMost(state.total)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Text(stringResource(R.string.review_import_count,count,state.total),style=MaterialTheme.typography.bodySmall)
        if(state.syncing) Text(stringResource(R.string.archive_syncing),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(!state.syncing && count<state.total) Text(pluralStringResource(R.plurals.archive_incomplete,state.total-count,state.total-count),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
        if(state.failed.isNotEmpty()) Text(pluralStringResource(R.plurals.archive_failed_count,state.failed.size,state.failed.size),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
    }
}
