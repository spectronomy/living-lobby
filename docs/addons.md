# Addons for Living Lobby

An addon is a mod of your own that hooks into the lobby. It hears what happens there, can hold up the start with a
reason, makes the lobby do things, and puts its own buttons, panels and wheel slots into the lobby's menu. For what
needs no code there are [resource packs](resource-packs.md) (the look and the sounds) and [data packs](data-packs.md)
(the emotes, skits and poses, and functions at the lobby's moments).

[example-addon](example-addon) is a whole one. Everyone picks a starter kit in the lobby. The host can't start until
they all have: "Alex hasn't picked a kit yet". Each player gets their kit as the game starts. Each section below
points at the part of it that does the thing.

The API is the packages `dev.spectronomy.livinglobby.api` (the server's side) and `dev.spectronomy.livinglobby.api.client`
(the menu). See the [API files and source reference](../api/). Everything outside these packages may change in any
version, except the data records exposed by the API: `Emote`, `Skit` and `Pose`.

## Setting up

Living Lobby needs the matching CueLib build. Fabric supports 1.20.1, 1.21.1, 1.21.11, 26.1.1–26.1.2 (one
`26.1.2-fabric` jar), 26.2, 26.3 and 26.4; Forge supports 1.20.1; NeoForge supports 1.21.1. Fabric also needs
Fabric API and Forge Config API Port. The public API is shared: `LivingLobbyApi.isOn()` and `LobbyEvent.Start.Post`
are available on every node. The example below targets Minecraft 1.21.1 on NeoForge. It compiles against the two API
JARs in this repository. For other targets, build against the full mod JARs for your Minecraft version and loader.

```kotlin
// build.gradle.kts, with ModDevGradle
dependencies {
    compileOnly(files("../../api/living-lobby-api-0.1.1-neoforge-1.21.1.jar"))
    compileOnly(files("../../api/cuelib-api-0.2.1-neoforge-1.21.1.jar"))
    runtimeOnly(fileTree("libs") { include("livinglobby-*.jar", "cuelib-*.jar") })
}
```

In `neoforge.mods.toml`, depend on Living Lobby and load after it:

```toml
[[dependencies.your_mod]]
modId = "livinglobby"
type = "required"
versionRange = "[0.1.1,)"
ordering = "AFTER"
side = "BOTH"
```

[example-addon/build.gradle.kts](example-addon/build.gradle.kts) is all of it. Forge 1.20.1 uses `mods.toml`,
`mandatory = true` dependencies, and a `pack.mcmeta` for its resources; use MDG's `modImplementation` for released
SRG jars in a development workspace. An addon that should also work without
Living Lobby can make it `"optional"` and touch the API only when `ModList.get().isLoaded("livinglobby")`.

On Fabric, declare Living Lobby and CueLib in `fabric.mod.json` and use the Fabric JARs with Loom. The example includes
the Fabric entrypoint as a porting reference alongside `KitsNeoForge`. The Gradle build here targets NeoForge.

## What happens: events

Listen with `LobbyEvent.listen`, on either loader; the events come on the server thread:

```java
LobbyEvent.listen(LobbyEvent.Join.class, e -> e.player().sendSystemMessage(Component.literal("Hi!")));
```

On NeoForge the events are also on `NeoForge.EVENT_BUS` (`listen` adds to it), so `addListener` and `@SubscribeEvent`
work as well.

| Event | When | Gives you |
|---|---|---|
| `LobbyEvent.Open` | the world opens with its lobby on (again after quitting and coming back), or a rest stop begins | the server |
| `LobbyEvent.Join` | someone stands in the lobby, the menu open | the player |
| `LobbyEvent.Leave` | someone leaves before the start (logs out, is kicked) | the player |
| `LobbyEvent.Ready` | a guest says they're ready, or not any more | the player, ready or not |
| `LobbyEvent.Countdown` | the start's countdown begins, or is called off | who pressed it, its ticks (-1: off) |
| `LobbyEvent.Start.Pre` | the start is asked for, and again as the countdown ends | everyone; `deny(reason)` |
| `LobbyEvent.Start.Post` | the game has started, everyone let go | everyone |
| `LobbyEvent.PhotoTaken` | the group photo's shutter | who took it, its look, everyone |
| `LobbyEvent.UseEmote` | an emote from the wheel is about to play; cancellable | the player, the `Emote`, whom it's for |
| `LobbyEvent.PlaySkit` | a skit is about to play; cancellable | the `Skit`, who plays a and b |

The data packs' function tags run just before the matching events (`#livinglobby:lobby_open` before `Open`, and so on).
A mannequin isn't anyone's player, so where one is in an event it's `null`. After the start there's no lobby, and no
more events, until the host calls a rest stop.

A rest stop is the lobby again in the middle of the game: the host calls it from the pause menu (or
`/livinglobby rest`), everyone gathers round them, and Continue takes each back where they were. It posts the same
events, except `Start.Pre` and `Start.Post`: its end isn't the start. `LivingLobbyApi.isResting()` tells it apart.

## Holding up the start

`LobbyEvent.Start.Pre` asks whether the game may start. It's asked when the host asks for the start, and again as the
countdown ends, so whatever changed meanwhile counts too. Deny it with a reason, and the countdown doesn't begin (or
is called off). The host sees the reason under the start button for five seconds:

```java
LobbyEvent.listen(LobbyEvent.Start.Pre.class, e -> {
    for (ServerPlayer p : e.players())
        if (!picked.containsKey(p.getUUID())) {
            e.deny(Component.translatable("example_kits.not_picked", p.getDisplayName()));
            return;
        }
});
```

If several addons deny it, the first reason is the one shown. With Neo Origins installed, the lobby holds the start up
itself first, till everyone has chosen an origin in each of its layers; `Start.Pre` is asked only after that. Give
items in `Start.Post`, once everyone is free to move. [Kits.java](example-addon/src/main/java/com/example/kits/Kits.java) does both.

## Asking and doing: `LivingLobbyApi`

All of these are on the server thread. Without a lobby, the questions say no and the calls return `false`.

- `isOn()`, `phase()`: whether there's a lobby, and where it is: `WAITING`, `COUNTDOWN`, `PHOTO` or `MOVING` (the host
  picked another place: the picture's going black, then everyone's there).
