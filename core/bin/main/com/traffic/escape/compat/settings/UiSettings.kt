package com.traffic.escape.compat.settings

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

enum class ScreenOrientation {
    Auto,
    Portrait,
    Landscape
}

interface ScreenOrientationController {
    fun applyOrientation(orientation: ScreenOrientation)
}

object NoOpScreenOrientationController : ScreenOrientationController {
    override fun applyOrientation(orientation: ScreenOrientation) = Unit
}

data class UiSettings(
    val vibrationEnabled: Boolean = false,
    val uiScale: Float = DEFAULT_UI_SCALE,
    val orientation: ScreenOrientation = ScreenOrientation.Auto,
    val tutorialSeen: Boolean = false
) {
    init {
        require(uiScale in MIN_UI_SCALE..MAX_UI_SCALE) {
            "UI scale must be between $MIN_UI_SCALE and $MAX_UI_SCALE."
        }
    }

    companion object {
        const val MIN_UI_SCALE = 0.8f
        const val MAX_UI_SCALE = 1.2f
        const val DEFAULT_UI_SCALE = 1f
    }
}

interface UiSettingsStore {
    fun load(): UiSettings
    fun save(settings: UiSettings)
}

class PreferencesUiSettingsStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PREFERENCES_NAME)
) : UiSettingsStore {
    override fun load(): UiSettings {
        val orientation = preferences.getString(ORIENTATION_KEY)
            .let { stored -> ScreenOrientation.values().firstOrNull { it.name == stored } }
            ?: ScreenOrientation.Auto
        val scale = preferences.getFloat(UI_SCALE_KEY, UiSettings.DEFAULT_UI_SCALE)
            .coerceIn(UiSettings.MIN_UI_SCALE, UiSettings.MAX_UI_SCALE)
        return UiSettings(
            vibrationEnabled = preferences.getBoolean(VIBRATION_ENABLED_KEY, false),
            uiScale = scale,
            orientation = orientation,
            tutorialSeen = preferences.getBoolean(TUTORIAL_SEEN_KEY, false)
        )
    }

    override fun save(settings: UiSettings) {
        preferences.putBoolean(VIBRATION_ENABLED_KEY, settings.vibrationEnabled)
        preferences.putFloat(UI_SCALE_KEY, settings.uiScale)
        preferences.putString(ORIENTATION_KEY, settings.orientation.name)
        preferences.putBoolean(TUTORIAL_SEEN_KEY, settings.tutorialSeen)
        preferences.flush()
    }

    private companion object {
        const val PREFERENCES_NAME = "gridshift-ui"
        const val VIBRATION_ENABLED_KEY = "vibration-enabled"
        const val UI_SCALE_KEY = "ui-scale"
        const val ORIENTATION_KEY = "orientation"
        const val TUTORIAL_SEEN_KEY = "tutorial-seen"
    }
}

class UiSettingsRepository(
    private val store: UiSettingsStore,
    private val orientationController: ScreenOrientationController
) {
    var settings: UiSettings = store.load()
        private set

    init {
        orientationController.applyOrientation(settings.orientation)
    }

    fun setVibrationEnabled(enabled: Boolean) {
        update(settings.copy(vibrationEnabled = enabled))
    }

    fun setUiScale(scale: Float) {
        update(settings.copy(uiScale = scale.coerceIn(UiSettings.MIN_UI_SCALE, UiSettings.MAX_UI_SCALE)))
    }

    fun setOrientation(orientation: ScreenOrientation) {
        if (settings.orientation == orientation) return
        update(settings.copy(orientation = orientation))
        orientationController.applyOrientation(orientation)
    }

    fun markTutorialSeen() {
        update(settings.copy(tutorialSeen = true))
    }

    fun vibrateIfEnabled(durationMillis: Int = UI_TAP_VIBRATION_MILLIS) {
        require(durationMillis > 0) { "Vibration duration must be positive." }
        if (settings.vibrationEnabled) Gdx.input.vibrate(durationMillis)
    }

    private fun update(next: UiSettings) {
        if (settings == next) return
        store.save(next)
        settings = next
    }

    private companion object {
        const val UI_TAP_VIBRATION_MILLIS = 20
    }
}
