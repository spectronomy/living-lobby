package dev.spectronomy.livinglobby.client;

import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.LivingLobby;
import dev.spectronomy.cuelib.api.client.CueCamera;
import it.unimi.dsi.fastutil.ints.Int2FloatMap;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * the names over heads in the lobby, drawn with the menu instead of the game's own: each one readable, none on top of
 * another (the further one goes up over the nearer one, a thin line down to its head), the host's with a crown, in the
 * colour the chat gives the name, and a balloon (Emotes) popping up right of it, over everything. they fade with the
 * menu, so the countdown and the photo have none; the game's own come back after the start. render thread
 */
public final class Names {
    static boolean lobby; // from "open" to "start": the game's own names stay hidden
    static int drawn; // the last frame's labels (the autotest counts them)
    static int speaking; // the last frame's speakers by a talking name (the autotest too)
    private static final int H = 11, GAP = 1, BALLOON = 16, CROWN_W = 12; // a 9 wide crown and 3 to the name
    private static final ResourceLocation BACKDROP = LivingLobby.id("name"), HOVERED = LivingLobby.id("name_highlighted"); // black in its file: the setting says how dark
    private static final List<Head> HEADS = new ArrayList<>(); // this frame's, from the level's render, nearest first
    private static final Int2FloatOpenHashMap UP = new Int2FloatOpenHashMap(); // how far each label is up, eased
    private static long lastFrame;
    private static @Nullable Matrix4f back; // the last frame's way from the screen back into the world round the lens
    private static Vec3 lens = Vec3.ZERO;

    /** where a head is on the screen, in gui pixels just over it, and how far it is from the lens */
    private record Head(int id, String name, float x, float y, float depth, float scale) {}

    // the game's own name is 0.025 of a block a font pixel: ours is that big on the screen too, so it shrinks with
    // distance like a real one, but never past what still reads, nor huge up close
    private static final float WORLD_PIXEL = 0.025f, SMALLEST = 0.7f, LARGEST = 1.5f;

    /** the game's name over a player isn't drawn in the lobby: ours is (mixin/PlayerRendererMixin) */
    public static boolean hidesGameName(net.minecraft.world.entity.Entity e) { return lobby && e instanceof Player; }

    static void reset() {
        lobby = false;
        HEADS.clear();
        UP.clear();
        back = null;
    }

    /** after the entities: where everyone's head is on the screen this frame */
    static void capture(Matrix4f modelView, Matrix4f projection, Vec3 cam, float pt) {
        HEADS.clear();
        Minecraft mc = Minecraft.getInstance();
        if (!lobby || mc.level == null) return;
        Matrix4f m = new Matrix4f(projection).mul(modelView);
        back = new Matrix4f(m).invert();
        lens = cam;
        float w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float perBlock = projection.m11() * h / 2; // gui pixels a block spans one block from the lens
        Vector4f v = new Vector4f();
        for (AbstractClientPlayer p : mc.level.players()) {
            if (p.isInvisible() || p == mc.player && !CueCamera.showSelf()) continue;
            Vec3 at = p.getPosition(pt);
            m.transform(v.set((float) (at.x - cam.x), (float) (at.y + p.getBbHeight() + 0.3 - CueCamera.drop(p) - cam.y), (float) (at.z - cam.z), 1)); // down with them when they sit
            if (v.w < 0.05f) continue; // behind the lens
            float scale = Mth.clamp(WORLD_PIXEL * perBlock / v.w, SMALLEST, LARGEST);
            HEADS.add(new Head(p.getId(), p.getGameProfile().getName(), (v.x / v.w + 1) / 2 * w, (1 - v.y / v.w) / 2 * h, v.w, scale));
        }
        HEADS.sort(Comparator.comparingDouble(Head::depth));
    }

    /** which way from the lens the mouse (gui pixels) points, by the last frame's matrices; null before one */
    private static @Nullable Vec3 ray(double mx, double my) {
        if (back == null) return null;
        Minecraft mc = Minecraft.getInstance();
        Vector4f v = back.transform(new Vector4f((float) (mx / mc.getWindow().getGuiScaledWidth() * 2 - 1), (float) (1 - my / mc.getWindow().getGuiScaledHeight() * 2), 1, 1));
        return new Vec3(v.x / v.w, v.y / v.w, v.z / v.w).normalize();
    }

