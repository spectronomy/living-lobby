# API for Minecraft 1.21.1 on NeoForge

- `living-lobby-api-0.1.1-neoforge-1.21.1.jar` contains the Living Lobby API, the record types it exposes, and a declaration of its lobby phase type.
- `cuelib-api-0.2.1-neoforge-1.21.1.jar` contains CueLib's API classes for compiling the example add-on.
- [`sources/`](sources/) contains the Living Lobby API source for reference. Imports from the main mod and Minecraft are resolved by the corresponding dependencies when building the mod itself.

Use the JARs as `compileOnly`, as in the [example project](../docs/example-addon/build.gradle.kts). The API JARs have no mod entry points. Install the full matching Living Lobby and CueLib mods when launching the game and declare them as dependencies when distributing an add-on.
