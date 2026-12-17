package com.portal.tv.update

import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.ktx.requestAppUpdateInfo

/**
 * Asks Google Play whether a newer Portal is on offer, in the Google Play build. Portal only asks and says so; the update
 * itself is Google Play's, which Portal opens on request ([com.portal.tv.ui.PlayStore]).
 */
object PlayUpdateSource {
    /** Whether Google Play installed this copy. A copy put on by hand or by adb isn't Play's to update. */
    fun installedFromPlay(context: Context): Boolean = runCatching {
        context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName == "com.android.vending"
    }.getOrDefault(false)

    /** The version code Google Play offers for this TV, or null if there is no newer one. Throws if Google Play can't be asked. */
    suspend fun offeredVersionCode(context: Context): Int? {
        val info = AppUpdateManagerFactory.create(context).requestAppUpdateInfo()
        return if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) info.availableVersionCode() else null
    }
}
