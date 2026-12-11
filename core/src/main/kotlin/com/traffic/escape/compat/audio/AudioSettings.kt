package com.traffic.escape.compat.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

data class AudioSettings(
    val musicEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val musicVolume: Float = 0.7f,
    val sfxVolume: Float = 0.8f
) {
    init {
        require(musicVolume in 0f..1f) { "Music volume must be between 0 and 1." }
        require(sfxVolume in 0f..1f) { "SFX volume must be between 0 and 1." }
    }
}

interface AudioSettingsStore {
    fun load(): AudioSettings
    fun save(settings: AudioSettings)
}

class AudioSettingsRepository(private val store: AudioSettingsStore) {
    var settings: AudioSettings = store.load()
        private set

    fun update(next: AudioSettings) {
        store.save(next)
        settings = next
    }
}

class PreferencesAudioSettingsStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PREFERENCES_NAME)
) : AudioSettingsStore {
    override fun load() = AudioSettings(
        musicEnabled = preferences.getBoolean(MUSIC_ENABLED_KEY, true),
        sfxEnabled = preferences.getBoolean(SFX_ENABLED_KEY, true),
        musicVolume = preferences.getFloat(MUSIC_VOLUME_KEY, 0.7f),
        sfxVolume = preferences.getFloat(SFX_VOLUME_KEY, 0.8f)
    )

    override fun save(settings: AudioSettings) {
        preferences.putBoolean(MUSIC_ENABLED_KEY, settings.musicEnabled)
        preferences.putBoolean(SFX_ENABLED_KEY, settings.sfxEnabled)
        preferences.putFloat(MUSIC_VOLUME_KEY, settings.musicVolume)
        preferences.putFloat(SFX_VOLUME_KEY, settings.sfxVolume)
        preferences.flush()
    }

    private companion object {
        const val PREFERENCES_NAME = "gridshift-audio"
        const val MUSIC_ENABLED_KEY = "music-enabled"
        const val SFX_ENABLED_KEY = "sfx-enabled"
        const val MUSIC_VOLUME_KEY = "music-volume"
        const val SFX_VOLUME_KEY = "sfx-volume"
    }
}
