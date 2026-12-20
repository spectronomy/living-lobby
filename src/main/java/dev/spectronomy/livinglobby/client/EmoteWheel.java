package dev.spectronomy.livinglobby.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.spectronomy.cuelib.api.client.CueMessages;
import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.Emote;
import dev.spectronomy.livinglobby.Messages;
import dev.spectronomy.livinglobby.LivingLobby;
import dev.spectronomy.livinglobby.api.client.LobbyMenu;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * the emote wheel in the lobby: its key (G) puts the emotes round the mouse, and holding it down doesn't open it
 * again. click one or press its number (the first ten: 1 to 9, then 0), or keep the key down, move toward one and let
 * go: the server has you do it (Skits.own), into the camera, or at whoever was under the mouse as it opened (aim).
 * sitting down stays till you pick it again ("stand up"). rock, paper, scissors needs someone under the mouse: it asks
 * for your hand (Rps). the key again, esc or a click elsewhere puts it away. the emotes are the server's data packs'
 * (Messages.EMOTES), as many as they have, then the addons' own slots (LobbyMenu.wheel): the ring grows for more.
 * render thread
 */
final class EmoteWheel {
    //? if fabric && <1.21.11 {
    /*static final KeyMapping KEY = new KeyMapping("key.livinglobby.emotes", InputConstants.Type.KEYSYM, InputConstants.KEY_G, "key.categories.livinglobby");
    *///?} else if fabric {
    /*static final KeyMapping KEY = new KeyMapping("key.livinglobby.emotes", InputConstants.KEY_G, KeyMapping.Category.register(LivingLobby.id("lobby"))); // key.category.livinglobby.lobby
    *///?} else
    static final KeyMapping KEY = new KeyMapping("key.livinglobby.emotes", net.neoforged.neoforge.client.settings.KeyConflictContext.GUI, InputConstants.Type.KEYSYM, InputConstants.KEY_G, "key.categories.livinglobby");
    private static final int R = 44, SLOT = 22, DEAD = 10; // gui pixels; R: the ring's least radius
    private static final ResourceLocation SLOT_SPRITE = LivingLobby.id("slot"), SLOT_HOT = LivingLobby.id("slot_highlighted");
    /** ours, as the mod's data has them: the settings' picture out of a world, and the wheel till the server says */
    private static final List<Emote> OURS = ours("hello heart", "cheer star", "yes yes", "clap note", "laugh laugh", "facepalm sweat", "no no", "shrug question", "sit sit", "rps rock");
    /** the wheel as the server has it */
    static List<Emote> emotes = OURS;
    private final boolean picture; // the settings' picture: always ours, the size it was drawn for
    private List<Emote> all = emotes; // the ones it opened with: a /reload meanwhile waits for the next time
    private float[] lift = new float[all.size()]; // each slot's hover, eased
    private int ring = radius(all.size());
    private boolean open, held;
    // a gamepad (Pad): its buttons as they were, the stick's way while it points, and whether the stick picked last
    private boolean padY, padA, padB, byStick;
    private float stickX, stickY;
    private int said = -1; // the slot the narrator said last
    private long lastFrame;
    private int cx, cy, hot = -1;
    private double ox, oy;
    private float shown; // 0 to 1, in and out
    private int to = -1; // who the emote goes to: whoever was under the mouse as it opened, -1 for the camera
    private String toName = "";

    EmoteWheel() { this(false); }

    EmoteWheel(boolean picture) {
        this.picture = picture;
        if (picture) { // sized for ours, not for whatever the server had as it was made
            all = OURS;
            lift = new float[all.size()];
            ring = radius(all.size());
        }
    }

    boolean isOpen() { return open; }

    /** how far it's out, eased: the menu steps back as much */
    float shown() { return ease(shown); }

    /** the slot the mouse points at, -1 for none (the autotest looks) */
    int hot() { return hot; }

    /** the middle of slot i on screen (the autotest points at it) */
    int slotX(int i) { return Math.round(cx + Mth.sin(i * Mth.TWO_PI / all.size()) * ring); }

    int slotY(int i) { return Math.round(cy - Mth.cos(i * Mth.TWO_PI / all.size()) * ring); }

    /** how many slots there are */
    int size() { return all.size(); }

    /** the server's wheel (Messages.EMOTES); empty: back to ours, as out of a world */
    static void emotes(List<Emote> list) { emotes = list.isEmpty() ? OURS : List.copyOf(list); }

    static void reset() { emotes = OURS; }

    /** round enough for n slots side by side (ten: R, as it always was) */
    private static int radius(int n) { return Math.max(R, (int) (n * (SLOT + 6) / Mth.TWO_PI)); }

