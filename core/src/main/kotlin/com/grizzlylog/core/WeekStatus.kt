package com.grizzlylog.core

enum class WeekStatus { UNKNOWN, COMPLETE, IN_PROGRESS, UPCOMING }
data class DayEvidence(val publication:Publication,val confirmed:Boolean=false,val localProgress:Boolean=false,val importedProgress:Boolean=false,val importedFull:Boolean=false)

object WeekStatusPolicy {
    /** Import alone is not proof of explicit completion. Older imported/empty weeks
     * are unknown, while a partially logged current week is in progress. */
    fun status(days:List<DayEvidence>,historical:Boolean):WeekStatus {
        val available=days.filter { it.publication==Publication.AVAILABLE }
        val unresolved=days.any { it.publication==Publication.NOT_RELEASED || it.publication==Publication.NEEDS_REVIEW }
        if(available.isNotEmpty() && !unresolved && available.all { it.confirmed }) return WeekStatus.COMPLETE
        if(available.any { it.localProgress || it.confirmed }) return WeekStatus.IN_PROGRESS
        if(historical || (available.isNotEmpty() && available.all { it.importedFull })) return WeekStatus.UNKNOWN
        if(available.any { it.importedProgress }) return WeekStatus.IN_PROGRESS
        return WeekStatus.UPCOMING
    }
}
