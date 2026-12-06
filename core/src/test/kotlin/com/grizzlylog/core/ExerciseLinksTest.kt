package com.grizzlylog.core
import kotlin.test.*
class ExerciseLinksTest {
    @Test fun onlyWebLinks() {
        assertEquals(listOf("https://youtu.be/example"),ExerciseLinks.collect("https://youtu.be/example","javascript:alert(1)","https://youtu.be/example","file:///tmp/x","https://user@host.test"))
        assertNull(ExerciseLinks.safe("intent://x"))
        assertNull(ExerciseLinks.safe("https:///nohost"))
    }
}
