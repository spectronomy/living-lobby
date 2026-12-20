# Resource packs for Living Lobby

Everything you see and hear in the lobby comes from resources: its buttons, panels, icons and balloons; the colors
of its text; its font; its sounds; the looks of the group photo; its words. A resource pack can change any of it
without code. A pack needs only the files it changes: everything else stays the way the mod draws it.

The packs are the game's own; use the resource pack format for your Minecraft version. The example targets
1.21.1 (`"pack_format": 34`); on 1.20.1 use format 15. GUI sprite paths and scaling metadata are shared across
all Living Lobby builds, including 1.20.1's compatibility renderer. [example-pack](example-pack) changes a
bit of everything: amber buttons with round corners, warm text, a wooden click, the game's Unicode font, and a look
of its own for the photo. Drop the folder into `resourcepacks/` to try it.

## Sprites

The pictures are GUI sprites, as the game's own buttons are: `assets/livinglobby/textures/gui/sprites/<name>.png`. A
`<name>.png.mcmeta` next to one says how it's scaled to the size it's drawn at:

```json
{"gui": {"scaling": {"type": "nine_slice", "width": 200, "height": 20, "border": 1}}}
```

`nine_slice` keeps the corners and the edges `border` pixels wide (the edges and the middle are tiled), `tile` tiles
it all, `stretch` (the default, with no `.mcmeta`) stretches it. A sprite that would take more than 64 tiles (a middle
of a pixel or two, drawn big) has its edges and middle stretched instead: the game draws each tile on its own, and
thousands of them would cost the frame rate. Change the `border` along with the picture: the
example's buttons have 3, for their round corners. A sprite can be animated the way a block's texture is: the frames
one under another in the picture, and an `animation` section in the same `.mcmeta`.

Every sprite fades in and out with the menu, so its alpha counts. Icons are white and drawn in a color of the theme
(below); the rest are drawn as they are.

### Buttons

| Sprite | What it is |
|---|---|
| `button`, `button_highlighted`, `button_disabled` | The small buttons up top (LAN, the rules, the photo, the album, settings, quit), 16 high, and the looks to pick from while framing a photo, 14 high. Highlighted: under the mouse or focused. Default 200×20, nine-slice, border 1. |
| `button_fill` | A button as far as it's filled from the left: the look picked while framing. Drawn over the whole button, shown up to the fill. |
| `button_fill_front` | 12 wide, at the fill's edge: its brighter front. |
| `start`, `start_highlighted`, `start_disabled`, `start_fill`, `start_fill_front` | The same for the big button at the bottom (the host's start, 160×20; a guest's ready, 120×20) and the shutter while framing. The start fills while the host holds it. |
| `start_glow` | The light round the start button once everyone's ready: drawn 6 pixels out on every side, breathing. Default 16×16, nine-slice, border 7. |

### Panels, the wheel, the chat

| Sprite | What it is |
|---|---|
| `panel` | The rules' panel under their button, and the rock, paper, scissors picker. Default 32×32, nine-slice, border 1. |
| `dropdown` | The list of addresses to copy, by "Open to LAN". |
| `row_highlighted` | A row under the mouse in either. |
| `slot`, `slot_highlighted` | A slot of the emote wheel, 22×22. The one the mouse points at turns into the highlighted one. |
| `hand`, `hand_highlighted` | A hand to pick at rock, paper, scissors, 22×22. |
| `timer` | The bar that runs down while someone waits for your hand, 1 high. |
| `chat` | Behind the lobby's chat while it's open. |
| `chat_line` | Behind each line of the closed chat, as wide as its words. |
| `chat_input` | The box you type in, 14 high. Default 32×14, nine-slice, border 1. |
| `name` | Behind a name over a head. Draw it solid: how dark it is, is each player's own setting. |
| `name_highlighted` | Round a name under the mouse, a pixel out on every side. |
| `music/slider`, `music/slider_fill`, `music/knob` | The music's volume in the bottom right corner: the track (44×1), the part of it up to the volume, the knob (2×7). |

