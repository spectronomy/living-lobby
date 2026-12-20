package dev.spectronomy.livinglobby;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.Component;

/** Component JSON before the game exposed its own codec. */
public final class LegacyComponentSerialization {
    public static final Codec<Component> CODEC = Codec.PASSTHROUGH.comapFlatMap(value -> {
        try {
            Component component = Component.Serializer.fromJson(value.convert(JsonOps.INSTANCE).getValue());
            return component == null ? DataResult.error(() -> "empty component") : DataResult.success(component);
        } catch (RuntimeException e) {
            return DataResult.error(() -> "invalid component: " + e.getMessage());
        }
    }, component -> new Dynamic<>(JsonOps.INSTANCE, Component.Serializer.toJsonTree(component)));

    private LegacyComponentSerialization() {}
}
