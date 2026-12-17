package com.portal.tv.update

import android.content.Context

/**
 * What Google Play last said about a newer Portal, kept so Settings and the home screen can say so without asking again.
 * Only the Google Play build uses it. The daily check and its on/off switch are [UpdateChecks]'s, shared with the GitHub build.
 */
object PlayUpdates {
    private const val PREFS = "portal_play_updates"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Records a good answer: the version code on offer, or null for none. */
    fun saveCheck(context: Context, offered: Int?, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("checked", now).putInt("offered", offered ?: 0).apply()
    }

    fun markAttempt(context: Context, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("attempted", now).apply()
    }

    fun lastCheckedAt(context: Context): Long = prefs(context).getLong("checked", 0L)
    fun lastAttemptAt(context: Context): Long = prefs(context).getLong("attempted", 0L)

    /** Whether the last answer was a version newer than [installedCode]. */
    fun updateAvailable(context: Context, installedCode: Int): Boolean = isNewer(prefs(context).getInt("offered", 0), installedCode)

    internal fun isNewer(offered: Int, installedCode: Int): Boolean = offered > installedCode

    /** Asks Google Play now and keeps the answer. Throws if Google Play can't be asked. */
    suspend fun check(context: Context, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        markAttempt(app, now)
        saveCheck(app, PlayUpdateSource.offeredVersionCode(app), now)
    }
}
