plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api("com.badlogicgames.gdx:gdx:1.14.2")
    api("com.badlogicgames.gdx:gdx-freetype:1.14.2")
    testImplementation(kotlin("test-junit5"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
}

tasks.test {
    useJUnitPlatform()
}

sourceSets {
    test {
        resources.srcDir("../android/src/main/assets/levels")
    }
}

tasks.jar {
    archiveFileName.set("traffic-escape-core.jar")
}
