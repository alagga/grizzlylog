package com.grizzlylog.core

/** A check is explicit completion evidence, not a numeric observation. */
object CompletionMarkers {
    const val CHECK="✓"
    private val aliases=setOf(CHECK,"done","erledigt")
    fun isMarker(value:String)=value.trim().lowercase(java.util.Locale.ROOT) in aliases
    fun isGap(value:String)=value.trim() in setOf("–","-")
    private val atom="(?:✓|[0-9]+(?:[.,][0-9]+)?|\\?)"
    private val triple=Regex("^($atom)[x×]($atom)@($atom)$")
    private val pair=Regex("^($atom)@($atom)$")
    fun compact(value:String):Triple<String,String,String>? {
        if(CHECK !in value) return null
        triple.matchEntire(value)?.let { return Triple(it.groupValues[1],it.groupValues[2],it.groupValues[3]) }
        pair.matchEntire(value)?.let { return Triple("",it.groupValues[1],it.groupValues[2]) }
        return null
    }
    // A compact check token, standalone check/legacy alias, or an explicit positional gap.
    val token=Regex("(?:(?=$atom[x×]$atom@$atom(?=\\s|$))(?=\\S*✓)$atom[x×]$atom@$atom|(?=$atom@$atom(?=\\s|$))(?=\\S*✓)$atom@$atom|✓|done|erledigt|–|-)(?=\\s|$)",RegexOption.IGNORE_CASE)
    fun encodeGroup(slots:List<String?>)=slots.joinToString(" ") { it ?: "–" }
}
