package dev.decryptic.data

import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** The app's own language, independent of the device's. Hebrew unless the user picks English. */
enum class AppLanguage(val tag: String) {
    HEBREW("he"),
    ENGLISH("en");

    val locale: Locale get() = Locale.forLanguageTag(tag)
    val isRtl: Boolean get() = this == HEBREW

    companion object {
        val DEFAULT = HEBREW
        fun fromTag(tag: String?) = entries.firstOrNull { it.tag == tag } ?: DEFAULT
    }
}

/** App settings kept in the app's private storage. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _apiKey = MutableStateFlow(prefs.getString(KEY_API, "").orEmpty())
    private val _language = MutableStateFlow(AppLanguage.fromTag(prefs.getString(KEY_LANGUAGE, null)))
    private val _guideShown = MutableStateFlow(prefs.getBoolean(KEY_GUIDE_SHOWN, false))

    /** Anthropic API key used to read clue text from the picture. Empty when not set. */
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    /** Whether the how-to-solve guide was already shown (it opens by itself only once). */
    val guideShown: StateFlow<Boolean> = _guideShown.asStateFlow()

    fun setGuideShown() {
        prefs.edit().putBoolean(KEY_GUIDE_SHOWN, true).apply()
        _guideShown.value = true
    }

    fun setApiKey(value: String) {
        val trimmed = value.trim()
        prefs.edit().putString(KEY_API, trimmed).apply()
        _apiKey.value = trimmed
    }

    /** Saved synchronously: the activity is recreated right after, and reads it while starting. */
    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.tag).commit()
        _language.value = language
    }

    companion object {
        private const val PREFS = "settings"
        private const val KEY_API = "anthropic_api_key"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_GUIDE_SHOWN = "solve_guide_shown_4"

        /** The language to show, read straight from storage (used before any view model exists). */
        fun language(context: Context): AppLanguage =
            AppLanguage.fromTag(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null))

        /** [base] with its resources, layout direction and date formats switched to the app's language. */
        fun localized(base: Context): Context {
            val language = language(base)
            Locale.setDefault(language.locale)
            val config = Configuration(base.resources.configuration)
            config.setLocale(language.locale)
            config.setLayoutDirection(language.locale)
            return base.createConfigurationContext(config)
        }
    }
}
