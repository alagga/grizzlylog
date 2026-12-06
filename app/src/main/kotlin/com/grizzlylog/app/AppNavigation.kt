package com.grizzlylog.app

import androidx.compose.foundation.clickable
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
fun GrizzlyTopBar(title:String,onUp:(()->Unit)?=null,actions:@Composable RowScope.()->Unit={}) {
    TopAppBar(
        title={ Text(title,maxLines=1,overflow=TextOverflow.Ellipsis) },
        navigationIcon={ if(onUp!=null) IconButton(onClick=onUp) {
            Icon(painterResource(R.drawable.ic_back),stringResource(R.string.back))
        } },
        actions=actions,
        windowInsets=WindowInsets(0,0,0,0),
        colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background)
    )
}

@Composable
fun SettingsDestination(title:String,description:String,onOpen:()->Unit) {
    ListItem(
        headlineContent={Text(title)},
        supportingContent={Text(description)},
        trailingContent={Icon(painterResource(R.drawable.ic_chevron_right),null)},
        modifier=Modifier.fillMaxWidth().clickable(onClick=onOpen),
        colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.background)
    )
}
