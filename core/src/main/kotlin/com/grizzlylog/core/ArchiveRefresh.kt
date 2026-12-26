package com.grizzlylog.core

/** Historical refresh cadence, independent from the selected block's foreground polling. */
object ArchiveRefresh {
    enum class Outcome { CACHED, COMPLETE, INCOMPLETE, ABORTED }
    fun outcome(network:Boolean,traversed:Boolean,loaded:Int,total:Int,failed:Int):Outcome = when {
        !network -> Outcome.CACHED
        !traversed -> Outcome.ABORTED
        loaded==total && failed==0 -> Outcome.COMPLETE
        else -> Outcome.INCOMPLETE
    }
    // An explicit retry of an incomplete archive prioritizes missing/failed blocks.
    fun forceAll(requested:Boolean,total:Int,loaded:Int,failed:Int):Boolean = requested && loaded==total && failed==0
    // Historical content can change without tab metadata changing. Manual refresh
    // and opening the tab are the explicit invalidation paths for that case.
    fun shouldFetch(forceAll:Boolean,failed:Boolean,fetchedAt:Long?,now:Long):Boolean =
        forceAll || failed || fetchedAt==null || fetchedAt<=0 || fetchedAt>now
}
