package com.grizzlylog.core

object SpreadsheetLink {
    private val id = Regex("[A-Za-z0-9_-]{20,200}")
    private val link = Regex("^https://docs\\.google\\.com/spreadsheets/d/([A-Za-z0-9_-]{20,200})(?:[/?#].*)?$")
    fun parse(input: String): String? {
        val trimmed=input.trim()
        return if (id.matches(trimmed)) trimmed else link.matchEntire(trimmed)?.groupValues?.get(1)
    }
}
