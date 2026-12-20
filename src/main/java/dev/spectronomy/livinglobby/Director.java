package dev.spectronomy.livinglobby;

import com.mojang.logging.LogUtils;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.CueScene;
import dev.spectronomy.cuelib.api.Ease;
import dev.spectronomy.cuelib.api.Shot;
import dev.spectronomy.cuelib.api.Transition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * the lobby's camera: slow shots that always keep the group in the picture, most of them from above at an angle (the
 * way Project Zomboid looks at its world), not much further off than the group needs; now and then one steps back to
 * show where they stand. each shot is tried a few ways, and it plays only from where nothing is in front of anyone the
 * whole way (grass and leaves included), with room round the lens. only when there's no such place at all does it take
 * the one that sees the most, and the see-through clears the rest. a skit gets the camera on the two in it (focus).
 * one shot after another, with a fade between
 */
final class Director {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int FADE = 30;
    private static final double NEAR = 3.2;
    private static final double SEEN = 0.8; // a welcome or a two-shot that sees less of them than this isn't worth cutting to
    private static final int TRIES = 7; // goes at each kind of shot
    // the see-through's lines of sight (client/SeeThrough) from the hips up: a clear shot leaves it nothing to do. grass at the feet doesn't count
    private static final double[] BODY = {0.9, 1.35, 1.67};
    private static final double SHOULDERS = 1.12, BESIDE = 0.27;
    private static final int LINES = BODY.length + 2;
    private static final double[] TOP = {0, 2.3}; // feet to over the head
    private final CueScene scene;
    private final Layout layout;
    private final ServerLevel level;
    private final RandomSource random = RandomSource.create();
    private final Map<String, Supplier<Take>> kinds = new LinkedHashMap<>();
    private int ticks, nextAt;
    private @Nullable String last;

    /** a shot, the lens's way along it, whether there's room round the lens, what kind it is and how much of everyone it sees (1: all) */
    private record Take(Shot shot, List<CamPose> path, boolean roomy, String what, double seen) {
        /** for the log */
        String label() { return what + (seen < 1 ? " (" + Math.round(seen * 100) + "% seen)" : "") + (roomy ? "" : " (tight)"); }
    }

    Director(CueScene scene, Layout layout) {
        this.scene = scene;
        this.layout = layout;
        this.level = scene.level();
        kinds.put("overview", () -> overview(60, 32, 48));
        kinds.put("orbit", this::orbit);
        kinds.put("drift", this::drift);
        kinds.put("push", this::push);
        kinds.put("crane", this::crane);
        kinds.put("pass-by", this::passBy);
        kinds.put("close-up", this::closeUp);
        kinds.put("pull-back", this::pullBack);
        kinds.put("wide", this::wide);
    }

    // the host's settings (Config), read as each shot is made. the lens is the lobby's own: the same framing whatever
    // the player's fov. the group never gets further off than far (the wide shot and the end of the pull-back: widest)
    private static float fov() { return Config.FOV.get(); }

    private static double tanV() { return Math.tan(Math.toRadians(fov() / 2)); }

    private static double tanH() { return tanV() * 16 / 9; } // on a 16:9 screen

    private static double far() { return Config.FAR.get(); }

    private static double widest() { return far() + 2; }

    /** a shot's length at the host's pace */
    private static int len(int ticks) { return Math.round(ticks * Config.PACE.get() / 100f); }

    /** the first shot: from above, while the first player is still loading in */
    void begin() {
        Take t = pick("overview", kinds.get("overview"), TRIES * 2, 1);
        if (t != null) last = "overview";
        show(t != null ? t.shot : still(), Transition.CUT, t != null ? t.label() : "still", 0);
    }

    void tick() { if (++ticks >= nextAt) next(); }

    /**
     * whoever just came in, with the one nearest them (Skits has that one wave hello): close, but both whole and with
     * room for their balloons, even when one stands a block higher. alone: up close on them
     */
    void welcome(ServerPlayer p) {
        String place = scene.placeOf(p);
        if (place == null) return;
        Vec3 at = scene.placePos(place);
        Vec3 near = cast().stream().filter(o -> !o.equals(place)).map(scene::placePos).min(Comparator.comparingDouble(at::distanceToSqr)).orElse(null);
        Take t = pick("welcome " + p.getGameProfile().getName(), () -> near == null ? face(place, 20, 4.2, 3.0, 130) : twoShot(at, near, 130), TRIES * 2, 1 - SEEN);
        if (t != null) show(t.shot, Transition.fade(24), t.label(), 0);
    }

