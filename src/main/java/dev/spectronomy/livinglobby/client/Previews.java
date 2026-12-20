package dev.spectronomy.livinglobby.client;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;

import java.util.ArrayList;
import java.util.List;

/**
 * small live pictures by some of the settings (ConfigScreen), drawn by the lobby's own code from what the screen has for
 * now, so a change shows before it's saved. each shows only what its settings change, moving, on the screen's own
 * background (no sky, no ground): the names and balloons sliding past each other, a wall going see-through over someone,
 * the emote wheel, the start button. the one person is the game's default steve, flat from the front. no image files.
 * on a small screen they're drawn smaller, by whole screen pixels (fit). render thread
 */
final class Previews {
    static String last = ""; // the last one drawn (the autotest looks)

    private static final ResourceLocation STEVE = skin("wide/steve"),
            ZOMBIE = ResourceLocation.tryParse("textures/entity/zombie/zombie.png");
    private static final EmoteWheel WHEEL = new EmoteWheel(true);
    private static final Int2FloatOpenHashMap UP = new Int2FloatOpenHashMap(); // the names' lift, eased as in the lobby
    private static long lastFrame;
    private static int px = 1; // screen pixels to one of the picture's, while one's drawn (fit)

    private enum Body { WIDE, SLIM, MOB } // a mob's left arm and leg are its right ones, mirrored, and it has no outer layer

    private interface Picture { void draw(int w, int h); }

    // ---------------------------------------------------------------- the pictures

    /**
     * three names as the lobby draws them, nothing else: one drifts across the others and goes up over them (they never
     * overlap), and a balloon pops up by each in turn
     */
    static int names(GuiGraphics g, int x, int y, int w, Names.Look look) {
        last = "names";
        return fit(g, x, y, w, 128, 62, (pw, h) -> {
            int cx = pw / 2;
            long now = Util.getMillis();
            int drift = Math.round(Mth.sin(now / 1400f) * 34); // across the nearest one and back
            int[][] at = {{cx - 2, h - 4}, {cx + drift, h - 8}, {cx - 40, h - 9}}; // where each head is, nearest first
            String[] names = {"Steve", "Noor", "Alex"}, icons = {"heart", "note", "star"};
            float life = look.life(), turn = life + 12, t = now / 50f % (turn * names.length); // ticks: each one's balloon, then a short wait
            int who = (int) (t / turn);
            List<Names.Label> labels = new ArrayList<>();
            for (int i = 0; i < names.length; i++) {
                Emotes.Up balloon = i == who && t - who * turn <= life ? new Emotes.Up(icons[i], t - who * turn) : null;
                labels.add(new Names.Label(-1 - i, names[i], at[i][0], at[i][1], balloon));
            }
            float ease = lastFrame == 0 || now - lastFrame > 500 ? 1 : 1 - (float) Math.exp(-(now - lastFrame) / 70.0);
            lastFrame = now;
            Names.draw(g, Theme.font(), labels, "Steve"::equals, 1, look, ease, UP, -1);
        });
    }

    /**
     * someone behind a wall of logs, nothing else: the wall goes see-through and back again, as in the lobby when the
     * camera moves, what's right in the way down to its opacity, the blocks round it thinner the nearer they are (the
     * soft edge); with the see-through off it stays solid. with mobs not hidden, a zombie stands in front
     */
    static int seeThrough(GuiGraphics g, int x, int y, int w, boolean on, float core, boolean soft, boolean hideMobs) {
        last = "see-through";
        return fit(g, x, y, w, 96, 64, (pw, h) -> {
            int gy = h - 8, cx = pw / 2;
            figure(g, STEVE, Body.WIDE, cx, gy, 1); // two blocks tall, as in the world
            float t = Util.getMillis() % 4000 / 4000f, out = on ? Mth.clamp(1.6f - Math.abs(t - 0.5f) * 4.4f, 0, 1) : 0; // solid, fading, see-through a while, back
            out = out * out * (3 - 2 * out);
            TextureAtlasSprite log = sprite("block/oak_log");
            for (int col = -2; col <= 2; col++)
                for (int row = 0; row < 3; row++)
                    Gfx.sprite(g, log, cx - 8 + col * 16, gy - (row + 1) * 16, 16, 16, Mth.lerp(out, 1, solid(col, row, core, soft)));
            if (!hideMobs) figure(g, ZOMBIE, Body.MOB, cx + 13, gy + 6, 1.5f); // nearer than the wall: bigger, lower
        });
    }

    /** the emote wheel, the way the mouse goes round it */
    static int wheel(GuiGraphics g, int x, int y, int w) {
        last = "wheel";
        return fit(g, x, y, w, 120, 129, (pw, h) -> { // 129: at 0.36 of a 1080p screen's height on gui scale 3, still whole
            int cx = pw / 2, cy = 59;
            WHEEL.showAt(cx, cy);
            int n = WHEEL.size();
            float ang = (int) (Util.getMillis() / 700 % (n - 1)) * Mth.TWO_PI / n; // all but rock, paper, scissors (the last): nobody here to play
            WHEEL.render(g, Theme.font(), Math.round(cx + Mth.sin(ang) * 30), Math.round(cy - Mth.cos(ang) * 30), 1);
        });
    }

