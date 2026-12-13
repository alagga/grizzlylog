package com.grizzlylog.core

import kotlin.test.*

class FeedbackPortableReceiptTest {
    @Test fun preserveConfirmedTextWhenAttachmentCannotTravel() {
        val old=FeedbackPart("set:1:1","Squat 1/1",video="content://fixture/video")
        val next=old.copy(video=null,missingVideo=true)
        val before=FeedbackQueue(listOf(old),true)
        val after=FeedbackQueue(listOf(next),true)
        val status=FeedbackBackup.portable(before,after,mapOf(old.id to old.signature),emptySet())
        assertTrue(after.sent(next,status.receipts))
        assertEquals(setOf(old.id),status.missingMedia)
        val again=FeedbackBackup.portable(after,after,status.receipts,status.missingMedia)
        assertEquals(status,again)
    }
    @Test fun doNotConfirmModifiedOrUnsentFeedback() {
        val old=FeedbackPart("set:1:1","old",video="content://fixture/video")
        val changed=old.copy(text="new",video=null,missingVideo=true)
        val before=FeedbackQueue(listOf(old),true)
        val after=FeedbackQueue(listOf(changed),true)
        assertFalse(after.sent(changed,FeedbackBackup.portable(before,after,mapOf(old.id to old.signature),emptySet()).receipts))
        assertFalse(after.sent(changed,FeedbackBackup.portable(before,after,emptyMap(),emptySet()).receipts))
    }
}