    /**
     * the two in a skit (or the one, b null) side on, close enough to see what they do, held for ticks. stays on the
     * shot it had when there's no clear view of them
     */
    void focus(Vec3 a, @Nullable Vec3 b, int ticks) {
        Take t = pick(b == null ? "on one" : "two-shot", () -> twoShot(a, b, ticks + 40), TRIES * 2, 1 - SEEN);
        if (t != null) show(t.shot, Transition.fade(16), t.label(), ticks + 30);
    }

    /** the start's three seconds: in on everyone from the front, and held there till the game takes the view back */
    void countdown(int ticks) {
        Take t = pick("countdown", () -> {
            Vec3 g = group();
            float a = layout.yaw() + rnd(-20, 20);
            double d = fit(a, 9, g, 0.8, 0.6);
            CamPose from = around(g, a, 15, d + 2.5), to = around(g, a, 9, d);
            return take(Shot.move(from, to, ticks + 20, Ease.SMOOTH).lookingAt(aim(g)), line(from, to));
        }, TRIES * 2, 1);
        show(t != null ? t.shot : still(), Transition.blend(16), t != null ? t.label() : "countdown", ticks + 100);
    }

    /** the group photo: still, from the front half, a little above their eyes, everyone whole. or as whoever takes it framed it, if that's not far off */
    void photo(int ticks, @Nullable CamPose framed) {
        if (framed != null && framed.pos().distanceTo(group()) <= far() + 4) {
            show(Shot.still(framed), Transition.blend(20), "photo, framed", ticks);
            return;
        }
        Take t = pick("photo", () -> {
            Vec3 g = group();
            float a = layout.yaw() + rnd(-40, 40), pitch = rnd(6, 18);
            CamPose c = around(g, a, pitch, fit(a, pitch, g, 0.78, 0.6)).facing(aim(g));
            return take(Shot.still(c), List.of(c));
        }, TRIES * 3, 1);
        show(t != null ? t.shot : still(), Transition.blend(20), t != null ? t.label() : "photo", ticks);
    }

    /** this kind now, clear or not, if it has a shot at all (the autotest's look at each kind) */
    boolean play(String kind) {
        Supplier<Take> k = kinds.get(kind);
        Take t = k == null ? null : pick(kind, k, TRIES, 1);
        if (t == null) return false;
        last = kind;
        show(t.shot, Transition.CUT, t.label(), 0);
        return true;
    }

    /** shots of its own again soon, after a photo or a countdown called off */
    void resume() { nextAt = ticks + 30; }

    /**
     * the next shot: the first kind, in a random order, that has one with nothing in the way. none: from higher up and
     * any side. still none: the one that sees the most of them, and the see-through does the rest
     */
    private void next() {
        List<String> order = new ArrayList<>();
        for (String k : kinds.keySet()) if (Config.SHOTS.get(k).get()) order.add(k); // the kinds the host lets it take
        if (order.isEmpty()) order.add("overview");
        if (order.size() > 1) order.remove(last); // never the same kind twice running
        Collections.shuffle(order, new java.util.Random(random.nextLong()));
        List<Take> tried = new ArrayList<>();
        Take t = null;
        for (int i = 0; i < order.size() && t == null; i++) t = clear(order.get(i), kinds.get(order.get(i)), TRIES, tried);
        if (t == null) t = clear("from above", () -> overview(180, 30, 70), TRIES * 2, tried);
        if (t == null) t = leastHidden(tried, 1);
        if (t == null) {
            show(still(), Transition.fade(FADE), "still", 0); // a cave: the lens fits nowhere, so the front view holds
            return;
        }
        last = t.what;
        show(t.shot, Transition.fade(FADE), t.label(), 0);
    }

    /** at least hold ticks, else as long as the shot moves (and 10 seconds at the least) */
    private void show(Shot s, Transition t, String what, int hold) {
        scene.show(s, t);
        nextAt = ticks + (hold > 0 ? hold : Math.max(s.ticks(), len(200)) - FADE / 2); // the fade out runs over the shot's last ticks
        if (Platform.dev()) LOG.info("[livinglobby] camera: {}", what); // in dev only, it's chatty
    }

