package com.grizzlylog.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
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

enum class SettingsSection { ROOT, DIAGNOSTICS, BACKUP, DEVELOPER }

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
        colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.background)
    )
}
