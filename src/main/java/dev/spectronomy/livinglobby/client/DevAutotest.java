package dev.spectronomy.livinglobby.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.Cue;
import dev.spectronomy.cuelib.api.CueScene;
import dev.spectronomy.cuelib.api.Shot;
import dev.spectronomy.cuelib.api.Transition;
import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.cuelib.api.client.CueMessages;
import dev.spectronomy.cuelib.api.client.CueScreen;
import dev.spectronomy.cuelib.client.SceneView;
import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.LobbyData;
import dev.spectronomy.livinglobby.Messages;
import dev.spectronomy.livinglobby.DevServerAutotest;
import dev.spectronomy.livinglobby.LivingLobby;
import dev.spectronomy.livinglobby.VoicePlugin;
import dev.spectronomy.livinglobby.Lobby;
import dev.spectronomy.livinglobby.Teams;
import dev.spectronomy.livinglobby.api.LobbyEvent;
import dev.spectronomy.livinglobby.api.LivingLobbyApi;
import dev.spectronomy.livinglobby.api.client.LobbyMenu;
import dev.spectronomy.livinglobby.mixin.ChatComponentAccessor;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
//? if <26
import net.minecraft.client.renderer.LightTexture;
//? if >=1.21
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
//? if <1.21.11
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import dev.spectronomy.livinglobby.Rule;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.ChatFormatting;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
//? if >=1.21
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import org.slf4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;

/**
 * gradlew runAutotest: what a player does with a new world. makes one, waits for the lobby, quits and comes back to it,
 * gets three mannequins for company and has everyone show every gesture and play a skit, puts leaves in the camera's
 * way to see them go see-through, sets the rules (hardcore and back), chats, waves and nods from the emote wheel, turns
 * its head after the mouse and waves at a mannequin under it, sits on the grass and gets up, plays rock, paper, scissors
 * with that mannequin, frames a group photo in sepia and looks at it in the album, skips a track, opens it to lan (and
 * looks at the addresses to copy),
 * with the example addon (docs/example-addon): its emote cancelled, its veto on the start (no kit yet), its slot on the
 * wheel and its panel, a kit picked;
 * holds the start, calls the countdown off, holds it again, takes a few steps and finds the album in the pause menu
 * checking the server along the way. with figura in run-autotest/single/mods, the first avatar in
 * run-autotest/single/figura/avatars goes on first. screenshots land in run-autotest/single/screenshots, log lines
 * start with [livinglobby autotest].
 *
 * runAutotestAlice and runAutotestBob, side by side: Alice makes a world and opens it to lan, Bob joins her lobby (right
 * at his place) and says he's ready (her start button glows), she mutes him (his chat doesn't get through), lets him talk again, sends him off (he comes back), he
 * points at her and cheers at her from his wheel (she sees the star) and frames a group photo in warm film (both get
 * it), she mutes him again and starts the
 * game, then gives him his chat back with /livinglobby unmute. they pass notes through files in run-autotest/lan.
 *
 * runAutotestCarol, beside runAutotestServer (DevServerAutotest): Carol joins a dedicated server's lobby as a guest (its
 * note, an operator will start), is made an operator (the start button, a crown) and writes a note in the rules'
 * panel, then sees each start mode's line: players, ready, and the timer, which starts the game. does nothing in a
 * normal game
 */
public final class DevAutotest {
    /** a key's scancode for a key event made up here (26.x has sdl's keys, and no use for it) */
    private static int scan(int key) {
        //? if <26.3 {
        return org.lwjgl.glfw.GLFW.glfwGetKeyScancode(key);
        //?} else
        /*return 0;*/
    }

    private static final String CASE = System.getProperty("livinglobby.autotest", "");
    private static final @Nullable String LINK = System.getProperty("livinglobby.autotest.link"); // gradlew ... -PautotestLink=<url>: a real link's import too (yt-dlp and ffmpeg come down first)
    private static final Path DIR = Path.of(System.getProperty("livinglobby.autotest.dir", "."));
    private static final java.util.concurrent.atomic.AtomicInteger SERVER_CHECKS = new java.util.concurrent.atomic.AtomicInteger();
    private static final Logger LOG = LogUtils.getLogger();
    private static final String SEED = "hearth"; // the same world every run, so the screenshots compare
    private static final int PORT = 25598, SERVER_PORT = 25599; // alice's lan world, the dedicated server's

    /** waits until ready (ticks counts from the step's start), then does its thing and goes on */
    private record Step(String name, Predicate<Minecraft> ready, Consumer<Minecraft> then) {}

    private static int step, ticks, kind;
    private static @Nullable CompletableFuture<Void> reload; // the resources, reloading with a pack on or off
    private static volatile boolean failed;
    private static String folder = "";
    private static Vec3 from = Vec3.ZERO;
    private static @Nullable ResourceLocation track;
    private static @Nullable UUID bobId; // read on the client, for the checks on the server
    private static String bobName = "";
    private static int target = -1; // the mannequin the wheel's hello goes to
    private static float looked; // your head's turn with the mouse left of it
    private static String hand = ""; // the mannequin's, at rock, paper, scissors
    private static Vec3 framedAt = Vec3.ZERO; // where the photo was framed from
    private static int lobbyFps; // the frame rate in the lobby, just before framing a photo
    private static boolean slow; // a client that can't keep up: a fifth of a second a tick, ten in a frame, half a frame a second
    private static Vec3 restFrom = Vec3.ZERO; // where the host stood as they called the rest stop
    private static final List<String> SUBTITLES = new ArrayList<>(); // what the game's subtitles were given, as it played
    private static BlockPos placeFrom = BlockPos.ZERO, placeTo = BlockPos.ZERO; // the lobby's first place, and the one the host picked
    private static final Map<String, Integer> EVENTS = new ConcurrentHashMap<>(); // what the lobby told the addons (api/LobbyEvent), by name
    private static boolean listening;
    private static volatile boolean cancelEmotes; // as an addon would

