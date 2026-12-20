/**
 * Living Lobby's api for addons, the server's side. {@link dev.spectronomy.livinglobby.api.LobbyEvent}: what happens in
 * a lobby, on neoforge's bus, and the start's veto ({@code LobbyEvent.Start.Pre}). {@link
 * dev.spectronomy.livinglobby.api.LivingLobbyApi}: what to ask of it and have it do. the menu's side, on the client, is
 * {@link dev.spectronomy.livinglobby.api.client.LobbyMenu}. what the lobby runs on (emotes, skits, poses) is the data
 * packs' (docs/data-packs.md), its look the resource packs' (docs/resource-packs.md), and docs/addons.md walks through
 * the rest, with docs/example-addon. outside these packages anything may change in any version, but the data records
 * the events hand out ({@code Emote}, {@code Skit}, {@code Pose})
 */
package dev.spectronomy.livinglobby.api;
