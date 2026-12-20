package dev.spectronomy.livinglobby;

import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/** the few things each loader does its own way (neoforge, fabric). the config is neoforge's on both (forge config api port) */
public final class Platform {
    public static boolean isLoaded(String mod) {
        //? if fabric {
        /*return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(mod);
        *///?} else {
        return net.neoforged.fml.ModList.get().isLoaded(mod);
        //?}
    }

    public static boolean isClient() {
        //? if fabric {
        /*return net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT;
        *///?} else {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
        //?}
    }

    /** a dev run (gradle's), not a player's game */
    public static boolean dev() {
        //? if fabric {
        /*return net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment();
        *///?} else {
        return !net.neoforged.fml.loading.FMLEnvironment.production;
        //?}
    }

    public static String version() {
        //? if fabric {
        /*return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(LivingLobby.ID).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
        *///?} else {
        return net.neoforged.fml.ModList.get().getModContainerById(LivingLobby.ID).map(c -> c.getModInfo().getVersion().toString()).orElse("?");
        //?}
    }

    /** our config file of this type (livinglobby-common.toml, livinglobby-client.toml) */
    public static void config(ModConfig.Type type, ModConfigSpec spec) {
        renamed(type);
        //? if fabric && >=1.21.11 && <26.4 {
        /*fuzs.forgeconfigapiport.fabric.api.v5.ConfigRegistry.INSTANCE.register(LivingLobby.ID, type, spec);
        *///?} elif fabric && <1.21 {
        /*fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry.INSTANCE.register(LivingLobby.ID, type, spec);
        *///?} elif fabric {
        /*fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry.INSTANCE.register(LivingLobby.ID, type, spec);
        *///?} else {
        //? if forge
        /*net.minecraftforge.fml.ModLoadingContext.get().registerConfig(type, spec);*/
        //? if neoforge
        net.neoforged.fml.ModLoadingContext.get().getActiveContainer().registerConfig(type, spec);
        //?}
    }

    /** the mod's old name's settings (staystray-<type>.toml) become ours the first time: they go on as they were */
    private static void renamed(ModConfig.Type type) {
        //? if fabric {
        /*java.nio.file.Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir();
        *///?} else
        java.nio.file.Path dir = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get();
        java.nio.file.Path old = dir.resolve("staystray-" + kind(type) + ".toml"), now = dir.resolve(LivingLobby.ID + "-" + kind(type) + ".toml");
        if (!java.nio.file.Files.isRegularFile(old) || java.nio.file.Files.exists(now)) return;
        try {
            java.nio.file.Files.move(old, now);
        } catch (java.io.IOException e) {
            com.mojang.logging.LogUtils.getLogger().warn("[livinglobby] couldn't take over the old settings {}: {}", old, e.toString());
        }
    }

    /** a config file's kind, its name's end: the host's (common) or each player's (client) */
    private static String kind(ModConfig.Type type) { return type == ModConfig.Type.CLIENT ? "client" : "common"; }

    private Platform() {}

    //? if >=26 {
    /*// mth lost clamp in 26.4 (stonecutter points Mth.clamp here). java's Math.clamp throws when min > max, which a
    // small window makes of a few of ours; mth's didn't
    public static int clamp(int v, int min, int max) { return v < min ? min : Math.min(v, max); }
    public static long clamp(long v, long min, long max) { return v < min ? min : Math.min(v, max); }
    public static float clamp(float v, float min, float max) { return v < min ? min : Math.min(v, max); }
    public static double clamp(double v, double min, double max) { return v < min ? min : Math.min(v, max); }
    *///?}
}
