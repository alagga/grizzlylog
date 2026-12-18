package com.grizzlylog.core

import kotlin.test.*

class VideoScrubTest {
    @Test fun seekInVisibleClip() {
        val window=VideoTimelineWindow(2000L,6000L)
        assertEquals(3000L,window.scrub(-.1f,3000,5000))
        assertEquals(4000L,window.scrub(.5f,3000,5000))
        assertEquals(4999L,window.scrub(1.1f,3000,5000))
        assertEquals(3010L,window.scrub(1f,3010,3011))
        assertEquals(3750L,window.scrub(window.fraction(3750),3000,5000))
    }
}
