package com.grizzlylog.core

import kotlin.test.*

class VideoTrimTest {
    @Test fun timelineZoomContainsTheExactCutAndClampsToOriginal() {
        val full=VideoTimelineWindow.full(60000)
        assertTrue(full.shouldZoom(10000,11000))
        assertFalse(full.shouldZoom(10000,50000))
        assertEquals(VideoTimelineWindow(9500,11500),VideoTimelineWindow.around(60000,10000,11000))
        assertEquals(VideoTimelineWindow(0,2000),VideoTimelineWindow.around(60000,0,1000))
        assertEquals(VideoTimelineWindow(58000,60000),VideoTimelineWindow.around(60000,59000,60000))
        assertEquals(VideoTimelineWindow(0,300),VideoTimelineWindow.around(300,100,200))
        val tiny=VideoTimelineWindow.around(60000,10000,10001)
        assertEquals(500L,tiny.span)
        assertFalse(tiny.shouldZoom(10000,10001))
    }
    @Test fun cutsUseAbsoluteOriginalAndInvalidateOnlyChangedMedia() {
        val a=VideoTrim("content://example/video",1000,9000)
        val b=a.copy(startMs=2000,endMs=11000)
        assertEquals(a.original,b.original)
        assertNotEquals(a.revision,b.revision)
        assertNotEquals(a.cacheKey("session","1:1"),b.cacheKey("session","1:1"))
        assertNotEquals(a.cacheKey("session","1:1"),a.cacheKey("session","1:2"))
        val part=FeedbackPart("set:1:1","caption",a.original)
        assertNotEquals(part.signature,part.copy(mediaRevision=a.revision).signature)
        assertNotEquals(part.copy(mediaRevision=a.revision).signature,part.copy(mediaRevision=b.revision).signature)
        assertFailsWith<IllegalArgumentException>{VideoTrim("file:///wrong",0,100)}
        assertFailsWith<IllegalArgumentException>{VideoTrim(a.original,100,100)}
    }
    @Test fun firstUseAndDeferredSetupRespectManualEditing() {
        for(offer in listOf(false,true)) for(explicit in listOf(false,true)) {
            assertEquals(VideoOpenAction.SETUP,VideoFirstUse.action(false,offer,explicit))
            val expected=if(offer || explicit) VideoOpenAction.EDITOR else VideoOpenAction.NONE
            assertEquals(expected,VideoFirstUse.action(true,offer,explicit))
            assertEquals(expected,VideoFirstUse.afterSetup(offer,explicit))
            // Deferral leaves confirmation false: next selection asks again.
            assertEquals(VideoOpenAction.SETUP,VideoFirstUse.action(false,offer,explicit))
        }
        assertEquals(3,VideoOptions(true,true,VideoRetention.DEFAULT_DAYS).days)
        assertFailsWith<IllegalArgumentException>{VideoOptions(true,true,0)}
    }
    @Test fun retentionProtectsPendingAndRecentHandoff() {
        val day=VideoRetention.DAY_MS
        fun expired(age:Long,shared:Long?=0,referenced:Boolean=true,pending:Boolean=false,prepare:Boolean=true,days:Int=3,manual:Boolean=false)=
            VideoRetention.expired(age,0,shared,referenced,pending,prepare,days,manual)
        assertFalse(expired(day-1,manual=true))
        assertFalse(expired(2*day))
        assertTrue(expired(3*day))
        assertFalse(expired(100*day,days=-1))
        assertFalse(expired(100*day,pending=true))
        assertTrue(expired(day,referenced=false,days=-1))
        assertTrue(expired(day,prepare=false))
        assertFalse(expired(day,shared=null,pending=true))
        assertTrue(expired(VideoRetention.ON_DEMAND_MS,shared=null,prepare=false))
    }
}
