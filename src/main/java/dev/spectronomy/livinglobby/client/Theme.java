package dev.spectronomy.livinglobby.client;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;
import dev.spectronomy.livinglobby.LivingLobby;
import dev.spectronomy.livinglobby.mixin.FontAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
//? if >=1.21
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * what a resource pack changes in the lobby besides its sprites (textures/gui/sprites) and sounds (sounds.json): the
 * colors of the text and the shades, the text's shadow, how names are colored (theme.json, each pack's keys over the
 * ones under it), and the font (font/lobby.json: the game's own unless a pack gives it another). and the drawing that
 * goes with them: a sprite faded or in part, a sound a pack may have left empty. render thread
 */
public final class Theme {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation FILE = LivingLobby.id("theme.json"), FONT = LivingLobby.id("lobby");
    private static final Map<String, Integer> COLORS = new HashMap<>(); // each parsed once
    private static Map<String, JsonPrimitive> values = Map.of(), seasonal = Map.of(); // the season's over the packs' (Seasons)
    private static @Nullable Font font, input;

    /** every pack's theme.json, the bottom one (ours, with every key) first and each pack's keys over it */
    static void reload(ResourceManager rm) {
        //? if <1.21
        /*LegacySprites.clear();*/
        Map<String, JsonPrimitive> out = new HashMap<>();
        for (Resource r : rm.getResourceStack(FILE)) {
            try (Reader in = r.openAsReader()) {
                JsonParser.parseReader(in).getAsJsonObject().entrySet().forEach(e -> {
                    if (e.getValue().isJsonPrimitive()) out.put(e.getKey(), e.getValue().getAsJsonPrimitive());
                });
            } catch (Exception e) {
                LOG.warn("[livinglobby] {} in {} can't be read: {}", FILE, r.sourcePackId(), e.toString());
            }
        }
        values = out;
        COLORS.clear();
    }

    /** the season's keys over the packs' (Seasons.pick) */
    static void season(Map<String, JsonPrimitive> keys) {
        seasonal = keys;
        COLORS.clear();
    }

    private static @Nullable JsonPrimitive value(String key) {
        JsonPrimitive v = seasonal.get(key);
        return v != null ? v : values.get(key);
    }

    /** a color of the theme, argb ("#rrggbb" or "#aarrggbb" in the file); white for one that's missing or not a color */
    static int color(String key) {
        return COLORS.computeIfAbsent(key, k -> {
            JsonPrimitive v = value(k);
            String s = v != null && v.isString() ? v.getAsString() : "";
            try {
                if (s.startsWith("#") && (s.length() == 7 || s.length() == 9)) return (s.length() == 7 ? 0xFF000000 : 0) | (int) Long.parseLong(s.substring(1), 16);
            } catch (NumberFormatException ignored) {}
            LOG.warn("[livinglobby] theme.json: {} isn't a color ({})", k, v);
            return 0xFFFFFFFF;
        });
    }

    /** the color, its alpha times this (never under 4: the font draws that opaque) */
    static int color(String key, float alpha) {
        int c = color(key);
        return LobbyChat.color((c >>> 24) / 255f * alpha, c & 0xFFFFFF);
    }

    static float number(String key, float or) {
        JsonPrimitive v = value(key);
        return v != null && v.isNumber() ? v.getAsFloat() : or;
    }

    /** whether the lobby's text has the game's drop shadow */
    static boolean shadow() {
        JsonPrimitive v = value("shadow");
        return v == null || !v.isBoolean() || v.getAsBoolean();
    }

    // ---------------------------------------------------------------- text

    /** the lobby's font: the game's, its default font swapped for font/lobby.json (the default again, unless a pack changes it) */
    static Font font() {
        if (font == null) font = lobby(false);
        return font;
    }

    /** the same for what's typed: held to the glyphs the game's chat allows (its fontFilterFishy) */
    static Font input() {
        if (input == null) input = lobby(true);
        return input;
    }

    private static Font lobby(boolean fishy) {
        //? if <1.21.11 {
        Function<ResourceLocation, FontSet> fonts = ((FontAccessor) Minecraft.getInstance().font).livinglobby$fonts();
        return new Font(id -> fonts.apply(Style.DEFAULT_FONT.equals(id) ? FONT : id), fishy);
        //?} else {
        /*Minecraft mc = Minecraft.getInstance();
        Font.Provider game = ((FontAccessor) (fishy ? mc.fontFilterFishy : mc.font)).livinglobby$provider();
        net.minecraft.network.chat.FontDescription ours = new net.minecraft.network.chat.FontDescription.Resource(FONT);
        return new Font(new Font.Provider() {
            @Override
            public net.minecraft.client.gui.GlyphSource glyphs(net.minecraft.network.chat.FontDescription d) { return game.glyphs(net.minecraft.network.chat.FontDescription.DEFAULT.equals(d) ? ours : d); }

            @Override
            public net.minecraft.client.gui.font.glyphs.EffectGlyph effect() { return game.effect(); }
        });
        *///?}
    }

    static void centered(GuiGraphics g, Font font, Component s, int x, int y, int color) { g.drawString(font, s, x - font.width(s) / 2, y, color, shadow()); }

    static void centered(GuiGraphics g, Font font, String s, int x, int y, int color) { g.drawString(font, s, x - font.width(s) / 2, y, color, shadow()); }

    // ---------------------------------------------------------------- sprites

    static void sprite(GuiGraphics g, ResourceLocation id, int x, int y, int w, int h, float alpha) { sprite(g, id, x, y, w, h, 0xFFFFFF, alpha); }

    /** a gui sprite (textures/gui/sprites, scaled as its .mcmeta says), tinted rgb, faded */
    static void sprite(GuiGraphics g, ResourceLocation id, int x, int y, int w, int h, int rgb, float alpha) {
        if (alpha < 0.02f || w <= 0 || h <= 0) return;
        id = Seasons.sprite(id);
        int argb = Math.round(Math.min(1, alpha) * 255) << 24 | rgb & 0xFFFFFF;
        if (!stretched(g, id, x, y, w, h, argb)) Gfx.sprite(g, id, x, y, w, h, argb);
    }

    private static final int TILES = 64; // more than this, and a sprite's middle and edges are stretched, not tiled

    /**
     * 1.21.1 tiles a nine-slice's middle and edges (and a tiled sprite), a draw call a tile: one with a middle of a
     * pixel or two, drawn big, is thousands of them (the viewfinder's 1 by 1 over a 1440p screen took the game to 1
     * fps). those, ours or a pack's, go in nine stretched pieces instead; the rest as the game draws them. false: not one
     */
    private static boolean stretched(GuiGraphics g, ResourceLocation id, int x, int y, int w, int h, int argb) {
        //? if >=1.21.11 || <1.21 {
        /*return false; // 26.x batches the tiles, they're cheap there
        *///?} else {
        TextureAtlasSprite s = Minecraft.getInstance().getGuiSprites().getSprite(id);
        GuiSpriteScaling scaling = Minecraft.getInstance().getGuiSprites().getSpriteScaling(s);
        if (scaling instanceof GuiSpriteScaling.Tile t) {
            if (tiles(w, t.width()) * tiles(h, t.height()) <= TILES) return false;
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
            g.blit(x, y, 0, w, h, s);
            g.setColor(1, 1, 1, 1);
            return true;
        }
        if (!(scaling instanceof GuiSpriteScaling.NineSlice n)) return false;
        GuiSpriteScaling.NineSlice.Border b = n.border();
        int l = Math.min(b.left(), w / 2), r = Math.min(b.right(), w / 2), t = Math.min(b.top(), h / 2), d = Math.min(b.bottom(), h / 2);
        int mw = n.width() - b.left() - b.right(), mh = n.height() - b.top() - b.bottom(); // the middle, in the sprite
        if ((tiles(w - l - r, mw) + 2) * (tiles(h - t - d, mh) + 2) <= TILES) return false; // a middle of 0 would throw in the game's
        int[] xs = {x, x + l, x + w - r, x + w}, ys = {y, y + t, y + h - d, y + h}; // on screen
        int[] us = {0, b.left(), n.width() - b.right(), n.width()}, vs = {0, b.top(), n.height() - b.bottom(), n.height()}; // in the sprite
        int atlasW = Math.round(s.contents().width() / (s.getU1() - s.getU0())), atlasH = Math.round(s.contents().height() / (s.getV1() - s.getV0()));
        float kx = s.contents().width() / (float) n.width(), ky = s.contents().height() / (float) n.height(); // a sprite bigger than its .mcmeta says
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++)
                if (xs[i + 1] > xs[i] && ys[j + 1] > ys[j])
                    g.blit(s.atlasLocation(), xs[i], ys[j], xs[i + 1] - xs[i], ys[j + 1] - ys[j], s.getX() + us[i] * kx, s.getY() + vs[j] * ky,
                            Math.round((us[i + 1] - us[i]) * kx), Math.round((vs[j + 1] - vs[j]) * ky), atlasW, atlasH);
        g.setColor(1, 1, 1, 1);
        return true;
        //?}
    }

    private static long tiles(int length, int tile) { return tile <= 0 ? Integer.MAX_VALUE : (length + tile - 1L) / tile; }

    /** the sprite at x, y, w, h, but only what of it lies between from and to across: a fill, a bar. the pose may move or scale it, not turn it */
    static void reveal(GuiGraphics g, ResourceLocation id, int x, int y, int w, int h, int from, int to, float alpha) {
        from = Math.max(from, x);
        to = Math.min(to, x + w);
        if (to <= from || alpha < 0.02f) return;
        float[] a = Gfx.onScreen(g, from, y), b = Gfx.onScreen(g, to, y + h);
        g.enableScissor(Mth.floor(Math.min(a[0], b[0])), Mth.floor(Math.min(a[1], b[1])), Mth.ceil(Math.max(a[0], b[0])), Mth.ceil(Math.max(a[1], b[1])));
        sprite(g, id, x, y, w, h, alpha);
        g.disableScissor();
    }

    /** whether the mod or a pack has this sprite: a balloon nobody drew isn't shown at all */
    static boolean has(ResourceLocation id) {
        id = Seasons.sprite(id);
        //? if <1.21 {
        /*return LegacySprites.has(id);*/
        //?} else if <1.21.11 {
        return !Minecraft.getInstance().getGuiSprites().getSprite(id).contents().name().equals(MissingTextureAtlasSprite.getLocation());
        //?} else
        /*return !Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.GUI).getSprite(id).contents().name().equals(MissingTextureAtlasSprite.getLocation());*/
    }

    // ---------------------------------------------------------------- sounds

    /** one of the menu's sounds (Sounds) */
    static void ui(SoundEvent sound, float volume) {
        //? if <26.4 {
        play(SimpleSoundInstance.forUI(sound, 1, volume));
        //?} else
        /*play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(sound), 1, volume));*/
    }

    /** played unless a pack left it without a sound (the game would warn about each such once) */
    static void play(SoundInstance s) {
        Minecraft mc = Minecraft.getInstance();
        WeighedSoundEvents e = mc.getSoundManager().getSoundEvent(s.getLocation());
        if (e != null && e.getWeight() > 0) mc.getSoundManager().play(s);
    }

    private Theme() {}
}
