package dev.spectronomy.livinglobby;

import io.github.kosmx.emotes.api.events.server.ServerEmoteAPI;
import net.minecraft.server.level.ServerPlayer;

/**
 * emotecraft's emotes in the lobby (its menu opens from it: client/EmotecraftKey). whoever plays one is left to it till
 * it's over (Skits.emotecraft: no skit, no looking about), and a pick from our wheel stops it. touched only when
 * emotecraft is there (Lobby.EMOTECRAFT)
 */
final class Emotecraft {
    /** whether emotecraft's server says one of its emotes plays on them now (it forgets one once it's over) */
    static boolean playing(ServerPlayer p) {
        try {
            return ServerEmoteAPI.getPlayedEmote(p.getUUID()) != null;
        } catch (RuntimeException e) { // a player its server side doesn't know
            return false;
        }
    }

    /** theirs stops, for everyone who sees it */
    static void stop(ServerPlayer p) {
        try {
            ServerEmoteAPI.setPlayerPlayingEmote(p.getUUID(), null);
        } catch (RuntimeException ignored) {}
    }

    private Emotecraft() {}
}
