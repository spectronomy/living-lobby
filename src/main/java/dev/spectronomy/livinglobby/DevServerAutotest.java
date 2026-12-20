package dev.spectronomy.livinglobby;

import com.mojang.logging.LogUtils;
import dev.spectronomy.livinglobby.api.LobbyEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * runAutotestServer, with runAutotestCarol beside it: the lobby on a dedicated server. a new world opens in its lobby,
 * Carol comes in as a guest (the server's note, an operator starts it), is made an operator (the start button, the
 * rules) and writes a note of her own, no longer one she stands in as the host (no operator in), then the start's modes go by: enough players, everyone ready, and a timer that
 * starts the game by itself. they pass notes through files in run-autotest/dedicated (client/DevAutotest is Carol's
 * side). log lines start with [livinglobby autotest]; the server stops at the end. does nothing in a normal game
 */
public final class DevServerAutotest {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Path DIR = Path.of(System.getProperty("livinglobby.autotest.dir", "."));
    public static final String NOTE = "Welcome! The portal is behind the hill", HERS = "Bring a bed"; // the server's note, and Carol's from the menu

    private record Step(String name, Predicate<MinecraftServer> ready, Consumer<MinecraftServer> then) {}

    private static int step, ticks, countdowns;
    private static boolean failed, startedHeard, byNobody;
    private static Path world = Path.of(".");

    private static final List<Step> STEPS = List.of(
            new Step("carol in", s -> Lobby.players().size() == 1 && ticks >= 60, s -> {
                ServerPlayer carol = carol();
                check(!Lobby.isHost(carol) && Lobby.host() == null, "a guest on a server isn't its host (" + carol.getGameProfile().getName() + ")");
                LobbyInfo i = Lobby.info();
                check(i != null && i.note().equals(NOTE) && i.start().equals("host") && i.hosts().isEmpty(), "her menu has the server's note, and the host's start with no host in (" + i + ")");
                write("in.txt");
            }),
            new Step("op", s -> exists("c_waiting.txt"), s -> {
                s.getPlayerList().op(carol().getGameProfile());
                check(Lobby.isHost(carol()), "an operator is a host");
                write("op.txt");
            }),
            new Step("noted", s -> Lobby.info() != null && Lobby.info().note().equals(HERS) && exists("c_note.txt"), s -> {
                check(read(world.resolve("livinglobby.json")).contains(HERS), "an operator's note from the menu, kept in the world (livinglobby.json)");
                s.getPlayerList().deop(carol().getGameProfile());
                Config.PASS_HOST.set(true);
                write("stand_in.txt");
            }),
            new Step("stand in", s -> exists("c_stand_in.txt"), s -> {
                check(Lobby.hasSay(carol()) && !Lobby.isHost(carol()) && Lobby.host() == carol(), "no operator in: Carol stands in as the host, not an operator");
                Config.PASS_HOST.set(false);
                Config.START_PLAYERS.set(2);
                Config.START.set(Config.Start.PLAYERS);
                write("players.txt");
            }),
            new Step("ready mode", s -> exists("c_players.txt"), s -> {
                check(Lobby.on(), "one player of two: the players' mode waits");
                Config.START.set(Config.Start.READY);
                write("ready_mode.txt");
            }),
            new Step("timer", s -> exists("c_ready_mode.txt"), s -> {
                check(Lobby.on(), "a guest not ready yet: the ready mode waits");
                Config.START_TIMER.set(12);
                Config.START.set(Config.Start.TIMER);
                write("timer.txt");
            }),
            new Step("started", s -> !Lobby.on(), s -> {
                check(countdowns >= 1 && byNobody && startedHeard, "the timer starts it by itself: the countdown nobody pressed, then the start");
                check(read(world.resolve("livinglobby.json")).contains("\"lobby\": false"), "the world remembers it started");
                check(Rule.DAYLIGHT.get(s) && Rule.WEATHER.get(s) && Rule.MOBS.get(s), "time, weather and mobs go on");
                List<ServerPlayer> in = s.getPlayerList().getPlayers();
                check(!in.isEmpty() && in.stream().allMatch(p -> p.getInventory().countItem(Items.FILLED_MAP) == 0), "nobody gets a map of the photo");
                write("started.txt");
            }),
            new Step("done", s -> exists("c_done.txt") || ticks >= 20 * 30, DevServerAutotest::finish));

    static void register() {
        //? if fabric {
        /*net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(DevServerAutotest::started);
        *///?} else if forge {
        /*net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerStartedEvent e) -> started(e.getServer()));*/
        //?} else
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> started(e.getServer())); // after Lobby's: it's registered first
        LivingLobby.onTick(DevServerAutotest::tick);
        LobbyEvent.listen(LobbyEvent.Countdown.class, e -> {
            if (!e.on()) return;
            countdowns++;
            byNobody = e.by() == null;
        });
        LobbyEvent.listen(LobbyEvent.Start.Post.class, e -> startedHeard = true);
    }

    private static void started(MinecraftServer s) {
        world = s.getWorldPath(LevelResource.ROOT);
        check(s.isDedicatedServer() && Lobby.on(), "a new world on a dedicated server opens in its lobby");
        Config.START.set(Config.Start.HOST);
        Config.NOTE.set(NOTE);
        Config.PASS_HOST.set(false); // she's a guest first, waiting for an operator
        write("server_up.txt");
    }

    private static void tick(MinecraftServer s) {
        if (step >= STEPS.size()) return;
        ticks++;
        Step st = STEPS.get(step);
        if (st.ready.test(s)) {
            step++;
            ticks = 0;
            LOG.info("[livinglobby autotest] {}", st.name);
            st.then.accept(s);
        } else if (ticks > 20 * 180) {
            check(false, "stuck at " + st.name);
            finish(s);
        }
    }

    private static ServerPlayer carol() { return Lobby.players().get(0); }

    private static void finish(MinecraftServer s) {
        step = STEPS.size();
        LOG.info("[livinglobby autotest] {}", failed ? "FAILED" : "all ok");
        s.halt(false);
    }

    private static void check(boolean ok, String what) {
        if (ok) LOG.info("[livinglobby autotest] ok: {}", what);
        else {
            failed = true;
            LOG.error("[livinglobby autotest] FAILED: {}", what);
        }
    }

    private static boolean exists(String name) { return Files.exists(DIR.resolve(name)); }

    private static String read(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            return "";
        }
    }

    private static void write(String name) {
        try {
            Files.writeString(DIR.resolve(name), "1");
        } catch (IOException e) {
            LOG.error("[livinglobby autotest] can't write {}", name, e);
        }
    }

    private DevServerAutotest() {}
}
