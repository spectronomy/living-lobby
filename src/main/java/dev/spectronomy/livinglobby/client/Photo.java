package dev.spectronomy.livinglobby.client;

import dev.spectronomy.livinglobby.Config;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import dev.spectronomy.livinglobby.Messages;
import dev.spectronomy.livinglobby.Sounds;
import dev.spectronomy.livinglobby.LivingLobby;
import dev.spectronomy.livinglobby.mixin.PostChainAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
//? if <1.21.11
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * the group photo, on this side: the menu steps aside, a viewfinder counts three, the picture is taken of the world
 * alone (no menu, no hud, no names), saved in screenshots/ next to F2's, and shown for a moment as a polaroid that
 * slips away to the corner. everyone in the lobby takes it at the same moment (the server says when), in the look
 * whoever framed it picked (Framing): the world shows it meanwhile (a post shader), and the picture gets it pixel by
 * pixel with the same sums (tint), so it has it under a shader pack too. the looks come from the resource packs
 * (livinglobby/looks/<name>.json, namespace:name), so a pack adds its own; one a client doesn't have is natural there.
 * render thread
 */
public final class Photo {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation THUMB = LivingLobby.id("photo"), SHADER = LivingLobby.id("shaders/post/look.json"), POLAROID = LivingLobby.id("polaroid"),
            VIEWFINDER = LivingLobby.id("viewfinder"), REC = LivingLobby.id("rec");
    public static final ResourceLocation LOOK = LivingLobby.id("look"); // 26.x's post effect: post_effect/look.json
    private static final int THUMB_W = 480; // the polaroid's picture
    private static final String DIR = "livinglobby/looks";
    /**
     * the looks by id, in their order, as color_convolve's numbers: the red, green and blue rows of the matrix, then
     * the offset, the scale and the saturation (luma weighs 0.3, 0.59, 0.11). "none", the natural one, isn't here
     */
    private static Map<String, float[]> looks = Map.of();
    private static String photoLook = "none", live = "none"; // the photo's, from the server; the one on the world

    /** how long the polaroid stays (ms) */
    private static int hold() { return (int) (Config.POLAROID.get() * 1000); }
    // when the click comes, by the clock (-1: none coming). not by the ticks: a client too slow for them (a frame of
    // over half a second gets only 10) would click late, after the server's still is gone, into the next shot's fade
    private static long snapAt = -1;
    private static int said; // the countdown's last number
    private static boolean grab, wasHidden, thumb;
    private static long startedAt = -1, snappedAt = -1;
    private static int thumbW = 16, thumbH = 9;
    private static @Nullable File file;
    private static String date = "";

    /** "photo <ticks> <look>": the click comes that many ticks from now, the world in that look till then */
    static void begin(dev.spectronomy.livinglobby.Messages.PhotoAt p) {
        Narration.say(Component.translatable("livinglobby.narrate.photo"));
        reset();
        startedAt = Util.getMillis();
        snapAt = startedAt + p.ticks() * 50L;
        said = 0;
        photoLook = looks.containsKey(p.look()) ? p.look() : "none";
        look(photoLook); // the one framing it may have it on already: then nothing changes
        Framing.taken();
    }

    static boolean busy() { return startedAt >= 0; }

    /** no photo on (the world's look stays: look("none") as the lobby goes) */
    static void reset() {
        //? if <26
        if (grab) Minecraft.getInstance().options.hideGui = wasHidden;
        grab = thumb = false;
        snapAt = -1;
        startedAt = snappedAt = -1;
    }

    /** every pack's looks, read again as the resources are: assets/<namespace>/livinglobby/looks/<name>.json */
    static void reload(ResourceManager rm) {
        record Read(String id, int order, float[] k) {}
        List<Read> out = new ArrayList<>();
        rm.listResources(DIR, f -> f.getPath().endsWith(".json")).forEach((file, r) -> {
            String path = file.getPath();
            try (Reader in = r.openAsReader()) {
                JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
                float[] k = new float[16];
                numbers(o, "matrix", k, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1);
                numbers(o, "offset", k, 9, 0, 0, 0);
                numbers(o, "scale", k, 12, 1, 1, 1);
                k[15] = GsonHelper.getAsFloat(o, "saturation", 1);
                for (float v : k) if (!Float.isFinite(v)) throw new JsonParseException("a number that isn't one");
                out.add(new Read(file.getNamespace() + ":" + path.substring(DIR.length() + 1, path.length() - 5), GsonHelper.getAsInt(o, "order", 1000), k));
            } catch (Exception e) {
                LOG.warn("[livinglobby] the photo look {} from {} can't be read: {}", file, r.sourcePackId(), e.toString());
            }
        });
        out.sort(Comparator.comparingInt(Read::order).thenComparing(Read::id));
        Map<String, float[]> by = new LinkedHashMap<>();
        for (Read l : out) by.put(l.id, l.k);
        looks = by;
    }

