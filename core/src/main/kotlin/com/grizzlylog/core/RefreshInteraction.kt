package com.grizzlylog.core

/** Background reads of the existing cached plan do not own interactive UI actions. */
object RefreshInteraction {
    fun interruptible(busy:Boolean,refreshing:Boolean,interactive:Boolean,sameWorkbook:Boolean,targeted:Boolean,hasCache:Boolean)=
        busy && refreshing && !interactive && sameWorkbook && !targeted && hasCache
    fun blocksActions(busy:Boolean,interruptible:Boolean)=busy && !interruptible
}
