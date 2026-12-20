package dev.spectronomy.livinglobby.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * who's talking in simple voice chat, for the speaker by their name in the lobby. VoicePlugin fills it from the voice
 * chat's audio threads; no voice chat's types in here, so the lobby asks without it installed
 */
public final class Voice {
    private static final Map<UUID, Long> HEARD = new ConcurrentHashMap<>(); // one per player, so it never grows much

    /** their voice came in just now */
    public static void heard(UUID id) {
        HEARD.put(id, Util.getMillis());
    }

    /** your own voice went out just now */
    public static void spoke() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) heard(p.getUUID());
    }

    /** how much the speaker shows: whole while they talk, fading over a quarter second after (no blinking between words) */
    static float level(UUID id) {
        Long t = HEARD.get(id);
        if (t == null) return 0;
        long age = Util.getMillis() - t;
        return age < 250 ? 1 : Math.max(0, 1 - (age - 250) / 250f);
    }
}
