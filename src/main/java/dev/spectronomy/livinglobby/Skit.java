package dev.spectronomy.livinglobby;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.spectronomy.cuelib.api.Act.Kind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * a little scene in the lobby (Skits plays them): a data pack's file, data/<namespace>/livinglobby/skit/<name>.json
 * (LobbyData), ours the ones the lobby always had. one person (solo: a) or two (pair: a, and someone near them, b),
 * a beat at a time: a gesture of CueLib's at someone, with a balloon over the head (and its sound)
 *
 * @param weight how often it comes up against the others of its cast; 0: never by itself (livinglobby:welcome, a pack's
 *               own for an addon to start)
 * @param length ticks till everyone looks about again
 * @param focus  the camera on them while it plays (if the host lets it follow skits)
 */
public record Skit(ResourceLocation id, Cast cast, int weight, int length, boolean focus, List<Beat> beats) {
    public enum Cast implements StringRepresentable {
        SOLO, PAIR;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** whose beat: a, b, or everyone standing but a, one after another (stagger ticks apart; the balloon over the first only) */
    public enum Who implements StringRepresentable {
        A, B, OTHERS;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** where the gesture goes: at a or b, into the camera, or straight ahead */
    public enum Toward implements StringRepresentable {
        A, B, CAMERA, NOBODY;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** a moment of it: at this tick (from its start), who does what toward whom, and the balloon (no gesture: just the balloon) */
    public record Beat(int at, Who who, Optional<Kind> gesture, Toward toward, Optional<String> balloon, int stagger) {
        static final Codec<Beat> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.NON_NEGATIVE_INT.fieldOf("at").forGetter(Beat::at),
                StringRepresentable.fromEnum(Who::values).optionalFieldOf("who", Who.A).forGetter(Beat::who),
                LobbyData.GESTURE.optionalFieldOf("gesture").forGetter(Beat::gesture),
                StringRepresentable.fromEnum(Toward::values).optionalFieldOf("toward", Toward.NOBODY).forGetter(Beat::toward),
                LobbyData.BALLOON.optionalFieldOf("balloon").forGetter(Beat::balloon),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("stagger", 6).forGetter(Beat::stagger)).apply(i, Beat::new));

        boolean needsB() { return who == Who.B || toward == Toward.B; }
    }

    static MapCodec<Skit> file(ResourceLocation id) {
        return RecordCodecBuilder.<Skit>mapCodec(i -> i.group(
                StringRepresentable.fromEnum(Cast::values).fieldOf("cast").forGetter(Skit::cast),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("weight", 1).forGetter(Skit::weight),
                ExtraCodecs.POSITIVE_INT.fieldOf("length").forGetter(Skit::length),
                Codec.BOOL.optionalFieldOf("focus", true).forGetter(Skit::focus),
                Beat.CODEC.listOf().fieldOf("beats").forGetter(Skit::beats)
        ).apply(i, (cast, weight, length, focus, beats) -> new Skit(id, cast, weight, length, focus, beats))).flatXmap(s ->
                s.cast == Cast.SOLO && s.beats.stream().anyMatch(Beat::needsB) ? DataResult.error(() -> "a solo skit has nobody for b") : DataResult.success(s), s -> DataResult.success(s));
    }
}
