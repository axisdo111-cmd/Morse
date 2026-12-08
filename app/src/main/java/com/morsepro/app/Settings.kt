package com.morsepro.app

import android.content.Context

/** Options : visuel « Convention » (rectangle lumineux) activé par défaut, son et flash en option. */
data class Settings(
    val visual: Boolean = true,
    val sound: Boolean = false,
    val flash: Boolean = false,
    val wpm: Int = 12,
    val toneHz: Int = 700,
    val exerciseLevel: Int = 1,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("morse_pro", Context.MODE_PRIVATE)

    fun load(): Settings = Settings(
        visual = prefs.getBoolean("visual", true),
        sound = prefs.getBoolean("sound", false),
        flash = prefs.getBoolean("flash", false),
        wpm = prefs.getInt("wpm", 12),
        toneHz = prefs.getInt("toneHz", 700),
        exerciseLevel = prefs.getInt("exerciseLevel", 1),
    )

    fun save(s: Settings) {
        prefs.edit()
            .putBoolean("visual", s.visual)
            .putBoolean("sound", s.sound)
            .putBoolean("flash", s.flash)
            .putInt("wpm", s.wpm)
            .putInt("toneHz", s.toneHz)
            .putInt("exerciseLevel", s.exerciseLevel)
            .apply()
    }
}
