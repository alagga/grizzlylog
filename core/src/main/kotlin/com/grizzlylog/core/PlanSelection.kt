package com.grizzlylog.core

data class BlockEntry(val id:Int,val title:String)
object PlanSelection {
    private val numbered=Regex("^\\s*block\\s*(\\d+)(?:\\s.*)?\\s*$",RegexOption.IGNORE_CASE)
    fun number(title:String):Int?=numbered.matchEntire(title)?.groupValues?.get(1)?.toIntOrNull()
    fun blocks(entries:List<BlockEntry>):List<BlockEntry> {
        val known=entries.filter { number(it.title)!=null || it.title.trim().equals("Post Wettkampf",true) }
        return (known.ifEmpty { entries }).sortedWith(compareByDescending<BlockEntry> { number(it.title) ?: -1 })
    }
    fun newBlocks(previous:Set<Int>,current:List<BlockEntry>):Set<Int> =
        if(previous.isEmpty()) emptySet() else blocks(current).map { it.id }.toSet()-previous
    fun newestWeek(weeks:List<WeekPreview>):Int? = weeks.filter { it.publication==Publication.AVAILABLE }
        .maxWithOrNull(compareBy<WeekPreview> { it.number }.thenBy { it.startColumn })?.startColumn
    fun completedWeek(publications:List<Publication>,completed:List<Boolean>):Boolean =
        publications.any { it==Publication.AVAILABLE } &&
            publications.all { it==Publication.AVAILABLE || it==Publication.HIDDEN } &&
            completed.size==publications.count { it==Publication.AVAILABLE } && completed.all { it }
}
