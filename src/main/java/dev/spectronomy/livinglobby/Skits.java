package dev.spectronomy.livinglobby;

import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.api.Act.Kind;
import dev.spectronomy.cuelib.api.Cue;
import dev.spectronomy.cuelib.api.CueScene;
import dev.spectronomy.livinglobby.api.LobbyEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * little scenes between whoever stands in the lobby, so nobody just stands there: a wink and what comes of it, a joke, a
 * quarrel, a hello. one at a time, every so often, each beat a gesture (CueLib's acts) with a balloon over the head
 * (client/Emotes) and a sound, and the camera on them (Director.focus). someone alone passes the time: thinks, shrugs,
 * waves at the camera. the skits are the data packs' (Skit, LobbyData), ours among them. it works on places, so a
 * mannequin plays along too. a player's own pick from their wheel (Emote) cuts in: sitting down on the grass (till
 * they get up), or rock, paper, scissors with someone (Lobby has the hands). server thread
 */
final class Skits {
    /** rock, paper, scissors: the hands, and which beats which (the next one round) */
    static final List<String> HANDS = List.of("rock", "scissors", "paper");
    static final ResourceLocation WELCOME = LivingLobby.id("welcome"); // whoever's nearest and a newcomer: a, b

    /**
     * a moment of a skit: who does what, and the balloon over their head (none: just the gesture; no gesture: just the
     * balloon). a balloon's sound comes with it on each client (emote.<balloon> in sounds.json, the game's own by
     * default: Sounds), so a resource pack can change both
     */
    private record Beat(int at, String who, @Nullable Act act, @Nullable String balloon) {}

    private CueScene scene;
    private Director director;
    private final RandomSource random = RandomSource.create();
    private final List<Beat> beats = new ArrayList<>();
    private final Set<String> busy = new HashSet<>(); // the places in the running skit
    private final Map<String, Integer> own = new HashMap<>(); // places doing what their player picked (Emote), and since when
    private final Map<String, Kind> picked = new HashMap<>(); // the last gesture each place's player picked: their photo pose if it's recent
    private int snapAt = -1; // the photo's click, on the beats' clock
    private static final int POSE_KEPT = 100; // ticks: an emote picked this short a while before a photo is the pose in it
    private final Map<String, Integer> back = new HashMap<>(); // places looking back at whoever's emote was for them, till when
    private final Map<String, Integer> sitting = new HashMap<>(); // places sitting on the grass (Emote.SIT), and who: someone else there stands
    private final Set<String> emotecraft = new HashSet<>(); // places playing an emote of emotecraft's (Emotecraft)
    private static final int LEAD = 20; // the camera gets there first
    private static final int OWN = 50, AGAIN = 16; // ticks: a picked emote, then back to looking about; the least between two
    private int ticks, nextAt = 240, endAt; // the first one once the opening shot has had its moment
    private @Nullable ResourceLocation last;

    Skits(CueScene scene, Director director) {
        this.scene = scene;
        this.director = director;
    }

    /** the lobby moved (Cue.moveAt): the same people at the same places, somewhere else. a skit going on goes on there */
    void moved(CueScene scene, Director director) {
        this.scene = scene;
        this.director = director;
    }

    void tick() {
        beats();
        if (!busy.isEmpty() && ticks >= endAt) {
            for (String p : busy) scene.act(p, idle(p));
            busy.clear();
            nextAt = ticks + Config.pause(random::nextInt); // 8 to 21 seconds (or the host's) of just standing about
        }
        own.entrySet().removeIf(e -> {
            if (ticks < e.getValue() + OWN) return false;
            if (!busy.contains(e.getKey())) scene.act(e.getKey(), idle(e.getKey()));
            return true;
        });
        back.entrySet().removeIf(e -> {
            if (ticks < e.getValue()) return false;
            if (!busy.contains(e.getKey()) && !own.containsKey(e.getKey())) scene.act(e.getKey(), idle(e.getKey()));
            return true;
        });
        if (!sitting.isEmpty()) sitting.entrySet().removeIf(e -> { // whoever sat there left: the next one stands
            if (scene.actorId(e.getKey()) == e.getValue()) return false;
            scene.act(e.getKey(), idle());
            return true;
        });
        if (busy.isEmpty() && ticks >= nextAt) {
            if (Config.SKITS.get()) next();
            else nextAt = ticks + 20; // the host turned them off: a look again in a second
        }
    }

