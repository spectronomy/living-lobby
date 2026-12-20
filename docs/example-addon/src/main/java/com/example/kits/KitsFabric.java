package com.example.kits;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/** the example on fabric: its entrypoints (fabric.mod.json, main and client) */
public final class KitsFabric implements ModInitializer, ClientModInitializer {
    @Override
    public void onInitialize() { Kits.init(); }

    @Override
    public void onInitializeClient() {
        KitsClient.init();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> KitsClient.forget());
    }
}
