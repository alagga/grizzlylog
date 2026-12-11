package com.grizzlylog.core

/** Retain the integer count and explicitly mark a half or imperfect repetition.
 * Metrics must not silently count fractional/rough performances as clean PRs. */
data class RepNotation(val whole:Int,val half:Boolean=false,val rough:Boolean=false) {
    init { require(whole in 0..1000 && (!half || whole<1000)) }
    val text:String get()=whole.toString()+(if(half) ",5" else "")+(if(rough) "~" else "")
    fun swipe(left:Boolean)=if(left) copy(half=whole<1000 && !half) else copy(rough=!rough)
    companion object {
        private val pattern=Regex("^([0-9]{1,4})([.,]5)?(~)?$")
        fun parse(raw:String):RepNotation? {
            val m=pattern.matchEntire(raw.trim()) ?: return null
            return runCatching { RepNotation(m.groupValues[1].toInt(),m.groupValues[2].isNotEmpty(),m.groupValues[3].isNotEmpty()) }.getOrNull()
        }
    }
}
