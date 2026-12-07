package com.grizzlylog.core

/** Historical refresh cadence, independent from the selected block's foreground polling. */
object ArchiveRefresh {
    const val INTERVAL_MS=86_400_000L
    fun due(fetchedAt:Long,now:Long):Boolean =
        fetchedAt<=0 || fetchedAt>now || now-fetchedAt>=INTERVAL_MS
}
