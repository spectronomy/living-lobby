import java.time.Duration

// the build of one node (stonecutter runs it for each: versions/<node>/gradle.properties). neoforge takes moddevgradle,
// Fabric uses Loom. Each target uses a matching CueLib JAR from dependencies/cuelib by default.
plugins {
    java
    id("dev.kikugie.stonecutter")
}

fun prop(name: String): String? = findProperty(name)?.toString()?.takeIf { it.isNotBlank() }
val loader = prop("loader")!!
val fabric = loader == "fabric"
val forge = loader == "forge"
val modId = "livinglobby"
val mcVersion = prop("mcVersion")!!
// 26.x comes unobfuscated: no mappings, no remapping, and java 25
val obfuscated = stonecutter.eval(mcVersion, "<26")
if (!fabric) apply(plugin = if (forge) "net.neoforged.moddev.legacyforge" else "net.neoforged.moddev")
else apply(plugin = if (obfuscated) "net.fabricmc.fabric-loom-remap" else "net.fabricmc.fabric-loom")
version = "${prop("mod_version")}+$mcVersion-$loader"
group = "dev.spectronomy"
base.archivesName = modId

java.toolchain.languageVersion = JavaLanguageVersion.of(if (stonecutter.eval(mcVersion, "<1.21")) 17 else if (obfuscated) 21 else 25)
java {
    withSourcesJar() // the api's javadoc goes along with its sources, for addons (docs/addons.md)
    withJavadocJar()
}

