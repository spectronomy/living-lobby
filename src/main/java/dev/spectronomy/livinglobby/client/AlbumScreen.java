package dev.spectronomy.livinglobby.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import dev.spectronomy.livinglobby.Sounds;
import dev.spectronomy.livinglobby.LivingLobby;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
//? if >=1.21
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * the photo album of this world: every group photo from its lobby (screenshots/lobby_<world>_<date>.png, Photo), the
 * newest first, as polaroids on a table. a click shows one big with who's on it (the note beside it, Photo), the arrows
 * (or the keys, or the wheel) go through them, a button opens the file in the system's viewer, and one deletes it (it
 * asks twice): this player's own copy, the others keep theirs. the pictures load off the render thread and go with the screen.
 * it opens from the lobby (by the photo button) and from the pause menu of a world with photos
 */
public final class AlbumScreen extends Screen {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation SPRITE = LivingLobby.id("album"), FULL = LivingLobby.id("album/full");
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss", Locale.ROOT); // Util's, for files
    private static final int THUMB_W = 104, THUMB_H = 58, CARD_W = THUMB_W + 8, CARD_H = THUMB_H + 20, GAP = 14, TOP = 30, BOTTOM = 34;
    /** this world as the server names it ("world <tag> <name>"): the tag in its photos' names, and the title's name */
    static @Nullable String tag, worldName;

    @Nullable Screen parent; // the lobby, the pause menu; none once the game has started under it
    private final List<Pic> pics = new ArrayList<>();
    private final DateTimeFormatter day, time;
    private volatile boolean gone;
    private boolean loading;
    private int open = -1, fullW, fullH, fullTicket; // the photo shown big, and its picture once it's in
    private long openAt, fullAt;
    private float scroll, scrollTo;
    private int[] photo = new int[4]; // where the big one's card is
    private long lastFrame;
    private @Nullable Button folder, done, file, delete, back, prev, next;
    private long deleteAt = -1; // delete asks twice: the first click arms it for 3 seconds

    /** a photo: its file, when it was taken, how crooked it lies, and its thumbnail once it's in */
    private static final class Pic {
        final File file;
        final LocalDateTime when;
        final float tilt;
        volatile List<String> who = List.of(); // who's on it, read with the thumbnail; none for a photo from before the notes
        @Nullable ResourceLocation thumb;
        int w, h;
        long loadedAt;
        float lift; // under the mouse, eased

        Pic(File file, LocalDateTime when, float tilt) {
            this.file = file;
            this.when = when;
            this.tilt = tilt;
        }
    }

