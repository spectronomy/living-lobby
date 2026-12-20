package dev.spectronomy.livinglobby;

import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.CueException;
import dev.spectronomy.cuelib.api.SceneDef;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * where everyone stands: side by side on a gentle arc near the world spawn, all turned to one point in front of them, on
 * the side the camera sees them best from. of the places around the spawn, above all the one the camera sees clearly
 * (nothing in front of them from wherever it stands in front), then with room for the most, under open sky. nothing
 * gets built: a spot goes only where a player can really stand. yaw is the way the group faces; open, how much of the
 * camera's room in front sees the middle one (0 to 1)
 */
record Layout(BlockPos origin, float yaw, List<Spot> spots, double open) {
    record Spot(Vec3 feet, float yaw) {}

    static final int MAX = 8;          // a lan game takes 8 players
    static final double RADIUS = 4.5;  // of the arc, around the point everyone faces
    static final double SPACING = 1.3; // between neighbours: shoulder to shoulder, nobody touching
    // where the lobby's camera may stand to look at someone: every 30 degrees round them, at two heights, about as far
    // off as it usually is (Director). it works the group's front half, two of those ways to either side of straight on
    private static final int WAYS = 12, FRONT = 2;
    private static final float[] PITCHES = {15, 35};
    private static final double LENS = 7;
    private static final double OPEN = 8; // a spot the camera sees from everywhere in front weighs as much as room for 8 more
    // the host picks from a few places (Lobby.place): this many at most, each this far from the others, none much worse
    // than the best (by what seeing them clearly from everywhere weighs)
    static final int PLACES = 5;
    private static final int APART = 12;

