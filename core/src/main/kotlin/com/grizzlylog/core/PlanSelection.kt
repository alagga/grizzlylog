package com.grizzlylog.core

data class BlockEntry(val id:Int,val title:String)
object PlanSelection {
    private val numbered=Regex("^\\s*block\\s*(\\d+)(?:\\s.*)?\\s*$",RegexOption.IGNORE_CASE)
    fun number(title:String):Int?=numbered.matchEntire(title)?.groupValues?.get(1)?.toIntOrNull()
    /** Input has already passed GridDiscovery.hasBlockStructure at the import boundary.
     * Titles affect ordering only. Leave custom tabs in their physical slots. */
    fun blocks(entries:List<BlockEntry>):List<BlockEntry> {
        val numberedTabs=entries.filter { number(it.title)!=null }
        if(numberedTabs.size<2) return entries
        val order=if(number(numberedTabs.first().title)!! < number(numberedTabs.last().title)!!)
            entries.asReversed() else entries
        val byNumber=numberedTabs.sortedByDescending { number(it.title) }.iterator()
        return order.map { if(number(it.title)==null) it else byNumber.next() }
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