    AlbumScreen(@Nullable Screen parent) {
        super(Component.translatable("livinglobby.album"));
        this.parent = parent;
        Locale locale = Locale.forLanguageTag(Minecraft.getInstance().options.languageCode.replace('_', '-'));
        day = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
        time = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale);
        List<File> files = photos();
        for (int i = 0; i < files.size(); i++) pics.add(new Pic(files.get(i), when(files.get(i)), ((files.get(i).getName().hashCode() & 0xFF) / 255f - 0.5f) * 5));
    }

    /** this world's photos, the newest first */
    static List<File> photos() {
        if (tag == null) return List.of();
        String prefix = prefix();
        File[] files = new File(Minecraft.getInstance().gameDirectory, Screenshot.SCREENSHOT_DIR).listFiles((d, n) -> n.startsWith(prefix) && n.endsWith(".png"));
        if (files == null) return List.of();
        Arrays.sort(files, Comparator.comparing(File::getName).reversed());
        return List.of(files);
    }

    private static String prefix() { return "lobby_" + tag + "_"; }

    /** the note Photo writes beside a photo: lobby_<tag>_<date>.json */
    static File note(File photo) { return new File(photo.getParentFile(), photo.getName().replaceFirst("\\.png$", "") + ".json"); }

    /** who's on a photo, by its note; none when it has none (from before the notes) or it doesn't read */
    static List<String> names(File photo) {
        File f = note(photo);
        if (!f.isFile()) return List.of();
        try (Reader r = Files.newBufferedReader(f.toPath())) {
            List<String> out = new ArrayList<>();
            var o = JsonParser.parseReader(r).getAsJsonObject();
            for (JsonElement e : o.getAsJsonArray("players")) out.add(e.getAsString());
            return List.copyOf(out);
        } catch (IOException | RuntimeException e) {
            LOG.warn("[livinglobby] can't read the photo's note {}: {}", f.getName(), e.toString());
            return List.of();
        }
    }

    /** from its name, which says when (Photo); else when the file was written */
    private static LocalDateTime when(File f) {
        String n = f.getName();
        int at = n.startsWith(prefix()) ? prefix().length() : -1;
        if (at >= 0 && n.length() >= at + 19) {
            try {
                return LocalDateTime.parse(n.substring(at, at + 19), NAME);
            } catch (DateTimeParseException ignored) {}
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(f.lastModified()), ZoneId.systemDefault());
    }

    /** the pause menu of a world with photos of its lobby: a small button by "back to game" */
    static void addToPause(net.minecraft.client.gui.screens.Screen screen, List<? extends GuiEventListener> widgets, java.util.function.Consumer<net.minecraft.client.gui.components.AbstractWidget> add) {
        if (!(screen instanceof PauseScreen pause) || !Gfx.pauseMenu(pause) || photos().isEmpty()) return;
        for (GuiEventListener l : widgets) {
            if (l instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("menu.returnToGame")) {
                //? if <1.21 {
                /*Button album = Button.builder(Component.translatable("livinglobby.album"), b2 -> Minecraft.getInstance().setScreen(new AlbumScreen(pause)))
                        .size(20, 20).build();*/
                //?} else {
                SpriteIconButton album = SpriteIconButton.builder(Component.translatable("livinglobby.album"), x -> Minecraft.getInstance().setScreen(new AlbumScreen(pause)), true)
                        .sprite(SPRITE, 16, 16).size(20, 20).build(); // 16 in 20: 2 on every side, as even as the campfire
                //?}
                album.setPosition(b.getX() + b.getWidth() + 4, b.getY());
                album.setTooltip(Tooltip.create(Component.translatable("livinglobby.album")));
                add.accept(album);
                return;
            }
        }
    }

    @Override
    protected void init() {
        int y = height - 27;
        folder = addRenderableWidget(Button.builder(Component.translatable("livinglobby.album.folder"), b -> Gfx.open(new File(minecraft.gameDirectory, Screenshot.SCREENSHOT_DIR)))
                .bounds(width / 2 - 154, y, 150, 20).build());
        done = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 + 4, y, 150, 20).build());
        file = addRenderableWidget(Button.builder(Component.translatable("livinglobby.album.open"), b -> { if (open >= 0) Gfx.open(pics.get(open).file); })
                .bounds(width / 2 - 154, y, 100, 20).build());
        delete = addRenderableWidget(Button.builder(Component.translatable("livinglobby.album.delete"), b -> delete()).bounds(width / 2 - 50, y, 100, 20).build());
        back = addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> show(-1)).bounds(width / 2 + 54, y, 100, 20).build());
        int my = TOP + (height - TOP - BOTTOM) / 2 - 10;
        prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> flip(-1)).bounds(8, my, 20, 20).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), b -> flip(1)).bounds(width - 28, my, 20, 20).build());
        mode();
        scrollTo = Mth.clamp(scrollTo, 0, maxScroll()); // the window may have changed
        if (!loading) {
            loading = true;
            load();
        }
    }

    /** the grid's buttons, or the big photo's */
    private void mode() {
        boolean big = open >= 0;
        for (var b : List.of(folder, done)) Gfx.visible(b, !big);
        for (var b : List.of(file, delete, back)) Gfx.visible(b, big);
        for (var b : List.of(prev, next)) Gfx.visible(b, big && pics.size() > 1);
    }

    /** the thumbnails, one after another on the io threads, each into the grid as soon as it's read */
    private void load() {
        Minecraft mc = Minecraft.getInstance();
        List<Pic> list = List.copyOf(pics);
        Util.ioPool().execute(() -> {
            for (int i = 0; i < list.size() && !gone; i++) {
                Pic p = list.get(i);
                ResourceLocation id = LivingLobby.id("album/" + i);
                p.who = names(p.file);
                try (InputStream in = Files.newInputStream(p.file.toPath()); NativeImage img = NativeImage.read(in)) {
                    NativeImage small = crop(img, THUMB_W * 3, THUMB_H * 3); // sharp up to a gui scale of 3
                    int w = img.getWidth(), h = img.getHeight();
                    mc.execute(() -> {
                        if (gone) {
                            small.close();
                            return;
                        }
                        Gfx.texture(id, small, true); // drawn smaller than it is: smooth, not pixel-sampled
                        p.thumb = id;
                        p.w = w;
                        p.h = h;
                        p.loadedAt = Util.getMillis();
                    });
                } catch (IOException | RuntimeException e) {
                    LOG.warn("[livinglobby] can't read the photo {}: {}", p.file.getName(), e.toString());
                }
            }
        });
    }

    /** the middle of the picture at the card's shape, scaled down to w by h */
    private static NativeImage crop(NativeImage img, int w, int h) {
        int iw = img.getWidth(), ih = img.getHeight();
        int cw = Math.min(iw, Math.round(ih * w / (float) h)), ch = Math.min(ih, Math.round(iw * h / (float) w));
        NativeImage out = new NativeImage(w, h, false);
        img.resizeSubRectTo((iw - cw) / 2, (ih - ch) / 2, cw, ch, out);
        return out;
    }

    /** one photo big (its whole picture read in now), or -1: back to the grid */
    private void show(int i) {
        open = i;
        disarm();
        openAt = Util.getMillis();
        fullTicket++;
        fullW = 0;
        Gfx.release(FULL);
        mode();
        if (i < 0) return;
        int ticket = fullTicket;
        File f = pics.get(i).file;
        Util.ioPool().execute(() -> {
            try (InputStream in = Files.newInputStream(f.toPath())) {
                NativeImage img = NativeImage.read(in);
                minecraft.execute(() -> {
                    if (gone || ticket != fullTicket) {
                        img.close();
                        return;
                    }
                    fullW = img.getWidth();
                    fullH = img.getHeight();
                    Gfx.texture(FULL, img, true);
                    fullAt = Util.getMillis();
                });
            } catch (IOException | RuntimeException e) {
                LOG.warn("[livinglobby] can't read the photo {}: {}", f.getName(), e.toString());
            }
        });
    }

    /** the big one's delete: the first click arms it, a second within 3 seconds deletes the file and its note (this player's own copy) */
    private void delete() {
        if (open < 0) return;
        if (Util.getMillis() - deleteAt > 3000) {
            deleteAt = Util.getMillis();
            delete.setMessage(Component.translatable("livinglobby.album.delete.sure").withStyle(ChatFormatting.RED));
            return;
        }
        int at = open;
        Pic p = pics.get(at);
        try {
            Files.deleteIfExists(p.file.toPath());
            Files.deleteIfExists(note(p.file).toPath());
        } catch (IOException e) {
            LOG.warn("[livinglobby] couldn't delete the photo {}: {}", p.file.getName(), e.toString());
            disarm();
            return;
        }
        LOG.info("[livinglobby] deleted the photo {}", p.file.getName());
        pics.remove(at);
        if (p.thumb != null) Gfx.release(p.thumb);
        show(pics.isEmpty() ? -1 : Math.min(at, pics.size() - 1));
        scrollTo = Mth.clamp(scrollTo, 0, maxScroll());
    }

    private void disarm() {
        deleteAt = -1;
        if (delete != null) delete.setMessage(Component.translatable("livinglobby.album.delete"));
    }

    private void flip(int dir) {
        if (open >= 0 && pics.size() > 1) show(Math.floorMod(open + dir, pics.size()));
    }

    // ---------------------------------------------------------------- drawing

    //? if >=26.4 {
    /*@Override
    public void extractRenderState(GuiGraphics g) { render(g, g.mouseX(), g.mouseY(), g.partialTicks()); }
    *///?}

    //? if >=26 && <26.4
    /*@Override public void extractRenderState(GuiGraphics g, int mx, int my, float pt) { render(g, mx, my, pt); }*/
    //? if <26
    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        if (deleteAt >= 0 && Util.getMillis() - deleteAt > 3000) disarm(); // the second click didn't come
        super.render(g, mx, my, partialTick);
        Component head = worldName == null ? title : Component.translatable("livinglobby.album.of", worldName);
        if (open >= 0) head = Component.translatable("livinglobby.album.counter", head, open + 1, pics.size());
        g.drawCenteredString(font, head, width / 2, 12, 0xFFFFFF);
    }

    /** the game's own in-world backdrop, then the photos: under the buttons */
    //? if >=26.4 {
    /*@Override
    public void extractBackground(GuiGraphics g) { renderBackground(g, g.mouseX(), g.mouseY(), g.partialTicks()); }
    *///?}

    //? if >=26 && <26.4
    /*@Override public void extractBackground(GuiGraphics g, int mx, int my, float pt) { renderBackground(g, mx, my, pt); }*/
    //? if <1.21 {
    /*@Override public void renderBackground(GuiGraphics g) { renderBackground(g, 0, 0, 0); }*/
    //?} else if <26
    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
        super.renderBackground(g, mx, my, partialTick);
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (pics.isEmpty()) {
            int y = TOP + (height - TOP - BOTTOM) / 2 - 10;
            g.drawCenteredString(font, Component.translatable("livinglobby.album.empty"), width / 2, y, 0xFFFFFF);
            g.drawCenteredString(font, Component.translatable("livinglobby.album.empty.hint"), width / 2, y + 14, 0xA0A0A0);
            return;
        }
        scroll = Mth.lerp(Math.min(1, dt * 14), scroll, scrollTo);
        mouseX = mx;
        mouseY = my;
        grid(g, open >= 0 ? -1 : mx, my, dt);
        if (open >= 0) big(g, now);
    }

    /** as many across as fit, and no more than there are: a few photos sit in the middle */
    private int cols() { return Math.max(1, Math.min(pics.size(), (width - 40 + GAP) / (CARD_W + GAP))); }

    private int maxScroll() {
        int rows = (pics.size() + cols() - 1) / cols();
        return Math.max(0, rows * (CARD_H + GAP) - GAP + 20 - (height - TOP - BOTTOM));
    }

    /** where card i's middle is on screen */
    private int cardX(int i) {
        int cols = cols();
        return (width - (cols * CARD_W + (cols - 1) * GAP)) / 2 + i % cols * (CARD_W + GAP) + CARD_W / 2;
    }

    private int cardY(int i) {
        int rows = (pics.size() + cols() - 1) / cols(), content = rows * (CARD_H + GAP) - GAP;
        return TOP + Math.max(10, (height - TOP - BOTTOM - content) / 2) + i / cols() * (CARD_H + GAP) + CARD_H / 2 - Math.round(scroll);
    }

    /** the card under the mouse, -1 for none */
    private int cardAt(double mx, double my) {
        if (my < TOP || my >= height - BOTTOM) return -1;
        for (int i = 0; i < pics.size(); i++) if (Math.abs(mx - cardX(i)) < CARD_W / 2f && Math.abs(my - cardY(i)) < CARD_H / 2f) return i;
        return -1;
    }

    private int mouseX, mouseY; // for the names' hover, drawn in the background

    private void grid(GuiGraphics g, int mx, int my, float dt) {
        int over = cardAt(mx, my);
        g.enableScissor(0, TOP, width, height - BOTTOM);
        for (int i = 0; i < pics.size(); i++) {
            Pic p = pics.get(i);
            int cy = cardY(i);
            p.lift = Mth.clamp(p.lift + (i == over ? 9 : -6) * dt, 0, 1);
            if (cy + CARD_H < TOP || cy - CARD_H > height - BOTTOM) continue;
            float l = ease(p.lift);
            card(g, p, cardX(i), cy - 3 * l, p.tilt * (1 - l), 1 + 0.06f * l, 1);
        }
        g.disableScissor();
    }

    /** a white card with the picture in it and the day under it, a little crooked; straightened and lifted under the mouse */
    private void card(GuiGraphics g, Pic p, float cx, float cy, float tilt, float scale, float alpha) {
        Gfx.push(g);
        Gfx.move(g, cx, cy);
        Gfx.turn(g, tilt);
        Gfx.scale(g, scale);
        int x0 = -CARD_W / 2, y0 = -CARD_H / 2;
        Photo.card(g, x0, y0, CARD_W, CARD_H, alpha);
        g.fill(x0 + 4, y0 + 4, x0 + 4 + THUMB_W, y0 + 4 + THUMB_H, Theme.color("photo_placeholder", alpha)); // where the picture goes, till it's in
        if (p.thumb != null) {
            Gfx.blit(g, p.thumb, x0 + 4, y0 + 4, THUMB_W, THUMB_H, 0, 0, THUMB_W * 3, THUMB_H * 3, THUMB_W * 3, THUMB_H * 3,
                    alpha * Mth.clamp((Util.getMillis() - p.loadedAt) / 250f, 0, 1));
        }
        String d = day.format(p.when);
        g.drawString(font, d, -font.width(d) / 2, y0 + CARD_H - 12, Theme.color("polaroid_text", alpha * 0.8f), false);
        Gfx.pop(g);
    }

    /** the one photo, as big as fits, on its card with the day and time under it */
    private void big(GuiGraphics g, long now) {
        float in = ease(Mth.clamp((now - openAt) / 160f, 0, 1));
        Gfx.push(g);
        g.fill(0, TOP - 4, width, height - BOTTOM + 2, Theme.color("shade", in * 0.6f)); // the grid steps back
        Pic p = pics.get(open);
        float ar = p.w > 0 ? p.w / (float) p.h : 16 / 9f;
        int maxW = width - 80, maxH = height - TOP - BOTTOM - 38;
        List<String> who = p.who;
        int names = who.isEmpty() ? 0 : 10; // a line for who's on it
        int pw = Math.min(maxW, Math.round(maxH * ar)), ph = Math.round(pw / ar);
        int cx = width / 2, cy = TOP + (height - TOP - BOTTOM) / 2;
        Gfx.move(g, cx, cy);
        float s = 0.92f + 0.08f * in;
        Gfx.scale(g, s);
        int x0 = -pw / 2 - 5, y0 = -ph / 2 - 9 - names / 2, bw = pw + 10, bh = ph + 24 + names;
        photo = new int[]{cx + x0, cy + y0, cx + x0 + bw, cy + y0 + bh};
        Photo.card(g, x0, y0, bw, bh, in);
        g.fill(x0 + 5, y0 + 5, x0 + 5 + pw, y0 + 5 + ph, Theme.color("photo_placeholder", in));
        if (fullW > 0) {
            Gfx.blit(g, FULL, x0 + 5, y0 + 5, pw, ph, 0, 0, fullW, fullH, fullW, fullH, in * Mth.clamp((now - fullAt) / 200f, 0, 1));
        }
        String when = time.format(p.when);
        g.drawString(font, when, -font.width(when) / 2, y0 + bh - 13 - names, Theme.color("polaroid_text", in * 0.8f), false);
        if (!who.isEmpty()) { // everyone who was in the lobby, cut short to the card (all of them on hover)
            String all = String.join(", ", who), shown = font.width(all) <= pw ? all : font.plainSubstrByWidth(all, pw - font.width("...")) + "...";
            g.drawString(font, shown, -font.width(shown) / 2, y0 + bh - 13, Theme.color("polaroid_text", in * 0.6f), false);
            if (!shown.equals(all) && mouseY >= photo[3] - 14 && mouseY < photo[3] && mouseX >= photo[0] && mouseX < photo[2])
                Gfx.tooltip(g, font, font.split(Component.literal(all), 220), mouseX, mouseY);
        }
        Gfx.pop(g);
    }

    private static float ease(float t) { return 1 - (1 - t) * (1 - t) * (1 - t); }

    // ---------------------------------------------------------------- input

    //? if >=1.21.11 {
    /*@Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean twice) { return mouseClicked(e.x(), e.y(), Gfx.button(e.button())); }
    *///?}

    //? if <1.21.11
    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        if (button != 0) return false;
        if (open >= 0) { // a click off the photo: back to them all
            if (x < photo[0] || x >= photo[2] || y < photo[1] || y >= photo[3]) show(-1);
            return true;
        }
        int i = cardAt(x, y);
        if (i < 0) return false;
        show(i);
        Theme.ui(Sounds.PAGE, 0.25f);
        return true;
    }

    //? if <1.21 {
    /*@Override public boolean mouseScrolled(double x, double y, double amount) { return mouseScrolled(x, y, 0, amount); }*/
    //?} else
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (open >= 0) flip(scrollY > 0 ? -1 : 1);
        else scrollTo = Mth.clamp(scrollTo - (float) scrollY * 30, 0, maxScroll());
        return true;
    }

    //? if >=1.21.11 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) { return keyPressed(e.key(), e.keycode(), e.modifiers()); }
    *///?}

    //? if <1.21.11
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (open >= 0) {
            switch (key) {
                case InputConstants.KEY_ESCAPE -> show(-1);
                case InputConstants.KEY_LEFT -> flip(-1);
                case InputConstants.KEY_RIGHT -> flip(1);
                default -> { return super.keyPressed(key, scan, modifiers); }
            }
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void onClose() { minecraft.setScreen(parent); }

    /** the screen's gone: every picture it read goes too, and whatever's still loading is dropped when it's done */
    @Override
    public void removed() {
        gone = true;
        for (Pic p : pics) if (p.thumb != null) Gfx.release(p.thumb);
        Gfx.release(FULL);
    }

    /** the autotest: how many photos, how many thumbnails are in, and which one is big */
    int count() { return pics.size(); }

    int loaded() { return (int) pics.stream().filter(p -> p.thumb != null).count(); }

    int opened() { return open; }

    List<String> who(int i) { return pics.get(i).who; }

    boolean armed() { return deleteAt >= 0; }

    boolean fullIn() { return fullW > 0; }

    /** the middle of card i (the autotest clicks it) */
    int[] card(int i) { return new int[]{cardX(i), cardY(i)}; }
}
