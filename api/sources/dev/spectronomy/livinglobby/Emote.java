package dev.spectronomy.livinglobby;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.spectronomy.cuelib.api.Act.Kind;
import net.minecraft.network.chat.Component;
//? if >=1.21 {
import net.minecraft.network.chat.ComponentSerialization;
//?} else
/*import dev.spectronomy.livinglobby.LegacyComponentSerialization;*/
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * what a player does from their emote wheel in the lobby (client/EmoteWheel): a gesture into the camera (or at whoever
 * they point at), with a balloon and its sound. a data pack's file, data/<namespace>/livinglobby/emote/<name>.json
 * (LobbyData), ours the ten the wheel always had. the server sends the list down, so the wheel shows what the
 * world's packs have
 *
 * @param gesture CueLib's gesture (Act.Kind)
 * @param balloon the balloon over the head (client/Emotes: a resource pack's sprite emote/<name>), namespace:name for another's
 * @param order   its place in the wheel, clockwise from the top
 * @param name    its caption; by default the lang key <namespace>.emote.<name>
 * @param action  a gesture; or sitting down on the grass (again: up); or rock, paper, scissors with whoever's under the mouse
 */
public record Emote(ResourceLocation id, Kind gesture, String balloon, int order, Component name, Action action) {
    public enum Action implements StringRepresentable {
        GESTURE, SIT, RPS;

        static final Codec<Action> CODEC = StringRepresentable.fromEnum(Action::values);

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** the file's fields, the id from its path */
    static MapCodec<Emote> file(ResourceLocation id) {
        return RecordCodecBuilder.mapCodec(i -> i.group(
                LobbyData.GESTURE.optionalFieldOf("gesture", Kind.NONE).forGetter(Emote::gesture),
                LobbyData.BALLOON.fieldOf("balloon").forGetter(Emote::balloon),
                Codec.INT.optionalFieldOf("order", 1000).forGetter(Emote::order),
                ComponentSerialization.CODEC.optionalFieldOf("name", Component.translatable(id.getNamespace() + ".emote." + id.getPath().replace('/', '.'))).forGetter(Emote::name),
                Action.CODEC.optionalFieldOf("action", Action.GESTURE).forGetter(Emote::action)
        ).apply(i, (gesture, balloon, order, name, action) -> new Emote(id, gesture, balloon, order, name, action)));
    }

    /** the same with its id, down to the clients (Messages.EMOTES) */
    static final Codec<Emote> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(Emote::id),
            LobbyData.GESTURE.fieldOf("gesture").forGetter(Emote::gesture),
            Codec.STRING.fieldOf("balloon").forGetter(Emote::balloon),
            Codec.INT.fieldOf("order").forGetter(Emote::order),
            ComponentSerialization.CODEC.fieldOf("name").forGetter(Emote::name),
            Action.CODEC.fieldOf("action").forGetter(Emote::action)).apply(i, Emote::new));
}
