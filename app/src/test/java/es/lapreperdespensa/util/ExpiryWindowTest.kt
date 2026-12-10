package es.lapreperdespensa.util

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpiryWindowTest {
    private val today = LocalDate.of(2026, 12, 9)

    @Test fun alertBoundariesAreInclusiveAndMostUrgentWins() {
        assertEquals(ExpiryLevel.YELLOW, ExpiryWindow.level(today.plusDays(30), today))
        assertEquals(ExpiryLevel.YELLOW, ExpiryWindow.level(today.plusDays(16), today))
        assertEquals(ExpiryLevel.ORANGE, ExpiryWindow.level(today.plusDays(15), today))
        assertEquals(ExpiryLevel.ORANGE, ExpiryWindow.level(today.plusDays(8), today))
        assertEquals(ExpiryLevel.RED, ExpiryWindow.level(today.plusDays(7), today))
        assertEquals(ExpiryLevel.RED, ExpiryWindow.level(today.plusDays(3), today))
        assertEquals(ExpiryLevel.PURPLE, ExpiryWindow.level(today.plusDays(2), today))
        assertEquals(ExpiryLevel.PURPLE, ExpiryWindow.level(today, today))
        assertNull(ExpiryWindow.level(today.plusDays(31), today))
        assertNull(ExpiryWindow.level(today.minusDays(1), today))
        assertNull(ExpiryWindow.level(null, today))
    }

    @Test fun expiryDayIsUsableUntilNextDay() {
        assertFalse(ExpiryWindow.isOverdue(today, today))
        assertTrue(ExpiryWindow.isOverdue(today, today.plusDays(1)))
        assertFalse(ExpiryWindow.isOverdue(null, today))
    }
}
