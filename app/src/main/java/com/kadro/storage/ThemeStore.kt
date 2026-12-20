package com.kadro.storage

import android.content.Context
import com.kadro.model.AccentPalette
import com.kadro.model.AppAppearance
import com.kadro.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ThemeStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _appearance = MutableStateFlow(load())
    val appearance: StateFlow<AppAppearance> = _appearance.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        val next = _appearance.value.copy(themeMode = mode)
        _appearance.value = next
        save(next)
    }

    fun setAccentPalette(palette: AccentPalette) {
        val next = _appearance.value.copy(accentPalette = palette, useDynamicColor = false)
        _appearance.value = next
        save(next)
    }

    fun setUseDynamicColor(enabled: Boolean) {
        val next = _appearance.value.copy(useDynamicColor = enabled)
        _appearance.value = next
        save(next)
    }

    private fun load(): AppAppearance {
        return AppAppearance(
            themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null)),
            accentPalette = AccentPalette.fromKey(prefs.getString(KEY_ACCENT, null)),
            useDynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
        )
    }

    private fun save(value: AppAppearance) {
        prefs.edit()
            .putString(KEY_THEME_MODE, value.themeMode.storageKey)
            .putString(KEY_ACCENT, value.accentPalette.storageKey)
            .putBoolean(KEY_DYNAMIC_COLOR, value.useDynamicColor)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "kadro_appearance"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_ACCENT = "accent_palette"
        const val KEY_DYNAMIC_COLOR = "use_dynamic_color"
    }
}
