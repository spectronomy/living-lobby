package dev.spectronomy.livinglobby.client;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.List;

/** The same season explosion data encoded as 1.20.1's firework NBT. */
final class LegacyFirework {
    private final CompoundTag tag;
    private final JsonObject data;

    private LegacyFirework(JsonObject json) {
        data = json.deepCopy();
        tag = new CompoundTag();
        String shape = json.has("shape") ? json.get("shape").getAsString() : "small_ball";
        tag.putByte("Type", (byte) switch (shape) {
            case "large_ball" -> 1;
            case "star" -> 2;
            case "creeper" -> 3;
            case "burst" -> 4;
            default -> 0;
        });
        tag.putIntArray("Colors", colors(json, "colors"));
        tag.putIntArray("FadeColors", colors(json, "fade_colors"));
        tag.putBoolean("Trail", json.has("has_trail") && json.get("has_trail").getAsBoolean());
        tag.putBoolean("Flicker", json.has("has_twinkle") && json.get("has_twinkle").getAsBoolean());
    }

    private static int[] colors(JsonObject json, String key) {
        return json.has(key) ? java.util.stream.StreamSupport.stream(json.getAsJsonArray(key).spliterator(), false).mapToInt(value -> value.getAsInt()).toArray() : new int[0];
    }

    static final Codec<LegacyFirework> CODEC = Codec.PASSTHROUGH.comapFlatMap(value -> {
        try {
            return DataResult.success(new LegacyFirework(value.convert(JsonOps.INSTANCE).getValue().getAsJsonObject()));
        } catch (RuntimeException e) {
            return DataResult.error(() -> "invalid firework: " + e.getMessage());
        }
    }, value -> new Dynamic<>(JsonOps.INSTANCE, value.data.deepCopy()));

    static CompoundTag fireworks(List<LegacyFirework> explosions) {
        ListTag list = new ListTag();
        explosions.forEach(explosion -> list.add(explosion.tag.copy()));
        CompoundTag fireworks = new CompoundTag();
        fireworks.put("Explosions", list);
        return fireworks;
    }
}
