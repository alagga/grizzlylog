package com.grizzlylog.app

import android.content.Context
import android.content.SharedPreferences

/** Only optional help prompts, never settings decisions or import-review acknowledgements. */
object HelpNoticePreferences {
    private const val STATISTICS_FILE="statistics_ui"
    const val COVERAGE_SUPPRESSED="coverage_suppressed"
    const val REVISION="notice_reset_revision"

    fun statistics(context:Context):SharedPreferences=context.getSharedPreferences(STATISTICS_FILE,Context.MODE_PRIVATE)

    fun reset(context:Context) {
        TourPreferences.reset(context)
        val prefs=statistics(context)
        // Bump even when not permanently suppressed: the retained statistics screen
        // may already have acknowledged the current notice in its saveable state.
        prefs.edit().remove(COVERAGE_SUPPRESSED)
            .putLong(REVISION,prefs.getLong(REVISION,0L)+1L).apply()
    }
}