    private static List<Emote> ours(String... slots) {
        List<Emote> out = new ArrayList<>();
        for (String s : slots) {
            String id = s.substring(0, s.indexOf(' '));
            Emote.Action action = id.equals("sit") ? Emote.Action.SIT : id.equals("rps") ? Emote.Action.RPS : Emote.Action.GESTURE;
            out.add(new Emote(LivingLobby.id(id), Act.Kind.NONE, s.substring(s.indexOf(' ') + 1), out.size(), Component.translatable("livinglobby.emote." + id), action));
        }
        return List.copyOf(out);
    }

    /** round the mouse, all of it on the screen with its caption */
    private void open(double mx, double my, int width, int height) {
        if (!picture && LobbyChat.wheelUsed == 0) LobbyChat.wheelUsed = net.minecraft.Util.getMillis();
        if (!picture) {
            List<Emote> now = new ArrayList<>(emotes);
            for (LobbyMenu.Slot s : LobbyMenu.slots()) now.add(new Emote(s.id(), Act.Kind.NONE, s.balloon(), now.size(), s.name(), Emote.Action.GESTURE));
            if (!now.equals(all)) {
                all = List.copyOf(now);
                lift = new float[all.size()];
                ring = radius(all.size());
            }
        }
        int m = ring + SLOT / 2 + 4;
        cx = Mth.clamp((int) mx, m, width - m);
        cy = Mth.clamp((int) my, m, height - m - 25); // two lines under it: the caption, and whom it's for or a hint
        ox = mx;
        oy = my;
        open = held = true;
        hot = said = -1;
        byStick = false;
        if (!picture) Narration.say(Component.translatable("livinglobby.emotes"));
        Arrays.fill(lift, 0);
    }

    void close() { open = held = false; }

    /** whoever's under the mouse while it's shut (LobbyScreen): what's picked once it opens goes their way, null: the camera */
    void aim(@Nullable Player p) {
        to = p == null ? -1 : p.getId();
        toName = p == null ? "" : p.getGameProfile().getName();
    }

    /** open round this point, wherever it is, and staying open: the settings' preview moves the "mouse" itself */
    void showAt(int x, int y) {
        if (!open) open(x, y, Integer.MAX_VALUE, Integer.MAX_VALUE);
        cx = x;
        cy = y;
        ox = x;
        oy = y;
    }

    /** its key (or a mouse button bound to it) down: it opens, when the lobby lets it, or goes away again */
    private boolean press(double mx, double my, int width, int height, boolean allowed) {
        if (open) close();
        else if (allowed) open(mx, my, width, height);
        return true;
    }

    /** let go: whatever the mouse points at. nothing: it stays open for a click */
    private boolean release() {
        if (!open || !held) return false;
        held = false;
        if (hot >= 0) pick(hot);
        return true;
    }

    /** its key (again: the os repeating it while it's held, which changes nothing); esc puts it away, 1 to 9 and 0 pick */
    boolean keyPressed(int key, int scan, boolean again, double mx, double my, int width, int height, boolean allowed) {
        if (KEY.matches(key, scan)) return again || press(mx, my, width, height, allowed);
        if (!open) return false;
        // 1 to 9 run on, 0 is the tenth (26.x numbers 0 after 9, 1.21 before 1)
        int n = key == InputConstants.KEY_0 ? 9 : key >= InputConstants.KEY_1 && key <= InputConstants.KEY_9 ? key - InputConstants.KEY_1 : -1;
        if (key == InputConstants.KEY_ESCAPE) close();
        else if (n >= 0 && n < all.size()) pick(n);
        else return false;
        return true;
    }

    boolean keyReleased(int key, int scan) { return KEY.matches(key, scan) && release(); }

    /** a click picks what the mouse points at; anywhere else puts the wheel away. the menu under it gets nothing */
    boolean mouseClicked(int button, double mx, double my, int width, int height, boolean allowed) {
        if (KEY.matchesMouse(button)) return press(mx, my, width, height, allowed);
        if (!open) return false;
        if (button == 0 && hot >= 0) pick(hot);
        else close();
        return true;
    }

    boolean mouseReleased(int button) { return KEY.matchesMouse(button) && release(); }

    /**
     * a gamepad, every frame the lobby draws it: Y is the wheel's key (held, a stick and letting go picks; tapped, it
     * stays open), a stick points, A takes what it points at, B puts it away
     */
    void gamepad(double mx, double my, int width, int height, boolean allowed) {
        Pad p = picture || !Config.GAMEPAD.get() ? null : Pad.read();
        if (p == null) {
            stickX = stickY = 0;
            return;
        }
        if (p.y() && !padY) press(mx, my, width, height, allowed);
        else if (!p.y() && padY) release();
        stickX = open && p.pushed() ? p.x() : 0;
        stickY = open && p.pushed() ? p.down() : 0;
        if (open && p.a() && !padA && hot >= 0) pick(hot);
        else if (open && p.b() && !padB) close();
        padY = p.y();
        padA = p.a();
        padB = p.b();
    }

