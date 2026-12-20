package com.example.kits;

import com.mojang.serialization.Codec;
import dev.spectronomy.cuelib.api.CueEvents;
import dev.spectronomy.cuelib.api.CueMessage;
import dev.spectronomy.livinglobby.api.LobbyEvent;
import dev.spectronomy.livinglobby.api.LivingLobbyApi;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * an example addon for Living Lobby: everyone picks a kit in the lobby (a panel under its own button, or a slot on the
 * emote wheel: KitsClient), the host can't start till they all have ("Alex hasn't picked a kit yet"), and as the game
 * starts each gets theirs. the server's half: the picks, the veto, the kits. the loader's own entry is a class of its
 * own (KitsNeoForge, KitsFabric): everything else here is the same on both
 */
public final class Kits {
    public static final String ID = "example_kits";
    static final List<String> KITS = List.of("explorer", "builder", "farmer");

    /** a client's pick, up to the server: CueLib's message, an id and a codec, nothing to register */
    static final CueMessage<String> PICK = CueMessage.of(id("pick"), Codec.STRING);

    private static final Map<UUID, String> picked = new HashMap<>(); // server thread

    /** the server's half, once at the start (on a client too: it runs the world of one's own) */
    static void init() {
        CueEvents.onMessage(PICK, (player, kit) -> {
            if (KITS.contains(kit) && LivingLobbyApi.inLobby(player)) picked.put(player.getUUID(), kit); // never trust what comes up
        });
        LobbyEvent.listen(LobbyEvent.Open.class, e -> picked.clear()); // a world opens: nobody has picked here yet
        LobbyEvent.listen(LobbyEvent.Leave.class, e -> picked.remove(e.player().getUUID()));
        LobbyEvent.listen(LobbyEvent.Start.Pre.class, Kits::everyonePicked);
        LobbyEvent.listen(LobbyEvent.Start.Post.class, Kits::handOut);
    }

    static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }

    /** not yet: someone has no kit. the host sees the reason under the start button */
    private static void everyonePicked(LobbyEvent.Start.Pre e) {
        for (ServerPlayer p : e.players()) {
            if (picked.containsKey(p.getUUID())) continue;
            e.deny(Component.translatable("example_kits.not_picked", p.getDisplayName()));
            return;
        }
    }

    /** the game starts: each gets their kit (what doesn't fit drops at their feet) */
    private static void handOut(LobbyEvent.Start.Post e) {
        for (ServerPlayer p : e.players()) {
            String kit = picked.remove(p.getUUID());
            if (kit != null) for (ItemStack s : kit(kit)) p.getInventory().placeItemBackInInventory(s);
        }
    }

    private static List<ItemStack> kit(String name) {
        return switch (name) {
            case "explorer" -> List.of(new ItemStack(Items.COMPASS), new ItemStack(Items.SPYGLASS), new ItemStack(Items.MAP));
            case "builder" -> List.of(new ItemStack(Items.OAK_PLANKS, 32), new ItemStack(Items.STONE_AXE), new ItemStack(Items.LADDER, 8));
            default -> List.of(new ItemStack(Items.WHEAT_SEEDS, 16), new ItemStack(Items.STONE_HOE), new ItemStack(Items.BONE_MEAL, 8));
        };
    }
}
