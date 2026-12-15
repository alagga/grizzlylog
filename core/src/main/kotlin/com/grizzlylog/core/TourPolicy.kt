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

enum class AppIntroStep(val tab:Int) {
    PLAN(0), TRAINING(1), FEEDBACK(2), STATISTICS(3), CALENDAR(4)
}
object AppIntroPolicy {
    const val DESTINATION="app-intro"
    const val VERSION=1
    /** The only required sample action is adding the plan. No archive or
     * workout editing gate. Every next step selects exactly the next tab. */
    fun advance(step:AppIntroStep,planAdded:Boolean):AppIntroStep? =
        if(!planAdded) step else AppIntroStep.entries.getOrNull(step.ordinal+1)
    fun previous(step:AppIntroStep):AppIntroStep =
        AppIntroStep.entries[(step.ordinal-1).coerceAtLeast(0)]
    fun shouldAutoStart(seen:Boolean,loaded:Boolean,existingData:Boolean,running:Boolean):Boolean =
        loaded && TourPolicy.shouldAutoStart(seen,!running && !existingData,false,false)
}

/** A notice acknowledged in a retained screen becomes eligible after the help reset. */
object NoticePolicy {
    fun shouldAutoShow(relevant:Boolean,busy:Boolean,suppressed:Boolean,revision:Long,acknowledgedRevision:Long):Boolean =
        relevant && !busy && !suppressed && revision!=acknowledgedRevision
}
