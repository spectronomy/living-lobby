package dev.spectronomy.livinglobby.api;

import dev.spectronomy.livinglobby.Emote;
import dev.spectronomy.livinglobby.Lobby;
import dev.spectronomy.livinglobby.LobbyData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * what an addon can ask of the lobby, and have it do. server thread only (a listener of {@link LobbyEvent}, a tick, a
 * command). there's one lobby at most: the world that's open, while it's new and nobody has started it. without one,
 * the questions say no and the calls do nothing (false)
 */
public final class LivingLobbyApi {
    private LivingLobbyApi() {}

    /** whether the open world is in its lobby (the one before the start, or a rest stop mid-game) */
    public static boolean isOn() { return Lobby.on(); }

    /**
     * whether the lobby on is a rest stop mid-game (the host called it from the pause menu, or /livinglobby rest): the
     * same lobby round the host, but its end isn't the start ({@link LobbyEvent.Start} isn't posted for it), and each
     * goes back where they were
     */
    public static boolean isResting() { return Lobby.resting(); }

    /** where the lobby is: waiting, counting down, holding still for a photo, or moving to another place. empty without one */
    public static Optional<Lobby.Phase> phase() { return Optional.ofNullable(Lobby.phase()); }

    /** whether this player stands in the lobby */
    public static boolean inLobby(ServerPlayer player) { return Lobby.players().contains(player); }

    /** everyone in the lobby */
    public static List<ServerPlayer> players() { return Lobby.players(); }

    /**
     * the lobby's host, who starts it: the world's owner, or on a dedicated server the first operator in (any of them
     * is a host there: isHost), or with none in, whoever stands in for one. empty when there's none in (or no lobby)
     */
    public static Optional<ServerPlayer> host() { return Optional.ofNullable(Lobby.host()); }

    /**
     * whether they have the host's say in the lobby: the world's owner, or on a dedicated server an operator, or with
     * no operator in the lobby whoever's been in it longest (the setting lobby.passHost; they can't kick or mute)
     */
    public static boolean isHost(ServerPlayer player) { return Lobby.hasSay(player); }

    /** whether they said they're ready (the host is, always) */
    public static boolean isReady(ServerPlayer player) { return isHost(player) || Lobby.ready(player); }

    /**
     * the start, as if the host held its button: the addons are asked ({@link LobbyEvent.Start.Pre}), then the
     * countdown runs (the host's length) and the game starts. false when there's no lobby, a photo's on, the countdown
     * already runs, or an addon said no (the host sees why)
     */
    public static boolean start() { return Lobby.start(true); }

    /** calls the countdown off. false when it wasn't running */
    public static boolean cancel() { return Lobby.start(false); }

    /**
     * a group photo, framed by the lobby's camera, in this look: a resource pack's namespace:name (livinglobby:warm,
     * livinglobby:bw, livinglobby:sepia), or "none". false when there's no lobby, or it isn't waiting (a photo or the
     * countdown on, or one just taken)
     */
    public static boolean takePhoto(String look) { return Lobby.photo(look); }

    /**
     * this player does this emote (one of {@link #emotes()}), at someone in the lobby or into the camera (at null), as if
     * they picked it on their wheel ({@link LobbyEvent.UseEmote} first). false when it isn't one, they aren't in the
     * lobby, it isn't waiting, they did one a moment ago, or a listener cancelled it
     */
    public static boolean emote(ServerPlayer player, ResourceLocation emote, @Nullable ServerPlayer at) {
        return Lobby.emote(player, emote, at);
    }

    /** the wheel's emotes, as the world's data packs have them, in the wheel's order */
    public static List<Emote> emotes() { return LobbyData.emotes(); }

    /** plays this skit (a data pack's, {@link LobbyEvent.PlaySkit} first) now. false when there's no such one, nobody for it, or another is on */
    public static boolean playSkit(ResourceLocation skit) { return Lobby.skit(skit.toString()); }
}
