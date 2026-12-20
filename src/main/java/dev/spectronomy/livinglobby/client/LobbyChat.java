package dev.spectronomy.livinglobby.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.LivingLobby;
import dev.spectronomy.livinglobby.mixin.ChatComponentAccessor;
import net.minecraft.Util;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * the lobby's own chat, a small corner of the screen instead of the game's wide one: the game's messages (it keeps
 * them, this just shows them) and the game's sending. closed, new lines slide in and fade after ten seconds; open (T,
 * or / for a command), there's an input under them with the history, the command suggestions and clickable links, as
 * in the game's chat screen. names get a color of their own, and with Chat Heads installed every message its sender's
 * face. render thread
 */
final class LobbyChat {
    static final int LINE = 9, INPUT = 14;
    private static final int FADE = 30; // gui ticks a closed chat fades a line at the end of its time (Config)
    private static final ResourceLocation PANEL = LivingLobby.id("chat"), STRIP = LivingLobby.id("chat_line"), INPUT_BOX = LivingLobby.id("chat_input");
    private static final Pattern ANGLE = Pattern.compile("<\uFFFC?([A-Za-z0-9_]{1,16})(?: [^<>]{1,8})?> "); // a server that writes chat itself; chat heads' head in front, figura's mark after
    private static final Map<GuiMessage, Long> SEEN = new WeakHashMap<>(); // when a message first showed: its slide in
    private static final Map<String, ResourceLocation> SKINS = new HashMap<>(); // by name, for those who already left
    private static String draft = ""; // what was typed when a click elsewhere closed it
    private final Minecraft mc;
    private final LobbyScreen screen;
    private final Font font;
    private final boolean heads = dev.spectronomy.livinglobby.Platform.isLoaded("chat_heads");
    private final Map<GuiMessage, Wrapped> wrapped = new WeakHashMap<>();
    private final List<Drawn> drawn = new ArrayList<>(); // the last frame's lines and where, for the mouse
    private @Nullable EditBox input;
    private @Nullable CommandSuggestions suggestions;
    private int x, bottom, width, top; // set by the screen every frame (place)
    private int scroll, historyPos;
    private String historyBuffer = "";
    private boolean swallow; // the T that opened it comes after as a typed letter
    private float rise; // how far the lines still have to go up after new ones came in
    private long lastFrame;
    private @Nullable GuiMessage newest;

    /** a message cut to the chat's width, and who sent it */
    private record Wrapped(int width, List<FormattedCharSequence> lines, @Nullable String sender, @Nullable UUID id) {}

    private record Row(GuiMessage message, Wrapped wrapped, int line, float alpha) {}

    private record Drawn(Wrapped wrapped, int line, int y) {}

    LobbyChat(LobbyScreen screen, Minecraft mc) {
        this.screen = screen;
        this.mc = mc;
        this.font = Theme.font();
    }

    /** where it sits: its left edge, the bottom of its input, its width, and how high its lines may go */
    void place(int x, int bottom, int width, int top) {
        this.x = x;
        this.bottom = bottom;
        this.width = width;
        this.top = top;
        if (input != null) {
            input.setX(x + 4);
            input.setY(bottom - INPUT + 3);
            input.setWidth(width - 8);
        }
    }

    boolean isOpen() { return input != null; }

    /** opened by a key: that key's letter comes in right after it, and mustn't land in the input */
    void openByKey(String text) {
        open(text);
        swallow = true;
    }

    void open(String text) {
        if (input == null) {
            if (chatUsed == 0) chatUsed = Util.getMillis();
            input = new EditBox(Theme.input(), x + 4, bottom - INPUT + 3, width - 8, 10, Component.translatable("chat.editBox"));
            input.setMaxLength(256);
            input.setBordered(false);
            input.setResponder(s -> {
                suggestions.setAllowSuggestions(true);
                suggestions.updateCommandInfo();
            });
            suggestions = new CommandSuggestions(mc, screen, input, font, false, false, 1, 10, true, 0xD0000000);
            //? if >=1.21
            suggestions.setAllowHiding(false);
            historyPos = mc.gui.getChat().getRecentChat().size();
            historyBuffer = "";
        }
        input.setValue(text.isEmpty() ? draft : text);
        draft = "";
        input.setFocused(true);
        screen.setFocused(input);
        suggestions.updateCommandInfo();
    }

