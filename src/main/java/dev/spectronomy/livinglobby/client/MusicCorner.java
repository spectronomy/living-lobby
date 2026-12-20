package dev.spectronomy.livinglobby.client;

import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.livinglobby.Sounds;
import dev.spectronomy.livinglobby.LivingLobby;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import com.mojang.blaze3d.platform.InputConstants;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * the bottom right corner: a note and the name of what plays, and over it, when the mouse comes near, the import of
 * the player's own music (OwnMusic, MusicImport), the music's volume, a mute and the next track. the volume is the
 * game's own music slider, so it carries into the game. the import opens a panel over the corner, its rows the way
 * the rules' are: from a file, from a link (the row turns into a line to paste it in), the folder, and how far an
 * import is. render thread
 */
final class MusicCorner {
    private static final int SLIDER = 44, ROW = LobbyScreen.RULE;
    private static final ResourceLocation TRACK = LivingLobby.id("music/slider"), FILLED = LivingLobby.id("music/slider_fill"), KNOB = LivingLobby.id("music/knob");
    private static double before = 1; // the volume a mute goes back to
    private float out; // 0 to 1: how far the controls are out
    private boolean dragging;
    private long lastFrame;
    private int importX, muteX, sliderX, nextX, rowY, left, right, baseline; // the last frame's layout, for the mouse
    private boolean panel; // the import's, open over the corner
    private long panelAt;
    private int panelX, panelY, panelW, screenW, screenH;
    private List<Row> rows = List.of();
    private @Nullable EditBox link; // the link's row, being written in
    private @Nullable Font font;

    /** a row of the import's panel: no click, it's only said (how far the import is) */
    private record Row(Component label, Component value, @Nullable Runnable click, @Nullable Component tooltip, String color, float bar) {}

    void render(GuiGraphics g, Font font, int mx, int my, float a, int right, int baseline, Screen screen) {
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        OwnMusic.follow();
        this.font = font;
        screenW = screen.width;
        screenH = screen.height;
        String name = name(CueCamera.track());
        if (name == null || a < 0.02f) { // nothing plays (or the menu is away): nothing to show
            out = 0;
            left = right;
            closePanel();
            return;
        }
        if (font.width(name) > 96) name = font.plainSubstrByWidth(name, 96 - font.width("…")) + "…";
        int nameW = font.width(name);
        this.right = right;
        this.baseline = baseline;
        rowY = baseline - 14;
        nextX = right - 9;
        sliderX = nextX - 5 - SLIDER;
        muteX = sliderX - 5 - 9;
        importX = muteX - 7 - 9;
        left = Math.min(importX, right - nameW - 12);
        boolean near = mx >= left - 6 && mx < right + 6 && my >= rowY - 6 && my < baseline + 12;
        out = Mth.clamp(out + (near || dragging || panel ? 1 : -1) * dt * 7, 0, 1);
        float lit = 0.55f + 0.4f * out;
        LobbyScreen.icon(g, LobbyScreen.NOTE, right - nameW - 12, baseline - 1, "text", a * lit);
        g.drawString(font, name, right - nameW, baseline, Theme.color("text", a * lit), Theme.shadow());
        float o = a * ease(out);
        if (o < 0.02f) return;
        double v = volume().get();
        boolean overImport = hit(mx, my, importX), overMute = hit(mx, my, muteX), overNext = hit(mx, my, nextX), overSlider = overSlider(mx, my);
        Gfx.push(g);
        Gfx.move(g, 0, (1 - ease(out)) * 4); // they rise into place
        LobbyScreen.icon(g, LobbyScreen.IMPORT, importX, rowY, "text", o * (overImport || panel ? 1 : 0.7f));
        LobbyScreen.icon(g, v > 0 ? LobbyScreen.SPEAKER : LobbyScreen.MUTED, muteX, rowY, "text", o * (overMute ? 1 : 0.7f));
        int sy = rowY + 4, k = sliderX + (int) Math.round(v * SLIDER);
        Theme.sprite(g, TRACK, sliderX, sy, SLIDER, 1, o);
        Theme.reveal(g, FILLED, sliderX, sy, SLIDER, 1, sliderX, k, o);
        Theme.sprite(g, KNOB, k - 1, sy - 3, 2, 7, o * (overSlider || dragging ? 1 : 0.85f));
        LobbyScreen.icon(g, LobbyScreen.NEXT, nextX, rowY, "text", o * (overNext ? 1 : 0.7f));
        Gfx.pop(g);
        if (panel) panel(g, font, mx, my, a);
        if (out < 0.9f) return;
        if (overImport && !panel) Gfx.tooltip(g, font, Component.translatable("livinglobby.music.import"), mx, my);
        else if (overMute) Gfx.tooltip(g, font, Component.translatable(v > 0 ? "livinglobby.music.mute" : "livinglobby.music.unmute"), mx, my);
        else if (overSlider || dragging) Gfx.tooltip(g, font, Component.translatable("livinglobby.music.volume", Math.round(v * 100)), mx, my);
        else if (overNext) Gfx.tooltip(g, font, Component.translatable("livinglobby.music.next"), mx, my);
    }

