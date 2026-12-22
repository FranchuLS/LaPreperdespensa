package es.lapreperdespensa.i18n

import androidx.annotation.StringRes

/** UI state stores resource IDs, not text frozen in the language active at creation. */
data class ResourceText(@StringRes val id: Int, val args: List<Any> = emptyList())
