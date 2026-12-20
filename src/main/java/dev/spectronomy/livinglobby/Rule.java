package dev.spectronomy.livinglobby;

import net.minecraft.server.MinecraftServer;
//? if <1.21.11 {
import net.minecraft.world.level.GameRules;
//?} else
/*import net.minecraft.world.level.gamerules.GameRules;*/

/** the game's switches the lobby holds or sets, one way on every version (26.x's rules are typed, and pvp is one of them) */
public enum Rule {
    DAYLIGHT, WEATHER, MOBS, KEEP_INVENTORY, PVP;

    public boolean get(MinecraftServer server) {
        //? if <1.21.11 {
        return this == PVP ? server.isPvpAllowed() : server.getGameRules().getBoolean(key());
        //?} else
        /*return server.getGameRules().get(key());*/
    }

    public void set(MinecraftServer server, boolean on) {
        //? if <1.21.11 {
        if (this == PVP) server.setPvpAllowed(on);
        else server.getGameRules().getRule(key()).set(on, server);
        //?} else
        /*server.getGameRules().set(key(), on, server);*/
    }

    //? if <1.21.11 {
    private GameRules.Key<GameRules.BooleanValue> key() {
        return switch (this) {
            case DAYLIGHT -> GameRules.RULE_DAYLIGHT;
            case WEATHER -> GameRules.RULE_WEATHER_CYCLE;
            case MOBS -> GameRules.RULE_DOMOBSPAWNING;
            case KEEP_INVENTORY -> GameRules.RULE_KEEPINVENTORY;
            case PVP -> throw new IllegalStateException("pvp is the server's own here");
        };
    }
    //?} else {
    /*private net.minecraft.world.level.gamerules.GameRule<Boolean> key() {
        return switch (this) {
            case DAYLIGHT -> GameRules.ADVANCE_TIME;
            case WEATHER -> GameRules.ADVANCE_WEATHER;
            case MOBS -> GameRules.SPAWN_MOBS;
            case KEEP_INVENTORY -> GameRules.KEEP_INVENTORY;
            case PVP -> GameRules.PVP;
        };
    }
    *///?}
}
