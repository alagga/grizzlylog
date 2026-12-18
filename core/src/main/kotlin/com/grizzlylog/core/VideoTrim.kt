package com.grizzlylog.core

/** Absolute offsets into the original, never into a prepared derivative. */
data class VideoTrim(val original:String,val startMs:Long,val endMs:Long) {
    init {
        require(original.startsWith("content://") && original.length<=8192)
        require(startMs>=0 && endMs>startMs && endMs<=Int.MAX_VALUE.toLong())
    }
    val revision:String get()=PlanParser.digest(original.length.toString()+":"+original+"|"+startMs+"|"+endMs)
    fun cacheKey(session:String,slot:String):String=PlanParser.digest(session.length.toString()+":"+session+"|"+slot+"|"+revision)
}

/** A viewport into the original duration; zooming never changes the cut. */
data class VideoTimelineWindow(val startMs:Long,val endMs:Long) {
    val span get()=endMs-startMs
    init { require(startMs>=0 && endMs>startMs) }
    fun fraction(position:Long)=(position.coerceIn(startMs,endMs)-startMs).toFloat()/span
    /** Convert a pointer in this zoom window to an absolute, playable clip position. */
    fun scrub(fraction:Float,start:Long,end:Long):Long {
        require(start>=0 && end>start)
        val offset=Math.round(span.toDouble()*fraction.coerceIn(0f,1f))
        return (startMs+offset).coerceIn(start,end-1)
    }
    fun shouldZoom(start:Long,end:Long)=end-start < span*.40 && span>500
    companion object {
        fun full(duration:Long)=VideoTimelineWindow(0,duration)
        fun around(duration:Long,start:Long,end:Long):VideoTimelineWindow {
            require(start>=0 && end>start && end<=duration)
            val width=maxOf(500L,(end-start)*2).coerceAtMost(duration)
            val left=(start-(width-(end-start))/2).coerceIn(0,duration-width)
            return VideoTimelineWindow(left,left+width)
        }
    }
}

object VideoRetention {
    val days=listOf(1,2,3,7,30,-1)
    const val DEFAULT_DAYS=3
    const val DAY_MS=86_400_000L
    const val ON_DEMAND_MS=3_600_000L
    /** Recent share URI grants may still be read; never immediately delete their file. */
    fun expired(now:Long,created:Long,shared:Long?,referenced:Boolean,pending:Boolean,
                prepare:Boolean,retentionDays:Int,manual:Boolean=false):Boolean {
        if(shared!=null && (now<shared || now-shared<DAY_MS)) return false
        if(manual) return true
        if(!referenced) return shared!=null || (now>=created && now-created>=ON_DEMAND_MS)
        if(prepare && pending) return false
        if(!prepare) return if(shared!=null) now-shared>=DAY_MS else now>=created && now-created>=ON_DEMAND_MS
        if(shared==null) return false
        if(retentionDays==-1) return false
        return now-shared>=retentionDays.takeIf { it in days }!!.toLong()*DAY_MS
    }
}

// The first-use decision is separate from the automatic editor preference:
// a manual edit is always available, even when automatic offering is disabled.
data class VideoOptions(val offer:Boolean,val prepare:Boolean,val days:Int) {
    init { require(days in VideoRetention.days) }
}
enum class VideoOpenAction { SETUP, EDITOR, NONE }
object VideoFirstUse {
    fun action(confirmed:Boolean,offer:Boolean,explicit:Boolean):VideoOpenAction =
        if(!confirmed) VideoOpenAction.SETUP
        else if(offer || explicit) VideoOpenAction.EDITOR else VideoOpenAction.NONE
    fun afterSetup(offer:Boolean,explicit:Boolean):VideoOpenAction =
        action(true,offer,explicit)
}
