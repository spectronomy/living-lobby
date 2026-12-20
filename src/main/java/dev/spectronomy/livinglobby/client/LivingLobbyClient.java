package dev.spectronomy.livinglobby.client;

import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.cuelib.api.client.CueMessages;
import dev.spectronomy.cuelib.api.client.CueScreen;
import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.Messages;
import dev.spectronomy.livinglobby.LivingLobby;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import dev.spectronomy.livinglobby.Platform;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.fml.config.ModConfig;
//? if >=1.21
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/**
 * the client: the lobby menu comes and goes when the server says so and shows what it says (LobbyScreen), the group
 * photo is taken here (Photo) and kept in the world's album (AlbumScreen), the names over heads are the lobby's own
 * (Names) with balloons that pop up by them (Emotes), and what stands in the camera's way goes see-through (SeeThrough).
 * the settings screen is yacl's when it's there (ConfigScreen, with pictures), else neoforge's own (on fabric forge
 * config api port's, which shows it in modmenu). the loader's events come in here and go to the same places
 */
//? if fabric {
/*public final class LivingLobbyClient implements net.fabricmc.api.ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Platform.config(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
        //? if >=1.21
        fuzs.forgeconfigapiport.fabric.api.neoforge.v4.client.ConfigScreenFactoryRegistry.INSTANCE.register(LivingLobby.ID, (id, parent) -> settings(parent));
        registerKey();
        net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(net.minecraft.server.packs.PackType.CLIENT_RESOURCES).registerReloadListener(
                new net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener() {
                    @Override public net.minecraft.resources.ResourceLocation getFabricId() { return LivingLobby.id("theme"); }
                    @Override public void onResourceManagerReload(ResourceManager rm) { reloadPacks(rm); }
                });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(LivingLobbyClient::tick);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> loggedOut());
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.BEFORE_INIT.register((mc, screen, w, h) -> CreateWorld.opening(screen));
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            var buttons = widgets(screen);
            AlbumScreen.addToPause(screen, buttons, buttons::add);
            restButton(screen, buttons, buttons::add);
        });
        levelEvents();
        listen();
    }
*///?} else {
//? if neoforge
@net.neoforged.fml.common.Mod(value = LivingLobby.ID, dist = net.neoforged.api.distmarker.Dist.CLIENT)
public final class LivingLobbyClient {
    //? if forge {
    /*public LivingLobbyClient() {
        var mod = net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus();
        var container = net.minecraftforge.fml.ModLoadingContext.get();*/
    //?} else
    public LivingLobbyClient(net.neoforged.bus.api.IEventBus mod, net.neoforged.fml.ModContainer container) {
        Platform.config(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
        //? if forge {
        /*container.registerExtensionPoint(net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> settings(parent)));*/
        //?} else {
        container.registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                (net.neoforged.neoforge.client.gui.IConfigScreenFactory) (c, parent) -> settings(parent));
        //?}
        mod.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) -> e.register(EmoteWheel.KEY));
        mod.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) -> e.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) LivingLobbyClient::reloadPacks));
        //? if forge
        /*var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;*/
        //? if neoforge
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        //? if forge {
        /*bus.addListener((net.minecraftforge.event.TickEvent.ClientTickEvent e) -> {
            if (e.phase == net.minecraftforge.event.TickEvent.Phase.END) tick(Minecraft.getInstance());
        });*/
        //?} else
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        bus.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> loggedOut());
        bus.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Opening e) -> CreateWorld.opening(e.getNewScreen()));
        bus.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Init.Post e) -> {
            AlbumScreen.addToPause(e.getScreen(), e.getListenersList(), e::addListener);
            restButton(e.getScreen(), e.getListenersList(), e::addListener);
        });
        bus.addListener((net.neoforged.neoforge.client.event.RenderLevelStageEvent e) -> {
            if (e.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
            //? if forge
            /*float pt = e.getPartialTick();*/
            //? if neoforge
            float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            SeeThrough.render(e.getPoseStack(), e.getCamera(), pt);
            Names.capture(e.getModelViewMatrix(), e.getProjectionMatrix(), e.getCamera().getPosition(), pt);
        });
        listen();
    }
