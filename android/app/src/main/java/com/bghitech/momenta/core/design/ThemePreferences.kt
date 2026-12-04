package com.bghitech.momenta.core.design

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MomentaThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(value: String?): MomentaThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: DARK
    }
}

data class MomentaAppearance(
    val mode: MomentaThemeMode = MomentaThemeMode.DARK,
    val palette: MomentaPalette = MomentaPalette.NEON,
    val effectsEnabled: Boolean = true
)

object ThemePreferences {
    private const val PREFERENCES = "momenta_appearance"
    private const val KEY_THEME = "theme"
    private const val KEY_PALETTE = "palette"
    private const val KEY_EFFECTS = "effects"

    private lateinit var appContext: Context
    private val mutableAppearance = MutableStateFlow(MomentaAppearance())
    val appearance: StateFlow<MomentaAppearance> = mutableAppearance.asStateFlow()

    fun initialize(context: Context) {
        appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        mutableAppearance.value = MomentaAppearance(
            mode = MomentaThemeMode.fromStorage(prefs.getString(KEY_THEME, null)),
            palette = MomentaPalette.fromStorage(prefs.getString(KEY_PALETTE, null)),
            effectsEnabled = prefs.getBoolean(KEY_EFFECTS, true)
        )
    }

    fun setMode(mode: MomentaThemeMode) {
        save(mutableAppearance.value.copy(mode = mode))
    }

    fun setPalette(palette: MomentaPalette) {
        save(mutableAppearance.value.copy(palette = palette))
    }

    fun setEffectsEnabled(enabled: Boolean) {
        save(mutableAppearance.value.copy(effectsEnabled = enabled))
    }

    private fun save(appearance: MomentaAppearance) {
        appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, appearance.mode.storageValue)
            .putString(KEY_PALETTE, appearance.palette.name)
            .putBoolean(KEY_EFFECTS, appearance.effectsEnabled)
            .apply()
        mutableAppearance.value = appearance
    }
}
