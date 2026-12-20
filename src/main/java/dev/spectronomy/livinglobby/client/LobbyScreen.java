package dev.spectronomy.livinglobby.client;

import dev.spectronomy.livinglobby.Config;
import com.mojang.blaze3d.platform.InputConstants;
import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.cuelib.api.client.CueMessages;
import dev.spectronomy.cuelib.api.client.CueScreen;
import dev.spectronomy.livinglobby.Sounds;
import dev.spectronomy.livinglobby.LivingLobby;
import dev.spectronomy.livinglobby.LobbyInfo;
import dev.spectronomy.livinglobby.Messages;
import dev.spectronomy.livinglobby.api.client.LobbyMenu;
import dev.spectronomy.livinglobby.mixin.ClientLevelDataAccessor;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
//? if <26
import net.minecraft.client.Minecraft.ChatStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.commands.PublishCommand;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.HttpUtil;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * the menu over the lobby, kept out of the picture's way.
 * <ul>
 * <li>top left: whose lobby, how friends get in (with the address to copy), the world's rules, who's here (a crown
 * on the host, on a server on each operator, a check on whoever's ready, and for the host, on hover, a mute and a
 * kick by each guest), and the host's note</li>
 * <li>top right: small framed buttons. open to lan, the rules (the host's: difficulty or hardcore, keep inventory,
 * pvp, where the lobby stands, the note), a group photo and the world's album (AlbumScreen), the settings, quit</li>
 * <li>bottom: the host's start, held down for a second and a half, then three seconds counted down for everyone (a
 * click calls them off); a guest's ready instead. under it how the game starts (the start's mode: whom it waits for,
 * or the timer). the chat in the left corner (LobbyChat), the music in the right (MusicCorner)</li>
 * <li>G: the emote wheel round the mouse (EmoteWheel), and over the start button the hands for rock, paper, scissors
 * (Rps)</li>
 * <li>the photo button puts the lens in your hands to frame it (Framing); everyone ready, the start button glows</li>
 * <li>an addon's buttons in the top row, its panels under them, its slots on the wheel (api/client/LobbyMenu); and when
 * an addon won't have the start yet, its reason under the start button (Messages.REFUSED)</li>
 * </ul>
 * the buttons are the game's own (focus, tab, narration), drawn our way: sprites a resource pack can swap
 * (textures/gui/sprites), in the theme's colors and font (Theme)
 */
public final class LobbyScreen extends CueScreen {
    /** ticks the start is held down */
    static int hold() { return Math.round(Config.HOLD.get().floatValue() * 20); }

    /** the 9x9 icons, white in their files (textures/gui/sprites/icon), each drawn in a color of the theme */
    static final ResourceLocation CHECK = icon("check"), CROWN = icon("crown"), SPEAKER = icon("speaker"), MUTED = icon("muted"), NEXT = icon("next"),
            NOTE = icon("note"), CROSS = icon("cross"), COPY = icon("copy"), BOX = icon("box"), ALBUM = icon("album"), MEMO = icon("memo"),
            IMPORT = icon("import");
    static final ResourceLocation PANEL = LivingLobby.id("panel"), ROW = LivingLobby.id("row_highlighted");
    private static final ResourceLocation DROPDOWN = LivingLobby.id("dropdown"), GLOW = LivingLobby.id("start_glow");
    private static final String[] RULES = {"difficulty", "keep", "pvp", "place", "note"}, VOTABLE = {"difficulty", "keep", "pvp", "place"}; // the note's last (editNote)
    private String[] shown = RULES; // the host's rows, or a guest's to vote in
    //? if neoforge
    private static final boolean EMOTECRAFT = dev.spectronomy.livinglobby.Platform.isLoaded("emotecraft"); // EmotecraftKey
    static final int RULE = 14; // a rule's row (and the music import's)
    // what the server last said, for whichever menu is up: the screen comes and goes with the pause menu and the settings
    static LobbyInfo info = LobbyInfo.NONE;
    static long countdownEnd = -1, countdownLength = 1, cancelledAt; // millis
    static boolean bare; // nothing of the menu drawn: the autotest's clean frames of the shots
    static @Nullable Component refusal; // an addon's reason not to start yet, and since when
    static long refusedAt;
    static long startAt = -1; // millis: when the timer mode starts it, -1 when it doesn't
    static Messages.Votes votes = new Messages.Votes("off", List.of()); // the guests' votes on the rules, and how they count
    private final String host;
    private final boolean rest; // a rest stop mid-game: Continue, not the start; no rules
    private final List<Button> buttons = new ArrayList<>(), ruleRows = new ArrayList<>(), extraRows = new ArrayList<>();
    private final Map<Button, LobbyMenu.Entry> extras = new HashMap<>(); // the addons' buttons in the top row
    private @Nullable LobbyMenu.Entry panelOpen; // an addon's panel, open under its button
    private long panelAt;
    private int extraW;
    final LobbyChat chat = new LobbyChat(this, Minecraft.getInstance());
    private final MusicCorner music = new MusicCorner();
    final EmoteWheel wheel = new EmoteWheel();
    final List<Guest> guests = new ArrayList<>(); // the last frame's guest rows with the host's controls
    private @Nullable Button start, ready, rules, photo, album, recap;
    private @Nullable EditBox noteBox; // the host writing the note, in its row of the rules' panel
    private boolean isHost, rulesOpen, addressesOpen, mouseDown, keyDown, sent;
    private float hold, readyFill, calm, glow; // 0 to 1. calm: how far the countdown has put the menu out of the way. glow: everyone's ready, eased
    private long shownAt = -1, lastFrame, sentAt, rulesAt, copiedAt, kickAt;
    private @Nullable UUID kickArmed;
    private final IntSet down = new IntOpenHashSet(); // keys held down: the os repeats them, and a repeat flips nothing here
    static boolean greeted; static String room = ""; // the holiday's greeting was drawn, and where (the autotest)
    private int mouseX, mouseY, statusTop = 9, rowLeft, greetingHeight, lastNumber, panelW, listW;
    @Nullable AbstractClientPlayer over; // someone else under the mouse: their name in a frame, the wheel's emote goes to them
    private int seenX, seenY;
    private long movedAt = -9999; // the mouse last moved: your head follows it a while
    int copyX = -1, copyY, listX, listY; // the copy mark and the list of addresses under it (the autotest clicks them)

    /** a guest's row and where the host's mute and kick for them are */
    record Guest(UUID id, int muteX, int kickX, int y) {}

    public LobbyScreen(String host, boolean rest) {
        super(Component.translatable(rest ? "livinglobby.rest" : "livinglobby.lobby"));
        this.host = host;
        this.rest = rest;
        // back from a pause menu that a held esc closed: that same esc would open it again from here, and again
        if (Gfx.down(InputConstants.KEY_ESCAPE)) down.add(InputConstants.KEY_ESCAPE);
    }

    // ---------------------------------------------------------------- what the server says (LivingLobbyClient)

