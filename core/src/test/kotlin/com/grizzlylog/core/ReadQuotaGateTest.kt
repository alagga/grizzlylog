package com.grizzlylog.core
import kotlin.test.*

class ReadQuotaGateTest {
    @Test fun noBurstAndGlobalCooldown() {
        val gate=ReadQuotaGate()
        assertEquals(0L,gate.reserveOrDelay(1000))
        assertEquals(1250L,gate.reserveOrDelay(1000))
        assertEquals(0L,gate.reserveOrDelay(2250))
        gate.penalize(2300,2)
        assertEquals(60000L,gate.reserveOrDelay(2300))
        gate.penalize(3300,90)
        assertEquals(90000L,gate.reserveOrDelay(3300))
        assertEquals(0L,gate.reserveOrDelay(93300))
    }
    @Test fun sleepingRechecksSharedGate() {
        val gate=ReadQuotaGate()
        var now=100L
        gate.acquire({now},{now+=it})
        gate.acquire({now},{now+=it})
        assertEquals(1350L,now)
    }
}
