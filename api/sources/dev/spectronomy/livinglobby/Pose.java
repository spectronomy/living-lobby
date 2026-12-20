package dev.spectronomy.livinglobby;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.spectronomy.cuelib.api.Act.Kind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * a pose for the group photo (Skits.photo): a data pack's file, data/<namespace>/livinglobby/pose/<name>.json
 * (LobbyData). everyone takes one of those meant for them, into the lens; ours: the host cheers, the guests cheer,
 * wave, clap, laugh or point
 *
 * @param who the host's, the guests', or anyone's
 */
public record Pose(ResourceLocation id, Kind gesture, Who who) {
    public enum Who implements StringRepresentable {
        ANYONE, HOST, GUESTS;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    static MapCodec<Pose> file(ResourceLocation id) {
        return RecordCodecBuilder.mapCodec(i -> i.group(
                LobbyData.GESTURE.fieldOf("gesture").forGetter(Pose::gesture),
                StringRepresentable.fromEnum(Who::values).optionalFieldOf("who", Who.ANYONE).forGetter(Pose::who)
        ).apply(i, (gesture, who) -> new Pose(id, gesture, who)));
    }

    boolean fits(boolean host) { return who == Who.ANYONE || who == (host ? Who.HOST : Who.GUESTS); }
}