    /** a shot of one kind: one with nothing in the way if there is, else the one that sees the most of them (no more than most hidden) */
    private @Nullable Take pick(String what, Supplier<Take> kind, int tries, double most) {
        List<Take> tried = new ArrayList<>();
        Take t = clear(what, kind, tries, tried);
        return t != null ? t : leastHidden(tried, most);
    }

    /**
     * up to tries goes at a kind of shot (each picks its angle at random), for one with nothing in the way all along it:
     * nobody hidden from the hips up, and room round the lens. the rest go in tried, for when there's none
     */
    private @Nullable Take clear(String what, Supplier<Take> kind, int tries, List<Take> tried) {
        for (int i = 0; i < tries; i++) {
            Take t = kind.get();
            if (t == null) continue;
            t = new Take(t.shot, t.path, t.roomy, what, 1);
            if (t.roomy && hidden(t.path, 0) == 0) return t;
            tried.add(t);
        }
        return null;
    }

    /**
     * of tried, the one with the least of everyone hidden (and no more than most of it), or null. one with room round
     * the lens first: what's in front of people the see-through clears, what's right by the lens it can't. a shot that
     * may be left out (most under 1: a welcome, a two-shot) never takes a tight lens, the shot already on beats it
     */
    private @Nullable Take leastHidden(List<Take> tried, double most) {
        int people = positions().size();
        for (boolean roomy : most < 1 ? new boolean[] {true} : new boolean[] {true, false}) {
            Take best = null;
            double least = most;
            for (Take t : tried) {
                if (t.roomy != roomy) continue;
                int all = t.path.size() * people * LINES, allowed = (int) Math.ceil(all * least) - 1; // it has to beat the best so far
                if (allowed < 0) continue;
                int hidden = hidden(t.path, allowed);
                if (hidden > allowed) continue;
                least = (double) hidden / all;
                best = new Take(t.shot, t.path, t.roomy, t.what, 1 - least);
            }
            if (best != null) return best;
        }
        return null;
    }

    private Shot still() { return Shot.still(scene.cameraPose("main").withFov(fov())); }

    // ---------------------------------------------------------------- the kinds of shot

    /** from above at an angle (up to spread degrees off their front), turning slowly round them: the whole group, the ground around them */
    private @Nullable Take overview(float spread, float low, float high) {
        Vec3 g = group(), at = aim(g, 0.4);
        float a = layout.yaw() + rnd(-spread, spread), sweep = sign() * rnd(14, 24), pitch = rnd(low, high);
        double d = Math.min(far(), Math.max(5, fit(a, pitch, g, 0.8, 0.6)) + rnd(0, 2.5f));
        List<CamPose> path = new ArrayList<>();
        for (int i = 0; i <= 6; i++) path.add(around(g, a + sweep * i / 6, pitch, d));
        return take(Shot.path(path, len(360), Ease.LINEAR).lookingAt(at), path);
    }

    /** round them on an arc nearer their height, from the front half, where the faces are */
    private @Nullable Take orbit() {
        Vec3 g = group(), at = aim(g, 0.3);
        float a = layout.yaw() + rnd(-55, 55), sweep = sign() * rnd(28, 44), pitch = rnd(10, 22);
        double d = Math.min(far(), fit(a, pitch, g, 0.75, 0.6) + rnd(0.6f, 2.2f));
        List<CamPose> path = new ArrayList<>();
        for (int i = 0; i <= 8; i++) path.add(around(g, a + sweep * i / 8, pitch, d));
        return take(Shot.path(path, len(340), Ease.LINEAR).lookingAt(at), path);
    }

    /** sideways past the front of the group, a little above them, so they slide against what's behind */
    private @Nullable Take drift() {
        Vec3 g = group(), at = aim(g, 0.3);
        float a = layout.yaw() + rnd(-30, 30), pitch = rnd(18, 30);
        double d = Math.min(far(), fit(a, pitch, g, 0.7, 0.6) + rnd(0, 1.5f));
        Vec3 side = Layout.forward(a + 90).scale(sign() * Math.min(2.5, d * 0.3));
        CamPose c = around(g, a, pitch, d);
        CamPose from = c.moved(side.reverse()).facing(at), to = c.moved(side).facing(at);
        return take(Shot.move(from, to, len(340), Ease.SMOOTH).lookingAt(at), line(from, to));
    }

