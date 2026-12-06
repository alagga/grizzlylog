package com.grizzlylog.core
import kotlin.test.*
class SpreadsheetLinkTest {
    @Test fun links() {
        val id="synthetic_123456789012345"
        assertEquals(id,SpreadsheetLink.parse("https://docs.google.com/spreadsheets/d/$id/edit?usp=sharing"))
        assertEquals(id,SpreadsheetLink.parse(id))
        assertNull(SpreadsheetLink.parse("https://example.com/spreadsheets/d/$id"))
        assertNull(SpreadsheetLink.parse("https://docs.google.com/spreadsheets/d/short"))
    }
}
