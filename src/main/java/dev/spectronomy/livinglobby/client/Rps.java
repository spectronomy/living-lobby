package dev.spectronomy.livinglobby.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.spectronomy.cuelib.api.client.CueMessages;
import dev.spectronomy.livinglobby.Messages;
import dev.spectronomy.livinglobby.LivingLobby;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * rock, paper, scissors on this side: your hand, picked from three framed balloons over the start button (or 1, 2, 3),
 * for a challenge you make from the wheel or for the one someone makes you (the server's "rps <id> <name>"), a bar
 * running down meanwhile; the cross or esc is no thanks. the server plays it out (Lobby.rps, Skits.rps). render thread
 */
final class Rps {
    private static final String[] HANDS = {"rock", "paper", "scissors"}; // left to right, 1 to 3
    private static final int SIZE = 22, GAP = 6, WAIT = 10_000, MINE = 15_000; // gui pixels; ms to answer theirs, to pick for your own
    private static final ResourceLocation PANEL = LivingLobby.id("panel"), HAND = LivingLobby.id("hand"), HAND_HOT = LivingLobby.id("hand_highlighted"),
            TIMER = LivingLobby.id("timer");
    private static int id = -1; // the other one: their entity id, -1 when it's shut
    private static String name = "";
    private static boolean theirs; // they asked you; else you're asking them
    private static long since;
    private static int hot = -1, crossX, crossY; // the cross: where render put it

    /** from the wheel: you challenge whoever has this entity id, once you've picked your hand */
    static void ask(int who, String whoName) { open(who, whoName, false); }

    /** they challenge you (their name); no name: that's off (they took it back, or a photo or the start came) */
    static void challenged(Messages.Challenge c) {
        if (c.name().isPresent()) open(c.entity(), c.name().get(), true);
        else if (theirs && id == c.entity()) close();
    }

    private static void open(int who, String whoName, boolean asked) {
        id = who;
        name = whoName;
        theirs = asked;
        since = Util.getMillis();
        hot = -1;
    }

    static boolean isOpen() {
        if (id >= 0 && Util.getMillis() - since > (theirs ? WAIT + 1000 : MINE)) close(); // the server's no came, or never will
        return id >= 0;
    }

    static void close() { id = -1; }

    private static void pick(int i) {
        CueMessages.send(Messages.HAND, new Messages.Hand(id, HANDS[i]));
        close();
    }

    private static void no() {
        if (theirs) CueMessages.send(Messages.HAND, new Messages.Hand(id, "off"));
        close();
    }

    private static int slotX(int i, int w) { return w / 2 - (3 * SIZE + 2 * GAP) / 2 + i * (SIZE + GAP); }

    private static int slotY(int h) { return h - 46 - 10 - SIZE; }

    /** the slot under the mouse, -1 for none */
    private static int at(double mx, double my, int w, int h) {
        for (int i = 0; i < HANDS.length; i++) if (mx >= slotX(i, w) && mx < slotX(i, w) + SIZE && my >= slotY(h) && my < slotY(h) + SIZE) return i;
        return -1;
    }

    private static boolean overCross(double mx, double my) { return mx >= crossX - 1 && mx < crossX + 10 && my >= crossY - 1 && my < crossY + 10; }

    /** a dark panel over the start button: who, the three hands, the cross, and the time left */
    static void render(GuiGraphics g, Font font, int w, int h, int mx, int my, float a) {
        if (!isOpen() || a < 0.02f) return;
        float in = Mth.clamp((Util.getMillis() - since) / 160f, 0, 1), pa = a * (1 - (1 - in) * (1 - in));
        hot = at(mx, my, w, h);
        Component who = name.isEmpty() ? Component.translatable("livinglobby.emote.rps") // a mannequin has no name
                : Component.translatable(theirs ? "livinglobby.rps.theirs" : "livinglobby.rps.mine", Component.literal(name).withColor(LobbyChat.nameColor(name)));
        Component title = hot >= 0 ? Component.translatable("livinglobby.rps." + HANDS[hot]) : who; // the panel keeps who's width: no jump on hover
        int half = Math.max(3 * SIZE / 2 + GAP + 8, font.width(who) / 2 + 20), x0 = w / 2 - half, x1 = w / 2 + half, y = slotY(h), y0 = y - 18, y1 = y + SIZE + 7;
        crossX = x1 - 13; // top right, clear of the title
        crossY = y0 + 4;
        Gfx.push(g);
        Gfx.over(g, 0, (1 - in) * 4, 240); // over the menu, under the wheel
        Theme.sprite(g, PANEL, x0, y0, x1 - x0, y1 - y0, pa);
        Theme.centered(g, font, title, w / 2, y0 + 4, Theme.color("text", pa));
        for (int i = 0; i < HANDS.length; i++) {
            int x = slotX(i, w);
            Theme.sprite(g, i == hot ? HAND_HOT : HAND, x, y, SIZE, SIZE, pa);
            Emotes.icon(g, HANDS[i], x + 3, y + 3, pa);
        }
        LobbyScreen.icon(g, LobbyScreen.CROSS, crossX, crossY, "text", pa * (overCross(mx, my) ? 1 : 0.55f));
        if (theirs) { // the time to answer, running down along the bottom
            float left = 1 - Mth.clamp((Util.getMillis() - since) / (float) WAIT, 0, 1);
            Theme.reveal(g, TIMER, x0 + 1, y1 - 2, x1 - x0 - 2, 1, x0 + 1, x0 + 1 + Math.round((x1 - x0 - 2) * left), pa);
        }
        Gfx.pop(g);
    }

    static boolean mouseClicked(double mx, double my, int button, int w, int h) {
        if (!isOpen() || button != 0) return false;
        int i = at(mx, my, w, h);
        if (i >= 0) pick(i);
        else if (overCross(mx, my)) no();
        else return false;
        return true;
    }

    /** 1, 2 and 3 pick; esc says no */
    static boolean keyPressed(int key) {
        if (!isOpen()) return false;
        if (key >= InputConstants.KEY_1 && key <= InputConstants.KEY_3) pick(key - InputConstants.KEY_1);
        else if (key == InputConstants.KEY_ESCAPE) no();
        else return false;
        return true;
    }

    /** the middle of a hand's slot on screen (the autotest clicks it) */
    static int[] slot(int i, int w, int h) { return new int[]{slotX(i, w) + SIZE / 2, slotY(h) + SIZE / 2}; }

    private Rps() {}
}