    /** in on the group from the front, slowly */
    private @Nullable Take push() {
        Vec3 g = group();
        float a = layout.yaw() + rnd(-35, 35);
        double d = fit(a, 10, g, 0.8, 0.6);
        CamPose from = around(g, a, 14, d + rnd(3, 5)), to = around(g, a, 8, d);
        return take(Shot.move(from, to, len(320), Ease.SMOOTH).lookingAt(aim(g)), line(from, to));
    }

    /** the other way: out from close on the group to more of where they stand, rising a little and turning a few degrees */
    private @Nullable Take pullBack() {
        Vec3 g = group();
        float a = layout.yaw() + rnd(-40, 40);
        double d = fit(a, 10, g, 0.8, 0.6);
        CamPose from = around(g, a, 8, d), to = around(g, a + sign() * rnd(4, 10), rnd(16, 24), Math.min(widest(), d + rnd(3, 5)));
        return take(Shot.move(from, to, len(340), Ease.SMOOTH).lookingAt(aim(g)), line(from, to));
    }

    /** from down at their knees up over their heads */
    private @Nullable Take crane() {
        Vec3 g = group();
        float a = layout.yaw() + rnd(-40, 40);
        double d = fit(a, 20, g, 0.75, 0.6);
        CamPose from = around(g, a, -4, d), to = around(g, a + sign() * 12, 42, Math.min(far(), d + rnd(1.5f, 3)));
        return take(Shot.move(from, to, len(320), Ease.SMOOTH).lookingAt(aim(g)), line(from, to));
    }

    /** further off than the rest, so the place around them is in the picture too, drifting slowly sideways */
    private @Nullable Take wide() {
        Vec3 g = group(), at = aim(g, 0.5);
        float a = layout.yaw() + rnd(-50, 50), pitch = rnd(14, 28);
        double d = Math.min(widest(), fit(a, pitch, g, 0.5, 0.4) + 2);
        Vec3 side = Layout.forward(a + 90).scale(sign() * Math.min(3, d * 0.2));
        CamPose c = around(g, a, pitch, d);
        CamPose from = c.moved(side.reverse()).facing(at), to = c.moved(side).facing(at);
        return take(Shot.move(from, to, len(360), Ease.SMOOTH).lookingAt(at), line(from, to));
    }

    /** right past someone's face, close, with the rest of them behind */
    private @Nullable Take passBy() {
        List<String> cast = cast();
        if (cast.isEmpty()) return null;
        String place = cast.get(random.nextInt(cast.size()));
        Vec3 eye = scene.placePos(place).add(0, 1.55, 0), g = group();
        float yaw = scene.def().places().get(place).yaw();
        Vec3 front = Layout.forward(yaw).scale(rnd(1.5f, 2.1f)), side = Layout.forward(yaw + 90).scale(sign() * 1.9);
        Vec3 look = eye.lerp(g, 0.45);
        CamPose from = CamPose.of(eye.add(front).subtract(side).add(0, 0.15, 0), 0, 0).facing(look).withFov(fov()),
                to = CamPose.of(eye.add(front).add(side).add(0, 0.05, 0), 0, 0).facing(look).withFov(fov());
        return take(Shot.move(from, to, len(200), Ease.SMOOTH).lookingAt(look), line(from, to));
    }

    /** one of them up close */
    private @Nullable Take closeUp() {
        List<String> cast = cast();
        if (cast.isEmpty()) return null;
        return face(cast.get(random.nextInt(cast.size())), rnd(-25, 25), 3.4, 2.4, len(220));
    }

    /** towards someone's face, from somewhat to the side (turn), from one distance to another */
    private @Nullable Take face(String place, float turn, double far, double near, int ticks) {
        Vec3 eye = scene.placePos(place).add(0, 1.55, 0);
        float a = scene.def().places().get(place).yaw() + turn + rnd(-5, 5);
        CamPose from = around(eye, a, 4, far), to = around(eye, a, 1, near);
        int id = scene.actorId(place);
        Shot s = Shot.move(from, to, ticks, Ease.SMOOTH);
        return take(id >= 0 ? new Shot(s.points(), s.ticks(), s.ease(), false, new Shot.Target(id, Vec3.ZERO), -1, 0) : s.lookingAt(eye),
                line(from, to));
    }

