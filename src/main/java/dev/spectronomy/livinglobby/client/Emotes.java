package dev.spectronomy.livinglobby.client;

import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.Messages;
import dev.spectronomy.livinglobby.Sounds;
import dev.spectronomy.livinglobby.LivingLobby;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

/**
 * balloons over heads in the lobby: the server says whose and which (Messages.BALLOON, Skits),
 * one pops up right of the name (Names) with its sound at them (emote.<balloon>, none when the host turned them off),
 * floats a moment and fades. a balloon is a sprite, textures/gui/sprites/emote/<balloon>.png (another mod's
 * namespace:name in its namespace), so a pack draws its own. drawn with the menu, over everything. render thread
 */
final class Emotes {
    private static final float POP = 5; // ticks
    private static final Int2ObjectOpenHashMap<Shown> SHOWN = new Int2ObjectOpenHashMap<>(); // looked up for everyone drawn, every frame
    private static final RandomSource RANDOM = RandomSource.create();

    private record Shown(String icon, long at) {}

    static void show(Messages.Balloon b) {
        ResourceLocation sprite = sprite(b.balloon());
        if (sprite == null || !Theme.has(sprite)) return; // a balloon nobody drew: nothing, rather than the missing texture
        long now = Util.getMillis();
        SHOWN.values().removeIf(s -> (now - s.at) / 50f > life());
        SHOWN.put(b.entity(), new Shown(b.balloon(), now));
        Minecraft mc = Minecraft.getInstance();
        Entity who = mc.level == null ? null : mc.level.getEntity(b.entity());
        SoundEvent sound = Sounds.emote(b.balloon());
        if (who != null && sound != null && !b.quiet())
            Theme.play(new Named(sound, who, b.balloon()));
    }

    /**
     * an emote's sound with whose it is in its subtitle, "Alex laughs" (subtitles.<namespace>.emote.<name>, the name in
     * it). a balloon with no such line keeps its sound event's own subtitle, if it has one
     */
    private static final class Named extends SimpleSoundInstance {
        private final @Nullable Component line;

        Named(SoundEvent sound, Entity who, String balloon) {
            super(sound, SoundSource.PLAYERS, 1, 0.95f + RANDOM.nextFloat() * 0.1f, RANDOM, who.getX(), who.getY() + 1.6, who.getZ());
            int c = balloon.indexOf(':');
            String key = "subtitles." + (c < 0 ? LivingLobby.ID : balloon.substring(0, c)) + ".emote." + balloon.substring(c + 1);
            Component name = who.getName().getString().isEmpty() ? Component.translatable("livinglobby.someone") : who.getName(); // a mannequin has none
            line = Language.getInstance().has(key) ? Component.translatable(key, name) : null;
        }

        //? if <26.3 {
        @Override
        public @Nullable WeighedSoundEvents resolve(SoundManager manager) {
            WeighedSoundEvents events = super.resolve(manager);
            if (events == null || line == null) return events;
            return new WeighedSoundEvents(getLocation(), null) { // the same sounds, our line: the game's subtitles show what this says
                @Override public Component getSubtitle() { return line; }
                @Override public int getWeight() { return events.getWeight(); }
                @Override public Sound getSound(RandomSource r) { return events.getSound(r); }
                @Override public void preloadIfRequired(SoundEngine engine) { events.preloadIfRequired(engine); }
            };
        }
        //?} else if <26.4 {
        /*@Override
        public @Nullable WeighedSoundEvents getOrResolve(SoundManager manager) {
            WeighedSoundEvents events = super.getOrResolve(manager);
            if (events == null || line == null) return events;
            return soundEvent = new WeighedSoundEvents(getIdentifier(), null) {
                @Override public Component getSubtitle() { return line; }
                @Override public int getWeight() { return events.getWeight(); }
                @Override public Sound getSound(RandomSource r) { return events.getSound(r); }
                @Override public void preloadIfRequired(SoundEngine engine) { events.preloadIfRequired(engine); }
            };
        }
        *///?} else {
        /*@Override
        public boolean resolveAndSelectSound(SoundManager manager) {
            if (!super.resolveAndSelectSound(manager)) return false;
            WeighedSoundEvents events = soundEvent;
            if (line != null && events != null) soundEvent = new WeighedSoundEvents(line) { // the same sounds, our line: the game's subtitles show what this says
                @Override public int getWeight() { return events.getWeight(); }
                @Override public @Nullable Sound getSound(RandomSource r) { return events.getSound(r); }
                @Override public void preloadIfRequired(SoundEngine engine) { events.preloadIfRequired(engine); }
            };
            return true;
        }
        *///?}
    }

    /** emote/<name>, or a namespace's own; null for a name that can't be one */
    static @Nullable ResourceLocation sprite(String balloon) {
        int c = balloon.indexOf(':');
        return ResourceLocation.tryBuild(c < 0 ? LivingLobby.ID : balloon.substring(0, c), "emote/" + balloon.substring(c + 1));
    }

    static void clear() { SHOWN.clear(); }

    /** a balloon that's up: which, and how many ticks ago it popped */
    record Up(String icon, float age) {}

    /** this entity's balloon, while it's still up after life ticks; else null */
    static @Nullable Up up(int entityId, float life) {
        Shown s = SHOWN.get(entityId);
        if (s == null) return null;
        float age = (Util.getMillis() - s.at) / 50f;
        return age > life ? null : new Up(s.icon, age);
    }

    /** the balloon over this entity right now, or null (the autotest looks) */
    static @Nullable String showing(int entityId) {
        Up u = up(entityId, life());
        return u == null ? null : u.icon();
    }

    /** a balloon in the menu, 16 by 16 (the emote wheel) */
    static void icon(GuiGraphics g, String name, int x, int y, float alpha) {
        ResourceLocation sprite = sprite(name);
        if (sprite != null) Theme.sprite(g, sprite, x, y, 16, 16, alpha);
    }

    /** how long a balloon stays, in ticks (Config) */
    private static float life() { return (float) (Config.BALLOON_TIME.get() * 20); }

    /** a balloon of the life ticks it stays, its middle here, size its 16 pixels scaled: it pops in with a little overshoot, drifts up a touch and fades */
    static void balloon(GuiGraphics g, Up b, float life, float x, float y, float alpha, float size) {
        float t = b.age();
        if (t > life) return;
        float k = t / POP, pop = t < POP ? 1 + 2.7f * (k - 1) * (k - 1) * (k - 1) + 1.7f * (k - 1) * (k - 1) : 1;
        Gfx.push(g);
        Gfx.move(g, x, y - t * 0.05f);
        Gfx.scale(g, pop * size);
        icon(g, b.icon(), -8, -8, alpha * Mth.clamp((life - t) / 8, 0, 1));
        Gfx.pop(g);
    }

    private Emotes() {}
}
