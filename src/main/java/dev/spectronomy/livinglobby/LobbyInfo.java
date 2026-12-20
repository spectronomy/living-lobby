package dev.spectronomy.livinglobby;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * what the lobby's menu shows everyone: who's ready, who the host muted, who sits on the grass, the world's rules as
 * they'll be once the game starts, who may start it and how it starts, the note, and where it stands. the server sends it down whole
 * whenever any of it changes (Messages.STATE)
 *
 * @param difficulty  peaceful, easy, normal, hard or hardcore
 * @param canHardcore only a survival world can go hardcore
 * @param photos      the host's setting: guests may take photos
 * @param wheel       the host's setting: everyone may use the emote wheel
 * @param hosts       who has the host's say: the world's owner, or on a server its operators in the lobby
 * @param start       how it starts (Config.Start): host, ready, players or timer
 * @param need        the players it starts with, in the players mode
 * @param startIn     ticks to the start, in the timer mode (-1: not yet counting)
 * @param note        the note everyone sees, empty for none
 * @param place       which of the places found the lobby stands at, from 0 (the best)
 * @param places      how many places the host has to pick from
 */
public record LobbyInfo(List<UUID> ready, List<UUID> muted, List<UUID> sitting, String difficulty, boolean keep, boolean pvp,
                        boolean canHardcore, boolean photos, boolean wheel, List<UUID> hosts, String start, int need, int startIn, String note,
                        int place, int places) {
    /** before the server has said anything */
    public static final LobbyInfo NONE = new LobbyInfo(List.of(), List.of(), List.of(), "normal", false, true, true, true, true, List.of(), "host", 0, -1, "", 0, 1);

    public static final Codec<LobbyInfo> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.STRING_CODEC.listOf().fieldOf("ready").forGetter(LobbyInfo::ready),
            UUIDUtil.STRING_CODEC.listOf().fieldOf("muted").forGetter(LobbyInfo::muted),
            UUIDUtil.STRING_CODEC.listOf().fieldOf("sitting").forGetter(LobbyInfo::sitting),
            Codec.STRING.fieldOf("difficulty").forGetter(LobbyInfo::difficulty),
            Codec.BOOL.fieldOf("keep").forGetter(LobbyInfo::keep),
            Codec.BOOL.fieldOf("pvp").forGetter(LobbyInfo::pvp),
            Codec.BOOL.fieldOf("can_hardcore").forGetter(LobbyInfo::canHardcore),
            Codec.BOOL.fieldOf("photos").forGetter(LobbyInfo::photos),
            Codec.BOOL.fieldOf("wheel").forGetter(LobbyInfo::wheel),
            UUIDUtil.STRING_CODEC.listOf().fieldOf("hosts").forGetter(LobbyInfo::hosts),
            Codec.STRING.fieldOf("start").forGetter(LobbyInfo::start),
            Codec.INT.fieldOf("need").forGetter(LobbyInfo::need),
            Codec.INT.fieldOf("start_in").forGetter(LobbyInfo::startIn),
            Codec.STRING.fieldOf("note").forGetter(LobbyInfo::note),
            Codec.INT.fieldOf("place").forGetter(LobbyInfo::place),
            Codec.INT.fieldOf("places").forGetter(LobbyInfo::places)).apply(i, LobbyInfo::new));

    public boolean ready(UUID id) { return ready.contains(id); }

    public boolean muted(UUID id) { return muted.contains(id); }

    public boolean sitting(UUID id) { return sitting.contains(id); }

    public boolean host(UUID id) { return hosts.contains(id); }

    // the menu shows a click at once, before the server says so: these are what it'll say

    public LobbyInfo ready(UUID id, boolean on) { return new LobbyInfo(set(ready, id, on), muted, sitting, difficulty, keep, pvp, canHardcore, photos, wheel, hosts, start, need, startIn, note, place, places); }

    public LobbyInfo muted(UUID id, boolean on) { return new LobbyInfo(ready, set(muted, id, on), sitting, difficulty, keep, pvp, canHardcore, photos, wheel, hosts, start, need, startIn, note, place, places); }

    public LobbyInfo rules(String difficulty, boolean keep, boolean pvp) { return new LobbyInfo(ready, muted, sitting, difficulty, keep, pvp, canHardcore, photos, wheel, hosts, start, need, startIn, note, place, places); }

    public LobbyInfo note(String note) { return new LobbyInfo(ready, muted, sitting, difficulty, keep, pvp, canHardcore, photos, wheel, hosts, start, need, startIn, note, place, places); }

    public LobbyInfo place(int place) { return new LobbyInfo(ready, muted, sitting, difficulty, keep, pvp, canHardcore, photos, wheel, hosts, start, need, startIn, note, place, places); }

    private static List<UUID> set(List<UUID> list, UUID id, boolean on) {
        List<UUID> out = new ArrayList<>(list);
        out.remove(id);
        if (on) out.add(id);
        return out;
    }
}
