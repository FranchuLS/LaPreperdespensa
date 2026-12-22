package es.lapreperdespensa.i18n

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun Context.localDateTime(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
        .withLocale(resources.configuration.locales[0])
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