    /** someone else under the mouse: their body, or just over it where their name is. null for nobody */
    static @Nullable AbstractClientPlayer under(double mx, double my) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 d = ray(mx, my);
        if (d == null || mc.level == null) return null;
        Vec3 far = lens.add(d.scale(64));
        AbstractClientPlayer best = null;
        double near = Double.MAX_VALUE;
        for (AbstractClientPlayer p : mc.level.players()) {
            if (p == mc.player || p.isInvisible()) continue;
            var hit = p.getBoundingBox().inflate(0.1, 0, 0.1).expandTowards(0, 0.5, 0).clip(lens, far);
            if (hit.isPresent() && hit.get().distanceToSqr(lens) < near) {
                near = hit.get().distanceToSqr(lens);
                best = p;
            }
        }
        return best;
    }

    /**
     * where your own head looks with the mouse here: at whoever's under it, else at the mouse two blocks in front of
     * you on the lens's side, so the mouse on your face has you look into the lens
     */
    static @Nullable Vec3 gazeAt(double mx, double my, @Nullable AbstractClientPlayer over) {
        if (over != null) return over.getEyePosition().subtract(0, CueCamera.drop(over), 0);
        Minecraft mc = Minecraft.getInstance();
        Vec3 d = ray(mx, my);
        if (d == null || mc.player == null) return null;
        double far = mc.player.getEyePosition().distanceTo(lens);
        return lens.add(d.scale(Math.max(far / 2, far - 2)));
    }

    /** where someone's head is on the screen this frame, just over it (the autotest points there); null when it isn't */
    static @Nullable float[] head(int id) {
        for (Head h : HEADS) if (h.id == id) return new float[]{h.x, h.y};
        return null;
    }

    /** how the labels look: the settings, or what the settings' screen has for now (its preview) */
    record Look(boolean names, boolean lines, boolean colors, float backdrop, boolean balloons, float scale, float life) {
        static Look saved() {
            return new Look(Config.NAMES.get(), Config.LINES.get(), Config.COLORS.get(), Config.BACKDROP.get() / 100f, Config.BALLOONS.get(),
                    Config.BALLOON_SIZE.get() / 100f, Config.BALLOON_TIME.get().floatValue() * 20);
        }
    }

    /** one label: a name (empty for none) just over a point on the screen, and its balloon now, if any */
    record Label(int id, String name, float x, float y, @Nullable Emotes.Up balloon, float scale) {
        Label(int id, String name, float x, float y, @Nullable Emotes.Up balloon) { this(id, name, x, y, balloon, 1); }
    }

    /** the labels, under the menu (LobbyScreen), the name of the one under the mouse (hovered, an entity id) in a frame */
    static void render(GuiGraphics g, Font font, Predicate<String> host, float alpha, int hovered) {
        long now = Util.getMillis();
        float ease = lastFrame == 0 ? 1 : 1 - (float) Math.exp(-(now - lastFrame) / 70.0); // the same glide at any frame rate
        lastFrame = now;
        drawn = speaking = 0;
        if (alpha < 0.02f) return; // the font draws an alpha under 4 as opaque
        Look look = Look.saved();
        List<Label> labels = new ArrayList<>(HEADS.size());
        for (Head h : HEADS) labels.add(new Label(h.id, h.name, h.x, h.y, Emotes.up(h.id, look.life()), h.scale));
        drawn = draw(g, font, labels, host, alpha, look, ease, UP, hovered);
    }

    /**
     * labels, nearest first, none on another: the names (the host's with a crown, hovered's in a frame), a line down from
     * each that went up, the balloons over everything. up keeps how far each one is up, by id, and ease is how much of
     * the way it goes this frame (1: there at once). how many were drawn
     */
    static int draw(GuiGraphics g, Font font, List<Label> labels, Predicate<String> host, float alpha, Look look, float ease, Int2FloatMap up, int hovered) {
        Level level = Minecraft.getInstance().level; // none in the settings' preview: no speakers there
        List<Label> shown = new ArrayList<>();
        List<float[]> boxes = new ArrayList<>(); // the name's box, then the whole label's with the balloon: x0, y0, x1, y1
        for (Label l : labels) {
            String name = look.names() ? l.name() : ""; // no names: the balloons alone
            Emotes.Up balloon = look.balloons() ? l.balloon() : null;
            if (name.isEmpty() && balloon == null) continue; // a mannequin: nothing to show but a balloon
            float k = l.scale(), size = BALLOON * look.scale() * k;
            float w = name.isEmpty() ? 0 : (4 + (host.test(name) ? CROWN_W : 0) + font.width(name)) * k, x0 = l.x() - w / 2, y0 = l.y() - H * k;
            float[] b = {x0, y0, x0 + w, l.y(), x0, y0, x0 + w, l.y()};
            if (balloon != null) { // right of the name, its middle on the name's; over the head alone without one
                float bx = w > 0 ? x0 + w + k : l.x() - size / 2, by = w > 0 ? y0 + H * k / 2f - size / 2 : l.y() - size;
                b[4] = Math.min(b[4], bx);
                b[5] = Math.min(b[5], by);
                b[6] = Math.max(b[6], bx + size);
                b[7] = Math.max(b[7], by + size);
            }
            shown.add(new Label(l.id(), name, l.x(), l.y(), balloon, k));
            boxes.add(b);
        }
        float[][] whole = new float[boxes.size()][];
        for (int i = 0; i < whole.length; i++) whole[i] = new float[]{boxes.get(i)[4], boxes.get(i)[5], boxes.get(i)[6], boxes.get(i)[7]};
        float[] target = stack(whole), lift = new float[target.length];
        for (int i = 0; i < lift.length; i++) {
            int id = shown.get(i).id();
            lift[i] = up.containsKey(id) ? up.get(id) + (target[i] - up.get(id)) * ease : target[i]; // a newcomer starts where it belongs
            up.put(id, lift[i]);
        }
        // the lines first, so a nearer label hides the line of the one that went up over it
        for (int i = 0; i < lift.length; i++) {
            Label l = shown.get(i);
            if (lift[i] > 2 && look.lines()) g.fill((int) l.x(), Math.round(boxes.get(i)[3] - lift[i]), (int) l.x() + 1, Math.round(l.y()),
                    LobbyChat.color(alpha * 0.6f, LobbyChat.nameColor(l.name(), look.colors())));
        }
        for (int i = 0; i < lift.length; i++) {
            Label l = shown.get(i);
            float[] b = boxes.get(i);
            if (b[2] <= b[0]) continue;
            Gfx.push(g);
            Gfx.move(g, b[0], b[1] - lift[i]);
            Gfx.scale(g, l.scale()); // the label is drawn at its own size, as far off as its head
            int bw = Math.round((b[2] - b[0]) / l.scale());
            if (look.backdrop() > 0) Theme.sprite(g, BACKDROP, 0, 0, bw, H, alpha * look.backdrop());
            if (l.id() == hovered) Theme.sprite(g, HOVERED, -1, -1, bw + 2, H + 2, alpha);
            float talk = level != null && level.getEntity(l.id()) instanceof Player p ? Voice.level(p.getUUID()) : 0;
            if (talk > 0) { // left of the name, out of its box: the name doesn't jump each time they start or stop
                if (look.backdrop() > 0) Theme.sprite(g, BACKDROP, -11, 0, 10, H, alpha * talk * look.backdrop());
                LobbyScreen.icon(g, LobbyScreen.SPEAKER, -10, 1, "text", alpha * talk);
                speaking++;
            }
            int tx = 2;
            if (host.test(l.name())) {
                LobbyScreen.icon(g, LobbyScreen.CROWN, 2, 1, "crown", alpha);
                tx += CROWN_W; // the crown, and a little air before the name
            }
            g.drawString(font, l.name(), tx, 2, LobbyChat.color(alpha, LobbyChat.nameColor(l.name(), look.colors())), Theme.shadow());
            Gfx.pop(g);
        }
        for (int i = 0; i < lift.length; i++) { // the balloons over everything
            Label l = shown.get(i);
            float[] b = boxes.get(i);
            boolean named = b[2] > b[0];
            float size = BALLOON * look.scale() * l.scale();
            if (l.balloon() != null) Emotes.balloon(g, l.balloon(), look.life(), named ? b[2] + l.scale() + size / 2 : l.x(),
                    (named ? b[1] + H * l.scale() / 2f : l.y() - size / 2) - lift[i], alpha, look.scale() * l.scale());
        }
        return shown.size();
    }

    /**
     * pushes each box (x0, y0, x1, y1, nearest first) up until it's clear of every one before it: how far each goes.
     * a box only ever goes up, and over each one before it at most once
     */
    static float[] stack(float[][] box) {
        float[] up = new float[box.length];
        for (int i = 0; i < box.length; i++) {
            float[] b = box[i];
            for (boolean moved = true; moved; ) {
                moved = false;
                for (int j = 0; j < i; j++) {
                    float[] o = box[j];
                    boolean across = b[0] < o[2] + GAP && b[2] > o[0] - GAP;
                    if (across && b[1] - up[i] < o[3] - up[j] + GAP && b[3] - up[i] > o[1] - up[j] - GAP) {
                        up[i] = b[3] - (o[1] - up[j]) + GAP; // its bottom just over the other's top
                        moved = true;
                    }
                }
            }
        }
        return up;
    }

    /** three labels on one spot end up one over another with the nearest where it was; one off to the side stays put */
    static boolean selfTest() {
        float[][] box = {{0, 0, 40, 11}, {5, 2, 45, 13}, {-3, 1, 37, 12}, {200, 0, 240, 11}};
        float[] up = stack(box);
        for (int i = 0; i < box.length; i++)
            for (int j = 0; j < i; j++) {
                float[] a = box[i], b = box[j];
                if (a[0] < b[2] && a[2] > b[0] && a[1] - up[i] < b[3] - up[j] && a[3] - up[i] > b[1] - up[j]) return false;
            }
        return up[0] == 0 && up[3] == 0 && up[1] > 0 && up[2] > up[1];
    }

    private Names() {}
}