    /**
     * the best few lobbies near this spawn, best first (score; a little nearer beats a little better), each APART blocks
     * from the ones before it. never empty. loads the chunks around it if they aren't
     */
    static List<Layout> places(ServerLevel level, BlockPos spawn) {
        record Found(Layout layout, double score) {}
        List<Found> all = new ArrayList<>();
        int search = Config.SEARCH.get(); // how far from the spawn the lobby may move for room, sky and a view
        for (int dx = -search; dx <= search; dx += 2)
            for (int dz = -search; dz <= search; dz += 2) {
                if (dx * dx + dz * dz > search * search) continue;
                BlockPos c = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.offset(dx, 0, dz));
                if (!standable(level, c)) continue;
                Layout l = at(level, c);
                all.add(new Found(l, l.score(level) - Math.sqrt(dx * dx + dz * dz) / 8)); // 8 blocks further weigh one spot
            }
        all.sort(Comparator.comparingDouble(Found::score).reversed()); // stable: of equals, the first found, as it always was
        List<Layout> out = new ArrayList<>();
        for (Found f : all) {
            if (out.size() >= PLACES || f.score < all.get(0).score - OPEN) break;
            if (out.stream().noneMatch(o -> o.origin.distSqr(f.layout.origin) < APART * APART)) out.add(f.layout);
        }
        if (!out.isEmpty()) return out;
        BlockPos c = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn); // all water or rock: on top then
        return List.of(new Layout(c, 0, List.of(new Spot(Vec3.atBottomCenterOf(c), 0)), 0));
    }

    /** the group around c, facing the way the camera sees the middle one best from (of those, the one with the most view) */
    private static Layout at(ServerLevel level, BlockPos c) {
        Vec3 center = Vec3.atBottomCenterOf(c), eye = center.add(0, 1.6, 0);
        boolean[] seen = ring(level, center);
        float yaw = 0;
        int most = -1;
        double view = -1;
        for (int k = 0; k < WAYS; k++) {
            int n = 0;
            for (int i = k - FRONT; i <= k + FRONT; i++)
                for (int j = 0; j < PITCHES.length; j++) if (seen[Math.floorMod(i, WAYS) * PITCHES.length + j]) n++;
            if (n < most) continue;
            double v = view(level, eye, k * 360f / WAYS);
            if (n > most || v > view + 0.5) {
                most = n;
                view = v;
                yaw = k * 360f / WAYS;
            }
        }
        Vec3 focus = center.add(forward(yaw).scale(RADIUS));
        List<Spot> spots = new ArrayList<>();
        // the front row 0, +1, -1, +2, -2... steps from the middle; a second row behind, in the gaps, if the first is short
        for (int row = 0; row < 2 && spots.size() < MAX; row++) {
            double r = RADIUS + row * SPACING, step = SPACING / r * Mth.RAD_TO_DEG;
            for (int i = 0; spots.size() < MAX; i++) {
                double n = row == 0 ? (i + 1) / 2 * (i % 2 == 1 ? 1 : -1) : (i / 2 + 0.5) * (i % 2 == 0 ? 1 : -1);
                if (Math.abs(n * step) > 75) break; // further round would put them beside the camera
                Vec3 at = focus.add(forward((float) (yaw + 180 + n * step)).scale(r));
                BlockPos feet = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at));
                if (Math.abs(feet.getY() - c.getY()) > 2 || !standable(level, feet)) continue; // a drop, a tree, water
                Vec3 pos = new Vec3(at.x, feet.getY(), at.z);
                spots.add(new Spot(pos, facing(pos, focus)));
            }
        }
        if (spots.isEmpty()) spots.add(new Spot(center, yaw)); // nowhere good: the middle it is
        return new Layout(c, yaw, spots, most / (double) ((2 * FRONT + 1) * PITCHES.length));
    }

    /** from each of the camera's places round someone standing at feet: whether it's in the open and sees them from the hips up */
    private static boolean[] ring(ServerLevel level, Vec3 feet) {
        boolean[] seen = new boolean[WAYS * PITCHES.length];
        Vec3 chest = feet.add(0, 1.1, 0);
        for (int i = 0; i < WAYS; i++)
            for (int j = 0; j < PITCHES.length; j++) {
                double pitch = Math.toRadians(PITCHES[j]);
                Vec3 lens = chest.add(forward(i * 360f / WAYS).scale(Math.cos(pitch) * LENS)).add(0, Math.sin(pitch) * LENS, 0);
                seen[i * PITCHES.length + j] = Director.open(level, lens) && Director.sees(level, lens, feet);
            }
        return seen;
    }

    /** the scene: a spot per player, each looking around now and then (Skits.idle), and a camera in front */
    SceneDef def(ResourceLocation id) throws CueException {
        Vec3 base = Vec3.atLowerCornerOf(origin);
        SceneDef.Builder b = SceneDef.builder(id);
        for (int i = 0; i < spots.size(); i++) {
            Spot s = spots.get(i);
            b.place(new SceneDef.Place(String.valueOf(i + 1), s.feet.subtract(base), s.yaw, 0, false, Skits.idle(), null));
        }
        Vec3 eyes = center().add(0, 1.5, 0);
        b.camera("main", CamPose.of(eyes.add(forward(yaw).scale(7)).subtract(base), 0, 0).facing(eyes.subtract(base)));
        return b.build();
    }

    /** the places' names from one end of the arc to the other (the spots go out from the middle, both ways in turn) */
    List<String> arc() {
        Vec3 side = forward(yaw + 90);
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < spots.size(); i++) order.add(i);
        order.sort(Comparator.comparingDouble(i -> spots.get(i).feet.subtract(center()).dot(side)));
        return order.stream().map(i -> String.valueOf(i + 1)).toList();
    }

    /** the middle of the group, on the ground */
    Vec3 center() { return Vec3.atBottomCenterOf(origin); }

    /** a level direction: yaw 0 is south, 90 west, like an entity's */
    static Vec3 forward(float yaw) { return Vec3.directionFromRotation(0, yaw); }

    static float facing(Vec3 from, Vec3 to) { return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90; }

    /** the camera seeing them clearly, most; then a point a spot, another for each under open sky (no leaves overhead either, it's dark under them), a little for the view */
    private double score(ServerLevel level) {
        double s = OPEN * open + spots.size() + view(level, center().add(0, 1.6, 0), yaw) / 24;
        for (Spot p : spots)
            if (level.getHeight(Heightmap.Types.WORLD_SURFACE, Mth.floor(p.feet.x), Mth.floor(p.feet.z)) <= p.feet.y + 2) s++; // grass is fine
        return s;
    }

    /** solid ground under the feet (not leaves, not magma) and two blocks of room that won't hurt once the game starts */
    static boolean standable(ServerLevel level, BlockPos feet) {
        BlockPos under = feet.below();
        BlockState floor = level.getBlockState(under);
        return floor.isValidSpawn(level, under, EntityType.PLAYER) && floor.getFluidState().isEmpty()
                && room(level, feet) && room(level, feet.above());
    }

    private static boolean room(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty() && !s.is(BlockTags.FIRE)
                && !s.is(Blocks.SWEET_BERRY_BUSH) && !s.is(Blocks.POWDER_SNOW) && !s.is(Blocks.COBWEB);
    }

    /** how much one sees that way: rays at eye height and higher, a little to each side, as far as 24 blocks */
    private static double view(ServerLevel level, Vec3 eye, float yaw) {
        double view = 0;
        for (float side = -20; side <= 20; side += 20)
            for (double up = 0; up <= 3; up += 3)
                view += sight(level, eye.add(0, up, 0), forward(yaw + side), 24);
        return view;
    }

    /** how far one can see from there that way, up to max. water doesn't block the view */
    static double sight(ServerLevel level, Vec3 from, Vec3 dir, double max) {
        HitResult hit = dev.spectronomy.livinglobby.Sight.clip(level, from, from.add(dir.scale(max)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE);
        return hit.getType() == HitResult.Type.MISS ? max : hit.getLocation().distanceTo(from);
    }
}
