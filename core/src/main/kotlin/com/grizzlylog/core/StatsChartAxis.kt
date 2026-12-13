package com.grizzlylog.core

import kotlin.math.*

/** Deterministic display geometry; no fabricated measurements. */
data class StatsChartAxis(val low:Double,val high:Double,val ticks:List<Double>) {
    fun fraction(value:Double):Double=((value-low)/(high-low)).coerceIn(0.0,1.0)
    companion object {
        fun build(values:List<Double>,zeroBaseline:Boolean=false,rpe:Boolean=false):StatsChartAxis {
            if(rpe) return StatsChartAxis(0.0,10.0,(0..5).map { it*2.0 })
            val valid=values.filter { it.isFinite() && it>=0 }
            if(valid.isEmpty()) return StatsChartAxis(0.0,1.0,listOf(0.0,0.25,0.5,0.75,1.0))
            var low=if(zeroBaseline) 0.0 else valid.minOrNull()!!
            var high=valid.maxOrNull()!!
            if(high<=low) {
                val pad=max(1.0,high*.05)
                low=if(zeroBaseline) 0.0 else (low-pad).coerceAtLeast(0.0)
                high+=pad
            }
            val raw=((high-low)/4).coerceAtLeast(.001)
            val power=10.0.pow(floor(log10(raw)))
            val step=listOf(1.0,2.0,2.5,5.0,10.0).first { it*power>=raw*(1-1e-10) }*power
            val bottom=floor(low/step)*step
            val top=ceil(high/step)*step
            val count=((top-bottom)/step).roundToInt().coerceIn(1,10)
            return StatsChartAxis(bottom,top,(0..count).map { bottom+it*step })
        }
        fun xIndices(size:Int):List<Int> = when {
            size<=0 -> emptyList()
            size==1 -> listOf(0)
            size==2 -> listOf(0,1)
            else -> listOf(0,(size-1)/2,size-1)
        }
        fun selectedIndex(fraction:Double,size:Int):Int =
            if(size<=0) -1 else (fraction.coerceIn(0.0,1.0)*(size-1)).roundToInt()
    }
}
