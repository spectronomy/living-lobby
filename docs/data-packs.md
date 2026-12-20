# Data packs for Living Lobby

What happens in the lobby is data, like a world's recipes: the emotes on the wheel, the little skits people play
between themselves, the poses for the group photo, the lines of a rest stop's recap, and functions that run at the lobby's moments (a starter kit at
the start, a greeting as someone comes in). A data pack can add to any of it, change ours, or take ours out, without
code. What the lobby looks and sounds like is for [resource packs](resource-packs.md); what needs code (holding up the
start, buttons of your own in the menu) is for [addons](addons.md).

The packs are the game's own, in a world's `datapacks/` folder (or a modpack's global data packs). Use the pack
format for your Minecraft version: the example is written for 1.21.1 (`"pack_format": 48`). On 1.20.1 use format 15,
`data/<namespace>/functions/`, `data/<namespace>/tags/functions/`, and `data/<namespace>/advancements/` instead of
1.21's singular folder names. The custom `livinglobby/<kind>/` folders keep the same names on every version. [example-datapack](example-datapack) has one of everything: an emote, a skit, a pose,
one of ours taken out, and a function at each moment. `/reload` reads the files again, and everyone in the lobby gets
the new wheel at once.

## How the files work

Each kind of thing is a folder of JSON files, `data/<namespace>/livinglobby/<kind>/<name>.json`, and the file's
namespace and name are its id: `data/example/livinglobby/emote/wink.json` is the emote `example:wink`.

Ours are files like that too, in the namespace `livinglobby`. A pack's file at the same path takes the place of ours:
`data/livinglobby/livinglobby/skit/wink.json` is a wink skit of your own. To take one of ours out, put a file at its path
that never loads, with the loader's conditions (include all three keys for Forge, NeoForge and Fabric):

```json
{
  "forge:conditions": [{"type": "forge:false"}],
  "neoforge:conditions": [{"type": "neoforge:false"}],
  "fabric:load_conditions": [{"condition": "fabric:not", "value": {"condition": "fabric:true"}}]
}
```

The same conditions keep one of your own out unless something's there: `{"type": "neoforge:mod_loaded", "modid":
"create"}` and the rest of NeoForge's; on Fabric, `{"condition": "fabric:all_mods_loaded", "values": ["create"]}` and
the rest of Fabric API's. Forge 1.20.1 uses `forge:conditions`, with `forge:mod_loaded` and `forge:false`.
The autotest stages the same example pack with the matching vanilla folder names and loader conditions.

A file that doesn't read (a gesture that doesn't exist, a field missing) is left out, and the log says why:
`[livinglobby] skit example:dance left out: No key length`. The rest load.

### Gestures

A gesture is CueLib's, by its name: `wave`, `nod` (once), `shake` (a no, once), `wink` (once), `point`, `shrug`
(once), `facepalm` (once), `cross` (the arms), `laugh`, `cheer`, `surprise` (once), `clap`, `think`, `shoo`, `sulk`
(turned away from whoever it's toward), `talk`, `look`, `lie`, `sit` (on the ground) and `throw` (the fist of rock,
paper, scissors). The ones that don't play once go on until the next.

### Balloons

A balloon is a sprite over the head, with its sound: ours are `exclaim`, `question`, `heart`, `wink`, `anger`,
`dots`, `note`, `sweat`, `gloom`, `no`, `idea`, `yes`, `laugh`, `star`, `rock`, `paper`, `scissors` and `sit`. A
balloon of your own, `namespace:name`, needs its picture and sound from a resource pack (see
[Balloons](resource-packs.md#balloons)); a balloon nobody drew isn't shown.

## Emotes: the wheel

`livinglobby/emote/<name>.json`. The wheel shows them all, in their `order`, clockwise from the top; it grows for more
than ten. The first ten have the keys 1 to 9 and 0.

```json
{
  "gesture": "wink",
  "balloon": "wink",
  "order": 110,
  "name": {"translate": "example.emote.wink", "fallback": "Wink"}
}
```

| Field | What it is |
|---|---|
| `gesture` | What they do, into the camera or at whoever they pointed at. |
| `balloon` | The balloon over their head, and in the wheel. |
| `order` | Its place on the wheel. Ours go 10, 20 … 100. Default 1000. |
| `name` | Its caption on the wheel: a text component. By default the translation `<namespace>.emote.<name>`, which a resource pack's lang file can give. |
| `action` | `gesture` (the default); `sit`: sits down on the grass, and the same slot gets them up again; `rps`: rock, paper, scissors with whoever's under the mouse. |

Ours: `hello` (wave, heart), `cheer` (cheer, star), `yes` (nod, yes), `clap` (clap, note), `laugh` (laugh, laugh),
`facepalm` (facepalm, sweat), `no` (shake, no), `shrug` (shrug, question), `sit` and `rps`.

## Skits

`livinglobby/skit/<name>.json`. Every 8 to 21 seconds (the host's setting) someone in the lobby plays one: two people
most of the time when there are two, one alone otherwise. A skit is beats: who does what, toward whom, when.

```json
{
  "cast": "pair",
  "length": 160,
  "beats": [
    {"at": 0, "gesture": "point", "toward": "b", "balloon": "heart"},
    {"at": 25, "who": "b", "gesture": "surprise", "toward": "a", "balloon": "exclaim"},
    {"at": 55, "who": "b", "gesture": "laugh", "toward": "a", "balloon": "note"},
    {"at": 80, "gesture": "nod", "toward": "b", "balloon": "yes"}
  ]
}
```

| Field | What it is |
|---|---|
| `cast` | `pair`: someone (`a`) and, most often, whoever stands nearest them (`b`). `solo`: just `a`. |
| `length` | Ticks (20 a second) till they look about again. |
| `weight` | How often it comes up against the others of its cast. Default 1; 0: never by itself. |
| `focus` | Whether the camera goes to them while it plays (if the host lets it follow skits). Default true. |
| `beats` | The moments, below. |

A beat:

| Field | What it is |
|---|---|
| `at` | Ticks from the skit's start. The camera gets there a second before the first. |
| `who` | `a` (the default), `b`, or `others`: everyone standing but `a`, one after another `stagger` ticks apart (default 6), with the balloon over the first only. A solo skit has no `b`. |
| `gesture` | What they do. Without one, only the balloon. |
| `toward` | `a`, `b`, `camera`, or `nobody` (the default: straight ahead). |
| `balloon` | Over their head, with its sound. |

Ours: in pairs `wink` (turned down), `sweet`, `joke`, `telling_off`, `quarrel`, `hello`, `idea`, `applause`; alone
`thinking`, `shrug`, `wave`, `cheer`, `facepalm`, `waiting`; and `welcome` (weight 0), when someone comes in: `a` is
whoever stands nearest them, `b` the newcomer.

## Poses for the photo

`livinglobby/pose/<name>.json`. As a group photo is taken, everyone turns to the lens, and then each takes a pose meant
for them, one after another.

```json
{"gesture": "shrug", "who": "guests"}
```

| Field | What it is |
|---|---|
| `gesture` | The pose, into the lens. |
| `who` | `anyone` (the default), `host` or `guests`. |

Ours: `cheer` (anyone), `wave`, `clap`, `laugh`, `point` (guests). So the host cheers, and the guests do any of the
five.

## The rest stop's recap

`livinglobby/recap/<name>.json`. A rest stop opens with a recap: what each player did since the last stop, a line of
numbers each, and with two or more there, a title for whoever has clearly the most of a line. Each line adds up the
game's own statistics (what `/scoreboard` calls `minecraft.<type>:<value>`):

```json
{
  "stats": ["minecraft:mined/minecraft:diamond_ore", "minecraft:mined/minecraft:deepslate_diamond_ore"],
  "scale": 1,
  "icon": "minecraft:diamond",
  "order": 20,
  "award": true
}
```

| Field | What it is |
|---|---|
| `stats` | The statistics it adds up, each `<type>/<value>`: `minecraft:custom/minecraft:jump`, `minecraft:killed/minecraft:zombie`; a value of `*` is every one of that type (`minecraft:mined/*`, every block mined). |
| `scale` | What the sum's multiplied by (the distances are in centimetres: `0.01` makes them blocks). 1 by default. |
| `icon` | The item drawn over its numbers. |
| `order` | Where it stands in the line, smallest first. |
| `award` | Whether whoever has the most gets a title for it (true by default; a tie, nobody). |

A line with an unknown statistic type or value is left out when the pack loads, with the reason in the log.

Its name is the lang key `recap.<namespace>.<name>`, its title `recap.<namespace>.<name>.award`. A line nobody has
any of is left out. Ours: `distance` (blocks travelled, "Tourist"), `mined` ("Chief miner"), `diamonds` ("Lucky one"),
`mobs` ("Monster hunter"), `deaths` ("Died the most"), `fish` ("Angler"), `crafted` ("Handyman").

## Functions at the lobby's moments

Functions in these function tags run with operator rights, and say nothing in the chat themselves:

| Tag | When | As whom |
|---|---|---|
| `#livinglobby:lobby_open` | A world opens with its lobby on: the first time, and again each time it's opened before the start. A rest stop begins. | the server |
| `#livinglobby:join` | Someone comes into the lobby. | them |
| `#livinglobby:ready` | A guest says they're ready. | them |
| `#livinglobby:start` | The game starts. Not at the end of a rest stop. | each of them |

A starter kit: `data/livinglobby/tags/function/start.json` names the function,

```json
{"values": ["example:start"]}
```

and `data/example/function/start.mcfunction` is it:

```mcfunction
give @s bread 8
give @s torch 16
title @s title {"text":"Good luck!","color":"gold"}
```

Everyone in the lobby is held at their place, so leave teleports for `start`.

## Advancements and quests

The lobby's moments are advancement criteria too, so a data pack's advancement can wait for them, and so can any quest
mod's advancement task (FTB Quests, Heracles, Better Questing and the rest): a quest "Take a group photo" needs no
code, only an advancement.

| Criterion | When | `value` |
|---|---|---|
| `livinglobby:joined` | Someone comes into a lobby, or a rest stop. | |
| `livinglobby:ready` | A guest says they're ready. | |
| `livinglobby:emote` | Someone shows an emote from the wheel, or poses with it for a photo. | the emote's id, `livinglobby:wave` |
| `livinglobby:photo` | A group photo is taken: everyone in it. | its look, `none` or `livinglobby:sepia` |
| `livinglobby:started` | The game starts from the lobby: each of them. | |
| `livinglobby:rest` | Someone comes to a rest stop. | |

Each takes the usual `player` predicate, and `value` to match only one emote or look. From the example,
`data/example/advancement/winked.json`:

```json
{
  "criteria": {
    "wink": {"trigger": "livinglobby:emote", "conditions": {"value": "example:wink"}}
  },
  "rewards": {"experience": 5}
}
```

Leave `display` out and the advancement stays hidden: only the quest, or the reward, shows. For scripts, KubeJS on
NeoForge hears the addons' events too (`dev.spectronomy.livinglobby.api.LobbyEvent`, on NeoForge's bus: see
[addons](addons.md)).

## For modpacks

- The settings files (`config/livinglobby-common.toml`, `config/livinglobby-client.toml`) ship with the pack: whether
  new worlds get a lobby, how the start goes, the camera, the votes, the recap, everything in the settings screen.
- A global data pack (with a mod like Open Loader or Paxi, or a world preset) gives every world the pack's emotes,
  skits, poses, recap lines, functions and advancements.
- A resource pack in the pack's defaults gives the lobby its look, its words (the lobby's title, "Your lobby", is
  `livinglobby.lobby.yours`, and the rest of the lang file), its sounds, holidays and photo looks
  ([resource packs](resource-packs.md)).
