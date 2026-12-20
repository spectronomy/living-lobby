package com.example.kits;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

/** the example on neoforge: its mod class (neoforge.mods.toml) */
@Mod(Kits.ID)
public final class KitsNeoForge {
    public KitsNeoForge(Dist dist) {
        Kits.init();
        if (!dist.isClient()) return;
        KitsClient.init();
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> KitsClient.forget());
    }
}