stonecutter {
    constants {
        put("fabric", fabric)
        put("neoforge", loader == "neoforge")
        put("forge", forge)
    }
    // renames from 1.21.1 (what the sources say) to 26.x, the same ones cuelib makes; what isn't a plain rename sits in
    // //? if branches in the sources
    replacements {
        val old = stonecutter.eval(mcVersion, "<1.21")
        string(old) { replace("ResourceLocation.fromNamespaceAndPath(", "new ResourceLocation(") }
        string(old) { replace("net.neoforged.neoforge.common.ModConfigSpec", "net.minecraftforge.common.ForgeConfigSpec") }
        string(old) { replace("ModConfigSpec", "ForgeConfigSpec") }
        string(old) { replace("net.neoforged.fml.config.ModConfig", "net.minecraftforge.fml.config.ModConfig") }

        string(old) { replace("implements TranslatableEnum", "implements Config.NamedValue") }
        string(old) { replace("Blocks.SHORT_GRASS", "Blocks.GRASS") }
        string(old) { replace("import net.neoforged.fml.config.ModConfig;", "import net.minecraftforge.fml.config.ModConfig;") }
        string(old) { replace("net.minecraft.commands.functions.CommandFunction", "net.minecraft.commands.CommandFunction") }
        string(old) { replace("CommandFunction<CommandSourceStack>", "CommandFunction") }
        string(old) { replace("Util.nonCriticalIoPool()", "Util.backgroundExecutor()") }
        string(old) { replace("net.minecraft.util.StringUtil.filterText(", "net.minecraft.SharedConstants.filterText(") }
        string(old) { replace("JOrbisAudioStream", "OggAudioStream") }
        string(old) { replace("net.minecraft.client.gui.screens.options.OptionsScreen", "net.minecraft.client.gui.screens.OptionsScreen") }
        string(old) { replace("GenericMessageScreen", "GenericDirtMessageScreen") }
        string(old) { replace("p.getSkin()", "p.getSkinLocation()") }
        string(old) { replace("ComponentSerialization.CODEC", "LegacyComponentSerialization.CODEC") }
        string(old) { replace("import net.minecraft.client.sounds.OggAudioStream;", "import com.mojang.blaze3d.audio.OggAudioStream;") }
        string(old) { replace("net.minecraft.client.sounds.JOrbisAudioStream", "com.mojang.blaze3d.audio.OggAudioStream") }
        string(old) { replace("minecraft.disconnect();", "minecraft.clearLevel();") }
        string(old) { replace("minecraft.disconnect(new GenericMessageScreen(Component.translatable(\"menu.savingLevel\")))", "minecraft.clearLevel(new GenericDirtMessageScreen(Component.translatable(\"menu.savingLevel\")))") }
        string(old) { replace("mc.disconnect(new TitleScreen());", "mc.clearLevel(new TitleScreen());") }
        string(old) { replace("server.getWorldData().isAllowCommands()", "server.getWorldData().getAllowCommands()") }
        string(old) { replace("pause.showsPauseMenu()", "pause.showPauseMenu()") }
        string(old) { replace("mc.createWorldOpenFlows().openWorld(folder, () -> {})", "mc.createWorldOpenFlows().loadLevel(new TitleScreen(), folder)") }
        string(old) { replace("Component.literal(name).withColor(LobbyChat.nameColor(name))", "Component.literal(name).withStyle(style -> style.withColor(LobbyChat.nameColor(name)))") }
        string(old) { replace("FireworkExplosion", "LegacyFirework") }
        string(old) { replace("super.mouseScrolled(x, y, scrollX, scrollY)", "super.mouseScrolled(x, y, scrollY)") }
        string(old) { replace("super.renderBackground(g, mx, my, partialTick);", "super.renderBackground(g);") }
        string(old) { replace("c.tickCounter().getGameTimeDeltaPartialTick(false)", "c.tickDelta()") }
        string(old) { replace("c.positionMatrix()", "c.matrixStack().last().pose()") }
        string(old) { replace("new ServerData(\"lan\", at, ServerData.Type.OTHER), false, null", "new ServerData(\"lan\", at, false), false") }
        string(forge) { replace("net.neoforged.fml.", "net.minecraftforge.fml.") }
        string(forge) { replace("net.neoforged.api.distmarker.", "net.minecraftforge.api.distmarker.") }
        string(forge) { replace("net.neoforged.bus.api.", "net.minecraftforge.eventbus.api.") }
        string(forge) { replace("net.neoforged.neoforge.", "net.minecraftforge.") }
        string(forge) { replace("e.getModelViewMatrix()", "e.getPoseStack().last().pose()") }
        val v26 = !obfuscated
        val v12111 = stonecutter.eval(mcVersion, ">=1.21.11")
        val v262 = stonecutter.eval(mcVersion, ">=26.2")
        val v264 = stonecutter.eval(mcVersion, ">=26.4")
        string(v12111) { replace("ResourceLocation.fromNamespaceAndPath(", "Identifier.fromNamespaceAndPath(") }
        string(v12111) { replace("ResourceLocation", "Identifier") }
        string(v12111) { replace("net.minecraft.Util", "net.minecraft.util.Util") }
        string(v264) { replace("Mth.clamp(", "dev.spectronomy.livinglobby.Platform.clamp(") }
        // the gui is "extracted" now
        string(v26) { replace("GuiGraphics", "GuiGraphicsExtractor") }
        string(v26) { replace("g.drawString(", "g.text(") }
        string(v26) { replace("g.drawCenteredString(", "g.centeredText(") }
        // the hud is its own thing (gui.hud), screens belong to the gui
        for (mc in listOf("mc", "minecraft", "Minecraft.getInstance()")) {
            string(v262) { replace("$mc.screen", "$mc.gui.screen()") }
            string(v262) { replace("$mc.setScreen(", "$mc.gui.setScreen(") }
            string(v262) { replace("$mc.gui.getChat()", "$mc.gui.hud.getChat()") }
            string(v262) { replace("$mc.getOverlay()", "$mc.gui.overlay()") }
            string(v262) { replace("$mc.gui.getGuiTicks()", "$mc.gui.hud.getGuiTicks()") }
        }
        // the camera's getters, light coords, the narrator, the level's dirty sections (the extractor's now)
        string(v262) { replace("gameRenderer.getMainCamera()", "gameRenderer.mainCamera()") }
        string(v12111) { replace("camera.getPosition()", "camera.position()") }
        string(v12111) { replace("camera.getLookVector()", "camera.forwardVector()") }
        string(v12111) { replace("camera.getEntity()", "camera.entity()") }

        string(v262) { replace("mc.levelRenderer.setBlocksDirty(", "mc.levelExtractor.setBlocksDirty(") }
        string(v12111) { replace("getNarrator().say(", "getNarrator().saySystemQueued(") }
        // profiles are records, players' servers and levels are asked of the level, op lists take names and ids
        string(v12111) { replace("getGameProfile().getName()", "getGameProfile().name()") }
        string(v12111) { replace("getGameProfile().getId()", "getGameProfile().id()") }
        string(v12111) { replace("getProfile().getId()", "getProfile().id()") }
        string(v12111) { replace("getProfile().getName()", "getProfile().name()") }
        string(v12111) { replace("host != null ? host.getName()", "host != null ? host.name()") }
        string(v12111) { replace(".getSharedSpawnPos()", ".getRespawnData().pos()") }
        for (call in listOf("isOp(p.getGameProfile())", "isSingleplayerOwner(p.getGameProfile())", "op(carol().getGameProfile())", "deop(carol().getGameProfile())"))
            string(v12111) { replace(call, call.replaceFirst("(", "(new net.minecraft.server.players.NameAndId(") + ")") }
        string(v26) { replace("getDifficulty().getKey()", "getDifficulty().getSerializedName()") }
        for (kind in listOf("RUN_COMMAND" to "RunCommand", "OPEN_FILE" to "OpenFile", "COPY_TO_CLIPBOARD" to "CopyToClipboard"))
            string(v12111) { replace("new ClickEvent(ClickEvent.Action.${kind.first}, ", "new ClickEvent.${kind.second}(") }
        string(v12111) { replace("new HoverEvent(HoverEvent.Action.SHOW_TEXT, ", "new HoverEvent.ShowText(") }
        string(v12111) { replace("getSkin().texture()", "getSkin().body().texturePath()") }
        string(v12111) { replace("getInventory().items", "getInventory().getNonEquipmentItems()") }
        string(v12111) { replace("input.forwardImpulse", "input.getMoveVector().y") }
        string(v262) { replace("mc.getToasts()", "mc.gui.toastManager()") }
        string(v26) { replace("LightTexture.sky(", "net.minecraft.util.LightCoordsUtil.sky(") }
        string(v26) { replace(".getDayTime()", ".getDefaultClockTime()") }
        string(v262) { replace("mc.getMainRenderTarget()", "mc.gameRenderer.mainRenderTarget()") }
        string(v262) { replace("EntityType.PLAYER", "net.minecraft.world.entity.EntityTypes.PLAYER") }
        string(v264) { replace("import net.minecraft.commands.SharedSuggestionProvider;", "import net.minecraft.commands.suggestions.SuggestionContext;") }
        string(v264) { replace("SharedSuggestionProvider.", "SuggestionContext.") }
        string(v264) { replace("import com.mojang.brigadier.arguments.StringArgumentType;", "import net.minecraft.commands.arguments.StringArgument;") }
        string(v264) { replace("StringArgumentType.", "StringArgument.") }
        string(v12111) { replace("import net.minecraft.client.resources.PlayerSkin;", "import net.minecraft.world.entity.player.PlayerSkin;") }
        string(v26) { replace("import net.minecraft.client.GuiMessage;", "import net.minecraft.client.multiplayer.chat.GuiMessage;") }
        string(v12111) { replace("import net.minecraft.client.ParticleStatus;", "import net.minecraft.server.level.ParticleStatus;") }
        string(v12111) { replace("getSoundEvent(s.getLocation())", "getSoundEvent(s.getIdentifier())") }
        string(v264) { replace("super.render(g, mx, my, partialTick);", "super.extractRenderState(g);") }
        string(v264) { replace("super.renderBackground(g, mx, my, partialTick);", "super.extractBackground(g);") }
        string(v12111) { replace("super.mouseClicked(x, y, button)", "super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(dev.spectronomy.livinglobby.client.Gfx.button26(button), 0)), false)") }
        string(v12111) { replace("super.mouseReleased(x, y, button)", "super.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(dev.spectronomy.livinglobby.client.Gfx.button26(button), 0)))") }
        string(v12111) { replace("super.mouseDragged(x, y, button, dx, dy)", "super.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(dev.spectronomy.livinglobby.client.Gfx.button26(button), 0)), dx, dy)") }
        for (call in listOf("keyPressed", "keyReleased"))
            string(v12111) { replace("super.$call(key, scan, modifiers)", "super.$call(dev.spectronomy.livinglobby.client.Gfx.keyEvent(key, scan, modifiers))") }
        string(v12111) { replace("super.charTyped(c, modifiers)", "super.charTyped(dev.spectronomy.livinglobby.client.Gfx.characterEvent(c, modifiers))") }
        for (key in listOf("KEY", "keyChat", "keyCommand"))
            string(v12111) { replace("$key.matches(key, scan)", "$key.matches(dev.spectronomy.livinglobby.client.Gfx.keyEvent(key, scan, 0))") }
        string(v12111) { replace("KEY.matchesMouse(button)", "KEY.matchesMouse(new net.minecraft.client.input.MouseButtonEvent(0, 0, new net.minecraft.client.input.MouseButtonInfo(dev.spectronomy.livinglobby.client.Gfx.button26(button), 0)))") }
        string(v26 && !v262) { replace("net.minecraft.util.LightCoordsUtil.getLightCoords(level,", "net.minecraft.client.renderer.LevelRenderer.getLightCoords(level,") }
        string(v12111 && !v262) { replace("mc.getToasts()", "mc.getToastManager()") }
        val only12111 = v12111 && !v26
        string(v12111) { replace("entity.player.PlayerRenderer;", "entity.player.AvatarRenderer;") }
        string(v12111) { replace("((PlayerRenderer)", "((AvatarRenderer)") }
        string(only12111) { replace("server.getGameRules()", "server.overworld().getGameRules()") }
        string(only12111) { replace("mc.level.disconnect();", "mc.level.disconnect(Component.literal(\"autotest\"));") }
        string(only12111) { replace("mc.disconnect(new TitleScreen());", "mc.disconnect(new TitleScreen(), false);") }
        string(only12111) { replace("minecraft.level.disconnect();", "minecraft.level.disconnect(Component.translatable(\"menu.disconnect\"));") }
        string(only12111) { replace("minecraft.disconnect(new GenericMessageScreen(Component.translatable(\"menu.savingLevel\")))", "minecraft.disconnect(new GenericMessageScreen(Component.translatable(\"menu.savingLevel\")), false)") }
        string(only12111) { replace("minecraft.disconnect();", "minecraft.disconnectWithProgressScreen();") }
        string(only12111) { replace("InventoryMenu.BLOCK_ATLAS", "net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS") }
        string(only12111) { replace("net.minecraft.client.renderer.state.gui.GuiTextRenderState", "net.minecraft.client.gui.render.state.GuiTextRenderState") }
        string(v26) { replace("net.minecraft.client.renderer.LightTexture.pack(", "net.minecraft.util.LightCoordsUtil.pack(") }
        string(only12111) { replace("q.getTintIndex()", "q.tintIndex()") }
        string(only12111) { replace("extractDefaultSprite(g);", "renderDefaultSprite(g);") }
        val before263 = v12111 && stonecutter.eval(mcVersion, "<26.3")
        string(before263) { replace("com.mojang.renderpearl.api.buffers.GpuBuffer", "com.mojang.blaze3d.buffers.GpuBuffer") }
        string(before263) { replace("e.keycode()", "e.scancode()") }
        string(v26 && stonecutter.eval(mcVersion, "<26.3")) { replace("new OptionsScreen(this, minecraft.options)", "new OptionsScreen(this, minecraft.options, false)") }
        string(before263) { replace("RenderTypes.entityTranslucentCull(", "RenderTypes.entityTranslucent(") }
        string(v12111) { replace("new WeighedSoundEvents(getLocation(), null)", "new WeighedSoundEvents(getIdentifier(), null)") }
        val before264 = v12111 && !v264
        string(before264) { replace("net.minecraft.client.gui.GuiPipeline.TEXTURED", "net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED") }
        string(v264) { replace(".visit(", ".visitUnbounded(") }
        string(v26) { replace("w.render(g, mx, my, 0);", "w.extractRenderState(g, mx, my, 0);") }
        string(v26) { replace("s.render(g, mx, my);", "s.extractRenderState(g, mx, my);") }
        string(v26 && !v264) { replace("super.render(g, mx, my, partialTick);", "super.extractRenderState(g, mx, my, partialTick);") }
        string(v26 && !v264) { replace("super.renderBackground(g, mx, my, partialTick);", "super.extractBackground(g, mx, my, partialTick);") }
        string(before264) { replace("fuzs.forgeconfigapiport.fabric.api.neoforge.v4.client.ConfigScreenFactoryRegistry", "fuzs.forgeconfigapiport.fabric.api.v5.client.ConfigScreenFactoryRegistry") }
        // forge config api port's 26.x packages; neoforge 26's "common" files are "local" ones now
        string(v264) { replace("import net.neoforged.fml.config.ModConfig;", "import fuzs.forgeconfigapiport.fabric.fml.config.ModConfig;") }
        string(v264) { replace("ModConfig.Type.COMMON", "ModConfig.Type.LOCAL") }
        string(v264) { replace("fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry.INSTANCE.register(LivingLobby.ID, type, spec);",
            "fuzs.forgeconfigapiport.fabric.api.v6.ConfigRegistry.INSTANCE.register(LivingLobby.ID, type, spec, LivingLobby.ID + \"-\" + kind(type) + \".toml\");") }
        string(v264) { replace("fuzs.forgeconfigapiport.fabric.api.neoforge.v4.client.ConfigScreenFactoryRegistry", "fuzs.forgeconfigapiport.fabric.api.v6.client.ConfigScreenFactoryRegistry") }
        string(v264) { replace("import net.neoforged.neoforge.client.gui.ConfigurationScreen;", "import fuzs.forgeconfigapiport.fabric.neoforge.client.gui.ConfigurationScreen;") }
        string(v264) { replace("new ConfigurationScreen(LivingLobby.ID, parent)", "new ConfigurationScreen(net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(LivingLobby.ID).orElseThrow(), parent)") }
    }
}

