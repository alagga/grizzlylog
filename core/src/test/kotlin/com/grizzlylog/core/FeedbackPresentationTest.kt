package com.grizzlylog.core
import java.math.BigDecimal
import kotlin.test.*

class FeedbackPresentationTest {
    private val a=Actual(5,BigDecimal("100"),BigDecimal("8"))
    private val required=FeedbackSlot("3:1","Squat",1,2,"3",true,true,a)
    private val other=required.copy(key="3:2",index=2)
    private val optional=FeedbackSlot("4:1","Row",1,1,"4",false,false,a)
    private val slots=listOf(required,other,optional)
    @Test fun noOptionalPlanCardsAndRelevantRepairsOnly() {
        val q=FeedbackWorkflow.queue("Tag 1",1,slots,emptyList(),emptyMap(),"",exerciseFeedback=true)
        assertEquals(listOf("heading","set:3:1"),q.parts.map { it.id })
        assertEquals(listOf(required,other),FeedbackPresentation.repairSlots(q.parts.last(),slots))
        assertEquals("Squat",FeedbackPresentation.exercise(q.parts.last(),slots,emptySet()))
        assertTrue(FeedbackPresentation.repairSlots(q.parts.first(),slots).isEmpty())
        val optionalPart=FeedbackPart("set:4:1","Row",missing=true)
        assertEquals(listOf(optional),FeedbackPresentation.repairSlots(optionalPart,slots))
        val withNote=FeedbackWorkflow.queue("Tag 1",1,slots,emptyList(),mapOf("Row" to "Good"),"",exerciseFeedback=true)
        assertTrue(withNote.parts.any { FeedbackPresentation.exercise(it,slots,setOf("Row"))=="Row" })
    }
    @Test fun foldersAreIndependentOfMessageReceipts() {
        assertEquals(FeedbackPresentation.Folder.OPEN,FeedbackPresentation.folder(false,false))
        assertEquals(FeedbackPresentation.Folder.COMPLETE,FeedbackPresentation.folder(false,true))
        assertEquals(FeedbackPresentation.Folder.ARCHIVE,FeedbackPresentation.folder(true,false))
        assertEquals(FeedbackPresentation.Folder.ARCHIVE,FeedbackPresentation.folder(true,true))
        assertEquals(FeedbackPresentation.Folder.OPEN,FeedbackPresentation.folder(true,false,true))
    }
}