- `isResting()`: whether the lobby on is a rest stop in the middle of the game, not the one before the start.
- `inLobby(player)`, `players()`, `host()`, `isHost(player)`, `isReady(player)`: who's there. On a dedicated server
  every operator is a host, and `host()` is the first one in (or null). With no operator in, whoever's been in the
  lobby longest stands in as its host (`lobby.passHost`): `host()` and `isHost` say them too, though they can't kick
  or mute anyone.
- `start()`, `cancel()`: the countdown, as the host's button does it. The addons are asked first; when one says no,
  the host sees why.
- `takePhoto(look)`: a group photo framed by the lobby's camera, in a resource pack's look (`livinglobby:warm`,
  `livinglobby:bw`, `livinglobby:sepia`, or `"none"`).
- `emote(player, id, at)`: a player does one of the wheel's emotes, at someone or into the camera (`at` null), as if
  they picked it. `UseEmote` comes first.
- `emotes()`: the wheel's emotes, as the data packs have them.
- `playSkit(id)`: a data pack's skit, now. `PlaySkit` comes first.

## The menu: `LobbyMenu` (client)

Register these once, as your client sets up. The mod's constructor on the client will do, or `FMLClientSetupEvent`.
From then on every lobby has them, for the host and the guests alike. They're drawn the lobby's way, in whatever
sprites, colors and font the resource packs give it.

```java
// a framed button in the top row, left of the settings; the lobby's screen comes in, to go back to
LobbyMenu.button(id("guide"), Component.translatable("your_mod.guide"), lobby -> Minecraft.getInstance().setScreen(new GuideScreen(lobby)));

// a button that opens rows under it, the way the rules do: a label, a value (asked every frame), a click, a tooltip
LobbyMenu.panel(id("kits"), Component.translatable("example_kits.kits"), List.of(
        new LobbyMenu.Row(Component.translatable("example_kits.kit.explorer"), () -> picked("explorer") ? Component.literal("✔") : Component.empty(),
                () -> pick("explorer"), Component.translatable("example_kits.kit.explorer.info"))));

// a slot on the emote wheel, after the server's emotes: a balloon sprite for its icon, and who was under the mouse
LobbyMenu.wheel(id("kits"), Component.translatable("example_kits.kits"), "idea", at -> LobbyMenu.open(id("kits")));
```

A slot's icon is a balloon sprite (`textures/gui/sprites/emote/<name>.png`): ours by name, your own as
`your_mod:name`. A wheel slot runs on the client only. To make something happen in the world, send it to your server
half. [KitsClient.java](example-addon/src/main/java/com/example/kits/KitsClient.java) has all three, and a panel
closes on a click elsewhere or on Esc.

## Talking to your server half

CueLib carries messages between client and server. A `CueMessage` is an id and a `Codec`, travels as JSON, and needs
nothing registered:

```java
static final CueMessage<String> PICK = CueMessage.of(id("pick"), Codec.STRING);

CueEvents.onMessage(PICK, (player, kit) -> { /* the server: check it, then use it */ });  // common setup
CueMessages.send(PICK, "explorer");                                                       // the client
```

A message that doesn't fit its codec is dropped whole. Still check what comes up: anyone can send anything.

## Trying it

Follow the [example's build and run steps](example-addon/). In a world with the lobby enabled, try to start without
picking a kit. The add-on should show the reason for the delay. Then choose a kit using the **Kit** button or its emote
wheel slot, start the adventure, and look for the kit in your inventory.