    /** the clock goes on and the beats due play, nothing else (a photo's poses, photo()) */
    void beats() {
        ticks++;
        while (!beats.isEmpty() && beats.get(0).at <= ticks) play(beats.remove(0));
    }

    /**
     * someone picked this on their wheel: a skit they're in gives way, and they do it into the camera, balloon and all;
     * or at whoever they pointed at (to), who looks back at them for a moment when they're free. sitting down stays till
     * they pick it again (or anything else: they get up for it). true when that changed. rock, paper, scissors goes by
     * challenge()
     */
    boolean own(String place, Emote e, @Nullable String to) {
        if (emotecraft.remove(place)) own.remove(place); // ours takes over from emotecraft's (Lobby stopped it)
        Integer since = own.get(place);
        if (e.action() == Emote.Action.RPS || since != null && ticks - since < AGAIN) return false; // a wheel spun like mad: not every pick
        if (busy.contains(place)) {
            cut();
            resume();
        }
        back.remove(place);
        own.put(place, ticks); // then back to looking about, sitting or not (a sit after a sit changes nothing, CueLib)
        boolean sat = sitting.remove(place) != null;
        boolean sit = e.action() == Emote.Action.SIT;
        if (sit && sat) { // up again
            scene.act(place, idle());
            return true;
        }
        if (sit) sitting.put(place, scene.actorId(place));
        Kind kind = sit ? Kind.SIT : e.gesture();
        if (!sit) picked.put(place, kind);
        play(new Beat(ticks, place, to == null ? Act.of(kind).atCamera() : Act.of(kind).toward(scene.actorId(to)), e.balloon()));
        if (to != null && !busy.contains(to) && !own.containsKey(to)) {
            back.put(to, ticks + OWN);
            scene.act(to, look(to).toward(scene.actorId(place)));
        }
        return sat || sit;
    }

    /**
     * whether an emote of emotecraft's plays at this place (Lobby asks emotecraft every tick): as long as it does, it's
     * like their own pick, so a skit they're in gives way, none picks them and they don't look about; a moment after it's
     * over they do again
     */
    void emotecraft(String place, boolean playing) {
        if (!playing) {
            emotecraft.remove(place);
            return;
        }
        if (emotecraft.add(place)) { // it just started
            beats.removeIf(b -> b.who.equals(place)); // a photo's pose included: theirs is emotecraft's now
            if (busy.contains(place)) {
                cut();
                resume();
            }
            back.remove(place);
            scene.act(place, idle(place)); // still: emotecraft moves them
        }
        own.put(place, ticks);
    }

    /** a challenge to rock, paper, scissors (Lobby has the hand): a points at b, and b, if free, looks round at them for as long as they think about it */
    void challenge(String a, String b, int answerIn) {
        if (busy.contains(a) || busy.contains(b)) {
            cut();
            resume();
        }
        back.remove(a);
        own.put(a, ticks);
        sitting.remove(a);
        play(new Beat(ticks, a, Act.of(Kind.POINT).toward(scene.actorId(b)), "exclaim"));
        if (!own.containsKey(b)) {
            back.put(b, ticks + answerIn);
            scene.act(b, look(b).toward(scene.actorId(a)));
        }
    }

    /** b would rather not (b null: never answered): a shake of the head, and a shrugs it off. on the grass, just the balloon */
    void declined(String a, @Nullable String b) {
        if (b != null && !busy.contains(b)) {
            back.remove(b);
            own.put(b, ticks);
            play(new Beat(ticks, b, sitting.containsKey(b) ? null : Act.of(Kind.SHAKE).toward(scene.actorId(a)), "no"));
        }
        if (busy.contains(a)) return;
        own.put(a, ticks + 15);
        beats.add(new Beat(ticks + 15, a, sitting.containsKey(a) ? null : Act.of(Kind.SHRUG).atCamera(), "dots"));
        beats.sort(Comparator.comparingInt(Beat::at));
    }

