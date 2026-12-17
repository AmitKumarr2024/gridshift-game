import org.gradle.api.tasks.Copy
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    kotlin("android")
}

val nativeConfigurations = mapOf(
    "armeabi-v7a" to configurations.create("nativesArmeabiV7a"),
    "arm64-v8a" to configurations.create("nativesArm64V8a"),
    "x86" to configurations.create("nativesX86"),
    "x86_64" to configurations.create("nativesX8664")
)
val packagedRoadAssets = layout.buildDirectory.dir("generated/roadAssets")
val packagedEnvironmentAssets = layout.buildDirectory.dir("generated/environmentAssets")
val packagedUiAssets = layout.buildDirectory.dir("generated/uiAssetsRedesign")
val packagedEffectAssets = layout.buildDirectory.dir("generated/effectAssets")
val packagedPedestrianAssets = layout.buildDirectory.dir("generated/pedestrianAssets")
val packagedAudioAssets = layout.buildDirectory.dir("generated/audioAssets")
val packagedFontAssets = layout.buildDirectory.dir("generated/fontAssets")
val packagedCarAssets = layout.buildDirectory.dir("generated/carAssets")

val copyRoadAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include("roads/**/*.png")
    }
    into(packagedRoadAssets)
}
val copyCarAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include(
            "cars/compact/*.png",
            "cars/hatchback/*.png",
            "cars/sedan/*.png",
            "cars/sports/*.png",
            "cars/suv/*.png",
            "cars/taxi/*.png",
            "cars/van/*.png"
        )
    }
    into(packagedCarAssets)
}
val copyEnvironmentAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include(
            "city/buildings/cafe/cafe-building.png",
            "city/buildings/convenience-store/convenience-store.png",
            "city/buildings/apartment/apartment-building.png",
            "city/buildings/office/office-building.png",
            "city/streetlights/streetlight-classic.png",
            "city/streetlights/streetlight-single-arm.png",
            "city/streetlights/streetlight-double-arm.png",
            "city/furniture/benches/bench-wooden.png",
            "city/furniture/trash-bins/trash-bin-green.png",
            "city/traffic-signs/sign-parking.png",
            "city/infrastructure/fences/fences/fence-metal.png",
            "city/infrastructure/fences/fences/fence-stone.png",
            "city/infrastructure/fences/fences/fence-wooden.png",
            "city/infrastructure/hedges/hedge-roadside.png",
            "city/infrastructure/road-barriers/road-barriers/road-barrier-red-white.png",
            "city/decorations/flower-planters/flower-planter-pink.png",
            "nature/trees/*.png",
            "nature/bushes/*.png",
            "nature/grass/*.png",
            "nature/flower-beds/*.png",
            "nature/gardens/*.png",
            "nature/decorative-plants/plant-broad-leaf-green.png"
        )
    }
    into(packagedEnvironmentAssets)
}
val copyUiAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include(
            "ui/brand/splash-scene.jpg",
            "ui/brand/home-parking-scene.png",
            "ui/brand/home-title.png",
            "ui/buttons/home-info-button.png",
            "ui/buttons/home-settings-button.png",
            "ui/brand/splash-puzzle.png",
            "ui/brand/game-icon.png",
            "ui/buttons/restart-button.png",
            "ui/buttons/hint-button.png",
            "ui/buttons/pause-button.png",
            "ui/hud/gameplay-pause-button.png",
            "ui/hud/gameplay-moves-panel.png",
            "ui/hud/gameplay-level-panel.png",
            "ui/hud/gameplay-cars-panel.png",
            "ui/hud/gameplay-restart-button.png",
            "ui/hud/gameplay-undo-button.png",
            "ui/hud/gameplay-hint-button.png",
            "ui/hud/gameplay-hint-message-panel.png",
            "ui/buttons/resume-button.png",
            "ui/buttons/home-button.png",
            "ui/buttons/back-button.png",
            "ui/pause/pause-panel.png",
            "ui/pause/pause-header.png",
            "ui/pause/pause-resume-button.png",
            "ui/pause/pause-restart-button.png",
            "ui/pause/pause-settings-button.png",
            "ui/pause/pause-home-button.png",
            "ui/buttons/home-play-button.png",
            "ui/buttons/home-play-arrow.png",
            "ui/buttons/home-levels-button.png",
            "ui/buttons/home-how-to-play-button.png",
            "ui/buttons/home-about-button.png",
            "ui/buttons/home-rate-button.png",
            "ui/buttons/home-exit-button.png",
            "ui/buttons/play-button.png",
            "ui/hud/counter-bar.png",
            "ui/icons/settings-icon.png",
            "ui/icons/star-gold.png",
            "ui/icons/star-silver.png",
            "ui/icons/star-outline.png",
            "ui/icons/trophy-icon.png",
            "ui/icons/lock-icon.png",
            "ui/icons/sound-on-icon.png",
            "ui/icons/sound-off-icon.png",
            "ui/icons/music-on-icon.png",
            "ui/icons/music-off-icon.png",
            "ui/settings/settings-panel.png",
            "ui/settings/sound-settings-row.png",
            "ui/settings/music-settings-row.png",
            "ui/settings/settings-screen-panel-top.png",
            "ui/settings/settings-screen-panel-middle.png",
            "ui/settings/settings-screen-panel-footer.png",
            "ui/settings/settings-screen-header.png",
            "ui/settings/settings-screen-back-button.png",
            "ui/settings/settings-screen-preferences.png",
            "ui/settings/settings-screen-sound-row.png",
            "ui/settings/settings-screen-music-row.png",
            "ui/settings/settings-screen-vibration-row.png",
            "ui/settings/settings-screen-orientation-row.png",
            "ui/settings/settings-screen-privacy-row.png",
            "ui/settings/settings-screen-about-row.png",
            "ui/settings/settings-screen-switch-on.png",
            "ui/settings/settings-screen-switch-off.png",
            "ui/settings/settings-screen-auto-button.png",
            "ui/settings/settings-screen-auto-button-off.png",
            "ui/settings/settings-screen-portrait-button.png",
            "ui/settings/settings-screen-landscape-button.png",
            "ui/settings/settings-screen-portrait-selected.png",
            "ui/settings/settings-screen-landscape-selected.png",
            "ui/settings/settings-screen-orientation-panel.png",
            "ui/about/about-background.png",
            "ui/about/about-panel.png",
            "ui/about/about-header.png",
            "ui/about/about-back-button.png",
            "ui/about/about-checker-left.png",
            "ui/about/about-checker-right.png",
            "ui/about/about-laurel-left.png",
            "ui/about/about-laurel-right.png",
            "ui/about/about-divider-left.png",
            "ui/about/about-divider-right.png",
            "ui/about/about-footer-decoration.png",
            "ui/about/about-game-title.png",
            "ui/about/about-version-tag.png",
            "ui/about/about-powered-by.png",
            "ui/about/about-description-panel.png",
            "ui/about/about-description-text.png",
            "ui/about/about-rate-button.png",
            "ui/about/about-share-button.png",
            "ui/about/about-contact-button.png",
            "ui/level-select/*.png",
            "ui/level-cards/level-card-locked.png",
            "ui/level-cards/level-card-unlocked-01.png",
            "ui/level-cards/level-card-unlocked-02.png",
            "ui/panels/level-complete-panel.png",
            "ui/badges/victory-badge.png"
        )
    }
    into(packagedUiAssets)
}
val copyEffectAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include(
            "effects/exits/exit-left.png",
            "effects/exits/exit-right.png",
            "effects/exits/exit-top.png",
            "effects/exits/exit-bottom.png",
            "effects/motion/speed-trails/speed-trail-red.png",
            "effects/motion/speed-trails/speed-trail-blue.png",
            "effects/motion/tire-skids/tire-skid-curve-01.png",
            "effects/particles/dust/dust-cloud-small.png",
            "effects/exit-glow/green-exit-energy-gate.png",
            "effects/celebration/confetti-burst.png",
            "effects/particles/confetti/curved-ribbon-particles.png",
            "effects/particles/stars/golden-star-cluster.png",
            "effects/celebration/golden-star-trail.png",
            "effects/celebration/golden-celebration-burst.png"
        )
    }
    into(packagedEffectAssets)
}
val copyPedestrianAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include("characters/pedestrians/*/spritesheet.png")
    }
    into(packagedPedestrianAssets)
}
val copyAudioAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include(
            "audio/music/Gameplay background music.mp3",
            "audio/music/Victory music.mp3",
            "audio/sfx/Button click.mp3",
            "audio/sfx/Invalid move.mp3",
            "audio/sfx/Car exit.mp3",
            "audio/sfx/Level complete.mp3"
        )
    }
    into(packagedAudioAssets)
}
val copyFontAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets/fonts")) {
        include("NotoSans-VF.ttf", "OFL.txt")
        into("fonts")
    }
    into(packagedFontAssets)
}

