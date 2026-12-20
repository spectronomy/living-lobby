package dev.spectronomy.livinglobby;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import dev.spectronomy.cuelib.api.Act.Kind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import com.mojang.serialization.DynamicOps;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * what the world's data packs say the lobby has: the wheel's emotes (Emote), the skits (Skit), the photo's poses
 * (Pose) and the rest stop's recap (Recap), from data/<namespace>/livinglobby/<emote|skit|pose|recap>/<name>.json. ours are files like that in the mod, so a
 * pack overrides one by its path, and takes it out with the loader's conditions: neoforge's ({"neoforge:conditions":
 * [{"type": "neoforge:false"}]}; a pack's own needs another mod, say, with neoforge:mod_loaded), and on fabric fabric
 * api's ({"fabric:load_conditions": ...}, which it checks itself before the file gets here). a file that doesn't read is
 * left out, with the reason in the log; the rest load. /reload reads them again, and everyone in the lobby gets the
 * new wheel (Lobby.reloaded). server thread
 */
public final class LobbyData {
    private static final Logger LOG = LogUtils.getLogger();

    /** a gesture of CueLib's (Act.Kind), by its name in lower case: wave, nod, throw */
    static final Codec<Kind> GESTURE = Codec.STRING.comapFlatMap(s -> {
        try {
            return DataResult.success(Kind.valueOf(s.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "no gesture " + s + " (" + String.join(", ", names()) + ")");
        }
    }, k -> k.name().toLowerCase(Locale.ROOT));

    /** a balloon: a sprite emote/<name> in our namespace, or namespace:name in another's */
    static final Codec<String> BALLOON = Codec.STRING.comapFlatMap(s -> ResourceLocation.tryParse(s.contains(":") ? s : LivingLobby.ID + ":" + s) != null
            ? DataResult.success(s) : DataResult.error(() -> "not a balloon's name: " + s), s -> s);

    private static List<Emote> emotes = List.of();
    private static List<Skit> skits = List.of();
    private static List<Pose> poses = List.of();
    private static List<Recap> recaps = List.of();

    /** the wheel, in its order */
    public static List<Emote> emotes() { return emotes; }

    public static List<Skit> skits() { return skits; }

    public static List<Pose> poses() { return poses; }

    /** the rest stop's recap, its lines in their order */
    static List<Recap> recaps() { return recaps; }

    static Optional<Emote> emote(ResourceLocation id) { return emotes.stream().filter(e -> e.id().equals(id)).findFirst(); }

    static Optional<Skit> skit(ResourceLocation id) { return skits.stream().filter(s -> s.id().equals(id)).findFirst(); }

    //? if fabric && >=26 {
    /*static void register() {
        var data = net.fabricmc.fabric.api.resource.v1.DataResourceLoader.get();
        for (String kind : List.of("emote", "skit", "pose", "recap"))
            data.registerReloadListener(LivingLobby.id(kind), registries -> loader(kind, registries.createSerializationContext(JsonOps.INSTANCE)));
    }
    *///?} else if fabric && <1.21 {
    /*static void register() {
        var data = net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(net.minecraft.server.packs.PackType.SERVER_DATA);
        for (String kind : List.of("emote", "skit", "pose", "recap")) data.registerReloadListener(loader(kind, JsonOps.INSTANCE));
    }
    *///?} else if fabric {
    /*static void register() {
        var data = net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(net.minecraft.server.packs.PackType.SERVER_DATA);
        for (String kind : List.of("emote", "skit", "pose", "recap"))
            data.registerReloadListener(LivingLobby.id(kind), registries -> loader(kind, registries.createSerializationContext(JsonOps.INSTANCE)));
    }
    *///?} else {
    static void register(net.neoforged.neoforge.event.AddReloadListenerEvent e) {
        //? if forge
        /*DynamicOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, e.getRegistryAccess());*/
        //? if neoforge
        var ops = new net.neoforged.neoforge.common.conditions.ConditionalOps<>(e.getRegistryAccess().createSerializationContext(JsonOps.INSTANCE), e.getConditionContext());
        for (String kind : List.of("emote", "skit", "pose", "recap")) {
            var listener = loader(kind, ops);
            //? if forge
            /*listener.conditions = e.getConditionContext();*/
            e.addListener(listener);
        }
    }
    //?}

    private static Loader<?> loader(String kind, DynamicOps<JsonElement> ops) {
        return switch (kind) {
            case "emote" -> new Loader<>(kind, Emote::file, ops, l -> {
                l.sort(Comparator.comparingInt(Emote::order).thenComparing(Emote::id));
                emotes = l;
                Lobby.reloaded();
            });
            case "skit" -> new Loader<>(kind, Skit::file, ops, l -> skits = l);
            case "recap" -> new Loader<>(kind, Recap::file, ops, l -> {
                l.sort(Comparator.comparingInt(Recap::order).thenComparing(Recap::id));
                recaps = l;
            });
            default -> new Loader<>(kind, Pose::file, ops, l -> poses = l);
        };
    }

    private static List<String> names() {
        List<String> n = new ArrayList<>();
        for (Kind k : Kind.values()) if (k != Kind.NONE) n.add(k.name().toLowerCase(Locale.ROOT));
        return n;
    }

    /** one kind of file: each read with its codec (its id from its path), a pack's conditions first */
    //? if >=1.21.11 {
    /*private static final class Loader<T> extends SimpleJsonResourceReloadListener<JsonElement> implements net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener {
    *///?} else if fabric {
    /*private static final class Loader<T> extends SimpleJsonResourceReloadListener implements net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener {
    *///?} else
    private static final class Loader<T> extends SimpleJsonResourceReloadListener {
        private final String kind;
        private final Function<ResourceLocation, MapCodec<T>> codec;
        private final DynamicOps<JsonElement> ops;
        private final Consumer<List<T>> done;
        //? if forge
        /*private net.minecraftforge.common.crafting.conditions.ICondition.IContext conditions = net.minecraftforge.common.crafting.conditions.ICondition.IContext.EMPTY;*/

        Loader(String kind, Function<ResourceLocation, MapCodec<T>> codec, DynamicOps<JsonElement> ops, Consumer<List<T>> done) {
            //? if >=1.21.11 {
            /*super(net.minecraft.util.ExtraCodecs.JSON, net.minecraft.resources.FileToIdConverter.json(LivingLobby.ID + "/" + kind));
            *///?} else
            super(new Gson(), LivingLobby.ID + "/" + kind);
            this.kind = kind;
            this.codec = codec;
            this.ops = ops;
            this.done = done;
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager rm, ProfilerFiller profiler) {
            List<T> out = new ArrayList<>();
            files.forEach((id, json) -> {
                //? if forge {
                /*try {
                    if (!net.minecraftforge.common.crafting.CraftingHelper.processConditions(json.getAsJsonObject(), "forge:conditions", conditions)) return;
                } catch (RuntimeException e) {
                    LOG.error("[livinglobby] {} {} left out: invalid forge conditions", kind, id, e);
                    return;
                }*/
                //?}
                //? if fabric || forge {
                /*var result = codec.apply(id).codec().parse(ops, json);
                result.result().ifPresent(out::add);*/
                //?} else {
                var result = net.neoforged.neoforge.common.conditions.ConditionalOps.createConditionalCodec(codec.apply(id).codec()).parse(ops, json);
                result.result().ifPresent(value -> value.ifPresent(out::add));
                //?}
                result.error().ifPresent(err -> LOG.error("[livinglobby] {} {} left out: {}", kind, id, err.message()));
            });
            done.accept(out);
            LOG.info("[livinglobby] {} {}s from the data packs", out.size(), kind);
        }

        //? if fabric {
        /*@Override
        public ResourceLocation getFabricId() { return LivingLobby.id(kind); }
        *///?}
    }
}