if (stonecutter.eval(mcVersion, ">=1.21")) sourceSets.main { java.exclude("**/LegacySettings.java", "**/LegacySprites.java", "**/LegacyComponentSerialization.java", "**/LegacyFirework.java", "**/LegacyGhostType.java", "**/LegacyVertices.java", "**/CriteriaTriggersAccessor.java", "**/PauseScreenAccessor.java") }

tasks.processResources {
    inputs.file(rootProject.file("build.gradle.kts"))
    from(rootProject.file("LICENSE"))
    if (!forge) exclude("pack.mcmeta") // these loaders supply current pack metadata; Forge 1.20 needs the file
    val old = stonecutter.eval(mcVersion, "<1.21")
    val props = mapOf("java_compat" to if (old) "JAVA_17" else "JAVA_21",
        "refmap" to if (forge) "\"refmap\": \"livinglobby.refmap.json\"," else "",
        "legacy_mixins" to if (old) ", \"CriteriaTriggersAccessor\"" else "",
        "legacy_client_mixins" to if (old) ", \"PauseScreenAccessor\"" else "")
    inputs.properties(props)
    filesMatching("livinglobby.mixins.json") { expand(props) }
    if (stonecutter.eval(mcVersion, "<26.4")) filesMatching("assets/livinglobby/post_effect/look.json") {
        filter { it.replace("minecraft:core/screentriangle", "minecraft:core/screenquad") }
    }
}
// the javadoc is the api's: what's outside it may change in any version
tasks.javadoc {
    javadocTool = javaToolchains.javadocToolFor { languageVersion = JavaLanguageVersion.of(25) }
    (options as StandardJavadocDocletOptions).encoding = "UTF-8"
    include("dev/spectronomy/livinglobby/api/**")
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
}

