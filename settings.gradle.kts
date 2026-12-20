pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.neoforged.net/releases/")
        maven("https://maven.fabricmc.net/")
        maven("https://maven.kikugie.dev/releases")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("dev.kikugie.stonecutter") version "0.9.6"
}

// one source tree, nine version/loader nodes; 26.1.2-fabric also covers 26.1.1. dependencies live in each node.
// the code is written for neoforge; the fabric bits sit in //? if fabric comments (stonecutter turns them on there)
stonecutter {
    kotlinController = true
    centralScript = "build.gradle.kts"
    create(rootProject) {
        version("1.21.1-neoforge", "1.21.1")
        version("1.21.1-fabric", "1.21.1")
        version("26.4-fabric", "26.4")
        version("26.3-fabric", "26.3")
        version("26.2-fabric", "26.2")
        version("26.1.2-fabric", "26.1.2")
        version("1.21.11-fabric", "1.21.11")
        version("1.20.1-fabric", "1.20.1")
        version("1.20.1-forge", "1.20.1")
        vcsVersion = "1.21.1-neoforge"
    }
}

rootProject.name = "livinglobby"
