package com.grizzlylog.core

object AutoSyncSchedule {
    const val QUIET_MS=15000L
    const val MAX_WAIT_MS=60000L
    const val CHECK_MS=30000L
    fun delay(firstChange:Long,now:Long,flush:Boolean=false):Long =
        if(flush) 0 else minOf(QUIET_MS,(MAX_WAIT_MS-(now-firstChange).coerceAtLeast(0)).coerceAtLeast(0))
    fun retryDelay(failures:Int):Long = (30000L shl (failures-1).coerceIn(0,4)).coerceAtMost(300000L)
}
