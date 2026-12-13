package com.grizzlylog.core

/** Only fixed labels, never identity, raw values, names or exception text.
 * Called after the existing preflight has rejected a target, not for authorization. */
object WriteDiagnostics {
    fun snapshotReasons(snapshot:CellSnapshot):List<String> = buildList {
        if(snapshot.field==null) add("field")
        if(!snapshot.uniqueMapping) add("mapping")
        if(snapshot.hidden) add("hidden")
        if(snapshot.formula) add("formula")
        if(snapshot.protected) add("protected")
        if(snapshot.richText) add("rich_text")
    }
    fun changedReasons(before:CellSnapshot,after:CellSnapshot):List<String> = buildList {
        if(before.identity!=after.identity || before.field!=after.field) add("identity")
        if(before.rawType!=after.rawType) add("type_changed")
        if(before.rawValue!=after.rawValue) add("value_changed")
    }
}