    /** the menu's state; a world gone hardcore shows its hearts that way at once */
    static void state(LobbyInfo i) {
        info = i;
        startAt = i.startIn() < 0 ? -1 : Util.getMillis() + i.startIn() * 50L;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) ((ClientLevelDataAccessor) mc.level.getLevelData()).livinglobby$setHardcore(i.difficulty().equals("hardcore"));
    }

    /** the start's countdown, ticks to go; -1: called off */
    static void countdown(int ticks) {
        Narration.say(ticks < 0 ? Component.translatable("livinglobby.narrate.cancel") : Component.translatable("livinglobby.narrate.countdown", (ticks + 19) / 20));
        long now = Util.getMillis();
        countdownEnd = ticks < 0 ? -1 : now + ticks * 50L;
        countdownLength = Math.max(1, ticks * 50L);
        if (ticks < 0) cancelledAt = now;
    }

    /** an addon won't have the start yet (LobbyEvent.Start.Pre): the host's button goes back, and the reason shows under it */
    static void refused(Messages.Refused r) {
        refusal = r.reason();
        Narration.say(r.reason());
        refusedAt = cancelledAt = Util.getMillis();
    }

    /** the guests' votes, whenever they change */
    static void votes(Messages.Votes v) { votes = v; }

    private static boolean voting() { return !votes.mode().equals("off"); }

    static void reset() {
        votes = new Messages.Votes("off", List.of());
        Narration.reset();
        info = LobbyInfo.NONE;
        countdownEnd = -1;
        refusal = null;
        startAt = -1;
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        ((dev.spectronomy.livinglobby.mixin.ScreenAccessor) (Object) this).livinglobby$setFont(Theme.font()); // the lobby's own: its buttons, its text, its tooltips
        down.removeIf(k -> k < 0 || !Gfx.down(k)); // let go while the album was over this: not held any more
        buttons.clear();
        ruleRows.clear();
        extraRows.clear();
        extras.clear();
        IntegratedServer server = minecraft.getSingleplayerServer();
        isHost = hostNow();
        start = ready = rules = album = recap = null;
        noteBox = null;
        if (!isHost && (rest || !voting())) rulesOpen = false;
        shown = isHost ? RULES : VOTABLE;
        if (isHost) start = add(Click.of(Button.builder(Component.translatable(rest ? "livinglobby.continue" : "livinglobby.start"), b -> {}).bounds(width / 2 - 80, height - 46, 160, 20)));
        else ready = add(Click.of(Button.builder(Component.translatable("livinglobby.ready"), b -> toggleReady()).bounds(width / 2 - 60, height - 46, 120, 20)));
        // the small ones, in a row at the top right
        List<Button> row = new ArrayList<>();
        if (server != null && !server.isPublished()) row.add(Click.of(Button.builder(Component.translatable("livinglobby.lan"), b -> openToLan())));
        if ((isHost || voting()) && !rest) row.add(rules = Click.of(Button.builder(Component.translatable("livinglobby.rules"), b -> toggleRules())));
        if (rest && RecapPanel.has()) row.add(recap = Click.of(Button.builder(Component.translatable("livinglobby.recap"), b -> RecapPanel.toggle(!RecapPanel.open))));
        row.add(photo = Click.of(Button.builder(Component.translatable("livinglobby.photo"), b -> framePhoto())));
        if (AlbumScreen.tag != null) row.add(album = Click.of(Button.builder(Component.translatable("livinglobby.album"), b -> minecraft.setScreen(new AlbumScreen(this)))));
        for (LobbyMenu.Entry e : LobbyMenu.entries()) { // the addons'
            Button b = Click.of(Button.builder(e.label(), btn -> extra(e)));
            extras.put(b, e);
            row.add(b);
        }
        row.add(Click.of(Button.builder(Component.translatable("livinglobby.settings"), b -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)))));
        row.add(Click.of(Button.builder(Component.translatable("livinglobby.quit"), b -> quit())));
        int x = width - 8 + 4;
        for (Button b : row) x -= rowWidth(b) + 4;
        statusTop = x < 10 + font.width(title()) * 3 / 2 + 8 ? 30 : 9; // a narrow window: the title goes under the row
        rowLeft = statusTop == 9 ? x : width;
        for (Button b : row) {
            int w = rowWidth(b);
            Gfx.bounds(b, w, 16, x, 8);
            add(b);
            x += w + 4;
        }
        if (rules != null) { // the rules' panel, under its button: rows that show once it opens
            int values = 0;
            for (String d : new String[]{"peaceful", "easy", "normal", "hard", "hardcore"}) values = Math.max(values, font.width(Component.translatable("options.difficulty." + d)));
            values = Math.max(values, Math.max(font.width(CommonComponents.OPTION_ON), font.width(CommonComponents.OPTION_OFF)));
            panelW = 0;
            for (String r : shown) panelW = Math.max(panelW, font.width(label(r)) + values + 24 + (voting() ? 52 : 0)); // the votes' room
            int px = Mth.clamp(rules.getX(), 8, width - 8 - panelW) + 2, py = rules.getY() + rules.getHeight() + 6;
            for (int i = 0; i < shown.length; i++) {
                String r = shown[i];
                Button b = add(Click.of(Button.builder(label(r), btn -> rule(r, 1)).bounds(px, py + i * RULE, panelW - 4, RULE)));
                Gfx.visible(b, rulesOpen);
                ruleRows.add(b);
            }
        }
        if (server != null && server.isPublished()) Addresses.refresh();
        panelRows();
    }

    /** a small button's width: its text's, or an icon's alone (the album) */
    private int rowWidth(Button b) { return b == album ? 17 : font.width(b.getMessage()) + 16; }

    /** the game's button, with our click (Sounds.CLICK, for a pack to change) */
    //? if >=1.21.11 {
    /*private static final class Click extends Button.Plain {
        private Click(int x, int y, int w, int h, Component message, OnPress press) { super(x, y, w, h, message, press, DEFAULT_NARRATION); }

        // the builder's button, as ours: the same place, words, press and tooltip
        static Click of(Button.Builder builder) {
            Button made = builder.build();
            Click c = new Click(made.getX(), made.getY(), made.getWidth(), made.getHeight(), made.getMessage(), b -> made.onPress(Gfx.keyEvent(InputConstants.KEY_RETURN, 0, 0)));
            c.setTooltip(((dev.spectronomy.livinglobby.mixin.WidgetAccessor) made).livinglobby$tooltip().get());
            return c;
        }
    *///?} else {
    private static final class Click extends Button {
        private Click(int x, int y, int w, int h, Component message, OnPress press) { super(x, y, w, h, message, press, DEFAULT_NARRATION); }

        /** the builder's button, as ours: the same place, words, press and tooltip (a builder builds the game's own) */
        static Click of(Button.Builder builder) {
            Button made = builder.build();
            Click c = new Click(made.getX(), made.getY(), made.getWidth(), made.getHeight(), made.getMessage(), b -> made.onPress());
            c.setTooltip(made.getTooltip());
            return c;
        }
    //?}

        @Override
        public void playDownSound(SoundManager sounds) { Theme.ui(Sounds.CLICK, 0.25f); }
    }

    /** a working button that the screen doesn't draw itself (frame does) */
    private Button add(Button b) {
        addWidget(b);
        buttons.add(b);
        return b;
    }

    /** where the i-th row of the player list is (the autotest points at it) */
    int rowY(int i) { return statusTop + 42 + greetingHeight + i * 11; }

    /** who came and went, who's ready: for the narrator (Narration), once a tick */
    void narrate() {
        sorted = null; // ticks go on under another screen too
        Narration.tick(players(), info);
    }

    /** as the menu opens (and on the narrator's repeat): where you are, the rules, who's in and ready, the note, how it starts */
    @Override
    public Component getNarrationMessage() {
        List<Component> parts = new ArrayList<>(List.of(title(), summary()));
        for (PlayerInfo p : players())
            parts.add(Component.translatable(info.ready(p.getProfile().getId()) ? "livinglobby.narrate.player.ready" : "livinglobby.narrate.player", p.getProfile().getName()));
        if (!info.note().isEmpty()) parts.add(Component.literal(info.note()));
        Component mode = modeLine();
        if (mode != null) parts.add(mode);
        return CommonComponents.joinForNarration(parts.toArray(Component[]::new));
    }

    private Component title() {
        if (rest) return Component.translatable("livinglobby.rest");
        if (host.isEmpty()) return Component.translatable("livinglobby.lobby.server"); // a server's: its operators are the hosts
        return isHost ? Component.translatable("livinglobby.lobby.yours") : Component.translatable("livinglobby.lobby.of", host);
    }

    /** whether this player has the host's say: the one running the world, or whom the server says (its operators) */
    private boolean hostNow() { return minecraft.getSingleplayerServer() != null || minecraft.player != null && info.host(minecraft.player.getUUID()); }

    /** whether this player's say goes over the guests too (kicking, muting): the world's owner or an operator, not who just stands in as the host */
    private boolean moderates() { return minecraft.getSingleplayerServer() != null || minecraft.player != null && moderator(minecraft.player); }

    /** an operator's rights (level 2): a server's host */
    static boolean gamemaster(net.minecraft.client.player.LocalPlayer p) {
        //? if <1.21.11 {
        return p.hasPermissions(2);
        //?} else
        /*return p.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);*/
    }

    static boolean moderator(net.minecraft.client.player.LocalPlayer p) {
        //? if <1.21.11 {
        return p.hasPermissions(1);
        //?} else
        /*return p.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR);*/
    }

    /** the name of someone in with the host's say, null for none */
    private @Nullable String hostName() {
        ClientPacketListener c = minecraft.getConnection();
        if (c != null) for (PlayerInfo p : c.getOnlinePlayers()) if (info.host(p.getProfile().getId())) return p.getProfile().getName();
        return null;
    }

    /** whether this player in the list has the host's say: a crown by their name */
    private boolean hosted(PlayerInfo p) { return info.host(p.getProfile().getId()) || p.getProfile().getName().equals(host); }

    /** the same by name, over the heads */
    private boolean crowned(String name) {
        if (name.equals(host)) return true;
        ClientPacketListener c = minecraft.getConnection();
        PlayerInfo p = c == null ? null : c.getPlayerInfo(name);
        return p != null && info.host(p.getProfile().getId());
    }

    /**
     * the fill goes by the clock, a little every frame: smooth at any frame rate. (a screen's partialTick won't do
     * here, in 1.21 it's the frame's length in ticks, not how far into the tick it is)
     */
    private void advance() {
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f), takes = Config.HOLD.get().floatValue();
        lastFrame = now;
        calm = Mth.clamp(calm + (countdownEnd > 0 ? 4 : -3) * dt, 0, 1);
        if (ready != null && minecraft.player != null) readyFill = Mth.clamp(readyFill + (info.ready(minecraft.player.getUUID()) ? 5 : -5) * dt, 0, 1);
        if (start != null) {
            int[] r = readyCount();
            glow = Mth.clamp(glow + (r[1] > 1 && r[0] == r[1] && countdownEnd < 0 && !sent ? 1.2f : -2.5f) * dt, 0, 1);
        }
        if (sent && countdownEnd < 0 && (cancelledAt > sentAt || now - sentAt > 1500)) { // called off, or never began
            sent = false;
            hold = 0;
        }
        if (start == null || sent || countdownEnd > 0) return;
        boolean holding = mouseDown && start.isMouseOver(mouseX, mouseY) || keyDown && start.isFocused();
        hold = holding ? Math.min(1, hold + dt / takes) : Math.max(0, hold - 2 * dt / takes); // let go and it drains, faster
        if (hold >= 1) {
            sent = true;
            sentAt = now;
            CueMessages.send(Messages.START, net.minecraft.util.Unit.INSTANCE);
            Theme.ui(Sounds.START, 1);
        }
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
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        //? if <26
        Photo.grab(); // the photo's frame: the world as it is, before anything of ours goes over it
        if (bare) return;
        if (hostNow() != isHost) rebuildWidgets(); // made an operator, or not any more: the start button, or the ready one
        sorted = null; // the players, sorted again for this frame
        boolean counting = countdownEnd > 0, busy = Photo.busy(), framing = Framing.isOpen();
        if (counting) Framing.cancel(); // the host starts: no photo now
        if (busy || counting) Rps.close();
        if (busy && !Photo.posing() || counting || framing || chat.isOpen()) wheel.close(); // while a photo counts down, a pick is your pose in it
        int wheelX = mouseX, wheelY = mouseY;
        if (wheel.isOpen() || framing) mouseX = mouseY = -9999; // the wheel (or the lens) has the mouse: nothing under it lights up
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        advance();
        if ((busy || framing) && chat.isOpen()) chat.close(true);
        if ((busy || counting || framing) && rulesOpen) toggleRules();
        if ((busy || counting || framing) && panelOpen != null) openPanel(null);
        if (busy || counting || framing) RecapPanel.toggle(false);
        if (rest && recap == null && RecapPanel.has() || !isHost && !rest && (rules != null) != voting()) rebuildWidgets(); // it came after the menu, or the host changed the votes' setting
        if (busy || counting || framing) {
            addressesOpen = false;
            music.closePanel();
        }
        if (photo != null) photo.active = !busy && !counting && !framing && (isHost || info.photos());
        if (album != null) album.active = !busy && !counting;
        if (rules != null) rules.active = !counting;
        if (ready != null) ready.active = !counting;
        if (start != null) start.setMessage(Component.translatable(counting ? "livinglobby.cancel" : rest ? "livinglobby.continue" : "livinglobby.start"));
        // the countdown clears the picture: only the numbers and the button to call it off stay
        float a = shown() * Photo.ui() * Framing.ui(), menu = a * (1 - calm * calm * (3 - 2 * calm)) * (1 - 0.5f * wheel.shown());
        point(wheelX, wheelY, busy || counting || framing, chat.isOpen());
        if (a >= 0.02f) { // the font draws an alpha under 4 as opaque
            // a soft shade along the top and bottom edges, so white text reads over a bright sky or snow too
            g.fillGradient(0, 0, width, 60, Theme.color("shade", a * 0.35f), Theme.color("shade", 0));
            g.fillGradient(0, height - 70, width, height, Theme.color("shade", 0), Theme.color("shade", a * 0.35f));
            Names.render(g, font, this::crowned, menu, over == null ? -1 : over.getId());
            int listBottom = status(g, menu);
            glow(g, a);
            for (Button b : buttons) if (Gfx.visible(b) && !ruleRows.contains(b) && !extraRows.contains(b)) frame(g, b, b == start ? a * (1 - 0.5f * wheel.shown()) : menu, fill(b), b == album ? ALBUM : b != ready ? null : readyFill > 0.5f ? CHECK : BOX);
            if (album != null && album.isMouseOver(mouseX, mouseY)) Gfx.tooltip(g, font, album.getMessage(), mouseX, mouseY);
            if (isHost && rules != null && !votes.votes().isEmpty() && !rulesOpen) { // votes waiting: how many, on the rules' corner
                String n = String.valueOf(votes.votes().size());
                g.drawString(font, n, rules.getX() + rules.getWidth() - font.width(n) / 2 - 1, rules.getY() - 4, Theme.color("vote", menu), Theme.shadow());
            }
            bottom(g, menu);
            music.render(g, font, mouseX, mouseY, Config.MUSIC.get() ? menu : 0, width - 8, height - 20, this);
            // the chat as wide as fits, beside the start button when there's room, else over it
            int w = Mth.clamp(Math.round(width * 0.42f), 150, 250);
            chat.place(8, 8 + w + 8 <= width / 2 - 80 ? height - 8 : height - 52, w, listBottom + 8);
            chat.render(g, mouseX, mouseY, chat.isOpen() ? a : menu);
            if (rulesOpen) rulesPanel(g, a);
            if (panelOpen != null) extraPanel(g, a);
            if (recap != null) RecapPanel.render(g, font, recap.getX(), recap.getY() + recap.getHeight(), width, mouseX, mouseY, a);
            if (addressesOpen) addressList(g, a);
            Rps.render(g, font, width, height, mouseX, mouseY, a);
            if (!busy) {
                wheel.gamepad(wheelX, wheelY, width, height, wheelAllowed());
                wheel.render(g, font, wheelX, wheelY, a);
            }
        }
        if (busy) { // the menu's gone for the photo, the wheel isn't: your pose
            wheel.gamepad(wheelX, wheelY, width, height, wheelAllowed());
            wheel.render(g, font, wheelX, wheelY, shown());
        }
        countdown(g);
        Framing.render(g, font, width, height, wheelX, wheelY);
        Photo.render(g, width, height, font);
        if (Photo.over(mouseX, mouseY, width, height)) Gfx.tooltip(g, font, Component.translatable("livinglobby.photo.open"), mouseX, mouseY);
    }

    /**
     * someone else under the mouse (not over a button, nor while typing) gets their name framed, and the wheel's emote
     * goes to them. your own head follows the mouse while it moves, and looks about on its own again 2.5 seconds after
     * it stops (CueCamera.lookAt: only on this screen, and only while it just looks about). off: the photo or the start
     */
    private void point(int mx, int my, boolean off, boolean typing) {
        long now = Util.getMillis();
        if (mx != seenX || my != seenY) movedAt = now;
        seenX = mx;
        seenY = my;
        if (!wheel.isOpen()) { // open, it keeps whoever it opened for
            over = off || typing || getChildAt(mx, my).isPresent() ? null : Names.under(mx, my);
            wheel.aim(over);
        }
        CueCamera.lookAt(off || now - movedAt > 2500 ? null : Names.gazeAt(mx, my, over));
    }

    @Override
    public void removed() {
        CueCamera.lookAt(null); // the pause menu, the album, the start: your head looks about on its own again
        Framing.cancel();
        super.removed();
    }

    /** the photo button: the lens in your hands first (Framing), everything else out of its way */
    private void framePhoto() {
        if (!Framing.open()) return;
        if (chat.isOpen()) chat.close(true);
        if (rulesOpen) toggleRules();
        addressesOpen = false;
        wheel.close();
        Rps.close();
    }

    /** top left: whose lobby, how to get in, the rules, and who's here. where the list ends */
    private int status(GuiGraphics g, float a) {
        int x = 10, y = statusTop;
        Gfx.push(g);
        Gfx.move(g, x, y);
        Gfx.scale(g, 1.5f);
        g.drawString(font, title(), 0, 0, Theme.color("text", a), Theme.shadow());
        Gfx.pop(g);
        String greeting = Seasons.greeting(); // a holiday's, right of the name when there's room
        greeted = false;
        greetingHeight = 0;
        if (greeting != null) {
            Component gr = Component.translatable(greeting);
            int gx = x + font.width(title()) * 3 / 2 + 8;
            room = gx + " + " + font.width(gr) + " by " + rowLeft;
            if (gx + font.width(gr) < rowLeft - 8) {
                g.drawString(font, gr, gx, y + 4, Theme.color("season", a), Theme.shadow());
            } else { // under the title when the buttons leave too little room, a long greeting wrapped
                for (FormattedCharSequence line : font.split(gr, Math.max(1, width - x - 8))) {
                    g.drawString(font, line, x, y + 17 + greetingHeight, Theme.color("season", a), Theme.shadow());
                    greetingHeight += font.lineHeight + 2;
                }
                room += ", below the title (" + greetingHeight + ")";
            }
            greeted = true;
        }
        y += 17 + greetingHeight;
        IntegratedServer server = minecraft.getSingleplayerServer();
        boolean lan = server != null && server.isPublished(), guest = server == null;
        Component where = lan ? Component.translatable("livinglobby.lobby.lan", server.getPort())
                : Component.translatable(guest ? "livinglobby.lobby.guest" : "livinglobby.lobby.hearth");
        g.drawString(font, where, x, y, Theme.color("text_dim", a * 0.8f), Theme.shadow());
        copyX = -1;
        if (lan || guest && minecraft.getCurrentServer() != null) { // the address, to send to a friend
            copyX = x + font.width(where) + 4;
            copyY = y - 1;
            boolean copied = Util.getMillis() - copiedAt < 1500, over = hit(mouseX, mouseY, copyX, copyY);
            icon(g, copied ? CHECK : COPY, copyX, copyY, copied ? "ready" : "text", a * (over || addressesOpen ? 1 : 0.6f));
            if (over && !addressesOpen) Gfx.tooltip(g, font, Component.translatable(copied ? "livinglobby.copied" : "livinglobby.copy"), mouseX, mouseY);
        }
        y += 11;
        g.drawString(font, summary(), x, y, Theme.color("text_dim", a * 0.7f), Theme.shadow());
        y += 14;
        guests.clear();
        long now = Util.getMillis();
        for (PlayerInfo p : players()) {
            LobbyChat.remember(p);
            UUID id = p.getProfile().getId();
            String name = p.getProfile().getName();
            boolean theHost = hosted(p), muted = info.muted(id);
            float rowA = a * (muted ? 0.55f : 1);
            Gfx.face(g, Gfx.skin(p), x, y, 8, rowA);
            int team = LobbyChat.teamColor(name);
            g.drawString(font, name, x + 12, y, team >= 0 ? LobbyChat.color(rowA, team) : Theme.color("text", rowA), Theme.shadow());
            int ix = x + 12 + font.width(name) + 3;
            if (theHost) {
                icon(g, CROWN, ix, y - 1, "crown", a);
                if (hit(mouseX, mouseY, ix, y - 1)) Gfx.tooltip(g, font, Component.translatable("livinglobby.host"), mouseX, mouseY);
                ix += 11;
            } else if (info.ready(id)) {
                icon(g, CHECK, ix, y - 1, "ready", a);
                if (hit(mouseX, mouseY, ix, y - 1)) Gfx.tooltip(g, font, Component.translatable("livinglobby.ready"), mouseX, mouseY);
                ix += 11;
            }
            if (muted) {
                icon(g, MUTED, ix, y - 1, "muted", a);
                ix += 11;
            }
            if (isHost && moderates() && !theHost && mouseX >= x - 2 && mouseX < ix + 26 && mouseY >= y - 2 && mouseY < y + 9) {
                // the host's say over a guest, on hover: a mute, and a kick that asks twice
                boolean armed = id.equals(kickArmed) && now - kickAt < 3000;
                int mute = ix + 2, kick = ix + 14;
                icon(g, muted ? SPEAKER : MUTED, mute, y - 1, "text", a * (hit(mouseX, mouseY, mute, y - 1) ? 1 : 0.6f));
                icon(g, CROSS, kick, y - 1, armed ? "danger" : "text", a * (armed || hit(mouseX, mouseY, kick, y - 1) ? 1 : 0.6f));
                if (hit(mouseX, mouseY, mute, y - 1)) Gfx.tooltip(g, font, Component.translatable(muted ? "livinglobby.unmute" : "livinglobby.mute"), mouseX, mouseY);
                if (hit(mouseX, mouseY, kick, y - 1)) Gfx.tooltip(g, font, Component.translatable(armed ? "livinglobby.kick.sure" : "livinglobby.kick", name), mouseX, mouseY);
                guests.add(new Guest(id, mute, kick, y - 1));
            }
            y += 11;
        }
        if (!info.note().isEmpty()) { // the host's note, for everyone
            y += 4;
            icon(g, MEMO, x, y - 1, "text", a * 0.8f);
            for (FormattedCharSequence line : font.split(Component.literal(info.note()).withStyle(ChatFormatting.ITALIC), Mth.clamp(width / 3, 120, 220))) {
                g.drawString(font, line, x + 12, y, Theme.color("text", a * 0.9f), Theme.shadow());
                y += 10;
            }
        }
        return y;
    }

    /** the rules in a line, the way they'll be: "Hard · keep inventory · no PvP" */
    private Component summary() {
        MutableComponent out = Component.empty().append(Component.translatable("options.difficulty." + info.difficulty())
                .withStyle(s -> info.difficulty().equals("hardcore") ? s.withColor(Theme.color("danger") & 0xFFFFFF) : s));
        if (info.keep()) out.append(" · ").append(Component.translatable("livinglobby.rules.keep.short"));
        if (!info.pvp()) out.append(" · ").append(Component.translatable("livinglobby.rules.nopvp"));
        return out;
    }

    private @Nullable List<PlayerInfo> sorted; // this frame's, null till something asks (render clears it)

    /** the host first, then everyone else by name; sorted once a frame, however many parts of the menu ask */
    private List<PlayerInfo> players() {
        ClientPacketListener connection = minecraft.getConnection();
        if (connection == null) return List.of();
        if (sorted != null) return sorted;
        List<PlayerInfo> list = new ArrayList<>(connection.getListedOnlinePlayers());
        list.sort(Comparator.comparing((PlayerInfo p) -> !hosted(p))
                .thenComparing(p -> p.getProfile().getName(), String.CASE_INSENSITIVE_ORDER));
        return sorted = list;
    }

    /** how many are ready (the host always is) of everyone */
    /** how much the start button glows for everyone being ready, 0 to 1 (the autotest looks) */
    float glow() { return glow; }

    private int[] readyCount() {
        int n = 0, all = 0;
        for (PlayerInfo p : players()) {
            all++;
            if (hosted(p) || info.ready(p.getProfile().getId())) n++;
        }
        return new int[]{n, all};
    }

    /**
     * under the start button: an addon's reason not to start yet, for everyone; else how the game starts when it's not
     * up to the host alone (the start's mode); else the host's hint (with who's ready), or for a guest whom they wait for
     */
    private void bottom(GuiGraphics g, float a) {
        int y = height - 20;
        boolean counting = countdownEnd > 0;
        long since = Util.getMillis() - refusedAt;
        Component mode = modeLine();
        if (refusal != null && since < 5000 && !counting) { // for five seconds
            float ra = a * Math.min(1, (5000 - since) / 600f);
            if (ra >= 0.02f) Theme.centered(g, font, refusal, width / 2, y, Theme.color("danger", ra));
        } else if (start != null) {
            int[] r = readyCount();
            float hint = a * 0.7f * (1 - Math.min(1, hold * 6)); // gone as soon as the fill starts, back as it drains
            if (hint >= 0.02f && !sent && !counting) Theme.centered(g, font, rest ? Component.translatable("livinglobby.continue.hint") : mode != null ? mode
                    : r[1] > 1 ? Component.translatable("livinglobby.start.hint.ready", r[0], r[1]) : Component.translatable("livinglobby.start.hint"), width / 2, y, Theme.color("text", hint));
        } else if (mode != null) {
            Theme.centered(g, font, mode, width / 2, y, Theme.color("text", a * 0.9f));
        } else {
            String dots = ".".repeat((int) (Util.getMillis() / 500 % 4));
            String key = rest ? "livinglobby.waiting.rest" : "livinglobby.waiting";
            String by = host.isEmpty() ? hostName() : host; // a server's: an operator in, or who stands in for one
            Component who = by == null ? Component.translatable(key + ".operator") : Component.translatable(key, by);
            Theme.centered(g, font, who.copy().append(dots), width / 2, y, Theme.color("text", a * 0.9f));
        }
    }

    /** how the game starts when it's not up to the host alone (LobbyInfo.start): whom it waits for, or when. null in the host's mode */
    @Nullable
    Component modeLine() {
        return switch (info.start()) {
            case "ready" -> {
                int all = 0, set = 0;
                for (PlayerInfo p : players()) {
                    if (hosted(p)) continue; // the host is as good as ready
                    all++;
                    if (info.ready(p.getProfile().getId())) set++;
                }
                yield all == 0 ? Component.translatable("livinglobby.start.status.alone") : Component.translatable("livinglobby.start.status.ready", set, all);
            }
            case "players" -> Component.translatable("livinglobby.start.status.players", players().size(), info.need());
            case "timer" -> {
                if (startAt < 0) yield null;
                long s = Math.max(0, (startAt - Util.getMillis() + 999) / 1000);
                yield Component.translatable("livinglobby.start.status.timer", s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60);
            }
            default -> null;
        };
    }

    /**
     * everyone's ready: a warm light round the start button, breathing slowly (start_glow, 6 pixels out round it on
     * every side: by default rings a pixel apart, each fainter and its corners cut a little more, and a warm tint inside)
     */
    private void glow(GuiGraphics g, float a) {
        if (start == null || glow <= 0.01f) return;
        float in = glow * glow * (3 - 2 * glow), breath = 0.7f + 0.3f * Mth.sin(Util.getMillis() / 2400f * Mth.TWO_PI);
        Theme.sprite(g, GLOW, start.getX() - 6, start.getY() - 6, start.getWidth() + 12, start.getHeight() + 12, a * in * breath);
    }

    /** big numbers in the upper part of the picture, each popping in with a note (by default a little higher than the last) */
    private void countdown(GuiGraphics g) {
        long left = countdownEnd - Util.getMillis();
        if (countdownEnd < 0 || left <= 0) {
            lastNumber = 0;
            return;
        }
        int n = (int) Math.ceil(left / 1000.0);
        if (n != lastNumber) {
            lastNumber = n;
            Theme.ui(Sounds.countdown(n), 1);
        }
        float p = (n * 1000 - left) / 1000f; // through this number, 0 to 1
        float s = 3.5f * (1 + 0.5f * (1 - p) * (1 - p) * (1 - p)), na = p < 0.8f ? Math.min(1, p * 8) : (1 - p) / 0.2f;
        int cy = height / 4 + 6;
        Theme.centered(g, font, Component.translatable("livinglobby.countdown"), width / 2, cy - 28, Theme.color("text", 0.85f));
        if (na < 0.02f) return;
        Gfx.push(g);
        Gfx.move(g, width / 2f, cy);
        Gfx.scale(g, s);
        Theme.centered(g, font, String.valueOf(n), 0, -4, Theme.color("countdown", na));
        Gfx.pop(g);
    }

    /** the rules' panel, under its button: a row each, the value on the right. right click goes back a difficulty, or a place */
    private void rulesPanel(GuiGraphics g, float a) {
        float t = Mth.clamp((Util.getMillis() - rulesAt) / 140f, 0, 1), e = 1 - (1 - t) * (1 - t);
        float pa = a * e;
        if (pa < 0.02f || ruleRows.isEmpty()) return;
        Button first = ruleRows.get(0);
        int x = first.getX() - 2, y = first.getY() - 2, h = shown.length * RULE + 4;
        Gfx.push(g);
        Gfx.over(g, 0, (1 - e) * -4, 200); // over the text under it (the text's batch is drawn after the fills)
        Theme.sprite(g, PANEL, x, y, panelW, h, pa);
        for (int i = 0; i < shown.length; i++) {
            Button b = ruleRows.get(i);
            String r = shown[i];
            Component v = value(r);
            b.setMessage(Component.translatable("options.generic_value", label(r), v)); // for narration
            boolean over = b.isMouseOver(mouseX, mouseY);
            if (over || b.isFocused() || r.equals("note") && noteBox != null) Theme.sprite(g, ROW, b.getX(), b.getY(), b.getWidth(), b.getHeight(), pa);
            if (r.equals("note") && noteBox != null) { // being written: the line to write it in, over its row
                Gfx.draw(noteBox, g, mouseX, mouseY);
                continue;
            }
            int ty = b.getY() + (RULE - 8) / 2;
            g.drawString(font, label(r), b.getX() + 4, ty, Theme.color("text", pa * 0.85f), Theme.shadow());
            int room = b.getWidth() - 12 - font.width(label(r));
            if (font.width(v) > room) v = Component.literal(font.plainSubstrByWidth(v.getString(), room - font.width("…")) + "…"); // a long note: its start
            Component tally = tally(r);
            if (tally != null && font.width(tally) + 6 <= room - font.width(v)) // the most votes for another value, left of the value
                g.drawString(font, tally, b.getX() + b.getWidth() - 10 - font.width(v) - font.width(tally), ty, Theme.color("vote", pa), Theme.shadow());
            String vc = r.equals("difficulty") ? (info.difficulty().equals("hardcore") ? "danger" : "text") : on(r) ? "text" : "text_off"; // one place only: dimmed
            g.drawString(font, v, b.getX() + b.getWidth() - 4 - font.width(v), ty, Theme.color(vc, pa), Theme.shadow());
            if (over) Gfx.tooltip(g, font, Component.translatable(switch (r) {
                case "difficulty" -> info.difficulty().equals("hardcore") ? "selectWorld.gameMode.hardcore.info" : "options.difficulty." + info.difficulty() + ".info";
                case "keep" -> "livinglobby.rules.keep.info";
                case "place" -> "livinglobby.rules.place.info";
                case "note" -> "livinglobby.rules.note.info";
                default -> "livinglobby.rules.pvp.info";
            }).copy().append(voters(r)), mouseX, mouseY);
        }
        Gfx.pop(g);
    }

    /** an addon's panel (LobbyMenu.panel), under its button: its rows the way the rules' are, a label left and its value right */
    private void extraPanel(GuiGraphics g, float a) {
        float t = Mth.clamp((Util.getMillis() - panelAt) / 140f, 0, 1), e = 1 - (1 - t) * (1 - t);
        float pa = a * e;
        if (pa < 0.02f || extraRows.isEmpty()) return;
        layoutPanel(); // the values may have changed, and their widths with them
        Button first = extraRows.get(0);
        int x = first.getX() - 2, y = first.getY() - 2, h = extraRows.size() * RULE + 4;
        Gfx.push(g);
        Gfx.over(g, 0, (1 - e) * -4, 200); // over the text under it
        Theme.sprite(g, PANEL, x, y, extraW, h, pa);
        for (int i = 0; i < extraRows.size(); i++) {
            Button b = extraRows.get(i);
            LobbyMenu.Row r = panelOpen.rows().get(i);
            Component v = r.value().get();
            b.setMessage(v.getString().isEmpty() ? r.label() : Component.translatable("options.generic_value", r.label(), v)); // for narration
            boolean over = b.isMouseOver(mouseX, mouseY);
            if (over || b.isFocused()) Theme.sprite(g, ROW, b.getX(), b.getY(), b.getWidth(), b.getHeight(), pa);
            int ty = b.getY() + (RULE - 8) / 2;
            g.drawString(font, r.label(), b.getX() + 4, ty, Theme.color("text", pa * 0.85f), Theme.shadow());
            g.drawString(font, v, b.getX() + b.getWidth() - 4 - font.width(v), ty, Theme.color("text", pa), Theme.shadow());
            if (over && r.tooltip() != null) Gfx.tooltip(g, font, r.tooltip(), mouseX, mouseY);
        }
        Gfx.pop(g);
    }

    /** the open panel's rows: as wide as the widest label and value, under its button, on the screen */
    private void layoutPanel() {
        Button opener = opener();
        if (panelOpen == null || opener == null) return;
        extraW = opener.getWidth();
        for (LobbyMenu.Row r : panelOpen.rows()) extraW = Math.max(extraW, font.width(r.label()) + font.width(r.value().get()) + 24);
        int px = Mth.clamp(opener.getX(), 8, width - 8 - extraW) + 2, py = opener.getY() + opener.getHeight() + 6;
        for (int i = 0; i < extraRows.size(); i++) Gfx.bounds(extraRows.get(i), extraW - 4, RULE, px, py + i * RULE);
    }

    private @Nullable Button opener() {
        for (Map.Entry<Button, LobbyMenu.Entry> e : extras.entrySet()) if (e.getValue() == panelOpen) return e.getKey();
        return null;
    }

    /** the open panel's rows as the screen's own buttons (focus, tab, narration, the click) */
    private void panelRows() {
        for (Button b : extraRows) removeWidget(b);
        buttons.removeAll(extraRows);
        extraRows.clear();
        if (panelOpen == null) return;
        if (opener() == null) { // its button is gone (rebuilt without it)
            panelOpen = null;
            return;
        }
        for (LobbyMenu.Row r : panelOpen.rows()) extraRows.add(add(Click.of(Button.builder(r.label(), b -> r.onClick().run()))));
        layoutPanel();
    }

    /** an addon's button: its own click, or its panel open and shut */
    private void extra(LobbyMenu.Entry e) {
        if (e.onClick() != null) e.onClick().accept(this);
        else openPanel(panelOpen != null && panelOpen.id().equals(e.id()) ? null : e.id());
    }

    /** opens that addon's panel (LobbyMenu.open), null: shuts it. one thing open at a time */
    @ApiStatus.Internal
    public void openPanel(@Nullable ResourceLocation id) {
        panelOpen = null;
        if (id != null) for (LobbyMenu.Entry e : extras.values()) if (e.id().equals(id) && e.onClick() == null) panelOpen = e;
        if (panelOpen != null) {
            if (rulesOpen) toggleRules();
            addressesOpen = false;
            wheel.close();
        }
        panelAt = Util.getMillis();
        panelRows();
    }

    /** the open panel's rows (the autotest clicks one) */
    List<Button> panelButtons() { return extraRows; }

    /** the music corner, for the autotest */
    MusicCorner music() { return music; }

    private static Component label(String rule) {
        return Component.translatable(switch (rule) {
            case "difficulty" -> "options.difficulty";
            case "keep" -> "livinglobby.rules.keep";
            case "place" -> "livinglobby.rules.place";
            case "note" -> "livinglobby.rules.note";
            default -> "livinglobby.rules.pvp";
        });
    }

    private static Component value(String rule) { return rule.equals("note") ? info.note().isEmpty() ? Component.translatable("livinglobby.rules.note.none") : Component.literal(info.note()) : value(rule, current(rule)); }

    /** a rule's value by name: "hard", "true", a place's index */
    private static Component value(String rule, String v) {
        return switch (rule) {
            case "difficulty" -> Component.translatable("options.difficulty." + v);
            case "place" -> Component.translatable("livinglobby.rules.place.of", Integer.parseInt(v) + 1, info.places());
            default -> CommonComponents.optionStatus(v.equals("true"));
        };
    }

    /** a rule's value now, as the votes name it */
    private static String current(String rule) {
        return switch (rule) {
            case "difficulty" -> info.difficulty();
            case "keep" -> String.valueOf(info.keep());
            case "pvp" -> String.valueOf(info.pvp());
            default -> String.valueOf(info.place());
        };
    }

    /** the value with the most votes for this rule and how many ("Hard ×2"), null for none */
    static @Nullable Component tally(String rule) {
        Map<String, Integer> count = new HashMap<>();
        for (Messages.Voted v : votes.votes()) if (v.rule().equals(rule)) count.merge(v.value(), 1, Integer::sum);
        return count.entrySet().stream().max(Map.Entry.comparingByValue())
                .map(e -> Component.translatable("livinglobby.vote.tally", rule.equals("place") ? Component.literal(String.valueOf(Integer.parseInt(e.getKey()) + 1)) : value(rule, e.getKey()), e.getValue()))
                .orElse(null);
    }

    /** under a rule's tooltip: who voted for what, and for a guest how their vote counts */
    private Component voters(String rule) {
        if (!voting() || rule.equals("note")) return Component.empty();
        var out = Component.literal("");
        if (!isHost) out.append("\n").append(Component.translatable("livinglobby.vote.how." + votes.mode()).withStyle(net.minecraft.ChatFormatting.GRAY));
        Map<String, List<String>> by = new java.util.LinkedHashMap<>();
        var conn = minecraft.getConnection();
        for (Messages.Voted v : votes.votes()) {
            if (!v.rule().equals(rule)) continue;
            var p = conn == null ? null : conn.getPlayerInfo(v.player());
            by.computeIfAbsent(v.value(), k -> new ArrayList<>()).add(p == null ? "?" : p.getProfile().getName());
        }
        by.forEach((v, names) -> out.append("\n").append(Component.translatable("livinglobby.vote.who", value(rule, v), String.join(", ", names)).withStyle(s -> s.withColor(Theme.color("vote") & 0xFFFFFF))));
        return out;
    }

    /** this guest's vote on a rule, or the value it is now */
    private String mine(String rule) {
        UUID me = minecraft.player == null ? null : minecraft.player.getUUID();
        for (Messages.Voted v : votes.votes()) if (v.player().equals(me) && v.rule().equals(rule)) return v.value();
        return current(rule);
    }

    private static boolean on(String rule) {
        return switch (rule) {
            case "keep" -> info.keep();
            case "place" -> info.places() > 1;
            case "note" -> !info.note().isEmpty();
            default -> info.pvp();
        };
    }

    /** the host's addresses to pick from, under the copy mark */
    private void addressList(GuiGraphics g, float a) {
        List<Addresses.Address> list = addresses();
        listW = 0;
        for (Addresses.Address ad : list) listW = Math.max(listW, font.width(ad.label()) + 10 + font.width(ad.host()));
        listW += 12;
        listX = Math.min(copyX - 2, width - 8 - listW);
        listY = copyY + 12;
        int h = list.size() * 12 + 4;
        Gfx.push(g);
        Gfx.over(g, 0, 0, 200); // over the rules' line under it (the text's batch is drawn after the fills)
        Theme.sprite(g, DROPDOWN, listX, listY, listW, h, a);
        for (int i = 0; i < list.size(); i++) {
            int ry = listY + 2 + i * 12;
            if (mouseX >= listX && mouseX < listX + listW && mouseY >= ry && mouseY < ry + 12) Theme.sprite(g, ROW, listX + 1, ry, listW - 2, 12, a);
            Addresses.Address ad = list.get(i);
            g.drawString(font, ad.label(), listX + 6, ry + 2, Theme.color("text", a * 0.6f), Theme.shadow());
            g.drawString(font, ad.host(), listX + listW - 6 - font.width(ad.host()), ry + 2, Theme.color("text", a), Theme.shadow());
        }
        Gfx.pop(g);
    }

    /** the host's: every network the world can be reached on. a guest's: the address they came in by */
    private List<Addresses.Address> addresses() {
        IntegratedServer server = minecraft.getSingleplayerServer();
        if (server != null) return server.isPublished() ? Addresses.of(server.getPort()) : List.of();
        ServerData s = minecraft.getCurrentServer();
        return s == null ? List.of() : List.of(new Addresses.Address(Component.literal(s.name), s.ip));
    }

    private float fill(Button b) {
        if (b == start) return countdownEnd > 0 ? Mth.clamp((countdownEnd - Util.getMillis()) / (float) countdownLength, 0, 1) : sent ? 1 : hold;
        return b == ready ? readyFill : 0;
    }

    private void frame(GuiGraphics g, Button b, float a, float fill, @Nullable ResourceLocation icon) {
        frame(g, font, b == start || b == ready ? "start" : "button", b.getX(), b.getY(), b.getWidth(), b.getHeight(), b == album ? Component.empty() : b.getMessage(), // the album's text is its tooltip
                icon, a, fill, b.active && (b.isMouseOver(mouseX, mouseY) || b.isFocused()), b.active);
    }

    /**
     * a button of the lobby, its sprites by kind ("button": the small ones; "start": the big one at the bottom, a guest's
     * ready, the shutter): kind, kind_highlighted or kind_disabled; as far as it's filled from the left kind_fill, with
     * kind_fill_front (12 wide) at its edge; the text in the theme's kind_text colors, an icon before it (alone without text)
     */
    static void frame(GuiGraphics g, Font font, String kind, int x, int y, int w, int h, Component m, @Nullable ResourceLocation icon, float a, float fill,
                      boolean hot, boolean active) {
        String state = !active ? "_disabled" : hot ? "_highlighted" : "";
        Theme.sprite(g, LivingLobby.id(kind + state), x, y, w, h, a);
        if (fill > 0) {
            int edge = Math.round(x + 1 + (w - 2) * fill);
            Theme.reveal(g, LivingLobby.id(kind + "_fill"), x, y, w, h, x, edge, a);
            Theme.reveal(g, LivingLobby.id(kind + "_fill_front"), edge - 12, y, 12, h, x + 1, edge, a);
        }
        int color = Theme.color(kind + "_text" + state, a);
        boolean alone = m.getString().isEmpty();
        int tx = x + (w - font.width(m) - (icon == null ? 0 : alone ? 9 : 12)) / 2;
        if (icon != null) {
            Theme.sprite(g, icon, tx, y + (h - 9) / 2, 9, 9, color & 0xFFFFFF, (color >>> 24) / 255f);
            tx += 12;
        }
        g.drawString(font, m, tx, y + (h - 8) / 2, color, Theme.shadow());
    }

    /** a 9x9 icon (textures/gui/sprites/icon, white in its file) in one of the theme's colors */
    static void icon(GuiGraphics g, ResourceLocation id, int x, int y, String color, float alpha) {
        int c = Theme.color(color);
        Theme.sprite(g, id, x, y, 9, 9, c & 0xFFFFFF, (c >>> 24) / 255f * alpha);
    }

    private static ResourceLocation icon(String name) { return LivingLobby.id("icon/" + name); }

    /** 0 to 1: nothing while the picture is still black (the world loading in), then a short fade in */
    float shown() {
        if (shownAt < 0) {
            if (CueCamera.black() > 0.2f) return 0;
            shownAt = Util.getMillis();
        }
        return Mth.clamp((Util.getMillis() - shownAt) / 700f, 0, 1);
    }

    /** a 9x9 icon at x, y under the mouse (a pixel of slack round it) */
    private static boolean hit(double mx, double my, int x, int y) { return mx >= x - 1 && mx < x + 10 && my >= y - 1 && my < y + 10; }

    // ---------------------------------------------------------------- input

    //? if >=1.21.11 {
    /*@Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean twice) { return mouseClicked(e.x(), e.y(), Gfx.button(e.button())); }
    *///?}

    //? if <1.21.11
    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (Framing.mouseClicked(x, y, button) || Photo.mouseClicked(x, y, width, height) || wheel.mouseClicked(button, x, y, width, height, wheelAllowed())
                || Rps.mouseClicked(x, y, button, width, height)) return true;
        if (calm > 0.5f && !chat.isOpen()) { // the countdown has the menu out of the way: only its button is there, to call it off
            if (button == 0 && start != null && start.isMouseOver(x, y)) {
                CueMessages.send(Messages.CANCEL, net.minecraft.util.Unit.INSTANCE);
                click();
            }
            return true;
        }
        if (chat.mouseClicked(x, y, button)) return true;
        if (RecapPanel.open && recap != null && recap.isMouseOver(x, y)) { // its button shuts it
            RecapPanel.toggle(false);
            click();
            return true;
        }
        if (RecapPanel.mouseClicked(x, y)) return true; // inside it; a click elsewhere shuts it and goes on
        if (addressesOpen) {
            addressesOpen = false;
            List<Addresses.Address> list = addresses();
            int i = (int) Math.floor((y - listY - 2) / 12);
            if (x >= listX && x < listX + listW && i >= 0 && i < list.size() && y >= listY + 2) {
                copy(list.get(i).host());
                return true;
            }
            if (hit(x, y, copyX, copyY)) return true;
        }
        if (button == 0 && copyX >= 0 && hit(x, y, copyX, copyY)) {
            List<Addresses.Address> list = addresses();
            if (list.size() == 1) copy(list.get(0).host());
            else if (list.size() > 1) {
                addressesOpen = true;
                click();
            }
            return true;
        }
        if (rulesOpen) {
            for (int i = 0; i < shown.length; i++)
                if (button == 1 && (shown[i].equals("difficulty") || shown[i].equals("place")) && ruleRows.get(i).isMouseOver(x, y)) { // back one
                    rule(shown[i], -1);
                    click();
                    return true;
                }
            if (ruleRows.stream().noneMatch(b -> b.isMouseOver(x, y)) && !rules.isMouseOver(x, y)) toggleRules(); // a click elsewhere closes it
        }
        if (panelOpen != null && extraRows.stream().noneMatch(b -> b.isMouseOver(x, y)) && (opener() == null || !opener().isMouseOver(x, y))) openPanel(null);
        for (Guest gs : guests) {
            if (hit(x, y, gs.muteX, gs.y)) {
                boolean muted = info.muted(gs.id);
                info = info.muted(gs.id, !muted);
                CueMessages.send(Messages.MODERATE, new Messages.Moderate(muted ? "unmute" : "mute", gs.id));
                click();
                return true;
            }
            if (hit(x, y, gs.kickX, gs.y)) {
                long now = Util.getMillis();
                if (gs.id.equals(kickArmed) && now - kickAt < 3000) {
                    CueMessages.send(Messages.MODERATE, new Messages.Moderate("kick", gs.id));
                    kickArmed = null;
                } else {
                    kickArmed = gs.id;
                    kickAt = now;
                }
                click();
                return true;
            }
        }
        if (music.mouseClicked(x, y, button)) return true;
        if (button == 0 && start != null && start.isMouseOver(x, y)) {
            if (countdownEnd > 0) { // the countdown: the button calls it off
                CueMessages.send(Messages.CANCEL, net.minecraft.util.Unit.INSTANCE);
                click();
                return true;
            }
            mouseDown = true;
        }
        boolean took = super.mouseClicked(x, y, button);
        if (noteBox != null && getFocused() != noteBox) setFocused(noteBox); // the note's row was clicked: the keys stay with its line
        return took;
    }

    //? if >=1.21.11 {
    /*@Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent e) { return mouseReleased(e.x(), e.y(), Gfx.button(e.button())); }
    *///?}

    //? if <1.21.11
    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (Framing.mouseReleased(button) || wheel.mouseReleased(button)) return true;
        if (button == 0) {
            mouseDown = false;
            music.mouseReleased();
        }
        return super.mouseReleased(x, y, button);
    }

    //? if >=1.21.11 {
    /*@Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent e, double dx, double dy) { return mouseDragged(e.x(), e.y(), Gfx.button(e.button()), dx, dy); }
    *///?}

    //? if <1.21.11
    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return Framing.mouseDragged(dx, dy) || music.mouseDragged(x) || super.mouseDragged(x, y, button, dx, dy);
    }

    //? if <1.21 {
    /*@Override public boolean mouseScrolled(double x, double y, double amount) { return mouseScrolled(x, y, 0, amount); }*/
    //?} else
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return Framing.mouseScrolled(scrollY) || chat.mouseScrolled(x, y, scrollY) || music.mouseScrolled(x, y, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY);
    }

    //? if >=1.21.11 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) { return keyPressed(e.key(), e.keycode(), e.modifiers()); }
    *///?}

    //? if <1.21.11
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        boolean again = !down.add(key); // held: the os sends it over and over
        if (Framing.isOpen()) return again || Framing.keyPressed(key); // the shutter's enter doesn't go off again and again
        if (chat.isOpen()) return chat.keyPressed(key, scan, modifiers); // where a held key should repeat (backspace, arrows)
        if (noteBox != null) { // writing the note: every key is its line's, but enter keeps it and esc leaves it as it was
            if (key == InputConstants.KEY_ESCAPE) {
                if (!again) closeNote();
            } else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                if (!again) saveNote();
            } else Gfx.key(noteBox, key, scan, modifiers);
            return true;
        }
        if (music.keyPressed(key, scan, modifiers, again)) return true; // the music import's link, or esc for its panel
        if (wheel.keyPressed(key, scan, again, mouseX, mouseY, width, height, wheelAllowed())) return true;
        if (!again && Rps.keyPressed(key)) return true;
        if (key == InputConstants.KEY_ESCAPE && again) return true; // a held esc doesn't flip between this and the pause menu
        if (key == InputConstants.KEY_ESCAPE && (rulesOpen || addressesOpen || panelOpen != null)) {
            if (rulesOpen) toggleRules();
            addressesOpen = false;
            if (panelOpen != null) openPanel(null);
            return true;
        }
        if (start != null && start.isFocused() && pressKey(key)) {
            if (countdownEnd < 0) keyDown = true;
            else if (!again) CueMessages.send(Messages.CANCEL, net.minecraft.util.Unit.INSTANCE); // not the key still held from starting it
            return true;
        }
        // the chat works in the lobby: friends can talk while they wait
        boolean talk = minecraft.options.keyChat.matches(key, scan), command = minecraft.options.keyCommand.matches(key, scan);
        if ((talk || command) && !Photo.busy()) {
            //? if <26 {
            ChatStatus status = minecraft.getChatStatus();
            if (status.isChatAllowed(minecraft.isLocalServer())) chat.openByKey(command ? "/" : "");
            else minecraft.gui.getChat().addMessage(status.getMessage()); // as the game says it when its chat won't open
            //?} else
            /*chat.openByKey(command ? "/" : ""); // 26.x's chat always opens, and says itself what it won't send*/
            return true;
        }
        //? if neoforge
        if (!again && EMOTECRAFT && !Photo.busy() && EmotecraftKey.pressed(this, key, scan)) return true; // its own menu, over this
        return super.keyPressed(key, scan, modifiers);
    }

    //? if >=1.21.11 {
    /*@Override
    public boolean keyReleased(net.minecraft.client.input.KeyEvent e) { return keyReleased(e.key(), e.keycode(), e.modifiers()); }
    *///?}

    //? if <1.21.11
    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        down.remove(key);
        if (wheel.keyReleased(key, scan)) return true;
        if (pressKey(key)) keyDown = false;
        return super.keyReleased(key, scan, modifiers);
    }

    //? if >=1.21.11 {
    /*@Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent e) { return charTyped((char) e.codepoint(), 0); }
    *///?}

    //? if <1.21.11
    @Override
    public boolean charTyped(char c, int modifiers) {
        if (chat.isOpen()) return chat.charTyped(c, modifiers);
        if (music.typing()) return music.charTyped(c, modifiers);
        return noteBox != null ? Gfx.typed(noteBox, c, modifiers) : super.charTyped(c, modifiers);
    }

    /** files dropped on the window: the player's own music, as from the import's file picker */
    @Override
    public void onFilesDrop(List<java.nio.file.Path> files) { MusicImport.drop(files); }

    /** a click on the chat's text: its link, its command, as the game's chat does */
    void clicked(net.minecraft.network.chat.Style s) {
        //? if <1.21.9 {
        handleComponentClicked(s);
        //?} else
        /*if (s.getClickEvent() != null) defaultHandleGameClickEvent(s.getClickEvent(), minecraft, this);*/
    }

    /** a chat link that suggests a command goes into the chat's input */
    @Override
    protected void insertText(String text, boolean overwrite) { chat.insert(text, overwrite); }

    /** not while a photo or the start is on its way, nor before the menu is in */
    private boolean wheelAllowed() { return info.wheel() && (!Photo.busy() || Photo.posing()) && countdownEnd < 0 && shown() > 0.5f && !Framing.isOpen() && !Rps.isOpen(); }

    private static boolean pressKey(int key) { return key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_SPACE; }

    /** esc: the game's pause menu, as anywhere else. the lobby comes back when it closes (CueScreen.keep) */
    @Override
    public void onClose() { minecraft.setScreen(new PauseScreen(true)); }

    // ---------------------------------------------------------------- the buttons

    private void toggleReady() {
        if (minecraft.player == null) return;
        UUID me = minecraft.player.getUUID();
        boolean now = !info.ready(me);
        info = info.ready(me, now);
        CueMessages.send(Messages.READY, new Messages.Ready(now));
    }

    private void toggleRules() {
        rulesOpen = !rulesOpen;
        if (!rulesOpen) closeNote();
        if (rulesOpen && panelOpen != null) openPanel(null);
        rulesAt = Util.getMillis();
        for (Button b : ruleRows) Gfx.visible(b, rulesOpen);
        addressesOpen = false;
    }

    /**
     * the next (dir 1) or the last value of a rule, shown at once and sent; the server's state follows. the note's row:
     * write it. a guest's click is a vote (from their last one): the votes come back from the server
     */
    private void rule(String rule, int dir) {
        if (rule.equals("note")) {
            editNote();
            return;
        }
        String from = isHost ? current(rule) : mine(rule), value;
        switch (rule) {
            case "difficulty" -> {
                List<String> order = new ArrayList<>(List.of("peaceful", "easy", "normal", "hard"));
                if (info.canHardcore()) order.add("hardcore");
                value = order.get(Math.floorMod(order.indexOf(from) + dir, order.size()));
            }
            case "place" -> { // the next of the places found: the server moves everyone there
                if (info.places() < 2) return;
                value = String.valueOf(Math.floorMod(Integer.parseInt(from) + dir, info.places()));
            }
            default -> value = String.valueOf(!from.equals("true"));
        }
        if (!isHost) {
            CueMessages.send(Messages.VOTE, new Messages.Rule(rule, value));
            return;
        }
        info = switch (rule) {
            case "difficulty" -> info.rules(value, info.keep(), info.pvp());
            case "keep" -> info.rules(info.difficulty(), value.equals("true"), info.pvp());
            case "pvp" -> info.rules(info.difficulty(), info.keep(), value.equals("true"));
            default -> info.place(Integer.parseInt(value));
        };
        CueMessages.send(Messages.RULE, new Messages.Rule(rule, value));
    }

    /** the note's row turns into a line to write it in (enter keeps it, esc or closing the panel leaves it as it was) */
    private void editNote() {
        if (noteBox != null || ruleRows.size() < RULES.length) return;
        Button row = ruleRows.get(RULES.length - 1);
        noteBox = new EditBox(font, row.getX() + 4, row.getY() + (RULE - 8) / 2, row.getWidth() - 8, 9, label("note"));
        noteBox.setBordered(false);
        noteBox.setMaxLength(Config.NOTE_MAX);
        noteBox.setValue(info.note());
        noteBox.setTextColor(Theme.color("text", 1));
        addWidget(noteBox);
        setFocused(noteBox);
    }

    /** the note as written, to everyone (the server's state follows) */
    private void saveNote() {
        String text = noteBox.getValue().trim();
        info = info.note(text);
        CueMessages.send(Messages.NOTE, new Messages.Note(text));
        closeNote();
        click();
    }

    private void closeNote() {
        if (noteBox == null) return;
        removeWidget(noteBox);
        noteBox = null;
        setFocused(null);
    }

    /** the line the host writes the note in, null when they aren't (the autotest looks) */
    @Nullable
    EditBox noteBox() { return noteBox; }

    private void copy(String text) {
        minecraft.keyboardHandler.setClipboard(text);
        copiedAt = Util.getMillis();
        click();
    }

    private void click() { Theme.ui(Sounds.CLICK, 0.25f); } // the game's buttons click at a quarter

    /** what the game's own "open to lan" does with its defaults: the world's game mode and cheats, a free port */
    private void openToLan() {
        IntegratedServer server = minecraft.getSingleplayerServer();
        if (server == null || server.isPublished()) return;
        int port = HttpUtil.getAvailablePort();
        //? if <26.2 {
        boolean ok = server.publishServer(server.getDefaultGameType(), server.getWorldData().isAllowCommands(), port);
        Gfx.chat(ok ? PublishCommand.getSuccessMessage(port) : Component.translatable("commands.publish.failed"));
        //?} else {
        /*boolean ok = server.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, port);
        minecraft.gui.getChat().addClientSystemMessage(ok ? Component.translatable("menu.multiplayerOptions.publish.started.lan", net.minecraft.network.chat.ComponentUtils.copyOnClickText(String.valueOf(port)))
                : Component.translatable("commands.publish.failed"));
        *///?}
        minecraft.updateTitle();
        rebuildWidgets();
    }

    /** the pause menu's "save and quit to title" (or "disconnect" for a guest) */
    private void quit() {
        //? if <26 {
        boolean local = minecraft.isLocalServer();
        minecraft.level.disconnect();
        if (local) minecraft.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
        else minecraft.disconnect();
        minecraft.setScreen(local ? new TitleScreen() : new JoinMultiplayerScreen(new TitleScreen()));
        //?} else
        /*minecraft.disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE); // as the pause menu's own does*/
    }
}
