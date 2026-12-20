package dev.spectronomy.livinglobby;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * the lobby's sounds: each an event of ours (assets/livinglobby/sounds.json) that plays one of the game's own, so a
 * resource pack can swap any of them, or leave one empty for none. not registered: the client looks them up by name
 */
public final class Sounds {
    public static final SoundEvent CLICK = of("ui.click"), START = of("ui.start"), SHUTTER = of("photo.shutter"), FILM = of("photo.film"),
            PAGE = of("album.page"), JOIN = of("lobby.join");
    /** the lobby's music, the game's menu music unless a pack says otherwise */
    public static final ResourceLocation MUSIC = LivingLobby.id("music.lobby");

    /** the start's countdown with n seconds to go (1 to 10) */
    public static SoundEvent countdown(int n) { return of("countdown." + Mth.clamp(n, 1, 10)); }

    /** the photo's viewfinder counting three, two, one */
    public static SoundEvent photoCountdown(int n) { return of("photo.countdown." + Mth.clamp(n, 1, 3)); }

    /** a balloon's: emote.heart, or for another mod's balloon (namespace:name) namespace:emote.name. null for a name that can't be one */
    public static @Nullable SoundEvent emote(String balloon) {
        int c = balloon.indexOf(':');
        ResourceLocation id = ResourceLocation.tryBuild(c < 0 ? LivingLobby.ID : balloon.substring(0, c), "emote." + balloon.substring(c + 1));
        return id == null ? null : SoundEvent.createVariableRangeEvent(id);
    }

    private static SoundEvent of(String path) { return SoundEvent.createVariableRangeEvent(LivingLobby.id(path)); }

    private Sounds() {}
}
