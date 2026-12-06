package com.grizzlylog.core
import java.net.URI

object ExerciseLinks {
    fun safe(raw: String?): String? {
        if (raw.isNullOrBlank() || raw.length>4096) return null
        return runCatching {
            val u=URI(raw.trim())
            raw.trim().takeIf { u.scheme.equals("https",true) || u.scheme.equals("http",true) }
                ?.takeIf { !u.host.isNullOrBlank() && u.userInfo==null }
        }.getOrNull()
    }
    fun collect(vararg sources: String?): List<String> = sources.mapNotNull(::safe).distinct()
}