fun root(path: String) = rootProject.file(path)
val cuelibDirectory = root(prop("cuelib_dir") ?: "dependencies/cuelib")
val cuelibJar = cuelibDirectory.resolve("cuelib-${prop("cuelib_version")}+$mcVersion-$loader.jar")

repositories {
    mavenCentral()
    maven("https://maven.parchmentmc.org")
    maven("https://maven.isxander.dev/releases") // yacl
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } } // forge config api port
}

dependencies {
    compileOnly(files(root(prop("deps.voicechat_api_file")!!))) // simple voice chat's api: the speaker by a talking name, the lobby's group
    // emotecraft (its menu in the lobby, its emotes left alone by the skits): touched only by classes of its own, when
    // it's there. its api is the same on fabric, but there the lobby leaves it be (not tried: Lobby.EMOTECRAFT)
    compileOnly(files(root(prop("deps.emotecraft_api_file")!!), root(prop("deps.player_animation_api_file")!!)))
}

// nobody sits at the test runs, so a game that hangs gets killed after this and the run fails
tasks.matching { it.name.startsWith("runAutotest") || it.name.startsWith("runJar") || it.name == "runGameTestServer" }.configureEach {
    (this as Task).let { t -> t.timeout = Duration.ofMinutes(10) }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xmaxerrs", "1000")) // a port shows them all at once
}

if (fabric) fabricBuild() else neoforgeBuild()