    /**
     * rock, paper, scissors between a (who asked) and b, their hands picked: up on their feet, three shakes of the fist
     * (CueLib's throw), the hands out, and the winner cheers while the loser sulks; a draw, they both shrug. the camera
     * on the two of them
     */
    void rps(String a, String ha, String b, String hb) {
        cut();
        for (String p : List.of(a, b)) {
            sitting.remove(p);
            own.remove(p);
            back.remove(p);
        }
        focus(a, b, 150);
        beat(0, a, Kind.THROW, b, null);
        beat(0, b, Kind.THROW, a, null);
        show(31, a, ha); // the hand out, its balloon with it
        show(31, b, hb);
        int r = Math.floorMod(HANDS.indexOf(hb) - HANDS.indexOf(ha), 3); // 1: a's beats b's (each beats the next one round), 2: b's beats a's
        if (r == 0) {
            beat(68, a, Kind.SHRUG, b, "question");
            beat(73, b, Kind.SHRUG, a, "question");
        } else {
            String won = r == 1 ? a : b, lost = r == 1 ? b : a;
            beat(68, won, Kind.CHEER, null, "star");
            beat(75, lost, Kind.SULK, won, "gloom");
        }
        end(150);
    }

    /** everyone on the grass gets up: the start is coming */
    void rise() {
        for (String p : sitting.keySet()) scene.act(p, idle());
        sitting.clear();
    }

    /** whether whoever's at this place sits on the grass */
    boolean sitting(@Nullable String place) { return place != null && sitting.containsKey(place); }

    /** someone just came in: whoever is nearest (and standing) waves at them, and they wave back (livinglobby:welcome, a for them, b the newcomer) */
    void welcome(String newcomer) {
        if (!busy.isEmpty()) return;
        List<String> standing = cast();
        standing.removeAll(sitting.keySet());
        standing.removeAll(emotecraft);
        String other = nearest(newcomer, standing);
        if (other != null) LobbyData.skit(WELCOME).ifPresent(s -> play(s, other, newcomer));
    }

    /** whatever plays stops, everyone back to looking about: the start or a photo needs them */
    void stop() {
        cut();
        for (String p : own.keySet()) scene.act(p, idle(p));
        for (String p : back.keySet()) scene.act(p, idle(p));
        own.clear();
        back.clear();
    }

    private void cut() {
        beats.clear();
        for (String p : busy) scene.act(p, idle(p));
        busy.clear();
    }

    /** the next one a little while after a photo or a countdown called off */
    void resume() { nextAt = ticks + 120 + random.nextInt(120); }

    /**
     * a group photo, its click in snap ticks (the photo's clock is beats()): each of them turns to the lens at a moment of
     * their own in the first second, then they go into their poses one after another in the two seconds before it (the
     * data packs' poses, Pose: ours, the host cheers, the others cheer, wave, clap, laugh or point), not all at once out
     * of standing about. whoever sits on the grass smiles up from it as they are
     */
    /** how everyone is in a group photo: posing (the data packs' poses), smiling into the lens, or as they are */
    enum Mode {
        POSES, SMILE, CANDID;

        static Mode of(String s) {
            for (Mode m : values()) if (m.name().equalsIgnoreCase(s)) return m;
            return POSES; // a client from a pack that knows more
        }
    }

    void photo(int snap, Mode mode) {
        stop();
        java.util.Random r = new java.util.Random(random.nextLong());
        List<Kind> host = new ArrayList<>(), guests = new ArrayList<>();
        for (Pose p : LobbyData.poses()) {
            if (p.fits(true)) host.add(p.gesture());
            if (p.fits(false)) guests.add(p.gesture());
        }
        List<String> cast = cast(), order = new ArrayList<>(cast);
        java.util.Collections.shuffle(host, r);
        java.util.Collections.shuffle(guests, r);
        java.util.Collections.shuffle(order, r);
        int n = order.size();
        for (int i = 0; i < n; i++) {
            String p = order.get(i);
            if (emotecraft.contains(p) || mode == Mode.CANDID) continue; // in the photo as they are (emotecraft's emote and all), or looking about
            beats.add(new Beat(ticks + 2 + r.nextInt(18), p, look(p).atCamera(), null));
            List<Kind> poses = p.equals(cast.get(0)) ? host : guests;
            Integer since = own.get(p);
            Kind mine = since != null && ticks - since <= POSE_KEPT ? picked.get(p) : null; // they just picked one: that's their pose
            if (sitting.containsKey(p) || mine == null && (poses.isEmpty() || mode == Mode.SMILE)) continue; // smiling: only a pose of their own
            beats.add(new Beat(ticks + snap - 12 - (n - 1 - i) * 28 / Math.max(1, n - 1), p, Act.of(mine != null ? mine : poses.get(i % poses.size())).atCamera(), null)); // the last one 0.6 s before it
        }
        beats.sort(Comparator.comparingInt(Beat::at));
        snapAt = ticks + snap;
    }

