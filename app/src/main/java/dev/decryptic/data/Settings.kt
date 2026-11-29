package dev.decryptic.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** App settings kept in the app's private storage. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _apiKey = MutableStateFlow(prefs.getString(KEY_API, "").orEmpty())

    /** Anthropic API key used to read clue text from the picture. Empty when not set. */
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    fun setApiKey(value: String) {
        val trimmed = value.trim()
        prefs.edit().putString(KEY_API, trimmed).apply()
        _apiKey.value = trimmed
    }

    private companion object {
        const val KEY_API = "anthropic_api_key"
    }
}
