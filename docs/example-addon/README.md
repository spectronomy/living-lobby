# Starter kits example

This add-on targets Minecraft 1.21.1 with NeoForge. It gives each player a kit picker in the lobby and delays the start until everyone has picked.

## Build

Install JDK 21, clone the developer kit, and open this directory in a terminal. The first build downloads Gradle, NeoForge, and their toolchain dependencies. The Living Lobby and CueLib API JARs are already available in the repository.

**Windows**

```powershell
.\gradlew.bat build
```

**macOS or Linux**

```sh
./gradlew build
```

The result is `build/libs/example_kits-1.0.0.jar`.

## Run

Put the full **Living Lobby 0.1.1** and **CueLib 0.2.1** NeoForge 1.21.1 JARs in this example's `libs/` directory, then run `./gradlew runClient` or `.\gradlew.bat runClient` on Windows. See the [build instructions](../../README.md#build-the-mod) for Living Lobby and the [matching CueLib files](../../dependencies/cuelib/). You can also install the built add-on and both full mods in the `mods/` directory of a matching Minecraft instance. In multiplayer, install all three on the server and each client.

Create a world with **More → Lobby** enabled. Open **Kit** in the lobby and pick a kit, then start the adventure. See the [API guide](../addons.md) for the corresponding event listeners and client controls.