    private static void numbers(JsonObject o, String key, float[] k, int at, float... or) {
        JsonArray a = o.has(key) ? GsonHelper.getAsJsonArray(o, key) : null;
        if (a != null && a.size() != or.length) throw new JsonParseException(key + " needs " + or.length + " numbers");
        for (int i = 0; i < or.length; i++) k[at + i] = a == null ? or[i] : a.get(i).getAsFloat();
    }

    /** the looks to pick from, the natural one first */
    static List<String> looks() {
        List<String> all = new ArrayList<>(looks.size() + 1);
        all.add("none");
        all.addAll(looks.keySet());
        return all;
    }

    /** a look's name: lang key look.<namespace>.<name> (livinglobby.filter.none for the natural one) */
    static Component name(String look) {
        ResourceLocation id = ResourceLocation.tryParse(look);
        return look.equals("none") || id == null ? Component.translatable("livinglobby.filter.none")
                : Component.translatableWithFallback(Util.makeDescriptionId("look", id), id.getPath());
    }

    /** the world in this look from now (one post shader of the game's own, shaders/post/look.json, with the look's numbers), "none" for as it is */
    //? if <1.21.11 {
    static void look(String name) {
        Minecraft mc = Minecraft.getInstance();
        PostChain now = mc.gameRenderer.currentEffect();
        boolean ours = now != null && now.getName().equals(SHADER.toString());
        float[] k = looks.get(name);
        if (k == null) {
            if (ours) mc.gameRenderer.shutdownEffect();
            live = "none";
            return;
        }
        if (now != null && !ours) return; // never someone else's (a spectator's creeper view)
        if (now == null) ((dev.spectronomy.livinglobby.mixin.GameRendererAccessor) mc.gameRenderer).livinglobby$loadEffect(SHADER); // private in the game (neoforge opens it)
        now = mc.gameRenderer.currentEffect();
        if (now == null) return; // it didn't load: the log says why
        for (PostPass p : ((PostChainAccessor) now).livinglobby$passes()) {
            EffectInstance e = p.getEffect();
            e.safeGetUniform("RedMatrix").set(k[0], k[1], k[2]);
            e.safeGetUniform("GreenMatrix").set(k[3], k[4], k[5]);
            e.safeGetUniform("BlueMatrix").set(k[6], k[7], k[8]);
            e.safeGetUniform("Offset").set(k[9], k[10], k[11]);
            e.safeGetUniform("ColorScale").set(k[12], k[13], k[14]);
            e.safeGetUniform("Saturation").set(k[15]);
        }
        live = name;
    }

