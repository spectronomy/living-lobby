package dev.spectronomy.livinglobby.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.cuelib.api.client.CueMessages;
import dev.spectronomy.livinglobby.Messages;
import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.Sounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * framing the group photo yourself: the lens leaves the lobby's shot for your hands (CueCamera.hand) and goes round the
 * middle of everyone as the mouse drags it, in and out with the wheel, never into a block; a look from the chips at the
 * bottom (Photo.looks: as many as the packs have, in rows), live (Photo.look); and the shutter (its button, enter or space) asks the server for the photo from just there,
 * for everyone. esc or a right click puts it away. render thread
 */
final class Framing {
    private static final float NEAR = 1.5f;
    private static boolean open, dragging;
    private static final float[] SIDE_OFFSETS = {0, 20, -20, 40, -40, 80, -80, 120, -120, 180};
    private static final float[] PITCH_OFFSETS = {0, 15, -15, 30, -30, 50, -50, 75, -75};
    private static final java.util.Set<Integer> subjects = new java.util.HashSet<>();
    private static CamPose framed;
    private static boolean dirty;
    private static Vec3 center = Vec3.ZERO;
    private static float yaw, pitch, dist, fov; // round the center: degrees, blocks
    private static double spread; // how far the furthest of them stands from the center, sideways (middle() sets it)
    private static List<String> looks = List.of("none"); // Photo.looks, as framing opened
    private static int filter; // in looks
    private static int holding; // ticks the lens stays in hand after the shutter, till the server's shot is there under it
    private static long openedAt, closedAt;
    private static int[] chipX = new int[1], chipY = new int[1], chipW = new int[1];
    private static int chipsTop, shutterX, shutterY, shutterW, poseX, poseW;
    private static @Nullable Config.PhotoPose pose; // how everyone is in it: the setting's at first, then the last pick this run

    static boolean isOpen() { return open; }

