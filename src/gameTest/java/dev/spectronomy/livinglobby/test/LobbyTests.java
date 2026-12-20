package dev.spectronomy.livinglobby.test;

import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.Lobby;
import dev.spectronomy.livinglobby.Messages;
import dev.spectronomy.livinglobby.LivingLobby;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import dev.spectronomy.livinglobby.Rule;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * the lobby's server side without a client (gradlew runGameTestServer): two players who aren't there (the game's mock
 * players, whose packets go nowhere), the host's say and a guest's, the way the menus' messages come in (Lobby.receive).
 * the test server stands for a dedicated one: with no operator in, the first one in stands in as the host (not over
 * the guests), an operator takes it back, and when the one standing in leaves, the next one does. one test, in order:
 * the start at its end closes the lobby for the whole server
 */
@GameTestHolder(LivingLobby.ID)
@PrefixGameTestTemplate(false)
public final class LobbyTests {
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void lobby(GameTestHelper h) {
        ServerPlayer[] who = new ServerPlayer[3]; // the host, two guests
        h.startSequence()
                // a new world opens in its lobby, and the world waits
                .thenExecute(() -> {
                    h.assertTrue(Lobby.on(), "a new world opens in its lobby");
                    h.assertFalse(Rule.DAYLIGHT.get(h.getLevel().getServer()), "the day stands still");
                    h.assertFalse(Rule.MOBS.get(h.getLevel().getServer()), "no mobs come");
                    who[0] = h.makeMockServerPlayerInLevel();
                    who[1] = h.makeMockServerPlayerInLevel();
                    who[2] = h.makeMockServerPlayerInLevel();
                })
                .thenWaitUntil(() -> h.assertTrue(Lobby.players().containsAll(java.util.List.of(who)), "all three stand in the lobby"))
                // the host's say: nobody's an operator, so the first one in (whose client answered) stands in
                .thenExecute(() -> {
                    h.assertFalse(Lobby.hasSay(who[0]), "a client that never answered the hello doesn't host");
                    for (ServerPlayer p : who) Lobby.hello(p, new Messages.Hello(LivingLobby.version(), Messages.PROTOCOL));
                    h.assertTrue(Lobby.hasSay(who[0]) && !Lobby.isHost(who[0]), "no operator in: the first one in stands in as the host");
                    h.assertFalse(Lobby.hasSay(who[1]), "the second one's a guest");
                    h.assertTrue(Lobby.host() == who[0], "and is the lobby's host");
                    Lobby.receive(Messages.MODERATE, who[0], new Messages.Moderate("mute", who[1].getUUID()));
                    h.assertFalse(Lobby.info().muted(who[1].getUUID()), "standing in, they can't mute anyone");
                    server(h).getPlayerList().op(who[1].getGameProfile());
                    h.assertTrue(Lobby.isHost(who[1]) && !Lobby.hasSay(who[0]), "an operator comes: the say is theirs");
                    server(h).getPlayerList().deop(who[1].getGameProfile());
                    h.assertTrue(Lobby.hasSay(who[0]) && !Lobby.hasSay(who[1]), "no operator again: back to the first one in");
                })
                // ready, and not
                .thenExecute(() -> {
                    Lobby.receive(Messages.READY, who[1], new Messages.Ready(true));
                    h.assertTrue(Lobby.ready(who[1]), "a guest says they're ready");
                    Lobby.receive(Messages.READY, who[1], new Messages.Ready(false));
                    h.assertFalse(Lobby.ready(who[1]), "and takes it back");
                    Lobby.receive(Messages.READY, who[1], new Messages.Ready(true));
                })
                // the rules: the host's say only
                .thenExecute(() -> {
                    boolean keep = Rule.KEEP_INVENTORY.get(h.getLevel().getServer());
                    Lobby.receive(Messages.RULE, who[1], new Messages.Rule("keep", String.valueOf(!keep)));
                    h.assertTrue(Rule.KEEP_INVENTORY.get(h.getLevel().getServer()) == keep, "a guest can't change the rules");
                    Lobby.receive(Messages.RULE, who[0], new Messages.Rule("keep", String.valueOf(!keep)));
                    h.assertTrue(Rule.KEEP_INVENTORY.get(h.getLevel().getServer()) != keep, "the host can");
                    Lobby.receive(Messages.RULE, who[0], new Messages.Rule("pvp", "false"));
                    h.assertFalse(Rule.PVP.get(h.getLevel().getServer()), "no pvp");
                    Lobby.receive(Messages.RULE, who[0], new Messages.Rule("keep", String.valueOf(keep)));
                })
                // the guests' votes: the host sees them and decides; with the majority mode, more than half of everyone in decides
                .thenExecute(() -> {
                    boolean keep = Rule.KEEP_INVENTORY.get(h.getLevel().getServer());
                    Config.VOTES.set(Config.Votes.ADVICE);
                    Lobby.receive(Messages.VOTE, who[1], new Messages.Rule("keep", String.valueOf(!keep)));
                    h.assertTrue(String.valueOf(!keep).equals(Lobby.votes().getOrDefault(who[1].getUUID(), java.util.Map.of()).get("keep")), "a guest's vote is kept");
                    h.assertTrue(Rule.KEEP_INVENTORY.get(h.getLevel().getServer()) == keep, "and only shown, the host decides");
                    Lobby.receive(Messages.VOTE, who[0], new Messages.Rule("pvp", "true"));
                    h.assertFalse(Lobby.votes().containsKey(who[0].getUUID()), "the host doesn't vote: they decide");
                    Lobby.receive(Messages.VOTE, who[1], new Messages.Rule("keep", String.valueOf(keep)));
                    h.assertTrue(Lobby.votes().isEmpty(), "a vote for the value it is takes it back");
                    Lobby.receive(Messages.VOTE, who[1], new Messages.Rule("keep", String.valueOf(!keep)));
                    Lobby.receive(Messages.RULE, who[0], new Messages.Rule("pvp", "true"));
                    h.assertFalse(Lobby.votes().isEmpty(), "another rule decided leaves this one's votes");
                    Lobby.receive(Messages.RULE, who[0], new Messages.Rule("keep", String.valueOf(!keep)));
                    h.assertTrue(Lobby.votes().isEmpty(), "the host decided: its votes are done");
                    Config.VOTES.set(Config.Votes.MAJORITY);
                    Lobby.receive(Messages.VOTE, who[1], new Messages.Rule("keep", String.valueOf(keep)));
                    h.assertTrue(Rule.KEEP_INVENTORY.get(h.getLevel().getServer()) != keep, "one of three isn't more than half");
                    Lobby.receive(Messages.VOTE, who[2], new Messages.Rule("keep", String.valueOf(keep)));
                    h.assertTrue(Rule.KEEP_INVENTORY.get(h.getLevel().getServer()) == keep, "two of three are: the vote decides");
                    h.assertTrue(Lobby.votes().isEmpty(), "and the votes are done");
                    Config.VOTES.set(Config.Votes.ADVICE);
                })
                // the countdown: a guest's start does nothing, the host's counts, a cancel stops it
                .thenExecute(() -> {
                    Lobby.receive(Messages.START, who[1], Unit.INSTANCE);
                    h.assertFalse(Lobby.counting(), "a guest can't start");
                    Lobby.receive(Messages.START, who[0], Unit.INSTANCE);
                    h.assertTrue(Lobby.counting(), "the host's start counts down");
                })
                .thenExecuteAfter(20, () -> {
                    h.assertTrue(Lobby.counting() && Lobby.on(), "still counting a second later");
                    Lobby.receive(Messages.CANCEL, who[0], Unit.INSTANCE);
                    h.assertFalse(Lobby.counting(), "called off");
                    h.assertTrue(Lobby.on(), "and the lobby goes on");
                })
                // the one standing in leaves: the next one in has the say, and the lobby doesn't hang
                .thenExecute(() -> server(h).getPlayerList().remove(who[0]))
                .thenWaitUntil(() -> h.assertTrue(Lobby.hasSay(who[1]) && Lobby.host() == who[1], "the host left: the next one in stands in"))
                // and again, to the end: a photo first (nobody took one), then the game starts and the world goes on
                .thenExecuteAfter(5, () -> {
                    Lobby.receive(Messages.START, who[1], Unit.INSTANCE);
                    h.assertTrue(Lobby.counting(), "the new host counts down");
                })
                .thenWaitUntil(() -> h.assertFalse(Lobby.on(), "the countdown's end starts the game"))
                .thenExecute(() -> { // the rules go back to what the world had (the test server keeps its own mobs and weather off)
                    h.assertTrue(Lobby.players().isEmpty(), "nobody's in a lobby any more");
                    try {
                        String file = java.nio.file.Files.readString(h.getLevel().getServer().getWorldPath(LevelResource.ROOT).resolve("livinglobby.json"));
                        h.assertTrue(file.replace(" ", "").contains("\"lobby\":false"), "the world's file says the lobby's over");
                    } catch (java.io.IOException e) {
                        h.fail("no livinglobby.json: " + e);
                    }
                })
                .thenSucceed();
    }

    private static net.minecraft.server.MinecraftServer server(GameTestHelper h) { return h.getLevel().getServer(); }

    private LobbyTests() {}
}
