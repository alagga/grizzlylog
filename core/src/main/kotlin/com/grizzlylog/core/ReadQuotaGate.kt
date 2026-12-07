package com.grizzlylog.core

/** Shared read quota across foreground and historical readers. Sleep outside the monitor. */
class ReadQuotaGate(private val spacingMs:Long=1250L) {
    private var next=0L
    @Synchronized fun reserveOrDelay(now:Long):Long {
        if(now<next) return next-now
        next=now+spacingMs
        return 0
    }
    @Synchronized fun penalize(now:Long,retryAfterSeconds:Long?) {
        val delay=(retryAfterSeconds ?: 60L).coerceIn(60L,300L)*1000L
        next=maxOf(next,now+delay)
    }
    fun acquire(clock:()->Long,sleep:(Long)->Unit) {
        while(true) {
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            val wait=reserveOrDelay(clock())
            if(wait==0L) return
            sleep(wait)
        }
    }
}