// the client can stop normally after a failed assertion. a green Gradle run must still mean the checks passed.
tasks.matching { it.name == "runAutotest" || it.name == "runJarAlice" || it.name == "runJarBob" }.configureEach {
    doLast {
        val directory = if (name == "runAutotest") {
            if (fabric) "run-autotest/" + if (mcVersion == "1.21.1") "fabric" else "fabric-$mcVersion"
            else "run-autotest/$mcVersion-$loader"
        } else "run-autotest/${prop("testMinecraft") ?: mcVersion}-$loader-jar-${name.removePrefix("runJar").lowercase()}"
        val log = root("$directory/logs/latest.log").takeIf { it.isFile }?.readText().orEmpty()
        check("[livinglobby autotest] all ok" in log && "[livinglobby autotest] FAILED" !in log) {
            "Living Lobby autotest did not pass: $directory/logs/latest.log"
        }
        check("Couldn't compile pipeline livinglobby:look" !in log && "Failed to load post chain: livinglobby:look" !in log) {
            "Living Lobby photo shader did not compile: $directory/logs/latest.log"
        }
    }
}

// --- neoforge: the runs and tests there always were ---------------------------------------------------------------

fun neoforgeBuild() {
    // the example addon (docs/example-addon), built along and loaded in the single autotest only: the api, used the
    // way an addon uses it. the other runs leave it out (its kits would hold up every start)
    val exampleAddon = exampleAddon("KitsFabric.java")
    exampleAddon.compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    exampleAddon.runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
    // the gametests (gradlew :1.21.1-neoforge:runGameTestServer): the lobby's server side without a client, in a
    // server that runs them and stops
    val gameTest: SourceSet = sourceSets.create("gameTest") {
        java.setSrcDirs(if (forge) emptyList<File>() else listOf(root("src/gameTest/java")))
        resources.setSrcDirs(listOf(root("src/gameTest/resources")))
        compileClasspath += sourceSets.main.get().output
        runtimeClasspath += sourceSets.main.get().output
    }
    sourceSets.main {
        resources.exclude("fabric.mod.json")
        if (forge) java.exclude("**/livinglobby/Emotecraft.java", "**/livinglobby/Origins.java", "**/client/EmotecraftKey.java")
        resources.exclude(if (forge) "META-INF/neoforge.mods.toml" else "META-INF/mods.toml")
    }

    val moddev: net.neoforged.moddevgradle.dsl.ModDevExtension = if (forge)
        extensions.getByType<net.neoforged.moddevgradle.legacyforge.dsl.LegacyForgeExtension>().apply { version = prop("deps.forge")!! }
    else extensions.getByType<net.neoforged.moddevgradle.dsl.NeoForgeExtension>().apply { version = prop("deps.neoforge")!! }
    with(moddev) {
        parchment {
            minecraftVersion = mcVersion
            mappingsVersion = prop("parchment.version")!!
        }
        addModdingDependenciesTo(exampleAddon)
        addModdingDependenciesTo(gameTest)
        mods {
            register(modId) { sourceSet(sourceSets.main.get()); sourceSet(gameTest) }
            register("example_kits") { sourceSet(exampleAddon) }
        }
        runs {
            register("client") {
                client()
                gameDirectory = layout.projectDirectory.dir(root("run").path)
                loadedMods.set(setOf(mods.getByName(modId)))
            }
            // gradlew :1.21.1-neoforge:runAutotest: a fresh world, its lobby, LAN, the held start and the first steps,
            // with screenshots in run-autotest/single/screenshots (client/DevAutotest)
            register("autotest") {
                client()
                gameDirectory = layout.projectDirectory.dir(root("run-autotest/$mcVersion-$loader").path)
                jvmArguments.add("-Dlivinglobby.autotest=single")
                jvmArguments.addAll(autotestLink())
                programArguments.addAll("--width", "1280", "--height", "720")
            }
            // two players over LAN, started side by side (two gradle calls): Alice makes the world and opens it, Bob joins
            for (who in listOf("Alice", "Bob")) register("autotest$who") {
                client()
                gameDirectory = layout.projectDirectory.dir(root("run-autotest/${who.lowercase()}").path)
                jvmArguments.addAll("-Dlivinglobby.autotest=${who.lowercase()}", "-Dlivinglobby.autotest.dir=" + root("run-autotest/lan").path)
                programArguments.addAll("--username", who, "--width", "960", "--height", "540")
                loadedMods.set(setOf(mods.getByName(modId)))
            }
            // a dedicated server and a guest, side by side (two gradle calls): the server makes a new world in its
            // lobby, Carol joins it (DevServerAutotest, client/DevAutotest). in development the server takes the eula as agreed
            register("autotestServer") {
                server()
                gameDirectory = layout.projectDirectory.dir(root("run-autotest/server").path)
                jvmArguments.addAll("-Dlivinglobby.autotest=server", "-Dlivinglobby.autotest.dir=" + root("run-autotest/dedicated").path)
                programArguments.add("--nogui")
                loadedMods.set(setOf(mods.getByName(modId)))
            }
            // the lobby among other mods (ROADMAP part 10): the jars in run-autotest/compat/mods, from Modrinth
            register("autotestCompat") {
                client()
                gameDirectory = layout.projectDirectory.dir(root("run-autotest/compat").path)
                jvmArguments.add("-Dlivinglobby.autotest=compat")
                programArguments.addAll("--width", "1280", "--height", "720")
                loadedMods.set(setOf(mods.getByName(modId)))
            }
            register("gameTestServer") {
                type = "gameTestServer"
                gameDirectory = layout.projectDirectory.dir(root("run-gametest").path)
                systemProperty("neoforge.enabledGameTestNamespaces", modId)
                loadedMods.set(setOf(mods.getByName(modId)))
            }
            register("autotestCarol") {
                client()
                gameDirectory = layout.projectDirectory.dir(root("run-autotest/carol").path)
                jvmArguments.addAll("-Dlivinglobby.autotest=carol", "-Dlivinglobby.autotest.dir=" + root("run-autotest/dedicated").path)
                programArguments.addAll("--username", "Carol", "--width", "960", "--height", "540")
                loadedMods.set(setOf(mods.getByName(modId)))
            }
        }
    }

    if (forge) repositories { flatDir { dirs(cuelibJar.parentFile) } }
    dependencies {
        if (forge) "modImplementation"("dev.spectronomy:cuelib:${prop("cuelib_version")}+$mcVersion-$loader")
        else implementation(files(cuelibJar))
        if (forge) {
            compileOnly("io.github.llamalad7:mixinextras-common:${prop("deps.mixinextras")}")
            annotationProcessor("io.github.llamalad7:mixinextras-common:${prop("deps.mixinextras")}")
            implementation("io.github.llamalad7:mixinextras-forge:${prop("deps.mixinextras")}")
            "jarJar"("io.github.llamalad7:mixinextras-forge:${prop("deps.mixinextras")}")
            annotationProcessor("org.spongepowered:mixin:${prop("deps.mixin_processor")}:processor")
        }
        // the settings screen with pictures, when the player has yacl (optional: neoforge's own screen without it). the
        // jar also sits in run-autotest/single/mods, so the autotest opens that screen
        if (forge) "modImplementation"(prop("deps.yacl")!!)
        else compileOnly(files(root(prop("deps.yacl_file")!!)))
        // neo origins (the start waits for the pick): touched only by a class of its own, when it's there
        if (!forge) compileOnly(files(root(prop("deps.neoorigins_file")!!)))
        "exampleAddonImplementation"(sourceSets.main.get().output)
        "gameTestImplementation"(files(cuelibJar))
    }

    tasks.processResources {
        val props = mapOf("version" to version)
        inputs.properties(props)
        filesMatching(listOf("META-INF/neoforge.mods.toml", "META-INF/mods.toml")) { expand(props) }
    }

    // every run starts from a new world, and Alice and Bob from a clean folder for their notes to each other. the single
    // run gets the example resource pack as it is now (docs/example-pack), to turn on for a while, and the example data
    // pack (docs/example-datapack), which the test puts in its world as it comes back
    if (forge) {
        tasks.jar { manifest.attributes("MixinConfigs" to "livinglobby.mixins.json") }
        extensions.getByType<net.neoforged.moddevgradle.legacyforge.dsl.MixinExtension>().apply {
            add(sourceSets.main.get(), "livinglobby.refmap.json")
            config("livinglobby.mixins.json")
        }
    }
    tasks.matching { it.name == "runAutotest" }.configureEach {
        doFirst {
            root("run-autotest/$mcVersion-$loader/saves").deleteRecursively()
            examplePacks(root("run-autotest/$mcVersion-$loader"))
            if (!forge) root(prop("deps.yacl_file")!!).copyTo(
                root("run-autotest/$mcVersion-$loader/mods/" + root(prop("deps.yacl_file")!!).name).also { it.parentFile.mkdirs() }, overwrite = true)
        }
    }
    // the server: a new world each time, the settings as they come, no accounts checked (dev accounts can't sign in)
    tasks.matching { it.name == "runAutotestServer" }.configureEach { doFirst { freshServer(root("run-autotest/server")) } }
    tasks.matching { it.name == "runGameTestServer" }.configureEach {
        doFirst { root("run-gametest/world").deleteRecursively() }
    }
    tasks.matching { it.name == "runAutotestCompat" }.configureEach {
        doFirst { root("run-autotest/compat/saves").deleteRecursively() }
    }
    tasks.matching { it.name == "runAutotestAlice" }.configureEach {
        doFirst {
            root("run-autotest/alice/saves").deleteRecursively()
            root("run-autotest/lan").apply { deleteRecursively(); mkdirs() }
        }
    }
}