    private static final List<Step> SINGLE = List.of(
            new Step("title", DevAutotest::atTitle, mc -> {
                ownMusic(mc, false); // a run that broke off mustn't leave its music for the next
                newWorld(mc);
            }),
            new Step("more tab", mc -> mc.screen instanceof CreateWorldScreen, DevAutotest::moreTab),
            new Step("create", mc -> ticks >= 20, mc -> { // a second: the screen's first frames lag, and the ticks catch up before one's drawn
                CycleButton<?> b = lobbySwitch(mc);
                check(b != null && Boolean.TRUE.equals(b.getValue()), "the create-world screen's More tab has the lobby switch, on");
                shot(mc, "0_create_more");
                if (b != null) {
                    Gfx.press(b);
                    Gfx.press(b); // off and on again
                }
                check(Boolean.TRUE.equals(Lobby.asked), "the switch has its say over the world it makes");
                create(mc, "livinglobby-autotest");
            }),
            new Step("avatar", DevAutotest::lobby, DevAutotest::figura),
            new Step("lobby", mc -> lobby(mc) && ticks >= 60, mc -> {
                shot(mc, "1_lobby");
                onServer(mc, DevAutotest::inLobby);
                check(Names.selfTest(), "names that meet go up one over another, the nearest stays");
                check(Teams.selfCheck(), "teammates' moves never put two in one place, and each team ends up together");
                check(Names.drawn >= 1, "the lobby's own names over the heads (" + Names.drawn + ")");
                List<String> missing = missing(mc);
                check(missing.isEmpty(), "each of our sounds plays something, each sprite is there (missing: " + missing + ")");
                check(sound(mc, "ui.click").equals("minecraft:random/click_stereo"), "our click is the game's (" + sound(mc, "ui.click") + ")");
            }),
            new Step("later", mc -> ticks >= 300, mc -> shot(mc, "2_lobby_later")), // another shot by now
            new Step("later still", mc -> ticks >= 340, mc -> shot(mc, "2b_lobby_later")), // and a third
            // the host picks the second place: black, everyone there, the camera on it, and the world keeps it
            new Step("places", mc -> true, mc -> {
                check(LobbyScreen.info.places() >= 2, "a few places to pick from (" + LobbyScreen.info.places() + ")");
                onServer(mc, p -> placeFrom = Cue.sceneOf(p).origin());
                press(mc.screen, "livinglobby.rules");
            }),
            new Step("next place", mc -> ticks >= 8, mc -> rule(mc, "livinglobby.rules.place")),
            new Step("moved", mc -> ticks >= 70, mc -> {
                check(LobbyScreen.info.place() == 1, "the menu says the second place");
                onServer(mc, p -> {
                    CueScene s = Cue.sceneOf(p);
                    check(Lobby.phase() == Lobby.Phase.WAITING && s != null && !s.origin().equals(placeFrom),
                            "the lobby moved (" + placeFrom.toShortString() + " to " + (s == null ? "nowhere" : s.origin().toShortString()) + ")");
                    if (s != null) {
                        check(p.position().distanceTo(s.placePos(s.placeOf(p))) < 0.6, "the host stands at their place there");
                        placeTo = s.origin();
                    }
                    check(read(p.level().getServer().getWorldPath(LevelResource.ROOT).resolve("livinglobby.json")).contains("\"place\""), "the world keeps the place picked");
                });
                shot(mc, "2c_place");
                press(mc.screen, "livinglobby.rules"); // closes the panel
            }),
            new Step("quit", mc -> true, mc -> press(mc.screen, "livinglobby.quit")),
            new Step("reopen", mc -> mc.screen instanceof TitleScreen && ticks >= 20, mc -> {
                dataPack(mc); // the example data pack (docs/example-datapack): new in the world, it loads as the world opens
                mc.createWorldOpenFlows().openWorld(folder, () -> {});
            }),
            new Step("avatar again", DevAutotest::lobby, DevAutotest::figura), // figura drops a local avatar on leaving a world
            new Step("lobby again", mc -> ticks >= 60, mc -> {
                shot(mc, "3_lobby_again");
                onServer(mc, DevAutotest::inLobby);
                onServer(mc, DevAutotest::dataPackIn);
                check(EmoteWheel.emotes.stream().anyMatch(e -> e.id().toString().equals("example:wink")), "the wheel has the data pack's emote (" + EmoteWheel.emotes.size() + ")");
                check(chatHas(mc, "Welcome to the example lobby"), "#livinglobby:join greets whoever comes in");
            }),
            new Step("place kept", mc -> true, mc -> {
                check(LobbyScreen.info.place() == 1, "back in the world, the menu says the second place");
                onServer(mc, p -> {
                    CueScene s = Cue.sceneOf(p);
                    check(s != null && s.origin().equals(placeTo), "the lobby opens where the host left it");
                });
            }),
            new Step("ready tag", mc -> true, mc -> CueMessages.send(Messages.READY, new Messages.Ready(true))), // the host has no ready button: as if
            new Step("ready told", mc -> chatHas(mc, " is ready") || ticks >= 40, mc -> {
                check(chatHas(mc, " is ready"), "#livinglobby:ready runs for whoever's ready");
                CueMessages.send(Messages.READY, new Messages.Ready(false));
            }),
            // friends to play with: mannequins (the skin lookups give up after 5 s), then every gesture, then a skit
            new Step("cast", mc -> true, mc -> onServer(mc, DevAutotest::cast)),
            // and back to the first place, a right click on its row: the mannequins come along
            new Step("place back", mc -> ticks >= 40, mc -> press(mc.screen, "livinglobby.rules")),
            new Step("previous place", mc -> ticks >= 8, mc -> {
                Button b = ruleRow(mc, "livinglobby.rules.place");
                if (b != null) Gfx.click(mc.screen, b.getX() + 3, b.getY() + 3, 1);
            }),
            new Step("back", mc -> ticks >= 70, mc -> {
                check(LobbyScreen.info.place() == 0, "a right click: back to the first place");
                onServer(mc, p -> {
                    CueScene s = Cue.sceneOf(p);
                    check(s != null && s.origin().equals(placeFrom), "the lobby's back where it was");
                    check(s != null && List.of("2", "3", "4").stream().allMatch(o -> s.actorId(o) >= 0), "the mannequins came along");
                    check(!read(p.level().getServer().getWorldPath(LevelResource.ROOT).resolve("livinglobby.json")).contains("\"place\""), "the best place again: the world keeps none");
                });
                shot(mc, "3a_place_back");
                press(mc.screen, "livinglobby.rules");
            }),
            new Step("team", mc -> ticks >= 10, mc -> onServer(mc, p -> {
                PlayerTeam t = p.level().getServer().getScoreboard().addPlayerTeam("livinglobby_red");
                //? if <26.2 {
                t.setColor(ChatFormatting.RED);
                //?} else
                /*t.setColor(java.util.Optional.of(net.minecraft.world.scores.TeamColor.RED));*/
                p.level().getServer().getScoreboard().addPlayerToTeam(p.getScoreboardName(), t);
            })),
            new Step("team color", mc -> ticks >= 15, mc -> {
                int c = LobbyChat.nameColor(mc.player.getGameProfile().getName());
                //? if <26.2 {
                int red = ChatFormatting.RED.getColor();
                //?} else
                /*int red = net.minecraft.world.scores.TeamColor.RED.textColor().getValue();*/
                check(c == (red & 0xFFFFFF), "the name takes its team's colour (" + Integer.toHexString(c) + ")");
                shot(mc, "3a2_team");
                onServer(mc, p -> p.level().getServer().getScoreboard().removePlayerTeam(p.level().getServer().getScoreboard().getPlayerTeam("livinglobby_red")));
            }),
            new Step("gestures 1", mc -> ticks >= 140, mc -> onServer(mc, p -> gestures(p, 0))),
            new Step("gestures 1 shot", mc -> ticks >= 14, mc -> shot(mc, "3b_gestures_1")),
            new Step("gestures 2", mc -> true, mc -> onServer(mc, p -> gestures(p, 1))),
            new Step("gestures 2 shot", mc -> ticks >= 14, mc -> shot(mc, "3b_gestures_2")),
            new Step("gestures 3", mc -> true, mc -> onServer(mc, p -> gestures(p, 2))),
            new Step("gestures 3 shot", mc -> ticks >= 14, mc -> shot(mc, "3b_gestures_3")),
            new Step("gestures 4", mc -> true, mc -> onServer(mc, p -> gestures(p, 3))),
            new Step("gestures 4 shot", mc -> ticks >= 14, mc -> shot(mc, "3b_gestures_4")),
            new Step("skit", mc -> ticks >= 20, mc -> onServer(mc, p -> {
                for (String place : List.of("1", "2", "3", "4")) Cue.sceneOf(p).act(place, Act.look());
                Lobby.hold(false);
                check(Lobby.skit("wink"), "a skit starts");
            })),
            new Step("wink", mc -> ticks >= 30, mc -> shot(mc, "3c_wink")),
            new Step("surprise", mc -> ticks >= 25, mc -> shot(mc, "3d_surprise")),
            new Step("refuse", mc -> ticks >= 30, mc -> shot(mc, "3e_refuse")),
            new Step("hurt", mc -> ticks >= 45, mc -> shot(mc, "3f_hurt")),
            new Step("angry", mc -> ticks >= 30, mc -> shot(mc, "3g_angry")),
            new Step("example skit", mc -> ticks >= 100, mc -> onServer(mc, p -> check(Lobby.skit("example:compliment"), "the data pack's skit plays"))), // the wink's over
            new Step("example skit shot", mc -> ticks >= 50, mc -> shot(mc, "3g2_example_skit")),
            // each kind of shot on its own, the menu out of the way: every kind plays, and has a frame to look at
            new Step("shots", mc -> true, mc -> {
                LobbyScreen.bare = true;
                kind = 0;
                onServer(mc, p -> Lobby.hold(true));
            }),
            new Step("each shot", DevAutotest::eachShot, mc -> {
                LobbyScreen.bare = false;
                onServer(mc, p -> Lobby.hold(false));
            }),
            // a wall of logs between the camera and the host: what's in the way goes see-through, the logs round it less
            new Step("wall", mc -> true, mc -> onServer(mc, DevAutotest::wall)),
            new Step("see-through", mc -> ticks >= 30, mc -> {
                check(SeeThrough.hiddenBlocks() > 0, "the logs in the way go see-through (" + SeeThrough.hiddenBlocks() + " out of the mesh)");
                check(SeeThrough.thinned() > 0, "the logs round them thin out too, less (" + SeeThrough.thinned() + ")");
                int lit = DevAutotest.WALL.stream().filter(b -> SeeThrough.hidden(b.getX(), b.getY(), b.getZ())).mapToInt(b -> SeeThrough.light(b.getX(), b.getY(), b.getZ())).max().orElse(-1);
                check(lit >= 0 && LightTexture.sky(lit) >= 10, "a log out of the mesh is lit like the air round it, not black (sky " + (lit < 0 ? "none" : LightTexture.sky(lit)) + ")");
                culling(mc);
                shot(mc, "3h_see_through");
            }),
            new Step("wall gone", mc -> true, mc -> onServer(mc, DevAutotest::unwall)),
            // the host's rules: hard, then hardcore, keep inventory, no pvp; then round to peaceful, not hardcore any more
            new Step("rules", mc -> ticks >= 20, mc -> {
                check(!DevAutotest.GONE.isEmpty() && DevAutotest.GONE.stream().noneMatch(SeeThrough::ghost), "the logs taken away leave no ghost behind");
                press(mc.screen, "livinglobby.rules");
            }),
            new Step("votes", mc -> ticks >= 8, mc -> { // as if guests had voted (a guest's are the gametest's): the host sees them by the rules, and who for what on hover
                UUID me = mc.player.getUUID();
                LobbyScreen.votes(new Messages.Votes("advice", List.of(new Messages.Voted(me, "difficulty", "peaceful"), new Messages.Voted(me, "pvp", "false"))));
                Button row = ruleRow(mc, "options.difficulty");
                if (row != null) hover(mc, row.getX() + 6, row.getY() + 4);
            }),
            new Step("votes shown", mc -> ticks >= 4, mc -> {
                check(LobbyScreen.tally("difficulty") != null && LobbyScreen.tally("keep") == null, "the votes' tally by its rule (" + LobbyScreen.tally("difficulty") + ")");
                shot(mc, "3i0_votes");
                hover(mc, 0, 0);
            }),
            new Step("rules open", mc -> ticks >= 4, mc -> {
                shot(mc, "3i_rules");
                rule(mc, "options.difficulty");
                rule(mc, "options.difficulty");
                rule(mc, "livinglobby.rules.keep");
                rule(mc, "livinglobby.rules.pvp");
            }),
            new Step("rules set", mc -> ticks >= 10, mc -> {
                shot(mc, "3j_rules_set");
                check(mc.level.getLevelData().isHardcore(), "the client knows the world went hardcore");
                onServer(mc, p -> {
                    check(p.level().getServer().isHardcore() && p.level().getServer().getWorldData().getDifficulty() == Difficulty.HARD, "hardcore, at hard");
                    check(Rule.KEEP_INVENTORY.get(p.level().getServer()), "keep inventory on");
                    check(!Rule.PVP.get(p.level().getServer()), "pvp off");
                });
                rule(mc, "options.difficulty");
            }),
            new Step("rules back", mc -> ticks >= 10, mc -> {
                check(!mc.level.getLevelData().isHardcore(), "the client knows it isn't hardcore any more");
                onServer(mc, p -> check(!p.level().getServer().isHardcore() && p.level().getServer().getWorldData().getDifficulty() == Difficulty.PEACEFUL, "peaceful, not hardcore"));
                press(mc.screen, "livinglobby.rules"); // closes the panel
            }),
            // the chat: T, a line typed and sent; then / and a command half typed, with its suggestions
            new Step("chat", mc -> ticks >= 5, mc -> {
                Gfx.key(mc.screen, InputConstants.KEY_T, scan(InputConstants.KEY_T), 0);
                type(mc, "thello everyone, nice spot!"); // the t that opened it comes first, as a typed letter
            }),
            new Step("chat typed", mc -> ticks >= 5, mc -> {
                shot(mc, "3k_chat_typing");
                Gfx.key(mc.screen, InputConstants.KEY_RETURN, 0, 0);
            }),
            new Step("chat sent", mc -> chatHas(mc, "hello everyone, nice spot!") && ticks >= 10, mc -> {
                check(!((LobbyScreen) mc.screen).chat.isOpen(), "the chat closes once a line is sent");
                check(!chatHas(mc, "thello"), "the key that opened the chat isn't typed into it");
                check(LobbyChat.unbracket(Component.literal("<").append("Dev").append("> hel").append("lo"), "Dev").getString().equals("Dev hello"),
                        "a line another mod rebuilt loses the brackets round the name");
                check(LobbyChat.unbracket(Component.literal("<\uFFFC").append("Dev \u25B3> hi"), "Dev").getString().equals("Dev \u25B3 hi"),
                        "chat heads' head inside the brackets goes, figura's mark stays");
                shot(mc, "3l_chat");
            }),
            new Step("command", mc -> true, mc -> {
                Gfx.key(mc.screen, InputConstants.KEY_SLASH, scan(InputConstants.KEY_SLASH), 0);
                type(mc, "/t"); // a world without cheats: teammsg, tell, tm, trigger
            }),
            new Step("command typed", mc -> ticks >= 15, mc -> {
                shot(mc, "3m_chat_command");
                LobbyScreen s = (LobbyScreen) mc.screen;
                for (int i = 0; i < 3 && s.chat.isOpen(); i++) s.keyPressed(InputConstants.KEY_ESCAPE, 0, 0); // the suggestions, then the chat
                check(!s.chat.isOpen() && mc.screen == s, "esc closes the chat, and the lobby stays");
            }),
            // the emote wheel: G held round the mouse (repeating, as a held key does), toward hello (the top), let go; then
            // G again, let go with nothing picked, so it stays open, and a click on yes
            new Step("wheel", mc -> ticks >= 5, mc -> {
                onServer(mc, p -> { // the camera doesn't move for an emote: a still one on everyone, so the frame has the host
                    Lobby.hold(true);
                    still(Cue.sceneOf(p));
                });
                hover(mc, mc.getWindow().getGuiScaledWidth() / 2, mc.getWindow().getGuiScaledHeight() / 2);
            }),
            new Step("wheel open", mc -> ticks >= 2, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                s.keyPressed(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
                check(s.wheel.isOpen(), "G opens the emote wheel");
                for (int i = 0; i < 3; i++) s.keyPressed(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0); // held: the os repeats it
                check(s.wheel.isOpen(), "G held down leaves the wheel open, it doesn't flip shut and open again");
                hover(mc, s.wheel.slotX(0), s.wheel.slotY(0));
            }),
            new Step("wheel aimed", mc -> ticks >= 8, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.wheel.hot() == 0, "the mouse toward the top picks hello (" + s.wheel.hot() + ")");
                shot(mc, "3r_emote_wheel");
                s.keyReleased(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
            }),
            new Step("emote", mc -> ticks >= 12 && (CueCamera.black() < 0.05f || ticks >= 45), mc -> { // not halfway through a fade between shots
                check(!((LobbyScreen) mc.screen).wheel.isOpen(), "letting go plays it and puts the wheel away");
                check("heart".equals(Emotes.showing(mc.player.getId())), "the host waves, a heart over the head (" + Emotes.showing(mc.player.getId()) + ")");
                shot(mc, "3s_emote");
                onServer(mc, p -> Lobby.hold(false)); // the skits' clock runs again: the next pick isn't too soon after this one
                hover(mc, mc.getWindow().getGuiScaledWidth() / 2, mc.getWindow().getGuiScaledHeight() / 2);
            }),
            new Step("wheel tap", mc -> ticks >= 20, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                s.keyPressed(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
                s.keyReleased(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
                check(s.wheel.isOpen(), "letting go with nothing picked leaves the wheel open");
                hover(mc, s.wheel.slotX(2), s.wheel.slotY(2));
            }),
            new Step("wheel click", mc -> ticks >= 4, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.wheel.hot() == 2, "the mouse to the right points at yes (" + s.wheel.hot() + ")");
                s.mouseClicked(s.wheel.slotX(2), s.wheel.slotY(2), 0);
            }),
            new Step("emote again", mc -> ticks >= 8, mc -> {
                check("yes".equals(Emotes.showing(mc.player.getId())), "a click picks yes: a check over the head (" + Emotes.showing(mc.player.getId()) + ")");
                hover(mc, 0, 0);
            }),
            // the api: an addon cancels an emote, then has the host cheer
            new Step("api emote", mc -> ticks >= 20, mc -> onServer(mc, p -> {
                cancelEmotes = true;
                check(!LivingLobbyApi.emote(p, LivingLobby.id("no"), null), "an addon cancels an emote (LobbyEvent.UseEmote)");
                cancelEmotes = false;
                check(LivingLobbyApi.emote(p, LivingLobby.id("cheer"), null), "LivingLobbyApi.emote: the host cheers");
            })),
            new Step("api emoted", mc -> ticks >= 6, mc -> check("star".equals(Emotes.showing(mc.player.getId())), "the api's cheer shows its star (" + Emotes.showing(mc.player.getId()) + ")")),
            // your own head after the mouse, on a still camera with everyone just looking about: the mouse left of you, then
            // right. then the mouse on a mannequin, its name framed, and the wheel's hello goes to it, and it looks back
            new Step("look", mc -> ticks >= 20, mc -> onServer(mc, p -> { // 20: the next pick isn't too soon after yes
                Lobby.hold(true);
                CueScene s = Cue.sceneOf(p);
                for (String place : List.of("1", "2", "3", "4")) s.act(place, Act.look());
                still(s);
            })),
            new Step("look left", mc -> ticks >= 10, mc -> aside(mc, -1)),
            new Step("looked left", mc -> ticks >= 15, mc -> {
                looked = SceneView.gaze(mc.player)[0];
                shot(mc, "3v_look_left");
                aside(mc, 1);
            }),
            new Step("looked right", mc -> ticks >= 15, mc -> {
                float right = SceneView.gaze(mc.player)[0];
                check(Math.abs(right - looked) > 20, "your head follows the mouse, left then right (" + Math.round(looked) + "° to " + Math.round(right) + "°)");
                shot(mc, "3w_look_right");
                float[] h = null;
                for (AbstractClientPlayer q : mc.level.players()) { // the mannequin nearest the middle of the picture
                    float[] at = q == mc.player ? null : Names.head(q.getId());
                    if (at != null && (h == null || Math.abs(at[0] - mc.getWindow().getGuiScaledWidth() / 2f) < Math.abs(h[0] - mc.getWindow().getGuiScaledWidth() / 2f))) {
                        h = at;
                        target = q.getId();
                    }
                }
                if (h == null) fail("no mannequin in the picture to point at");
                else hover(mc, h[0], h[1] + 10); // its face
            }),
            new Step("aim", mc -> ticks >= 4, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.over != null && s.over.getId() == target, "the mannequin under the mouse is picked out (" + (s.over == null ? "nobody" : s.over.getGameProfile().getName()) + ")");
                s.keyPressed(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
                s.keyReleased(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
            }),
            new Step("wheel at", mc -> ticks >= 8, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.wheel.isOpen(), "the wheel opens over the mannequin");
                shot(mc, "3x_wheel_at");
                s.keyPressed(InputConstants.KEY_1, scan(InputConstants.KEY_1), 0);
                s.keyReleased(InputConstants.KEY_1, scan(InputConstants.KEY_1), 0);
            }),
            new Step("emote at", mc -> ticks >= 12, mc -> {
                Act mine = SceneView.act(mc.player.getId()), theirs = SceneView.act(target);
                check(mine != null && mine.kind() == Act.Kind.WAVE && mine.target() == target, "the hello goes to the mannequin under the mouse (" + mine + ")");
                check(theirs != null && theirs.kind() == Act.Kind.LOOK && theirs.target() == mc.player.getId(), "and it looks back (" + theirs + ")");
                shot(mc, "3y_emote_at");
                onServer(mc, p -> Lobby.hold(false));
                hover(mc, 0, 0);
            }),
            // down on the grass from the wheel (9), the name over the head coming down too; the wheel says stand up then,
            // and the same slot gets the host up again
            new Step("sit", mc -> ticks >= 20, mc -> { // 20: not too soon after the last pick
                onServer(mc, p -> {
                    Lobby.hold(true);
                    still(Cue.sceneOf(p));
                });
                LobbyScreen s = (LobbyScreen) mc.screen;
                tap(s, InputConstants.KEY_G);
                tap(s, InputConstants.KEY_9);
                check(!s.wheel.isOpen(), "9 on the wheel sits down, and the wheel goes");
            }),
            new Step("sitting", mc -> ticks >= 30, mc -> {
                Act a = SceneView.act(mc.player.getId());
                check(a != null && a.kind() == Act.Kind.SIT, "the host sits on the grass (" + a + ")");
                check(LobbyScreen.info.sitting(mc.player.getUUID()), "and the menu knows");
                float[] h = Names.head(mc.player.getId());
                check(CueCamera.drop(mc.player) > 0.4f && h != null, "the body is down (" + CueCamera.drop(mc.player) + "), the name with it");
                Voice.heard(mc.player.getUUID()); // as the voice chat would: the host talks, a speaker by the name
            }),
            new Step("talking", mc -> ticks >= 2, mc -> { // a frame drawn since, with the speaker in it
                check(Names.speaking == 1, "a speaker by the talking name (" + Names.speaking + ")");
                shot(mc, "3z_sit");
                onServer(mc, p -> Lobby.hold(false)); // the skits' clock runs: getting up isn't too soon after
            }),
            new Step("sit wheel", mc -> ticks >= 20, mc -> {
                onServer(mc, p -> {
                    Lobby.hold(true);
                    still(Cue.sceneOf(p)); // the same still as before: nothing moves
                });
                LobbyScreen s = (LobbyScreen) mc.screen;
                tap(s, InputConstants.KEY_G);
                hover(mc, s.wheel.slotX(8), s.wheel.slotY(8));
            }),
            new Step("stand", mc -> ticks >= 8, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.wheel.hot() == 8, "the mouse on sitting, now standing up (" + s.wheel.hot() + ")");
                shot(mc, "3z_sit_wheel");
                s.mouseClicked(s.wheel.slotX(8), s.wheel.slotY(8), 0);
            }),
            new Step("stood", mc -> ticks >= 20, mc -> {
                Act a = SceneView.act(mc.player.getId());
                check(a != null && a.kind() != Act.Kind.SIT && !LobbyScreen.info.sitting(mc.player.getUUID()), "the same slot gets the host up (" + a + ")");
                float[] h = target < 0 ? null : Names.head(target); // the mannequin from before, on the same still
                if (h == null) fail("the mannequin isn't in the picture for rock, paper, scissors");
                else hover(mc, h[0], h[1] + 10);
            }),
            // rock, paper, scissors with that mannequin: the wheel over it (0), rock from the picker, the mannequin picks in
            // a moment; three shakes, the hands out, and the winner cheers (a draw: two shrugs)
            new Step("rps aim", mc -> ticks >= 4, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.over != null && s.over.getId() == target, "the mouse on the mannequin again");
                tap(s, InputConstants.KEY_G);
                tap(s, InputConstants.KEY_0);
                check(!s.wheel.isOpen() && Rps.isOpen(), "0 on the wheel asks for a hand");
            }),
            new Step("rps pick", mc -> ticks >= 8, mc -> {
                shot(mc, "3za_rps_pick");
                onServer(mc, p -> Lobby.hold(false)); // the mannequin answers on the lobby's clock
                int[] rock = Rps.slot(0, mc.screen.width, mc.screen.height);
                Gfx.click(mc.screen, rock[0], rock[1], 0);
                check(!Rps.isOpen(), "a click on rock sends it");
            }),
            new Step("rps asked", mc -> ticks >= 4, mc -> {
                Act a = SceneView.act(mc.player.getId());
                check(a != null && a.kind() == Act.Kind.POINT && a.target() == target, "the host points at the mannequin, a challenge (" + a + ")");
            }),
            new Step("rps throw", mc -> isThrowing(mc.player.getId()) || ticks >= 100, mc -> {
                check(isThrowing(mc.player.getId()) && isThrowing(target), "the mannequin takes it up: both shake their fists");
            }),
            new Step("rps hands", mc -> ticks >= 36 && (CueCamera.black() < 0.05f || ticks >= 50), mc -> {
                hand = Emotes.showing(target);
                check("rock".equals(Emotes.showing(mc.player.getId())), "the host's rock over the head (" + Emotes.showing(mc.player.getId()) + ")");
                check(List.of("rock", "paper", "scissors").contains(hand), "and the mannequin's hand (" + hand + ")");
                shot(mc, "3zb_rps_hands");
            }),
            new Step("rps result", mc -> ticks >= 48, mc -> {
                Act.Kind mine = SceneView.act(mc.player.getId()).kind(), theirs = SceneView.act(target).kind();
                Act.Kind[] want = switch (hand) { // rock beats scissors, loses to paper
                    case "scissors" -> new Act.Kind[]{Act.Kind.CHEER, Act.Kind.SULK};
                    case "paper" -> new Act.Kind[]{Act.Kind.SULK, Act.Kind.CHEER};
                    default -> new Act.Kind[]{Act.Kind.SHRUG, Act.Kind.SHRUG};
                };
                check(mine == want[0] && theirs == want[1], "rock against " + hand + ": the host " + mine + ", the mannequin " + theirs);
                shot(mc, "3zc_rps_result");
            }),
            // accessibility: a gamepad's Y and stick on the wheel (Pad.test stands in for one), the narrator's words, the
            // game's subtitles over the camera with whose sound it is, then a calm camera: a shot almost still, faded in
            new Step("gamepad", mc -> ticks >= 60, mc -> { // the skit's over
                mc.options.showSubtitles().set(true);
                hover(mc, mc.getWindow().getGuiScaledWidth() / 2, mc.getWindow().getGuiScaledHeight() / 2);
                double ang = laugh() * Math.PI * 2 / (EmoteWheel.emotes.size() + LobbyMenu.slots().size());
                Pad.test = new Pad(true, false, false, (float) Math.sin(ang), (float) -Math.cos(ang)); // Y held, the stick toward laugh
            }),
            new Step("gamepad wheel", mc -> ticks >= 8, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.wheel.isOpen() && s.wheel.hot() == laugh(), "a gamepad's Y opens the wheel, its stick points at laugh (" + s.wheel.hot() + " of " + laugh() + ")");
                String name = EmoteWheel.emotes.get(laugh()).name().getString();
                check(Narration.SAID.contains(Component.translatable("livinglobby.emotes").getString()) && name.equals(Narration.SAID.peekLast()),
                        "the narrator says the wheel, then the slot pointed at (" + Narration.SAID + ")");
                check(s.getNarrationMessage().getString().contains(mc.player.getGameProfile().getName()), "the menu's own narration names who's in (" + s.getNarrationMessage().getString() + ")");
                shot(mc, "3zd_gamepad");
                Pad.test = new Pad(false, false, false, 0, 0); // Y let go: it's picked
            }),
            new Step("gamepad emote", mc -> ticks >= 14, mc -> {
                check("laugh".equals(Emotes.showing(mc.player.getId())), "letting go of Y plays it (" + Emotes.showing(mc.player.getId()) + ")");
                String line = Component.translatable("subtitles.livinglobby.emote.laugh", mc.player.getName()).getString();
                check(SUBTITLES.contains(line), "the game's subtitles say whose sound it is: " + line + " (" + SUBTITLES + ")");
                shot(mc, "3ze_subtitles");
                Pad.test = null;
            }),
            new Step("calm", mc -> ticks >= 40, mc -> Config.CALM.set(true)),
            new Step("calm on", mc -> ticks >= 3, mc -> onServer(mc, p -> check(Lobby.shot("orbit"), "an orbit"))), // the camera has the setting by now
            new Step("calm fade", mc -> ticks >= 10, mc -> check(CueCamera.calm() && CueCamera.black() > 0.2f, "a calm camera fades into the next shot (" + CueCamera.black() + ")")),
            new Step("calm shot", mc -> ticks >= 40, mc -> {
                Shot s = CueCamera.shot();
                double spread = 0;
                for (CamPose a : s.points()) for (CamPose b : s.points()) spread = Math.max(spread, a.pos().distanceTo(b.pos()));
                check(s.shake() == 0 && s.points().size() > 1 && spread < 2.5, "and the orbit keeps to a small part of its way (" + String.format("%.2f", spread) + " blocks)");
                shot(mc, "3zf_calm");
                Config.CALM.set(false);
            }),
            // a group photo, framed by hand: the photo button puts the lens in your hands, a drag goes round, the wheel
            // goes in, sepia from the looks (live); the shutter, then a viewfinder counting down from just there,
            // everyone turning to the lens and into a pose one by one, the polaroid, and a sepia file in screenshots/
            new Step("photo", mc -> ticks >= 70, mc -> { // the skit's over
                lobbyFps = mc.getFps();
                hover(mc, 0, 0);
                press(mc.screen, "livinglobby.photo");
                check(Framing.isOpen(), "the photo button puts the lens in your hands");
            }),
            new Step("framing", mc -> ticks >= 10, mc -> {
                Framing.pose(Config.PhotoPose.CANDID);
                check(!CueCamera.framingSubject(mc.player.getId()), "candid keeps the player's own gaze");
                Framing.pose(Config.PhotoPose.POSES);
                check(CueCamera.framingSubject(mc.player.getId()), "posed framing follows the lens before the shutter");
                Framing.turn(40, 10);
                //? if <1.21
                /*mc.screen.mouseScrolled(mc.screen.width / 2.0, mc.screen.height / 2.0, 1);*/
                //? if >=1.21
                mc.screen.mouseScrolled(mc.screen.width / 2.0, mc.screen.height / 2.0, 0, 1);
                int[] sepia = Framing.chip("livinglobby:sepia");
                Gfx.click(mc.screen, sepia[0], sepia[1], 0);
                Gfx.release(mc.screen, sepia[0], sepia[1], 0);
                check("livinglobby:sepia".equals(Photo.live()), "sepia, live (" + Photo.live() + ")");
            }),
            new Step("framed", mc -> ticks >= 12, mc -> {
                //? if >=26.4 {
                /*var ray = Framing.photoRay(Vec3.ZERO, new Vec3(0, 0, 4));
                var pos = mc.player.blockPosition();
                check(ray.getBlockShape(net.minecraft.world.level.block.Blocks.BAMBOO.defaultBlockState(), mc.level, pos).isEmpty()
                        && !ray.getBlockShape(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), mc.level, pos).isEmpty(),
                        "the lens passes bamboo but stops at stone");
                for (AbstractClientPlayer actor : mc.level.players()) {
                    if (actor.isInvisible()) continue;
                    var state = (net.minecraft.client.renderer.entity.state.AvatarRenderState)
                            mc.getEntityRenderDispatcher().extractEntity(actor, 1f);
                    Vec3 d = CueCamera.eye().subtract(actor.getEyePosition()).add(0, dev.spectronomy.cuelib.client.Gestures.drop(actor), 0);
                    float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
                    float pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
                    check(Math.abs(Mth.wrapDegrees(state.bodyRot - yaw)) < 0.1 && state.yRot == 0
                            && Math.abs(state.xRot - Math.clamp(pitch, -80f, 80f)) < 0.1,
                            "photo render state faces lens for " + actor.getId() + (actor == mc.player ? " (self)" : ""));
                }
                *///?}
                shot(mc, "3n0_framing");
                //? if >=26.3
                /*check(mc.gameRenderer.getAppliedPostEffects().contains(Photo.LOOK), "the look is on the world (" + mc.gameRenderer.getAppliedPostEffects() + ")");*/
                check(mc.getFps() >= lobbyFps / 2, "framing keeps the frame rate (" + mc.getFps() + " fps, " + lobbyFps + " in the lobby)");
                framedAt = CueCamera.lens().pos();
                int[] b = Framing.shutter();
                Gfx.click(mc.screen, b[0], b[1], 0);
                check(!Framing.isOpen(), "the shutter");
            }),
            new Step("photo countdown", mc -> ticks >= 35, mc -> {
                check(Photo.busy(), "a photo is coming");
                check(CueCamera.lens() != null && CueCamera.lens().pos().distanceTo(framedAt) < 0.5, "from just where it was framed (" + CueCamera.lens() + ")");
                int people = 0, posing = 0, lens = 0;
                for (AbstractClientPlayer q : mc.level.players()) {
                    Act a = SceneView.act(q.getId());
                    people++;
                    if (a != null && a.target() == Act.CAMERA) lens++;
                    if (a != null && a.kind() != Act.Kind.LOOK) posing++;
                }
                check(lens == people, "everyone has turned to the lens (" + lens + " of " + people + ")");
                check(posing < people, "and they don't all strike a pose at once (" + posing + " of " + people + " so far)");
                // the viewfinder over the whole screen was a draw a pixel (a nine-slice's tiled 1 by 1 middle): 5 fps here, 1 at 1440p
                check(mc.getFps() >= lobbyFps / 2, "the viewfinder keeps the frame rate (" + mc.getFps() + " fps, " + lobbyFps + " in the lobby)");
                shot(mc, "3n_photo_countdown");
                check(Photo.posing(), "a pick from the wheel is still a pose now");
                CueMessages.send(Messages.USE_EMOTE, new Messages.UseEmote(LivingLobby.id("facepalm"), java.util.Optional.empty())); // the host's own pose, not one of the photo's
                slow = true; // the rest of the countdown at half a frame a second: the click mustn't come after the server's still, into the next shot's fade
            }),
            new Step("photo poses", mc -> ticks >= 15, mc -> {
                Act mine = SceneView.act(mc.player.getId());
                check(mine != null && mine.kind() == Act.Kind.FACEPALM && mine.target() == Act.CAMERA, "the host poses as they picked, into the lens (" + mine + ")");
                float[] back = dev.spectronomy.cuelib.client.Gestures.turn(Act.Kind.CHEER, 160, 0, true), side = dev.spectronomy.cuelib.client.Gestures.turn(Act.Kind.CHEER, 160, 0);
                check(Math.abs(back[0] + back[1] - 160) < 1 && side[0] + side[1] < 150, "a lens behind them gets their faces (" + (back[0] + back[1]) + " degrees, " + (side[0] + side[1]) + " toward a person)");
                float[] high = dev.spectronomy.cuelib.client.Gestures.turn(Act.Kind.CHEER, 160, -65, true);
                check(Math.abs(high[2] + 65) < 1, "a high lens keeps the eyes raised");
                shot(mc, "3n_photo_poses");
            }),
            new Step("photo taken", mc -> Photo.file() != null && ticks >= 35, mc -> {
                slow = false;
                shot(mc, "3o_photo_polaroid");
                check(Photo.file().isFile() && Photo.file().length() > 10_000, "the photo is saved (" + Photo.file().getName() + ")");
                float[] c = average(Photo.file()), before = average(new File(mc.gameDirectory, "screenshots/3n_photo_countdown.png"));
                float luma = c[0] * 0.3f + c[1] * 0.59f + c[2] * 0.11f, was = before[0] * 0.3f + before[1] * 0.59f + before[2] * 0.11f;
                check(luma > was * 0.6f, "a client far too slow for its ticks still takes it while the server holds still, not dark (" + Math.round(luma) + ", " + Math.round(was) + " counting down)");
                check(c[0] > c[1] && c[1] > c[2] && c[2] < c[0] * 0.85f, "in sepia: red over green over blue (" + Math.round(c[0]) + ", " + Math.round(c[1]) + ", " + Math.round(c[2]) + ")");
                //? if <1.21.11 {
                check(mc.gameRenderer.currentEffect() == null, "and the world's own colors are back");
                //?} else if >=26.3
                /*check(!mc.gameRenderer.getAppliedPostEffects().contains(Photo.LOOK), "and the world's own colors are back");*/
            }),
            new Step("photo done", mc -> !Photo.busy() && ticks >= 10, mc -> shot(mc, "3p_after_photo")),
            // the world's album: the photo just taken as a polaroid, then big with who's on it, a copy deleted, then back to the lobby
            new Step("album", mc -> true, mc -> {
                check(AlbumScreen.tag != null && Photo.file().getName().startsWith("lobby_" + AlbumScreen.tag + "_"), "the photo's name carries the world's tag (" + AlbumScreen.tag + ")");
                check(AlbumScreen.names(Photo.file()).contains(mc.player.getGameProfile().getName()), "a note beside it says who's on it (" + AlbumScreen.names(Photo.file()) + ")");
                try { // an older photo of this world, to delete
                    File copy = new File(Photo.file().getParentFile(), "lobby_" + AlbumScreen.tag + "_2000-01-01_00.00.00.png");
                    Files.copy(Photo.file().toPath(), copy.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    Files.copy(AlbumScreen.note(Photo.file()).toPath(), AlbumScreen.note(copy).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    fail("can't copy the photo: " + e);
                }
                press(mc.screen, "livinglobby.album");
            }),
            new Step("album open", mc -> mc.screen instanceof AlbumScreen a && a.count() > 0 && a.loaded() == a.count() && ticks >= 10, mc -> {
                AlbumScreen a = (AlbumScreen) mc.screen;
                check(a.count() == 2, "the album has this world's photos, and only them (" + a.count() + ")");
                hover(mc, a.card(0)[0], a.card(0)[1]); // lifted under the mouse
            }),
            new Step("album hover", mc -> ticks >= 8, mc -> {
                shot(mc, "3t_album");
                int[] c = ((AlbumScreen) mc.screen).card(0);
                Gfx.click(mc.screen, c[0], c[1], 0);
            }),
            new Step("album photo", mc -> mc.screen instanceof AlbumScreen a && a.fullIn() && ticks >= 10, mc -> {
                AlbumScreen a = (AlbumScreen) mc.screen;
                check(a.opened() == 0, "a click shows the photo big");
                check(a.who(0).contains(mc.player.getGameProfile().getName()), "with who's on it (" + a.who(0) + ")");
                shot(mc, "3u_album_photo");
                Gfx.key(mc.screen, InputConstants.KEY_RIGHT, 0, 0);
            }),
            new Step("album older", mc -> mc.screen instanceof AlbumScreen a && a.opened() == 1 && a.fullIn() && ticks >= 10, mc -> {
                press(mc.screen, "livinglobby.album.delete");
                check(((AlbumScreen) mc.screen).armed() && new File(Photo.file().getParentFile(), "lobby_" + AlbumScreen.tag + "_2000-01-01_00.00.00.png").isFile(), "delete asks twice: the first click deletes nothing");
            }),
            new Step("album delete", mc -> ticks >= 5, mc -> {
                shot(mc, "3u2_album_delete");
                press(mc.screen, "livinglobby.album.delete.sure");
                AlbumScreen a = (AlbumScreen) mc.screen;
                File copy = new File(Photo.file().getParentFile(), "lobby_" + AlbumScreen.tag + "_2000-01-01_00.00.00.png");
                check(a.count() == 1 && !copy.exists() && !AlbumScreen.note(copy).exists(), "the second deletes it, its note too, and it's gone from the album");
                check(Photo.file().isFile() && a.opened() == 0, "the other photo stays, shown big in its place");
            }),
            new Step("album deleted", mc -> mc.screen instanceof AlbumScreen a && a.fullIn() && ticks >= 10, mc -> {
                shot(mc, "3u3_album_deleted");
                Gfx.key(mc.screen, InputConstants.KEY_ESCAPE, 0, 0);
            }),
            new Step("album back", mc -> ticks >= 5, mc -> {
                check(mc.screen instanceof AlbumScreen a && a.opened() < 0, "esc goes back to all the photos");
                Gfx.key(mc.screen, InputConstants.KEY_ESCAPE, 0, 0);
                hover(mc, 0, 0);
            }),
            new Step("album closed", mc -> ticks >= 5, mc -> check(mc.screen instanceof LobbyScreen, "esc again: back to the lobby")),
            // a second photo, framed from right behind them, everyone just smiling into the lens: each turns round to it
            new Step("photo behind", mc -> ticks >= 40, mc -> {
                press(mc.screen, "livinglobby.photo");
                check(Framing.isOpen(), "the lens in hand again");
            }),
            new Step("photo behind framed", mc -> ticks >= 10, mc -> {
                Framing.turn(180, 0);
                Framing.pose(Config.PhotoPose.SMILE);
                for (int k : new int[]{InputConstants.KEY_DOWN, InputConstants.KEY_UP}) { // up and down go through how they stand: smile, then candid
                    Gfx.key(mc.screen, k, 0, 0);
                    Gfx.keyUp(mc.screen, k, 0, 0); // a key never let go counts as held: its next press would be ignored as a repeat
                }
            }),
            new Step("photo behind shutter", mc -> ticks >= 10, mc -> {
                shot(mc, "3n2_framing_behind");
                framedAt = CueCamera.lens().pos();
                double near = Double.MAX_VALUE;
                for (AbstractClientPlayer q : mc.level.players()) {
                    near = Math.min(near, q.getEyePosition().distanceTo(framedAt));
                    LOG.info("[livinglobby autotest]   {} at {}", q.getGameProfile().getName(), q.position());
                }
                LOG.info("[livinglobby autotest]   lens {}, {}", framedAt, Framing.state());
                check(near > 2.5, "whatever's behind them, the lens stays out in front of everyone (" + String.format("%.1f", near) + " blocks from the nearest)");
                Gfx.key(mc.screen, InputConstants.KEY_RETURN, 0, 0);
                Gfx.keyUp(mc.screen, InputConstants.KEY_RETURN, 0, 0);
            }),
            new Step("photo behind faces", mc -> ticks >= 50, mc -> {
                int people = 0, facing = 0, posing = 0;
                StringBuilder off = new StringBuilder();
                for (AbstractClientPlayer q : mc.level.players()) {
                    people++;
                    Act a = SceneView.act(q.getId());
                    if (a != null && a.kind() != Act.Kind.LOOK) posing++;
                    float[] body = dev.spectronomy.cuelib.client.Gestures.body(q.getId(), q);
                    Vec3 d = framedAt.subtract(q.getEyePosition());
                    float want = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90;
                    float miss = Mth.wrapDegrees(want - (q.yBodyRot + (body == null ? 0 : body[0])));
                    if (Math.abs(miss) <= 50) facing++; // the head does the rest
                    off.append(q.getGameProfile().getName()).append(' ').append(Math.round(miss)).append(' ');
                }
                check(facing == people, "framed from behind, everyone turns round to the lens (" + off.toString().trim() + ")");
                check(posing == 0, "smiling: nobody strikes a pose (" + posing + ")");
                shot(mc, "3n3_photo_behind");
            }),
            new Step("photo behind taken", mc -> !Photo.busy() && ticks >= 20, mc -> Framing.pose(Config.PhotoPose.POSES)),
            // the music: a track's name, and the next one; the controls show with the mouse over them
            new Step("music", mc -> true, mc -> {
                track = CueCamera.track();
                check(track != null, "the lobby's music plays (" + track + ")");
                check(CueCamera.nextTrack(), "on to the next track");
                hover(mc, mc.getWindow().getGuiScaledWidth() - 30, mc.getWindow().getGuiScaledHeight() - 18);
            }),
            new Step("music next", mc -> ticks >= 30, mc -> {
                check(CueCamera.track() != null && !CueCamera.track().equals(track), "another track: " + CueCamera.track());
                shot(mc, "3q_music");
                ownMusic(mc, true); // the player's own: one track of the game's as an .ogg, and two that aren't one
                hover(mc, mc.getWindow().getGuiScaledWidth() - 92, mc.getWindow().getGuiScaledHeight() - 30); // on the import
            }),
            new Step("own music", mc -> ticks >= 50, mc -> { // the corner sees it within a second and goes on to it
                ResourceLocation t = CueCamera.track();
                check("Café tune".equals(OwnMusic.name(t)), "the player's own track plays: " + t);
                check(OwnMusic.scan().size() == 1, "an ogg that isn't vorbis and an mp3 are left out: " + OwnMusic.scan());
                Path file = t == null ? null : OwnMusic.file(t.withPath(p -> "sounds/" + p + ".ogg"));
                try (AudioStream in = OwnMusic.stream(file, false)) {
                    check(in.read(4096).hasRemaining(), "it's read off the disk");
                } catch (Exception e) {
                    fail("the player's own track doesn't read: " + e);
                }
                shot(mc, "3q2_own_music");
                check(OwnMusic.nextTrack() && CueCamera.track() != null && OwnMusic.name(CueCamera.track()) == null,
                        "next after the only custom song plays a built-in track");
                Gfx.click(mc.screen, mc.getWindow().getGuiScaledWidth() - 92, mc.getWindow().getGuiScaledHeight() - 30, 0); // its panel
            }),
            // the import: an mp3 dropped on the window (what the file picker does after it, the picker being the system's), then a link
            new Step("import panel", mc -> ticks >= 10, mc -> {
                check(mc.screen instanceof LobbyScreen s && s.music().panelOpen(), "the import's panel opens");
                shot(mc, "3q3_import_panel");
                Path fx = mc.gameDirectory.toPath().resolve("livinglobby-fixtures"); // test-fixtures: 3 seconds of 440 hz behind an id3 tag with a cover, and an mpeg-2 mp3
                mc.screen.onFilesDrop(List.of(fx.resolve("tune.mp3"), fx.resolve("low.mp3")));
            }),
            new Step("import mp3", mc -> MusicImport.stage() != MusicImport.Stage.NONE && !MusicImport.busy() && ticks >= 20 || ticks >= 200, mc -> {
                ResourceLocation t = CueCamera.track();
                check(MusicImport.stage() == MusicImport.Stage.DONE && MusicImport.detail().getString().equals("tune"), "the import says what came in: " + MusicImport.stage() + " " + MusicImport.detail().getString());
                check("tune".equals(OwnMusic.name(t)), "the mp3 just imported plays at once: " + t);
                check(OwnMusic.scan().stream().map(f -> f.getFileName().toString()).toList().equals(List.of("Café tune.ogg", "tune.mp3")), "an mp3 that isn't mpeg-1 is left out: " + OwnMusic.scan());
                try (AudioStream in = OwnMusic.stream(OwnMusic.file(t.withPath(p -> "sounds/" + p + ".ogg")), false)) { // a second of it, decoded: the 440 hz it was made of
                    ByteBuffer b = in.read(44100 * 4).order(ByteOrder.LITTLE_ENDIAN);
                    int frames = b.remaining() / 4, cross = 0;
                    for (int i = 1; i < frames; i++) if ((b.getShort((i - 1) * 4) < 0) != (b.getShort(i * 4) < 0)) cross++;
                    double hz = cross / 2.0 / (frames / 44100.0);
                    check(frames > 40000 && hz > 420 && hz < 460, "the mp3 decodes to its tone: " + Math.round(hz) + " hz in " + frames + " frames");
                } catch (Exception e) {
                    fail("the mp3 doesn't read: " + e);
                }
                shot(mc, "3q4_import_mp3");
                int[] row = ((LobbyScreen) mc.screen).music().rowCenter(1); // from a link
                Gfx.click(mc.screen, row[0], row[1], 0);
            }),
            new Step("import link", mc -> ticks >= 5, mc -> {
                check(((LobbyScreen) mc.screen).music().typing(), "the link's row turns into a line to paste it in");
                for (char c : "not a link".toCharArray()) Gfx.typed(mc.screen, c, 0);
            }),
            new Step("import link typed", mc -> ticks >= 3, mc -> { // (a frame is grabbed as it was last drawn)
                check("not a link".equals(((LobbyScreen) mc.screen).music().typed()), "what's typed goes in the line: " + ((LobbyScreen) mc.screen).music().typed());
                shot(mc, "3q5_import_link");
                tap(mc.screen, InputConstants.KEY_RETURN);
            }),
            new Step("import not a link", mc -> ticks >= 5, mc -> {
                check(!((LobbyScreen) mc.screen).music().typing(), "enter puts the line away");
                check(MusicImport.stage() == MusicImport.Stage.FAILED && MusicImport.detail().getContents() instanceof TranslatableContents tc && tc.getKey().equals("livinglobby.music.import.not_link"),
                        "what isn't a link is said so: " + MusicImport.detail().getString());
                if (LINK != null) MusicImport.link(LINK);
            }),
            new Step("import tools", mc -> LINK == null || MusicImport.stage() != MusicImport.Stage.FETCHING || ticks >= 600, mc -> {}),
            new Step("import tools asked", mc -> ticks >= 3, mc -> { // the tools aren't there yet: the player's asked first
                if (LINK != null && MusicImport.stage() == MusicImport.Stage.ASKING) {
                    shot(mc, "3q6_import_tools");
                    MusicImport.agree();
                }
            }),
            new Step("import link fetched", mc -> LINK == null || !MusicImport.busy() && MusicImport.stage() != MusicImport.Stage.ASKING, mc -> {
                if (LINK != null) {
                    check(MusicImport.stage() == MusicImport.Stage.DONE, "the link came in: " + MusicImport.stage() + " " + MusicImport.detail().getString());
                    check(MusicImport.detail().getString().equals(OwnMusic.name(CueCamera.track())), "and plays at once: " + CueCamera.track());
                    shot(mc, "3q7_import_link");
                }
                tap(mc.screen, InputConstants.KEY_ESCAPE);
            }),
            new Step("import closed", mc -> ticks >= 5, mc -> {
                check(!((LobbyScreen) mc.screen).music().panelOpen() && mc.screen instanceof LobbyScreen, "esc puts the panel away, and the lobby stays");
                ownMusic(mc, false);
            }),
            new Step("own music gone", mc -> ticks >= 50, mc -> {
                check(CueCamera.track() != null && OwnMusic.name(CueCamera.track()) == null, "the folder empty, the game's music again: " + CueCamera.track());
                hover(mc, 0, 0);
            }),
            new Step("lan", mc -> true, mc -> press(mc.screen, "livinglobby.lan")),
            new Step("lan open", mc -> ticks >= 20, mc -> {
                shot(mc, "4_lan");
                check(mc.getSingleplayerServer().isPublished(), "open to lan");
                // what e4mc says once it has a public address for the world (a stand-in, e4mc isn't in the test)
                Gfx.chat(Component.literal("Domain assigned: ").append(Component.literal("test-lobby.e4mc.link")
                        .withStyle(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, "test-lobby.e4mc.link")))));
            }),
            new Step("addresses", mc -> ticks >= 20, mc -> {
                List<Addresses.Address> list = Addresses.of(mc.getSingleplayerServer().getPort());
                LOG.info("[livinglobby autotest] addresses: {}", list.stream().map(a -> a.label().getString() + " " + a.host()).toList());
                check(list.stream().anyMatch(a -> a.host().equals("test-lobby.e4mc.link")), "the tunnel's address, from the chat");
                LobbyScreen s = (LobbyScreen) mc.screen;
                if (list.size() > 1) s.mouseClicked(s.copyX + 4, s.copyY + 4, 0); // more than one: a list to pick from (one alone would be copied)
            }),
            new Step("address list", mc -> ticks >= 5, mc -> {
                shot(mc, "4b_addresses");
                Gfx.key(mc.screen, InputConstants.KEY_ESCAPE, 0, 0);
            }),
            // the example resource pack (docs/example-pack, copied in by the build) on top: its colors over ours, its
            // buttons, its click, its font and a look of its own; then off again, and everything is ours once more
            new Step("pack", mc -> ticks >= 5, mc -> examplePack(mc, true)),
            new Step("pack on", mc -> reloaded(mc), mc -> {
                check(Theme.color("text") == 0xFFFFE7B0, "the pack's text color over ours (" + Integer.toHexString(Theme.color("text")) + ")");
                check(Theme.color("crown") == 0xFFFFD35C, "a color the pack leaves out stays ours (" + Integer.toHexString(Theme.color("crown")) + ")");
                check(border(mc, "start") == 3, "the pack's start button, its corners kept (nine-slice border " + border(mc, "start") + ")");
                check(sound(mc, "ui.click").equals("minecraft:random/wood_click"), "the pack's click (" + sound(mc, "ui.click") + ")");
                String s = "Start the adventure";
                check(Theme.font().width(s) != mc.font.width(s), "the pack's font in the lobby (" + Theme.font().width(s) + " wide, the game's " + mc.font.width(s) + ")");
                check(Photo.looks().indexOf("example:dusk") == 2, "the pack's own look, by its order between warm film and black and white (" + Photo.looks() + ")");
                check(Photo.name("example:dusk").getString().equals("Dusk"), "named in its own lang file (" + Photo.name("example:dusk").getString() + ")");
                shot(mc, "4c_example_pack");
                examplePack(mc, false);
            }),
            new Step("pack off", mc -> reloaded(mc), mc -> {
                check(Theme.color("text") == 0xFFFFFFFF && border(mc, "start") == 1 && sound(mc, "ui.click").equals("minecraft:random/click_stereo")
                        && !Photo.looks().contains("example:dusk"), "without the pack, everything's ours again");
                reload = null;
            }),
            // the example addon: no kit yet, so the start is refused, its reason under the button; then its slot on the wheel
            // opens its panel, a kit's picked, and esc closes it
            new Step("veto", mc -> ticks >= 5, DevAutotest::holdStart),
            new Step("vetoed", mc -> LobbyScreen.refusal != null || ticks >= 100, mc -> {
                Gfx.keyUp(mc.screen, InputConstants.KEY_RETURN, 0, 0);
                String why = LobbyScreen.refusal == null ? "" : LobbyScreen.refusal.getString();
                check(why.contains("hasn't picked a kit"), "an addon says not yet, and why, under the start button (" + why + ")");
                onServer(mc, p -> {
                    check(!Lobby.counting() && Lobby.on(), "so the countdown doesn't begin");
                    check(!LivingLobbyApi.start(), "LivingLobbyApi.start asks the addons too");
                });
            }),
            new Step("vetoed shot", mc -> ticks >= 8, mc -> {
                shot(mc, "5a_refused");
                hover(mc, mc.getWindow().getGuiScaledWidth() / 2, mc.getWindow().getGuiScaledHeight() / 2);
            }),
            new Step("kit wheel", mc -> ticks >= 5, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                s.keyPressed(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
                s.keyReleased(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
                check(s.wheel.size() == EmoteWheel.emotes.size() + 1, "the addon's slot on the wheel, after the server's (" + s.wheel.size() + ")");
                hover(mc, s.wheel.slotX(s.wheel.size() - 1), s.wheel.slotY(s.wheel.size() - 1));
            }),
            new Step("kit wheel aimed", mc -> ticks >= 8, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                int last = s.wheel.size() - 1;
                check(s.wheel.hot() == last, "the mouse on the addon's slot (" + s.wheel.hot() + ")");
                shot(mc, "4d_addon_wheel");
                s.mouseClicked(s.wheel.slotX(last), s.wheel.slotY(last), 0);
                check(!s.panelButtons().isEmpty(), "its slot opens the addon's panel (LobbyMenu.open)");
            }),
            new Step("kit panel", mc -> ticks >= 10, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(find(s, "example_kits.kits") != null, "the addon's button in the top row (LobbyMenu.panel)");
                Gfx.press(s.panelButtons().get(0)); // the explorer's
                Button b = s.panelButtons().get(1);
                hover(mc, b.getX() + 6, b.getY() + 4); // the builder's tooltip
            }),
            new Step("kit picked", mc -> ticks >= 12, mc -> shot(mc, "4e_addon_panel")),
            new Step("kit closed", mc -> ticks >= 3, mc -> {
                Gfx.key(mc.screen, InputConstants.KEY_ESCAPE, 0, 0);
                Gfx.keyUp(mc.screen, InputConstants.KEY_ESCAPE, 0, 0);
                check(mc.screen instanceof LobbyScreen s && s.panelButtons().isEmpty(), "esc closes the addon's panel, the lobby stays");
                hover(mc, 0, 0);
            }),
            // the start: held, counted down, called off; then held again, and it goes
            new Step("hold", mc -> ticks >= 5, mc -> { // with the mouse, held down on the button (26.x numbers its buttons its own way)
                Button start = mc.screen instanceof LobbyScreen s ? find(s, "livinglobby.start") : null;
                if (start == null) { fail("no start button to hold"); return; }
                double x = start.getX() + start.getWidth() / 2.0, y = start.getY() + start.getHeight() / 2.0;
                hover(mc, x, y);
                Gfx.click(mc.screen, x, y, 0);
            }),
            new Step("holding", mc -> ticks >= LobbyScreen.hold() / 2, mc -> shot(mc, "5_holding")),
            // well into the count, so a fade some earlier shot was in the middle of has cleared (the countdown's shot cancels it)
            new Step("counting", mc -> LobbyScreen.countdownEnd > 0 && ticks >= 25
                    && Util.getMillis() >= LobbyScreen.countdownEnd - LobbyScreen.countdownLength + 700, mc -> {
                Button start = find(mc.screen, "livinglobby.start");
                if (start != null) Gfx.release(mc.screen, start.getX() + start.getWidth() / 2.0, start.getY() + start.getHeight() / 2.0, 0);
                hover(mc, 0, 0);
                shot(mc, "5b_countdown");
                check(CueCamera.black() < 0.05f, "the countdown's picture is clear (black " + CueCamera.black() + ")");
                onServer(mc, p -> check(Lobby.counting(), "the start counts down"));
            }),
            new Step("cancel", mc -> ticks >= 5, mc -> Gfx.key(mc.screen, InputConstants.KEY_RETURN, 0, 0)), // the start button calls it off now
            new Step("cancelled", mc -> LobbyScreen.countdownEnd < 0 && ticks >= 10, mc -> {
                onServer(mc, p -> check(!Lobby.counting() && Lobby.on(), "called off, still in the lobby"));
                shot(mc, "5c_cancelled");
                Config.SEASON.set("livinglobby:new_year"); // a holiday, whatever the date: snow round the group, a greeting, fireworks at the start
            }),
            new Step("season", mc -> ticks >= 40, mc -> {
                check(Seasons.greeting() != null && LobbyScreen.greeted && Seasons.spawned > 20, "the new year: a greeting and snow (" + Seasons.spawned + " flakes, " + LobbyScreen.room + ")");
                shot(mc, "5d_season");
            }),
            new Step("hold again", mc -> ticks >= 40, DevAutotest::holdStart),
            new Step("started", DevAutotest::started, mc -> {
                shot(mc, "6_started");
                onServer(mc, DevAutotest::outOfLobby);
                check(!Names.lobby, "the game's own names are back");
                check(mc.player.getInventory().countItem(Items.BREAD) >= 8, "#livinglobby:start gives the example's bread");
                check(mc.player.getInventory().countItem(Items.COMPASS) >= 1, "the example addon hands out the picked kit (LobbyEvent.Start.Post)");
                check(mc.player.getInventory().countItem(Items.FILLED_MAP) == 0, "no map of the photo at the start");
                List<String> missing = new ArrayList<>();
                for (String e : List.of("Open", "Join", "Ready", "Countdown", "Pre", "Post", "PhotoTaken", "UseEmote", "PlaySkit"))
                    if (EVENTS.getOrDefault(e, 0) == 0) missing.add(e);
                check(missing.isEmpty() && EVENTS.getOrDefault("Pre", 0) >= 3, "the addons heard it all (" + EVENTS + ", none of " + missing + ")");
            }),
            new Step("fireworks", mc -> Seasons.fired >= 2 && ticks >= 6, mc -> {
                check(true, "the season's fireworks at the start (" + Seasons.fired + ")");
                shot(mc, "6b_fireworks");
            }),
            new Step("fireworks over", mc -> !Seasons.celebrating() && ticks >= 30, mc -> {
                check(Seasons.fired == 4, "the whole series of four fireworks finishes");
                Config.SEASON.set("auto");
            }),
            new Step("walk", mc -> true, mc -> {
                from = mc.player.position();
                mc.options.keyUp.setDown(true);
                head(mc).zRot = 0.3f; // as a gesture leaves it: one model draws every player, the next frame has to put it straight
            }),
            new Step("walked", mc -> {
                if (ticks % 5 == 1) LOG.info("[livinglobby autotest] walking: key {} forward {} zza {} at {} own camera {} cue camera {} window {} screen {}",
                        mc.options.keyUp.isDown(), mc.player.input.forwardImpulse, mc.player.zza, mc.player.position(),
                        mc.getCameraEntity() == mc.player, CueCamera.active(), mc.isWindowActive(), mc.screen);
                return ticks >= 25;
            }, mc -> {
                mc.options.keyUp.setDown(false);
                check(mc.player.position().distanceTo(from) > 1, "walks after the start");
                // whoever's drawn next is set up first (alone in first person, nobody may be drawn at all: so set it up here)
                //? if <1.21.11 {
                ((PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(mc.player)).getModel().setupAnim(mc.player, 0, 0, 0, 0, 0);
                //?} else {
                /*var r = (net.minecraft.client.renderer.entity.player.AvatarRenderer) mc.getEntityRenderDispatcher().getRenderer(mc.player);
                r.getModel().setupAnim(r.createRenderState(mc.player, 0));
                *///?}
                check(head(mc).zRot == 0, "no head is left tilted after the start (" + head(mc).zRot + ")");
                shot(mc, "7_walked");
            }),
            // the album stays: the pause menu has it by "back to game", and the host's campfire for a rest stop
            new Step("pause", mc -> ticks >= 10, mc -> {
                restFrom = mc.player.position();
                mc.setScreen(new PauseScreen(true));
            }),
            new Step("pause album", mc -> ticks >= 5, mc -> {
                check(find(mc.screen, "livinglobby.album") != null, "the pause menu has the album");
                check(find(mc.screen, "livinglobby.rest.call") != null, "and the host's campfire, for a rest stop");
                shot(mc, "8_pause_album");
                press(mc.screen, "livinglobby.rest.call");
            }),
            new Step("rest", mc -> mc.screen instanceof LobbyScreen && ticks >= 80, mc -> {
                onServer(mc, p -> {
                    check(Lobby.on() && Lobby.resting() && LivingLobbyApi.isResting(), "a rest stop mid-game");
                    check(!Rule.DAYLIGHT.get(p.level().getServer()) && !Rule.MOBS.get(p.level().getServer()), "the world waits");
                    check(Cue.sceneOf(p) != null && p.position().distanceTo(restFrom) < 30, "round the host, near where they stood (" + Math.round(p.position().distanceTo(restFrom)) + " blocks)");
                });
                check(find(mc.screen, "livinglobby.continue") != null && find(mc.screen, "livinglobby.rules") == null, "Continue instead of the start, and no rules");
                Messages.Recap r = RecapPanel.recap;
                int walked = r == null ? -1 : r.lines().stream().map(l -> l.id().getPath()).toList().indexOf("distance");
                check(RecapPanel.open && find(mc.screen, "livinglobby.recap") != null, "the recap opens by itself, its button in the row");
                check(walked >= 0 && r.cards().size() == 1 && r.cards().get(0).values().get(walked) > 0 && r.cards().get(0).awards().isEmpty(),
                        "the recap: how far the host went since the start, and no titles alone (" + r + ")");
                check(RecapPanel.shortly(950).equals("950") && RecapPanel.shortly(1234).equals("1.2k") && RecapPanel.shortly(12345).equals("12k"), "the recap's short numbers");
                shot(mc, "8b_rest");
            }),
            new Step("continue", mc -> ticks >= 5, DevAutotest::holdStart),
            new Step("rest over", DevAutotest::started, mc -> {
                check(mc.player.position().distanceTo(restFrom) < 1, "Continue takes the host back where they were (" + String.format("%.2f", mc.player.position().distanceTo(restFrom)) + " off)");
                onServer(mc, p -> {
                    check(!Lobby.on() && Cue.sceneOf(p) == null, "the rest stop's over");
                    check(Rule.DAYLIGHT.get(p.level().getServer()) && Rule.MOBS.get(p.level().getServer()), "and the world goes on");
                    check(read(p.level().getServer().getWorldPath(LevelResource.ROOT).resolve("livinglobby.json")).replace(" ", "").contains("\"rest\":false"), "its file says so");
                    check(EVENTS.getOrDefault("Post", 0) == 1, "no start for the addons at its end (" + EVENTS.getOrDefault("Post", 0) + ")");
                });
            }),
            new Step("back in the game", mc -> ticks >= 40, mc -> shot(mc, "8c_rest_over")), // after the fade back in
            // the settings: yacl's screen; by a few of them, a live picture the lobby's own code draws
            new Step("settings", mc -> ticks >= 5, mc -> {
                mc.getToasts().clear(); // the kit's new recipes: their toast would sit over the tabs
                mc.setScreen(asked = ConfigScreen.create(null));
            }),
            new Step("settings open", mc -> ticks >= 10, mc -> {
                check(mc.screen != null && mc.screen.getClass().getName().startsWith("dev.isxander.yacl3"), "the settings open in yacl's screen (" + mc.screen + ")");
                point(mc, "lobby.wheel");
            }),
            new Step("wheel preview", mc -> ticks >= 25, mc -> {
                preview(mc, "wheel", "9_settings_wheel");
                click(mc, "livinglobby.configuration.names");
            }),
            new Step("names tab", mc -> ticks >= 5, mc -> point(mc, "names.balloonSize")),
            new Step("names preview", mc -> ticks >= 25, mc -> {
                preview(mc, "names", "9b_settings_names");
                click(mc, "livinglobby.configuration.seeThrough");
            }),
            new Step("see-through tab", mc -> ticks >= 5, mc -> point(mc, "seeThrough.opacity")),
            new Step("see-through preview", mc -> ticks >= 25, mc -> {
                preview(mc, "see-through", "9c_settings_see_through");
                click(mc, "livinglobby.configuration.menu");
            }),
            new Step("menu tab", mc -> ticks >= 5, mc -> point(mc, "menu.hold")),
            new Step("hold preview", mc -> ticks >= 30, mc -> {
                preview(mc, "hold", "9d_settings_hold");
                ConfigScreen.change(mc.screen, "names.backdrop", 60);
                click(mc, "livinglobby.configuration.access");
            }),
            new Step("access tab", mc -> ticks >= 10, mc -> {
                check(ConfigScreen.row(mc.screen, "access.calm") != null && ConfigScreen.row(mc.screen, "access.gamepad") != null,
                        "the settings have an accessibility tab: the calm camera, the narrator, the gamepad");
                shot(mc, "9e_settings_access");
            }),
            new Step("settings saved", mc -> ticks >= 5, mc -> {
                String file = read(mc.gameDirectory.toPath().resolve("config/livinglobby-client.toml"));
                check(Config.BACKDROP.get() == 60 && file.contains("backdrop = 60"), "a setting changed in the screen is saved (" + Config.BACKDROP.get() + ")");
                Config.BACKDROP.set(Config.BACKDROP.getDefault());
                Config.CLIENT_SPEC.save();
                mc.setScreen(null);
            }),
            // a second world, the create screen's lobby switch off: no lobby
            new Step("leave", mc -> ticks >= 10, mc -> {
                //? if <1.21.11 {
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
                //?} else
                /*mc.disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);*/
            }),
            new Step("second world", mc -> mc.screen instanceof TitleScreen && ticks >= 20, DevAutotest::newWorld),
            new Step("its more tab", mc -> mc.screen instanceof CreateWorldScreen, DevAutotest::moreTab),
            new Step("switch off", mc -> ticks >= 5, mc -> {
                CycleButton<?> b = lobbySwitch(mc);
                check(b != null && Boolean.TRUE.equals(b.getValue()), "a new create screen has the switch on again");
                if (b != null) Gfx.press(b);
                check(Boolean.FALSE.equals(Lobby.asked), "turned off");
                create(mc, "livinglobby-nolobby");
            }),
            new Step("no lobby", mc -> mc.player != null && mc.screen == null && ticks >= 60, mc -> {
                onServer(mc, p -> {
                    check(!Lobby.on(), "with the switch off, the new world opens without the lobby");
                    check(read(p.level().getServer().getWorldPath(LevelResource.ROOT).resolve("livinglobby.json")).replace(" ", "").contains("\"lobby\":false"), "and its file says so");
                });
                shot(mc, "10_no_lobby");
            }),
            new Step("done", mc -> ticks >= 10, DevAutotest::finish));

    private static final List<Step> ALICE = List.of(
            new Step("title", DevAutotest::atTitle, mc -> newWorld(mc)),
            new Step("create", mc -> mc.screen instanceof CreateWorldScreen, mc -> create(mc, "livinglobby-lan")),
            new Step("lobby", mc -> lobby(mc) && ticks >= 40, mc -> {
                mc.getSingleplayerServer().setUsesAuthentication(false); // Bob's dev account can't sign in to Mojang
                //? if <26.2 {
                check(mc.getSingleplayerServer().publishServer(GameType.SURVIVAL, false, PORT), "open to lan on " + PORT);
                //?} else
                /*check(mc.getSingleplayerServer().publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, PORT), "open to lan on " + PORT);*/
                write("port.txt", String.valueOf(PORT));
            }),
            new Step("bob refused", mc -> exists("bob_refused.txt"), mc -> {}), // his first try, with an older mod
            // the first Alice sees of Bob is where he stands in the lobby: he doesn't slide there from the world's spawn
            new Step("bob joins", mc -> mc.level.players().size() >= 2, mc -> {
                AbstractClientPlayer b = null;
                for (AbstractClientPlayer q : mc.level.players()) if (q != mc.player) b = q;
                Vec3 seen = b.position();
                UUID id = b.getUUID();
                onServer(mc, p -> {
                    ServerPlayer him = p.level().getServer().getPlayerList().getPlayer(id);
                    CueScene s = him == null ? null : Cue.sceneOf(him);
                    Vec3 place = s == null ? null : s.placePos(s.placeOf(him));
                    check(place != null && seen.distanceTo(place) < 0.75, "Bob appears right at his place (" + seen + ", the place " + place + ")");
                });
            }),
            new Step("welcome", mc -> ticks >= 50, mc -> shot(mc, "alice_welcome")), // Bob arriving, with Alice waving
            new Step("together", mc -> exists("bob_lobby.txt") && ticks >= 40, mc -> {
                shot(mc, "alice_lobby");
                onServer(mc, DevAutotest::inLobby);
                check(Names.drawn == 2, "both names over the heads (" + Names.drawn + ")");
            }),
            // Bob says he's ready; Alice mutes him, then lets him talk again, then sends him off (he comes back)
            new Step("bob ready", mc -> bob(mc) != null && LobbyScreen.info.ready(bob(mc)) && ticks >= 10 && (((LobbyScreen) mc.screen).glow() > 0.95f || ticks >= 80), mc -> {
                check(((LobbyScreen) mc.screen).glow() > 0.95f, "everyone's ready: the start button glows");
                bobId = bob(mc);
                bobName = mc.getConnection().getPlayerInfo(bobId).getProfile().getName();
                shot(mc, "alice_ready");
                onServer(mc, p -> { // simple voice chat: everyone in the lobby talks in its group
                    ServerPlayer b = p.level().getServer().getPlayerList().getPlayer(bobId);
                    String a = VoicePlugin.groupOf(p), o = b == null ? "-" : VoicePlugin.groupOf(b);
                    check(a.equals("lobby") && o.equals("lobby"), "Alice and Bob talk in the lobby's voice group (" + a + ", " + o + ")");
                });
                check(Narration.SAID.contains(Component.translatable("livinglobby.narrate.join", bobName).getString())
                        && Narration.SAID.contains(Component.translatable("livinglobby.narrate.ready", bobName).getString()), "the narrator says Bob came in, and that he's ready (" + Narration.SAID + ")");
                hover(mc, 24, ((LobbyScreen) mc.screen).rowY(1) + 3); // over Bob's row: his mute and kick show
            }),
            new Step("controls", mc -> ticks >= 5 && !((LobbyScreen) mc.screen).guests.isEmpty(), mc -> {
                shot(mc, "alice_controls");
                clickGuest(mc, true);
            }),
            new Step("muted", mc -> ticks >= 5, mc -> onServer(mc, p -> {
                boolean muted = Lobby.info() != null && Lobby.info().muted(bobId);
                check(muted, "the host muted Bob");
                if (muted) write("muted.txt", "1");
            })),
            new Step("bob tried", mc -> exists("bob_muted.txt") && ticks >= 10, mc -> {
                check(!chatHas(mc, "can you hear me"), "a muted guest's chat doesn't get through");
                clickGuest(mc, true);
            }),
            new Step("unmuted", mc -> ticks >= 5, mc -> onServer(mc, p -> {
                boolean muted = Lobby.info() == null || Lobby.info().muted(bobId);
                check(!muted, "Bob can talk again");
                if (!muted) write("unmuted.txt", "1");
            })),
            new Step("bob talks", mc -> chatHas(mc, "hello alice") && ticks >= 10, mc -> { hover(mc, 0, 0); shot(mc, "alice_chat"); }),
            new Step("kick", mc -> ticks >= 5, mc -> hover(mc, 24, ((LobbyScreen) mc.screen).rowY(1) + 3)),
            new Step("kick once", mc -> ticks >= 5 && !((LobbyScreen) mc.screen).guests.isEmpty(), mc -> clickGuest(mc, false)),
            new Step("kick twice", mc -> ticks >= 5, mc -> { shot(mc, "alice_kick_sure"); clickGuest(mc, false); }),
            new Step("kicked", mc -> mc.getConnection().getListedOnlinePlayers().size() == 1, mc -> {
                check(true, "Bob is out");
                check(EVENTS.getOrDefault("Leave", 0) >= 1, "the addons hear him leave (" + EVENTS + ")");
                hover(mc, 0, 0);
                write("kicked.txt", "1");
            }),
            new Step("bob back", mc -> exists("bob_back.txt") && mc.getConnection().getListedOnlinePlayers().size() >= 2, mc -> {}),
            // Bob picks hooray on his wheel: a star over his head, here too
            new Step("bob cheers", mc -> {
                var b = mc.level.getPlayerByUUID(bobId);
                return b != null && "star".equals(Emotes.showing(b.getId()));
            }, mc -> { check(true, "Alice sees Bob's hooray: a star over his head"); shot(mc, "alice_bob_emote"); }),
            // Bob takes a group photo: Alice gets it too
            new Step("photo", mc -> Photo.busy(), mc -> {}),
            new Step("photo taken", mc -> Photo.file() != null && ticks >= 80, mc -> {
                shot(mc, "alice_photo");
                check(Photo.file().isFile(), "Alice has the photo too (" + Photo.file().getName() + ")");
                check(Photo.filter().equals("livinglobby:warm"), "in the look Bob picked (" + Photo.filter() + ")");
            }),
            // muted once more, and the game starts with him still muted: after it, /livinglobby unmute
            new Step("mute again", mc -> !Photo.busy() && ticks >= 20, mc -> hover(mc, 24, ((LobbyScreen) mc.screen).rowY(1) + 3)),
            new Step("muted again", mc -> ticks >= 5 && !((LobbyScreen) mc.screen).guests.isEmpty(), mc -> { clickGuest(mc, true); hover(mc, 0, 0); }),
            new Step("hold", mc -> ticks >= 10, DevAutotest::holdStart),
            new Step("countdown", mc -> LobbyScreen.countdownEnd > 0 && ticks >= 30, mc -> shot(mc, "alice_countdown")),
            new Step("started", DevAutotest::started, mc -> {
                shot(mc, "alice_started");
                onServer(mc, DevAutotest::outOfLobby);
                write("started.txt", "1");
            }),
            new Step("still muted", mc -> chatHas(mc, Component.translatable("livinglobby.muted.still", bobName).getString()), mc -> {
                check(true, "the host is told who's still muted");
                shot(mc, "alice_still_muted");
                mc.player.connection.sendCommand("livinglobby unmute " + bobName.toLowerCase(java.util.Locale.ROOT)); // any case
            }),
            new Step("unmute command", mc -> chatHas(mc, Component.translatable("livinglobby.unmuted", bobName).getString()), mc -> check(true, "/livinglobby unmute gives Bob his chat back")),
            new Step("bob free", mc -> chatHas(mc, "free at last") && ticks >= 30, mc -> {
                check(true, "Bob's chat gets through after the start");
                shot(mc, "alice_unmuted");
                onServer(mc, p -> {
                    ServerPlayer b = p.level().getServer().getPlayerList().getPlayer(bobId);
                    String a = VoicePlugin.groupOf(p), o = b == null ? "-" : VoicePlugin.groupOf(b);
                    check(a.equals("none") && o.equals("none"), "after the start the lobby's voice group is gone (" + a + ", " + o + ")");
                });
            }),
            // without yacl, the settings are neoforge's own screen
            new Step("bob done", mc -> exists("bob_done.txt"), mc -> {
                //? if fabric || forge {
                /*Screen settings = LivingLobbyClient.settings(null);
                *///?} else {
                Screen settings = net.neoforged.fml.ModList.get().getModContainerById(LivingLobby.ID)
                        .flatMap(c -> c.getCustomExtension(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class).map(f -> f.createScreen(c, null))).orElse(null);
                //?}
                //? if <1.21
                /*check(settings != null, "settings are available");*/
                //? if >=1.21
                check(settings instanceof ConfigurationScreen, "without yacl, the settings are neoforge's own screen (" + settings + ")");
                mc.setScreen(settings);
            }),
            new Step("settings shot", mc -> ticks >= 15, mc -> {
                shot(mc, "alice_settings");
                mc.setScreen(null);
            }),
            new Step("done", mc -> ticks >= 5, DevAutotest::finish));

    private static final List<Step> BOB = List.of(
            new Step("title", DevAutotest::atTitle, DevAutotest::quietOptions),
            new Step("connect", mc -> exists("port.txt"), mc -> { // an older Living Lobby first: turned away, and told which to get
                LivingLobbyClient.version = "0.0.9";
                LivingLobbyClient.protocol = 1;
                connect(mc);
            }),
            new Step("refused", mc -> mc.screen instanceof DisconnectedScreen, mc -> {
                String why = mc.screen.getNarrationMessage().getString();
                check(why.contains("0.0.9") && why.contains(LivingLobby.version()), "a guest whose mod can't follow the lobby is turned away, told both versions (" + why + ")");
                shot(mc, "bob_version");
                LivingLobbyClient.version = LivingLobby.version();
                LivingLobbyClient.protocol = Messages.PROTOCOL;
                write("bob_refused.txt", "1");
                connect(mc);
            }),
            new Step("lobby", mc -> lobby(mc) && ticks >= 60, mc -> { shot(mc, "bob_lobby"); write("bob_lobby.txt", "1"); }),
            new Step("ready", mc -> true, mc -> press(mc.screen, "livinglobby.ready")),
            new Step("ready shot", mc -> ticks >= 15, mc -> shot(mc, "bob_ready")),
            new Step("muted", mc -> exists("muted.txt"), mc -> mc.player.connection.sendChat("can you hear me")),
            new Step("told", mc -> chatHas(mc, Component.translatable("livinglobby.muted.you").getString()), mc -> {
                check(true, "Bob is told he's muted");
                write("bob_muted.txt", "1");
            }),
            new Step("unmuted", mc -> exists("unmuted.txt"), mc -> mc.player.connection.sendChat("hello alice")),
            new Step("kicked", mc -> mc.screen instanceof DisconnectedScreen, mc -> {
                check(mc.screen.getNarrationMessage().getString().contains(Component.translatable("livinglobby.kicked").getString()), "Bob is sent off, and told why");
                shot(mc, "bob_kicked");
                connect(mc);
            }),
            new Step("back", mc -> lobby(mc) && ticks >= 40, mc -> { shot(mc, "bob_back"); write("bob_back.txt", "1"); }),
            new Step("aim", mc -> ticks >= 40, mc -> { // the mouse on Alice: her name framed, and the wheel's hooray goes to her
                for (AbstractClientPlayer q : mc.level.players()) if (q != mc.player) target = q.getId();
                float[] h = Names.head(target);
                if (h == null) fail("Alice isn't in Bob's picture");
                else hover(mc, h[0], h[1] + 10);
            }),
            new Step("cheer", mc -> ticks >= 4, mc -> { // the wheel, then its second slot by number
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.over != null && s.over.getId() == target, "the mouse on Alice picks her out (" + (s.over == null ? "nobody" : s.over.getGameProfile().getName()) + ")");
                s.keyPressed(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
                s.keyReleased(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
            }),
            new Step("cheer at", mc -> ticks >= 8, mc -> {
                shot(mc, "bob_wheel_at");
                Gfx.key(mc.screen, InputConstants.KEY_2, scan(InputConstants.KEY_2), 0);
            }),
            new Step("cheered", mc -> ticks >= 10, mc -> {
                check("star".equals(Emotes.showing(mc.player.getId())), "Bob's hooray from the wheel: a star (" + Emotes.showing(mc.player.getId()) + ")");
                Act a = SceneView.act(mc.player.getId());
                check(a != null && a.kind() == Act.Kind.CHEER && a.target() == target, "and it's for Alice (" + a + ")");
                shot(mc, "bob_emote");
                hover(mc, 0, 0);
            }),
            new Step("photo", mc -> ticks >= 40, mc -> press(mc.screen, "livinglobby.photo")),
            new Step("framing", mc -> ticks >= 10, mc -> {
                check(Framing.isOpen(), "a guest frames the photo too");
                Framing.turn(-30, 6);
                int[] warm = Framing.chip("livinglobby:warm");
                Gfx.click(mc.screen, warm[0], warm[1], 0);
                Gfx.release(mc.screen, warm[0], warm[1], 0);
            }),
            new Step("framed", mc -> ticks >= 10, mc -> {
                shot(mc, "bob_framing");
                int[] b = Framing.shutter();
                Gfx.click(mc.screen, b[0], b[1], 0);
            }),
            new Step("photo taken", mc -> Photo.file() != null && ticks >= 80, mc -> {
                shot(mc, "bob_photo");
                check(Photo.file().isFile(), "Bob's photo is saved (" + Photo.file().getName() + ")");
                check(AlbumScreen.tag != null && Photo.file().getName().startsWith("lobby_" + AlbumScreen.tag + "_"), "with the tag of Alice's world (" + AlbumScreen.tag + ")");
            }),
            new Step("started", DevAutotest::started, mc -> shot(mc, "bob_started")),
            new Step("unmuted after", mc -> chatHas(mc, Component.translatable("livinglobby.unmuted.you").getString()), mc -> {
                check(true, "Bob is told he can talk again");
                mc.player.connection.sendChat("free at last");
            }),
            new Step("said", mc -> ticks >= 40, mc -> write("bob_done.txt", "1")),
            new Step("done", mc -> ticks >= 10, DevAutotest::finish));

    private static final List<Step> CAROL = List.of(
            new Step("title", DevAutotest::atTitle, DevAutotest::quietOptions),
            new Step("connect", mc -> exists("server_up.txt"), mc -> connect(mc, "localhost:" + SERVER_PORT)),
            new Step("lobby", mc -> lobby(mc) && exists("in.txt") && ticks >= 40, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(find(s, "livinglobby.ready") != null && find(s, "livinglobby.start") == null, "a guest on a server gets the ready button");
                check(LobbyScreen.info.note().equals(DevServerAutotest.NOTE), "and the server's note (" + LobbyScreen.info.note() + ")");
                check(s.modeLine() == null, "an operator starts it: no mode's line");
                shot(mc, "carol_waiting");
                write("c_waiting.txt", "1");
            }),
            new Step("op", mc -> exists("op.txt") && find(mc.screen, "livinglobby.start") != null && ticks >= 20, mc -> {
                check(true, "made an operator, she gets the start button");
                shot(mc, "carol_op");
                press(mc.screen, "livinglobby.rules");
            }),
            new Step("note row", mc -> ticks >= 10, mc -> rule(mc, "livinglobby.rules.note")),
            new Step("write", mc -> ticks >= 5, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.noteBox() != null && s.noteBox().getValue().equals(DevServerAutotest.NOTE), "the note's row opens a line with the note in it");
                if (s.noteBox() != null) s.noteBox().setValue("");
                type(mc, DevServerAutotest.HERS + " ");
                s.keyPressed(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0); // the wheel's key: a letter here
                s.charTyped('g', 0);
                s.keyReleased(InputConstants.KEY_G, scan(InputConstants.KEY_G), 0);
                s.keyPressed(InputConstants.KEY_BACKSPACE, 0, 0);
                s.keyReleased(InputConstants.KEY_BACKSPACE, 0, 0);
                s.keyPressed(InputConstants.KEY_BACKSPACE, 0, 0);
                s.keyReleased(InputConstants.KEY_BACKSPACE, 0, 0);
            }),
            new Step("written", mc -> ticks >= 5, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(!s.wheel.isOpen(), "typing a g in the note doesn't open the wheel");
                shot(mc, "carol_note_edit");
                s.keyPressed(InputConstants.KEY_RETURN, 0, 0);
                s.keyReleased(InputConstants.KEY_RETURN, 0, 0);
            }),
            new Step("noted", mc -> LobbyScreen.info.note().equals(DevServerAutotest.HERS) && ticks >= 20, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                check(s.noteBox() == null, "enter keeps the note, and its line goes");
                s.keyPressed(InputConstants.KEY_ESCAPE, 0, 0);
                s.keyReleased(InputConstants.KEY_ESCAPE, 0, 0);
            }),
            new Step("note shown", mc -> ticks >= 10, mc -> {
                check(mc.screen instanceof LobbyScreen, "esc closes the rules, the lobby stays");
                shot(mc, "carol_note");
                write("c_note.txt", "1");
            }),
            new Step("stand in", mc -> exists("stand_in.txt") && LobbyScreen.info.host(mc.player.getUUID()) && find(mc.screen, "livinglobby.start") != null && ticks >= 20, mc -> {
                check(chatHas(mc, Component.translatable("livinglobby.host.passed", mc.player.getGameProfile().getName()).getString()), "no operator in: she's told she hosts the lobby now");
                check(!LobbyScreen.moderator(mc.player), "standing in, not an operator: no kick or mute in the players' list");
                shot(mc, "carol_stand_in");
                write("c_stand_in.txt", "1");
            }),
            new Step("players", mc -> exists("players.txt") && LobbyScreen.info.start().equals("players") && find(mc.screen, "livinglobby.ready") != null && ticks >= 20, mc -> {
                Component line = ((LobbyScreen) mc.screen).modeLine();
                check(line != null && line.getString().contains("1/2"), "not an operator any more, the ready button again; the players' mode: " + (line == null ? "nothing" : line.getString()));
                shot(mc, "carol_players");
                write("c_players.txt", "1");
            }),
            new Step("ready mode", mc -> LobbyScreen.info.start().equals("ready") && ticks >= 20, mc -> {
                Component line = ((LobbyScreen) mc.screen).modeLine();
                check(line != null && line.getString().contains("0/1"), "the ready mode: " + (line == null ? "nothing" : line.getString()));
                shot(mc, "carol_ready_mode");
                write("c_ready_mode.txt", "1");
            }),
            new Step("timer", mc -> LobbyScreen.info.start().equals("timer") && LobbyScreen.startAt > 0 && ticks >= 60, mc -> {
                Component line = ((LobbyScreen) mc.screen).modeLine();
                check(line != null && line.getString().matches(".*0:(0[0-9]|1[0-2]).*"), "the timer, 12 seconds at most: " + (line == null ? "nothing" : line.getString()));
                shot(mc, "carol_timer");
            }),
            new Step("started", DevAutotest::started, mc -> {
                check(true, "the timer starts the game, nobody pressing anything");
                shot(mc, "carol_started");
                write("c_done.txt", "1");
            }),
            new Step("done", mc -> ticks >= 10, DevAutotest::finish));

    // runAutotestCompat: the lobby among other mods (ROADMAP part 10), their jars in run-autotest/compat/mods
    private static @Nullable Vec3 compatPlace; // where the host stood in the lobby
    private static int lobbySeason = -2; // serene seasons' clock in the lobby
    private static @Nullable Object beforeRefresh; // the host's own player before skinrestorer's respawn

    private static final List<Step> COMPAT = List.of(
            new Step("title", DevAutotest::atTitle, DevAutotest::newWorld),
            new Step("create", mc -> mc.screen instanceof CreateWorldScreen && ticks >= 20, mc -> create(mc, "livinglobby-compat")),
            // neo origins' pick opens over the lobby (two layers, origin and class). the random spawn sent the host off as
            // they logged in, and the lobby holds them at their place till the start
            // a frame after it opens: CueLib hides the minimap as it draws one (a tick may come first)
            new Step("origin screen", mc -> mc.player != null && (picker(mc) && journeyMap().contains(mc.screen.getClass().getName()) || ticks >= 400), mc -> {
                check(picker(mc), "neo origins' pick opens over the lobby");
                check(picker(mc) && journeyMap().contains(mc.screen.getClass().getName()), "no journeymap minimap behind it");
                onServer(mc, p -> {
                    CueScene s = Cue.sceneOf(p);
                    String place = s == null ? null : s.placeOf(p);
                    check(place != null, "the host is in the lobby");
                    if (place == null) return;
                    compatPlace = s.placePos(place);
                    check(p.position().distanceTo(compatPlace) < 1, "the random spawn sent them off, but the lobby holds them at their place (" + p.blockPosition().toShortString() + ")");
                });
                observe(mc, "origin screen");
            }),
            new Step("origin shot", mc -> ticks >= 30, mc -> {
                shot(mc, "c1_origin");
                mc.setScreen(null); // as if it had gone: the start waits for the pick all the same
            }),
            new Step("lobby", mc -> lobby(mc) && ticks >= 40, mc -> {
                observe(mc, "lobby");
                check(journeyMap().contains(LobbyScreen.class.getName()), "journeymap draws no minimap behind the lobby's screen");
                check(customSkin(mc), "customskinloader's skin on the host in the lobby (" + Gfx.skin(mc.player) + ")");
                onServer(mc, p -> lobbySeason = season(p));
                shot(mc, "c2_lobby");
                holdStart(mc);
            }),
            new Step("waits for the pick", mc -> LobbyScreen.refusal != null || ticks >= 100, mc -> {
                Gfx.keyUp(mc.screen, InputConstants.KEY_RETURN, 0, 0);
                String why = LobbyScreen.refusal == null ? "" : LobbyScreen.refusal.getString();
                check(why.contains("Dev") && why.contains("origin"), "the start waits for the host's origin, and says so (" + why + ")");
                command(mc, "origin set Dev neoorigins:origin neoorigins:human"); // the first layer of two
            }),
            new Step("waits shot", mc -> ticks >= 10, mc -> {
                shot(mc, "c3_origin_wait"); // the reason under the button
                LobbyScreen.refusal = null; // so the next one shows
            }),
            new Step("one layer", mc -> ticks >= 20, DevAutotest::holdStart),
            new Step("still waits", mc -> LobbyScreen.refusal != null || ticks >= 100, mc -> {
                Gfx.keyUp(mc.screen, InputConstants.KEY_RETURN, 0, 0);
                check(LobbyScreen.refusal != null, "with one layer of two picked, it still waits");
                LobbyScreen.refusal = null;
                command(mc, "origin set Dev neoorigins:class neoorigins:class_warrior");
            }),
            // emotecraft: its key (B) opens its own menu over the lobby, and one of its emotes plays, the skits leaving it be
            new Step("emotecraft key", mc -> lobby(mc) && ticks >= 20, mc -> {
                LobbyScreen s = (LobbyScreen) mc.screen;
                s.keyPressed(InputConstants.KEY_B, scan(InputConstants.KEY_B), 0);
                s.keyReleased(InputConstants.KEY_B, scan(InputConstants.KEY_B), 0);
                check(mc.screen != null && mc.screen.getClass().getSimpleName().equals("FastMenuScreen"), "emotecraft's key opens its menu over the lobby");
                asked = mc.screen;
            }),
            new Step("emotecraft menu", mc -> ticks >= 20, mc -> {
                check(mc.screen != null && journeyMap().contains(mc.screen.getClass().getName()), "no journeymap minimap behind that either"); // from its first frame
                shot(mc, "c4_emotecraft_menu");
                mc.screen.onClose(); // back to its parent, the lobby
                asked = null;
            }),
            new Step("emotecraft emote", mc -> lobby(mc) && ticks >= 5, mc -> check(EmotecraftTest.play(), "one of emotecraft's own emotes plays")),
            new Step("emoting", mc -> ticks >= 30, mc -> {
                onServer(mc, p -> check(EmotecraftTest.playing(p), "emotecraft's server knows it plays"));
                shot(mc, "c5_emotecraft_emote");
            }),
            // skinrestorer: a skin's refresh sends the player a respawn of their own, and the lobby carries on through it
            new Step("skin refresh", mc -> ticks >= 20, mc -> {
                beforeRefresh = mc.player;
                onServer(mc, p -> { // what /skin set does once the skin's in (the command itself would fetch one)
                    try {
                        Class.forName("net.lionarius.skinrestorer.util.PlayerUtils").getMethod("refreshPlayer", ServerPlayer.class).invoke(null, p);
                    } catch (ReflectiveOperationException e) {
                        fail("skinrestorer's refresh: " + e);
                    }
                });
            }),
            new Step("skin refreshed", mc -> ticks >= 60, mc -> {
                check(mc.player != beforeRefresh, "skinrestorer's refresh gave the host a new player of their own");
                check(CueCamera.active() && lobby(mc), "the lobby carries on through it (" + (mc.screen == null ? "no screen" : mc.screen.getClass().getSimpleName()) + ")");
                check(customSkin(mc), "and the skin with it (" + Gfx.skin(mc.player) + ")");
                onServer(mc, p -> check(compatPlace != null && p.position().distanceTo(compatPlace) < 1, "still at their place (" + p.blockPosition().toShortString() + ")"));
                observe(mc, "skin refreshed");
                shot(mc, "c6_skin_refresh");
            }),
            new Step("hold", mc -> ticks >= 5, DevAutotest::holdStart),
            new Step("started", DevAutotest::started, mc -> {
                observe(mc, "started");
                onServer(mc, p -> {
                    check(compatPlace != null && p.position().distanceTo(compatPlace) > 32, "the random spawn takes them where it sent them, at the start (" + p.blockPosition().toShortString() + ")");
                    check(p.getInventory().items.stream().anyMatch(s -> s.is(Items.WOODEN_SWORD)), "starter kit's kit");
                });
            }),
            new Step("after", mc -> ticks >= 100, mc -> {
                onServer(mc, p -> check(lobbySeason == 0 && season(p) > 0, "serene seasons stood still in the lobby and goes on after it (" + lobbySeason + ", " + season(p) + ")"));
                check(!journeyMap().isEmpty() && !journeyMap().contains(LobbyScreen.class.getName()), "journeymap's list is its own again after the lobby (" + journeyMap() + ")");
                observe(mc, "after");
                shot(mc, "c7_after");
            }),
            new Step("done", mc -> ticks >= 10, DevAutotest::finish));

    /** a skin of customskinloader's (run-autotest/compat/CustomSkinLoader/LocalSkin), not the game's default for a dev account */
    private static boolean customSkin(Minecraft mc) { return !Gfx.skin(mc.player).getPath().startsWith("textures/entity/player/"); }

    private static boolean picker(Minecraft mc) { return mc.screen != null && mc.screen.getClass().getSimpleName().equals("OriginSelectionScreen"); }

    /** the screens journeymap draws no minimap behind (CueLib puts each one there while its camera is on), empty without it */
    private static List<?> journeyMap() {
        try {
            java.lang.reflect.Field f = Class.forName("journeymap.client.event.handlers.ScreenEventHandler").getDeclaredField("BLACK_LISTED_SCREENS");
            f.setAccessible(true);
            return (List<?>) f.get(null);
        } catch (ReflectiveOperationException e) {
            return List.of();
        }
    }

    /** serene seasons' clock in this player's world, -1 without it */
    private static int season(ServerPlayer p) {
        try {
            Object state = Class.forName("sereneseasons.api.season.SeasonHelper").getMethod("getSeasonState", net.minecraft.world.level.Level.class).invoke(null, p.level());
            return (int) state.getClass().getMethod("getSeasonCycleTicks").invoke(state);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            return -1;
        }
    }

    /** a command as the server, an operator whatever the world's cheats */
    private static void command(Minecraft mc, String command) {
        LOG.info("[livinglobby autotest] /{}", command);
        onServer(mc, p -> p.level().getServer().getCommands().performPrefixedCommand(p.level().getServer().createCommandSourceStack(), command));
    }

    /** emotecraft's api, in a class of its own: loaded only in the compat run, where emotecraft is */
    private static final class EmotecraftTest {
        /** one of the emotes it comes with (a dance if it has it), as if picked from its menu */
        //? if <1.21 {
        /*static boolean play() { return false; }
        static boolean playing(ServerPlayer p) { return false; }*/
        //?} else {
        static boolean play() {
            var all = io.github.kosmx.emotes.api.events.client.ClientEmoteAPI.clientEmoteList();
            var dance = all.stream().filter(a -> String.valueOf(a.extraData.get("name")).toLowerCase(java.util.Locale.ROOT).contains("kazotsky")).findFirst();
            return !all.isEmpty() && io.github.kosmx.emotes.api.events.client.ClientEmoteAPI.playEmote(dance.orElse(all.iterator().next()));
        }

        static boolean playing(ServerPlayer p) { return io.github.kosmx.emotes.api.events.server.ServerEmoteAPI.getPlayedEmote(p.getUUID()) != null; }        //?}

    }

    /** what the other mods did by now, in the log: the screen, where the host is, their things, skin, the season */
    private static void observe(Minecraft mc, String when) {
        LOG.info("[livinglobby autotest] compat {}: screen {}, skin {}, cue camera {}", when, mc.screen == null ? "none" : mc.screen.getClass().getName(),
                mc.player == null ? "-" : Gfx.skin(mc.player), CueCamera.active());
        onServer(mc, p -> LOG.info("[livinglobby autotest] compat {}: at {} (spawn {}, place {}), lobby {}, season ticks {}, day time {}, things {}", when,
                p.blockPosition().toShortString(), ((ServerLevel) p.level()).getSharedSpawnPos().toShortString(),
                Cue.sceneOf(p) == null || Cue.sceneOf(p).placeOf(p) == null ? "-" : Cue.sceneOf(p).placePos(Cue.sceneOf(p).placeOf(p)), Lobby.on(), season(p), p.level().getDayTime(),
                p.getInventory().items.stream().filter(s -> !s.isEmpty()).map(s -> s.getCount() + " " + s.getItem()).toList()));
    }

    private static final List<Step> CINEMATIC_ALICE = List.of(
            new Step("title", DevAutotest::atTitle, DevAutotest::newWorld),
            new Step("create", mc -> mc.screen instanceof CreateWorldScreen, mc -> create(mc, "livinglobby-cinematic")),
            new Step("lobby", mc -> lobby(mc) && ticks >= 40, mc -> {
                mc.getSingleplayerServer().setUsesAuthentication(false);
                //? if <26.2 {
                check(mc.getSingleplayerServer().publishServer(GameType.SURVIVAL, false, PORT), "open cinematic lan");
                //?} else
                /*check(mc.getSingleplayerServer().publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, PORT), "open cinematic lan");*/
                write("port.txt", String.valueOf(PORT));
            }),
            new Step("two players", mc -> exists("guest-lobby.txt") && ticks >= 30, mc -> {
                check(mc.getSingleplayerServer().getPlayerList().getPlayerCount() == 2, "two real players in the lobby");
                check(!filmActive(), "cinematic waits while lobby is on");
                shot(mc, "cinematic-lobby");
                holdStart(mc);
            }),
            new Step("group film", mc -> filmHeroes() == 2, mc -> {
                check(EVENTS.getOrDefault("Post", 0) > 0, "Start.Post fired");
                recordFilm(mc);
            }),
            new Step("film ended", mc -> !filmActive() && exists("guest-film.txt") && ticks >= 20, DevAutotest::finish));

    private static final List<Step> CINEMATIC_BOB = List.of(
            new Step("title", DevAutotest::atTitle, DevAutotest::quietOptions),
            new Step("connect", mc -> exists("port.txt"), DevAutotest::connect),
            new Step("guest lobby", mc -> lobby(mc) && ticks >= 40, mc -> {
                check(!filmActive(), "guest waits in lobby");
                shot(mc, "cinematic-lobby");
                write("guest-lobby.txt", "1");
            }),
            new Step("guest film", mc -> filmHeroes() == 2, mc -> {
                recordFilm(mc);
                write("guest-film.txt", "1");
            }),
            new Step("guest ended", mc -> !filmActive() && ticks >= 20, DevAutotest::finish));

    private static Object film() {
        try {
            return Class.forName("cinematicarrival.client.FilmManager").getField("film").get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cinematic integration", e);
        }
    }

    private static boolean filmActive() {
        try {
            return (boolean) Class.forName("cinematicarrival.client.FilmManager").getMethod("active").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cinematic integration", e);
        }
    }

    private static int filmHeroes() {
        Object f = film();
        if (f == null) return 0;
        try {
            return ((List<?>) f.getClass().getField("heroes").get(f)).size();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cinematic integration", e);
        }
    }

    private static void recordFilm(Minecraft mc) {
        check(filmHeroes() == 2, "shared cinematic has both players");
        shot(mc, "cinematic-shared");
    }

    private static final List<Step> STEPS = switch (CASE) {
        case "cinematicAlice" -> CINEMATIC_ALICE;
        case "cinematicBob" -> CINEMATIC_BOB;
        case "single" -> SINGLE;
        case "compat" -> COMPAT;
        case "alice" -> ALICE;
        case "bob" -> BOB;
        case "carol" -> CAROL;
        default -> List.of();
    };

    public static void tick() {
        if (step >= STEPS.size()) return;
        if (!listening) {
            listening = true;
            for (var c : List.of(LobbyEvent.Open.class, LobbyEvent.Join.class, LobbyEvent.Leave.class, LobbyEvent.Ready.class, LobbyEvent.Countdown.class,
                    LobbyEvent.Start.Pre.class, LobbyEvent.Start.Post.class, LobbyEvent.PhotoTaken.class, LobbyEvent.UseEmote.class, LobbyEvent.PlaySkit.class)) count(c);
            LobbyEvent.listen(LobbyEvent.UseEmote.class, e -> { if (cancelEmotes) e.setCanceled(true); });
            //? if <1.21 {
            /*Minecraft.getInstance().getSoundManager().addListener((sound, events) -> {*/
            //?} else if <26.4 {
            Minecraft.getInstance().getSoundManager().addListener((sound, events, range) -> {
            //?} else
            /*Minecraft.getInstance().getSoundManager().addListener((sound, events, range, loaded) -> {*/
                Component line = events.getSubtitle();
                if (line != null) SUBTITLES.add(line.getString());
            });
        }
        Minecraft mc = Minecraft.getInstance();
        if (SERVER_CHECKS.get() != 0) return; // a later step mustn't leave the world before its server checks finish
        ticks++;
        if (CASE.startsWith("cinematic") && mc.player != null && filmActive() && ticks % 5 == 0 && ticks < 40)
            shot(mc, "cinematic-transition-" + step + "-" + ticks);
        if (slow) try { Thread.sleep(200); } catch (InterruptedException ignored) {}
        if (mc.player != null) closeStray(mc);
        if (mc.screen instanceof ConfirmScreen c) fail("stopped at a yes/no screen: " + c.getTitle().getString());
        Step s = STEPS.get(step);
        if (s.ready.test(mc)) {
            // on first, then the step: some (making a world, quitting) run the game's ticks inside, and with them this
            step++;
            ticks = 0;
            LOG.info("[livinglobby autotest] {}", s.name);
            s.then.accept(mc);
        } else if (ticks > 20 * 180) {
            fail("stuck at " + s.name);
            finish(mc);
        }
    }

    private static <E extends LobbyEvent> void count(Class<E> type) {
        LobbyEvent.listen(type, e -> EVENTS.merge(type.getSimpleName(), 1, Integer::sum));
    }

    // ---------------------------------------------------------------- what a player does

    private static void newWorld(Minecraft mc) {
        quietOptions(mc);
        //? if <1.21.11 {
        CreateWorldScreen.openFresh(mc, mc.screen);
        //?} else {
        /*Screen back = mc.screen;
        CreateWorldScreen.openFresh(mc, () -> mc.setScreen(back));
        *///?}
    }

    private static void create(Minecraft mc, String name) {
        CreateWorldScreen c = (CreateWorldScreen) mc.screen;
        c.getUiState().setName(name);
        c.getUiState().setSeed(SEED);
        folder = c.getUiState().getTargetFolder();
        press(c, "selectWorld.create");
    }

    private static void connect(Minecraft mc) { connect(mc, "localhost:" + read("port.txt")); }

    private static void connect(Minecraft mc, String at) {
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(at), new ServerData("lan", at, ServerData.Type.OTHER), false, null);
    }

    /** one of the rules' rows, by its label: "Difficulty: Normal" once the panel has drawn it, just the label before */
    private static void rule(Minecraft mc, String label) {
        Button b = ruleRow(mc, label);
        if (b != null) Gfx.press(b);
    }

    /** the rules' panel's row with this label */
    private static @Nullable Button ruleRow(Minecraft mc, String label) {
        for (var w : mc.screen.children())
            if (w instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && (t.getKey().equals(label)
                    || t.getKey().equals("options.generic_value") && t.getArgs().length > 0 && t.getArgs()[0] instanceof Component c
                    && c.getContents() instanceof TranslatableContents l && l.getKey().equals(label))) return b;
        fail("no rule " + label);
        return null;
    }

    /** letters typed into whatever has the keyboard */
    private static void type(Minecraft mc, String text) { for (char c : text.toCharArray()) Gfx.typed(mc.screen, c, 0); }

    private static boolean chatHas(Minecraft mc, String text) {
        return ((ChatComponentAccessor) mc.gui.getChat()).livinglobby$messages().stream().anyMatch(m -> m.content().getString().contains(text));
    }

    /** the mouse over a point of the gui (the real one may be anywhere): the screen draws its hover there */
    private static void hover(Minecraft mc, double x, double y) {
        try {
            for (String f : new String[]{"xpos", "ypos"}) {
                var field = MouseHandler.class.getDeclaredField(f);
                field.setAccessible(true);
                boolean isX = f.equals("xpos");
                field.setDouble(mc.mouseHandler, (isX ? x : y) * (isX ? mc.getWindow().getScreenWidth() / (double) mc.getWindow().getGuiScaledWidth()
                        : mc.getWindow().getScreenHeight() / (double) mc.getWindow().getGuiScaledHeight()));
            }
        } catch (ReflectiveOperationException e) {
            fail("can't move the mouse: " + e);
        }
    }

    /** the mouse a good way to one side of your own head on the screen (dir -1 left, 1 right), at the height of the face, or over whoever stands beside you */
    private static void aside(Minecraft mc, int dir) {
        float[] h = Names.head(mc.player.getId());
        if (h == null) { fail("your head isn't in the picture"); return; }
        float x = Mth.clamp(h[0] + dir * 110, 8, mc.getWindow().getGuiScaledWidth() - 8), y = h[1] + 10;
        while (Names.under(x, y) != null && y > 20) y -= 10; // on someone: the head would look at them instead
        hover(mc, x, y);
    }

    /** the other player in Alice's list */
    private static @Nullable UUID bob(Minecraft mc) {
        for (var p : mc.getConnection().getListedOnlinePlayers())
            if (!p.getProfile().getId().equals(mc.player.getUUID())) return p.getProfile().getId();
        return null;
    }

    /** a click on the host's mute (or kick) by the first guest's row, as the mouse is over it */
    private static void clickGuest(Minecraft mc, boolean mute) {
        if (!(mc.screen instanceof LobbyScreen s) || s.guests.isEmpty()) {
            fail("no guest controls to click");
            return;
        }
        LobbyScreen.Guest g = s.guests.get(0);
        s.mouseClicked((mute ? g.muteX() : g.kickX()) + 4, g.y() + 4, 0);
    }

    /** holds the start button down: focus on it and enter, like from the keyboard */
    /** where laugh is on the wheel */
    private static int laugh() {
        for (int i = 0; i < EmoteWheel.emotes.size(); i++) if (EmoteWheel.emotes.get(i).balloon().equals("laugh")) return i;
        return -1;
    }

    /** the create-world screen's More tab */
    private static void moreTab(Minecraft mc) {
        for (var w : List.copyOf(mc.screen.children())) if (w instanceof TabNavigationBar bar) bar.selectTab(2, false); // a copy: the tab swaps its widgets
    }

    /** the lobby's switch on the create-world screen's More tab (client/CreateWorld) */
    private static @Nullable CycleButton<?> lobbySwitch(Minecraft mc) {
        String name = Component.translatable("livinglobby.create.lobby").getString();
        for (var w : mc.screen.children()) if (w instanceof CycleButton<?> b && b.getMessage().getString().startsWith(name)) return b;
        return null;
    }

    private static void holdStart(Minecraft mc) {
        if (!(mc.screen instanceof LobbyScreen s)) { fail("no lobby to start"); return; }
        Button start = find(s, "livinglobby.start");
        s.setFocused(start != null ? start : find(s, "livinglobby.continue")); // a rest stop's
        s.keyPressed(InputConstants.KEY_RETURN, 0, 0);
    }

    /** with figura in the run's mods folder, the first avatar in its figura/avatars goes on, so the frames show it */
    private static void figura(Minecraft mc) {
        Path avatars = mc.gameDirectory.toPath().resolve("figura/avatars");
        if (!dev.spectronomy.livinglobby.Platform.isLoaded("figura") || !Files.isDirectory(avatars)) return;
        try (var dirs = Files.list(avatars)) {
            Path avatar = dirs.filter(Files::isDirectory).findFirst().orElse(null);
            if (avatar == null) return;
            Class.forName("org.figuramc.figura.avatar.AvatarManager").getMethod("loadLocalAvatar", Path.class).invoke(null, avatar);
            LOG.info("[livinglobby autotest] figura avatar {}", avatar.getFileName());
        } catch (Exception e) {
            fail("figura avatar: " + e);
        }
    }

    /** the lobby is up and has faded in */
    private static boolean lobby(Minecraft mc) { return mc.screen instanceof LobbyScreen s && s.shown() >= 1; }

    private static final String EXAMPLE = "file/livinglobby-example";

    /** the reload's done and its loading screen has faded away (it stays up two seconds after) */
    private static boolean reloaded(Minecraft mc) { return reload != null && reload.isDone() && mc.getOverlay() == null && ticks >= 40; }

    /** the example pack on top of the others, or off again (not saved in the options); the game reloads its resources */
    private static void examplePack(Minecraft mc, boolean on) {
        PackRepository repo = mc.getResourcePackRepository();
        repo.reload();
        List<String> ids = new ArrayList<>(repo.getSelectedIds());
        ids.remove(EXAMPLE);
        if (on) {
            check(repo.getAvailableIds().contains(EXAMPLE), "the example pack is there to turn on (" + repo.getAvailableIds() + ")");
            ids.add(EXAMPLE);
        }
        repo.setSelected(ids);
        reload = mc.reloadResourcePacks();
    }

    /** what one of our sound events plays: the file of one pick of it, "nothing" for none */
    private static String sound(Minecraft mc, String event) {
        WeighedSoundEvents e = mc.getSoundManager().getSoundEvent(LivingLobby.id(event));
        return e == null || e.getWeight() == 0 ? "nothing" : e.getSound(RandomSource.create(1)).getLocation().toString();
    }

    /** a sprite's nine-slice border on the left, 0 for one that stretches */
    private static int border(Minecraft mc, String sprite) {
        //? if <1.21 {
        /*return LegacySprites.border(LivingLobby.id(sprite));*/
        //?} else if <1.21.11 {
        return mc.getGuiSprites().getSpriteScaling(mc.getGuiSprites().getSprite(LivingLobby.id(sprite))) instanceof GuiSpriteScaling.NineSlice n ? n.border().left() : 0;
        //?} else {
        /*var s = mc.getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.GUI).getSprite(LivingLobby.id(sprite));
        return s.contents().getAdditionalMetadata(net.minecraft.client.resources.metadata.gui.GuiMetadataSection.TYPE)
                .orElse(net.minecraft.client.resources.metadata.gui.GuiMetadataSection.DEFAULT).scaling() instanceof GuiSpriteScaling.NineSlice n ? n.border().left() : 0;
        *///?}
    }

    /** the player's own music for the music's steps (a track of the game's, the one that was playing, as "Café tune.ogg"), or none: the test's folder emptied */
    private static void ownMusic(Minecraft mc, boolean put) {
        Path dir = OwnMusic.folder();
        try {
            Files.createDirectories(dir);
            try (var files = Files.list(dir)) {
                for (Path f : files.toList()) if (Files.isRegularFile(f)) Files.delete(f);
            }
            if (!put) return;
            try (InputStream in = mc.getResourceManager().open(track.withPath(p -> "sounds/" + p + ".ogg"))) {
                Files.copy(in, dir.resolve("Café tune.ogg"));
            }
            Files.writeString(dir.resolve("broken.ogg"), "not a sound");
            Files.writeString(dir.resolve("fake.mp3"), "not one either");
        } catch (IOException | RuntimeException e) {
            fail("the player's own music: " + e);
        }
    }

    /** our sound events that play nothing (but for the two balloons quiet on purpose), and the sprites that aren't there */
    private static List<String> missing(Minecraft mc) {
        List<String> events = new ArrayList<>(List.of("ui.click", "ui.start", "photo.shutter", "photo.film", "album.page", "lobby.join", "music.lobby",
                "photo.countdown.1", "photo.countdown.2", "photo.countdown.3"));
        for (int i = 1; i <= 10; i++) events.add("countdown." + i);
        List<String> sprites = new ArrayList<>(List.of("start_glow", "slot", "slot_highlighted", "hand", "hand_highlighted", "panel", "dropdown", "row_highlighted",
                "chat", "chat_line", "chat_input", "name", "name_highlighted", "timer", "music/slider", "music/slider_fill", "music/knob", "polaroid",
                "viewfinder", "rec", "album"));
        for (String kind : List.of("button", "start"))
            for (String state : List.of("", "_highlighted", "_disabled", "_fill", "_fill_front")) sprites.add(kind + state);
        for (String icon : List.of("check", "crown", "speaker", "muted", "next", "note", "cross", "copy", "box", "album", "import")) sprites.add("icon/" + icon);
        for (String b : List.of("exclaim", "question", "heart", "wink", "anger", "dots", "note", "sweat", "gloom", "no", "idea", "yes", "laugh", "star", "rock",
                "paper", "scissors", "sit")) {
            sprites.add("emote/" + b);
            if (!b.equals("dots") && !b.equals("sit")) events.add("emote." + b);
        }
        List<String> out = new ArrayList<>();
        for (String e : events) if (sound(mc, e).equals("nothing")) out.add("sound " + e);
        for (String s : sprites) if (!Theme.has(LivingLobby.id(s))) out.add("sprite " + s);
        return out;
    }

    /** the game is on: the camera is back in the player's eyes and the menu is gone */
    private static boolean started(Minecraft mc) { return !CueCamera.active() && mc.screen == null && mc.player != null && ticks >= 20; }

    private static void press(Screen screen, String key) {
        Button b = find(screen, key);
        if (b != null) Gfx.press(b);
        else fail("no button " + key + " on " + (screen == null ? "no screen" : screen.getClass().getSimpleName()));
    }

    private static Button find(Screen screen, String key) {
        if (screen != null)
            for (var w : screen.children())
                if (w instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals(key)) return b;
        return null;
    }

    // ---------------------------------------------------------------- checks on the server

    private static void onServer(Minecraft mc, Consumer<ServerPlayer> check) {
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        SERVER_CHECKS.incrementAndGet();
        server.execute(() -> {
            try {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null) throw new IllegalStateException("test player left before its server check");
                check.accept(player);
            } catch (RuntimeException | AssertionError e) {
                LOG.error("[livinglobby autotest] server check failed", e);
                check(false, "server check failed: " + e);
            } finally {
                SERVER_CHECKS.decrementAndGet();
            }
        });
    }

    private static void inLobby(ServerPlayer p) {
        check(Lobby.on(), "lobby on");
        check(!Rule.DAYLIGHT.get(p.level().getServer()) && !Rule.WEATHER.get(p.level().getServer())
                && !Rule.MOBS.get(p.level().getServer()), "time, weather and mobs stand still");
        check(Cue.sceneOf(p) != null, "in the lobby scene");
        check(LivingLobbyApi.inLobby(p) && LivingLobbyApi.isHost(p) && LivingLobbyApi.host().orElse(null) == p && LivingLobbyApi.isOn(), "the api knows who's in and who's the host");
        int places = Cue.sceneOf(p) == null ? 0 : Cue.sceneOf(p).def().places().size();
        check(places >= 4, "room for friends (" + places + " places)"); // the test seed spawns in a dark forest: hard ground
        double far = p.position().distanceTo(Vec3.atBottomCenterOf(((ServerLevel) p.level()).getSharedSpawnPos()));
        check(far < 24, "at the spawn (" + Math.round(far) + " blocks off)");
        float health = p.getHealth();
        p.hurt(p.damageSources().generic(), 4);
        check(p.getHealth() == health, "can't get hurt");
    }

    /** mannequins at places 2 to 4, and the lobby's camera and skits on hold while the test poses everyone */
    /** the example data pack, into the closed world's datapacks folder */
    private static void dataPack(Minecraft mc) {
        Path from = mc.gameDirectory.toPath().resolve("livinglobby-example-datapack"), to = mc.gameDirectory.toPath().resolve("saves").resolve(folder).resolve("datapacks").resolve("livinglobby-example");
        try (var files = java.nio.file.Files.walk(from)) {
            for (Path f : (Iterable<Path>) files::iterator) {
                Path t = to.resolve(from.relativize(f).toString());
                if (java.nio.file.Files.isDirectory(f)) java.nio.file.Files.createDirectories(t);
                else java.nio.file.Files.copy(f, t, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (java.io.IOException e) {
            fail("can't put the example data pack in the world: " + e);
        }
    }

    /** what the example data pack brings: its emote, skit and pose, ours it takes out, and its function at the opening */
    private static void dataPackIn(ServerPlayer p) {
        check(LobbyData.emotes().stream().anyMatch(e -> e.id().toString().equals("example:wink")), "a data pack's emote loads");
        check(LobbyData.skits().stream().anyMatch(s -> s.id().toString().equals("example:compliment")), "a data pack's skit loads");
        check(LobbyData.poses().stream().anyMatch(s -> s.id().toString().equals("example:shrug")), "a data pack's pose loads");
        check(LobbyData.skits().stream().noneMatch(s -> s.id().toString().equals("livinglobby:quarrel")), "a data pack takes one of ours out (neoforge:conditions)");
        check(LobbyData.skits().size() >= 15 && LobbyData.emotes().size() >= 11 && LobbyData.poses().size() >= 6, "ours load too (" + LobbyData.skits().size() + " skits, "
                + LobbyData.emotes().size() + " emotes, " + LobbyData.poses().size() + " poses)");
        check(p.level().getServer().getCommandStorage().get(ResourceLocation.fromNamespaceAndPath("example", "lobby"))
                //? if <1.21.11 {
                .getBoolean("opened"),
                //?} else
                /*.getBooleanOr("opened", false),*/
                "#livinglobby:lobby_open runs as the world opens");
    }

    private static void cast(ServerPlayer p) {
        CueScene s = Cue.sceneOf(p);
        if (s == null) { fail("no lobby for the mannequins"); return; }
        List<String> skins = List.of("Notch", "jeb_", "Alex");
        for (int i = 0; i < 3; i++) s.mannequin(String.valueOf(i + 2), skins.get(i));
        Lobby.hold(true);
    }

    /** every gesture there is, four at a time, each facing the camera (turning to someone is the skit's to show) */
    private static final Act.Kind[][] GESTURES = {
            {Act.Kind.POINT, Act.Kind.SURPRISE, Act.Kind.CROSS, Act.Kind.CHEER},
            {Act.Kind.SHRUG, Act.Kind.FACEPALM, Act.Kind.THINK, Act.Kind.CLAP},
            {Act.Kind.WINK, Act.Kind.LAUGH, Act.Kind.SHOO, Act.Kind.SULK},
            {Act.Kind.TALK, Act.Kind.NOD, Act.Kind.SHAKE, Act.Kind.WAVE}};

    private static void gestures(ServerPlayer p, int row) {
        CueScene s = Cue.sceneOf(p);
        for (int i = 0; i < 4; i++) s.act(String.valueOf(i + 1), Act.of(GESTURES[row][i]));
        still(s);
    }

    /** a still camera on all four, from the side of the lobby's own */
    private static void still(CueScene s) {
        Vec3 g = Vec3.ZERO;
        for (int i = 1; i <= 4; i++) g = g.add(s.placePos(String.valueOf(i)).scale(0.25));
        g = g.add(0, 1.1, 0);
        CamPose main = s.cameraPose("main");
        s.show(Shot.still(CamPose.of(main.pos().lerp(g, 0.3).add(0, 0.6, 0), 0, 0).facing(g).withFov(60)), Transition.CUT);
    }

    private static final List<BlockPos> WALL = new ArrayList<>(), GONE = new ArrayList<>(); // the wall, and where it was

    /** a wall of logs, 5 wide and 4 high, halfway between a still camera and the host, in the air only, and nothing else moving */
    private static void wall(ServerPlayer p) {
        CueScene s = Cue.sceneOf(p);
        Lobby.hold(true);
        Vec3 host = s.placePos("1").add(0, 1.1, 0), lens = s.cameraPose("main").pos().lerp(host, 0.35).add(0, 0.6, 0);
        Vec3 mid = lens.lerp(host, 0.5), side = new Vec3(host.z - lens.z, 0, lens.x - host.x).normalize();
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        for (int i = -2; i <= 2; i++)
            for (int j = -2; j <= 1; j++) {
                BlockPos at = BlockPos.containing(mid.add(side.scale(i)).add(0, j, 0));
                if (((ServerLevel) p.level()).getBlockState(at).isAir() && ((ServerLevel) p.level()).setBlockAndUpdate(at, log)) WALL.add(at);
            }
        s.show(Shot.still(CamPose.of(lens, 0, 0).facing(host).withFov(60)), Transition.CUT);
        check(!WALL.isEmpty(), "a wall in the way (" + WALL.size() + " logs)");
    }

    /** with entity culling there: its tracer sees through a see-through log and not a solid one, and draws everyone behind */
    private static void culling(Minecraft mc) {
        Class<?> cullable;
        try {
            cullable = Class.forName("dev.tr7zw.entityculling.access.Cullable");
        } catch (ClassNotFoundException e) {
            LOG.info("[livinglobby autotest] no entity culling here, nothing to look at");
            return;
        }
        try {
            BlockPos through = null, solid = null;
            for (BlockPos at : WALL) if (SeeThrough.hidden(at.getX(), at.getY(), at.getZ())) through = at; else solid = at;
            Object tracer = Class.forName("dev.tr7zw.entityculling.provider.DirectProvider").getConstructor().newInstance();
            Method prepare = tracer.getClass().getMethod("prepareChunk", int.class, int.class, int.class);
            Method opaque = tracer.getClass().getMethod("isOpaqueFullCube", int.class, int.class, int.class);
            prepare.invoke(tracer, 0, 0, 0);
            check(through != null && !(boolean) opaque.invoke(tracer, through.getX(), through.getY(), through.getZ()), "entity culling sees through a see-through log");
            if (solid == null) solid = mc.player.getOnPos(); // the whole wall thinned out: the ground under the host stays solid
            check((boolean) opaque.invoke(tracer, solid.getX(), solid.getY(), solid.getZ()), "and not through a block that stays solid");
            Method isCulled = cullable.getMethod("isCulled");
            int cast = 0, culled = 0;
            for (Entity e : mc.level.entitiesForRendering())
                if (SceneView.act(e.getId()) != null && cullable.isInstance(e)) {
                    cast++;
                    if ((boolean) isCulled.invoke(e)) culled++;
                }
            check(cast > 0 && culled == 0, "entity culling draws everyone behind the wall (" + culled + " of " + cast + " culled)");
        } catch (ReflectiveOperationException e) {
            check(false, "entity culling looked at: " + e);
        }
    }

    private static void unwall(ServerPlayer p) {
        for (BlockPos at : WALL) ((ServerLevel) p.level()).setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        GONE.clear();
        GONE.addAll(WALL);
        WALL.clear();
        Lobby.hold(false);
    }

    private static void outOfLobby(ServerPlayer p) {
        check(!Lobby.on(), "lobby off");
        check(Rule.DAYLIGHT.get(p.level().getServer()) && Rule.WEATHER.get(p.level().getServer())
                && Rule.MOBS.get(p.level().getServer()), "time, weather and mobs back on");
        check(Cue.sceneOf(p) == null, "out of the scene");
        Path file = p.level().getServer().getWorldPath(LevelResource.ROOT).resolve("livinglobby.json");
        check(read(file).replace(" ", "").contains("\"lobby\":false"), "livinglobby.json says the lobby is over");
    }

    private static void check(boolean ok, String what) {
        if (ok) LOG.info("[livinglobby autotest] ok: {}", what);
        else {
            failed = true;
            LOG.error("[livinglobby autotest] FAILED: {}", what);
        }
    }

    // ---------------------------------------------------------------- the rest

    private static void fail(String why) {
        check(false, why);
        finish(Minecraft.getInstance());
    }

    private static void finish(Minecraft mc) {
        step = STEPS.size();
        LOG.info("[livinglobby autotest] {}", failed ? "FAILED" : "all ok");
        mc.stop();
    }

    /** the first launch shows screens before the title (the narrator question); nobody's there to click them */
    private static boolean atTitle(Minecraft mc) {
        if (mc.getOverlay() != null || mc.screen == null) return false;
        if (mc.screen instanceof TitleScreen) return true;
        mc.setScreen(new TitleScreen());
        return false;
    }

    private static Screen stray, asked; // asked: one the test opened itself, and looks at for a while
    private static int strayTicks;

    /** in the world only our own menu, the chat and the game's loading screens belong on top: anything else goes in 5 s */
    private static void closeStray(Minecraft mc) {
        Screen s = mc.screen;
        if (s == null || s == asked || s instanceof CueScreen || s instanceof ChatScreen || s instanceof AlbumScreen) return;
        if (s != stray) { stray = s; strayTicks = 0; }
        if (++strayTicks < 100) return;
        LOG.warn("[livinglobby autotest] closing a screen nobody asked for: {}", s.getClass().getName());
        mc.setScreen(null);
    }

    private static void quietOptions(Minecraft mc) {
        mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0); // the author works alongside
        mc.options.pauseOnLostFocus = false; // two of us side by side, only one has the focus
        mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
        mc.options.joinedFirstServer = true;
        mc.options.onboardAccessibility = false;
        mc.options.skipMultiplayerWarning = true;
        mc.options.save();
    }

    /** a kind of shot every 60 ticks and its frame 50 ticks in, the menu out of the way; true once each has been */
    private static boolean eachShot(Minecraft mc) {
        if (ticks % 60 == 50 && kind > 0) shot(mc, "shot_" + Config.KINDS.get(kind - 1));
        if (ticks % 60 != 0) return false;
        if (kind == Config.KINDS.size()) return true;
        String k = Config.KINDS.get(kind++);
        onServer(mc, p -> check(Lobby.shot(k), "a " + k + " shot"));
        return false;
    }

    /** the mouse over a setting's row in the settings: its description and picture show */
    private static void point(Minecraft mc, String key) {
        int[] at = mc.screen == null ? null : ConfigScreen.row(mc.screen, key);
        if (at == null) fail("no setting " + key + " on the screen");
        else hover(mc, at[0], at[1]);
    }

    /** the picture by the setting the mouse is over is drawn: a frame of it */
    private static void preview(Minecraft mc, String kind, String frame) {
        check(Previews.last.equals(kind), "the settings draw the " + kind + " picture (" + Previews.last + ")");
        shot(mc, frame);
    }

    /** clicks whatever has this text, however deep it sits (yacl's tabs are in a bar of their own) */
    private static void click(Minecraft mc, String key) {
        AbstractWidget w = widget(mc.screen, key);
        if (w == null) fail("nothing says " + key);
        else { // through the screen, like a mouse: a tab's own onClick does nothing, its bar switches tabs
            double x = w.getX() + w.getWidth() / 2.0, y = w.getY() + w.getHeight() / 2.0;
            Gfx.click(mc.screen, x, y, 0);
            Gfx.release(mc.screen, x, y, 0);
        }
    }

    private static @Nullable AbstractWidget widget(ContainerEventHandler parent, String key) {
        for (GuiEventListener c : parent.children()) {
            if (c instanceof AbstractWidget w && w.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals(key)) return w;
            if (c instanceof ContainerEventHandler inner) {
                AbstractWidget widget = widget(inner, key);
                if (widget != null) return widget;
            }
        }
        return null;
    }

    /** the head of the model that draws this player (one for each skin shape, for everyone) */
    //? if <1.21.11 {
    private static ModelPart head(Minecraft mc) { return ((PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(mc.player)).getModel().head; }
    //?} else
    /*private static ModelPart head(Minecraft mc) { return ((net.minecraft.client.renderer.entity.player.AvatarRenderer<?>) mc.getEntityRenderDispatcher().getRenderer(mc.player)).getModel().head; }*/

    /** a key down and up again, on the lobby */
    private static void tap(Screen s, int key) {
        Gfx.key(s, key, scan(key), 0);
        Gfx.keyUp(s, key, scan(key), 0);
    }

    private static boolean isThrowing(int id) {
        Act a = SceneView.act(id);
        return a != null && a.kind() == Act.Kind.THROW;
    }

    /** a picture's red, green and blue on average, 0 to 255, from every eighth pixel each way */
    private static float[] average(File f) {
        float[] sum = new float[3];
        try (InputStream in = Files.newInputStream(f.toPath()); NativeImage img = NativeImage.read(in)) {
            int n = 0;
            for (int y = 0; y < img.getHeight(); y += 8)
                for (int x = 0; x < img.getWidth(); x += 8, n++) {
                    //? if <1.21.11 {
                    int c = img.getPixelRGBA(x, y); // abgr
                    //?} else
                    /*int c = net.minecraft.util.ARGB.toABGR(img.getPixel(x, y));*/
                    sum[0] += c & 255;
                    sum[1] += c >> 8 & 255;
                    sum[2] += c >> 16 & 255;
                }
            for (int i = 0; i < 3; i++) sum[i] /= Math.max(1, n);
        } catch (IOException e) {
            LOG.error("[livinglobby autotest] can't read {}", f, e);
        }
        return sum;
    }

    private static void shot(Minecraft mc, String name) {
        //? if <1.21.11 {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> {});
        //?} else
        /*Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), 1, msg -> {});*/
        LOG.info("[livinglobby autotest] screenshot {}", name);
    }

    private static boolean exists(String name) { return Files.exists(DIR.resolve(name)); }

    private static String read(String name) { return read(DIR.resolve(name)); }

    private static String read(Path p) {
        try { return Files.exists(p) ? Files.readString(p).trim() : ""; } catch (IOException e) { return ""; }
    }

    private static void write(String name, String s) {
        try { Files.writeString(DIR.resolve(name), s); } catch (IOException e) { LOG.error("[livinglobby autotest] can't write {}", name, e); }
    }

    private DevAutotest() {}
}
