package com.grizzlylog.core

import java.math.BigDecimal
import kotlin.test.*

class TrainingTest {
    private val target = Prescription(12, null, BigDecimal("8"))
    private val set = Actual(12, BigDecimal("150.0"), BigDecimal("8"))
    @Test fun canonical() {
        assertEquals("150@8", EntryCodec.encode(set, target, Layout.INDIVIDUAL))
        assertEquals("11x150@8", EntryCodec.encode(set.copy(reps=11), target, Layout.INDIVIDUAL))
        assertEquals("12x150@8; 11x150@8", EntryCodec.encodeGroup(listOf(set,set.copy(reps=11)),target))
        assertEquals(11, EntryCodec.decode("11x147,5@8",12,Layout.INDIVIDUAL)?.reps)
        assertNull(EntryCodec.decode("11@8",12,Layout.GROUPED))
        assertNull(EntryCodec.decode("150@6-7",12,Layout.INDIVIDUAL))
        assertNull(EntryCodec.decode("150@11",12,Layout.INDIVIDUAL))
        assertEquals(2, EntryCodec.decodeGroup("12x150@8; 11x150@8")?.size)
        assertNull(EntryCodec.decodeGroup("12x150@8; 11@8"))
    }
    @Test fun suggestOnlyMatchingTargets() {
        assertEquals(set.kg, Suggestions.accessoryWeight(true,true,target,target,set))
        assertNull(Suggestions.accessoryWeight(false,true,target,target,set))
        assertNull(Suggestions.accessoryWeight(true,false,target,target,set))
        assertNull(Suggestions.accessoryWeight(true,true,target.copy(reps=10),target,set))
    }
    @Test fun sessionAndCaption() {
        assertFalse(SessionDraft("s",1).canFinish())
        assertTrue(SessionDraft("s",1,sessionRpe=BigDecimal("7.5")).canFinish())
        assertEquals("Row Satz 2/3 12x150@8: gut", SetSnapshot("x","Row",2,3,target,set,true,"gut").caption())
    }
    @Test fun safety() {
        val c = CellSnapshot(CellIdentity("synthetic",1,10,5,"layout"),null,"blank",AthleteField.ACTUAL,false,false,false,false,true)
        assertEquals(WriteDecision.ALLOW,preflight(c,c))
        assertEquals(WriteDecision.CONFLICT,preflight(c,c.copy(rawValue="150@8")))
        assertEquals(WriteDecision.CONFLICT,preflight(c,c.copy(identity=c.identity.copy(row=11))))
        assertEquals(WriteDecision.UNSAFE,preflight(c,c.copy(hidden=true)))
        assertEquals(WriteDecision.UNSAFE,preflight(c,c.copy(formula=true)))
        assertEquals(WriteDecision.UNSAFE,preflight(c,c.copy(uniqueMapping=false)))
        assertEquals(WriteDecision.UNSAFE,preflight(c,c.copy(field=null)))
    }
}
