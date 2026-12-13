package com.grizzlylog.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.annotation.StringRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

enum class SettingsSection { ROOT, TRAINING, GENERAL, ARCHIVES, DIAGNOSTICS, BACKUP, DEVELOPER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrizzlyTopBar(title:String,onUp:(()->Unit)?=null,branded:Boolean=false,blockName:String?=null,offline:Boolean=false,actions:@Composable RowScope.()->Unit={}) {
    TopAppBar(
        title={
            if(branded) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Image(painterResource(R.drawable.ic_bear),null,Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_name),style=MaterialTheme.typography.titleLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
                    if(!blockName.isNullOrBlank()) Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(blockName,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f,false))
                        if(offline) Text(" · "+stringResource(R.string.offline_short),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.error,maxLines=1)
                    }
                }
            } else Text(title,maxLines=1,overflow=TextOverflow.Ellipsis)
        },
        navigationIcon={ if(onUp!=null) IconButton(onClick=onUp) {
            Icon(painterResource(R.drawable.ic_back),stringResource(R.string.back))
        } },
        actions=actions,
        windowInsets=WindowInsets(0,0,0,0),
        colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.surface)
    )
}

@Composable
fun SettingsDestination(title:String,description:String,icon:Int,onOpen:()->Unit) {
    ListItem(
        headlineContent={Text(title)},
        supportingContent={Text(description)},
        leadingContent={Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.primary.copy(alpha=.12f)) { Icon(painterResource(icon),null,Modifier.padding(10.dp).size(24.dp),tint=MaterialTheme.colorScheme.primary) }},
        trailingContent={Icon(painterResource(R.drawable.ic_chevron_right),null)},
        modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick=onOpen),
        colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.surfaceContainer)
    )
}

@Composable
fun SettingsToggle(title:String,description:String,checked:Boolean,onChange:(Boolean)->Unit) {
    ListItem(headlineContent={Text(title)},supportingContent={Text(description)},
        trailingContent={Switch(checked=checked,onCheckedChange=onChange,
            modifier=Modifier.semantics { contentDescription=title })},
        modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
        colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.surfaceContainer))
}

// Canonical full-width strip: only the scroll content has start/end gutters.
// Do not place this inside an already horizontally padded parent.
object GrizzlyLayout {
    val pageInset=12.dp
    val chipGap=8.dp
}
@Composable
fun GrizzlyChipStrip(state:LazyListState=rememberLazyListState(),modifier:Modifier=Modifier,content:LazyListScope.()->Unit) {
    LazyRow(modifier.fillMaxWidth(),state=state,
        contentPadding=PaddingValues(horizontal=GrizzlyLayout.pageInset),
        horizontalArrangement=Arrangement.spacedBy(GrizzlyLayout.chipGap),content=content)
}

@Composable
fun GrizzlyHelpDialog(@StringRes overview:Int?=null,includeReview:Boolean=false,onReplay:(()->Unit)?=null,replayEnabled:Boolean=true,onClose:()->Unit) {
    AlertDialog(onDismissRequest=onClose,title={Text(stringResource(R.string.help_title))},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if(overview!=null) {
                    Text(stringResource(overview))
                    val sections=when(overview) {
                        R.string.help_archives -> listOf(
                            R.string.help_plan_connect_title to R.string.help_plan_connect_body,
                            R.string.help_plan_import_title to R.string.help_plan_import_body,
                            R.string.help_plan_manage_title to R.string.help_plan_manage_body,
                            R.string.help_plan_sync_title to R.string.help_plan_sync_body)
                        R.string.help_xlsx_review -> listOf(
                            R.string.help_review_colors_title to R.string.help_review_colors_body,
                            R.string.help_review_correct_title to R.string.help_review_correct_body,
                            R.string.help_review_gestures_title to R.string.help_review_gestures_body)
                        R.string.help_archive_review -> listOf(
                            R.string.help_review_colors_title to R.string.help_review_colors_body,
                            R.string.help_review_gestures_title to R.string.help_review_gestures_body)
                        R.string.help_backup -> listOf(
                            R.string.help_backup_contents_title to R.string.help_backup_contents_body,
                            R.string.help_backup_restore_title to R.string.help_backup_restore_body,
                            R.string.help_backup_limits_title to R.string.help_backup_limits_body)
                        else -> emptyList()
                    }
                    sections.forEach { (heading,body)->
                        HorizontalDivider()
                        Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(heading),style=MaterialTheme.typography.titleSmall)
                            Text(stringResource(body),style=MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if(includeReview) {
                    if(overview!=null) HorizontalDivider()
                    Text(stringResource(R.string.review_title),style=MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.help_review_categories))
                    Text(stringResource(R.string.help_review_actions))
                    Text(stringResource(R.string.help_review_recheck))
                    Text(stringResource(R.string.help_review_support),style=MaterialTheme.typography.bodyMedium)
                }
            }
        },
        dismissButton={if(onReplay!=null) TextButton(onClick=onReplay,enabled=replayEnabled) {Text(stringResource(R.string.tour_replay))}},
        confirmButton={TextButton(onClick=onClose) {Text(stringResource(android.R.string.ok))}})
}
