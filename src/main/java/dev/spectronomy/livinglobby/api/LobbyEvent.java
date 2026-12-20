package dev.spectronomy.livinglobby.api;

import dev.spectronomy.livinglobby.Emote;
import dev.spectronomy.livinglobby.Skit;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * what happens in a lobby, for an addon to hear, on the server thread. on neoforge it's posted on
 * {@code NeoForge.EVENT_BUS}, so listen the usual way there; {@link #listen} does the same on either loader:
 * <pre>{@code
 * LobbyEvent.listen(LobbyEvent.Join.class, e -> e.player().sendSystemMessage(Component.literal("hi")));
 * }</pre>
 * a lobby is a new world's, until its host starts the game; then there's none, and these stop. the players in them
 * are real ones; the mannequins of a test aren't anyone's, so where a mannequin is in it, it's null
 */
public abstract class LobbyEvent
        //? if neoforge
        extends net.neoforged.bus.api.Event
{
    //? if !neoforge
    /*private static final List<Listener<?>> LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();*/

    /** hear this kind of event (and its kinds: {@code Start.class} hears both Pre and Post), from now on */
    public static <E extends LobbyEvent> void listen(Class<E> type, Consumer<E> listener) {
        //? if !neoforge {
        /*LISTENERS.add(new Listener<>(type, listener));
        *///?} else {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(type, listener);
        //?}
    }

    /** the lobby tells everyone who listens, and gets the event back (a denial, a cancel) */
    @ApiStatus.Internal
    public static <E extends LobbyEvent> E post(E e) {
        //? if !neoforge {
        /*for (Listener<?> l : LISTENERS) l.hear(e);
        *///?} else {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(e);
        //?}
        return e;
    }

    //? if !neoforge {
    /*private record Listener<E extends LobbyEvent>(Class<E> type, Consumer<E> listener) {
        void hear(LobbyEvent e) { if (type.isInstance(e)) listener.accept(type.cast(e)); }
    }
    *///?}

    private final MinecraftServer server;

    protected LobbyEvent(MinecraftServer server) { this.server = server; }

    public MinecraftServer server() { return server; }

    /**
     * the world opened with its lobby on: every time it opens, until the start (quitting and coming back opens it
     * again). nobody's in it yet. after the function tag {@code #livinglobby:lobby_open}
     */
    public static final class Open extends LobbyEvent {
        public Open(MinecraftServer server) { super(server); }
    }

    /** someone came into the lobby: at their place, frozen and unhurt, the menu open. after {@code #livinglobby:join} */
    public static final class Join extends LobbyEvent {
        private final ServerPlayer player;

        public Join(MinecraftServer server, ServerPlayer player) {
            super(server);
            this.player = player;
        }

        public ServerPlayer player() { return player; }
    }

    /** someone left the lobby before the start (logged out, or was kicked): the lobby goes on without them */
    public static final class Leave extends LobbyEvent {
        private final ServerPlayer player;

        public Leave(MinecraftServer server, ServerPlayer player) {
            super(server);
            this.player = player;
        }

        public ServerPlayer player() { return player; }
    }

    /** someone says they're ready, or not any more. after {@code #livinglobby:ready} (that one only for ready) */
    public static final class Ready extends LobbyEvent {
        private final ServerPlayer player;
        private final boolean ready;

        public Ready(MinecraftServer server, ServerPlayer player, boolean ready) {
            super(server);
            this.player = player;
            this.ready = ready;
        }

        public ServerPlayer player() { return player; }

        public boolean ready() { return ready; }
    }

    /**
     * the start's countdown began, or was called off. the start's addons were asked first ({@link Start.Pre}): they
     * get asked again as it ends
     */
    public static final class Countdown extends LobbyEvent {
        private final @Nullable ServerPlayer by;
        private final int ticks;

        public Countdown(MinecraftServer server, @Nullable ServerPlayer by, int ticks) {
            super(server);
            this.by = by;
            this.ticks = ticks;
        }

        /** whoever pressed it (the host), null when an addon did ({@link LivingLobbyApi#start()}) or the lobby itself */
        public @Nullable ServerPlayer by() { return by; }

        /** its length in ticks; -1: called off */
        public int ticks() { return ticks; }

        public boolean on() { return ticks >= 0; }
    }

    /** the start: asked ({@link Pre}), then done ({@link Post}) */
    public abstract static class Start extends LobbyEvent {
        private final List<ServerPlayer> players;

        protected Start(MinecraftServer server, List<ServerPlayer> players) {
            super(server);
            this.players = players;
        }

        /** everyone in the lobby */
        public List<ServerPlayer> players() { return players; }

        /**
         * may the game start? asked as the host asks for it (before the countdown) and again as the countdown ends, so
         * whatever changed meanwhile counts too. {@link #deny} it with a reason and it doesn't: the countdown's called
         * off, and whoever asked sees the reason under the start button, like "Alice hasn't picked a kit yet"
         */
        public static final class Pre extends Start {
            private @Nullable Component reason;

            public Pre(MinecraftServer server, List<ServerPlayer> players) { super(server, players); }

            /** not yet, and why (the first reason given is the one shown) */
            public void deny(Component reason) {
                if (this.reason == null) this.reason = reason;
            }

            public boolean denied() { return reason != null; }

            public @Nullable Component reason() { return reason; }
        }

        /**
         * the game has started: everyone's let go, their view back to their own eyes right where they stood, time,
         * weather and mobs going on. after {@code #livinglobby:start}. a starter kit goes here
         */
        public static final class Post extends Start {
            public Post(MinecraftServer server, List<ServerPlayer> players) { super(server, players); }
        }
    }

    /** the group photo's shutter: each client saves the picture now */
    public static final class PhotoTaken extends LobbyEvent {
        private final @Nullable ServerPlayer by;
        private final String look;
        private final List<ServerPlayer> players;

        public PhotoTaken(MinecraftServer server, @Nullable ServerPlayer by, String look, List<ServerPlayer> players) {
            super(server);
            this.by = by;
            this.look = look;
            this.players = players;
        }

        /** who took it; null when an addon did ({@link LivingLobbyApi#takePhoto}) */
        public @Nullable ServerPlayer by() { return by; }

        /** its look: a resource pack's namespace:name (livinglobby:warm, livinglobby:bw, livinglobby:sepia...), or none */
        public String look() { return look; }

        /** everyone in the lobby, in the picture */
        public List<ServerPlayer> players() { return players; }
    }

    /**
     * someone picked an emote from their wheel (or an addon had them, {@link LivingLobbyApi#emote}): it's about to play.
     * cancel it and it doesn't. sitting down and getting up come this way too ({@link Emote#action()})
     */
    public static final class UseEmote extends LobbyEvent
            //? if neoforge
            implements net.neoforged.bus.api.ICancellableEvent
    {
        //? if !neoforge {
        /*private boolean canceled;

        public void setCanceled(boolean canceled) { this.canceled = canceled; }

        public boolean isCanceled() { return canceled; }
        *///?}
        private final ServerPlayer player;
        private final Emote emote;
        private final @Nullable ServerPlayer at;

        public UseEmote(MinecraftServer server, ServerPlayer player, Emote emote, @Nullable ServerPlayer at) {
            super(server);
            this.player = player;
            this.emote = emote;
            this.at = at;
        }

        public ServerPlayer player() { return player; }

        /** the data packs' emote: its id, gesture, balloon, name */
        public Emote emote() { return emote; }

        /** whoever it's for; null: the camera, or a mannequin */
        public @Nullable ServerPlayer at() { return at; }
    }

    /** a skit (the data packs', {@link Skit}) is about to play. cancel it and it doesn't: another comes after a pause */
    public static final class PlaySkit extends LobbyEvent
            //? if neoforge
            implements net.neoforged.bus.api.ICancellableEvent
    {
        //? if !neoforge {
        /*private boolean canceled;

        public void setCanceled(boolean canceled) { this.canceled = canceled; }

        public boolean isCanceled() { return canceled; }
        *///?}
        private final Skit skit;
        private final @Nullable ServerPlayer a, b;

        public PlaySkit(MinecraftServer server, Skit skit, @Nullable ServerPlayer a, @Nullable ServerPlayer b) {
            super(server);
            this.skit = skit;
            this.a = a;
            this.b = b;
        }

        public Skit skit() { return skit; }

        /** who plays a; null: a mannequin */
        public @Nullable ServerPlayer a() { return a; }

        /** who plays b; null: a mannequin, or a skit for one */
        public @Nullable ServerPlayer b() { return b; }
    }
}