    /**
     * a pick from the wheel while the photo counts down: the player's own pose, into the lens at once and held for the
     * click, instead of the one they'd have had. sitting down isn't a pose (they're already as they are). true: it took
     */
    boolean pose(String place, Emote e) {
        if (snapAt < 0 || ticks > snapAt - 4 || e.action() != Emote.Action.GESTURE || sitting.containsKey(place)) return false;
        emotecraft.remove(place); // ours takes over (Lobby stopped theirs)
        beats.removeIf(b -> b.who.equals(place));
        picked.put(place, e.gesture());
        own.put(place, ticks);
        play(new Beat(ticks, place, Act.of(e.gesture()).atCamera(), e.balloon()));
        return true;
    }

    void relax() {
        snapAt = -1;
        for (String p : cast()) scene.act(p, idle(p));
    }

    /** what someone does between skits: looks about (CueLib's gaze), or just stands facing ahead if the host wants that */
    static Act idle() { return Config.LOOK.get() ? Act.look() : Act.NONE; }

    /** the same at this place: on the grass, they sit on (looking about); in an emote of emotecraft's, they're left to it */
    private Act idle(String place) { return sitting.containsKey(place) ? Act.sit() : emotecraft.contains(place) ? Act.NONE : idle(); }

    /** looking at someone (toward), standing or from the grass */
    private Act look(String place) { return sitting.containsKey(place) ? Act.sit() : Act.look(); }

    /** this skit now, if there's the cast for it (the autotest picks one). false: no such skit, or nobody to play it */
    boolean start(ResourceLocation id) {
        List<String> cast = cast();
        Skit s = LobbyData.skit(id).orElse(null);
        if (s == null || cast.isEmpty() || !busy.isEmpty() || s.cast() == Skit.Cast.PAIR && cast.size() < 2) return false;
        String a = cast.get(0); // the first place, the host's
        return play(s, a, s.cast() == Skit.Cast.PAIR ? nearest(a, cast) : null);
    }

    /** one of the skits at random, by their weights: two people most of the time when there are two (not the same one twice running) */
    private void next() {
        List<String> cast = cast();
        cast.removeAll(own.keySet()); // they're busy with their own
        cast.removeAll(back.keySet()); // or looking back at whoever that was for (a challenge, too)
        cast.removeAll(sitting.keySet()); // and whoever sits on the grass watches
        boolean pair = cast.size() >= 2 && random.nextFloat() < 0.75f;
        Skit s = cast.isEmpty() ? null : pick(pair ? Skit.Cast.PAIR : Skit.Cast.SOLO);
        if (s == null && pair) s = pick(Skit.Cast.SOLO); // a pack took all the pairs out
        if (s == null) { nextAt = ticks + 100; return; }
        String a = cast.get(random.nextInt(cast.size()));
        if (!play(s, a, s.cast() == Skit.Cast.SOLO ? null : random.nextFloat() < 0.7f ? nearest(a, cast) : other(a, cast)))
            nextAt = ticks + Config.pause(random::nextInt); // an addon said not this one: another after a pause
    }

    private @Nullable Skit pick(Skit.Cast cast) {
        List<Skit> pool = new ArrayList<>();
        int total = 0;
        for (Skit s : LobbyData.skits()) if (s.cast() == cast && s.weight() > 0 && !s.id().equals(last)) { pool.add(s); total += s.weight(); }
        if (pool.isEmpty()) return null;
        int r = random.nextInt(total);
        for (Skit s : pool) if ((r -= s.weight()) < 0) return s;
        return pool.get(0);
    }

    // ---------------------------------------------------------------- playing them

