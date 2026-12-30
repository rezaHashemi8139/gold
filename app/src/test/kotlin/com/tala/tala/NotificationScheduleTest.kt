package com.tala.tala

import com.tala.tala.NotificationInterval.EVERY_12_HOURS
import com.tala.tala.NotificationInterval.EVERY_15_MINUTES
import com.tala.tala.NotificationInterval.EVERY_30_MINUTES
import com.tala.tala.NotificationInterval.EVERY_45_MINUTES
import com.tala.tala.NotificationInterval.EVERY_5_HOURS
import com.tala.tala.NotificationInterval.HOURLY
import com.tala.tala.NotificationInterval.OFF
import java.util.GregorianCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun t(hour: Int, minute: Int = 0, second: Int = 0, day: Int = 23) =
    GregorianCalendar(2026, 10, day, hour, minute, second).timeInMillis

class NotificationScheduleTest {
    private val anchor = t(14) // picked at 13:20 -> counted from 14:00

    private fun next(i: NotificationInterval, now: Long) = nextRegularNotification(now, i, anchor)

    @Test
    fun `hourly notifies on the hour`() {
        assertEquals(t(5), next(HOURLY, t(4, 59)))
        assertEquals(t(6), next(HOURLY, t(5)))
        assertEquals(t(6), next(HOURLY, t(5, 0, 3)))
        assertEquals(t(7), next(HOURLY, t(6, 30)))
    }

    @Test
    fun `short intervals stay on the clock`() {
        assertEquals(t(9, 15), next(EVERY_15_MINUTES, t(9, 1)))
        assertEquals(t(10), next(EVERY_30_MINUTES, t(9, 31)))
        // 45 minutes from 14:00 (and backwards): … 13:15, 14:00, 14:45, 15:30 …
        assertEquals(t(14), next(EVERY_45_MINUTES, t(13, 20)))
        assertEquals(t(15, 30), next(EVERY_45_MINUTES, t(14, 50)))
    }

    @Test
    fun `long intervals count from the next full hour after picking`() {
        assertEquals(t(14), next(EVERY_5_HOURS, t(13, 20)))
        assertEquals(t(19), next(EVERY_5_HOURS, t(14)))
        assertEquals(t(0, day = 24), next(EVERY_5_HOURS, t(19)))
        assertEquals(t(2, day = 24), next(EVERY_12_HOURS, t(14)))
        assertNull(next(OFF, t(13)))
    }

    @Test
    fun `next full hour`() {
        assertEquals(t(14), nextFullHour(t(13, 20)))
        assertEquals(t(14), nextFullHour(t(13)))
        assertEquals(t(0, day = 24), nextFullHour(t(23, 59, 59)))
    }

    private fun check(now: Long, interval: NotificationInterval, alert: Boolean) =
        nextPriceCheck(now, interval, anchor, alert)

    @Test
    fun `negative-bubble checks fill the gaps every 15 minutes`() {
        assertEquals(PriceCheck(t(14, 15), false), check(t(14, 1), HOURLY, true))
        assertEquals(PriceCheck(t(15), true), check(t(14, 50), HOURLY, true))
    }

    @Test
    fun `each setting works alone, and all off means nothing is scheduled`() {
        assertEquals(PriceCheck(t(15), true), check(t(14, 1), HOURLY, false))
        assertEquals(PriceCheck(t(14, 15), false), check(t(14, 1), OFF, true))
        assertNull(check(t(14, 1), OFF, false))
    }

    @Test
    fun `saved names are the ones existing installs already have`() {
        assertEquals(
            listOf(
                "every15Minutes", "every30Minutes", "every45Minutes", "hourly", "every2Hours",
                "every5Hours", "every10Hours", "every12Hours", "off",
            ),
            NotificationInterval.entries.map { it.savedName },
        )
        assertEquals(HOURLY, NotificationInterval.fromSaved(null))
        assertEquals(EVERY_30_MINUTES, NotificationInterval.fromSaved("every30Minutes"))
    }
}
