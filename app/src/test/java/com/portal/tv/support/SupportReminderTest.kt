package com.portal.tv.support

import com.portal.tv.support.SupportReminder.Decision
import com.portal.tv.support.SupportReminder.WAIT_MS
import org.junit.Assert.assertEquals
import org.junit.Test

class SupportReminderTest {
    private val now = 1_000_000_000_000L

    @Test fun firstLookStartsTheWait() =
        assertEquals(Decision.SCHEDULE, SupportReminder.decide(false, 0, now))

    @Test fun waitsUntilTheTimeComes() {
        assertEquals(Decision.WAIT, SupportReminder.decide(false, now + 1, now))
        assertEquals(Decision.SHOW, SupportReminder.decide(false, now, now))
    }

    @Test fun aClockMovedBackStartsAgain() =
        assertEquals(Decision.SCHEDULE, SupportReminder.decide(false, now + WAIT_MS + 1, now))

    @Test fun neverAfterDone() =
        assertEquals(Decision.WAIT, SupportReminder.decide(true, now - WAIT_MS, now))
}