//?}

    /** the settings: yacl's screen with pictures when it's there, else neoforge's own (forge config api port's on fabric) */
    static Screen settings(Screen parent) {
        //? if <1.21 {
        /*return Platform.isLoaded(ConfigScreen.YACL) ? ConfigScreen.create(parent) : new LegacySettings(parent);*/
        //?} else {
        if (Platform.isLoaded(ConfigScreen.YACL)) return ConfigScreen.create(parent);
        //? if fabric {
        /*return new ConfigurationScreen(LivingLobby.ID, parent);
        *///?} else {
        return new ConfigurationScreen(net.neoforged.fml.ModList.get().getModContainerById(LivingLobby.ID).orElseThrow(), parent);
        //?}
        //?}
    }

    /** what resource packs change besides sprites and sounds: the theme and the photo's looks, read again with the rest */
    private static void reloadPacks(ResourceManager rm) {
        Theme.reload(rm);
        Seasons.reload(rm);
        Photo.reload(rm);
    }

    private static void tick(Minecraft mc) {
        if (CueCamera.calm() != Config.CALM.get()) CueCamera.calm(Config.CALM.get()); // the setting, as it is now
        if (mc.screen instanceof LobbyScreen s) s.narrate();
        SeeThrough.tick(mc);
        Seasons.tick(mc);
        Photo.tick();
        Framing.tick();
        DevAutotest.tick();
    }

    private static void loggedOut() {
        SeeThrough.disconnected();
        LobbyScreen.reset();
        Names.reset();
        Photo.reset();
        Photo.look("none");
        Framing.reset();
        Rps.close();
        RecapPanel.reset();
        Seasons.reset();
        EmoteWheel.reset();
        AlbumScreen.tag = AlbumScreen.worldName = null;
    }

    /** what the server says (Messages) */
    private static void listen() {
        // the server's hello: ours back, so it can tell whether we can follow its lobby
        CueMessages.on(Messages.HELLO, h -> CueMessages.send(Messages.HELLO, new Messages.Hello(version, protocol)));
        CueMessages.on(Messages.WORLD, LivingLobbyClient::world);
        CueMessages.on(Messages.EMOTES, EmoteWheel::emotes);
        CueMessages.on(Messages.OPEN, o -> { // CueScreen opens it as soon as nothing else is on screen, and again after the settings or the pause menu
            Names.lobby = true;
            resting = o.rest();
            Seasons.pick();
            CueScreen.keep(() -> new LobbyScreen(o.host(), o.rest()));
        });
        CueMessages.on(Messages.STATE, LobbyScreen::state);
        CueMessages.on(Messages.COUNTDOWN, c -> LobbyScreen.countdown(c.ticks()));
        CueMessages.on(Messages.REFUSED, LobbyScreen::refused);
        CueMessages.on(Messages.PHOTO, Photo::begin);
        CueMessages.on(Messages.BALLOON, Emotes::show);
        CueMessages.on(Messages.CHALLENGE, Rps::challenged);
        CueMessages.on(Messages.RECAP, RecapPanel::show);
        CueMessages.on(Messages.VOTES, LobbyScreen::votes);
        CueMessages.on(Messages.STARTED, u -> {
            Emotes.clear();
            Names.reset();
            LobbyScreen.reset();
            Framing.reset();
            Rps.close();
            RecapPanel.reset();
            if (!resting) Seasons.start(); // the adventure begins: the season's fireworks, if it has any
            Photo.look("none");
            CueScreen.keep(null);
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof LobbyScreen) mc.setScreen(null);
            else if (mc.screen instanceof AlbumScreen album && album.parent instanceof LobbyScreen) album.parent = null; // back to the game, not to the lobby
        });
    }

    //? if fabric && <1.21.11 {
    /*private static void registerKey() { net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(EmoteWheel.KEY); }

    private static java.util.List<net.minecraft.client.gui.components.AbstractWidget> widgets(net.minecraft.client.gui.screens.Screen s) { return net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(s); }

    private static void levelEvents() {
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES.register(c -> {
            float pt = c.tickCounter().getGameTimeDeltaPartialTick(false);
            SeeThrough.render(c.matrixStack(), c.camera(), pt);
            Names.capture(c.positionMatrix(), c.projectionMatrix(), c.camera().getPosition(), pt);
        });
    }
    *///?} else if fabric && <26 {
    /*private static void registerKey() { net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(EmoteWheel.KEY); }

    private static java.util.List<net.minecraft.client.gui.components.AbstractWidget> widgets(Screen s) { return net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(s); }

    private static void levelEvents() {
        net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.AFTER_ENTITIES.register(c -> {
            var cam = c.worldState().cameraRenderState;
            Minecraft mc = Minecraft.getInstance();
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            SeeThrough.render(c.matrices(), c.commandQueue(), cam.pos, pt);
            var view = new org.joml.Matrix4f().rotation(new org.joml.Quaternionf(cam.orientation).conjugate());
            Names.capture(view, mc.gameRenderer.getProjectionMatrix(CueCamera.fov(mc.options.fov().get().floatValue(), pt)), cam.pos, pt);
        });
    }
    *///?} else if fabric {
    /*private static void registerKey() { net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(EmoteWheel.KEY); }

    private static java.util.List<net.minecraft.client.gui.components.AbstractWidget> widgets(net.minecraft.client.gui.screens.Screen s) { return net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(s); }

    // 26.x: the world is drawn from what's submitted; the ghosts go in with the rest, translucent (sorted, order-independent)
    private static void levelEvents() {
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS.register(c -> {
            var cam = c.levelState().cameraRenderState;
            float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            SeeThrough.render(c.poseStack(), c.submitNodeCollector(), cam.pos, pt);
            Names.capture(cam.viewRotationMatrix, cam.projectionMatrix, cam.pos, pt);
        });
    }
    *///?}

    /**
     * the pause menu mid-game, for the host (the world's owner, or on a server an operator): a campfire left of "back
     * to game" calls a rest stop round them (Lobby.restStop). the server checks again
     */
    private static void restButton(net.minecraft.client.gui.screens.Screen screen, java.util.List<? extends GuiEventListener> widgets, java.util.function.Consumer<net.minecraft.client.gui.components.AbstractWidget> add) {
        Minecraft mc = Minecraft.getInstance();
        if (!(screen instanceof PauseScreen pause) || !Gfx.pauseMenu(pause) || Names.lobby || mc.player == null
                || !(mc.hasSingleplayerServer() || AlbumScreen.tag != null && LobbyScreen.gamemaster(mc.player))) return; // a server with the mod says its world's tag
        for (GuiEventListener l : widgets) {
            if (l instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("menu.returnToGame")) {
                ItemStack campfire = new ItemStack(Items.CAMPFIRE);
                Button.OnPress press = x -> {
                    mc.setScreen(null); // a world of one's own stands still under the pause menu
                    CueMessages.send(Messages.REST, net.minecraft.util.Unit.INSTANCE);
                };
                //? if <1.21.11 {
                Button rest = new Button(b.getX() - 24, b.getY(), 20, 20, Component.translatable("livinglobby.rest.call"), press, java.util.function.Supplier::get) {
                    @Override
                    public void renderString(GuiGraphics g, Font font, int color) { Gfx.item(g, campfire, getX() + 2, getY() + 2); }
                };
                //?} else {
                /*Button rest = new Button.Plain(b.getX() - 24, b.getY(), 20, 20, Component.translatable("livinglobby.rest.call"), press, java.util.function.Supplier::get) {
                    @Override
                    //? if >=26.4 {
                    protected void extractContents(GuiGraphics g) {
                    //?} else if >=26 {
                    protected void extractContents(GuiGraphics g, int mx, int my, float pt) {
                    //?} else
                    protected void renderContents(GuiGraphics g, int mx, int my, float pt) {
                        extractDefaultSprite(g);
                        Gfx.item(g, campfire, getX() + 2, getY() + 2);
                    }
                };
                *///?}
                rest.setTooltip(Tooltip.create(rest.getMessage()));
                add.accept(rest);
                return;
            }
        }
    }

    private static boolean resting; // the lobby that's open is a rest stop: its end is no start

    /** the version and protocol this client says it has (the autotest tries others, to be turned away) */
    static String version = LivingLobby.version();
    static int protocol = Messages.PROTOCOL;

    /** the tag goes into file names, so nothing odd gets in with it */
    private static void world(Messages.World w) {
        String tag = w.tag().replaceAll("[^A-Za-z0-9]", "");
        AlbumScreen.tag = tag.isEmpty() ? null : tag.substring(0, Math.min(16, tag.length()));
        AlbumScreen.worldName = w.name();
    }
}