### The photo

| Sprite | What it is |
|---|---|
| `viewfinder` | The corner marks round the screen while framing and counting down, 14 pixels in from its edges. Default 33×33, nine-slice, border 16: the corners are the marks, the rest is clear. |
| `rec` | The blinking dot in the top left corner of the viewfinder, 4×4. |
| `polaroid` | The card under a photo (the one that pops up, and in the album), its shadow included: the card is all of it but 2 pixels on the right and 3 at the bottom. Default 16×16, nine-slice, borders 2, 3, 3, 4 (left, top, right, bottom). |
| `album` | The album's button in the pause menu, 15×15. |

### Icons

`icon/<name>`, 9×9, white, each drawn in a color of the theme: `check` (ready; copied), `crown` (the host), `speaker`
(talking in Simple Voice Chat; the music's volume), `muted`, `next` (the next track), `note` (the track playing),
`cross` (a kick; no at rock, paper, scissors), `copy` (the address), `box` (not ready yet), `album` (the album, by the
photo button), `memo` (the host's note, under the players), `import` (the music import, in the music corner; its panel is the
rules' `panel` and `row_highlighted`, its bar the music slider's).

### Balloons

`emote/<name>`, 16×16, in their own colors: `exclaim`, `question`, `heart`, `wink`, `anger`, `dots`, `note`, `sweat`,
`gloom`, `no`, `idea`, `yes`, `laugh`, `star`, `rock`, `paper`, `scissors`, `sit`. They pop up right of a name, and
sit in the emote wheel. Another mod's balloon, `namespace:name`, is
`assets/<namespace>/textures/gui/sprites/emote/<name>.png`. A balloon nobody drew isn't shown at all.

## Colors: theme.json

`assets/livinglobby/theme.json` holds the colors of what's drawn as text or plain shapes. Each pack's keys go over the
ones under it, so a pack lists only the colors it changes. A color is `"#RRGGBB"`, or `"#AARRGGBB"` for one that's
see-through by itself.

| Key | Default | Where |
|---|---|---|
| `text` | `#FFFFFF` | The lobby's text: the title, the players, the hints, the rules, the countdown's line, the wheel's captions; white icons. |
| `text_dim` | `#E0E0E0` | Quieter text: where you are, the rules in a line. |
| `text_off` | `#A8A8A8` | A rule that's off. |
| `shadow` | `true` | Whether the lobby's text has the game's drop shadow. |
| `button_text`, `button_text_highlighted`, `button_text_disabled` | `#FFFFFF`, `#FFFFFF`, `#99FFFFFF` | A small button's words and icon, as the button is. |
| `start_text`, `start_text_highlighted`, `start_text_disabled` | the same | The big button's. |
| `countdown` | `#FFFFFF` | The big numbers counting down to the start. |
| `crown` | `#FFD35C` | The host's crown, by their name and over their head; the recap's titles and the number that won one. |
| `season` | `#FFE7A8` | A holiday's greeting, right of the lobby's name. |
| `vote` | `#9FD8FF` | The guests' votes: the most voted value by its rule, how many wait on the rules' button, who voted for what. |
| `ready` | `#7EE07E` | The ready check; the copy mark once copied. |
| `muted` | `#B8B8B8` | A muted player's mark. |
| `danger` | `#FF7070` | Hardcore; a kick that asks again. |
| `chat_text` | `#FFFFFF` | The lobby chat's lines (their own colors still win). |
| `shade` | `#000000` | The shade at the top and the bottom of the screen, under the menu and the viewfinder; behind a photo shown big. |
| `flash` | `#FFFFFF` | The photo's flash. |
| `thirds` | `#FFFFFF` | The rule-of-thirds lines while framing. |
| `polaroid_text` | `#5A5550` | The date on a polaroid. |
| `photo_placeholder` | `#DDD8CE` | Where a photo goes on its card, till it's loaded. |
| `name_saturation`, `name_brightness` | `0.42`, `1.0` | Everyone's name gets a hue of its own; these are its saturation and brightness, 0 to 1. |

## The font

`assets/livinglobby/font/lobby.json` is the lobby's font: all its text, the names over the heads, the chat and what's
typed in it. By default it's just the game's:

```json
{"providers": [{"type": "reference", "id": "minecraft:default"}]}
```

Give it any of the game's font providers (`bitmap`, `ttf`, `space`, `unihex`, `reference`) to put the lobby in a font
of its own. Text that names its own font (`"font": "minecraft:alt"`) keeps it.

## Sounds

Every sound of the lobby is an event of the mod's own in `assets/livinglobby/sounds.json`, which plays one of the game's
by default. A pack points an event at something else, its own `.ogg` or another event, with `"replace": true` (without
it, the pack's sounds are added to ours, to be picked at random):

```json
{
  "ui.click": {"replace": true, "sounds": [{"name": "minecraft:block.wooden_button.click_on", "type": "event"}]},
  "photo.shutter": {"replace": true, "sounds": ["mypack:shutter"]}
}
```

`"sounds": []` with `"replace": true` leaves an event silent. `volume` and `pitch` on an entry work as everywhere in
sounds.json (for an `event` entry they multiply the event's own).

Each sound but the click and the music has a subtitle (with "Show Subtitles" on, the game shows it over the lobby's
camera too): `subtitles.livinglobby.<event>` in the words (`countdown` and `photo.countdown` for all their numbers). A
balloon's says whose it is, the name for `%s`: `"subtitles.livinglobby.emote.laugh": "%s laughs"`. Another mod's
balloon `namespace:name` takes `subtitles.namespace.emote.name`; one with no such line keeps its sound event's own
subtitle, if it has one.

| Event | When | Default |
|---|---|---|
| `livinglobby:ui.click` | A click on the lobby's buttons, the looks while framing, the music corner, the players' mute and kick. (The album and the settings are the game's own screens, with the game's click.) | `ui.button.click` |
| `livinglobby:ui.start` | The start held through. | `ui.loom.take_result` |
| `livinglobby:countdown.1` … `countdown.10` | Each number of the countdown to the start (3 by default: 3, 2, 1). | `block.note_block.pling`, higher on 2 and 1 |
| `livinglobby:photo.countdown.3`, `.2`, `.1` | The viewfinder's three, two, one. | `block.note_block.hat`, higher each time |
| `livinglobby:photo.shutter` | The photo's click. | `block.lever.click`, high |
| `livinglobby:photo.film` | The polaroid coming out. | `ui.cartography_table.take_result` |
| `livinglobby:album.page` | A photo opened in the album. | `item.book.page_turn` |
| `livinglobby:lobby.join` | A friend appearing in the lobby, heard round them. | `block.amethyst_block.chime` |
| `livinglobby:music.lobby` | The lobby's music (it goes on to another track when one ends). Each player's local tracks in `livinglobby/music` join the songs supplied by this event. | `music.menu` |
| `livinglobby:emote.<balloon>` | A balloon popping up over someone, heard round them: `emote.heart`, `emote.star` … (`emote.dots` and `emote.sit` are silent). Another mod's balloon `namespace:name` plays `namespace:emote.name`. | the game's: a chime for the heart, a villager's yes, a firework's twinkle… |

The host can turn the balloons' sounds off for their lobby (the settings, People).

## Looks for the photo

Whoever frames a group photo picks its look from chips at the bottom. Each look but the natural one is a file:
`assets/<namespace>/livinglobby/looks/<name>.json`, the look `<namespace>:<name>`. Ours are `livinglobby:warm`,
`livinglobby:bw` and `livinglobby:sepia`; a pack can change one of them, or add its own:

```json
{
  "order": 15,
  "matrix": [1.0, 0.08, 0.0,   0.04, 0.84, 0.04,   0.08, 0.08, 0.9],
  "offset": [0.05, 0.0, 0.07],
  "scale": [0.95, 0.95, 0.95],
  "saturation": 0.85
}
```

The numbers are the game's own color shader's (`color_convolve`): each pixel's red, green and blue go through the
`matrix` (its rows make the new red, green and blue), are multiplied by `scale` and get `offset` added, then
`saturation` pulls them toward their gray (1: as they are, 0: black and white). All but the matrix may be left out.
`order` places the chip: warm film is 10, black and white 20, sepia 30; a look without one goes last.

Its name is the lang key `look.<namespace>.<name>` (a `/` in the name is a `.` in the key), as in the example:
`"look.example.dusk": "Dusk"`. The natural look is `livinglobby.filter.none`.

The world shows the look while the photo is framed and counted down, and the picture gets the same sums pixel by
pixel, so a shader pack doesn't keep it out of the photo. Everyone in the lobby saves the photo in the look its framer
picked; a player whose packs don't have that look gets it natural.

## Holidays

The lobby keeps holidays by the player's own date: snow and fireworks at the new year, ash and souls at Halloween,
hearts on Valentine's Day. Each is a file, `assets/<namespace>/livinglobby/seasons/<name>.json`, the season
`<namespace>:<name>`; ours are `livinglobby:new_year` (December 20 to January 7), `livinglobby:halloween` (October 25
to November 1) and `livinglobby:valentine` (February 12 to 15). A pack changes one of them, or adds its own:

```json
{
  "from": "12-20",
  "to": "01-07",
  "priority": 0,
  "theme": {"season": "#CFEAFF", "crown": "#FF6B6B"},
  "sprites": {"livinglobby:emote/cheer": "example:emote/cheer_hat"},
  "particles": [
    {"particle": "minecraft:snowflake", "per_second": 40, "radius": 12, "low": 4, "high": 12, "motion": [0, -0.04, 0], "spread": 0.01}
  ],
  "fireworks": [
    {"shape": "large_ball", "colors": [15021365, 16765263], "fade_colors": [16777215], "has_twinkle": true}
  ]
}
```

| Field | What it is |
|---|---|
| `from`, `to` | Its first and last day, `"MM-DD"`; `to` may come before `from`, round the new year. |
| `priority` | When two fall on the same day, the higher one's on (0 by default). |
| `theme` | Colors of `theme.json` (above) while it's on, over the packs'. |
| `sprites` | Sprites drawn instead of others while it's on: a balloon, a button, an icon (their ids as in Sprites above). |
| `particles` | What drifts round the group in the lobby: the `particle` (its id, or as `/particle` writes it: `{"type": "minecraft:dust", "color": [1, 0, 0], "scale": 1}`), how many a second (`per_second`, 200 at most; the game's particles setting cuts it), how far round (`radius`), how high up (`low` to `high`, over the feet), and its `motion` with a random `spread`. |
| `fireworks` | Fireworks ahead of each player as the game starts, once their view is back (one after another, a few), each the game's firework explosion: `shape` (`small_ball`, `large_ball`, `star`, `creeper`, `burst`), `colors`, `fade_colors`, `has_trail`, `has_twinkle`. None after a rest stop. |

Its greeting, by the lobby's name, is the lang key `season.<namespace>.<name>` (none without one), and its name in the
settings `season.<namespace>.<name>.name`. In the settings each player picks: by the date, none, or one always.

## Words

All of the lobby's words are in `assets/livinglobby/lang/<language>.json`, the game's usual lang files: a pack changes
any of them, or adds a language. A data pack's emote (see [Data packs](data-packs.md)) is named by
`<namespace>.emote.<name>` unless its file names it, so a resource pack can give it words in every language.
