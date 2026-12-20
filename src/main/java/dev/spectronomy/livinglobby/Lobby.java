package dev.spectronomy.livinglobby;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.Cue;
import dev.spectronomy.cuelib.api.CueEvents;
import dev.spectronomy.cuelib.api.CueException;
import dev.spectronomy.cuelib.api.CueLook;
import dev.spectronomy.cuelib.api.CueMessage;
import dev.spectronomy.cuelib.api.CueScene;
import dev.spectronomy.cuelib.api.Transition;
import dev.spectronomy.livinglobby.api.LobbyEvent;
import dev.spectronomy.livinglobby.mixin.PrimaryLevelDataAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * the lobby of a new world. whoever comes in stands at the spawn (Layout), frozen and unhurt (CueLib), with the camera
 * looking around (Director), until the host starts the game (the world's owner; on a server, any operator), or the
 * start's mode does it for them (Config.Start: every guest ready, enough players, a timer). meanwhile time, weather and mob spawning stand still:
 * gamerules, given back at the start. livinglobby.json in the world folder remembers a lobby that hasn't started yet,
 * so quitting and coming back opens it again.
 *
 * the menu (client/LobbyScreen) talks to it (Messages): guests say they're ready, the host sets the world's rules and
 * mutes or kicks a guest and leaves everyone a note, anyone takes a group photo, and the start counts down from three
 * first (and can be called off). a mute lasts while the world is open: after the start, /livinglobby unmute.
 *
 * the world's data packs have their say too: the wheel, the skits and the poses (LobbyData), and functions in the tags
 * #livinglobby:lobby_open (the world opens with its lobby, as the server), #livinglobby:join (someone comes in, as them),
 * #livinglobby:ready (someone's ready, as them) and #livinglobby:start (as each of them, as the game starts), with
 * operator rights and no output. addons hear it all (api/LobbyEvent: posted on neoforge's bus), may say no to the start
 * (LobbyEvent.Start.Pre: the host sees why) and call on it (api/LivingLobbyApi).
 *
 * mid-game the host may call a rest stop (restStop): the lobby again round them, the world waiting, and Continue takes each back
 * where they were. teammates (the scoreboard's) stand side by side (teams). server thread only
 */
public final class Lobby {
    private static final Logger LOG = LogUtils.getLogger();
    //? if neoforge {
    static final boolean EMOTECRAFT = Platform.isLoaded("emotecraft"), ORIGINS = Platform.isLoaded("neoorigins"); // Emotecraft, Origins
    //?}
    private static final ResourceLocation SCENE = LivingLobby.id("lobby");
    private static final String FILE = "livinglobby.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static final int SNAP = 70; // ticks up to the photo's click
    private static final int RPS_WAIT = 200, RPS_MANNEQUIN = 25; // ticks to answer a challenge; a mannequin makes up its mind in this
    private static final Set<String> TALK = Set.of("me", "say", "msg", "tell", "w", "teammsg", "tm"); // a muted player's other ways to talk
    static final ResourceLocation OPENED = LivingLobby.id("lobby_open"), JOINED = LivingLobby.id("join"), READY = LivingLobby.id("ready"), STARTED = LivingLobby.id("start");

    private static @Nullable Lobby current;
    private static boolean held; // the autotest poses everyone itself for a moment
    private static final Map<UUID, String> MUTED = new LinkedHashMap<>(); // and their names: the host's call, for as long as the world is open, lobby or not
    private static final Set<UUID> ANSWERED = new java.util.HashSet<>(); // whose client answered the hello in our protocol: they have the menu, and can stand in as the host
    private static Messages.@Nullable World world; // for the clients' albums: any world with the mod, lobby or not
    private static @Nullable Path worldFile; // and its livinglobby.json, for a rest stop
    private static @Nullable State worldState;
    /** the create-world screen's lobby switch (client/CreateWorldMixin), for the world it makes; null: the settings' (Config.ENABLED) */
    public static volatile @Nullable Boolean asked;

    private final MinecraftServer server;
    private final Path file;
    private final State state;
    private final boolean rest; // a rest stop mid-game, not the lobby before the start
    private final ServerLevel home; // where it searches for a place: the spawn's, or the host's for a rest stop
    private final BlockPos center;
    private @Nullable CueScene scene;
    private @Nullable Director director;
    private @Nullable Skits skits;
    private final Set<UUID> ready = new LinkedHashSet<>();
    private final Set<UUID> arrived = new LinkedHashSet<>(); // in the order they came in: the first stands in as the host on a server with no operator in
    private @Nullable UUID standingIn; // who did, as everyone was last told
    private final Map<String, Duel> duels = new HashMap<>(); // rock, paper, scissors waiting for an answer, by the place that asked
    private Phase phase = Phase.WAITING;
    private int ticks, phaseAt, phaseLength, photoAgain; // ticks: the phase began at, and lasts. the next photo not before photoAgain
    private @Nullable ServerPlayer photoBy; // who's taking the photo on now (null: an addon), and in what look
    private String photoLook = "none";
    private boolean gathering; // everyone comes in at once (a rest stop): no welcomes
    private Messages.@Nullable Recap recap; // a rest stop's, for everyone who comes in
    private final Map<UUID, Map<String, String>> votes = new LinkedHashMap<>(); // the guests' votes: rule, value
    private Config.@Nullable Votes voteMode; // as everyone was last told
    private static final List<String> VOTABLE = List.of("difficulty", "keep", "pvp", "place");
    private int timerAt = -1, autoAgain; // the timer mode counts from timerAt (-1: nobody in yet); the start's mode tries again from autoAgain
    private List<Layout> places = List.of(); // where it may stand, best first (Layout.places): the host picks
    private int place, placeTo; // where it stands, and where it's going (moving)
    private static final int MOVE = 10; // ticks the picture takes to go black before the lobby moves
    private String lastNo = ""; // the addons' last reason not to start, said once in the log
    private boolean changed; // the menu's state goes down to everyone on the next tick
    private @Nullable LobbyInfo sent; // the state they last got: the host's settings can change it too

    /**
     * where the lobby is: waiting (the skits, the wheel, photos), counting down to the start (called off: waiting
     * again), holding still for a group photo, or moving to the place the host picked (the picture going black,
     * everyone there, the camera on it). the start ends it: then there's no lobby (on() is false)
     */
    public enum Phase { WAITING, COUNTDOWN, PHOTO, MOVING }

    /** what livinglobby.json holds: whether the lobby is still on, the rules as they were before it, and pvp */
    static final class State {
        boolean lobby = true;
        @Nullable String id; // the world's own tag, in the names of its photos (client/AlbumScreen)
        boolean daylight = true, weather = true, mobs = true;
        boolean pvp = true; // the game forgets this one on every start, so the world keeps it here
        @Nullable String note; // the host's, over the settings' (Config.NOTE); empty: none
        int @Nullable [] place; // the corner of the place the host picked (Layout.places); null: the best one
        boolean rest; // a rest stop's on: the rules above are the ones from before it, for if the server goes down in it
        @Nullable Map<String, Map<String, Long>> since; // each player's counts at the last rest stop (Recap), by uuid and line
    }

    /** a challenge: who asked (their entity id), the place they asked, the hand they picked, and when (ticks) */
    private record Duel(int fromId, String to, String hand, int at) {}

    private Lobby(MinecraftServer server, Path file, State state, boolean rest, ServerLevel home, BlockPos center) {
        this.server = server;
        this.file = file;
        this.state = state;
        this.rest = rest;
        this.home = home;
        this.center = center;
    }

    // ---------------------------------------------------------------- hooks (LivingLobby)

    static void onStarted(MinecraftServer server) {
        current = null;
        held = false;
        MUTED.clear();
        world = null;
        worldFile = null;
        worldState = null;
        Boolean wanted = asked; // the create-world screen's say, for this world only
        asked = null;
        Path file = server.getWorldPath(LevelResource.ROOT).resolve(FILE), old = file.resolveSibling("staystray.json"), older = file.resolveSibling("hearthhost.json");
        State state = read(file);
        if (state == null) state = read(old); // the mod's old names (Stay & Stray, Hearth & Host): its lobby and its photos' tag go on
        if (state == null) state = read(older);
        if (state == null && (Files.exists(file) || Files.exists(old) || Files.exists(older))) return; // there, but it doesn't read: the world as it is
        if (state == null) { // a new world gets its lobby, unless the host or the one who made it wants none. one from before the mod doesn't
            state = new State();
            state.lobby = server.overworld().getGameTime() == 0 && (wanted != null ? wanted : Config.ENABLED.get());
            state.daylight = Rule.DAYLIGHT.get(server);
            state.weather = Rule.WEATHER.get(server);
            state.mobs = Rule.MOBS.get(server);
        }
        if (state.id == null) state.id = UUID.randomUUID().toString().substring(0, 8); // a new world, or one from before the album
        if (state.rest) { // the server went down in a rest stop: the world goes on (everyone comes back where they were: CueLib)
            rules(server, state.daylight, state.weather, state.mobs);
            state.rest = false;
        }
        write(file, state);
        worldFile = file;
        worldState = state;
        world = new Messages.World(state.id, server.getWorldData().getLevelName());
        if (!state.pvp) Rule.PVP.set(server, false);
        if (!state.lobby) return;
        current = new Lobby(server, file, state, false, server.overworld(), server.overworld().getSharedSpawnPos());
        if (Config.FREEZE.get()) rules(server, false, false, false); // the world waits for everyone
        else rules(server, state.daylight, state.weather, state.mobs); // frozen when the host last had it so, not now
        LOG.info("[livinglobby] lobby on");
        run(server, OPENED, server.getFunctions().getGameLoopSender());
        LobbyEvent.post(new LobbyEvent.Open(server));
    }

    static void onStopping() {
        if (current != null && current.rest) { // the world goes on next time, and each comes back where they were (CueLib keeps the way back)
            rules(current.server, current.state.daylight, current.state.weather, current.state.mobs);
            current.state.rest = false;
            write(current.file, current.state);
        }
        current = null;
    }

    /** whoever logs in is at their place before anyone sees them (no popping up at the spawn and sliding over); onLogin does the rest */
    static void onArriving(ServerPlayer p) {
        CueScene s = current == null ? null : current.scene();
        if (s != null && p.level() == s.level()) s.join(p);
    }

    static void onLogin(ServerPlayer p) {
        if (world != null) Cue.message(p, Messages.WORLD, world);
        if (current == null) return;
        Cue.message(p, Messages.HELLO, new Messages.Hello(LivingLobby.version(), Messages.PROTOCOL)); // a client with the mod answers, and stays if it can follow
        current.join(p);
    }

    static void onLogout(ServerPlayer p) {
        ANSWERED.remove(p.getUUID());
        if (current == null) return;
        current.arrived.remove(p.getUUID());
        if (current.ready.remove(p.getUUID())) current.changed = true;
        if (current.votes.remove(p.getUUID()) != null) current.sendVotes();
        LobbyEvent.post(new LobbyEvent.Leave(current.server, p));
    }

    /** the guests' votes now: rule to value, by who (the gametests) */
    @ApiStatus.Internal
    public static Map<UUID, Map<String, String>> votes() { return current == null ? Map.of() : Map.copyOf(current.votes); }

    /** what the menus send up, each for the lobby there is (none after the start). some only a host runs */
    static void listen() {
        CueEvents.onMessage(Messages.HELLO, Lobby::hello);
        on(Messages.START, (l, p, host, v) -> { if (host) l.count(p, true); }); // host: hasSay, or for MODERATE isHost (receive)
        on(Messages.CANCEL, (l, p, host, v) -> { if (host) l.count(p, false); });
        on(Messages.READY, (l, p, host, v) -> l.ready(p, v.ready()));
        on(Messages.RULE, (l, p, host, v) -> { if (host) l.rule(v.rule(), v.value()); });
        on(Messages.TAKE_PHOTO, (l, p, host, v) -> { if (host || Config.GUEST_PHOTOS.get()) l.photo(p, v.look(), v.lens(), Skits.Mode.of(v.pose())); });
        on(Messages.USE_EMOTE, (l, p, host, v) -> { if (Config.WHEEL.get()) l.emote(p, LobbyData.emote(v.emote()).orElse(null), l.placeWith(v.at().orElse(-1))); });
        on(Messages.HAND, (l, p, host, v) -> { if (Config.WHEEL.get()) l.rps(p, v.entity(), v.hand()); });
        on(Messages.MODERATE, (l, p, host, v) -> { if (host) l.moderate(v.action(), v.player()); });
        on(Messages.NOTE, (l, p, host, v) -> { if (host) l.note(v.text()); });
        on(Messages.VOTE, (l, p, host, v) -> { if (!host) l.vote(p, v.rule(), v.value()); });
        CueEvents.onMessage(Messages.REST, (p, v) -> { // the pause menu's
            Component no = isHost(p) ? restStop(p) : Component.translatableWithFallback("livinglobby.rest.host", "Only the host can call a rest stop");
            if (no != null) p.sendSystemMessage(no.copy().withStyle(ChatFormatting.GRAY));
        });
    }

    private interface Handler<T> { void handle(Lobby lobby, ServerPlayer from, boolean host, T value); }

    private static final Map<CueMessage<?>, Handler<?>> HANDLERS = new HashMap<>(); // for receive

    private static <T> void on(CueMessage<T> type, Handler<T> h) {
        HANDLERS.put(type, h);
        CueEvents.onMessage(type, (p, v) -> receive(type, p, v));
    }

    /**
     * a menu's message as the server takes it, with the host's say or not (hasSay; over the guests, kicking and muting,
     * only a real host's: isHost). the gametests (src/gameTest) send theirs here too
     */
    @ApiStatus.Internal
    @SuppressWarnings("unchecked")
    public static <T> void receive(CueMessage<T> type, ServerPlayer p, T value) {
        Handler<T> h = (Handler<T>) HANDLERS.get(type);
        if (h != null && current != null) h.handle(current, p, type == Messages.MODERATE ? isHost(p) : hasSay(p), value);
    }

    /** whoever is a host (the start, the rules, the guests, the note): the world's owner, or on a server any operator */
    @ApiStatus.Internal
    public static boolean isHost(ServerPlayer p) {
        return served(p.level().getServer()) ? p.level().getServer().getPlayerList().isOp(p.getGameProfile()) : p.level().getServer().isSingleplayerOwner(p.getGameProfile());
    }

    /** a server's lobby, its operators the hosts, not a world's own: the gametests' server stands for one */
    private static boolean served(MinecraftServer s) { return s.isDedicatedServer() || s instanceof net.minecraft.gametest.framework.GameTestServer; }

    /** whoever has the host's say in the lobby: a host, or who stands in for one (standIn), all but over the guests */
    @ApiStatus.Internal
    public static boolean hasSay(ServerPlayer p) { return isHost(p) || current != null && current.standIn() == p; }

    /**
     * a server's lobby with no operator in it doesn't wait for one (Config.PASS_HOST): whoever's been in it longest, and
     * has the menu, has the host's say till an operator comes. a world's owner never leaves theirs (it closes with
     * them)
     */
    private @Nullable ServerPlayer standIn() {
        if (scene == null || !Config.PASS_HOST.get() || !served(server) || !hosts().isEmpty()) return null;
        List<ServerPlayer> in = scene.players();
        for (UUID id : arrived) {
            ServerPlayer q = server.getPlayerList().getPlayer(id);
            if (q != null && ANSWERED.contains(id) && in.contains(q)) return q;
        }
        return null;
    }

    /** a client's answer to the server's hello: one whose messages aren't these (another protocol) can't follow the lobby, and is told which version to get */
    @ApiStatus.Internal
    public static void hello(ServerPlayer p, Messages.Hello theirs) {
        if (theirs.protocol() == Messages.PROTOCOL) {
            ANSWERED.add(p.getUUID());
            return;
        }
        LOG.info("[livinglobby] {} has Living Lobby {} (protocol {}), this world {} ({}): turned away", p.getGameProfile().getName(), theirs.version(), theirs.protocol(),
                LivingLobby.version(), Messages.PROTOCOL);
        p.connection.disconnect(Component.translatableWithFallback("livinglobby.version", "This world has Living Lobby %s, and you have %s.\nGet the same version to join.",
                LivingLobby.version(), theirs.version()));
    }

    /** /reload: everyone in the lobby gets the wheel as the data packs have it now (LobbyData) */
    static void reloaded() {
        if (current == null || current.scene == null) return;
        for (ServerPlayer q : current.scene.players()) Cue.message(q, Messages.EMOTES, LobbyData.emotes());
    }

    /** the functions in this tag, for whoever this source is (operator rights, no output) */
    private static void run(MinecraftServer server, ResourceLocation tag, CommandSourceStack as) {
        //? if <26.4 {
        for (CommandFunction<CommandSourceStack> f : server.getFunctions().getTag(tag)) server.getFunctions().execute(f, as);
        //?} else
        /*for (CommandFunction<CommandSourceStack> f : server.getFunctions().getTag(tag).orElse(List.of())) server.getFunctions().execute(f, as);*/
    }

    private static CommandSourceStack as(ServerPlayer p) {
        //? if <1.21.11 {
        return p.createCommandSourceStack().withPermission(Commands.LEVEL_GAMEMASTERS).withSuppressedOutput();
        //?} else
        /*return p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER).withSuppressedOutput();*/
    }

    /** a muted player's chat goes nowhere (true), and they're told why */
    static boolean blocksChat(ServerPlayer p) {
        if (!MUTED.containsKey(p.getUUID())) return false;
        tellMuted(p);
        return true;
    }

    /** nor do /me, /msg and the like (mixin/CommandsMixin) */
    @ApiStatus.Internal
    public static boolean blocksCommand(com.mojang.brigadier.ParseResults<CommandSourceStack> parse) {
        var context = parse.getContext();
        return !context.getNodes().isEmpty() && blocks(context.getSource(), context.getNodes().get(0).getNode().getName());
    }

    /** the same from the command's text, its first word (an alias like /tell is its own node, as above) */
    public static boolean blocksCommand(CommandSourceStack source, String command) {
        String c = command.startsWith("/") ? command.substring(1) : command;
        int space = c.indexOf(' ');
        return blocks(source, space < 0 ? c : c.substring(0, space));
    }

    private static boolean blocks(CommandSourceStack source, String first) {
        if (source.getEntity() instanceof ServerPlayer p && MUTED.containsKey(p.getUUID()) && TALK.contains(first)) {
            tellMuted(p);
            return true;
        }
        return false;
    }

    static void tick() { if (current != null && current.director != null) current.tick0(); }

    /**
     * the host's, the world's owner or an operator (a server's console too): /livinglobby unmute <name> gives a guest
     * their chat back once the lobby has gone (in it, the menu does; it suggests whoever is muted), /livinglobby start
     * starts the countdown as the start button does (in a rest stop: Continue), /livinglobby note [text] leaves everyone a
     * note, or takes it down, /livinglobby rest calls a rest stop round whoever runs it
     */
    static void commands(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal(LivingLobby.ID)
                //? if <26
                .requires(Lobby::allowed)
                .then(Commands.literal("unmute").then(Commands.argument("name", StringArgumentType.word())
                        //? if <26.4 {
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(MUTED.values(), b))
                        //?} else
                        /*.suggests(net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, c, b) -> SharedSuggestionProvider.suggest(MUTED.values(), b)))*/
                        .executes(guard(c -> unmute(c.getSource(), StringArgumentType.getString(c, "name"))))))
                .then(Commands.literal("start").executes(guard(c -> start(c.getSource()))))
                .then(Commands.literal("rest").executes(guard(c -> rest(c.getSource()))))
                .then(Commands.literal("note").executes(guard(c -> note(c.getSource(), "")))
                        .then(Commands.argument("text", StringArgumentType.greedyString()).executes(guard(c -> note(c.getSource(), StringArgumentType.getString(c, "text")))))));
    }

    private static boolean allowed(CommandSourceStack s) { return s.getPlayer() != null && isHost(s.getPlayer()) || gamemaster(s); }

    /** 26.x takes only vanilla's permission checks in requires (a single player's host has none without cheats), so each command asks itself */
    private static com.mojang.brigadier.Command<CommandSourceStack> guard(com.mojang.brigadier.Command<CommandSourceStack> c) {
        return ctx -> {
            if (allowed(ctx.getSource())) return c.run(ctx);
            ctx.getSource().sendFailure(Component.translatableWithFallback("livinglobby.command.host", "Only the host can do that"));
            return 0;
        };
    }

    private static boolean gamemaster(CommandSourceStack s) {
        //? if <1.21.11 {
        return s.hasPermission(Commands.LEVEL_GAMEMASTERS);
        //?} else
        /*return s.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);*/
    }

    private static int start(CommandSourceStack source) {
        if (current == null) {
            source.sendFailure(Component.translatableWithFallback("livinglobby.nolobby", "There's no lobby now"));
            return 0;
        }
        if (current.count(null, true)) return 1;
        source.sendFailure(Component.translatableWithFallback("livinglobby.start.not", "It can't start right now"));
        return 0;
    }

    private static int rest(CommandSourceStack source) {
        ServerPlayer p = source.getPlayer();
        Component no = p == null ? Component.translatableWithFallback("livinglobby.rest.player", "Only a player can call a rest stop: everyone gathers round them") : restStop(p);
        if (no == null) return 1;
        source.sendFailure(no);
        return 0;
    }

    /**
     * a rest stop mid-game, round the host: the lobby again where they stand (photos, emotes, the chat), the world
     * waiting. no start at its end: Continue takes each back where they were (over). null when it's on, else why not
     */
    static @Nullable Component restStop(ServerPlayer host) {
        if (current != null || worldFile == null || worldState == null) return Component.translatableWithFallback("livinglobby.rest.busy", "There's a lobby on already");
        if (((ServerLevel) host.level()).dimensionType().hasCeiling()) return Component.translatableWithFallback("livinglobby.rest.sky", "A rest stop needs open sky");
        MinecraftServer server = host.level().getServer();
        State state = worldState;
        state.daylight = Rule.DAYLIGHT.get(server);
        state.weather = Rule.WEATHER.get(server);
        state.mobs = Rule.MOBS.get(server);
        Lobby l = new Lobby(server, worldFile, state, true, ((ServerLevel) host.level()), host.blockPosition());
        if (l.scene() == null) return Component.translatableWithFallback("livinglobby.rest.later", "Try again in a moment"); // the last one's still closing
        current = l;
        state.rest = true;
        write(worldFile, state);
        if (Config.FREEZE.get()) rules(server, false, false, false);
        LOG.info("[livinglobby] a rest stop round {}", host.getGameProfile().getName());
        run(server, OPENED, server.getFunctions().getGameLoopSender());
        LobbyEvent.post(new LobbyEvent.Open(server));
        l.gathering = true;
        List<ServerPlayer> all = new ArrayList<>(server.getPlayerList().getPlayers());
        all.remove(host);
        all.add(0, host); // the host in the middle
        all.removeIf(ServerPlayer::isDeadOrDying); // on the death screen: they come in once they log in again
        if (Config.RECAP.get()) l.recap(all);
        for (ServerPlayer q : all) {
            Cue.message(q, Messages.HELLO, new Messages.Hello(LivingLobby.version(), Messages.PROTOCOL));
            l.join(q);
        }
        l.gathering = false;
        return null;
    }

    private static int note(CommandSourceStack source, String text) {
        if (current == null) {
            source.sendFailure(Component.translatableWithFallback("livinglobby.nolobby", "There's no lobby now"));
            return 0;
        }
        current.note(text);
        String now = current.note();
        source.sendSuccess(() -> now.isEmpty() ? Component.translatableWithFallback("livinglobby.note.cleared", "The note is gone")
                : Component.translatableWithFallback("livinglobby.note.set", "The note is up: %s", now), false);
        return 1;
    }

    private static int unmute(CommandSourceStack source, String name) {
        UUID id = null;
        for (Map.Entry<UUID, String> e : MUTED.entrySet()) if (e.getValue().equalsIgnoreCase(name)) id = e.getKey();
        if (id == null) {
            source.sendFailure(Component.translatableWithFallback("livinglobby.unmute.none", "%s isn't muted", name));
            return 0;
        }
        String who = MUTED.remove(id);
        if (current != null) current.changed = true; // the lobby's list shows it
        ServerPlayer p = source.getServer().getPlayerList().getPlayer(id);
        if (p != null) p.sendSystemMessage(Component.translatableWithFallback("livinglobby.unmuted.you", "The host has unmuted you").withStyle(ChatFormatting.GRAY));
        source.sendSuccess(() -> Component.translatableWithFallback("livinglobby.unmuted", "%s can chat again", who), false);
        return 1;
    }

    /** the autotest: the camera and the skits wait while it poses everyone */
    public static void hold(boolean on) { held = on; }

    /** starts this skit right away (the autotest uses it): its id, ours without the namespace. false when there's no lobby, no such skit or nobody for it */
    public static boolean skit(String name) {
        ResourceLocation id = name.indexOf(':') < 0 ? ResourceLocation.tryBuild(LivingLobby.ID, name) : ResourceLocation.tryParse(name);
        return id != null && current != null && current.skits != null && current.skits.start(id);
    }

    /** this kind of shot now (the autotest looks at each) */
    public static boolean shot(String kind) { return current != null && current.director != null && current.director.play(kind); }

    /** whether this game is in its lobby right now */
    public static boolean on() { return current != null; }

    /** what the menus show right now (the autotest looks), null without a lobby */
    public static @Nullable LobbyInfo info() { return current == null ? null : current.state(); }

    /** whether it's a rest stop mid-game (restStop), not the lobby before the start */
    @ApiStatus.Internal
    public static boolean resting() { return current != null && current.rest; }

    /** where the lobby is, null without one */
    public static @Nullable Phase phase() { return current == null ? null : current.phase; }

    /** whether the start is counting down (the autotest looks) */
    public static boolean counting() { return phase() == Phase.COUNTDOWN; }

    // ---------------------------------------------------------------- for api/LivingLobbyApi

    /** everyone in the lobby, none without one */
    @ApiStatus.Internal
    public static List<ServerPlayer> players() { return current == null || current.scene == null ? List.of() : List.copyOf(current.scene.players()); }

    /** a host in the lobby: the world's owner, or on a server the first operator in, or who stands in for one */
    @ApiStatus.Internal
    public static @Nullable ServerPlayer host() { return current == null ? null : current.hosts().stream().findFirst().orElseGet(current::standIn); }

    @ApiStatus.Internal
    public static boolean ready(ServerPlayer p) { return current != null && current.ready.contains(p.getUUID()); }

    /** the countdown on (as the host's button, the addons asked first) or off. false when nothing changed */
    @ApiStatus.Internal
    public static boolean start(boolean on) { return current != null && current.count(null, on); }

    /** a group photo, framed by the server, in this look */
    @ApiStatus.Internal
    public static boolean photo(String look) {
        if (current == null || current.phase != Phase.WAITING) return false;
        current.photo(null, look, java.util.Optional.empty(), Skits.Mode.POSES);
        return current.phase == Phase.PHOTO;
    }

    /** p does this emote at someone in the lobby (null: into the camera) */
    @ApiStatus.Internal
    public static boolean emote(ServerPlayer p, ResourceLocation id, @Nullable ServerPlayer at) {
        if (current == null || current.scene == null) return false;
        return current.emote(p, LobbyData.emote(id).orElse(null), at == null ? null : current.scene.placeOf(at));
    }

    // ---------------------------------------------------------------- the lobby

    private void join(ServerPlayer p) {
        CueScene s = scene();
        if (s == null || !s.join(p)) {
            LOG.warn("[livinglobby] no place in the lobby for {}", p.getGameProfile().getName());
            return;
        }
        arrived.remove(p.getUUID());
        arrived.add(p.getUUID());
        GameProfile host = server.getSingleplayerProfile();
        Cue.message(p, Messages.EMOTES, LobbyData.emotes());
        if (recap != null) Cue.message(p, Messages.RECAP, recap);
        if (!rest) Cue.message(p, Messages.VOTES, ballot());
        Cue.message(p, Messages.OPEN, new Messages.Open(server.isDedicatedServer() ? "" : host != null ? host.getName() : p.getGameProfile().getName(), rest));
        changed = true; // everyone's list gets them, and they get the rules
        if (phase == Phase.COUNTDOWN) Cue.message(p, Messages.COUNTDOWN, new Messages.Countdown(left()));
        run(server, JOINED, as(p));
        LobbyTrigger.JOINED.fire(p, null);
        if (rest) LobbyTrigger.REST.fire(p, null);
        LobbyEvent.post(new LobbyEvent.Join(server, p));
        if (s.players().size() > 1 && !gathering) { // a friend: a puff where they appear, a chime, and the camera goes to them
            Vec3 at = s.placePos(s.placeOf(p)).add(0, 1, 0);
            ServerLevel level = s.level();
            level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 24, 0.25, 0.5, 0.25, 0.02);
            level.playSound(null, at.x, at.y, at.z, Sounds.JOIN, SoundSource.PLAYERS, 1.5f, 1);
            if (phase == Phase.WAITING) { // not in the middle of the start or a photo
                if (Config.WELCOME.get()) director.welcome(p);
                skits.welcome(s.placeOf(p));
            }
        }
    }

    /** opens the scene the first time someone needs it, so the layout sees the world as it is then */
    private @Nullable CueScene scene() {
        if (scene != null) return scene;
        ServerLevel level = home;
        long t = System.nanoTime();
        BlockPos spawn = center;
        places = Layout.places(level, spawn);
        place = 0;
        if (!rest && state.place != null && state.place.length == 3) { // where the host had it, if it's still one of them
            BlockPos had = new BlockPos(state.place[0], state.place[1], state.place[2]);
            for (int i = 0; i < places.size(); i++) if (places.get(i).origin().equals(had)) place = i;
        }
        Layout layout = places.get(place);
        t = (System.nanoTime() - t) / 1_000_000;
        try {
            scene = Cue.openAt(level, layout.origin(), layout.def(SCENE));
        } catch (CueException e) {
            LOG.error("[livinglobby] the lobby didn't open: {}", e.getMessage());
            return null;
        }
        LOG.info("[livinglobby] lobby at {} ({} blocks from the spawn) facing {}, {} places, {}% clear for the camera, found in {} ms; {} of {} to pick from", layout.origin().toShortString(),
                Math.round(Math.sqrt(layout.origin().distSqr(spawn))), layout.yaw(), layout.spots().size(), Math.round(layout.open() * 100), t, place + 1, places.size());
        scene.music(Sounds.MUSIC, 0.8f);
        scene.look(new CueLook(true, false, false)); // the menu has a chat of its own (client/LobbyChat)
        director = new Director(scene, layout);
        skits = new Skits(scene, director);
        director.begin();
        return scene;
    }

    private void tick0() {
        ticks++;
        // the timer mode counts from the first one in, or from when the host chose it; and from nothing once they've all gone
        if (Config.START.get() != Config.Start.TIMER || scene.players().isEmpty()) timerAt = -1;
        else if (timerAt < 0) timerAt = ticks;
        ServerPlayer stand = standIn(); // the host's say passed on: everyone's told who has it now
        if (!java.util.Objects.equals(stand == null ? null : stand.getUUID(), standingIn)) {
            standingIn = stand == null ? null : stand.getUUID();
            changed = true;
            if (stand != null) {
                LOG.info("[livinglobby] no operator in the lobby: {} stands in as its host", stand.getGameProfile().getName());
                Component told = Component.translatableWithFallback("livinglobby.host.passed", "%s hosts the lobby now: no operator is in it", stand.getDisplayName()).withStyle(ChatFormatting.GRAY);
                for (ServerPlayer q : scene.players()) q.sendSystemMessage(told);
            }
        }
        if (changed) {
            changed = false;
            send(true);
        } else if (ticks % 20 == 0) send(false);
        if (ticks % 20 == 0 && !rest && Config.VOTES.get() != voteMode) sendVotes(); // the host changed the setting
        switch (phase) {
            case COUNTDOWN -> {
                if (left() > 0) return;
                if (!rest && refused(null)) count(null, false); // something changed meanwhile: an addon says not yet after all
                else start();
                return;
            }
            case PHOTO -> {
                snap();
                return;
            }
            case MOVING -> {
                if (left() <= 0) move();
                return;
            }
            case WAITING -> {}
        }
        if (held) return;
        if (ticks % 20 == 0 && Config.TEAMS.get()) teams();
        if (!rest && ticks >= autoAgain && due()) { // the start's mode says go: once a second, while an addon says not yet
            autoAgain = ticks + 20;
            if (count(null, true)) return;
        }
        director.tick();
        if (!duels.isEmpty()) duels();
        //? if neoforge
        if (EMOTECRAFT) for (ServerPlayer q : scene.players()) skits.emotecraft(scene.placeOf(q), Emotecraft.playing(q));
        skits.tick();
    }

    /** the start's mode says go (Config.Start): every guest ready, enough players in, or the timer run out. never in the host's */
    private boolean due() {
        var in = scene.players();
        return switch (Config.START.get()) {
            case HOST -> false;
            case READY -> {
                int guests = 0, set = 0;
                for (ServerPlayer q : in) {
                    if (hasSay(q)) continue; // the host is as good as ready
                    guests++;
                    if (ready.contains(q.getUUID())) set++;
                }
                yield guests > 0 && set == guests;
            }
            case PLAYERS -> in.size() >= Config.START_PLAYERS.get();
            case TIMER -> timerAt >= 0 && ticks - timerAt >= Config.START_TIMER.get() * 20;
        };
    }

    /** the one way the phase changes: from now, for this many ticks */
    private void to(Phase next, int length) {
        if (Platform.dev()) LOG.info("[livinglobby] {} -> {}", phase, next);
        phase = next;
        phaseAt = ticks;
        phaseLength = length;
    }

    /** ticks to the end of the countdown or the photo */
    private int left() { return phaseLength - (ticks - phaseAt); }

    private void ready(ServerPlayer p, boolean on) {
        if (!(on ? ready.add(p.getUUID()) : ready.remove(p.getUUID()))) return;
        changed = true;
        if (on) {
            run(server, READY, as(p));
            LobbyTrigger.READY.fire(p, null);
        }
        LobbyEvent.post(new LobbyEvent.Ready(server, p, on));
    }

    /**
     * three seconds (or the host's) to the start (on), or calling them off; by: whoever pressed it, null for an addon.
     * the addons are asked first (refused). the camera moves in meanwhile, and the skits stop. false: nothing changed
     */
    private boolean count(@Nullable ServerPlayer by, boolean on) {
        if (on == (phase == Phase.COUNTDOWN)) return false;
        if (on && phase != Phase.WAITING) { // a photo or a move first: the host's button just goes back
            if (by != null) Cue.message(by, Messages.COUNTDOWN, new Messages.Countdown(-1));
            return false;
        }
        if (on && !rest && refused(by)) return false; // a rest stop's end isn't the start: the addons have no say
        int length = Config.countdownTicks();
        if (scene == null || on && length <= 0) {
            if (on) start();
            return on;
        }
        to(on ? Phase.COUNTDOWN : Phase.WAITING, on ? length : 0);
        if (on) {
            skits.stop();
            skits.rise(); // up off the grass: the game's about to start
            calloff();
            changed = true;
            director.countdown(length);
        } else {
            director.resume();
            skits.resume();
            autoAgain = ticks + 200; // called off: the start's mode lets it be a while
        }
        var c = new Messages.Countdown(on ? length : -1);
        for (ServerPlayer q : scene.players()) Cue.message(q, Messages.COUNTDOWN, c);
        LobbyEvent.post(new LobbyEvent.Countdown(server, by, c.ticks()));
        return true;
    }

    /**
     * the addons' say (LobbyEvent.Start.Pre), after someone still picking their origin (Origins): a reason not to start
     * yet goes under the start button, to whoever asked,
     * or to everyone when nobody did (an addon's call, the countdown's end, the start's mode), and the game doesn't start
     */
    private boolean refused(@Nullable ServerPlayer by) {
        //? if neoforge {
        ServerPlayer picking = ORIGINS ? Origins.picking(players()) : null; // neo origins' pick first: its screen's over their lobby
        //?} else
        /*ServerPlayer picking = null;*/ // neo origins is neoforge's only
        Component no = picking != null ? Component.translatable("livinglobby.start.origin", picking.getName())
                : LobbyEvent.post(new LobbyEvent.Start.Pre(server, players())).reason();
        if (no == null) {
            lastNo = "";
            return false;
        }
        if (!no.getString().equals(lastNo)) LOG.info("[livinglobby] not starting yet: {}", lastNo = no.getString()); // once, not every second of the start's mode
        var m = new Messages.Refused(no);
        if (by != null) Cue.message(by, Messages.REFUSED, m);
        else if (scene != null) for (ServerPlayer q : scene.players()) Cue.message(q, Messages.REFUSED, m);
        return true;
    }

    /** who has the host's say and is in: the world's owner, or on a server its operators */
    private List<ServerPlayer> hosts() {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer q : server.getPlayerList().getPlayers()) if (isHost(q)) out.add(q);
        return out;
    }

    /** the note everyone sees: the host's for this world, or the settings' (Config.NOTE) */
    private String note() { return state.note != null ? state.note : Config.NOTE.get(); }

    /** the host leaves a note (empty: none), a line of plain text */
    private void note(String text) {
        String clean = net.minecraft.util.StringUtil.filterText(text).trim();
        if (clean.length() > Config.NOTE_MAX) clean = clean.substring(0, Config.NOTE_MAX);
        if (clean.equals(note())) return;
        state.note = clean;
        write(file, state);
        changed = true;
    }

    /**
     * a group photo: the camera holds still on everyone, three seconds, a pose, and each of them saves the picture. its
     * look (namespace:name, from the resource packs: client/Photo; a client without that one takes it natural), and
     * the lens as whoever takes it framed it (client/Framing), or the server frames it. by: who, null for an addon
     */
    private void photo(@Nullable ServerPlayer by, String asked, java.util.Optional<Messages.Lens> lens, Skits.Mode mode) {
        if (scene == null || phase != Phase.WAITING || ticks < photoAgain) return;
        String look = asked.equals("none") || asked.length() <= 96 && asked.indexOf(':') > 0 && ResourceLocation.tryParse(asked) != null ? asked : "none";
        CamPose framed = null;
        if (lens.isPresent()) {
            Messages.Lens l = lens.get();
            Vec3 at = l.pos();
            if (!Double.isFinite(at.x) || !Double.isFinite(at.y) || !Double.isFinite(at.z) || !Float.isFinite(l.yaw()) || !Float.isFinite(l.pitch()) || !Float.isFinite(l.fov())) return;
            framed = new CamPose(at, l.yaw(), Mth.clamp(l.pitch(), -90, 90), 0, Mth.clamp(l.fov(), 30, 110));
        }
        to(Phase.PHOTO, SNAP + 30);
        photoBy = by;
        photoLook = look;
        calloff();
        skits.photo(SNAP, mode);
        director.photo(SNAP + 40, framed);
        for (ServerPlayer q : scene.players()) Cue.message(q, Messages.PHOTO, new Messages.PhotoAt(SNAP, look));
    }

    /**
     * what someone picked on their wheel, into the camera, or at whoever they pointed at (to: the place of a player or a
     * mannequin, null for nobody). not while the start counts down; while a photo counts down it's their pose in it
     * (Skits.pose), into the lens. the addons hear it first, and may cancel it (LobbyEvent.UseEmote). true: it plays
     */
    private boolean emote(ServerPlayer p, @Nullable Emote e, @Nullable String to) {
        String place = scene == null ? null : scene.placeOf(p);
        boolean posing = phase == Phase.PHOTO;
        if (e == null || place == null || phase != Phase.WAITING && !posing || e.action() == Emote.Action.RPS) return false; // rps goes by challenges (rps)
        if (place.equals(to) || posing) to = null;
        if (LobbyEvent.post(new LobbyEvent.UseEmote(server, p, e, to == null ? null : playerAt(to))).isCanceled()) return false;
        //? if neoforge
        if (EMOTECRAFT && Emotecraft.playing(p)) Emotecraft.stop(p); // ours takes over from emotecraft's
        boolean played;
        if (posing) played = skits.pose(place, e);
        else {
            int before = skits.ownSince(place);
            changed |= skits.own(place, e, to); // sitting down or getting up: the wheel says which next
            played = skits.ownSince(place) != before;
        }
        if (played) LobbyTrigger.EMOTE.fire(p, e.id().toString());
        return played;
    }

    /**
     * rock, paper, scissors (the wheel): the hand p picked against whoever has this entity id, or the answer to that
     * one's challenge; off: no thanks, or taking one's own back. the one asked gets to pick (client/LobbyScreen); a
     * mannequin picks for itself (duels)
     */
    private void rps(ServerPlayer p, int at, String hand) {
        String place = scene == null ? null : scene.placeOf(p), other = placeWith(at);
        boolean off = hand.equals("off");
        if (place == null || other == null || other.equals(place) || phase != Phase.WAITING || !off && !Skits.HANDS.contains(hand)) return;
        Duel theirs = duels.get(other);
        if (theirs != null && theirs.to.equals(place)) { // the answer to theirs
            duels.remove(other);
            if (off) skits.declined(other, place);
            else skits.rps(other, theirs.hand, place, hand);
            changed = true; // nobody sits through it
            return;
        }
        Duel mine = duels.remove(place);
        if (mine != null) calloff(mine); // whoever they asked before: never mind
        if (off) return;
        duels.put(place, new Duel(p.getId(), other, hand, ticks));
        skits.challenge(place, other, RPS_WAIT);
        changed = true;
        ServerPlayer them = playerAt(other);
        if (them != null) Cue.message(them, Messages.CHALLENGE, new Messages.Challenge(p.getId(), java.util.Optional.of(p.getGameProfile().getName())));
    }

    /** the challenges: a mannequin answers in a moment, a player in RPS_WAIT ticks or never (a shrug). one whose asker has gone goes too */
    private void duels() {
        duels.entrySet().removeIf(e -> {
            Duel d = e.getValue();
            if (scene.actorId(e.getKey()) != d.fromId) {
                calloff(d);
                return true;
            }
            ServerPlayer them = playerAt(d.to);
            if (them == null && scene.actorId(d.to) >= 0 && ticks - d.at >= RPS_MANNEQUIN) {
                skits.rps(e.getKey(), d.hand, d.to, Skits.HANDS.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(3)));
                changed = true;
                return true;
            }
            if (ticks - d.at < RPS_WAIT) return false;
            calloff(d);
            skits.declined(e.getKey(), null);
            return true;
        });
    }

    /** every challenge off: a photo or the start */
    private void calloff() {
        duels.values().forEach(this::calloff);
        duels.clear();
    }

    /** the one asked is told it's off: their picker goes */
    private void calloff(Duel d) {
        ServerPlayer them = playerAt(d.to);
        if (them != null) Cue.message(them, Messages.CHALLENGE, new Messages.Challenge(d.fromId, java.util.Optional.empty()));
    }

    private @Nullable ServerPlayer playerAt(String place) {
        for (ServerPlayer q : scene.players()) if (place.equals(scene.placeOf(q))) return q;
        return null;
    }

    /** the place of whoever has this entity id, a player or a mannequin */
    private @Nullable String placeWith(int id) {
        if (id < 0 || scene == null) return null;
        for (String o : scene.def().places().keySet()) if (scene.actorId(o) == id) return o;
        return null;
    }

    private void snap() {
        skits.beats(); // turning to the lens, then the poses one by one (Skits.photo)
        if (ticks - phaseAt == SNAP) { // the shutter, on every client now
            for (ServerPlayer q : players()) LobbyTrigger.PHOTO.fire(q, photoLook);
            LobbyEvent.post(new LobbyEvent.PhotoTaken(server, photoBy, photoLook, players()));
        }
        if (left() > 0) return;
        to(Phase.WAITING, 0);
        photoAgain = ticks + 60;
        skits.relax();
        skits.resume();
        director.resume();
    }

    private void rule(String what, String value) {
        if (rest) return; // mid-game: the rules are the world's now
        boolean on = value.equals("true");
        switch (what) {
            case "difficulty" -> difficulty(value);
            case "keep" -> Rule.KEEP_INVENTORY.set(server, on);
            case "pvp" -> {
                state.pvp = on;
                Rule.PVP.set(server, on);
                write(file, state);
            }
            case "place" -> {
                try {
                    place(Integer.parseInt(value));
                } catch (NumberFormatException e) {
                    return;
                }
            }
            default -> { return; }
        }
        changed = true;
        boolean voted = false; // decided: its votes are done
        for (var it = votes.values().iterator(); it.hasNext(); ) {
            Map<String, String> v = it.next();
            voted |= v.remove(what) != null;
            if (v.isEmpty()) it.remove();
        }
        if (voted) sendVotes();
    }

    /** a rule's value now, as the menus and the votes say it */
    private String now(String rule) {
        LobbyInfo s = state();
        return switch (rule) {
            case "difficulty" -> s.difficulty();
            case "keep" -> String.valueOf(s.keep());
            case "pvp" -> String.valueOf(s.pvp());
            default -> String.valueOf(s.place());
        };
    }

    /**
     * a guest votes for a rule's value (Config.VOTES); for the value it is now: no vote. the host sees them all in the
     * rules' panel, and with the majority mode, once more than half of everyone in wants the same, it's so
     */
    private void vote(ServerPlayer p, String rule, String value) {
        if (rest || scene == null || Config.VOTES.get() == Config.Votes.OFF || !VOTABLE.contains(rule) || value.length() > 16) return;
        Map<String, String> mine = votes.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        if (value.equals(now(rule))) mine.remove(rule);
        else mine.put(rule, value);
        if (mine.isEmpty()) votes.remove(p.getUUID());
        long all = votes.values().stream().filter(v -> value.equals(v.get(rule))).count();
        if (Config.VOTES.get() == Config.Votes.MAJORITY && all * 2 > scene.players().size()) {
            rule(rule, value); // and its votes go
            if (now(rule).equals(value) || rule.equals("place")) {
                LOG.info("[livinglobby] the vote: {} {}", rule, value);
                Component said = Component.translatableWithFallback("livinglobby.vote.passed", "The vote decided: %s", ruleName(rule, value)).withStyle(ChatFormatting.GRAY);
                for (ServerPlayer q : scene.players()) q.sendSystemMessage(said);
                return;
            }
        }
        sendVotes();
    }

    /** "Difficulty: Hard", in each one's language */
    private static Component ruleName(String rule, String value) {
        Component v = switch (rule) {
            case "difficulty" -> Component.translatable(value.equals("hardcore") ? "selectWorld.gameMode.hardcore" : "options.difficulty." + value);
            case "place" -> Component.literal(String.valueOf(Integer.parseInt(value) + 1));
            default -> net.minecraft.network.chat.CommonComponents.optionStatus(value.equals("true"));
        };
        return Component.translatable("options.generic_value", Component.translatable(switch (rule) {
            case "difficulty" -> "options.difficulty";
            case "keep" -> "livinglobby.rules.keep";
            case "place" -> "livinglobby.rules.place";
            default -> "livinglobby.rules.pvp";
        }), v);
    }

    private Messages.Votes ballot() {
        List<Messages.Voted> all = new ArrayList<>();
        votes.forEach((who, v) -> v.forEach((r, value) -> all.add(new Messages.Voted(who, r, value))));
        return new Messages.Votes(Config.VOTES.get().key(), all);
    }

    /** everyone gets the votes as they are now (and the setting's mode; off: none) */
    private void sendVotes() {
        voteMode = Config.VOTES.get();
        if (voteMode == Config.Votes.OFF) votes.clear();
        if (scene == null) return;
        Messages.Votes v = ballot();
        for (ServerPlayer q : scene.players()) Cue.message(q, Messages.VOTES, v);
    }

    /**
     * the host picks another of the places found (Layout.places): everyone's picture goes black, the lobby moves there
     * with them (Cue.moveAt) and the camera shows it. a pick while it's still black goes there instead; while it counts
     * down or takes a photo the menu just gets told where it still is
     */
    private void place(int i) {
        if (scene == null || places.size() < 2 || phase != Phase.WAITING && phase != Phase.MOVING) return;
        placeTo = Math.floorMod(i, places.size());
        if (phase == Phase.MOVING || placeTo == place) return;
        scene.fade(1, MOVE);
        to(Phase.MOVING, MOVE);
    }

    /** the picture's black: everyone goes on to the place picked, the camera starts over there, and the world remembers it */
    private void move() {
        to(Phase.WAITING, 0);
        changed = true;
        if (placeTo == place) { // back and forth while it went black: nothing to move
            scene.fade(0, MOVE);
            return;
        }
        Layout l = places.get(placeTo);
        try {
            scene = Cue.moveAt(scene, l.origin(), l.def(SCENE)); // the picture fades in once the world there is in
        } catch (CueException e) {
            LOG.error("[livinglobby] the lobby didn't move: {}", e.getMessage());
            scene.fade(0, MOVE);
            return;
        }
        place = placeTo;
        director = new Director(scene, l);
        skits.moved(scene, director);
        director.begin();
        state.place = place == 0 ? null : new int[]{l.origin().getX(), l.origin().getY(), l.origin().getZ()};
        write(file, state);
        LOG.info("[livinglobby] lobby moved to {} ({} of {})", l.origin().toShortString(), place + 1, places.size());
    }

    /** peaceful to hard, or hardcore: hard for good and a spectator after dying, for a survival world only */
    private void difficulty(String name) {
        boolean hardcore = name.equals("hardcore");
        Difficulty d = hardcore ? Difficulty.HARD : Difficulty.byName(name);
        if (d == null || hardcore && !canHardcore()) return;
        if (server.getWorldData() instanceof PrimaryLevelData data) {
            PrimaryLevelDataAccessor a = (PrimaryLevelDataAccessor) data;
            LevelSettings s = a.livinglobby$getSettings();
            //? if >=26 {
            /*if (s.difficultySettings().hardcore() != hardcore) a.livinglobby$setSettings(new LevelSettings(s.levelName(), s.gameType(),
                    new LevelSettings.DifficultySettings(s.difficultySettings().difficulty(), hardcore, s.difficultySettings().locked()), s.allowCommands(), s.dataConfiguration()));
            *///?} else {
            if (s.hardcore() != hardcore) a.livinglobby$setSettings(new LevelSettings(s.levelName(), s.gameType(), hardcore, s.difficulty(),
                    //? if neoforge {
                    s.allowCommands(), s.gameRules(), s.getDataConfiguration(), s.getLifecycle()));
                    //?} else
                    /*s.allowCommands(), s.gameRules(), s.getDataConfiguration()));*/
            //?}
        }
        server.setDifficulty(d, true); // after hardcore: hardcore keeps it at hard
    }

    private boolean canHardcore() { return server.getDefaultGameType() == GameType.SURVIVAL; }

    /** the host's say over a guest: out of the game (they can come back), or no chat for them while the world is open */
    private void moderate(String what, UUID uuid) {
        ServerPlayer p = server.getPlayerList().getPlayer(uuid);
        if (p != null && isHost(p)) return; // never a host, whatever the menu says
        switch (what) {
            case "kick" -> { if (p != null) p.connection.disconnect(Component.translatableWithFallback("livinglobby.kicked", "The host asked you to leave the lobby")); }
            case "mute" -> { if (p != null) changed |= MUTED.put(uuid, p.getGameProfile().getName()) == null; }
            case "unmute" -> changed |= MUTED.remove(uuid) != null;
            default -> {}
        }
    }

    private static void tellMuted(ServerPlayer p) {
        p.sendSystemMessage(Component.translatableWithFallback("livinglobby.muted.you", "The host has muted you").withStyle(ChatFormatting.GRAY));
    }

    /** everyone in the lobby gets the menu's state: always, or only when it's not what they have */
    private void send(boolean always) {
        if (scene == null) return;
        LobbyInfo s = state();
        if (!always && s.equals(sent)) return;
        sent = s;
        for (ServerPlayer q : scene.players()) Cue.message(q, Messages.STATE, s);
    }

    private LobbyInfo state() {
        List<UUID> sitting = new ArrayList<>(), hosts = new ArrayList<>();
        if (scene != null) for (ServerPlayer q : scene.players()) if (skits.sitting(scene.placeOf(q))) sitting.add(q.getUUID());
        for (ServerPlayer q : hosts()) hosts.add(q.getUUID());
        ServerPlayer stand = standIn();
        if (stand != null) hosts.add(stand.getUUID()); // a crown and the start button, not the say over the guests (the menu asks the player's own rights)
        Config.Start mode = rest ? Config.Start.HOST : Config.START.get(); // a rest stop ends when the host says
        int startIn = mode == Config.Start.TIMER && timerAt >= 0 ? Math.max(0, Config.START_TIMER.get() * 20 - (ticks - timerAt)) : -1;
        return new LobbyInfo(List.copyOf(ready), List.copyOf(MUTED.keySet()), sitting,
                server.isHardcore() ? "hardcore" : server.getWorldData().getDifficulty().getKey(), Rule.KEEP_INVENTORY.get(server),
                Rule.PVP.get(server), canHardcore(), Config.GUEST_PHOTOS.get(), Config.WHEEL.get(), hosts, mode.key(), Config.START_PLAYERS.get(), startIn, note(),
                phase == Phase.MOVING ? placeTo : place, Math.max(1, places.size()));
    }

    /** everyone's own view glides back from the shot, right where they stand, and the world goes on */
    private void start() {
        if (rest) {
            over();
            return;
        }
        current = null;
        rules(server, state.daylight, state.weather, state.mobs);
        state.lobby = false;
        write(file, state);
        List<ServerPlayer> players = scene == null ? List.of() : List.copyOf(scene.players());
        for (ServerPlayer p : players) {
            scene.leaveInPlace(p, Transition.blend(50));
            Cue.message(p, Messages.STARTED, net.minecraft.util.Unit.INSTANCE);
        }
        if (scene != null) scene.close();
        LOG.info("[livinglobby] the game starts");
        for (ServerPlayer p : players) {
            run(server, STARTED, as(p)); // a starter kit, a title: the data packs' say
            LobbyTrigger.STARTED.fire(p, null);
        }
        LobbyEvent.post(new LobbyEvent.Start.Post(server, players)); // and the addons'
        if (!MUTED.isEmpty()) for (ServerPlayer h : hosts()) h.sendSystemMessage(stillMuted());
    }

    /** a rest stop's Continue: each fades out and goes back where they were (CueLib kept the way back), and the world goes on */
    /** what these did since the last stop (Recap), for everyone at this one; their counts now are kept for the next */
    private void recap(List<ServerPlayer> players) {
        List<Recap> lines = LobbyData.recaps();
        if (state.since == null) state.since = new HashMap<>();
        long t = System.nanoTime();
        recap = Recap.of(players, lines, state.since);
        for (ServerPlayer p : players) state.since.put(p.getUUID().toString(), Recap.counts(p, lines));
        write(file, state);
        LOG.info("[livinglobby] the recap: {} lines for {} players in {} ms", recap.lines().size(), players.size(), (System.nanoTime() - t) / 1_000_000);
    }

    private void over() {
        current = null;
        rules(server, state.daylight, state.weather, state.mobs);
        state.rest = false;
        write(file, state);
        if (scene != null) {
            for (ServerPlayer p : scene.players()) Cue.message(p, Messages.STARTED, net.minecraft.util.Unit.INSTANCE);
            scene.close();
        }
        LOG.info("[livinglobby] the rest stop's over");
    }

    /**
     * teammates (the scoreboard's) stand side by side (Teams.moves): each team where its first one along the arc stands,
     * a step at a time through a free place (none, with everyone's places taken: they stay)
     */
    private void teams() {
        List<String> at = new ArrayList<>();
        List<String> teams = new ArrayList<>();
        List<ServerPlayer> who = new ArrayList<>();
        for (String o : places.get(place).arc()) {
            ServerPlayer q = playerAt(o);
            if (q == null) continue;
            who.add(q);
            at.add(o);
            teams.add(q.getTeam() == null ? null : q.getTeam().getName());
        }
        String spare = null;
        for (String o : scene.freePlaces()) if (scene.actorId(o) < 0) spare = o; // no mannequin there either
        if (spare == null || teams.stream().allMatch(java.util.Objects::isNull)) return;
        List<Teams.Move> moves = Teams.moves(at, teams, spare);
        for (Teams.Move m : moves) scene.join(who.get(m.who()), m.to());
        if (!moves.isEmpty()) changed = true; // who sits is by place
    }

    /** the host, as the game starts: who still can't chat, each name a click that gives it back */
    private static Component stillMuted() {
        MutableComponent names = Component.empty();
        for (String name : MUTED.values()) {
            if (!names.getSiblings().isEmpty()) names.append(", ");
            names.append(Component.literal(name).withStyle(s -> s.withUnderlined(true).withColor(ChatFormatting.WHITE)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + LivingLobby.ID + " unmute " + name))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("livinglobby.unmute")))));
        }
        return Component.translatable("livinglobby.muted.still", names).withStyle(ChatFormatting.GRAY);
    }

    private static void rules(MinecraftServer server, boolean daylight, boolean weather, boolean mobs) {
        Rule.DAYLIGHT.set(server, daylight);
        Rule.WEATHER.set(server, weather);
        Rule.MOBS.set(server, mobs);
    }

    private static @Nullable State read(Path file) {
        if (!Files.exists(file)) return null;
        try {
            return GSON.fromJson(Files.readString(file), State.class);
        } catch (IOException | RuntimeException e) {
            LOG.error("[livinglobby] can't read {}, leaving the world as it is", file, e);
            return null;
        }
    }

    private static void write(Path file, State state) {
        try {
            Files.writeString(file, GSON.toJson(state));
        } catch (IOException e) {
            LOG.error("[livinglobby] can't write {}", file, e);
        }
    }
}
