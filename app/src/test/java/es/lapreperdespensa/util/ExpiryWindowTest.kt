package es.lapreperdespensa.util

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpiryWindowTest {
    private val today = LocalDate.of(2026, 12, 9)

    @Test fun includesTodayPastAndSevenDaysAhead() {
        assertTrue(ExpiryWindow.isDue(today.minusDays(1), today))
        assertTrue(ExpiryWindow.isDue(today, today))
        assertTrue(ExpiryWindow.isDue(today.plusDays(7), today))
    }

    @Test fun excludesFutureAndUndatedBatches() {
        assertFalse(ExpiryWindow.isDue(today.plusDays(8), today))
        assertFalse(ExpiryWindow.isDue(null, today))
    }
}
