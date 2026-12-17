package com.portal.tv.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayUpdatesTest {
    @Test fun offeredVersionMustBeHigherThanInstalled() {
        assertTrue(PlayUpdates.isNewer(offered = 2_000, installedCode = 1_999))
        assertFalse(PlayUpdates.isNewer(offered = 2_000, installedCode = 2_000))
        assertFalse(PlayUpdates.isNewer(offered = 1_000, installedCode = 2_000))
    }

    @Test fun nothingOfferedIsNotAnUpdate() {
        assertFalse(PlayUpdates.isNewer(offered = 0, installedCode = 1))
    }
}