    /** from where the camera is now, round whoever's in the lobby. false: no camera or nobody to frame */
    static boolean open() {
        Minecraft mc = Minecraft.getInstance();
        CamPose lens = CueCamera.lens();
        Vec3 mid = middle(mc);
        if (lens == null || mid == null) return false;
        center = mid;
        Vec3 d = lens.pos().subtract(center);
        double len = Math.max(1e-3, d.length());
        dist = (float) Mth.clamp(Math.max(len, spread + 2.2), NEAR, far()); // from a close-up: back till everyone's in
        yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x));
        pitch = Mth.clamp((float) Math.toDegrees(Math.asin(Mth.clamp(d.y / len, -1, 1))), -10, 75);
        fov = lens.fov() > 0 ? lens.fov() : mc.options.fov().get();
        looks = Photo.looks();
        chipX = new int[looks.size()];
        chipY = new int[looks.size()];
        chipW = new int[looks.size()];
        filter = 0;
        if (pose == null) pose = Config.PHOTO_POSE.get();
        open = true;
        dragging = false;
        holding = 0;
        openedAt = Util.getMillis();
        dirty = true;
        updateLens(mc);
        updateSubjects();
        return true;
    }

    /** the photo's on: the lens goes back to the lobby's shot once that's there. someone else's: framing's over */
    static void taken() {
        if (open) {
            open = false;
            CueCamera.hand(null);
            closedAt = Util.getMillis();
        } else if (holding > 0) holding = 30; // the server's shot blends in under the hand over 20 ticks
    }

    static void cancel() {
        if (!open) return;
        open = dragging = false;
        CueCamera.hand(null);
        closedAt = Util.getMillis();
        if (!Photo.busy()) Photo.look("none");
    }

    static void reset() {
        open = dragging = false;
        holding = 0;
        CueCamera.hand(null);
    }

    static void tick() {
        if (open) dirty = true; // Include world changes at game tick rate.
        if (holding > 0 && --holding == 0) {
            CueCamera.hand(null);
            closedAt = Util.getMillis();
            if (!Photo.busy()) Photo.look("none"); // the server took none (a countdown, too soon after the last): the look goes too
        }
    }

    /** how much of the menu shows: none while framing, back once it's over */
    static float ui() {
        long now = Util.getMillis();
        if (open || holding > 0) return 1 - Mth.clamp((now - openedAt) / 250f, 0, 1);
        return Mth.clamp((now - closedAt) / 300f, 0, 1);
    }

    private static double far() { return Config.FAR.get(); }

    /** the middle of everyone in the lobby, a little under their chests, as the lobby's camera aims (Director.aim) */
    private static @Nullable Vec3 middle(Minecraft mc) {
        if (mc.level == null) return null;
        Vec3 sum = Vec3.ZERO;
        List<AbstractClientPlayer> in = new ArrayList<>();
        subjects.clear();
        for (AbstractClientPlayer p : mc.level.players()) {
            if (p.isInvisible() || p == mc.player && !CueCamera.showSelf()) continue;
            sum = sum.add(p.position());
            in.add(p);
            subjects.add(p.getId());
        }
        if (in.isEmpty()) return null;
        Vec3 mid = sum.scale(1.0 / in.size());
        spread = 0;
        for (AbstractClientPlayer p : in) spread = Math.max(spread, p.position().subtract(mid).horizontalDistance());
        return mid.add(0, 0.85, 0);
    }

    private static void updateSubjects() {
        CueCamera.lensSubjects(pose() == Config.PhotoPose.CANDID ? java.util.Set.of() : subjects);
    }

    private static void updateLens(Minecraft mc) {
        if (dirty) {
            framed = pose(mc);
            CueCamera.hand(framed);
            dirty = false;
        }
    }

    /** the lens out there, looking at the middle; short of whatever solid is in between */
    private static CamPose pose(Minecraft mc) {
        Vec3 at = null, best = null;
        double reach = -1;
        // a hill or a wall behind them: the lens goes up over it (or a little round it), as far out as it was, rather than in
        // among their legs. nothing clear anywhere near: wherever it gets furthest out, short of the block
        for (int i = 0; at == null && i < SIDE_OFFSETS.length * PITCH_OFFSETS.length; i++) {
            float up = PITCH_OFFSETS[i % PITCH_OFFSETS.length], side = SIDE_OFFSETS[i / PITCH_OFFSETS.length];
            if (pitch + up > 80 || pitch + up < -10) continue;
            double p = Math.toRadians(pitch + up), y = Math.toRadians(yaw + side);
            Vec3 dir = new Vec3(Math.cos(p) * Math.cos(y), Math.sin(p), Math.cos(p) * Math.sin(y)), to = center.add(dir.scale(dist));
            // from their heads' height a block out: the middle of them may be in the slope they stand on, and every line from there hits at once
            Vec3 from = center.add(0, 0.7, 0).add(dir.scale(Math.min(1, dist)));
            //? if >=26.4 {
            /*HitResult hit = mc.level == null ? null : mc.level.clip(photoRay(from, to));
            *///?} else {
            HitResult hit = mc.level == null ? null : dev.spectronomy.livinglobby.Sight.clip(mc.level, from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE);
            //?}
            if (hit == null || hit.getType() == HitResult.Type.MISS) at = to;
            else if (hit.getLocation().distanceTo(center) > reach) {
                reach = hit.getLocation().distanceTo(center);
                best = hit.getLocation().subtract(dir.scale(0.3));
            }
        }
        return CamPose.of(at != null ? at : best, 0, 0).facing(center).withFov(fov);
    }

    //? if >=26.4 {
    /*// A single stalk must not kick the orbit up by 15 degrees. Continue tracing
    // through the whole grove so a wall behind it still stops the lens.
    static ClipContext photoRay(Vec3 from, Vec3 to) {
        return new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()) {
            @Override
            public net.minecraft.world.phys.shapes.VoxelShape getBlockShape(net.minecraft.world.level.block.state.BlockState state,
                    net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
                if (state.is(net.minecraft.world.level.block.Blocks.BAMBOO) || state.is(net.minecraft.world.level.block.Blocks.BAMBOO_SAPLING))
                    return net.minecraft.world.phys.shapes.Shapes.empty();
                return super.getBlockShape(state, level, pos);
            }
        };
    }
    *///?}

    // ---------------------------------------------------------------- drawing

    /** the viewfinder (corners and thirds), how to move it at the top, the looks and the shutter at the bottom */
    static void render(GuiGraphics g, Font font, int w, int h, int mx, int my) {
        if (!open) return;
        Minecraft mc = Minecraft.getInstance();
        updateLens(mc);
        float a = Mth.clamp((Util.getMillis() - openedAt) / 250f, 0, 1);
        if (a < 0.02f) return;
        int m = 14, l = 16;
        Photo.viewfinder(g, w, h, a);
        int third = Theme.color("thirds", a * 0.14f);
        for (int i = 1; i <= 2; i++) {
            g.fill(w * i / 3, m + l, w * i / 3 + 1, h - m - l, third);
            g.fill(m + l, h * i / 3, w - m - l, h * i / 3 + 1, third);
        }
        layChips(font, w, h);
        g.fillGradient(0, 0, w, 40, Theme.color("shade", a * 0.3f), Theme.color("shade", 0));
        g.fillGradient(0, chipsTop - 10, w, h, Theme.color("shade", 0), Theme.color("shade", a * 0.35f));
        Theme.centered(g, font, Component.translatable("livinglobby.framing.hint"), w / 2, m + 4, Theme.color("text", a * 0.85f));
        for (int i = 0; i < looks.size(); i++) {
            boolean over = hit(mx, my, chipX[i], chipY[i], chipW[i], 14);
            LobbyScreen.frame(g, font, "button", chipX[i], chipY[i], chipW[i], 14, Photo.name(looks.get(i)), null, a * (i == filter ? 1 : 0.7f), i == filter ? 1 : 0, over, true);
        }
        shutterW = 120;
        shutterX = w / 2 - shutterW / 2;
        shutterY = h - 44;
        LobbyScreen.frame(g, font, "start", shutterX, shutterY, shutterW, 20, Component.translatable("livinglobby.framing.take"), null, a, 0,
                hit(mx, my, shutterX, shutterY, shutterW, 20), true);
        // how they stand, left of the shutter: a click (or up and down) goes to the next
        Component p = poseName();
        poseW = font.width(p) + 12;
        poseX = shutterX - 6 - poseW;
        LobbyScreen.frame(g, font, "button", poseX, shutterY + 3, poseW, 14, p, null, a * 0.85f, 0, hit(mx, my, poseX, shutterY + 3, poseW, 14), true);
    }

    /** the looks' chips in rows over the shutter, each row centred, as many to a row as fit the screen */
    private static void layChips(Font font, int w, int h) {
        int n = looks.size(), room = w - 40, rows = 1, width = -4;
        for (int i = 0; i < n; i++) {
            chipW[i] = font.width(Photo.name(looks.get(i))) + 12;
            if (width > 0 && width + 4 + chipW[i] > room) {
                rows++;
                width = -4;
            }
            width += chipW[i] + 4;
        }
        chipsTop = h - 66 - (rows - 1) * 18;
        for (int i = 0, y = chipsTop; i < n; y += 18) { // one row a turn: how wide it is, then its chips
            int end = i, rw = -4;
            while (end < n && (end == i || rw + 4 + chipW[end] <= room)) rw += chipW[end++] + 4;
            for (int x = w / 2 - rw / 2; i < end; x += chipW[i++] + 4) {
                chipX[i] = x;
                chipY[i] = y;
            }
        }
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    // ---------------------------------------------------------------- input (LobbyScreen hands it everything while it's open)

    static boolean mouseClicked(double mx, double my, int button) {
        if (!open) return false;
        if (button == 1) cancel();
        if (button != 0) return true;
        for (int i = 0; i < chipX.length; i++)
            if (hit(mx, my, chipX[i], chipY[i], chipW[i], 14)) {
                pick(i);
                return true;
            }
        if (hit(mx, my, poseX, shutterY + 3, poseW, 14)) nextPose(1);
        else if (hit(mx, my, shutterX, shutterY, shutterW, 20)) take();
        else dragging = true;
        return true;
    }

    static boolean mouseReleased(int button) {
        if (!open) return false;
        if (button == 0) dragging = false;
        return true;
    }

    /** round them: left and right go round, up and down go over (dragging down takes the lens up) */
    static boolean mouseDragged(double dx, double dy) {
        if (!open) return false;
        if (dragging) {
            dirty = true;
            yaw += (float) dx * 0.5f;
            pitch = Mth.clamp(pitch + (float) dy * 0.4f, -10, 75);
        }
        return true;
    }

    static boolean mouseScrolled(double scroll) {
        if (!open) return false;
        dirty = true;
        dist = (float) Mth.clamp(dist * (1 - scroll * 0.12), NEAR, far());
        return true;
    }

    /** esc puts it away, enter or space takes it, left and right go through the looks */
    static boolean keyPressed(int key) {
        if (!open) return false;
        switch (key) {
            case InputConstants.KEY_ESCAPE -> cancel();
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> take();
            case InputConstants.KEY_UP, InputConstants.KEY_DOWN -> nextPose(key == InputConstants.KEY_UP ? -1 : 1);
            case InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT -> pick(Math.floorMod(filter + (key == InputConstants.KEY_LEFT ? -1 : 1), looks.size()));
            default -> {}
        }
        return true;
    }

    private static Component poseName() { return Component.literal("‹ ").append(pose().getTranslatedName()).append(" ›"); }

    private static Config.PhotoPose pose() { return pose != null ? pose : Config.PHOTO_POSE.get(); }

    private static void nextPose(int by) {
        Config.PhotoPose[] all = Config.PhotoPose.values();
        pose(all[Math.floorMod(pose().ordinal() + by, all.length)]);
        Theme.ui(Sounds.CLICK, 0.25f);
    }

    private static void pick(int i) {
        filter = i;
        Photo.look(looks.get(i));
        Theme.ui(Sounds.CLICK, 0.25f);
    }

    /** the shutter: the server shows everyone this lens and counts three (or says nothing: holding runs out) */
    private static void take() {
        updateLens(Minecraft.getInstance());
        CamPose p = framed;
        CueMessages.send(Messages.TAKE_PHOTO, new Messages.TakePhoto(looks.get(filter), java.util.Optional.of(new Messages.Lens(p.pos(), p.yaw(), p.pitch(), p.fov())), pose().key()));
        open = dragging = false;
        holding = 40;
    }

    // ---------------------------------------------------------------- the autotest

    /** turns the lens round them by this much, as a drag would */
    static void turn(float yawBy, float pitchBy) {
        dirty = true;
        yaw += yawBy;
        pitch = Mth.clamp(pitch + pitchBy, -10, 75);
    }

    /** where it goes round, how far, and at what angles (the autotest's log) */
    static String state() { return "center " + center + " dist " + dist + " yaw " + yaw + " pitch " + pitch + " spread " + spread; }

    /** how they'll stand in it (the autotest picks one) */
    static void pose(Config.PhotoPose p) { pose = p; if (open) updateSubjects(); }

    /** the middle of the shutter, and of a look's chip, on screen */
    static int[] shutter() { return new int[]{shutterX + shutterW / 2, shutterY + 10}; }

    static int[] chip(String look) {
        int i = Math.max(0, looks.indexOf(look));
        return new int[]{chipX[i] + chipW[i] / 2, chipY[i] + 7};
    }

    private Framing() {}
}
