package com.traffic.escape.compat.audio

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound

enum class MusicTrack(val assetPath: String) {
    GAMEPLAY("audio/music/Gameplay background music.mp3"),
    VICTORY("audio/music/Victory music.mp3")
}

enum class AudioCue(val assetPath: String) {
    BUTTON_CLICK("audio/sfx/Button click.mp3"),
    VEHICLE_MOVED("audio/sfx/Button click.mp3"),
    INVALID_MOVE("audio/sfx/Invalid move.mp3"),
    TARGET_EXIT("audio/sfx/Car exit.mp3"),
    LEVEL_COMPLETE("audio/sfx/Level complete.mp3")
}

object AudioAssetCatalog {
    val musicPaths = MusicTrack.entries.associateWith(MusicTrack::assetPath)
    val cuePaths = AudioCue.entries.associateWith(AudioCue::assetPath)

    fun queue(manager: AssetManager) {
        musicPaths.values.forEach { path -> manager.load(path, Music::class.java) }
        cuePaths.values.distinct().forEach { path -> manager.load(path, Sound::class.java) }
    }

    fun loadedMusic(manager: AssetManager): Map<MusicTrack, Music> =
        musicPaths.mapValues { (track, path) ->
            check(manager.isLoaded(path, Music::class.java)) {
                "Music asset '${track.name}' at '$path' was not loaded."
            }
            manager.get(path, Music::class.java)
        }

    fun loadedCues(manager: AssetManager): Map<AudioCue, Sound> =
        cuePaths.mapValues { (cue, path) ->
            check(manager.isLoaded(path, Sound::class.java)) {
                "Sound asset '${cue.name}' at '$path' was not loaded."
            }
            manager.get(path, Sound::class.java)
        }
}
