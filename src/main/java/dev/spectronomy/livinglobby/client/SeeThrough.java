package dev.spectronomy.livinglobby.client;

import dev.spectronomy.livinglobby.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.cuelib.client.SceneView;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
//? if <1.21.11 {
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
//?} else {
/*import net.minecraft.client.renderer.rendertype.RenderType;
//? if >=26 {
import net.minecraft.client.resources.model.geometry.BakedQuad;
//?} else
import net.minecraft.client.renderer.block.model.BakedQuad;
*///?}
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * while the lobby's camera runs, whatever stands between it and the people in the lobby goes see-through, the way it
 * would look with the camera inside it: what's right in the way all but gone, the blocks round it less and less the
 * further they are from the line of sight, a soft hole rather than a block gone missing. blocks drop out of the world's
 * mesh and are drawn as ghosts instead, fading out and back in slowly, the fade's corners rounded off; where one is
 * left out, the mesh finds the light it would have as air, so what it leaves showing isn't black. other mobs in the
 * way aren't drawn at all. a few lines of sight per person, every other tick; a thing stays out a second after it
 * stops being in the way, so a moving camera doesn't make it flicker. the chunk meshers (vanilla's and sodium's) and
 * entity culling's raytracer, all on threads of their own, read one immutable snapshot (hidden(x, y, z), light(x, y,
 * z)); the rest is the render thread's
 */
public final class SeeThrough {
    private static float core = 0.25f; // how much of a block right in the way is still drawn (Config)
    private static final int IN = 10, OUT = 16; // ticks on a straight ramp: from solid to the core, and back
    private static final int SETTLE = 2; // ticks a block out of the mesh is drawn solid, while the mesh catches up: no flash of it half gone
    private static final float ROUND = 0.35f; // each tick, what's drawn closes this much of the way to the ramp: its corners rounded off
    private static final float EDGE = 0.86f; // a block round the way that would be drawn more than this stays as it is
    private static final double CLEAR = 0.55, RING = 2.8; // from a blocked line of sight: as clear as the core up to CLEAR, solid at RING
    private static final int AROUND = 2; // blocks round each one in the way that may thin out with it
    private static final int EVERY = 2, LINGER = 20; // ticks
    static final double[] UP = {0.2, 0.5, 0.75, 0.93}; // where the lines of sight end on a body, of its height
    private static final Direction[] FACES = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    // entityTranslucentCull without the depth: whatever stands behind a ghost and gets drawn after it (some mods and
    // shader packs draw people late) still shows through. the quads go up sorted, far ones first
    //? if <1.21 {
    /*private static final RenderType TYPE = LegacyGhostType.ghost();*/
    //?} else if <1.21.11 {
    private static final RenderType TYPE = RenderType.create("livinglobby_ghost", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(true));
    //?} else
    /*private static final RenderType TYPE = net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS); // 26.x blends translucency order-independently*/

    private static final Long2ObjectOpenHashMap<Ghost> GHOSTS = new Long2ObjectOpenHashMap<>();
    private static final Int2IntOpenHashMap MOBS = new Int2IntOpenHashMap(); // entity id: the last tick it was in the way
    private static final List<Line> LINES = new ArrayList<>(); // this look's lines of sight that something is in the way of
    private static final LongOpenHashSet CORES = new LongOpenHashSet(), NEAR = new LongOpenHashSet(); // this look's: in the way, looked at round it
    private static volatile Hidden hidden = Hidden.NONE;
    private static @Nullable ClientLevel level;
    private static int ticks;
    private static boolean blocked; // the line being traced hit something

    private static final class Ghost {
        final long key;
        BlockState state;
        float ramp = 1, now = 1, before = 1, want = core; // how solid: on the straight ramp, drawn (the ramp rounded off) this tick and the last, and where it goes while it's needed
        int needed; // the last tick it was in the way, or round it
        boolean out; // left out of the world's mesh
        int outAt; // the tick it left the mesh
        int back = -1; // the tick it went back into the mesh: drawn a moment longer, while the mesh catches up
        @Nullable List<Face> faces; // what of it gets drawn, worked out once: the faces that show, tinted and lit
        double ox, oy, oz; // a flower's or a grass tuft's offset

