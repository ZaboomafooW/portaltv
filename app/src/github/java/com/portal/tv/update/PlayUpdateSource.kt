package com.portal.tv.update

import android.content.Context

/** The GitHub build isn't Google Play's to update (it updates from GitHub), so this stands in for the Play build's check. */
@Suppress("UNUSED_PARAMETER")
object PlayUpdateSource {
    fun installedFromPlay(context: Context): Boolean = false
    suspend fun offeredVersionCode(context: Context): Int? = null
}
