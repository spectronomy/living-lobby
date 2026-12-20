package dev.spectronomy.livinglobby.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.livinglobby.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
//? if >=1.21
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.Reader;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * the holidays in the lobby, each a resource pack's file, assets/<namespace>/livinglobby/seasons/<name>.json: when it is
 * ("from" and "to", "MM-DD", round the new year too), the theme's colors over theme.json ("theme"), sprites swapped for
 * others ("sprites"), what drifts round the group ("particles": a particle as /particle names it, how many a second, how
 * far round and how high up, its motion) and fireworks at the start ("fireworks", as the game's firework_explosion).
 * a greeting under the lobby's name when season.<namespace>.<name> has words. the client's setting picks: by the date,
 * none, or one always. ours: the new year (snow, fireworks), halloween, valentine's. render thread
 */
final class Seasons {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String DIR = "livinglobby/seasons";
    private static final int MOST = 200; // particles a second at most, whatever a pack says
    private static Map<String, Season> all = Map.of();
    private static @Nullable Season now;
    private static float owed; // particles not spawned yet, a tick's part each
    private static String picked = ""; // the setting as pick last saw it
    static int spawned, fired; // particles and fireworks so far (the autotest counts them)

    /** what drifts about: the particle, still as json (it may need the world's registries), and where */
    private record Drift(JsonElement particle, float perSecond, float radius, float low, float high, Vec3 motion, float spread) {}

    private record Season(String id, int from, int to, int priority, Map<String, JsonPrimitive> theme, Map<ResourceLocation, ResourceLocation> sprites,
                          List<Drift> drifts, List<FireworkExplosion> fireworks) {
        boolean on(int md) { return from <= to ? md >= from && md <= to : md >= from || md <= to; }
    }

    static void reload(ResourceManager rm) {
        Map<String, Season> out = new LinkedHashMap<>();
        rm.listResources(DIR, f -> f.getPath().endsWith(".json")).forEach((file, r) -> {
            String id = file.getNamespace() + ":" + file.getPath().substring(DIR.length() + 1, file.getPath().length() - 5);
            try (Reader in = r.openAsReader()) {
                JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
                Map<String, JsonPrimitive> theme = new HashMap<>();
                GsonHelper.getAsJsonObject(o, "theme", new JsonObject()).entrySet().forEach(e -> { if (e.getValue().isJsonPrimitive()) theme.put(e.getKey(), e.getValue().getAsJsonPrimitive()); });
                Map<ResourceLocation, ResourceLocation> sprites = new HashMap<>();
                GsonHelper.getAsJsonObject(o, "sprites", new JsonObject()).entrySet().forEach(e -> sprites.put(ResourceLocation.tryParse(e.getKey()), ResourceLocation.tryParse(e.getValue().getAsString())));
                List<Drift> drifts = new ArrayList<>();
                for (JsonElement d : GsonHelper.getAsJsonArray(o, "particles", new com.google.gson.JsonArray())) {
                    JsonObject p = d.getAsJsonObject();
                    var m = GsonHelper.getAsJsonArray(p, "motion", null);
                    drifts.add(new Drift(p.get("particle"), Mth.clamp(GsonHelper.getAsFloat(p, "per_second", 10), 0, MOST), GsonHelper.getAsFloat(p, "radius", 10),
                            GsonHelper.getAsFloat(p, "low", 3), GsonHelper.getAsFloat(p, "high", 9),
                            m == null ? Vec3.ZERO : new Vec3(m.get(0).getAsDouble(), m.get(1).getAsDouble(), m.get(2).getAsDouble()), GsonHelper.getAsFloat(p, "spread", 0)));
                }
                List<FireworkExplosion> fireworks = o.has("fireworks") ? FireworkExplosion.CODEC.listOf().parse(JsonOps.INSTANCE, o.get("fireworks")).result().orElseThrow() : List.of();
                out.put(id, new Season(id, day(GsonHelper.getAsString(o, "from")), day(GsonHelper.getAsString(o, "to")), GsonHelper.getAsInt(o, "priority", 0),
                        theme, sprites, drifts, fireworks));
            } catch (Exception e) {
                LOG.warn("[livinglobby] the season {} from {} can't be read: {}", file, r.sourcePackId(), e.toString());
            }
        });
        all = out;
        pick();
    }

    /** "12-20" as 1220 */
    private static int day(String md) {
        String[] p = md.split("-");
        int m = Integer.parseInt(p[0]), d = Integer.parseInt(p[1]);
        if (m < 1 || m > 12 || d < 1 || d > 31) throw new IllegalArgumentException("not a day: " + md);
        return m * 100 + d;
    }

    /** the season for today by the setting, again as the lobby opens (the date may have moved on) */
    static void pick() {
        String want = picked = Config.SEASON.get();
        Season s = null;
        if (want.equals("auto")) {
            LocalDate today = LocalDate.now();
            int md = today.getMonthValue() * 100 + today.getDayOfMonth();
            for (Season c : all.values()) if (c.on(md) && (s == null || c.priority >= s.priority)) s = c;
        } else if (!want.equals("off")) s = all.get(want);
        if (s != now) Theme.season(s == null ? Map.of() : s.theme);
        now = s;
    }

    /** the seasons the packs have (the setting's choice) */
    static List<String> names() { return List.copyOf(all.keySet()); }

    /** a sprite as the season has it */
    static ResourceLocation sprite(ResourceLocation id) { return now == null || now.sprites.isEmpty() ? id : now.sprites.getOrDefault(id, id); }

    /** the greeting under the lobby's name, null for none */
    static @Nullable String greeting() {
        if (now == null) return null;
        ResourceLocation id = ResourceLocation.tryParse(now.id);
        String key = "season." + id.getNamespace() + "." + id.getPath();
        return net.minecraft.locale.Language.getInstance().has(key) ? key : null;
    }

    private static int fireworks, wait; // the start's still to go off, and ticks to the next

    /** every tick: the start's fireworks one after another; in the lobby, what drifts round the group, as many as the particles setting allows */
    static void tick(Minecraft mc) {
        if (!picked.equals(Config.SEASON.get())) pick(); // changed in the settings: at once
        if (now == null || mc.level == null || mc.player == null || mc.isPaused()) return;
        if (fireworks > 0 && !CueCamera.active() && CueCamera.black() < 0.05f && --wait <= 0) {
            fireworks--;
            wait = 6 + mc.level.getRandom().nextInt(8);
            firework(mc);
        }
        if (!Names.lobby || now.drifts.isEmpty()) return;
        ParticleStatus ps = mc.options.particles().get();
        if (ps == ParticleStatus.MINIMAL) return;
        RandomSource r = mc.level.getRandom();
        Vec3 c = mc.player.position();
        for (Drift d : now.drifts) {
            ParticleOptions p = particle(d.particle);
            if (p == null) continue;
            owed += d.perSecond / 20f * (ps == ParticleStatus.DECREASED ? 0.4f : 1);
            for (; owed >= 1; owed--) {
                double a = r.nextDouble() * Mth.TWO_PI, far = Math.sqrt(r.nextDouble()) * d.radius;
                spawned++;
                mc.level.addParticle(p, c.x + Math.cos(a) * far, c.y + d.low + r.nextDouble() * (d.high - d.low), c.z + Math.sin(a) * far,
                        d.motion.x + r.nextGaussian() * d.spread, d.motion.y + r.nextGaussian() * d.spread, d.motion.z + r.nextGaussian() * d.spread);
            }
        }
    }

    private static final Map<JsonElement, java.util.Optional<ParticleOptions>> PARSED = new HashMap<>(); // each once a world, a broken one too

    private static @Nullable ParticleOptions particle(JsonElement json) {
        Minecraft mc = Minecraft.getInstance();
        return PARSED.computeIfAbsent(json, j -> {
            JsonElement full = j.isJsonPrimitive() ? jsonType(j.getAsString()) : j; // "minecraft:snowflake" for short
            return ParticleTypes.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, mc.level.registryAccess()), full)
                    .resultOrPartial(e -> LOG.warn("[livinglobby] a season's particle {}: {}", j, e));
        }).orElse(null);
    }

    private static JsonObject jsonType(String type) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        return o;
    }

    /** the start: fireworks ahead of the player once their view is back, a few at a time (not after a rest stop) */
    static void start() {
        if (now == null || now.fireworks.isEmpty()) return;
        fireworks = 4;
        wait = 4;
    }

    private static void firework(Minecraft mc) {
        RandomSource r = mc.level.getRandom();
        Vec3 eye = mc.player.getEyePosition();
        // a little above their look, inside the picture; a tree in the way brings the burst in front of it
        Vec3 dir = Vec3.directionFromRotation(Mth.clamp(mc.player.getXRot() - 12, -65, 65), mc.player.getYRot() + (r.nextFloat() - 0.5f) * 30);
        Vec3 at = eye.add(dir.scale(14 + r.nextDouble() * 6));
        HitResult hit = dev.spectronomy.livinglobby.Sight.clip(mc.level, eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.MISS) at = eye.add(dir.scale(Math.max(1, eye.distanceTo(hit.getLocation()) - 0.75)));
        fired++;
        List<FireworkExplosion> explosions = List.of(now.fireworks.get(r.nextInt(now.fireworks.size())));
        //? if <1.21 {
        /*mc.level.createFireworks(at.x, at.y, at.z, 0, 0, 0, LegacyFirework.fireworks(explosions));*/
        //?} else if <26.3 {
        mc.level.createFireworks(at.x, at.y, at.z, 0, 0, 0, explosions);
        //?} else
        /*mc.level.createFireworks(at.x, at.y, at.z, 0, 0, 0, explosions, true);*/
    }

    /** whether fireworks are still to go off (the autotest) */
    static boolean celebrating() { return fireworks > 0; }

    /** a world left: its registries go with it */
    static void reset() {
        PARSED.clear();
        fireworks = 0;
    }

    private Seasons() {}
}