        Ghost(long key, BlockState state) {
            this.key = key;
            this.state = state;
        }
    }

    /** a quad of a ghost as it's drawn: its tint and the light on its face */
    private record Face(BakedQuad quad, float r, float g, float b, int light) {}

    /** a blocked line of sight: from the lens along dir (a unit vector), to len, just short of the one it goes to */
    private record Line(Vec3 from, Vec3 dir, double len, double feet) {
        /** how far a point is from it, infinity behind the lens or past its end: nothing behind them thins out */
        double distance(double x, double y, double z) {
            double px = x - from.x, py = y - from.y, pz = z - from.z, t = px * dir.x + py * dir.y + pz * dir.z;
            if (t < 0 || t > len) return Double.POSITIVE_INFINITY;
            double qx = px - dir.x * t, qy = py - dir.y * t, qz = pz - dir.z * t;
            return Math.sqrt(qx * qx + qy * qy + qz * qz);
        }
    }

    /** what the meshers leave out, the light each has as air, and the box it all fits in: nearly every lookup stops at the box */
    private record Hidden(LongOpenHashSet set, Long2IntOpenHashMap light, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        static final Hidden NONE = new Hidden(new LongOpenHashSet(), new Long2IntOpenHashMap(), 1, 1, 1, 0, 0, 0);
    }

    /** for the chunk meshers and entity culling, any thread: is this block left out of the mesh */
    public static boolean hidden(int x, int y, int z) {
        Hidden h = hidden;
        return x >= h.minX && x <= h.maxX && y >= h.minY && y <= h.maxY && z >= h.minZ && z <= h.maxZ && h.set.contains(BlockPos.asLong(x, y, z));
    }

    /** for the chunk meshers' light (mixin/LevelRendererMixin), any thread: the light a block left out has as air, packed as the game packs it, or -1 */
    public static int light(int x, int y, int z) {
        Hidden h = hidden;
        if (x < h.minX || x > h.maxX || y < h.minY || y > h.maxY || z < h.minZ || z > h.maxZ) return -1;
        return h.light.getOrDefault(BlockPos.asLong(x, y, z), -1);
    }

    /** for the entity renderer: is this one out of the way */
    public static boolean hidden(Entity e) { return !MOBS.isEmpty() && MOBS.containsKey(e.getId()); }

    /** how many blocks are out of the mesh now (the autotest looks) */
    static int hiddenBlocks() { return hidden.set.size(); }

    /** is this block drawn as a ghost now (the autotest looks) */
    static boolean ghost(BlockPos pos) { return GHOSTS.containsKey(pos.asLong()); }

    /** how many of them only thin out, round what's right in the way (the autotest looks) */
    static int thinned() {
        int n = 0;
        for (Ghost g : GHOSTS.values()) if (g.out && g.want > core + 0.01f) n++;
        return n;
    }

    static void tick(Minecraft mc) {
        ticks++;
        core = Config.OPACITY.get() / 100f;
        boolean on = CueCamera.active() && Config.SEE_THROUGH.get();
        if (mc.level != level || !on) clear(mc);
        level = mc.level;
        if (level == null || !on) return;
        if (ticks % EVERY == 0) look(mc.gameRenderer.getMainCamera());
        settle(mc);
    }

    /** everything back as it was */
    private static void clear(Minecraft mc) {
        if (GHOSTS.isEmpty() && MOBS.isEmpty()) return;
        LongOpenHashSet was = hidden.set;
        hidden = Hidden.NONE;
        for (long key : was) dirty(mc, key);
        GHOSTS.clear();
        MOBS.clear();
    }

    /** the old renderer is being disposed: forget its overrides without requesting another mesh. */
    static void disconnected() {
        hidden = Hidden.NONE;
        GHOSTS.clear();
        MOBS.clear();
        LINES.clear();
        CORES.clear();
        level = null;
    }

    // ---------------------------------------------------------------- what's in the way

