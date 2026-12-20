plugins {
    id("dev.kikugie.stonecutter")
    // each node takes one of these (build.gradle.kts): moddevgradle for neoforge, loom for fabric
    id("net.neoforged.moddev") version "2.0.149" apply false
    // 26.4 needs loom 1.19+ (older ones can't read its lwjgl's "3.4.3-mojang"), which wants gradle 9.8
    id("net.fabricmc.fabric-loom") version "1.19.7" apply false
    id("net.fabricmc.fabric-loom-remap") version "1.19.7" apply false
}
stonecutter active "1.21.1-neoforge"