android {
    namespace = "com.traffic.escape.compat"
    buildFeatures {
        buildConfig = true
    }
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.traffic.escape.compat"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets.getByName("main").apply {
        assets.srcDir(packagedRoadAssets)
        assets.srcDir(packagedCarAssets)
        assets.srcDir(packagedEnvironmentAssets)
        assets.srcDir(packagedUiAssets)
        assets.srcDir(packagedEffectAssets)
        assets.srcDir(packagedPedestrianAssets)
        assets.srcDir(packagedAudioAssets)
        assets.srcDir(packagedFontAssets)
        jniLibs.srcDir(layout.buildDirectory.dir("generated/jniLibs"))
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation("com.badlogicgames.gdx:gdx-backend-android:1.14.2")

    nativeConfigurations.forEach { (abi, configuration) ->
        add(configuration.name, "com.badlogicgames.gdx:gdx-platform:1.14.2:natives-$abi")
        add(configuration.name, "com.badlogicgames.gdx:gdx-freetype-platform:1.14.2:natives-$abi")
    }
}

val copyAndroidNatives by tasks.registering(Copy::class) {
    nativeConfigurations.forEach { (abi, configuration) ->
        from(provider { configuration.files.map { zipTree(it) } }) {
            include("*.so")
            into(abi)
        }
    }
    into(layout.buildDirectory.dir("generated/jniLibs"))
}

tasks.configureEach {
    if (name.startsWith("merge") && name.endsWith("JniLibFolders")) {
        dependsOn(copyAndroidNatives)
    }
}

tasks.named("preBuild").configure {
    dependsOn(copyRoadAssets)
    dependsOn(copyCarAssets)
    dependsOn(copyEnvironmentAssets)
    dependsOn(copyUiAssets)
    dependsOn(copyEffectAssets)
    dependsOn(copyPedestrianAssets)
    dependsOn(copyAudioAssets)
    dependsOn(copyFontAssets)
}