    private static void look(Camera camera) {
        Vec3 eye = camera.getPosition(), ahead = new Vec3(camera.getLookVector());
        List<Entity> cast = new ArrayList<>(), others = new ArrayList<>();
        for (Entity e : level.entitiesForRendering()) {
            if (e.distanceToSqr(eye) > 40 * 40) continue;
            if (SceneView.act(e.getId()) != null) cast.add(e);
            else if (e != camera.getEntity()) others.add(e);
        }
        LINES.clear();
        CORES.clear();
        for (Entity e : cast) {
            Vec3 feet = e.position(), to = feet.subtract(eye);
            if (to.dot(ahead) < 0) continue; // behind the lens: nothing to clear
            Vec3 side = new Vec3(-to.z, 0, to.x).normalize().scale(e.getBbWidth() * 0.45);
            double h = e.getBbHeight();
            for (double up : UP) sight(eye, feet.add(0, h * up, 0), feet.y, others);
            sight(eye, feet.add(side).add(0, h * 0.62, 0), feet.y, others); // the shoulders
            sight(eye, feet.subtract(side).add(0, h * 0.62, 0), feet.y, others);
        }
        thin();
    }

    /** one line from the lens to someone: what it passes through above their feet is in the way */
    private static void sight(Vec3 from, Vec3 to, double feet, List<Entity> others) {
        blocked = false;
        BlockGetter.traverseBlocks(from, to, null, (nothing, pos) -> {
            BlockState s = level.getBlockState(pos);
            if (s.isAir()) return null;
            VoxelShape shape = s.getShape(level, pos);
            if (shape.isEmpty() || pos.getY() + shape.max(Direction.Axis.Y) <= feet + 0.05) return null; // the ground they're on
            if (shape.clip(from, to, pos) != null) {
                long key = pos.asLong();
                mark(key, s, core);
                CORES.add(key);
                blocked = true;
            }
            return null;
        }, nothing -> null);
        if (blocked) {
            Vec3 d = to.subtract(from);
            double len = d.length();
            LINES.add(new Line(from, d.scale(1 / len), len - 0.8, feet));
        }
        if (Config.HIDE_MOBS.get())
            for (Entity o : others)
                if (o.getBoundingBox().clip(from, to).isPresent()) MOBS.put(o.getId(), ticks);
    }

    /** round what's in the way, the blocks near the lines it blocks thin out too: the nearer the line, the more */
    private static void thin() {
        if (LINES.isEmpty() || !Config.SOFT.get()) return; // no soft edge: only what's right in the way
        NEAR.clear();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (LongIterator it = CORES.iterator(); it.hasNext(); ) {
            long at = it.nextLong();
            int cx = BlockPos.getX(at), cy = BlockPos.getY(at), cz = BlockPos.getZ(at);
            for (int dx = -AROUND; dx <= AROUND; dx++)
                for (int dy = -AROUND; dy <= AROUND; dy++)
                    for (int dz = -AROUND; dz <= AROUND; dz++) {
                        long key = BlockPos.asLong(cx + dx, cy + dy, cz + dz);
                        if (CORES.contains(key) || !NEAR.add(key)) continue;
                        BlockState s = level.getBlockState(pos.set(key));
                        if (s.isAir() || s.getRenderShape() != RenderShape.MODEL) continue;
                        VoxelShape shape = s.getShape(level, pos);
                        if (shape.isEmpty()) continue;
                        double top = pos.getY() + shape.max(Direction.Axis.Y), d = RING;
                        for (Line l : LINES)
                            if (top > l.feet + 0.05) d = Math.min(d, l.distance(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)); // the ground stays
                        if (d >= RING) continue;
                        float a = edge(d, core);
                        if (a < 1) mark(key, s, a);
                    }
        }
    }

    /** this look wants the block drawn this solid (a: core to 1): the clearest any line wants it */
    private static void mark(long key, BlockState s, float a) {
        Ghost g = GHOSTS.get(key);
        if (g == null) {
            if (GHOSTS.size() >= Config.GHOSTS.get() && a > core) return; // the most round the way; what's right in the way always goes
            GHOSTS.put(key, g = new Ghost(key, s));
        }
        if (g.state != s) {
            g.state = s;
            g.faces = null;
        }
        g.want = g.needed == ticks ? Math.min(g.want, a) : a;
        g.needed = ticks;
    }

