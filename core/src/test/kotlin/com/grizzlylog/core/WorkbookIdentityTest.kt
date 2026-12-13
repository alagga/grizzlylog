package com.grizzlylog.core

import kotlin.test.*

class WorkbookIdentityTest {
    @Test fun identicalBytesIndependentOfName() {
        val bytes=byteArrayOf(1,2,3)
        assertTrue(WorkbookIdentity.same(bytes,bytes.copyOf()))
        assertEquals(WorkbookIdentity.sha256(bytes),WorkbookIdentity.sha256(bytes.copyOf()))
        assertEquals("039058c6f2c0cb492c533b0a4d14ef77cc0f78abccced5287d84a1a2011cfb81",WorkbookIdentity.sha256(bytes))
        assertFalse(WorkbookIdentity.same(bytes,byteArrayOf(1,2,4)))
        assertNotEquals(WorkbookIdentity.sha256(bytes),WorkbookIdentity.sha256(byteArrayOf(1,2,4)))
    }
}
