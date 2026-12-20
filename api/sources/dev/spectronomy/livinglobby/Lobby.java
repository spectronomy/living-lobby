package dev.spectronomy.livinglobby;

/** Compile-time declaration for the phase type returned by LivingLobbyApi.phase(). */
public final class Lobby {
    private Lobby() {}

    public enum Phase {
        WAITING, COUNTDOWN, PHOTO, MOVING
    }
}