    /**
     * a tick of fading: out of the mesh at once and, once the mesh has let go of it, fading to what it should be; or
     * back to solid, and then into the mesh
     */
    private static void settle(Minecraft mc) {
        boolean changed = false;
        float in = (1 - core) / IN, out = (1 - core) / OUT;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (var it = GHOSTS.long2ObjectEntrySet().fastIterator(); it.hasNext(); ) {
            Ghost g = it.next().getValue();
            BlockState s = level.getBlockState(pos.set(g.key));
            if (s != g.state) { // it changed under the ghost: broken, placed, grown
                if (s.isAir() || s.getRenderShape() != RenderShape.MODEL) { // nothing left to draw: gone at once, not fading back in
                    if (g.out) {
                        g.out = false;
                        changed = true;
                        dirty(mc, g.key);
                        reface(g.key);
                    }
                    it.remove();
                    continue;
                }
                g.state = s;
                g.faces = null;
            }
            g.before = g.now;
            if (ticks - g.needed <= LINGER) {
                if (!g.out) {
                    g.out = changed = true;
                    g.outAt = ticks;
                    dirty(mc, g.key);
                    reface(g.key);
                }
                g.back = -1;
                if (ticks - g.outAt >= SETTLE) g.ramp = g.ramp > g.want ? Math.max(g.want, g.ramp - in) : Math.min(g.want, g.ramp + out);
            } else if (g.ramp < 1 || g.now < 0.99f) {
                g.ramp = Math.min(1, g.ramp + out);
            } else if (g.out) {
                g.now = 1;
                g.out = false;
                g.back = ticks;
                changed = true;
                dirty(mc, g.key);
                reface(g.key);
            } else if (ticks - g.back > 3) {
                it.remove();
                continue;
            }
            g.now += (g.ramp - g.now) * ROUND;
        }
        if (changed) publish();
        MOBS.int2IntEntrySet().removeIf(e -> ticks - e.getIntValue() > LINGER);
    }

    /** which faces of a ghost show depends on which neighbours are out: this one's and theirs are worked out again */
    private static void reface(long key) {
        Ghost g = GHOSTS.get(key);
        if (g != null) g.faces = null;
        for (Direction d : Direction.values()) {
            Ghost n = GHOSTS.get(BlockPos.offset(key, d));
            if (n != null) n.faces = null;
        }
    }

    /** the meshers' new snapshot */
    private static void publish() {
        LongOpenHashSet set = new LongOpenHashSet();
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (Ghost g : GHOSTS.values()) {
            if (!g.out) continue;
            long k = g.key;
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            set.add(k);
            x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
            x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
        }
        hidden = set.isEmpty() ? Hidden.NONE : new Hidden(set, lit(set), x0, y0, z0, x1, y1, z1);
    }

