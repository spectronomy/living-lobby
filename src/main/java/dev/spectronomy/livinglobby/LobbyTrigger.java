package dev.spectronomy.livinglobby;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
//? if <1.21.11 {
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
//?} else if <26.2 {
/*import net.minecraft.advancements.criterion.SimpleCriterionTrigger;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.EntityPredicate;
*///?} else {
/*import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
//? if <26.3 {
/^import net.minecraft.advancements.predicates.ContextAwarePredicate;
import net.minecraft.advancements.predicates.entity.EntityPredicate;^/
//?}
*///?}
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * the lobby's moments as advancement criteria, `livinglobby:<name>`: a data pack's advancement (and so a quest mod's
 * advancement task, FTB Quests, Heracles and the rest) can wait for them without code. value: what it was, when it
 * matters (an emote's id, a photo's look), matched only if the criterion names one
 */
public final class LobbyTrigger extends SimpleCriterionTrigger<LobbyTrigger.Instance> {
    static final Map<String, LobbyTrigger> ALL = new LinkedHashMap<>();
    /** came into a lobby (or a rest stop) */
    static final LobbyTrigger JOINED = of("joined");
    /** said they're ready */
    static final LobbyTrigger READY = of("ready");
    /** showed an emote from the wheel (or posed with it), value its id */
    static final LobbyTrigger EMOTE = of("emote");
    /** was in a group photo as it was taken, value its look (none, livinglobby:sepia...) */
    static final LobbyTrigger PHOTO = of("photo");
    /** set off on the adventure from the lobby */
    static final LobbyTrigger STARTED = of("started");
    /** came to a rest stop */
    static final LobbyTrigger REST = of("rest");

    private static LobbyTrigger of(String name) {
        LobbyTrigger t = new LobbyTrigger();
        //? if <1.21
        /*t.id = LivingLobby.id(name);*/
        ALL.put(name, t);
        return t;
    }

    //? if >=1.21 {
    @Override
    public Codec<Instance> codec() { return Instance.CODEC; }
    //?} else {
    /*private ResourceLocation id;

    @Override public ResourceLocation getId() { return id; }

    @Override
    protected Instance createInstance(com.google.gson.JsonObject json, ContextAwarePredicate player,
                                      net.minecraft.advancements.critereon.DeserializationContext context) {
        return new Instance(id, player, json.has("value") ? Optional.of(json.get("value").getAsString()) : Optional.empty());
    }
    *///?}

    void fire(ServerPlayer p, @Nullable String value) { trigger(p, i -> i.value.isEmpty() || i.value.get().equals(value)); }

    //? if <1.21 {
    /*public static final class Instance extends net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance {
        final Optional<String> value;
        Instance(ResourceLocation id, ContextAwarePredicate player, Optional<String> value) {
            super(id, player);
            this.value = value;
        }

        @Override public com.google.gson.JsonObject serializeToJson(net.minecraft.advancements.critereon.SerializationContext context) {
            var json = super.serializeToJson(context);
            value.ifPresent(text -> json.addProperty("value", text));
            return json;
        }
    }
    *///?} else if <26.3 {
    public record Instance(Optional<ContextAwarePredicate> player, Optional<String> value) implements SimpleCriterionTrigger.SimpleInstance {
        static final Codec<Instance> CODEC = RecordCodecBuilder.create(i -> i.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                Codec.STRING.optionalFieldOf("value").forGetter(Instance::value)).apply(i, Instance::new));
    }
    //?} else {
    /*public record Instance(Optional<net.minecraft.core.Holder<net.minecraft.world.level.storage.loot.predicates.LootItemCondition>> player, Optional<String> value) implements SimpleCriterionTrigger.SimpleInstance {
        static final Codec<Instance> CODEC = RecordCodecBuilder.create(i -> i.group(
                net.minecraft.world.level.storage.loot.predicates.LootItemCondition.CODEC.optionalFieldOf("player").forGetter(Instance::player),
                Codec.STRING.optionalFieldOf("value").forGetter(Instance::value)).apply(i, Instance::new));
    }
    *///?}

    private LobbyTrigger() {}
}