    /** side on to the two of them (or in front of the one), a little above their eyes, easing in */
    private @Nullable Take twoShot(Vec3 a, @Nullable Vec3 b, int ticks) {
        Vec3 front = Layout.forward(layout.yaw());
        // square on to the line between them, on the side the group faces; one alone: straight in front
        Vec3 across = b == null ? Vec3.ZERO : new Vec3(b.z - a.z, 0, a.x - b.x).normalize();
        if (across.lengthSqr() < 0.5) across = front;
        if (across.dot(front) < 0) across = across.reverse();
        float yaw = (float) (Mth.atan2(across.z, across.x) * Mth.RAD_TO_DEG) - 90 + rnd(-20, 20), pitch = rnd(8, 16);
        // far enough for both side by side, and for the lower one's feet to the balloon over the higher one's head
        double gap = b == null ? 0 : a.distanceTo(b);
        double low = b == null ? a.y : Math.min(a.y, b.y), high = (b == null ? a.y : Math.max(a.y, b.y)) + 2.3;
        double d = Math.max(2.4, Math.min(6, Math.max(gap / (2 * tanH() * 0.6) + 1.8, (high - low) / (2 * tanV() * 0.66))));
        // and a little over the middle of the picture, in the room between the buttons at the top and the start button
        Vec3 flat = b == null ? a : a.lerp(b, 0.5), mid = new Vec3(flat.x, (low + high) / 2 - 0.05 * 2 * tanV() * d, flat.z);
        CamPose from = around(mid, yaw, pitch, d + 0.8), to = around(mid, yaw, pitch - 2, d);
        return take(Shot.move(from, to, ticks, Ease.SMOOTH).lookingAt(mid), line(from, to));
    }

    // ---------------------------------------------------------------- geometry and checks

    /** the shot if the lens stays in open air at every point of path, else null (what it sees is looked at after) */
    private @Nullable Take take(Shot shot, List<CamPose> path) {
        Vec3 before = null;
        for (CamPose c : path) {
            if (!open(level, c.pos()) || before != null && blocked(before, c.pos())) return null;
            before = c.pos();
        }
        return new Take(shot, path, roomy(path), "", 1);
    }

    /**
     * how many of the lines of sight to everyone in front of the lens are blocked along the path, grass and leaves
     * included. it stops counting past allowed: most tries in a forest stop at the first
     */
    private int hidden(List<CamPose> path, int allowed) {
        int hidden = 0;
        List<Vec3> people = positions();
        for (CamPose c : path)
            for (Vec3 f : people) {
                Vec3 eye = c.pos(), side = new Vec3(eye.z - f.z, 0, f.x - eye.x).normalize().scale(BESIDE);
                if (f.subtract(eye).dot(Vec3.directionFromRotation(c.pitch(), c.yaw())) < 0) continue; // behind the lens: out of the picture
                for (int i = 0; i < LINES; i++) {
                    Vec3 to = i < BODY.length ? f.add(0, BODY[i], 0) : f.add(i == BODY.length ? side : side.reverse()).add(0, SHOULDERS, 0);
                    if (dev.spectronomy.livinglobby.Sight.clip(level, eye, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE).getType() != HitResult.Type.MISS
                            && ++hidden > allowed) return hidden;
                }
            }
        return hidden;
    }

    /**
     * how far back the camera has to be, looking at g from yaw a and pitch down, for everyone to fit from head to feet:
     * width and height are how much of the screen they may fill. NEAR to far
     */
    private double fit(float a, float pitch, Vec3 g, double width, double height) {
        Vec3 f = around(g, a, pitch, 1).pos().subtract(g).reverse().normalize(); // where the lens looks
        Vec3 right = f.cross(new Vec3(0, 1, 0)).normalize(), up = right.cross(f);
        double d = NEAR;
        for (Vec3 feet : positions())
            for (double y : TOP) { // the top: over the head, where the balloons go
                Vec3 r = feet.add(0, y, 0).subtract(g);
                double z = r.dot(f);
                d = Math.max(d, Math.max(Math.abs(r.dot(right)) / (tanH() * width), Math.abs(r.dot(up)) / (tanV() * height)) - z);
            }
        return Math.min(far(), d);
    }

