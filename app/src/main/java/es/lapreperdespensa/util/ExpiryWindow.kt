package es.lapreperdespensa.util

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ExpiryLevel { YELLOW, ORANGE, RED, PURPLE }

object ExpiryWindow {
    const val DAYS_AHEAD = 30L

    fun cutoff(today: LocalDate): LocalDate = today.plusDays(DAYS_AHEAD)

    fun isOverdue(expiresOn: LocalDate?, today: LocalDate): Boolean =
        expiresOn != null && expiresOn.isBefore(today)

    fun level(expiresOn: LocalDate?, today: LocalDate): ExpiryLevel? {
        if (expiresOn == null) return null
        val days = ChronoUnit.DAYS.between(today, expiresOn)
        return when {
            days < 0 || days > DAYS_AHEAD -> null
            days <= 2 -> ExpiryLevel.PURPLE
            days <= 7 -> ExpiryLevel.RED
            days <= 15 -> ExpiryLevel.ORANGE
            else -> ExpiryLevel.YELLOW
        }
    }
}