/** the example addon (docs/example-addon) as a source set here, without the other loader's entry class */
fun exampleAddon(otherLoader: String): SourceSet = sourceSets.create("exampleAddon") {
    if (mcVersion == "1.21.1") java.setSrcDirs(listOf(root("docs/example-addon/src/main/java")))
    else { // 26.x: the addon is written for 1.21.1 (authors copy it); the few names that moved, moved in a copy under build
        val moved = tasks.register<Sync>("exampleAddon26") {
            inputs.file(root("build.gradle.kts")) // a changed API adapter must invalidate the generated example too
            inputs.property("minecraft", mcVersion)
            inputs.property("loader", loader)
            from(root("docs/example-addon/src/main/java"))
            into(layout.buildDirectory.dir("exampleAddon26"))
            filter { line: String ->
                var text = line
                if (stonecutter.eval(mcVersion, ">=1.21.11")) text = text.replace("ResourceLocation", "Identifier")
                if (stonecutter.eval(mcVersion, ">=26.3")) text = text.replace("placeItemBackInInventory(s)", "placeItemBackInInventory(s, net.minecraft.util.Prediction.SERVER_ONLY)")
                if (stonecutter.eval(mcVersion, "<1.21")) text = text.replace("ResourceLocation.fromNamespaceAndPath(", "new ResourceLocation(")
                if (forge) text = text.replace("net.neoforged.neoforge.", "net.minecraftforge.")
                    .replace("net.neoforged.", "net.minecraftforge.")
                    .replace("common.NeoForge", "common.MinecraftForge")
                    .replace("public KitsNeoForge(Dist dist)", "public KitsNeoForge()")
                    .replace("!dist.isClient()", "!net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient()")
                    .replace("NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e ->", "MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) ->")
                text
            }
        }
        java.setSrcDirs(listOf(moved))
    }
    java.exclude("**/$otherLoader")
    resources.setSrcDirs(listOf(root("docs/example-addon/src/main/resources")))
    tasks.named<ProcessResources>(processResourcesTaskName) {
        inputs.file(root("build.gradle.kts"))
        if (!forge) exclude("pack.mcmeta")
        if (forge) {
            rename("neoforge.mods.toml", "mods.toml")
            filesMatching("META-INF/*.toml") { filter { it.replace("[4,)", "[47,)").replace("type = \"required\"", "mandatory = true") } }
        }
        exclude(if (fabric) "META-INF/*" else "fabric.mod.json")
    }
}