    boolean mouseClicked(double mx, double my, int button) {
        if (panel) {
            int i = rowAt(mx, my);
            if (i >= 0) {
                Row r = rows.get(i);
                if (button == 0 && r.click != null && !(i == 1 && link != null)) {
                    closeLink();
                    r.click.run();
                    click();
                }
                return true;
            }
            if (!hit(mx, my, importX)) closePanel(); // a click elsewhere puts it away, and goes on to what's there
        }
        if (out < 0.5f || button != 0) return false;
        if (hit(mx, my, importX)) {
            if (panel) closePanel();
            else {
                panel = true;
                panelAt = Util.getMillis();
            }
            click();
            return true;
        }
        if (hit(mx, my, muteX)) {
            OptionInstance<Double> v = volume();
            if (v.get() > 0) {
                before = v.get();
                v.set(0.0);
            } else v.set(before > 0 ? before : 1);
            Minecraft.getInstance().options.save();
            click();
            return true;
        }
        if (hit(mx, my, nextX)) {
            if (OwnMusic.nextTrack()) click();
            return true;
        }
        if (overSlider(mx, my)) {
            dragging = true;
            slide(mx);
            return true;
        }
        return false;
    }

    boolean mouseDragged(double mx) {
        if (!dragging) return false;
        slide(mx);
        return true;
    }

    void mouseReleased() {
        if (!dragging) return;
        dragging = false;
        Minecraft.getInstance().options.save();
    }

    /** the wheel over the corner turns the music up or down */
    boolean mouseScrolled(double mx, double my, double delta) {
        if (out < 0.5f || mx < left - 6 || mx >= right + 6 || my < rowY - 6 || my >= baseline + 12) return false;
        volume().set(Mth.clamp(Math.round((volume().get() + Math.signum(delta) * 0.05) * 20) / 20.0, 0, 1));
        Minecraft.getInstance().options.save();
        return true;
    }

    // ---------------------------------------------------------------- the import's panel

