package com.grizzlylog.core

/** Additive archive merge: existing data wins on restore; normal archival
 * retains the newest snapshot by stable block ID, never by display name. */
object PlanLibraryPolicy {
    fun <T,K> merge(existing:List<T>,incoming:List<T>,key:(T)->K,stamp:(T)->Long,preferExisting:Boolean):List<T> {
        val result=linkedMapOf<K,T>()
        for(item in existing+incoming) {
            val id=key(item);val old=result[id]
            if(old==null || (!preferExisting && stamp(item)>stamp(old))) result[id]=item
        }
        return result.values.toList()
    }
    fun visible(id:String,active:String?,hidden:Set<String>):Boolean = id==active || id !in hidden
    fun canRemove(id:String,active:String?,configured:String?,retained:Boolean):Boolean =
        retained && id.isNotBlank() && id!=active && id!=configured
}