    /** keep: what's typed waits for next time (a click elsewhere), else it's gone (esc, or sent) */
    void close(boolean keep) {
        if (input == null) return;
        draft = keep ? input.getValue() : "";
        if (screen.getFocused() == input) screen.setFocused(null);
        input = null;
        suggestions = null;
        scroll = 0;
    }

    /** a link that suggests a command, or a name shift-clicked: into the input */
    void insert(String text, boolean overwrite) {
        if (input == null) open("");
        if (overwrite) input.setValue(text);
        else input.insertText(text);
    }

    /** the game's chat screen's sending: the same trimming, the history, and a command if it starts with / */
    private void send() {
        String msg = StringUtil.trimChatMessage(StringUtils.normalizeSpace(input.getValue().trim()));
        close(false);
        if (msg.isEmpty() || mc.player == null) return;
        mc.gui.getChat().addRecentChat(msg);
        if (msg.startsWith("/")) mc.player.connection.sendCommand(msg.substring(1));
        else mc.player.connection.sendChat(msg);
    }

    private void history(int dir) {
        List<String> recent = mc.gui.getChat().getRecentChat();
        int i = Mth.clamp(historyPos + dir, 0, recent.size());
        if (i == historyPos) return;
        if (historyPos == recent.size()) historyBuffer = input.getValue();
        input.setValue(i == recent.size() ? historyBuffer : recent.get(i));
        suggestions.setAllowSuggestions(false);
        historyPos = i;
    }

    // ---------------------------------------------------------------- drawing

