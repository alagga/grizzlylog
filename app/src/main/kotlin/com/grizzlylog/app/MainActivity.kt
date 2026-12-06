package com.grizzlylog.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GrizzlyLog() }
    }
}
@Composable
private fun GrizzlyLog() {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(primary=Color(0xFFF0C064),background=Color(0xFF121212),surface=Color(0xFF242424))
        else lightColorScheme(primary=Color(0xFF765600),background=Color(0xFFF5F5F5))
    MaterialTheme(colorScheme=scheme) {
        Surface(modifier=Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
            Column(modifier=Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Image(painterResource(R.drawable.ic_bear),contentDescription=null,modifier=Modifier.size(64.dp))
                    Column {
                        Text(stringResource(R.string.app_name),style=MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.tagline),style=MaterialTheme.typography.labelMedium)
                    }
                }
                Text(stringResource(R.string.dev_title),style=MaterialTheme.typography.headlineSmall)
                Card { Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.status),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.dev_body))
                } }
            }
        }
    }
}