    /** the look on the world now: "none" once the shader's gone (a reload of the resources drops it). the autotest looks */
    static String live() {
        PostChain now = Minecraft.getInstance().gameRenderer.currentEffect();
        return now != null && now.getName().equals(SHADER.toString()) ? live : "none";
    }
    //?} else {
    /*static void look(String name) {
        float[] k = looks.get(name);
        live = "none"; // GameRendererMixin asks for the effect while there's one
        if (k == null) {
            //? if <26.3
            ((dev.spectronomy.livinglobby.mixin.GameRendererAccessor) Minecraft.getInstance().gameRenderer).livinglobby$setPostEffect(null);
            return;
        }
        //? if <26.3
        ((dev.spectronomy.livinglobby.mixin.GameRendererAccessor) Minecraft.getInstance().gameRenderer).livinglobby$setPostEffect(LOOK);
        net.minecraft.client.renderer.PostChain chain = Minecraft.getInstance().getShaderManager().getPostChain(LOOK, net.minecraft.client.renderer.LevelTargetBundle.MAIN_TARGETS);
        if (chain == null) return; // it didn't load: the log says why
        int size = new com.mojang.blaze3d.buffers.Std140SizeCalculator().putVec3().putVec3().putVec3().putVec3().putVec3().putFloat().get();
        for (PostPass p : ((PostChainAccessor) chain).livinglobby$passes()) {
            Map<String, com.mojang.renderpearl.api.buffers.GpuBuffer> u = ((dev.spectronomy.livinglobby.mixin.PostPassAccessor) p).livinglobby$uniforms();
            var was = u.get("LookConfig");
            if (was == null) continue;
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) { // its buffer can't be written to: a new one with the look's numbers
                var numbers = com.mojang.blaze3d.buffers.Std140Builder.onStack(stack, size).putVec3(k[0], k[1], k[2]).putVec3(k[3], k[4], k[5]).putVec3(k[6], k[7], k[8])
                        .putVec3(k[9], k[10], k[11]).putVec3(k[12], k[13], k[14]).putFloat(k[15]).get();
                u.put("LookConfig", RenderSystem.getDevice().createBuffer(() -> "livinglobby look", com.mojang.renderpearl.api.buffers.GpuBuffer.USAGE_UNIFORM, numbers));
            }
            was.close();
        }
        live = name;
    }

    // what's asked for: the game puts it on from the next frame
    static String live() { return live; }

    // the world has a look on: GameRendererMixin asks the game for the effect
    public static boolean onWorld() { return !live.equals("none"); }
    *///?}

    /** the same look on a picture, pixel by pixel, with color_convolve's sums */
    static void tint(NativeImage img, String name) {
        float[] k = looks.get(name);
        if (k == null) return;
        for (int y = 0; y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++) {
                //? if <1.21.11 {
                int c = img.getPixelRGBA(x, y); // abgr, whatever the name says
                //?} else
                /*int c = net.minecraft.util.ARGB.toABGR(img.getPixel(x, y));*/
                float r = (c & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c >> 16 & 255) / 255f;
                float or = (r * k[0] + g * k[1] + b * k[2]) * k[12] + k[9], og = (r * k[3] + g * k[4] + b * k[5]) * k[13] + k[10],
                        ob = (r * k[6] + g * k[7] + b * k[8]) * k[14] + k[11];
                float luma = or * 0.3f + og * 0.59f + ob * 0.11f;
                int out = c & 0xFF000000 | byteOf((ob - luma) * k[15] + luma) << 16 | byteOf((og - luma) * k[15] + luma) << 8 | byteOf((or - luma) * k[15] + luma);
                //? if <1.21.11 {
                img.setPixelRGBA(x, y, out);
                //?} else
                /*img.setPixel(x, y, net.minecraft.util.ARGB.fromABGR(out));*/
            }
    }

    private static int byteOf(float v) { return Math.round(Mth.clamp(v, 0, 1) * 255); }

    static void tick() {
        if (snapAt < 0) return;
        Minecraft mc = Minecraft.getInstance();
        int n = number();
        if (said > n && n >= 1 && n <= 3) Theme.ui(Sounds.photoCountdown(n), 1); // three, two, one, each as it comes up
        said = n;
        if (n > 0) return;
        snapAt = -1;
        look("none"); // the picture gets its look from tint, once: the shader may not be there (a shader pack)
        if (mc.screen instanceof LobbyScreen) { // the next frame goes out without any interface, and that's the picture
            //? if <1.21.11 {
            wasHidden = mc.options.hideGui;
            mc.options.hideGui = true;
            //?}
            grab = true;
        } else snappedAt = Util.getMillis(); // a pause menu over the lobby: no picture this time
    }

    /** the countdown's number now: whole seconds to the click, rounded up; 0 once it's there or there's none */
    private static int number() { return snapAt < 0 ? 0 : (int) Math.max(0, (snapAt - Util.getMillis() + 999) / 1000); }

