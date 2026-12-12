package io.github.xgifsaver

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _fxTwitterFallback = MutableStateFlow(prefs.getBoolean(KEY_FX, true))
    /** Whether a failed X lookup may be retried through api.fxtwitter.com. */
    val fxTwitterFallback: StateFlow<Boolean> = _fxTwitterFallback.asStateFlow()

    private val _updateCheck = MutableStateFlow(prefs.getBoolean(KEY_UPDATE, true))
    /** Whether to ask GitHub for a newer release on launch. */
    val updateCheck: StateFlow<Boolean> = _updateCheck.asStateFlow()

    fun setFxTwitterFallback(on: Boolean) {
        prefs.edit().putBoolean(KEY_FX, on).apply()
        _fxTwitterFallback.value = on
    }

    fun setUpdateCheck(on: Boolean) {
        prefs.edit().putBoolean(KEY_UPDATE, on).apply()
        _updateCheck.value = on
    }

    private companion object {
        const val KEY_FX = "fxtwitter_fallback"
        const val KEY_UPDATE = "update_check"
    }
}
