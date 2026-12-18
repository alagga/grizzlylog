package com.grizzlylog.core

/** Physical positions: moving the row left brings the half marker to the centre. */
enum class RepRow(val shift:Int) {
    HALF(-1), WHOLE(0), ROUGH(1);

    fun step(left:Boolean,whole:Int):RepRow {
        val next=shift+if(left) -1 else 1
        return when {
            next<0 && whole<1000 -> HALF
            next>0 -> ROUGH
            else -> WHOLE
        }
    }

    fun notation(whole:Int)=RepNotation(whole,half=this==HALF && whole<1000,rough=this==ROUGH)

    companion object {
        fun initial(value:RepNotation?)=when {
            value==null || value.rough && value.half -> WHOLE
            value.half -> HALF
            value.rough -> ROUGH
            else -> WHOLE
        }
    }
}
