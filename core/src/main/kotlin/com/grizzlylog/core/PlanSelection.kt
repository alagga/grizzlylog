package com.grizzlylog.core

data class BlockEntry(val id:Int,val title:String)
object PlanSelection {
    private val numbered=Regex("^\\s*block\\s*(\\d+)(?:\\s.*)?\\s*$",RegexOption.IGNORE_CASE)
    fun number(title:String):Int?=numbered.matchEntire(title)?.groupValues?.get(1)?.toIntOrNull()
    // Normalize only for classification. Sheets ranges and cached identities need the exact title.
    private val transition=Regex("^(?:ü|ue)bergangs[\\s-]*woche$",RegexOption.IGNORE_CASE)
    fun isTransition(title:String)=transition.matches(title.trim())
    fun blocks(entries:List<BlockEntry>):List<BlockEntry> {
        val numberedTabs=entries.filter { number(it.title)!=null }
        val post=entries.filter { it.title.trim().equals("Post Wettkampf",true) }
        val weeks=entries.filter { isTransition(it.title) }
        if(numberedTabs.isEmpty()) return (weeks+post).ifEmpty { entries }
        val ordered=numberedTabs.sortedByDescending { number(it.title) }.toMutableList()
        if(weeks.isNotEmpty()) {
            // Use sheet position for an unnumbered week, never assign a synthetic block number.
            // Respect both newest-first and oldest-first workbooks. A later Block N+1 wins.
            val newestFirst=if(numberedTabs.size>1 && number(numberedTabs.first().title)!! <
                number(numberedTabs.last().title)!!) entries.asReversed() else entries
            var previous:BlockEntry?=null
            for(tab in newestFirst) {
                if(isTransition(tab.title)) {
                    val index=previous?.let { ordered.indexOf(it)+1 } ?: 0
                    ordered.add(index,tab)
                    previous=tab
                } else if(number(tab.title)!=null) previous=tab
            }
        }
        return ordered+post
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
