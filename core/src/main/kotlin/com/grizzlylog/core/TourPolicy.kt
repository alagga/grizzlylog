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
    PLAN(0), ARCHIVE(0), TRAINING(1), FEEDBACK(2), STATISTICS(3), CALENDAR(4), FINISH(4)
}
object AppIntroPolicy {
    const val DESTINATION="app-intro"
    const val VERSION=1
    fun canAdvance(step:AppIntroStep,tab:Int,planAdded:Boolean,archiveAdded:Boolean):Boolean =
        tab==step.tab && when(step) {
            AppIntroStep.PLAN->planAdded
            AppIntroStep.ARCHIVE->planAdded && archiveAdded
            else->planAdded && archiveAdded
        }
    fun shouldAutoStart(seen:Boolean,loaded:Boolean,existingData:Boolean,running:Boolean):Boolean =
        loaded && TourPolicy.shouldAutoStart(seen,!running && !existingData,false,false)
}
