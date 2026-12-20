package dev.spectronomy.livinglobby;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.spectronomy.cuelib.api.CueMessage;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
//? if >=1.21 {
import net.minecraft.network.chat.ComponentSerialization;
//?} else
/*import dev.spectronomy.livinglobby.LegacyComponentSerialization;*/
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * the lobby's words between server and client, each with its shape (CueLib's CueMessage: json over cuelib's channel,
 * one that doesn't fit is dropped whole). the server checks everything that comes up: who sent it, and whether
 * they may (Lobby.listen)
 */
public final class Messages {
    /**
     * the protocol: which messages these are. a guest whose protocol isn't the host's is turned away with both versions
     * named (Lobby.hello), so nobody stands in a lobby they can't follow. 1 was the old plain strings, 3 has refused,
     * 4 the hosts, the start's modes and the note, 5 the place, 6 the postcard and the rest stop, 7 no postcard, 8 the
     * recap, the votes and graves, 9 no graves
     */
    public static final int PROTOCOL = 10;

    // ---------------------------------------------------------------- both ways

    /** the mod's version and protocol: the server's as someone logs in to a lobby, and their client's in answer */
    public record Hello(String version, int protocol) {}

    public static final CueMessage<Hello> HELLO = of("hello", RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("version").forGetter(Hello::version),
            Codec.INT.fieldOf("protocol").forGetter(Hello::protocol)).apply(i, Hello::new)));

    // ---------------------------------------------------------------- down, to the clients

    /** on every login to a world that has had a lobby, started or not: its tag (in the names of its photos) and name */
    public record World(String tag, String name) {}

    public static final CueMessage<World> WORLD = of("world", RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("tag").forGetter(World::tag),
            Codec.STRING.fieldOf("name").forGetter(World::name)).apply(i, World::new)));

    /** show the lobby's menu; the host's name (empty on a server: its operators are, LobbyInfo.hosts); rest: a rest stop mid-game */
    public record Open(String host, boolean rest) {}

    public static final CueMessage<Open> OPEN = of("open", RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("host").forGetter(Open::host),
            Codec.BOOL.optionalFieldOf("rest", false).forGetter(Open::rest)).apply(i, Open::new)));

    /** the wheel's emotes, in their order (data packs: LobbyData): on joining, and again after a /reload */
    public static final CueMessage<List<Emote>> EMOTES = of("emotes", Emote.CODEC.listOf().fieldOf("emotes").codec());

    /** what the menus show (LobbyInfo), whole, whenever any of it changes */
    public static final CueMessage<LobbyInfo> STATE = of("state", LobbyInfo.CODEC);

    /** ticks to the start; -1: called off */
    public record Countdown(int ticks) {}

    public static final CueMessage<Countdown> COUNTDOWN = of("countdown", Codec.INT.fieldOf("ticks").xmap(Countdown::new, Countdown::ticks).codec());

    /** to whoever asked to start: an addon says not yet (LobbyEvent.Start.Pre), and why */
    public record Refused(Component reason) {}

    public static final CueMessage<Refused> REFUSED = of("refused", ComponentSerialization.CODEC.fieldOf("reason").xmap(Refused::new, Refused::reason).codec());

    /** a group photo: its click in this many ticks, in this look (namespace:name from the resource packs, or none) */
    public record PhotoAt(int ticks, String look) {}

    public static final CueMessage<PhotoAt> PHOTO = of("photo", RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("ticks").forGetter(PhotoAt::ticks),
            Codec.STRING.fieldOf("look").forGetter(PhotoAt::look)).apply(i, PhotoAt::new)));

    /** a balloon over whoever has this entity id (a player or a mannequin); quiet: without its sound (the host's setting) */
    public record Balloon(int entity, String balloon, boolean quiet) {}

    public static final CueMessage<Balloon> BALLOON = of("balloon", RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("entity").forGetter(Balloon::entity),
            Codec.STRING.fieldOf("balloon").forGetter(Balloon::balloon),
            Codec.BOOL.optionalFieldOf("quiet", false).forGetter(Balloon::quiet)).apply(i, Balloon::new)));

    /** whoever has this entity id challenges you to rock, paper, scissors (their name); no name: that's off */
    public record Challenge(int entity, Optional<String> name) {}

    public static final CueMessage<Challenge> CHALLENGE = of("challenge", RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("entity").forGetter(Challenge::entity),
            Codec.STRING.optionalFieldOf("name").forGetter(Challenge::name)).apply(i, Challenge::new)));

    /** a line of the rest stop's recap: its id (recap.<namespace>.<name> names it) and the item drawn by its numbers */
    public record Line(ResourceLocation id, ResourceLocation icon) {}

    /** one player's part of it: their numbers, a line each, and the lines they have the most of (their awards) */
    public record Card(UUID player, String name, List<Long> values, List<ResourceLocation> awards) {}

    /** what everyone at a rest stop did since the last one (Recap), as it opens */
    public record Recap(List<Line> lines, List<Card> cards) {}

    public static final CueMessage<Recap> RECAP = of("recap", RecordCodecBuilder.create(i -> i.group(
            RecordCodecBuilder.<Line>create(l -> l.group(
                    ResourceLocation.CODEC.fieldOf("id").forGetter(Line::id),
                    ResourceLocation.CODEC.fieldOf("icon").forGetter(Line::icon)).apply(l, Line::new)).listOf().fieldOf("lines").forGetter(Recap::lines),
            RecordCodecBuilder.<Card>create(c -> c.group(
                    UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Card::player),
                    Codec.STRING.fieldOf("name").forGetter(Card::name),
                    Codec.LONG.listOf().fieldOf("values").forGetter(Card::values),
                    ResourceLocation.CODEC.listOf().fieldOf("awards").forGetter(Card::awards)).apply(c, Card::new)).listOf().fieldOf("cards").forGetter(Recap::cards)
    ).apply(i, Recap::new)));

    /** a guest's vote for a rule's value (Vote up); the host sees them all, and with the majority mode the most wins */
    public record Voted(UUID player, String rule, String value) {}

    /** how guests vote (Config.Votes: off, advice or majority) and every vote there is now: as someone joins, and whenever they change */
    public record Votes(String mode, List<Voted> votes) {}

    public static final CueMessage<Votes> VOTES = of("votes", RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("mode").forGetter(Votes::mode),
            RecordCodecBuilder.<Voted>create(v -> v.group(
                    UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Voted::player),
                    Codec.STRING.fieldOf("rule").forGetter(Voted::rule),
                    Codec.STRING.fieldOf("value").forGetter(Voted::value)).apply(v, Voted::new)).listOf().fieldOf("votes").forGetter(Votes::votes)
    ).apply(i, Votes::new)));

    /** the game starts: the menu goes */
    public static final CueMessage<Unit> STARTED = CueMessage.signal(LivingLobby.id("started"));

    // ---------------------------------------------------------------- up, to the server

    /** the host's start held through, or called off */
    public static final CueMessage<Unit> START = CueMessage.signal(LivingLobby.id("start")), CANCEL = CueMessage.signal(LivingLobby.id("cancel"));

    public record Ready(boolean ready) {}

    public static final CueMessage<Ready> READY = of("ready", Codec.BOOL.fieldOf("ready").xmap(Ready::new, Ready::ready).codec());

    /** the host sets a rule: difficulty (peaceful to hard, or hardcore), keep (inventory) or pvp, true or false */
    public record Rule(String rule, String value) {}

    public static final CueMessage<Rule> RULE = of("rule", RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("rule").forGetter(Rule::rule),
            Codec.STRING.fieldOf("value").forGetter(Rule::value)).apply(i, Rule::new)));

    /** the lens as whoever takes the photo framed it (client/Framing) */
    public record Lens(Vec3 pos, float yaw, float pitch, float fov) {}

    private static final Codec<Lens> LENS = RecordCodecBuilder.create(i -> i.group(
            Vec3.CODEC.fieldOf("pos").forGetter(Lens::pos),
            Codec.FLOAT.fieldOf("yaw").forGetter(Lens::yaw),
            Codec.FLOAT.fieldOf("pitch").forGetter(Lens::pitch),
            Codec.FLOAT.fieldOf("fov").forGetter(Lens::fov)).apply(i, Lens::new));

    /** a group photo, in a look; with the lens as they framed it, or the server frames it */
    /** pose: how everyone is in it (Skits.Mode): poses, smile or candid */
    public record TakePhoto(String look, Optional<Lens> lens, String pose) {}

    public static final CueMessage<TakePhoto> TAKE_PHOTO = of("take_photo", RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("look").forGetter(TakePhoto::look),
            LENS.optionalFieldOf("lens").forGetter(TakePhoto::lens),
            Codec.STRING.optionalFieldOf("pose", "poses").forGetter(TakePhoto::pose)).apply(i, TakePhoto::new)));

    /** an emote from the wheel (its id), into the camera, or at whoever has this entity id */
    public record UseEmote(ResourceLocation emote, Optional<Integer> at) {}

    public static final CueMessage<UseEmote> USE_EMOTE = of("use_emote", RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("emote").forGetter(UseEmote::emote),
            Codec.INT.optionalFieldOf("at").forGetter(UseEmote::at)).apply(i, UseEmote::new)));

    /** rock, paper, scissors with whoever has this entity id: a challenge, or the answer to theirs; off: no thanks */
    public record Hand(int entity, String hand) {}

    public static final CueMessage<Hand> HAND = of("hand", RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("entity").forGetter(Hand::entity),
            Codec.STRING.fieldOf("hand").forGetter(Hand::hand)).apply(i, Hand::new)));

    /** the host's say over a guest: kick, mute or unmute */
    public record Moderate(String action, UUID player) {}

    public static final CueMessage<Moderate> MODERATE = of("moderate", RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("action").forGetter(Moderate::action),
            UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Moderate::player)).apply(i, Moderate::new)));

    /** the host calls a rest stop mid-game (the pause menu): everyone gathers round them */
    public static final CueMessage<Unit> REST = CueMessage.signal(LivingLobby.id("rest"));

    /** a guest votes for a rule's value (difficulty, keep, pvp, place: as Rule); the rule's value now takes the vote back */
    public static final CueMessage<Rule> VOTE = of("vote", RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("rule").forGetter(Rule::rule),
            Codec.STRING.fieldOf("value").forGetter(Rule::value)).apply(i, Rule::new)));

    /** the host's note for everyone in the lobby, empty for none */
    public record Note(String text) {}

    public static final CueMessage<Note> NOTE = of("note", Codec.STRING.fieldOf("text").xmap(Note::new, Note::text).codec());

    private static <T> CueMessage<T> of(String name, Codec<T> codec) { return CueMessage.of(LivingLobby.id(name), codec); }

    private Messages() {}
}