    void render(GuiGraphics g, int mx, int my, float a) {
        swallow = false;
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        List<GuiMessage> all = ((ChatComponentAccessor) mc.gui.getChat()).livinglobby$messages();
        boolean open = input != null;
        // what's new pushes the rest up, smoothly
        GuiMessage first = all.isEmpty() ? null : all.get(0);
        if (first != newest) {
            if (newest != null) for (GuiMessage m : all) {
                if (m == newest) break;
                rise += wrap(m).lines.size() * LINE;
            }
            newest = first;
        }
        rise = rise < 0.1f ? 0 : rise * (float) Math.exp(-dt * 12);
        int linesBottom = bottom - INPUT - 3;
        int max = Math.max(0, Math.min(open ? 20 : 7, (linesBottom - top) / LINE));
        int ticks = mc.gui.getGuiTicks(), need = max + (open ? scroll : 0) + 1, life = Config.CHAT_TIME.get() * 20; // gui ticks a closed chat shows a line
        List<Row> rows = new ArrayList<>();
        for (GuiMessage m : all) {
            int age = ticks - m.addedTime();
            if (!open && age >= life || rows.size() >= need) break;
            Wrapped w = wrap(m);
            float fade = open ? 1 : Mth.clamp((life - age) / (float) FADE, 0, 1);
            for (int i = w.lines.size() - 1; i >= 0; i--) rows.add(new Row(m, w, i, fade));
        }
        if (open) scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - max));
        int from = open ? scroll : 0, shown = Math.min(max, rows.size() - from);
        if (open) { // one quiet panel behind it all
            int panelTop = Math.round(linesBottom - shown * LINE - 3 + Math.min(rise, shown * LINE));
            int y0 = Math.min(panelTop, bottom - INPUT - 3);
            Theme.sprite(g, PANEL, x, y0, width, bottom - y0, a);
        }
        drawn.clear();
        g.enableScissor(x, top, x + width, linesBottom + 1);
        for (int k = from; k < Math.min(rows.size(), from + max + 1); k++) {
            Row r = rows.get(k);
            float slot = linesBottom - (k - from + 1) * LINE + rise;
            float alpha = a * r.alpha;
            if (k >= from + max) alpha *= Mth.clamp(rise / LINE, 0, 1); // the one leaving at the top, while they rise
            long seen = SEEN.computeIfAbsent(r.message, m -> now);
            float in = 1 - (float) Math.pow(1 - Mth.clamp((now - seen) / 220f, 0, 1), 3);
            alpha *= in;
            if (alpha < 0.02f) continue;
            int y = Math.round(slot);
            ResourceLocation skin = heads ? skin(r.wrapped) : null;
            int indent = skin != null ? 10 : 0; // room for a face only where there's one: the rest sit at the edge
            if (!open) { // each message on a soft strip of its own, as wide as its text, so it reads on a bright sky
                int w = 0;
                for (FormattedCharSequence s : r.wrapped.lines) w = Math.max(w, font.width(s));
                Theme.sprite(g, STRIP, x, y - 1, 4 + indent + w + 4, LINE, alpha);
            }
            Gfx.push(g);
            Gfx.move(g, (1 - in) * -6, 0);
            if (skin != null && r.line == 0) Gfx.face(g, skin, x + 4, y, 8, alpha);
            g.drawString(font, r.wrapped.lines.get(r.line), x + 4 + indent, y, Theme.color("chat_text", alpha), Theme.shadow());
            Gfx.pop(g);
            drawn.add(new Drawn(r.wrapped, r.line, y));
        }
        g.disableScissor();
        int ty = bottom - INPUT + 3;
        if (!open) {
            if (Config.HINT.get()) {
                int kx = hint(g, mc.options.keyChat.getTranslatedKeyMessage(), "livinglobby.hint.chat", chatUsed, x + 4, ty, a);
                if (!EmoteWheel.KEY.isUnbound() && LobbyScreen.info.wheel())
                    hint(g, EmoteWheel.KEY.getTranslatedKeyMessage(), "livinglobby.hint.emotes", wheelUsed, kx + 8, ty, a);
            }
            return;
        }
        Theme.sprite(g, INPUT_BOX, x, bottom - INPUT, width, INPUT, a);
        Gfx.draw(input, g, mx, my);
        if (input.getValue().isEmpty()) g.drawString(font, Component.translatable("livinglobby.chat.placeholder"), input.getX() + 1, ty, Theme.color("text", a * 0.4f), false);
        Style s = styleAt(mx, my);
        if (s != null) Gfx.hover(g, font, s, mx, my);
        // the suggestions think the input sits at the very bottom, as in the game's chat screen: moved up to ours
        int dy = dy();
        Gfx.push(g);
        Gfx.over(g, 0, dy, 200); // over the lines, as in the game's chat screen
        Gfx.draw(suggestions, g, mx, my - dy);
        Gfx.pop(g);
    }

    /** when the chat and the wheel were first opened this run (0: not yet): their hints fade to a trace a few seconds on */
    static long chatUsed, wheelUsed;

    /** a key in a frame, like the lobby's buttons, and what it does; returns where it ends */
    private int hint(GuiGraphics g, Component key, String what, long used, int x, int y, float a) {
        // shortcut: forgotten when the game restarts, so a returning player sees it once a run
        float faded = used == 0 ? 1 : 1 - 0.75f * Mth.clamp((Util.getMillis() - used - 4000) / 1000f, 0, 1);
        float k = a * faded;
        if (k < 0.02f) return x;
        int gw = font.width(key) - 1; // the font's width counts the gap after the last glyph
        int w = Math.max(11, gw + 6);
        if ((w - gw) % 2 != 0) w++; // even room on both sides, or it sits a pixel left
        LobbyScreen.frame(g, font, "button", x, y - 2, w, 11, Component.empty(), null, k * 0.8f, 0, false, true);
        g.drawString(font, key, x + (w - gw) / 2, y, Theme.color("button_text", k * 0.8f), Theme.shadow());
        Component label = Component.translatable(what);
        g.drawString(font, label, x + w + 4, y, Theme.color("text", k * 0.55f), Theme.shadow());
        return x + w + 4 + font.width(label);
    }

    private int dy() { return input.getY() - (screen.height - 12); }

    /** the message cut to width, its sender found, a player's line laid out as name then words */
    private Wrapped wrap(GuiMessage m) {
        int w = Math.max(20, width - 8 - (heads ? 10 : 0));
        Wrapped c = wrapped.get(m);
        if (c != null && c.width == w) return c;
        Component content = m.content();
        String sender = null;
        UUID id = null;
        if (content.getContents() instanceof TranslatableContents t && t.getArgs().length > 0 && t.getArgs()[0] instanceof Component name
                && (t.getKey().startsWith("chat.type.") || t.getKey().startsWith("multiplayer.player."))) {
            sender = name.getString();
            id = uuid(name);
            if (t.getKey().equals("chat.type.text") && t.getArgs().length == 2) content = talk(name, t.getArgs()[1]);
        } else {
            Matcher mm = ANGLE.matcher(content.getString());
            if (mm.lookingAt()) { // "<name> words" another mod has rebuilt (Figura does)
                sender = mm.group(1);
                content = unbracket(content, sender);
            }
        }
        c = new Wrapped(w, ComponentRenderUtils.wrapComponents(content, w, font), sender, id);
        wrapped.put(m, c);
        return c;
    }

    /** "name words": the name in a color of its own (a team's color wins), no brackets */
    private static Component talk(Component name, Object words) {
        return Component.empty()
                .append(Component.empty().withStyle(s -> s.withColor(nameColor(name.getString()))).append(name))
                .append(" ")
                .append(words instanceof Component c ? c : Component.literal(String.valueOf(words)));
    }

    /** a name's own color, the same every time: its team's (the scoreboard's), else a soft hue from the name */
    static int nameColor(String name) { return nameColor(name, Config.COLORS.get()); }

    static int nameColor(String name, boolean colors) {
        int team = teamColor(name);
        if (team >= 0) return team;
        return colors ? Mth.hsvToRgb((name.hashCode() & 0xFFFF) / 65535f, Mth.clamp(Theme.number("name_saturation", 0.42f), 0, 1), Mth.clamp(Theme.number("name_brightness", 1), 0, 1))
                : Theme.color("text") & 0xFFFFFF;
    }

    /** "<name> words", however it's built: the name in its color (a team's wins) without the brackets, the rest as it was.
     * what another mod put inside the brackets stays (figura's mark), but chat heads' own head goes: ours is drawn */
    static Component unbracket(Component line, String name) {
        MutableComponent out = Component.empty();
        int color = nameColor(name), n = Math.max(name.length(), line.getString().indexOf('>') - 1); // up to the ">", whatever's in between
        int[] at = {0}; // where this piece starts in the whole line
        //? if <26 {
        line.visit((style, text) -> {
        //?} else
        /*line.visit((style, text) -> {*/
            int from = at[0];
            at[0] += text.length();
            piece(out, text.replace('\uFFFC', '\u0000'), from, 1, n + 1, style.getColor() != null ? style : style.withColor(color)); // "<" goes, the name stays
            piece(out, text, from, n + 2, Integer.MAX_VALUE, style); // ">" goes, " words" stay
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /** the part of text, which starts at from in the line, that falls between a and b of the line */
    private static void piece(MutableComponent out, String text, int from, int a, int b, Style style) {
        int i = Math.max(0, a - from), j = (int) Math.min(text.length(), (long) b - from);
        String t = i < j ? text.substring(i, j).replace("\u0000", "") : "";
        if (!t.isEmpty()) out.append(Component.literal(t).withStyle(style));
    }

    /** the sender's id, from the name's hover (the game puts the player there) */
    private static @Nullable UUID uuid(Component c) {
        HoverEvent h = c.getStyle().getHoverEvent();
        //? if <1.21.11 {
        HoverEvent.EntityTooltipInfo e = h == null ? null : h.getValue(HoverEvent.Action.SHOW_ENTITY);
        if (e != null) return e.id;
        //?} else
        /*if (h instanceof HoverEvent.ShowEntity(var e)) return e.uuid;*/
        for (Component s : c.getSiblings()) {
            UUID id = uuid(s);
            if (id != null) return id;
        }
        return null;
    }

    private @Nullable ResourceLocation skin(Wrapped w) {
        ClientPacketListener c = mc.getConnection();
        PlayerInfo p = c == null ? null : w.id != null ? c.getPlayerInfo(w.id) : w.sender != null ? c.getPlayerInfo(w.sender) : null;
        if (p != null) return Gfx.skin(p);
        ResourceLocation known = w.sender == null ? null : SKINS.get(w.sender);
        return known != null ? known : w.id != null ? Gfx.defaultSkin(w.id) : null;
    }

    /** the screen's player list tells it everyone's skin, so a face still shows on the line of someone who left */
    static void remember(PlayerInfo p) { SKINS.put(p.getProfile().getName(), Gfx.skin(p)); }

    private @Nullable Style styleAt(double mx, double my) {
        if (input == null || mx < x || mx >= x + width) return null;
        for (Drawn r : drawn) {
            if (my >= r.y - 1 && my < r.y + LINE - 1)
                return Gfx.styleAt(font, r.wrapped.lines.get(r.line), x + 4 + (heads && skin(r.wrapped) != null ? 10 : 0), r.y, mx, my);
        }
        return null;
    }

    // ---------------------------------------------------------------- input

    boolean keyPressed(int key, int scan, int mods) {
        if (input == null) return false;
        if (Gfx.key(suggestions, key, scan, mods)) return true;
        switch (key) {
            case InputConstants.KEY_ESCAPE -> close(false);
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> send();
            case InputConstants.KEY_UP -> history(-1);
            case InputConstants.KEY_DOWN -> history(1);
            case InputConstants.KEY_PAGEUP -> scroll += 5;
            case InputConstants.KEY_PAGEDOWN -> scroll = Math.max(0, scroll - 5);
            default -> {
                // the input's own keys, and the rest swallowed so they don't start the game behind it. f-keys go through
                return Gfx.key(input, key, scan, mods) || !(key >= InputConstants.KEY_F1 && key <= InputConstants.KEY_F12 || key >= InputConstants.KEY_F13 && key <= InputConstants.KEY_F24);
            }
        }
        return true;
    }

    boolean charTyped(char c, int mods) {
        if (input == null) return false;
        if (swallow) {
            swallow = false;
            return true;
        }
        return Gfx.typed(input, c, mods);
    }

    /** true when it's the chat's. a click anywhere else closes it, keeping what was typed, and goes on to what's there */
    boolean mouseClicked(double mx, double my, int button) {
        if (input == null) return false;
        if (Gfx.click(suggestions, mx, my - dy(), button)) return true;
        if (mx < x || mx >= x + width || my >= bottom || my < Math.min(top, bottom - INPUT)) {
            close(true);
            return false;
        }
        if (my >= bottom - INPUT) {
            Gfx.click(input, mx, my, button);
            input.setFocused(true);
            screen.setFocused(input);
            return true;
        }
        Style s = styleAt(mx, my);
        if (s != null && button == 0) screen.clicked(s);
        return true;
    }

    boolean mouseScrolled(double mx, double my, double delta) {
        if (input == null) return false;
        if (suggestions.mouseScrolled(delta)) return true;
        if (mx < x || mx >= x + width || my < top || my >= bottom) return false;
        scroll = Math.max(0, scroll + (int) Math.signum(delta) * 3);
        return true;
    }

    /** an argb color. never under 4 of alpha: the font draws anything less fully opaque, so a faded line would pop back */
    /** the color of this player's team (vanilla's /team), -1 when they have none, or it has no color */
    static int teamColor(String name) {
        Minecraft mc = Minecraft.getInstance();
        var team = mc.level == null ? null : mc.level.getScoreboard().getPlayersTeam(name);
        //? if <26.2 {
        Integer c = team == null ? null : team.getColor().getColor();
        //?} else
        /*Integer c = team == null ? null : team.getColor().map(t -> t.textColor().getValue()).orElse(null);*/
        return c == null ? -1 : c;
    }

    static int color(float alpha, int rgb) { return Math.max(4, Math.round(Mth.clamp(alpha, 0, 1) * 255)) << 24 | rgb; }
}
