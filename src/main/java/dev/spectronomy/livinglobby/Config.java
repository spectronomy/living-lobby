package dev.spectronomy.livinglobby;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;
//? if >=1.21
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * the settings, in the config folder. common (livinglobby-common.toml): how the lobbies this player hosts go, and the
 * host's file decides for everyone in them. client (livinglobby-client.toml): how this player sees any lobby. the config
 * screen (client/ConfigScreen with yacl, else neoforge's own) edits both. the defaults are the mod as it was before them.
 * read where they're used, so a change shows at once (the layout's search: from the next lobby)
 */
public final class Config {
    //? if <1.21
    /*public interface NamedValue { Component getTranslatedName(); }*/

    /** the kinds of shot, as Director names them */
    public static final List<String> KINDS = List.of("overview", "orbit", "drift", "push", "crane", "pass-by", "close-up", "pull-back", "wide");

    /** the longest note (lobby.note, and the host's in the lobby) */
    public static final int NOTE_MAX = 120;

    public static final ModConfigSpec COMMON_SPEC, CLIENT_SPEC;
    // the lobby
    public static final BooleanValue ENABLED, FREEZE, GUEST_PHOTOS, WHEEL, VOICE_GROUP, PASS_HOST, RECAP;
    public static final ModConfigSpec.EnumValue<Votes> VOTES;
    public static final IntValue COUNTDOWN, SEARCH;
    public static final ModConfigSpec.ConfigValue<String> NOTE;
    // the start
    public static final ModConfigSpec.EnumValue<Start> START;
    public static final ModConfigSpec.EnumValue<PhotoPose> PHOTO_POSE;
    public static final IntValue START_PLAYERS, START_TIMER;
    // the camera
    public static final Map<String, BooleanValue> SHOTS = new LinkedHashMap<>();
    public static final IntValue FAR, FOV, PACE;
    public static final BooleanValue FOLLOW, WELCOME;
    // the people
    public static final BooleanValue SKITS, LOOK, SOUNDS, TEAMS;
    public static final IntValue PAUSE_MIN, PAUSE_MAX;
    // the client: names and balloons
    public static final BooleanValue NAMES, LINES, COLORS, BALLOONS;
    public static final IntValue BACKDROP, BALLOON_SIZE;
    public static final DoubleValue BALLOON_TIME;
    // the client: see-through
    public static final BooleanValue SEE_THROUGH, SOFT, HIDE_MOBS;
    public static final IntValue OPACITY, GHOSTS;
    // the client: the menu
    public static final IntValue CHAT_TIME;
    public static final BooleanValue MUSIC, HINT;
    public static final ModConfigSpec.ConfigValue<String> SEASON;
    public static final DoubleValue POLAROID, HOLD;
    // the client: accessibility
    public static final BooleanValue CALM, NARRATE, GAMEPAD;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        push(b, "lobby", "The lobbies you host: your settings decide for everyone in them");
        ENABLED = key(b, "lobby.enabled", "New worlds open in the lobby").define("enabled", true);
        FREEZE = key(b, "lobby.freeze", "Time, weather and mob spawning stand still until the start").define("freeze", true);
        COUNTDOWN = key(b, "lobby.countdown", "Seconds counted down after the host holds start (0: at once)").defineInRange("countdown", 3, 0, 10);
        GUEST_PHOTOS = key(b, "lobby.guestPhotos", "Guests may take group photos too").define("guestPhotos", true);
        PASS_HOST = key(b, "lobby.passHost", "On a server with no operator in the lobby, whoever's been in it longest stands in as its host (all but kicking and muting)").define("passHost", true);
        WHEEL = key(b, "lobby.wheel", "Everyone may show emotes from the wheel").define("wheel", true);
        VOICE_GROUP = key(b, "lobby.voiceGroup", "With Simple Voice Chat: everyone in the lobby not in a group of their own talks in one, heard clearly wherever the camera is").define("voiceGroup", true);
        SEARCH = key(b, "lobby.search", "How far from the spawn the lobby may move for a spot the camera sees clearly, room, sky and a view (blocks)").defineInRange("search", 24, 4, 48);
        VOTES = key(b, "lobby.votes", "Guests vote on the rules and the place: off, the host sees the votes and decides, or what more than half of everyone votes for wins").defineEnum("votes", Votes.ADVICE);
        RECAP = key(b, "lobby.recap", "A rest stop opens with a recap: what everyone did since the last one, and a title for who did the most").define("recap", true);
        NOTE = key(b, "lobby.note", "A note everyone in the lobby sees (the host can change it in the lobby, for that world)").define("note", "", o -> o instanceof String s && s.length() <= NOTE_MAX);
        b.pop();
        push(b, "start", "How the game starts in the lobbies you host (on a server: an operator is the host)");
        START = key(b, "start.mode", "Who starts it: the host, everyone being ready, enough players in, or a timer (the host can always start it sooner)").defineEnum("mode", Start.HOST);
        START_PLAYERS = key(b, "start.players", "How many players in start it, with the players mode").defineInRange("players", 4, 2, 64);
        START_TIMER = key(b, "start.timer", "Seconds from the first player in to the start, with the timer mode").defineInRange("timer", 180, 10, 3600);
        b.pop();
        push(b, "camera", "The camera of the lobbies you host");
        push(b, "camera.shots", "The kinds of shot it may take (with all off: the overview)");
        for (String kind : KINDS) SHOTS.put(kind, key(b, "camera.shots." + kind, "The " + kind + " shot").define(kind, true));
        b.pop();
        FAR = key(b, "camera.far", "The furthest it goes from the group (blocks)").defineInRange("far", 16, 8, 24);
        FOV = key(b, "camera.fov", "Its field of view (degrees)").defineInRange("fov", 60, 40, 90);
        PACE = key(b, "camera.pace", "How long each shot lasts, of the usual (percent)").defineInRange("pace", 100, 50, 200);
        FOLLOW = key(b, "camera.follow", "It turns to whoever plays a skit").define("follow", true);
        WELCOME = key(b, "camera.welcome", "A friend who joins gets a welcome shot").define("welcome", true);
        b.pop();
        push(b, "people", "The people in the lobbies you host");
        SKITS = key(b, "people.skits", "Little skits between them").define("skits", true);
        PAUSE_MIN = key(b, "people.pauseMin", "The shortest pause between two skits (seconds)").defineInRange("pauseMin", 8, 2, 60);
        PAUSE_MAX = key(b, "people.pauseMax", "The longest pause between two skits (seconds)").defineInRange("pauseMax", 21, 2, 60);
        LOOK = key(b, "people.look", "They look about on their own in between").define("look", true);
        SOUNDS = key(b, "people.sounds", "Emotes come with a sound").define("sounds", true);
        TEAMS = key(b, "people.teams", "Teammates (the scoreboard's teams) stand side by side").define("teams", true);
        b.pop();
        COMMON_SPEC = b.build();