    /** the lens dist blocks from center, out that way (yaw a) and up at pitch degrees, looking at it */
    private static CamPose around(Vec3 center, float a, float pitch, double dist) {
        double h = Math.cos(Math.toRadians(pitch)) * dist, up = Math.sin(Math.toRadians(pitch)) * dist;
        return CamPose.of(center.add(Layout.forward(a).scale(h)).add(0, up, 0), 0, 0).facing(center).withFov(fov());
    }

    /** where to point the lens: a little under their middle, so they sit above the start button */
    private static Vec3 aim(Vec3 g) { return g.add(0, -0.25, 0); }

    /** the same, up to off blocks to one side or the other: not every shot dead centre on them */
    private Vec3 aim(Vec3 g, double off) {
        float a = rnd(0, 360);
        return aim(g).add(Layout.forward(a).scale(off * random.nextDouble()));
    }

    /** a straight move, a few points along it */
    private static List<CamPose> line(CamPose from, CamPose to) {
        List<CamPose> path = new ArrayList<>();
        for (int i = 0; i <= 5; i++) path.add(CamPose.lerp(from, to, i / 5f, fov()));
        return path;
    }

    /** the places with someone at them, a player or a mannequin */
    private List<String> cast() {
        List<String> cast = new ArrayList<>();
        for (String place : scene.def().places().keySet()) if (scene.actorId(place) >= 0) cast.add(place);
        return cast;
    }

    /** everyone's feet (the layout's middle while nobody is in yet) */
    private List<Vec3> positions() {
        List<Vec3> out = new ArrayList<>();
        for (String place : cast()) out.add(scene.placePos(place));
        if (out.isEmpty()) out.add(layout.center());
        return out;
    }

    /** the middle of everyone, at chest height */
    private Vec3 group() {
        Vec3 sum = Vec3.ZERO;
        List<Vec3> ps = positions();
        for (Vec3 p : ps) sum = sum.add(p);
        return sum.scale(1.0 / ps.size()).add(0, 1.1, 0);
    }

    private float rnd(float from, float to) { return from + random.nextFloat() * (to - from); }

    private int sign() { return random.nextBoolean() ? 1 : -1; }

    /** whether a lens at eye sees someone standing at feet from the hips up (the middle lines), grass and leaves counting: Layout's look round a spot */
    static boolean sees(ServerLevel level, Vec3 eye, Vec3 feet) {
        for (double y : BODY)
            if (dev.spectronomy.livinglobby.Sight.clip(level, eye, feet.add(0, y, 0), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE).getType() != HitResult.Type.MISS)
                return false;
        return true;
    }

    /** the lens in air, with a little room all round, so no half block fills the picture */
    static boolean open(ServerLevel level, Vec3 p) {
        if (!level.getBlockState(BlockPos.containing(p)).isAir()) return false;
        for (Direction d : Direction.values()) {
            BlockPos b = BlockPos.containing(p.add(d.getStepX() * 0.3, d.getStepY() * 0.3, d.getStepZ() * 0.3));
            BlockState s = level.getBlockState(b);
            if (!s.getCollisionShape(level, b).isEmpty() || !s.getFluidState().isEmpty()) return false;
        }
        return true;
    }

    /** more room round the lens, to the sides and above, all along the shot: no trunk or leaves right by it, filling half the picture */
    private boolean roomy(List<CamPose> path) {
        for (CamPose c : path) {
            if (solid(c.pos().add(0, 0.8, 0))) return false;
            for (int i = 0; i < 8; i++)
                if (solid(c.pos().add(Math.cos(i * Math.PI / 4) * 0.8, 0, Math.sin(i * Math.PI / 4) * 0.8))) return false;
        }
        return true;
    }

    private boolean solid(Vec3 p) {
        BlockPos b = BlockPos.containing(p);
        return !level.getBlockState(b).getCollisionShape(level, b).isEmpty();
    }

    /** leaves count, water too: a lens going through them looks broken */
    private boolean blocked(Vec3 a, Vec3 b) {
        return dev.spectronomy.livinglobby.Sight.clip(level, a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.ANY).getType() != HitResult.Type.MISS;
    }
}
