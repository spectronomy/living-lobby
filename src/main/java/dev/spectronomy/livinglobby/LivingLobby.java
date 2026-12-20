package dev.spectronomy.livinglobby;

import dev.spectronomy.cuelib.api.CueEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.config.ModConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * a new world starts in a lobby at its spawn (Lobby). the menu over it is client/LobbyScreen, the settings Config, the
 * words between them Messages, and what the data packs add LobbyData. the loader's events come in here (neoforge's
 * bus, fabric api's callbacks) and go to the same places; a muted player's commands are stopped by mixin/CommandsMixin
 */
//? if fabric {
/*public final class LivingLobby implements net.fabricmc.api.ModInitializer {
    @Override
    public void onInitialize() {
        Platform.config(ModConfig.Type.COMMON, Config.COMMON_SPEC);
        //? if <1.21 {
        /^LobbyTrigger.ALL.values().forEach(dev.spectronomy.livinglobby.mixin.CriteriaTriggersAccessor::livinglobby$register);^/
        //?} else
        LobbyTrigger.ALL.forEach((name, t) -> net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.TRIGGER_TYPES, id(name), t));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(Lobby::onStarted);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(s -> Lobby.onStopping());
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((h, sender, s) -> Lobby.onLogin(h.player));
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> Lobby.onLogout(h.player));
        net.fabricmc.fabric.api.message.v1.ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((m, p, params) -> !Lobby.blocksChat(p));
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((d, context, env) -> Lobby.commands(d));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(LivingLobby::tick);
        LobbyData.register();
        common();
    }
*///?} else {
@net.neoforged.fml.common.Mod(LivingLobby.ID)
public final class LivingLobby {
    //? if forge {
    /*public LivingLobby() {
        var mod = net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus();*/
    //?} else
    public LivingLobby(net.neoforged.bus.api.IEventBus mod) {
        Platform.config(ModConfig.Type.COMMON, Config.COMMON_SPEC);
        //? if forge {
        /*LobbyTrigger.ALL.values().forEach(dev.spectronomy.livinglobby.mixin.CriteriaTriggersAccessor::livinglobby$register);
        if (Platform.isClient()) new dev.spectronomy.livinglobby.client.LivingLobbyClient();*/
        //?} else {
        mod.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> e.register(net.minecraft.core.registries.Registries.TRIGGER_TYPE,
                h -> LobbyTrigger.ALL.forEach((name, t) -> h.register(id(name), t)))); // the advancements' criteria (LobbyTrigger)
        //?}
        //? if forge
        /*var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;*/
        //? if neoforge
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> Lobby.onStarted(e.getServer()));
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> Lobby.onStopping());
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) Lobby.onLogin(p); });
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) Lobby.onLogout(p); });
        bus.addListener((net.neoforged.neoforge.event.ServerChatEvent e) -> { if (Lobby.blocksChat(e.getPlayer())) e.setCanceled(true); });
        bus.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) -> Lobby.commands(e.getDispatcher()));
        //? if forge {
        /*bus.addListener((net.minecraftforge.event.TickEvent.ServerTickEvent e) -> {
            if (e.phase == net.minecraftforge.event.TickEvent.Phase.END) tick(e.getServer());
        });*/
        //?} else
        bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> tick(e.getServer()));
        bus.addListener((net.neoforged.neoforge.event.AddReloadListenerEvent e) -> LobbyData.register(e));
        common();
    }
//?}

    public static final String ID = "livinglobby";
    private static final List<Consumer<MinecraftServer>> TICKS = new ArrayList<>();

    private static void common() {
        Lobby.listen();
        CueEvents.onArriving(Lobby::onArriving);
        if (Platform.dev() && "server".equals(System.getProperty("livinglobby.autotest"))) DevServerAutotest.register();
    }

    /** every server tick, after the lobby's own (VoicePlugin, DevServerAutotest) */
    public static void onTick(Consumer<MinecraftServer> listener) { TICKS.add(listener); }

    private static void tick(MinecraftServer server) {
        Lobby.tick();
        for (Consumer<MinecraftServer> l : TICKS) l.accept(server);
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }

    /** this jar's version, as the hello names it (Messages.HELLO) */
    public static String version() { return Platform.version(); }
}