    private void pick(int i) {
        hot = i;
        Emote e = all.get(i);
        LobbyMenu.Slot own = i < all.size() - LobbyMenu.slots().size() ? null : LobbyMenu.slots().stream().filter(s -> s.id().equals(e.id())).findFirst().orElse(null);
        if (own != null) { // an addon's: theirs to run
            close();
            Minecraft mc = Minecraft.getInstance();
            own.onPick().accept(to >= 0 && mc.level != null && mc.level.getEntity(to) instanceof Player p ? p : null);
            return;
        }
        if (e.action() == Emote.Action.RPS) {
            if (to < 0) return; // nobody to play with: it stays open, its caption says so
            Rps.ask(to, toName);
        } else CueMessages.send(Messages.USE_EMOTE, new Messages.UseEmote(e.id(), to >= 0 ? Optional.of(to) : Optional.empty()));
        close();
    }

    /** a slot that does nothing as it is: rock, paper, scissors with nobody under the mouse */
    private boolean dim(int i) { return all.get(i).action() == Emote.Action.RPS && to < 0; }

    /** a slot's caption: sitting down is getting up once you sit */
    private Component caption(int i) {
        Minecraft mc = Minecraft.getInstance();
        Emote e = all.get(i);
        if (e.action() == Emote.Action.SIT && mc.player != null && LobbyScreen.info.sitting(mc.player.getUUID())) return Component.translatable("livinglobby.emote.stand");
        return e.name();
    }

    /** the slots in a ring, each a framed balloon; the one the mouse goes toward comes forward, its name underneath */
    void render(GuiGraphics g, Font font, int mx, int my, float a) {
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        shown = Mth.clamp(shown + (open ? 8 : -10) * dt, 0, 1);
        if (shown <= 0) return;
        if (open && (stickX != 0 || stickY != 0)) { // a gamepad's stick: the way it's pushed, kept once it springs back
            hot = slot(stickX, stickY);
            byStick = true;
        } else if (open && !byStick) { // the way the mouse went, once it has moved: nothing's picked by just opening
            double dx = mx - cx, dy = my - cy;
            boolean moved = Math.abs(mx - ox) + Math.abs(my - oy) > 2;
            hot = moved && dx * dx + dy * dy > DEAD * DEAD ? slot(dx, dy) : -1;
        }
        if (open && !picture && hot != said) {
            said = hot;
            if (hot >= 0) Narration.say(caption(hot));
        }
        float in = ease(shown), alpha = a * in, r = ring * (0.7f + 0.3f * in);
        if (alpha < 0.02f) return;
        Gfx.push(g);
        Gfx.over(g, 0, 0, 250); // over the menu and the chat's suggestions
        for (int i = 0; i < all.size(); i++) {
            lift[i] = Mth.clamp(lift[i] + (i == hot ? 10 : -8) * dt, 0, 1);
            float l = ease(lift[i]), ang = i * Mth.TWO_PI / all.size(), s = 1 + 0.15f * l;
            Gfx.push(g);
            Gfx.move(g, cx + Mth.sin(ang) * (r + 3 * l), cy - Mth.cos(ang) * (r + 3 * l));
            Gfx.scale(g, s);
            int h = SLOT / 2;
            float sa = alpha * (dim(i) ? 0.4f : 1);
            Theme.sprite(g, SLOT_SPRITE, -h, -h, SLOT, SLOT, sa * (1 - l)); // the one it points at comes forward, lit
            Theme.sprite(g, SLOT_HOT, -h, -h, SLOT, SLOT, sa * l);
            Emotes.icon(g, all.get(i).balloon(), -8, -8, sa);
            Gfx.pop(g);
        }
        Component name = hot >= 0 ? caption(hot) : Component.translatable("livinglobby.emotes");
        Theme.centered(g, font, name, cx, cy + ring + SLOT / 2 + 6, Theme.color("text", alpha * (hot >= 0 ? 1 : 0.6f)));
        if (hot >= 0 && dim(hot)) Theme.centered(g, font, Component.translatable("livinglobby.emote.rps.nobody"), cx, cy + ring + SLOT / 2 + 17, Theme.color("text", alpha * 0.7f));
        else if (to >= 0 && !toName.isEmpty()) Theme.centered(g, font, Component.translatable("livinglobby.emotes.to", Component.literal(toName).withStyle(style -> style.withColor(LobbyChat.nameColor(toName)))),
                cx, cy + ring + SLOT / 2 + 17, Theme.color("text", alpha * 0.85f));
        Gfx.pop(g);
    }

    /** the slot this way from the middle, clockwise from the top (y down) */
    private int slot(double dx, double dy) { return Math.floorMod(Math.round((float) (Math.atan2(dx, -dy) / (Math.PI * 2 / all.size()))), all.size()); }

    private static float ease(float t) { return 1 - (1 - t) * (1 - t) * (1 - t); }
}