    private void panel(GuiGraphics g, Font font, int mx, int my, float a) {
        rows = rows();
        float t = Mth.clamp((Util.getMillis() - panelAt) / 140f, 0, 1), e = 1 - (1 - t) * (1 - t), pa = a * e;
        panelW = 0;
        for (Row r : rows) panelW = Math.max(panelW, font.width(r.label) + (r.value.getString().isEmpty() ? 0 : 12 + font.width(r.value)) + 12);
        panelW = Mth.clamp(panelW, 150, 240);
        panelX = right - panelW;
        int bottom = rowY - 6;
        if (panelX < screenW / 2 + 84) bottom = Math.min(bottom, screenH - 50); // a narrow screen: over the start button's end (LobbyScreen's, 160 wide, 46 up), not on it
        panelY = bottom - (rows.size() * ROW + 4);
        if (pa < 0.02f) return;
        Gfx.push(g);
        Gfx.over(g, 0, (1 - e) * 4, 200); // rises into place, over the text under it
        Theme.sprite(g, LobbyScreen.PANEL, panelX, panelY, panelW, rows.size() * ROW + 4, pa);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int x = panelX + 2, y = panelY + 2 + i * ROW, w = panelW - 4, ty = y + (ROW - 8) / 2;
            boolean over = r.click != null && rowAt(mx, my) == i, typing = i == 1 && link != null;
            if (over || typing) Theme.sprite(g, LobbyScreen.ROW, x, y, w, ROW, pa);
            if (typing) { // the line to paste the link in, over its row
                link.setX(x + 4);
                link.setY(ty);
                link.setWidth(w - 8);
                Gfx.draw(link, g, mx, my);
                if (link.getValue().isEmpty()) g.drawString(font, tr("link.hint"), x + 4 + font.width("_") + 2, ty, Theme.color("text_off", pa), Theme.shadow()); // the game's hint hides while it's focused
                continue;
            }
            boolean said = r.click == null && i > 2; // how far an import is: not a thing to click, but not off either
            g.drawString(font, r.label, x + 4, ty, Theme.color(r.click != null || said ? "text" : "text_off", pa * 0.85f), Theme.shadow());
            Component v = r.value;
            int room = w - 20 - font.width(r.label);
            if (font.width(v) > room) v = Component.literal(font.plainSubstrByWidth(v.getString(), Math.max(0, room - font.width("…"))) + "…");
            g.drawString(font, v, x + w - 4 - font.width(v), ty, Theme.color(r.click != null || said ? r.color : "text_off", pa), Theme.shadow());
            if (r.bar >= 0) { // the download's bar, along the row's foot
                Theme.sprite(g, TRACK, x + 4, y + ROW - 2, w - 8, 1, pa);
                Theme.reveal(g, FILLED, x + 4, y + ROW - 2, w - 8, 1, x + 4, x + 4 + Math.round(r.bar * (w - 8)), pa);
            }
            if (rowAt(mx, my) == i && r.tooltip != null) Gfx.tooltip(g, font, r.tooltip, mx, my);
        }
        Gfx.pop(g);
    }

    /** from a file, from a link, the folder; then how far an import is (or the tools' question) */
    private List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        MusicImport.Stage s = MusicImport.stage();
        boolean free = !MusicImport.busy() && s != MusicImport.Stage.ASKING;
        rows.add(new Row(tr("file"), Component.literal(".mp3, .ogg"), free ? MusicImport::pick : null, tr("file.info"), "text", -1));
        rows.add(new Row(tr("link"), Component.literal("YouTube, SoundCloud"), free ? this::openLink : null, tr("link.info"), "text", -1));
        rows.add(new Row(tr("folder"), Component.empty(), MusicCorner::openFolder, null, "text", -1));
        switch (s) {
            case ASKING -> {
                rows.add(new Row(tr("tools"), Component.translatable("livinglobby.music.import.mb", Math.max(1, Math.round(MusicImport.size() / 1048576.0))), null, tr("tools.info"), "text", -1));
                rows.add(new Row(tr("tools.yes"), Component.empty(), MusicImport::agree, tr("tools.info"), "text", -1));
                rows.add(new Row(tr("cancel"), Component.empty(), MusicImport::cancel, null, "text", -1));
            }
            case TOOLS, FETCHING, CONVERTING -> {
                float p = MusicImport.progress();
                String what = s == MusicImport.Stage.TOOLS ? "tools.loading" : s == MusicImport.Stage.FETCHING ? "fetching" : "converting";
                rows.add(new Row(tr(what), Component.literal(p < 0 ? "…" : Math.round(p * 100) + "%"), null, null, "text", Math.max(0, p)));
                rows.add(new Row(tr("cancel"), Component.empty(), MusicImport::cancel, null, "text", -1));
            }
            case DONE -> rows.add(new Row(tr("done"), MusicImport.detail(), null, MusicImport.detail(), "text", -1));
            case FAILED -> rows.add(new Row(tr("failed"), MusicImport.detail(), null, MusicImport.detail(), "danger", -1));
            default -> {}
        }
        return rows;
    }

    private static Component tr(String key) { return Component.translatable("livinglobby.music.import." + key); }

    private int rowAt(double mx, double my) {
        if (!panel || mx < panelX + 2 || mx >= panelX + panelW - 2 || my < panelY + 2) return -1;
        int i = (int) ((my - panelY - 2) / ROW);
        return i < rows.size() ? i : -1;
    }

    /** the link's row turns into a line to paste it in: enter fetches it, esc leaves it */
    private void openLink() {
        if (font == null) return;
        link = new EditBox(font, 0, 0, 100, 9, tr("link"));
        link.setBordered(false);
        link.setMaxLength(2048);
        link.setTextColor(Theme.color("text", 1));
        link.setFocused(true);
    }

    private void closeLink() { link = null; }

    void closePanel() {
        panel = false;
        closeLink();
    }

    /** the link's line has every key; esc puts the panel away */
    boolean keyPressed(int key, int scan, int modifiers, boolean again) {
        if (link != null) {
            if (key == InputConstants.KEY_ESCAPE) {
                if (!again) closeLink();
            } else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                if (!again) {
                    MusicImport.link(link.getValue());
                    closeLink();
                }
            } else Gfx.key(link, key, scan, modifiers);
            return true;
        }
        if (panel && key == InputConstants.KEY_ESCAPE) {
            if (!again) closePanel();
            return true;
        }
        return false;
    }

    boolean typing() { return link != null; }

    /** what's in the link's line, null: it isn't open (the autotest) */
    @Nullable String typed() { return link == null ? null : link.getValue(); }

    boolean charTyped(char c, int modifiers) { return link != null && Gfx.typed(link, c, modifiers); }

    boolean panelOpen() { return panel; }

    /** the panel's rows as the screen has them, the last frame's (the autotest clicks one) */
    int[] rowCenter(int i) { return new int[]{panelX + panelW / 2, panelY + 2 + i * ROW + ROW / 2}; }

    private static void openFolder() {
        try {
            Files.createDirectories(OwnMusic.folder());
            Gfx.open(OwnMusic.folder().toFile());
        } catch (IOException ignored) { // a folder that can't be made: nothing to open
        }
    }

    private void slide(double mx) { volume().set(Mth.clamp((mx - sliderX) / SLIDER, 0, 1)); }

    private boolean hit(double mx, double my, int x) { return mx >= x - 2 && mx < x + 11 && my >= rowY - 2 && my < rowY + 11; }

    private boolean overSlider(double mx, double my) { return mx >= sliderX - 3 && mx < sliderX + SLIDER + 3 && my >= rowY - 2 && my < rowY + 11; }

    private static OptionInstance<Double> volume() { return Minecraft.getInstance().options.getSoundSourceOptionInstance(SoundSource.MUSIC); }

    private static void click() { Theme.ui(Sounds.CLICK, 0.5f); }

    private static float ease(float t) { return 1 - (1 - t) * (1 - t) * (1 - t); }

    /** minecraft:music/menu/moog_city_2 is "Moog City 2"; the player's own goes by its file's name */
    static @Nullable String name(@Nullable ResourceLocation track) {
        if (track == null) return null;
        String own = OwnMusic.name(track);
        if (own != null) return own;
        String p = track.getPath();
        StringBuilder out = new StringBuilder();
        for (String w : p.substring(p.lastIndexOf('/') + 1).split("_")) {
            if (w.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        }
        return out.toString();
    }
}