    /**
     * the light each block left out would have as air: its own, or spread in from round it a step dimmer a block (the
     * sky's straight down no dimmer), as the game spreads light. inside a solid block it's 0, and the faces the mesh
     * shows where one is gone, and the ghosts' inner faces, would come out black
     */
    private static Long2IntOpenHashMap lit(LongOpenHashSet set) {
        Long2IntOpenHashMap sky = new Long2IntOpenHashMap(set.size()), lamp = new Long2IntOpenHashMap(set.size());
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (LongIterator it = set.iterator(); it.hasNext(); ) {
            long k = it.nextLong();
            int s = level.getBrightness(LightLayer.SKY, pos.set(k)), b = level.getBrightness(LightLayer.BLOCK, pos);
            for (Direction d : Direction.values()) {
                long n = BlockPos.offset(k, d);
                if (set.contains(n)) continue;
                pos.set(n);
                int ns = level.getBrightness(LightLayer.SKY, pos);
                s = Math.max(s, d == Direction.UP && ns == 15 ? 15 : ns - 1);
                b = Math.max(b, level.getBrightness(LightLayer.BLOCK, pos) - 1);
            }
            sky.put(k, s);
            lamp.put(k, b);
            queue.enqueue(k);
        }
        while (!queue.isEmpty()) { // on through the ones next to each other
            long k = queue.dequeueLong();
            int s = sky.get(k), b = lamp.get(k);
            for (Direction d : Direction.values()) {
                long n = BlockPos.offset(k, d);
                if (!set.contains(n)) continue;
                int ns = d == Direction.DOWN && s == 15 ? 15 : s - 1;
                if (ns <= sky.get(n) && b - 1 <= lamp.get(n)) continue;
                sky.put(n, Math.max(ns, sky.get(n)));
                lamp.put(n, Math.max(b - 1, lamp.get(n)));
                queue.enqueue(n);
            }
        }
        Long2IntOpenHashMap light = new Long2IntOpenHashMap(set.size());
        for (LongIterator it = set.iterator(); it.hasNext(); ) {
            long k = it.nextLong();
            light.put(k, net.minecraft.client.renderer.LightTexture.pack(Math.max(0, lamp.get(k)), Math.max(0, sky.get(k))));
        }
        return light;
    }

