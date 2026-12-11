package com.traffic.escape.compat

import com.traffic.escape.compat.audio.AudioAssetCatalog
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.audio.AudioLifecyclePolicy
import com.traffic.escape.compat.audio.AudioSettings
import com.traffic.escape.compat.audio.AudioSettingsRepository
import com.traffic.escape.compat.audio.AudioSettingsStore
import com.traffic.escape.compat.audio.MusicTrack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AudioSystemTest {
    @Test
    fun `audio settings validate and persist across repository recreation`() {
        val store = MemoryAudioSettingsStore()
        val repository = AudioSettingsRepository(store)
        val updated = AudioSettings(
            musicEnabled = false,
            sfxEnabled = true,
            musicVolume = 0.35f,
            sfxVolume = 0.6f
        )
        repository.update(updated)

        assertEquals(updated, AudioSettingsRepository(store).settings)
        assertFailsWith<IllegalArgumentException> { AudioSettings(musicVolume = 1.01f) }
        assertFailsWith<IllegalArgumentException> { AudioSettings(sfxVolume = -0.01f) }
    }

    @Test
    fun `runtime catalog contains only suitable selected cues and music`() {
        assertEquals(
            setOf(
                "audio/sfx/Button click.mp3",
                "audio/sfx/Invalid move.mp3",
                "audio/sfx/Car exit.mp3",
                "audio/sfx/Level complete.mp3"
            ),
            AudioAssetCatalog.cuePaths.values.toSet()
        )
        assertEquals(
            AudioCue.BUTTON_CLICK.assetPath,
            AudioCue.VEHICLE_MOVED.assetPath
        )
        assertEquals(
            setOf(
                "audio/music/Gameplay background music.mp3",
                "audio/music/Victory music.mp3"
            ),
            AudioAssetCatalog.musicPaths.values.toSet()
        )
        assertTrue(AudioCue.entries.none { it.assetPath.contains("Coin") || it.assetPath.contains("Hint") })
        assertTrue(MusicTrack.entries.none { it.assetPath.contains("Main menu") })
    }

    @Test
    fun `lifecycle resumes only enabled music that was playing before pause`() {
        assertTrue(AudioLifecyclePolicy.shouldResumeMusic(musicEnabled = true, wasPlayingBeforePause = true))
        assertTrue(!AudioLifecyclePolicy.shouldResumeMusic(musicEnabled = false, wasPlayingBeforePause = true))
        assertTrue(!AudioLifecyclePolicy.shouldResumeMusic(musicEnabled = true, wasPlayingBeforePause = false))
    }

    private class MemoryAudioSettingsStore : AudioSettingsStore {
        private var value = AudioSettings()

        override fun load(): AudioSettings = value

        override fun save(settings: AudioSettings) {
            value = settings
        }
    }
}