        b = new ModConfigSpec.Builder();
        push(b, "names", "The names over heads in the lobby, and the balloons by them");
        NAMES = key(b, "names.show", "The names over heads (none at all when off)").define("show", true);
        LINES = key(b, "names.lines", "A thin line down to the head from a name that had to move up").define("lines", true);
        COLORS = key(b, "names.colors", "Names in a colour each, over heads and in the lobby's chat").define("colors", true);
        BACKDROP = key(b, "names.backdrop", "How dark the backing of a name is (percent)").defineInRange("backdrop", 45, 0, 100);
        BALLOONS = key(b, "names.balloons", "Emote balloons").define("balloons", true);
        BALLOON_SIZE = key(b, "names.balloonSize", "The balloons' size (percent)").defineInRange("balloonSize", 100, 50, 200);
        BALLOON_TIME = key(b, "names.balloonTime", "How long a balloon stays (seconds)").defineInRange("balloonTime", 2.75, 1, 6);
        b.pop();
        push(b, "seeThrough", "What stands between the camera and the people");
        SEE_THROUGH = key(b, "seeThrough.on", "Blocks in the way go see-through").define("on", true);
        OPACITY = key(b, "seeThrough.opacity", "How much of a block right in the way is still drawn (percent)").defineInRange("opacity", 25, 0, 80);
        SOFT = key(b, "seeThrough.soft", "A soft edge: the blocks round it thin out too, less and less").define("soft", true);
        HIDE_MOBS = key(b, "seeThrough.hideMobs", "Mobs in the way aren't drawn").define("hideMobs", true);
        GHOSTS = key(b, "seeThrough.ghosts", "The most blocks thinned out round the way at once (what's right in the way always goes)").defineInRange("ghosts", 320, 0, 1000);
        b.pop();
        push(b, "menu", "The lobby's menu");
        CHAT_TIME = key(b, "menu.chatTime", "How long a line of the chat stays (seconds)").defineInRange("chatTime", 10, 3, 60);
        HINT = key(b, "menu.hint", "The keys' hint under the chat").define("hint", true);
        MUSIC = key(b, "menu.music", "The music's corner: the track, the volume, next").define("music", true);
        SEASON = key(b, "menu.season", "Holidays in the lobby (snow at the new year, and the like): by the date (auto), never (off), or always this one").define("season", "auto", o -> o instanceof String s && s.length() <= 64);
        PHOTO_POSE = key(b, "menu.photoPose", "How everyone is in a photo you frame, to begin with: posing, smiling into the lens, or as they are").defineEnum("photoPose", PhotoPose.POSES);
        POLAROID = key(b, "menu.polaroid", "How long a group photo shows (seconds)").defineInRange("polaroid", 2.6, 1, 10);
        HOLD = key(b, "menu.hold", "How long the host holds the start (seconds)").defineInRange("hold", 1.5, 0.25, 4);
        b.pop();
        push(b, "access", "Accessibility");
        CALM = key(b, "access.calm", "A calm camera: each shot almost still, a slow fade from one to the next").define("calm", false);
        NARRATE = key(b, "access.narrate", "The game's narrator, when it's on, says what happens in the lobby").define("narrate", true);
        GAMEPAD = key(b, "access.gamepad", "A gamepad: Y opens the emote wheel, a stick picks, A takes it, B puts it away").define("gamepad", true);
        b.pop();
        CLIENT_SPEC = b.build();
    }

    /**
     * who starts the game (Lobby.due): the host (on a server, any operator) when they like, or on its own once every
     * guest is ready, once this many players are in, or a while after the first one came in. the host can always
     * start it sooner
     */
    public enum Start implements TranslatableEnum {
        HOST, READY, PLAYERS, TIMER;

        /** its name in messages and the settings: host, ready, players, timer */
        public String key() { return name().toLowerCase(Locale.ROOT); }

        @Override
        public Component getTranslatedName() { return Component.translatable(LivingLobby.ID + ".configuration.start.mode." + key()); }
    }

    /** how everyone is in a group photo (Skits.Mode): posing, smiling into the lens, or as they are, looking about */
    public enum PhotoPose implements TranslatableEnum {
        POSES, SMILE, CANDID;

        public String key() { return name().toLowerCase(Locale.ROOT); }

        @Override
        public Component getTranslatedName() { return Component.translatable(LivingLobby.ID + ".configuration.menu.photoPose." + key()); }
    }

    /** how guests vote on the rules (Lobby.vote): not at all, for the host to see, or the majority of everyone in decides */
    public enum Votes implements TranslatableEnum {
        OFF, ADVICE, MAJORITY;

        public String key() { return name().toLowerCase(Locale.ROOT); }

        @Override
        public Component getTranslatedName() { return Component.translatable(LivingLobby.ID + ".configuration.lobby.votes." + key()); }
    }

    /** the start's countdown, in ticks */
    public static int countdownTicks() { return COUNTDOWN.get() * 20; }

    /** a pause between two skits, in ticks: somewhere from the shortest to the longest, whichever way round they're set */
    public static int pause(java.util.function.IntUnaryOperator random) {
        int a = PAUSE_MIN.get(), b = PAUSE_MAX.get();
        return 20 * Math.min(a, b) + random.applyAsInt(20 * Math.abs(b - a) + 1);
    }

    private static void push(ModConfigSpec.Builder b, String key, String comment) {
        key(b, key, comment).push(key.substring(key.lastIndexOf('.') + 1));
    }

    private static ModConfigSpec.Builder key(ModConfigSpec.Builder b, String key, String comment) {
        return b.comment(comment).translation(LivingLobby.ID + ".configuration." + key);
    }

    private Config() {}
}
