package es.lapreperdespensa.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import java.util.Locale

/**
 * Language chosen inside the app. An empty code follows the system locale.
 * The choice is stored in SharedPreferences so it can be read synchronously
 * from [android.app.Activity.attachBaseContext] before any coroutine runs.
 */
object AppLocales {
    const val SYSTEM = ""
    val SUPPORTED = listOf("es", "en", "fr", "de", "it", "pt", "gl")

    private const val PREFS = "app_language"
    private const val KEY_LANGUAGE = "language"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun language(context: Context): String =
        prefs(context).getString(KEY_LANGUAGE, SYSTEM) ?: SYSTEM

    /** Resources for the stored language; the base context when following the system. */
    fun wrap(base: Context): Context {
        val code = language(base)
        if (code == SYSTEM) return base
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(Locale(code)))
        return base.createConfigurationContext(config)
    }

    /** Persist the choice and refresh the default locale used by the whole process. */
    fun setLanguage(context: Context, code: String) {
        require(code == SYSTEM || code in SUPPORTED)
        prefs(context).edit().putString(KEY_LANGUAGE, code).apply()
        val target = if (code == SYSTEM) {
            Resources.getSystem().configuration.locales
        } else {
            LocaleList(Locale(code))
        }
        if (target.isEmpty) return
        Locale.setDefault(target.get(0))
        val app = context.applicationContext
        val config = Configuration(app.resources.configuration)
        config.setLocales(target)
        @Suppress("DEPRECATION")
        app.resources.updateConfiguration(config, app.resources.displayMetrics)
    }

    /** Workers and the central service can start without an Activity in this process. */
    fun applyStoredLanguage(context: Context) {
        setLanguage(context, language(context))
    }
}
