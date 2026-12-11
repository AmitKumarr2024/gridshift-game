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
val packagedCarAssets = layout.buildDirectory.dir("generated/carAssets")
val packagedRoadAssets = layout.buildDirectory.dir("generated/roadAssets")

val copyCarAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets/cars")) {
        include("**/*.png")
        exclude("preview.png")
    }
    into(packagedCarAssets)
}
val copyRoadAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include("roads/**/*.png")
    }
    into(packagedRoadAssets)
}

android {
    namespace = "com.traffic.escape.compat"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.traffic.escape.compat"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets.getByName("main").apply {
        assets.srcDir(packagedCarAssets)
        assets.srcDir(packagedRoadAssets)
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
    dependsOn(copyCarAssets)
    dependsOn(copyRoadAssets)
}
