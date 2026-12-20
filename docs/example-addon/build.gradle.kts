plugins {
    id("net.neoforged.moddev") version "2.0.149"
}

version = "1.0.0"
group = "com.example"
base.archivesName = "example_kits"

java.toolchain.languageVersion = JavaLanguageVersion.of(21)

neoForge {
    version = "21.1.267"
    mods {
        register("example_kits") { sourceSet(sourceSets.main.get()) }
    }
    runs {
        register("client") { client() } // the game with this addon, Living Lobby and CueLib in it
    }
}

dependencies {
    compileOnly(files(
        "../../api/living-lobby-api-0.1.1-neoforge-1.21.1.jar",
        "../../api/cuelib-api-0.2.1-neoforge-1.21.1.jar",
    ))
    runtimeOnly(fileTree("libs") {
        include("livinglobby-*.jar", "cuelib-*.jar")
    })
}

// this build is the neoforge one: fabric's entry class is for a fabric build (fabric.mod.json, KitsFabric)
sourceSets.main { java.exclude("**/KitsFabric.java") }

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