/** the autotest's server: a new world each time, the settings as they come, no accounts checked (dev accounts can't sign in) */
fun freshServer(dir: File) {
    File(dir, "world").deleteRecursively()
    File(dir, "config/livinglobby-common.toml").delete()
    root("run-autotest/dedicated").apply { deleteRecursively(); mkdirs() }
    dir.mkdirs()
    File(dir, "server.properties").writeText(
        listOf("online-mode=false", "enforce-secure-profile=false", "server-port=25599", "level-seed=hearth", "spawn-protection=0", "motd=Living Lobby autotest").joinToString("\n", postfix = "\n"))
}

/** the example resource pack and data pack, as they are now, into a test game's folder */
fun examplePacks(game: File) {
    val pack = game.resolve("resourcepacks/livinglobby-example")
    pack.deleteRecursively()
    root("docs/example-pack").copyRecursively(pack)
    val data = game.resolve("livinglobby-example-datapack")
    data.deleteRecursively()
    rootProject.copy {
        from(root("docs/example-datapack"))
        into(data)
        includeEmptyDirs = false
        if (stonecutter.eval(mcVersion, "<1.21")) eachFile {
            path = path.replace("/function/", "/functions/").replace("/advancement/", "/advancements/")
        }
        if (forge) filesMatching("**/*.json") { filter { it.replace("neoforge:conditions", "forge:conditions").replace("neoforge:false", "forge:false") } }
    }
    if (stonecutter.eval(mcVersion, "<1.21")) {
        val metadata = data.resolve("pack.mcmeta")
        metadata.writeText(metadata.readText().replace("\"pack_format\": 48", "\"pack_format\": 15"))
    }
    val fixtures = game.resolve("livinglobby-fixtures") // the music import's mp3s
    fixtures.deleteRecursively()
    root("test-fixtures").copyRecursively(fixtures)
}

/** -PautotestLink=<url>: the single run imports a real link too (its tools come down from GitHub the first time) */
fun autotestLink(): List<String> = providers.gradleProperty("autotestLink").orNull?.let { listOf("-Dlivinglobby.autotest.link=$it") } ?: listOf()

// --- fabric: the same mod through fabric api and forge config api port (neoforge's config files and screen) ----------

