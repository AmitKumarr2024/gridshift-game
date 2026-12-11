package com.traffic.escape.compat.audio

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound

internal object AudioLifecyclePolicy {
    fun shouldResumeMusic(musicEnabled: Boolean, wasPlayingBeforePause: Boolean): Boolean =
        musicEnabled && wasPlayingBeforePause
}

class GameAudioManager(
    assetManager: AssetManager,
    private val settingsStore: AudioSettingsStore
) {
    private enum class MusicTransition {
        NONE,
        FADING_OUT,
        FADING_IN
    }

    private val musicAssets = AudioAssetCatalog.loadedMusic(assetManager)
    private val soundAssets = AudioAssetCatalog.loadedCues(assetManager)
    private val settingsRepository = AudioSettingsRepository(settingsStore)
    private var currentMusic: Music? = null
    private var currentTrack: MusicTrack? = null
    private var requestedTrack: MusicTrack? = null
    private var pendingTrack: MusicTrack? = null
    private var transition = MusicTransition.NONE
    private var transitionElapsed = 0f
    private var paused = false
    private var wasPlayingBeforePause = false
    private var disposed = false

    val settings: AudioSettings
        get() = settingsRepository.settings

    fun setMusicEnabled(enabled: Boolean) {
        checkNotDisposed()
        if (settings.musicEnabled == enabled) return
        saveSettings(settings.copy(musicEnabled = enabled))
        if (enabled) {
            if (!paused) requestedTrack?.let(::playMusic)
        } else {
            stopCurrentMusic()
        }
    }

    fun setSfxEnabled(enabled: Boolean) {
        checkNotDisposed()
        if (settings.sfxEnabled == enabled) return
        saveSettings(settings.copy(sfxEnabled = enabled))
        if (!enabled) soundAssets.values.forEach(Sound::stop)
    }

    fun setMusicVolume(volume: Float) {
        checkNotDisposed()
        saveSettings(settings.copy(musicVolume = volume))
        applyMusicVolume()
    }

    fun setSfxVolume(volume: Float) {
        checkNotDisposed()
        saveSettings(settings.copy(sfxVolume = volume))
    }

    fun playMusic(track: MusicTrack) {
        checkNotDisposed()
        requestedTrack = track
        if (!settings.musicEnabled || paused) return
        if (pendingTrack == track) return

        if (currentTrack == track && currentMusic?.isPlaying == true) {
            pendingTrack = null
            if (transition == MusicTransition.FADING_OUT) {
                transition = MusicTransition.FADING_IN
                transitionElapsed = 0f
            }
            return
        }

        pendingTrack = track
        if (currentMusic?.isPlaying == true) {
            transition = MusicTransition.FADING_OUT
            transitionElapsed = 0f
        } else {
            startPendingMusic()
        }
    }

    fun stopMusic() {
        checkNotDisposed()
        stopCurrentMusic()
        requestedTrack = null
    }

    fun play(cue: AudioCue) {
        checkNotDisposed()
        if (!settings.sfxEnabled || paused) return
        val sound = soundAssets[cue]
            ?: error("No loaded sound asset is mapped to '${cue.name}'.")
        sound.play(settings.sfxVolume)
    }

    fun update(delta: Float) {
        checkNotDisposed()
        require(delta >= 0f)
        if (paused) return

        when (transition) {
            MusicTransition.NONE -> Unit
            MusicTransition.FADING_OUT -> {
                transitionElapsed = (transitionElapsed + delta).coerceAtMost(TRANSITION_SECONDS)
                applyMusicVolume()
                if (transitionElapsed >= TRANSITION_SECONDS) {
                    currentMusic?.stop()
                    currentMusic = null
                    currentTrack = null
                    transition = MusicTransition.NONE
                    startPendingMusic()
                }
            }
            MusicTransition.FADING_IN -> {
                transitionElapsed = (transitionElapsed + delta).coerceAtMost(TRANSITION_SECONDS)
                applyMusicVolume()
                if (transitionElapsed >= TRANSITION_SECONDS) {
                    transition = MusicTransition.NONE
                    applyMusicVolume()
                }
            }
        }
    }

    fun pause() {
        checkNotDisposed()
        if (paused) return
        paused = true
        wasPlayingBeforePause = currentMusic?.isPlaying == true
        currentMusic?.pause()
        soundAssets.values.forEach(Sound::pause)
    }

    fun resume() {
        checkNotDisposed()
        if (!paused) return
        paused = false
        if (settings.sfxEnabled) {
            soundAssets.values.forEach(Sound::resume)
        }
        if (AudioLifecyclePolicy.shouldResumeMusic(settings.musicEnabled, wasPlayingBeforePause)) {
            currentMusic?.play()
        } else if (settings.musicEnabled && currentMusic == null) {
            requestedTrack?.let(::playMusic)
        }
        wasPlayingBeforePause = false
    }

    fun dispose() {
        if (disposed) return
        stopCurrentMusic()
        soundAssets.values.forEach(Sound::stop)
        disposed = true
    }

    private fun startPendingMusic() {
        val nextTrack = pendingTrack ?: return
        pendingTrack = null
        val nextMusic = musicAssets[nextTrack]
            ?: error("No loaded music asset is mapped to '${nextTrack.name}'.")
        currentMusic?.stop()
        currentTrack = nextTrack
        currentMusic = nextMusic
        transition = MusicTransition.FADING_IN
        transitionElapsed = 0f
        nextMusic.isLooping = false
        nextMusic.volume = 0f
        nextMusic.play()
    }

    private fun stopCurrentMusic() {
        currentMusic?.stop()
        currentMusic = null
        currentTrack = null
        pendingTrack = null
        transition = MusicTransition.NONE
        transitionElapsed = 0f
        wasPlayingBeforePause = false
    }

    private fun applyMusicVolume() {
        val multiplier = when (transition) {
            MusicTransition.NONE -> 1f
            MusicTransition.FADING_OUT ->
                1f - (transitionElapsed / TRANSITION_SECONDS).coerceIn(0f, 1f)
            MusicTransition.FADING_IN ->
                (transitionElapsed / TRANSITION_SECONDS).coerceIn(0f, 1f)
        }
        currentMusic?.volume = settings.musicVolume * multiplier
    }

    private fun saveSettings(next: AudioSettings) {
        settingsRepository.update(next)
    }

    private fun checkNotDisposed() {
        check(!disposed) { "Audio manager has been disposed." }
    }

    private companion object {
        const val TRANSITION_SECONDS = 0.35f
    }
}
