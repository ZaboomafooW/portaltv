package com.portal.tv.support

import android.content.Context

/**
 * When the Google Play build reminds an adult to rate Portal or leave a tip: a few days after it first looks, and again a few
 * days after each reminder, until they tip, open Portal's Google Play page from a reminder or from setup, or ask not to be
 * reminded. Google Play never says whether someone rated, so going to the page counts.
 */
object SupportReminder {
    private const val PREFS = "portal_support_reminder"
    private const val KEY_DONE = "done"
    private const val KEY_NEXT = "next_at"

    internal const val WAIT_MS = 3 * 24 * 60 * 60 * 1000L

    enum class Decision { SHOW, WAIT, SCHEDULE }

    /**
     * [nextAt] is 0 before the first look. One that is further off than a whole wait means the TV's clock has moved back, so
     * the wait starts again. Pure, so it can be tested.
     */
    internal fun decide(done: Boolean, nextAt: Long, now: Long): Decision = when {
        done -> Decision.WAIT
        nextAt <= 0 || nextAt - now > WAIT_MS -> Decision.SCHEDULE
        now >= nextAt -> Decision.SHOW
        else -> Decision.WAIT
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Whether to remind now. Starts the wait if it isn't running. */
    fun isDue(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val p = prefs(context)
        val decision = decide(p.getBoolean(KEY_DONE, false), p.getLong(KEY_NEXT, 0), now)
        if (decision == Decision.SCHEDULE) later(context, now)
        return decision == Decision.SHOW
    }

    /** Ask again after another wait. */
    fun later(context: Context, now: Long = System.currentTimeMillis()) =
        prefs(context).edit().putLong(KEY_NEXT, now + WAIT_MS).apply()

    /** Never remind again. */
    fun stop(context: Context) = prefs(context).edit().putBoolean(KEY_DONE, true).apply()
}
