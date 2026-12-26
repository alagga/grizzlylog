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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription

enum class SettingsSection { ROOT, TRAINING, GENERAL, ARCHIVES, DIAGNOSTICS, BACKUP, HELP, DEVELOPER }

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
fun SettingsDestination(title:String,description:String,icon:Int,enabled:Boolean=true,navigates:Boolean=true,onOpen:()->Unit) {
    ListItem(
        headlineContent={Text(title,color=if(enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha=.38f))},
        supportingContent={Text(description,color=if(enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.38f))},
        leadingContent={Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.primary.copy(alpha=.12f)) { Icon(painterResource(icon),null,Modifier.padding(10.dp).size(24.dp),tint=MaterialTheme.colorScheme.primary.copy(alpha=if(enabled) 1f else .38f)) }},
        trailingContent=if(navigates) { { Icon(painterResource(R.drawable.ic_chevron_right),null,tint=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=if(enabled) 1f else .38f)) } } else null,
        modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(enabled=enabled,onClick=onOpen),
        colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.surfaceContainer)
    )
}

@Composable
fun SettingsToggle(title:String,description:String,checked:Boolean,enabled:Boolean=true,onChange:(Boolean)->Unit) {
    ListItem(headlineContent={Text(title)},supportingContent={Text(description)},
        trailingContent={Switch(checked=checked,onCheckedChange=onChange,enabled=enabled,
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

/** Topic registry shared by root, detail, settings and review destinations. */
private fun helpSections(topic:Int):List<Pair<Int,Int>> = when(topic) {
        R.string.help_plan -> listOf(R.string.help_plan_blocks_title to R.string.help_plan_blocks_body,
            R.string.help_plan_refresh_title to R.string.help_plan_refresh_body,
            R.string.faq_archive_q to R.string.faq_archive_a,
            R.string.faq_write_q to R.string.faq_write_a,
            R.string.help_plan_library_title to R.string.help_plan_library_body)
        R.string.help_training -> listOf(R.string.help_train_values_title to R.string.help_train_values_body,
            R.string.help_train_reps_title to R.string.help_train_reps_body,
            R.string.help_train_record_title to R.string.help_train_record_body,
            R.string.help_train_history_title to R.string.help_train_history_body,
            R.string.help_train_video_title to R.string.help_train_video_body,
            R.string.help_train_timer_title to R.string.help_train_timer_body,
            R.string.help_train_sync_title to R.string.help_train_sync_body)
        R.string.help_feedback -> listOf(R.string.help_feedback_edit_title to R.string.help_feedback_edit_body,
            R.string.help_feedback_send_title to R.string.help_feedback_send_body,
            R.string.help_feedback_archive_title to R.string.help_feedback_archive_body)
        R.string.help_history -> listOf(R.string.help_history_data_title to R.string.help_history_data_body,
            R.string.help_history_scope_title to R.string.help_history_scope_body)
        R.string.help_statistics -> listOf(R.string.help_stats_metrics_title to R.string.help_stats_metrics_body,
            R.string.help_stats_formula_title to R.string.help_stats_formula_body,
            R.string.help_stats_charts_title to R.string.help_stats_charts_body,
            R.string.help_stats_time_title to R.string.help_stats_time_body,
            R.string.help_stats_quality_title to R.string.help_stats_quality_body,
            R.string.help_stats_sources_title to R.string.help_stats_sources_body)
        R.string.help_calendar -> listOf(R.string.help_calendar_days_title to R.string.help_calendar_days_body,
            R.string.help_calendar_meets_title to R.string.help_calendar_meets_body,
            R.string.help_calendar_save_title to R.string.help_calendar_save_body)
        R.string.help_settings -> listOf(R.string.help_settings_sections_title to R.string.help_settings_sections_body,
            R.string.help_settings_data_title to R.string.help_settings_data_body)
        R.string.help_settings_training -> listOf(R.string.help_train_timer_title to R.string.help_train_timer_body,
            R.string.help_settings_sync_title to R.string.help_settings_sync_body,
            R.string.help_video_settings_title to R.string.help_video_settings_body,
            R.string.help_train_sync_title to R.string.help_train_sync_body)
        R.string.help_settings_general -> listOf(R.string.help_settings_browser_title to R.string.help_settings_browser_body)
        R.string.help_settings_help -> listOf(R.string.faq_title to R.string.faq_summary,
            R.string.intro_title to R.string.help_settings_intro_body,
            R.string.settings_notice_reset_title to R.string.help_settings_notice_reset_body)
        R.string.diagnostics_info -> listOf(R.string.help_diagnostics_record_title to R.string.help_diagnostics_record_body,
            R.string.help_diagnostics_share_title to R.string.help_diagnostics_share_body,
            R.string.help_diagnostics_buffer_title to R.string.help_diagnostics_buffer_body)
        R.string.help_developer -> listOf(R.string.help_developer_buffer_title to R.string.help_developer_buffer_body,
            R.string.help_developer_signing_title to R.string.help_developer_signing_body)
        R.string.help_archives -> listOf(R.string.help_plan_connect_title to R.string.help_plan_connect_body,
            R.string.faq_access_q to R.string.faq_access_a,
            R.string.faq_write_q to R.string.faq_write_a,
            R.string.help_plan_import_title to R.string.help_plan_import_body,
            R.string.help_plan_manage_title to R.string.help_plan_manage_body,
            R.string.help_plan_sync_title to R.string.help_plan_sync_body)
        R.string.help_xlsx_review -> listOf(R.string.help_review_colors_title to R.string.help_review_colors_body,
            R.string.help_review_correct_title to R.string.help_review_correct_body,
            R.string.help_review_gestures_title to R.string.help_review_gestures_body)
        R.string.help_archive_review -> listOf(R.string.help_review_colors_title to R.string.help_review_colors_body,
            R.string.help_review_gestures_title to R.string.help_review_gestures_body)
        R.string.help_backup -> listOf(R.string.help_backup_contents_title to R.string.help_backup_contents_body,
            R.string.help_backup_restore_title to R.string.help_backup_restore_body,
            R.string.help_backup_limits_title to R.string.help_backup_limits_body)
        else -> emptyList()
    }

@Composable
private fun HelpSection(heading:Int,body:Int) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(stringResource(heading),modifier=Modifier.semantics { this.heading() },style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.onSurface)
        Text(stringResource(body),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun GrizzlyHelpDialog(@StringRes overview:Int?=null,includeReview:Boolean=false,onReplay:(()->Unit)?=null,replayEnabled:Boolean=true,onClose:()->Unit) {
    AlertDialog(onDismissRequest=onClose,title={Text(stringResource(R.string.help_title))},
        text={
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                if(overview!=null) {
                    Text(stringResource(overview),style=MaterialTheme.typography.bodyMedium)
                    helpSections(overview).forEach { (heading,body)-> HelpSection(heading,body) }
                }
                if(includeReview) {
                    if(overview!=null) HorizontalDivider()
                    HelpSection(R.string.help_review_colors_title,R.string.help_review_categories)
                    HelpSection(R.string.help_review_gestures_title,R.string.help_review_actions)
                    HelpSection(R.string.help_review_recheck_title,R.string.help_review_recheck)
                    HelpSection(R.string.help_review_support_title,R.string.help_review_support)
                }
            }
        },
        dismissButton={if(onReplay!=null) TextButton(onClick=onReplay,enabled=replayEnabled) {Text(stringResource(R.string.tour_replay))}},
        confirmButton={TextButton(onClick=onClose) {Text(stringResource(android.R.string.ok))}})
}

// One navigation implementation for the real app and the isolated onboarding.
@Composable
fun GrizzlyBottomNavigation(selected:Int,onSelect:(Int)->Unit,newBlocks:Int=0,
                            highlighted:Int?=null,enabled:Boolean=true,anchors:TourAnchors?=null) {
    NavigationBar(containerColor=MaterialTheme.colorScheme.surface,tonalElevation=0.dp,windowInsets=WindowInsets(0,0,0,0)) {
        val labels=listOf(R.string.nav_plan,R.string.nav_training,R.string.feedback,R.string.stats_nav,R.string.calendar_nav)
        val icons=listOf(R.drawable.ic_nav_plan,R.drawable.ic_nav_training,R.drawable.ic_nav_feedback,R.drawable.ic_nav_statistics,R.drawable.ic_nav_calendar)
        labels.forEachIndexed { index,id ->
            NavigationBarItem(selected=selected==index,onClick={onSelect(index)},enabled=enabled,
                modifier=if(anchors!=null) Modifier.tourAnchor(anchors,"nav:$index") else Modifier,
                icon={BadgedBox(badge={
                    if(index==0 && newBlocks>0) Badge {Text(newBlocks.toString())}
                    else if(highlighted==index && selected!=index) Badge()
                }) { Icon(painterResource(icons[index]),contentDescription=stringResource(id),modifier=Modifier.size(24.dp)) }},
                label={Text(stringResource(id),maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)},alwaysShowLabel=true,
                colors=NavigationBarItemDefaults.colors(selectedIconColor=MaterialTheme.colorScheme.primary,
                    selectedTextColor=MaterialTheme.colorScheme.primary,indicatorColor=MaterialTheme.colorScheme.primary.copy(alpha=.12f)))
        }
    }
}

@Composable
fun FrequentlyAskedQuestions(onClose:()->Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val questions=listOf(
        R.string.faq_access_q to R.string.faq_access_a,
        R.string.faq_write_q to R.string.faq_write_a,
        R.string.faq_offline_q to R.string.faq_offline_a,
        R.string.faq_archive_q to R.string.faq_archive_a,
        R.string.faq_rep_q to R.string.faq_rep_a,
        R.string.faq_video_q to R.string.faq_video_a,
        R.string.faq_share_q to R.string.faq_share_a,
        R.string.faq_stats_q to R.string.faq_stats_a,
        R.string.faq_backup_q to R.string.faq_backup_a
    )
    AlertDialog(onDismissRequest=onClose,title={ Text(stringResource(R.string.faq_title)) },
        text={
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value=query,onValueChange={query=it.take(100)},singleLine=true,
                    label={Text(stringResource(R.string.faq_search))},modifier=Modifier.fillMaxWidth())
                androidx.compose.runtime.key(query) {
                    Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        var found=false
                        for((q,a) in questions) {
                            if(stringResource(q).contains(query.trim(),true) || stringResource(a).contains(query.trim(),true)) {
                                HelpSection(q,a)
                                found=true
                            }
                        }
                        if(!found) Text(stringResource(R.string.faq_empty))
                    }
                }
            }
        },
        confirmButton={ TextButton(onClick=onClose) { Text(stringResource(android.R.string.ok)) } })
}

@Composable
internal fun FeatureTitle(label:String,@StringRes topic:Int) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        IconButton(onClick={open=true}) {
            Icon(painterResource(R.drawable.ic_help),stringResource(R.string.help_title))
        }
    }
    if(open) GrizzlyHelpDialog(overview=topic,onClose={open=false})
}
