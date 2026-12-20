# Living Lobby Developer Kit

Build add-ons, data packs, and resource packs for [Living Lobby](https://modrinth.com/project/living-lobby). The example Java add-on targets Minecraft **1.21.1**, **NeoForge**, and **Java 21**. It adds a kit picker to the lobby and waits for each player to pick before the adventure starts.

## Start here

| Build | Guide | Example |
| --- | --- | --- |
| Java add-on | [Events, API, and lobby menu](docs/addons.md) | [Starter kits](docs/example-addon/) |
| Data pack | [Emotes, poses, skits, and functions](docs/data-packs.md) | [Example data pack](docs/example-datapack/) |
| Resource pack | [Buttons, colors, sounds, and filters](docs/resource-packs.md) | [Example resource pack](docs/example-pack/) |

The [API files](api/) include sources for reference and compile-only JARs for Living Lobby 0.1.1 and CueLib 0.2.1. The add-on example uses the included Gradle wrapper and API JARs to build. To run it in Minecraft, supply the matching full mods separately.

See the [Living Lobby player guide](https://github.com/spectronomy/living-lobby-media/blob/main/wiki/README.md) for gameplay. Report add-on documentation or example issues in this repository. For bugs in the game mod, use the [Living Lobby issue tracker](https://github.com/spectronomy/living-lobby-media/issues).

## License

The documentation, Living Lobby API, and pack examples use the [Spectronomy Mod Permissions License 1.0](LICENSE). The starter Java add-on and the CueLib API classes use [MIT](LICENSES/MIT.txt). The Gradle wrapper retains its upstream notices.