fun fabricBuild() {
    // the parts made for neoforge-only mods: emotecraft's and neo origins' (their fabric builds aren't the same api)
    sourceSets.main {
        java.exclude("**/livinglobby/Emotecraft.java", "**/livinglobby/Origins.java", "**/client/EmotecraftKey.java")
        resources.exclude("META-INF/neoforge.mods.toml", "META-INF/mods.toml")
    }
    val loom = extensions.getByType<net.fabricmc.loom.api.LoomGradleExtensionAPI>()
    // remapped mods go through loom's mod* configurations; 26.x needs no remapping, so the plain ones
    fun mod(c: String) = if (obfuscated) "mod" + c.replaceFirstChar { it.uppercase() } else c
    dependencies {
        "minecraft"("com.mojang:minecraft:$mcVersion")
        if (obfuscated) "mappings"(loom.layered {
            officialMojangMappings()
            parchment("org.parchmentmc.data:parchment-$mcVersion:${prop("parchment.version")}@zip")
        })
        mod("implementation")("net.fabricmc:fabric-loader:${prop("deps.fabric_loader")}")
        mod("implementation")("net.fabricmc.fabric-api:fabric-api:${prop("deps.fabric_api")}")
        mod("implementation")(prop("deps.fcap")!!)
        // forge config api port carries night-config inside its jar, which a dev game doesn't open
        "implementation"("com.electronwill.night-config:core:${prop("deps.nightconfig")}")
        "implementation"("com.electronwill.night-config:toml:${prop("deps.nightconfig")}")
        mod("implementation")(files(cuelibJar))
        if (stonecutter.eval(mcVersion, "<1.21")) mod("compileOnly")(prop("deps.modmenu")!!)
        mod("compileOnly")(prop("deps.yacl")!!)
        mod("localRuntime")(prop("deps.yacl")!!) // the autotest opens the settings with pictures
    }
    dependencies {
        "productionRuntimeMods"("net.fabricmc.fabric-api:fabric-api:${prop("deps.fabric_api")}")
        "productionRuntimeMods"(prop("deps.fcap")!!)
        "productionRuntimeMods"(prop("deps.yacl")!!)
        "productionRuntimeMods"(files(cuelibJar))
        if (prop("cinematicTest") == "true")
            "productionRuntimeMods"(files(root("../Cinematic Arrival/release/cinematic-beginning-${prop("test.cinematic_version")}+${mcVersion}-fabric.jar")))
    }
    val testVersion = prop("testMinecraft") ?: mcVersion
    for (who in listOf("Alice", "Bob")) {
        val dir = root("run-autotest/${testVersion}-fabric-jar-${who.lowercase()}")
        val staged = tasks.register<Sync>("stageJar$who") {
            from(tasks.named(if (obfuscated) "remapJar" else "jar"))
            from(configurations.named("productionRuntimeMods"))
            into(dir.resolve("tested-mods"))
        }
        tasks.register<net.fabricmc.loom.task.prod.ClientProductionRunTask>("runJar$who") {
            runDir = dir
            dependsOn(staged)
            mods.setFrom(provider { staged.get().destinationDir.listFiles()?.toList() ?: emptyList<File>() })
            prop("testMinecraft")?.let { minecraftVersion = it }
            jvmArgs.addAll("-Djava.awt.headless=true", "-Dlivinglobby.autotest=" +
                    (if (who == "Single") "single" else "cinematic$who"),
                    "-Dlivinglobby.autotest.dir=" + root("run-autotest/${testVersion}-fabric-cinematic").path)
            programArgs.addAll("--width", "960", "--height", "540", "--username", if (who == "Single") "Dev" else who,
                    "--accessToken", "0", "--version", "livinglobby-test")
            doFirst {
                dir.mkdirs()
                dir.resolve("options.txt").takeIf { !it.exists() }?.writeText("soundCategory_master:0.0\npauseOnLostFocus:false\n")
                if (who != "Bob") {
                    dir.resolve("saves").deleteRecursively()
                    val sync = root("run-autotest/${testVersion}-fabric-cinematic")
                    sync.deleteRecursively()
                    sync.mkdirs()
                }
                if (who == "Single") examplePacks(dir)
            }
        }
    }
    // the example addon, loaded in the autotest only (its kits would hold up every start)
    val exampleAddon = exampleAddon("KitsNeoForge.java")
    exampleAddon.compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    exampleAddon.runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
    // each fabric version its own test folders: run-autotest/fabric (1.21.1), run-autotest/fabric-26.4
    val fab = if (mcVersion == "1.21.1") "fabric" else "fabric-$mcVersion"
    loom.mods {
        register(modId) { sourceSet(sourceSets.main.get()) }
        register("example_kits") { sourceSet(exampleAddon) }
    }
    loom.runs {
        named("client") { runDir("../../run-$fab") }
        named("server") { runDir("../../run-$fab-server") }
        // gradlew :1.21.1-fabric:runAutotest: the single player autotest on fabric (client/DevAutotest), with screenshots
        // in run-autotest/fabric/screenshots, the example addon along. no compat mods
        register("autotest") {
            client()
            source(exampleAddon)
            runDir("../../run-autotest/$fab")
            vmArgs("-Dlivinglobby.autotest=single", "-Djava.awt.headless=true")
            vmArgs(autotestLink())
            programArgs("--username", "Dev", "--width", "1280", "--height", "720")
        }
        // a dedicated server and carol on fabric, as on neoforge (two gradle calls side by side)
        register("autotestServer") {
            server()
            runDir("../../run-autotest/$fab-server")
            vmArgs("-Dlivinglobby.autotest=server", "-Dlivinglobby.autotest.dir=" + root("run-autotest/dedicated").path)
            programArgs("--nogui")
        }
        register("autotestCarol") {
            client()
            runDir("../../run-autotest/$fab-carol")
            vmArgs("-Dlivinglobby.autotest=carol", "-Dlivinglobby.autotest.dir=" + root("run-autotest/dedicated").path, "-Djava.awt.headless=true")
            programArgs("--username", "Carol", "--width", "960", "--height", "540")
        }
    }
    tasks.matching { it.name == "runAutotestServer" }.configureEach { doFirst { freshServer(root("run-autotest/$fab-server")) } }
    tasks.processResources {
        val props = mapOf("version" to version, "mc" to prop("meta.mc")!!, "fcap" to prop("meta.fcap")!!)
        inputs.properties(props)
        filesMatching("fabric.mod.json") {
            expand(props)
            if (stonecutter.eval(mcVersion, ">=1.21")) filter { line -> if ("LegacyModMenu" in line) "" else line }
        }
    }
    tasks.matching { it.name == "runAutotest" }.configureEach {
        doFirst {
            root("run-autotest/$fab/saves").deleteRecursively()
            examplePacks(root("run-autotest/$fab"))
        }
    }
}

// release contains only the finished jars: SRG on Forge, intermediary on older Fabric, official names elsewhere.
tasks.register<Copy>("release") {
    from(tasks.named(if (forge) "reobfJar" else if (fabric && obfuscated) "remapJar" else "jar"))
    into(root("release"))
}
