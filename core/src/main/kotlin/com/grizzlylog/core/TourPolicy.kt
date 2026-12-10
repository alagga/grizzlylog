package com.grizzlylog.core

/** Only a completed or explicitly skipped version suppresses the next first visit. */
object TourPolicy {
    fun key(destination:String,version:Int):String {
        require(destination.isNotBlank() && version>0)
        return destination+":"+version
    }
    fun shouldAutoStart(seen:Boolean,safe:Boolean,interacted:Boolean,active:Boolean):Boolean =
        !seen && safe && !interacted && !active
    fun next(index:Int,count:Int):Int {
        require(count>0 && index in 0 until count)
        return if(index+1<count) index+1 else -1
    }
}