    /** the block's section and any it touches get meshed again, as when a block changes */
    private static void dirty(Minecraft mc, long key) {
        if (!mc.isRunning() || mc.level == null || mc.level != level || mc.getConnection() == null) return;
        int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key);
        mc.levelRenderer.setBlocksDirty(x, y, z, x, y, z);
    }

    /** how solid a block round the way is drawn, d blocks from the nearest blocked line: as clear as the core near it, solid far off (the settings' preview uses it too) */
    static float edge(double d, float core) {
        float a = core + (1 - core) * smooth((float) ((d - CLEAR) / (RING - CLEAR)));
        return a > EDGE ? 1 : a; // nearly solid: left as it is
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    // ---------------------------------------------------------------- the ghosts

    //? if <1.21.11 {
    /** after the entities, so the people behind a ghost are already there to show through it */
    static void render(PoseStack pose, Camera camera, float pt) {
        if (GHOSTS.isEmpty() || level == null) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = camera.getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(TYPE);
        for (Ghost g : GHOSTS.values()) {
            if (!g.out && g.back < 0 || g.state.getRenderShape() != RenderShape.MODEL) continue; // still in the mesh
            if (g.faces == null) g.faces = faces(mc, g);
            float a = Mth.lerp(pt, g.before, g.now);
            pose.pushPose();
            pose.translate(BlockPos.getX(g.key) - cam.x + g.ox, BlockPos.getY(g.key) - cam.y + g.oy, BlockPos.getZ(g.key) - cam.z + g.oz);
            //? if <1.21 {
            /*VertexConsumer faded = new LegacyVertices(out, a);
            for (Face f : g.faces) faded.putBulkData(pose.last(), f.quad, f.r, f.g, f.b, f.light, OverlayTexture.NO_OVERLAY);*/
            //?} else
            for (Face f : g.faces) out.putBulkData(pose.last(), f.quad, f.r, f.g, f.b, a, f.light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        buffers.endBatch(TYPE);
    }
    //?} else {
    /*// each ghost goes in with the frame's translucent things, its faces and fade as they are now
    static void render(PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector out, Vec3 cam, float pt) {
        if (GHOSTS.isEmpty() || level == null) return;
        Minecraft mc = Minecraft.getInstance();
        for (Ghost g : GHOSTS.values()) {
            if (!g.out && g.back < 0 || g.state.getRenderShape() != RenderShape.MODEL) continue; // still in the mesh
            if (g.faces == null) g.faces = faces(mc, g);
            List<Face> faces = g.faces;
            int a = Math.round(Mth.lerp(pt, g.before, g.now) * 255);
            pose.pushPose();
            pose.translate(BlockPos.getX(g.key) - cam.x + g.ox, BlockPos.getY(g.key) - cam.y + g.oy, BlockPos.getZ(g.key) - cam.z + g.oz);
            out.submitCustomGeometry(pose, TYPE, (at, buffer) -> {
                //? if >=26 {
                com.mojang.blaze3d.vertex.QuadInstance q = new com.mojang.blaze3d.vertex.QuadInstance();
                for (Face f : faces) {
                    q.setColor(net.minecraft.util.ARGB.color(a, Math.round(f.r * 255), Math.round(f.g * 255), Math.round(f.b * 255)));
                    q.setLightCoords(f.light);
                    buffer.putBakedQuad(at, f.quad, q);
                }
                //?} else {
                for (Face f : faces) buffer.putBulkData(at, f.quad, f.r, f.g, f.b, a / 255f, f.light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                //?}
            });
            pose.popPose();
        }
    }
    *///?}

    /** a ghost's faces as the mesh would have them: none against a solid neighbour that stays, tinted, lit by the air in front */
    private static List<Face> faces(Minecraft mc, Ghost g) {
        BlockState s = g.state;
        BlockPos pos = BlockPos.of(g.key);
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        //? if <1.21.11 {
        BakedModel model = mc.getBlockRenderer().getBlockModel(s);
        //?} else if <26 {
        /*var model = mc.getBlockRenderer().getBlockModel(s);
        List<net.minecraft.client.renderer.block.model.BlockModelPart> parts = new ArrayList<>();
        *///?} else {
        /*var model = mc.getModelManager().getBlockStateModelSet().get(s);
        List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts = new ArrayList<>();
        List<net.minecraft.client.color.block.BlockTintSource> tints = mc.getBlockColors().getTintSources(s);
        *///?}
        RandomSource random = RandomSource.create();
        List<Face> faces = new ArrayList<>();
        int tintIndex = Integer.MIN_VALUE, tint = -1;
        for (Direction d : FACES) {
            if (d != null) {
                next.setWithOffset(pos, d);
                //? if <1.21.11 {
                if (!hidden(next.getX(), next.getY(), next.getZ()) && !Block.shouldRenderFace(s, level, pos, d, next)) continue; // never seen, as in the mesh
                //?} else
                /*if (!hidden(next.getX(), next.getY(), next.getZ()) && !Block.shouldRenderFace(s, level.getBlockState(next), d)) continue;*/
            }
            //? if <1.21.11 {
            int light = LevelRenderer.getLightColor(level, d == null ? pos : next);
            //?} else if <26 {
            /*int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, d == null ? pos : next);*/
            //?} else
            /*int light = net.minecraft.util.LightCoordsUtil.getLightCoords(level, d == null ? pos : next);*/
            random.setSeed(s.getSeed(pos));
            //? if neoforge {
            for (BakedQuad q : model.getQuads(s, d, random, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null)) {
            //?} else if <1.21.11 {
            /*for (BakedQuad q : model.getQuads(s, d, random)) {
            *///?} else {
            /*parts.clear();
            model.collectParts(random, parts);
            for (BakedQuad q : parts.stream().flatMap(p -> p.getQuads(d).stream()).toList()) {
            *///?}
                //? if <26 {
                if (q.isTinted() && q.getTintIndex() != tintIndex) tint = mc.getBlockColors().getColor(s, level, pos, tintIndex = q.getTintIndex());
                boolean tinted = q.isTinted() && tint != -1;
                //?} else {
                /*int ti = q.materialInfo().tintIndex();
                if (ti >= 0 && ti != tintIndex) tint = ti < tints.size() ? tints.get(tintIndex = ti).colorInWorld(s, level, pos) : -1;
                boolean tinted = ti >= 0 && tint != -1;
                *///?}
                faces.add(new Face(q, tinted ? (tint >> 16 & 255) / 255f : 1, tinted ? (tint >> 8 & 255) / 255f : 1, tinted ? (tint & 255) / 255f : 1, light));
            }
        }
        //? if <1.21.11 {
        Vec3 off = s.getOffset(level, pos);
        //?} else
        /*Vec3 off = s.getOffset(pos);*/
        g.ox = off.x;
        g.oy = off.y;
        g.oz = off.z;
        return faces;
    }

    private SeeThrough() {}
}
