package com.grizzlylog.core
import java.math.BigDecimal
import kotlin.test.*

class FeedbackWorkflowTest {
    private val a=Actual(5,BigDecimal("150"),BigDecimal("8"))
    private val slot=FeedbackSlot("18:1","Squat",1,2,"18",true,false,a)
    private val entry=FeedbackEntry(slot.key,slot.exercise,1,2,a,"Set note","content://video")
    @Test fun orderCaptionAndReceipts() {
        val q=FeedbackWorkflow.queue("Montag",1,listOf(slot),listOf(entry),mapOf("Squat" to "Exercise note"),"Day note")
        assertEquals(listOf("heading","set:18:1","day"),q.parts.map { it.id })
        assertEquals("Squat Satz 1/2 5x150@8: Set note\n\nExercise note",q.parts[1].text)
        val receipts=q.parts.associate { it.id to it.signature }
        assertTrue(q.complete(receipts))
        assertFalse(FeedbackWorkflow.queue("Montag",1,listOf(slot),listOf(entry.copy(note="Changed")),emptyMap(),"Day note").complete(receipts))
        assertFalse(q.complete(receipts-"day"))
    }
    @Test fun requiredAndGrouped() {
        val missing=FeedbackWorkflow.queue("Tag 1",1,listOf(slot),emptyList(),emptyMap(),"")
        assertTrue(missing.parts.any { it.missing })
        assertFalse(missing.complete(missing.parts.associate { it.id to it.signature }))
        val group=listOf(slot.copy(grouped=true),slot.copy(key="18:2",index=2,grouped=true))
        val q=FeedbackWorkflow.queue("Tag 1",1,group,listOf(entry.copy(key="18:2",index=2)),emptyMap(),"")
        assertFalse(q.parts.any { it.missing })
        assertEquals(2,q.parts.size)
        assertFalse(FeedbackWorkflow.queue("Tag 1",1,null,emptyList(),emptyMap(),"").complete(emptyMap()))
        assertTrue(FeedbackWorkflow.queue("Tag 1",1,emptyList(),emptyList(),emptyMap(),"").complete(emptyMap()))
    }
}
