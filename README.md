# Living Lobby

[Living Lobby](https://modrinth.com/project/living-lobby) adds cinematic spawn lobbies to Minecraft, with ready checks, group photos, and mid-game rest stops. This repository contains the mod's full [source and resources](src/), its Gradle build, and the developer kit for add-ons and packs.

## Build the mod

Install JDK 25 and Python 3, then run these commands from the repository root. Gradle uses Java toolchains for the older Minecraft targets. The setup script downloads the pinned third-party integration JARs into `libs/` and verifies their checksums. The matching [CueLib builds](dependencies/cuelib/) are included.

**Windows**

```powershell
python tools/setup_build_dependencies.py
.\gradlew.bat :1.21.1-neoforge:build
```

**macOS or Linux**

```sh
python3 tools/setup_build_dependencies.py
./gradlew :1.21.1-neoforge:build
```

The NeoForge JAR is written to `versions/1.21.1-neoforge/build/libs/`. Replace `1.21.1-neoforge` with one of the [other build targets](versions/) to select a different Minecraft version or loader.

## Develop an add-on or pack

| Build | Guide | Example |
| --- | --- | --- |
| Java add-on | [Events, API, and lobby menu](docs/addons.md) | [Starter kits](docs/example-addon/) |
| Data pack | [Emotes, poses, skits, and functions](docs/data-packs.md) | [Example data pack](docs/example-datapack/) |
| Resource pack | [Buttons, colors, sounds, and filters](docs/resource-packs.md) | [Example resource pack](docs/example-pack/) |

The [API files](api/) include sources for reference and compile-only JARs for Living Lobby 0.1.1 and CueLib 0.2.1. The add-on example targets Minecraft 1.21.1 on NeoForge and uses Java 21. For in-game testing, use the built Living Lobby JAR and the matching CueLib JAR.

See the [Living Lobby player guide](docs/player-guide.md) for gameplay. Report add-on documentation or example issues in this repository. For bugs in the game mod, use the [Living Lobby issue tracker](https://github.com/spectronomy/living-lobby-media/issues).

## License

The mod source, documentation, Living Lobby API, and pack examples are available under the [Spectronomy Mod Permissions License 1.0](LICENSE). The starter Java add-on and CueLib API classes use [MIT](LICENSES/MIT.txt). [Bundled CueLib dependencies](dependencies/cuelib/LICENSE) and [JavaMP3](src/main/resources/META-INF/licenses/JavaMP3.txt) retain their own licenses. The Gradle wrapper retains its upstream notices.
