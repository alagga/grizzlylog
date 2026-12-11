package com.grizzlylog.core

/** A presentation projection of the real queue, not another list of plan exercises.
 * Only missing required/attached set data can expose repair actions. */
object FeedbackPresentation {
    enum class Folder { OPEN, COMPLETE, ARCHIVE }
    fun folder(archived:Boolean,complete:Boolean,running:Boolean=false)=when {
        archived && !running -> Folder.ARCHIVE
        complete -> Folder.COMPLETE
        else -> Folder.OPEN
    }
    fun exercise(part:FeedbackPart,slots:List<FeedbackSlot>,names:Set<String>):String? = when {
        part.id.startsWith("set:") -> slots.singleOrNull { it.key==part.id.removePrefix("set:") }?.exercise
        part.id.startsWith("group:") -> slots.filter { it.group==part.id.removePrefix("group:") && it.film && it.grouped }.map { it.exercise }.distinct().singleOrNull()
        part.id.startsWith("exercise:") -> names.singleOrNull { PlanParser.digest(it)==part.id.removePrefix("exercise:") }
        else -> null
    }
    fun repairSlots(part:FeedbackPart,slots:List<FeedbackSlot>):List<FeedbackSlot> {
        if(part.id.startsWith("group:") && part.missing)
            return slots.filter { it.group==part.id.removePrefix("group:") && it.grouped && it.film }
        if(!part.id.startsWith("set:")) return emptyList()
        val slot=slots.singleOrNull { it.key==part.id.removePrefix("set:") } ?: return emptyList()
        return when {
            part.missingVideo && slot.film && slot.grouped ->
                slots.filter { it.group==slot.group && it.grouped && it.film }
            part.missing && slot.film -> listOf(slot)
            part.missingVideo && slot.film -> listOf(slot)
            part.video!=null -> listOf(slot)
            else -> emptyList()
        }
    }
}
