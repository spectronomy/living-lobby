package dev.spectronomy.livinglobby;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.StatType;
import net.minecraft.stats.StatsCounter;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * a line of the rest stop's recap (Lobby.recap): a data pack's file, data/<namespace>/livinglobby/recap/<name>.json
 * (LobbyData), named by recap.<namespace>.<name> (its award by recap.<namespace>.<name>.award). it adds up the game's
 * own statistics since the last stop, each "type/value" ("minecraft:custom/minecraft:mob_kills"; a value of * is every
 * one of that type: "minecraft:mined/*"), times scale (centimetres to blocks). ours: how far, blocks mined, diamonds,
 * mobs, deaths, fish, crafted. with two or more at the stop, whoever has clearly the most gets its award
 *
 * @param icon  an item drawn by the number
 * @param order where it stands in the line, smallest first
 * @param award whether the one with the most gets a title for it
 */
public record Recap(ResourceLocation id, List<String> stats, double scale, ResourceLocation icon, int order, boolean award) {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Set<String> WARNED = new HashSet<>(); // a stat nobody has, once in the log

    static MapCodec<Recap> file(ResourceLocation id) {
        return RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.listOf().flatXmap(Recap::validStats, Recap::validStats).fieldOf("stats").forGetter(Recap::stats),
                Codec.DOUBLE.optionalFieldOf("scale", 1.0).forGetter(Recap::scale),
                ResourceLocation.CODEC.optionalFieldOf("icon", ResourceLocation.tryParse("paper")).forGetter(Recap::icon),
                Codec.INT.optionalFieldOf("order", 0).forGetter(Recap::order),
                Codec.BOOL.optionalFieldOf("award", true).forGetter(Recap::award)
        ).apply(i, (stats, scale, icon, order, award) -> new Recap(id, stats, scale, icon, order, award)));
    }

    /** a broken line is left out by the data loader, with its reason in the log */
    private static DataResult<List<String>> validStats(List<String> stats) {
        for (String s : stats) {
            int slash = s.indexOf('/');
            ResourceLocation key = slash < 0 ? null : ResourceLocation.tryParse(s.substring(0, slash));
            StatType<?> type = key == null ? null : BuiltInRegistries.STAT_TYPE.getOptional(key).orElse(null);
            if (type == null) return DataResult.error(() -> "no statistic type: " + s);
            String value = s.substring(slash + 1);
            if (value.equals("*")) continue;
            ResourceLocation id = ResourceLocation.tryParse(value);
            if (id == null || !type.getRegistry().containsKey(id)) return DataResult.error(() -> "no statistic: " + s);
        }
        return DataResult.success(stats);
    }

    /** this player's count now, the game's raw sum (scaled when shown) */
    long count(ServerPlayer p) {
        StatsCounter c = p.getStats();
        long sum = 0;
        for (String s : stats) {
            int slash = s.indexOf('/');
            ResourceLocation type = slash < 0 ? null : ResourceLocation.tryParse(s.substring(0, slash));
            StatType<?> t = type == null ? null : BuiltInRegistries.STAT_TYPE.getOptional(type).orElse(null);
            if (t == null) {
                if (WARNED.add(s)) LOG.warn("[livinglobby] recap {}: no statistic {}", id, s);
                continue;
            }
            sum += sum(c, t, s.substring(slash + 1));
        }
        return sum;
    }

    private static <T> long sum(StatsCounter c, StatType<T> type, String value) {
        if (value.equals("*")) { // every block, every item: a rest stop's once, cheap enough
            long s = 0;
            for (T t : type.getRegistry()) s += c.getValue(type, t);
            return s;
        }
        ResourceLocation id = ResourceLocation.tryParse(value);
        return id == null ? 0 : type.getRegistry().getOptional(id).map(t -> (long) c.getValue(type, t)).orElse(0L);
    }

    /** everyone's counts now, by recap id, to keep till the next stop (Lobby.State.since) */
    static Map<String, Long> counts(ServerPlayer p, List<Recap> all) {
        Map<String, Long> out = new HashMap<>();
        for (Recap r : all) out.put(r.id.toString(), r.count(p));
        return out;
    }

    /**
     * the recap of a stop: for each player what they did since their counts (none kept: since the world began), and the
     * awards. a line everyone has 0 in is left out
     */
    static Messages.Recap of(List<ServerPlayer> players, List<Recap> all, Map<String, Map<String, Long>> since) {
        List<Recap> lines = new ArrayList<>();
        long[][] got = new long[players.size()][all.size()];
        for (int i = 0; i < players.size(); i++) {
            Map<String, Long> had = since.getOrDefault(players.get(i).getUUID().toString(), Map.of());
            for (int j = 0; j < all.size(); j++) got[i][j] = Math.max(0, Math.round((all.get(j).count(players.get(i)) - had.getOrDefault(all.get(j).id.toString(), 0L)) * all.get(j).scale));
        }
        List<Integer> kept = new ArrayList<>();
        for (int j = 0; j < all.size(); j++) {
            boolean any = false;
            for (long[] g : got) any |= g[j] > 0;
            if (any) {
                kept.add(j);
                lines.add(all.get(j));
            }
        }
        List<Messages.Card> cards = new ArrayList<>();
        for (int i = 0; i < players.size(); i++) {
            List<Long> values = new ArrayList<>();
            for (int j : kept) values.add(got[i][j]);
            cards.add(new Messages.Card(players.get(i).getUUID(), players.get(i).getGameProfile().getName(), values, new ArrayList<>()));
        }
        if (players.size() > 1) for (int k = 0; k < kept.size(); k++) { // the clear leader of each line gets its title; a tie, nobody
            Recap r = lines.get(k);
            if (!r.award) continue;
            int best = -1;
            long top = 0, second = 0;
            for (int i = 0; i < cards.size(); i++) {
                long v = cards.get(i).values().get(k);
                if (v > top) {
                    second = top;
                    top = v;
                    best = i;
                } else if (v > second) second = v;
            }
            if (best >= 0 && top > second) cards.get(best).awards().add(r.id);
        }
        List<Messages.Line> meta = new ArrayList<>();
        for (Recap r : lines) meta.add(new Messages.Line(r.id, r.icon));
        return new Messages.Recap(meta, cards);
    }
}
