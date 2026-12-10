package com.grizzlylog.core

enum class RestTimerDisplay { ASK, TIMER, HIDDEN }
object RestTimerPolicy {
    fun display(asked:Boolean,enabled:Boolean,running:Boolean,finished:Boolean,hidden:Boolean):RestTimerDisplay =
        when {
            !running || finished -> RestTimerDisplay.HIDDEN
            !asked -> RestTimerDisplay.ASK
            enabled && !hidden -> RestTimerDisplay.TIMER
            else -> RestTimerDisplay.HIDDEN
        }
}