    /** the start button filling in as long as the host must hold it, again and again */
    static int hold(GuiGraphics g, int x, int y, int w, float seconds) {
        last = "hold";
        Font font = Theme.font();
        Component start = Component.translatable("livinglobby.start"), tip = Component.translatable("livinglobby.start.hint");
        return fit(g, x, y, w, Math.max(font.width(start) + 24, font.width(tip) + 8), 44, (pw, h) -> { // as wide as its words
            float t = Util.getMillis() % Math.round((seconds + 1.6f) * 1000) / 1000f; // a moment, the hold, a moment full, let go
            float fill = t < 0.7f ? 0 : t < 0.7f + seconds ? (t - 0.7f) / seconds : t < 1.3f + seconds ? 1 : Math.max(0, 1 - (t - 1.3f - seconds) / 0.3f);
            int bw = Math.min(160, pw - 16), bx = (pw - bw) / 2, by = 4;
            LobbyScreen.frame(g, font, "start", bx, by, bw, 20, start, null, 1, fill, fill > 0, true);
            float hint = 0.7f * (1 - Math.min(1, fill * 6)); // gone as soon as the fill starts, as in the lobby
            if (hint >= 0.02f) Theme.centered(g, font, tip, pw / 2, by + 26, Theme.color("text", hint));
        });
    }

    // ---------------------------------------------------------------- the bits

    /**
     * a picture that needs `wide` across and is `tall` high, drawn as big as fits the description's width and still
     * leaves its words room under it, never bigger than the menu's own: a whole number of screen pixels to each of its
     * own, so the pixel art stays sharp. its height
     */
    private static int fit(GuiGraphics g, int x, int y, int w, int wide, int tall, Picture p) {
        Window win = Minecraft.getInstance().getWindow();
        int gui = (int) win.getGuiScale();
        px = Mth.clamp((int) Math.min(gui * win.getGuiScaledHeight() * 0.36f / tall, gui * w / (float) wide), 1, gui);
        float s = px / (float) gui;
        int h = Mth.ceil(tall * s);
        g.enableScissor(x, y, x + w, y + h); // yacl scrolls its description by moving y, so the plain scissor stays on it
        Gfx.push(g);
        Gfx.move(g, x, y);
        Gfx.scale(g, s);
        p.draw((int) (w / s), tall);
        Gfx.pop(g);
        g.disableScissor();
        return h;
    }

    /** how solid the see-through draws a block of the wall: the lines of sight run straight in, to points on whoever is behind its middle */
    private static float solid(int col, int row, float core, boolean soft) {
        double d = Double.MAX_VALUE, body = 1.8;
        boolean inWay = false;
        List<double[]> ends = new ArrayList<>();
        for (double up : SeeThrough.UP) ends.add(new double[]{0, body * up});
        ends.add(new double[]{-0.27, body * 0.62}); // the shoulders
        ends.add(new double[]{0.27, body * 0.62});
        for (double[] e : ends) {
            double dx = col - e[0], dy = row + 0.5 - e[1];
            d = Math.min(d, Math.sqrt(dx * dx + dy * dy));
            inWay |= Math.abs(dx) <= 0.5 && e[1] >= row && e[1] < row + 1;
        }
        return inWay ? core : soft ? SeeThrough.edge(d, core) : 1;
    }

    /** someone seen from the front, flat, from their skin's front faces (and its outer layer): their feet's middle at x, y; scale is the picture's pixels to a skin's */
    private static void figure(GuiGraphics g, ResourceLocation skin, Body body, int x, int y, float scale) {
        scale = sharp(scale);
        int arm = body == Body.SLIM ? 3 : 4;
        Gfx.push(g);
        Gfx.move(g, onPixel(x - (arm + 4) * scale), onPixel(y - 32 * scale));
        Gfx.scale(g, scale);
        for (int layer = 0; layer < (body == Body.MOB ? 1 : 2); layer++) { // the outer faces: the head's 32 to the right, the rest 16 down, the left leg's at 4, 52
            part(g, skin, arm, 0, 8, 8, 8 + 32 * layer, 8, false); // head
            part(g, skin, arm, 8, 8, 12, 20, 20 + 16 * layer, false); // body
            part(g, skin, 0, 8, arm, 12, 44, 20 + 16 * layer, false); // right arm: on our left
            part(g, skin, arm, 20, 4, 12, 4, 20 + 16 * layer, false); // right leg
            if (body == Body.MOB) {
                part(g, skin, arm + 8, 8, arm, 12, 44, 20, true);
                part(g, skin, arm + 4, 20, 4, 12, 4, 20, true);
            } else {
                part(g, skin, arm + 8, 8, arm, 12, 36 + 16 * layer, 52, false); // left arm
                part(g, skin, arm + 4, 20, 4, 12, layer == 0 ? 20 : 4, 52, false); // left leg
            }
        }
        Gfx.pop(g);
    }

    private static void part(GuiGraphics g, ResourceLocation skin, int x, int y, int w, int h, int u, int v, boolean mirror) {
        Gfx.blit(g, skin, x, y, w, h, mirror ? u + w : u, v, mirror ? -w : w, h, 64, 64, 1);
    }

    /** a skin's pixel: a whole number of screen pixels, so it stays sharp */
    private static float sharp(float scale) { return Math.max(1, (int) (scale * px)) / (float) px; }

    /** a place, on the screen's pixels */
    private static float onPixel(float v) { return Math.round(v * px) / (float) px; }

    private static TextureAtlasSprite sprite(String name) {
        //? if <1.21.11 {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.tryParse(name));
        //?} else
        /*return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS).getSprite(ResourceLocation.tryParse(name));*/
    }

    private static ResourceLocation skin(String name) { return ResourceLocation.tryParse("textures/entity/player/" + name + ".png"); }

    private Previews() {}
}
