package es.lapreperdespensa.util

import java.time.LocalDate

object ExpiryWindow {
    const val DAYS_AHEAD = 7L

    fun cutoff(today: LocalDate): LocalDate = today.plusDays(DAYS_AHEAD)

    fun isDue(expiresOn: LocalDate?, today: LocalDate): Boolean =
        expiresOn != null && !expiresOn.isAfter(cutoff(today))
}
