package com.grizzlylog.core
import java.math.BigDecimal
import kotlin.test.*

class FeedbackWorkflowTest {
    private val a=Actual(5,BigDecimal("150"),BigDecimal("8"))
    private val slot=FeedbackSlot("18:1","Squat",1,2,"18",true,false,a)
    private val entry=FeedbackEntry(slot.key,slot.exercise,1,2,a,"Set note","content://video")
    @Test fun exerciseReviewDoesNotRequireSetText() {
        val filmed=FeedbackWorkflow.queue("Montag",1,listOf(slot),listOf(entry.copy(note="")),mapOf("Squat" to "Overall"),"",exerciseFeedback=true)
        assertFalse(filmed.parts.any { it.missing || it.missingVideo })
        assertEquals("Squat Satz 1/2 5x150@8: Overall",filmed.parts.last().text)
        val declined=FeedbackWorkflow.queue("Montag",1,listOf(slot),listOf(entry.copy(note="",video=null)),emptyMap(),"",exerciseFeedback=true)
        assertFalse(declined.parts.last().missing)
        assertTrue(declined.parts.last().missingVideo)
        val grouped=FeedbackWorkflow.queue("Montag",1,listOf(slot.copy(grouped=true),slot.copy(key="18:2",index=2,grouped=true)),listOf(entry.copy(note="",key="18:2",index=2)),emptyMap(),"",exerciseFeedback=true)
        assertFalse(grouped.parts.any { it.missing || it.missingVideo })
        assertEquals("set:18:2",grouped.parts.last().id)
        val legacy=FeedbackWorkflow.queue("Montag",1,listOf(slot),listOf(entry),mapOf("Squat" to "Exercise note"),"",exerciseFeedback=true)
        assertEquals("Squat Satz 1/2 5x150@8: Set note\n\nExercise note",legacy.parts.last().text)
    }
    @Test fun reopenedSetCannotBeSharedAsConfirmed() {
        val q=FeedbackWorkflow.queue("Montag",1,listOf(slot),listOf(entry),mapOf("Squat" to "Overall"),"",exerciseFeedback=true,reopened=setOf(slot.key))
        assertTrue(q.parts.first { it.id=="set:"+slot.key }.missing)
        assertFalse(q.complete(q.parts.associate { it.id to it.signature }))
    }
    @Test fun explicitFilmMoveUsesActualReplacementNumber() {
        val a=slot.copy(exercise="Bench\nWK Stil")
        val b=a.copy(key="18:2",index=2,film=false)
        val moved=FeedbackWorkflow.effectiveSlots(listOf(a,b),mapOf(a.key to b.key))
        assertFalse(moved.first().film);assertTrue(moved.last().film)
        val q=FeedbackWorkflow.queue("Montag",1,moved,listOf(entry.copy(key=b.key,exercise=b.exercise,index=2,note="")),emptyMap(),"",exerciseFeedback=true)
        assertEquals("Bench Satz 2/2 5x150@8",q.parts.last().text)
        assertFalse(q.parts.last().missingVideo)
    }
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
    @Test fun forgottenVideoAllowsTextAfterAcknowledgment() {
        val noVideo=entry.copy(video=null)
        val q=FeedbackWorkflow.queue("Montag",1,listOf(slot),listOf(noVideo),mapOf("Squat" to "Exercise note"),"")
        val part=q.parts.last()
        assertFalse(part.missing)
        assertTrue(part.missingVideo)
        assertNull(part.video)
        assertEquals("Squat Satz 1/2 5x150@8: Set note\n\nExercise note",part.text)
        assertFalse(q.complete(mapOf("heading" to q.parts.first().signature)))
        val receipts=q.parts.associate { it.id to it.signature }
        assertTrue(q.complete(receipts))
        val filmed=FeedbackWorkflow.queue("Montag",1,listOf(slot),listOf(entry),mapOf("Squat" to "Exercise note"),"")
        assertFalse(filmed.complete(receipts))
        assertTrue(FeedbackWorkflow.queue("Montag",1,listOf(slot),listOf(noVideo.copy(note="")),emptyMap(),"").parts.any { it.missing })
        val optional=FeedbackWorkflow.queue("Montag",1,listOf(slot.copy(film=false)),listOf(noVideo),emptyMap(),"")
        assertFalse(optional.parts.last().missingVideo)
    }
    @Test fun groupedForgottenVideoAndPreferenceForRealVideo() {
        val group=listOf(slot.copy(grouped=true),slot.copy(key="18:2",index=2,grouped=true))
        val noVideo=entry.copy(video=null)
        val q=FeedbackWorkflow.queue("Tag 1",1,group,listOf(noVideo),emptyMap(),"")
        assertEquals(2,q.parts.size)
        assertTrue(q.parts.last().missingVideo)
        assertFalse(q.parts.any { it.missing })
        val filmed=FeedbackWorkflow.queue("Tag 1",1,group,listOf(noVideo,entry.copy(key="18:2",index=2)),emptyMap(),"")
        assertFalse(filmed.parts.any { it.missing || it.missingVideo })
        assertTrue(FeedbackWorkflow.queue("Tag 1",1,group,listOf(noVideo.copy(note="")),emptyMap(),"").parts.any { it.missing })
    }
}
