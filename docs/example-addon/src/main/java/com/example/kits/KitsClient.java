package com.example.kits;

import dev.spectronomy.cuelib.api.client.CueMessages;
import dev.spectronomy.livinglobby.api.client.LobbyMenu;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * the client's half of the example: a "Kit" button in the lobby's top row opens a panel with the three kits (a check by
 * yours), and a slot on the emote wheel opens it too. a pick goes up to the server (Kits.PICK)
 */
final class KitsClient {
    private static @Nullable String mine; // the kit picked in this lobby

    static void init() {
        List<LobbyMenu.Row> rows = new ArrayList<>();
        for (String kit : Kits.KITS)
            rows.add(new LobbyMenu.Row(Component.translatable("example_kits.kit." + kit),
                    () -> kit.equals(mine) ? Component.literal("✔") : Component.empty(), // asked every frame
                    () -> pick(kit),
                    Component.translatable("example_kits.kit." + kit + ".info")));
        LobbyMenu.panel(Kits.id("kits"), Component.translatable("example_kits.kits"), rows);
        LobbyMenu.wheel(Kits.id("kits"), Component.translatable("example_kits.kits"), "idea", at -> LobbyMenu.open(Kits.id("kits")));
    }

    /** out of the world: the next one asks again (the loader's entry calls it) */
    static void forget() { mine = null; }

    private static void pick(String kit) {
        mine = kit;
        CueMessages.send(Kits.PICK, kit);
    }
}