    /** the world is drawn, nothing over it yet: at the very start of the lobby's frame (26.x: before the game's gui, GameRendererMixin) */
    public static void grab() {
        if (!grab) return;
        grab = false;
        Minecraft mc = Minecraft.getInstance();
        snappedAt = Util.getMillis();
        Theme.ui(Sounds.SHUTTER, 1);
        Theme.ui(Sounds.FILM, 1);
        //? if <1.21.11 {
        mc.options.hideGui = wasHidden;
        shot(Screenshot.takeScreenshot(mc.getMainRenderTarget()));
        //?} else
        /*Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), Photo::shot); // read back a frame or so later*/
    }

    private static void shot(NativeImage shot) {
        Minecraft mc = Minecraft.getInstance();
        thumbW = THUMB_W;
        thumbH = Math.max(1, Math.round(THUMB_W * shot.getHeight() / (float) shot.getWidth()));
        NativeImage small = new NativeImage(thumbW, thumbH, false);
        shot.resizeSubRectTo(0, 0, shot.getWidth(), shot.getHeight(), small);
        String tinted = photoLook;
        tint(small, tinted);
        Gfx.texture(THUMB, small, true); // drawn smaller than it is: smooth, not pixel-sampled
        thumb = true;
        file = null;
        date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.forLanguageTag(mc.options.languageCode.replace('_', '-'))).format(LocalDate.now());
        File dir = new File(mc.gameDirectory, Screenshot.SCREENSHOT_DIR);
        String name = "lobby_" + (AlbumScreen.tag != null ? AlbumScreen.tag + "_" : "") + Util.getFilenameFormattedDateTime(); // the world's tag: its album finds it
        JsonObject note = new JsonObject(); // beside it, for the album: when, where, and who's on it (everyone in the lobby)
        note.addProperty("taken", java.time.LocalDateTime.now().withNano(0).toString());
        if (AlbumScreen.worldName != null) note.addProperty("world", AlbumScreen.worldName);
        List<String> who = new ArrayList<>();
        if (mc.getConnection() != null) for (var p : mc.getConnection().getListedOnlinePlayers()) who.add(p.getProfile().getName());
        who.sort(String.CASE_INSENSITIVE_ORDER);
        JsonArray players = new JsonArray();
        who.forEach(players::add);
        note.add("players", players);
        Util.ioPool().execute(() -> {
            try {
                tint(shot, tinted); // here, off the render thread: a whole screen's worth of pixels
                dir.mkdirs();
                File f = new File(dir, name + ".png");
                for (int i = 2; f.exists(); i++) f = new File(dir, name + "_" + i + ".png");
                shot.writeToFile(f);
                java.nio.file.Files.writeString(AlbumScreen.note(f).toPath(), note.toString());
                File saved = f;
                mc.execute(() -> {
                    file = saved;
                    // a short link, the file's long name on hover: it would break across lines in the lobby's narrow chat
                    Gfx.chat(Component.translatable("livinglobby.photo.saved", Component.translatable("livinglobby.photo.saved.open")
                            .withStyle(ChatFormatting.UNDERLINE).withStyle(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, saved.getAbsolutePath()))
                                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(saved.getName()))))));
                });
            } catch (IOException e) {
                LOG.warn("[livinglobby] couldn't save the photo", e);
            } finally {
                shot.close();
            }
        });
    }

    /** how much of the menu shows: it fades out for the photo and comes back as the polaroid goes */
    static float ui() {
        if (startedAt < 0) return 1;
        long now = Util.getMillis();
        if (snappedAt < 0) return 1 - Mth.clamp((now - startedAt) / 350f, 0, 1);
        return Mth.clamp((now - snappedAt - hold()) / 500f, 0, 1);
    }

    /** the file the last photo went to, once it's written. the autotest looks */
    static @Nullable File file() { return file; }

    /** the look of the photo on now, or the last one (the autotest looks) */
    static String filter() { return photoLook; }

    static void render(GuiGraphics g, int w, int h, Font font) {
        if (startedAt < 0) return;
        long now = Util.getMillis();
        if (snappedAt < 0) {
            viewfinder(g, w, h, font, now);
            return;
        }
        long t = now - snappedAt;
        if (t < 450) g.fill(0, 0, w, h, Theme.color("flash", (1 - t / 450f) * 0.9f));
        if (thumb) polaroid(g, w, h, font, t);
        if (t > hold() + 700) startedAt = -1;
    }

    /** while it counts down, before the last moment: a pick from the wheel is your pose in it (the server's Skits.pose) */
    static boolean posing() { return startedAt >= 0 && snappedAt < 0 && snapAt > 0 && Util.getMillis() < snapAt - 250; }

    /** corner marks, a blinking dot, three, two, one, and say cheese */
    private static void viewfinder(GuiGraphics g, int w, int h, Font font, long now) {
        float a = Mth.clamp((now - startedAt) / 300f, 0, 1);
        int m = 14;
        viewfinder(g, w, h, a);
        if (now / 500 % 2 == 0) Theme.sprite(g, REC, m + 6, m + 6, 4, 4, a);
        int n = number();
        if (n >= 1 && n <= 3 && a > 0.02f) {
            Gfx.push(g);
            Gfx.move(g, w / 2f, 26);
            Gfx.scale(g, 2);
            Theme.centered(g, font, String.valueOf(n), 0, -4, Theme.color("text", a));
            Gfx.pop(g);
        }
        if (a > 0.02f) Theme.centered(g, font, Component.translatable("livinglobby.photo.cheese"), w / 2, h - m - 18, Theme.color("text", a * 0.9f));
        if (a > 0.02f && posing() && LobbyScreen.info.wheel()) // your own pose: the wheel's key
            Theme.centered(g, font, Component.translatable("livinglobby.photo.pose", EmoteWheel.KEY.getTranslatedKeyMessage()), w / 2, h - m - 30, Theme.color("text_dim", a * 0.8f));
    }

    /** the viewfinder's corner marks, 14 pixels in from the screen's edges (Framing's too) */
    static void viewfinder(GuiGraphics g, int w, int h, float a) { Theme.sprite(g, VIEWFINDER, 14, 14, w - 28, h - 28, a); }

    /** a polaroid's card, bw by bh, with its shadow below and right of it (3 and 2 pixels more) */
    static void card(GuiGraphics g, int x, int y, int bw, int bh, float alpha) { Theme.sprite(g, POLAROID, x, y, bw + 2, bh + 3, alpha); }

    /** the picture on a white card, a little crooked; then it slips off to the bottom right corner */
    private static void polaroid(GuiGraphics g, int w, int h, Font font, long t) {
        float in = ease(Mth.clamp((t - 60) / 320f, 0, 1)), away = ease(Mth.clamp((t - hold()) / 650f, 0, 1));
        float alpha = in * (1 - away);
        if (alpha < 0.02f) return;
        int pw = Math.round(Math.min(150, w * 0.34f)), ph = Math.round(pw * thumbH / (float) thumbW), bw = pw + 8, bh = ph + 20;
        Gfx.push(g);
        Gfx.over(g, Mth.lerp(away, w / 2f, w - 34), Mth.lerp(away, h / 2f - 10, h - 30), 300); // over everything
        Gfx.turn(g, -3);
        float s = Mth.lerp(away, 1.15f - 0.15f * in, 0.2f);
        Gfx.scale(g, s);
        int x0 = -bw / 2, y0 = -bh / 2;
        card(g, x0, y0, bw, bh, alpha);
        Gfx.blit(g, THUMB, x0 + 4, y0 + 4, pw, ph, 0, 0, thumbW, thumbH, thumbW, thumbH, alpha);
        g.drawString(font, date, -font.width(date) / 2, y0 + bh - 12, Theme.color("polaroid_text", alpha * 0.8f), false);
        Gfx.pop(g);
    }

    /** the polaroid while it shows: a click opens the picture */
    static boolean over(double mx, double my, int w, int h) {
        if (!thumb || snappedAt < 0) return false;
        long t = Util.getMillis() - snappedAt;
        int pw = Math.round(Math.min(150, w * 0.34f)), ph = Math.round(pw * thumbH / (float) thumbW);
        return t > 200 && t < hold() && Math.abs(mx - w / 2f) < pw / 2f + 4 && Math.abs(my - (h / 2f - 10)) < (ph + 20) / 2f;
    }

    static boolean mouseClicked(double mx, double my, int w, int h) {
        if (!over(mx, my, w, h)) return false;
        if (file != null) Gfx.open(file);
        return true;
    }

    private static float ease(float t) { return 1 - (1 - t) * (1 - t) * (1 - t); }
}