    /** a skit, a with b (a solo: b null): its beats from now, the camera on them. false: an addon cancelled it (LobbyEvent.PlaySkit) */
    private boolean play(Skit s, String a, @Nullable String b) {
        if (LobbyEvent.post(new LobbyEvent.PlaySkit(scene.level().getServer(), s, player(a), b == null ? null : player(b))).isCanceled()) return false;
        busy.add(a);
        if (b != null) busy.add(b);
        if (s.focus()) focus(a, b, s.length());
        for (Skit.Beat t : s.beats()) {
            if (t.who() != Skit.Who.OTHERS) {
                beat(t.at(), t.who() == Skit.Who.A ? a : b, t, a, b, t.balloon().orElse(null));
                continue;
            }
            int in = t.at();
            for (String o : cast()) {
                if (o.equals(a) || sitting.containsKey(o) || emotecraft.contains(o)) continue;
                beat(in, o, t, a, b, in == t.at() ? t.balloon().orElse(null) : null); // one balloon is enough
                in += t.stagger();
            }
        }
        end(s.length());
        last = s.id();
        return true;
    }

    /** the player at this place, null for a mannequin */
    private @Nullable ServerPlayer player(String place) {
        for (ServerPlayer p : scene.players()) if (place.equals(scene.placeOf(p))) return p;
        return null;
    }

    /** since when this place does its player's own pick (own), -1: it doesn't */
    int ownSince(String place) { return own.getOrDefault(place, -1); }

    private void beat(int in, String who, Skit.Beat t, String a, @Nullable String b, @Nullable String balloon) {
        Act act = t.gesture().map(Act::of).map(x -> switch (t.toward()) {
            case A -> x.toward(scene.actorId(a));
            case B -> x.toward(b == null ? -1 : scene.actorId(b));
            case CAMERA -> x.atCamera();
            case NOBODY -> x.toward(-1);
        }).orElse(null);
        beats.add(new Beat(ticks + LEAD + in, who, act, balloon));
        beats.sort(Comparator.comparingInt(Beat::at));
        busy.add(who);
    }

    private void beat(int in, String who, Kind kind, @Nullable String toward, @Nullable String balloon) {
        Act act = Act.of(kind).toward(toward == null ? -1 : scene.actorId(toward));
        beats.add(new Beat(ticks + LEAD + in, who, act, balloon));
        beats.sort(Comparator.comparingInt(Beat::at));
        busy.add(who);
    }

    /** a hand of rock, paper, scissors over their head, nothing else */
    private void show(int in, String who, String hand) {
        beats.add(new Beat(ticks + LEAD + in, who, null, hand));
        beats.sort(Comparator.comparingInt(Beat::at));
    }

    private void end(int in) { endAt = ticks + LEAD + in; }

    private void focus(String a, @Nullable String b, int ticks) {
        busy.add(a);
        if (b != null) busy.add(b);
        if (Config.FOLLOW.get()) director.focus(scene.placePos(a), b == null ? null : scene.placePos(b), ticks);
    }

    private void play(Beat b) {
        if (b.act != null) scene.act(b.who, b.act);
        int id = scene.actorId(b.who);
        if (b.balloon == null || id < 0) return; // nobody there any more
        var balloon = new Messages.Balloon(id, b.balloon, !Config.SOUNDS.get()); // the host may have turned the emotes' sounds off
        for (ServerPlayer p : scene.players()) Cue.message(p, Messages.BALLOON, balloon);
    }

    /** the places with someone at them, a player or a mannequin, the host's first */
    private List<String> cast() {
        List<String> cast = new ArrayList<>();
        for (String place : scene.def().places().keySet()) if (scene.actorId(place) >= 0) cast.add(place);
        return cast;
    }

    private @Nullable String nearest(String place, List<String> cast) {
        Vec3 at = scene.placePos(place);
        String best = null;
        double near = Double.MAX_VALUE;
        for (String o : cast) {
            double d = o.equals(place) ? Double.MAX_VALUE : scene.placePos(o).distanceToSqr(at);
            if (d < near) { near = d; best = o; }
        }
        return best;
    }

    private String other(String place, List<String> cast) {
        List<String> rest = new ArrayList<>(cast);
        rest.remove(place);
        return rest.get(random.nextInt(rest.size()));
    }
}
