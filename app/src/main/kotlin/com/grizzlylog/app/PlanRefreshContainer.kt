package com.grizzlylog.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Native nested-scroll gesture; translate content in the draw layer, not by relaying out each row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanRefreshContainer(enabled:Boolean,refreshing:Boolean,onRefresh:()->Unit,
                         modifier:Modifier=Modifier,content:@Composable BoxScope.()->Unit) {
    if(enabled) {
        val state=rememberPullToRefreshState()
        PullToRefreshBox(isRefreshing=refreshing,onRefresh=onRefresh,state=state,modifier=modifier.clipToBounds()) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                translationY=80.dp.toPx()*state.distanceFraction.coerceIn(0f,1.5f)
            },content=content)
        }
    } else Box(modifier=modifier,content=content)
}
