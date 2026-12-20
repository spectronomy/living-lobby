package dev.spectronomy.livinglobby.client;

import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.LobbyInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * the lobby out loud, for the game's narrator (when it's on, and access.narrate is): who comes and goes, who's ready,
 * the countdown, the photo, the wheel's slot. the menu's buttons the game narrates itself, the screen says where you
 * are and how things stand as it opens (LobbyScreen.getNarrationMessage)
 */
final class Narration {
    static final Deque<String> SAID = new ArrayDeque<>(); // the last few things it said: the autotest listens
    private static @Nullable Map<UUID, String> in; // null till the first look: whoever's there then isn't news
    private static Set<UUID> ready = Set.of();

    static void say(Component c) {
        if (!Config.NARRATE.get() || c.getString().isEmpty()) return;
        if (SAID.size() >= 20) SAID.removeFirst();
        SAID.addLast(c.getString());
        Minecraft.getInstance().getNarrator().say(c);
    }

    /** once a tick with the menu up: who came in, who left, who's ready now (not you: you know) */
    static void tick(List<PlayerInfo> players, LobbyInfo info) {
        Minecraft mc = Minecraft.getInstance();
        UUID me = mc.player == null ? null : mc.player.getUUID();
        Map<UUID, String> now = new HashMap<>();
        for (PlayerInfo p : players) now.put(p.getProfile().getId(), p.getProfile().getName());
        if (in != null) {
            now.forEach((id, name) -> { if (!in.containsKey(id) && !id.equals(me)) say(Component.translatable("livinglobby.narrate.join", name)); });
            in.forEach((id, name) -> { if (!now.containsKey(id)) say(Component.translatable("livinglobby.narrate.leave", name)); });
            for (UUID id : info.ready())
                if (!ready.contains(id) && !id.equals(me) && now.containsKey(id)) say(Component.translatable("livinglobby.narrate.ready", now.get(id)));
        }
        in = now;
        ready = Set.copyOf(info.ready());
    }

    static void reset() {
        in = null;
        ready = Set.of();
    }

    private Narration() {}
}
