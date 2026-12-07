package com.grizzlylog.core

/** Historical refresh cadence, independent from the selected block's foreground polling. */
object ArchiveRefresh {
    const val INTERVAL_MS=86_400_000L
    enum class Outcome { CACHED, COMPLETE, INCOMPLETE, ABORTED }
    fun outcome(network:Boolean,traversed:Boolean,loaded:Int,total:Int,failed:Int):Outcome = when {
        !network -> Outcome.CACHED
        !traversed -> Outcome.ABORTED
        loaded==total && failed==0 -> Outcome.COMPLETE
        else -> Outcome.INCOMPLETE
    }
    // An explicit retry of an incomplete archive prioritizes missing/failed blocks.
    fun forceAll(requested:Boolean,total:Int,loaded:Int,failed:Int):Boolean = requested && loaded==total && failed==0
    fun shouldFetch(forceAll:Boolean,failed:Boolean,fetchedAt:Long?,now:Long):Boolean =
        forceAll || failed || fetchedAt==null || due(fetchedAt,now)
    fun due(fetchedAt:Long,now:Long):Boolean =
        fetchedAt<=0 || fetchedAt>now || now-fetchedAt>=INTERVAL_MS
}
