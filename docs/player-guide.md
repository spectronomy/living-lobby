# Living Lobby guide

Living Lobby gives a Minecraft world a meeting place at its spawn. The host can choose the rules, wait for players to get ready, take a group photo, and start the adventure from the lobby. A rest stop brings the group back together mid-game.

## Set up the lobby

1. Install Living Lobby and the matching [CueLib](https://modrinth.com/mod/cuelib) build for your Minecraft version and loader. Fabric also needs [Fabric API](https://modrinth.com/mod/fabric-api) and [Forge Config API Port](https://modrinth.com/mod/forge-config-api-port). Use the same mod and dependency versions on the clients and on the server or LAN host.
2. When creating a world, open **More** and enable **Lobby**. The first lobby uses the area around the world's spawn. Living Lobby also works in singleplayer.
3. In a local world, use **Open to LAN** from the lobby when you want friends on your network to join. On a dedicated server, players join the server as usual.
4. Open **Rules** to choose a starting spot and adjust difficulty, Keep Inventory, or PvP. The host can turn voting off, take votes as suggestions, or let a majority decide.

## Start the adventure

- **Host starts** lets the host choose when to begin.
- **Everyone ready** waits for each guest to mark themselves ready.
- **Player count** waits for the group to reach the configured size.
- **Timer** starts after the configured wait from the first player's arrival.

The host can hold **Start the adventure** to begin the countdown early. When it finishes, the camera returns to first person and players take control where they are standing.

## Emotes and photos

Hold **G** to open the emote wheel. To direct an emote at someone, point at that player before opening the wheel, move toward the emote, and release **G**. The lobby chat is also available while everyone is waiting.

Choose **Photo** to frame the group. Drag to orbit and scroll to zoom. Pick a look, such as Warm film, Black & white, or Sepia, and then choose **Take the photo**. Open the finished snapshot from its preview or the world's album.

## Rest stops

The host can open the pause menu and use the campfire button to gather everyone for a break. Open **Recap** to see what the group has done since the previous stop. Select **Continue** to return players to their previous locations.

## Personal settings and modpacks

- Use the lobby settings to adjust camera movement, welcome close-ups, name tags, chat timeout, and the music display. The calm camera option uses fades between shots.
- Add an Ogg or MP3 track to the instance's **livinglobby/music** folder to mix it with the built-in playlist. The music controls can also import from supported links. Imported tracks are kept on your device.
- Resource packs can customize the lobby's interface, sounds, fonts, and photo filters. Data packs can add emotes, skits, photo poses, and recap stats. Add-ons can use the lobby API to respond to events or add menu controls.

## Get help

If something fails, first check that your Minecraft version, loader, Living Lobby version, and CueLib version match. For multiplayer, check those on both the client and the host or server. If it still happens, open a [Living Lobby issue](https://github.com/spectronomy/living-lobby-media/issues) with your versions, the steps to reproduce it, and any relevant part of the game log.
