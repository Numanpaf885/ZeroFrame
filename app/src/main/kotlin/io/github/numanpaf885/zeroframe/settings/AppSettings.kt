package io.github.numanpaf885.zeroframe.settings

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class ThemeMode { System, Light, Dark }

/** Theme and language preferences (plain SharedPreferences; excluded from backups like everything else). */
object AppSettings {
    private const val PREFS = "settings"
    private const val KEY_THEME = "theme"
    private const val KEY_LANGUAGE = "language"

    /** "" = follow the system, otherwise a language tag ("en", "es"). */
    val languages = listOf("", "en", "es")

    private val _theme = MutableStateFlow(ThemeMode.System)
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    fun init(context: Context) {
        val name = prefs(context).getString(KEY_THEME, ThemeMode.System.name)
        _theme.value = ThemeMode.entries.firstOrNull { it.name == name } ?: ThemeMode.System
    }

    fun setTheme(context: Context, mode: ThemeMode) {
        prefs(context).edit().putString(KEY_THEME, mode.name).apply()
        _theme.value = mode
    }

    fun language(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.get(0)?.language.orEmpty()
        } else {
            prefs(context).getString(KEY_LANGUAGE, "").orEmpty()
        }

    /** API 33+: the system's per-app language. Older: stored here and applied by [wrap]; the caller recreates the activity. */
    fun setLanguage(context: Context, tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            prefs(context).edit().putString(KEY_LANGUAGE, tag).apply()
        }
    }

    /** For activities' attachBaseContext below API 33. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = prefs(base).getString(KEY_LANGUAGE, "").orEmpty()
        if (tag.isEmpty()) return base
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return base.createConfigurationContext(config)
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
