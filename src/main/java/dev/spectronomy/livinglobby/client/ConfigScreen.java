package dev.spectronomy.livinglobby.client;

import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.LabelOption;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.CyclingListControllerBuilder;
import dev.isxander.yacl3.api.controller.DoubleSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.StringControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import dev.isxander.yacl3.gui.OptionListWidget;
import dev.isxander.yacl3.gui.YACLScreen;
import dev.isxander.yacl3.gui.image.ImageRenderer;
import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.LivingLobby;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * the settings with yacl, when it's there: a tab for each part, and by each setting what it does; where a picture helps
 * (the names and balloons, the see-through, the wheel, the start button), a live one the lobby's own code draws from
 * what the screen has for now (Previews). the first three tabs are the host's (for the worlds this player opens,
 * everyone in them gets these), the rest are this player's own; each tab says so. without yacl, neoforge's own screen
 * edits the same files (LivingLobbyClient). only loaded when yacl is
 */
final class ConfigScreen {
    static final String YACL = "yet_another_config_lib_v3";
    private static final String KEY = LivingLobby.ID + ".configuration.";
    private static final Map<String, Option<?>> BUILT = new HashMap<>(); // this screen's settings by key, for the previews

    static Screen create(Screen parent) {
        BUILT.clear();
        return YetAnotherConfigLib.createBuilder()
                .title(t("title"))
                .category(lobby())
                .category(camera())
                .category(people())
                .category(names())
                .category(seeThrough())
                .category(own("menu")
                        .option(slider("menu.chatTime", Config.CHAT_TIME, 3, 60, 1, n -> unit("seconds", n), null))
                        .option(bool("menu.hint", Config.HINT, null))
                        .option(bool("menu.music", Config.MUSIC, null))
                        .option(season())
                        .option(built("menu.photoPose", Option.<Config.PhotoPose>createBuilder().name(t("menu.photoPose")).description(describe("menu.photoPose", null))
                                .binding(Config.PHOTO_POSE.getDefault(), Config.PHOTO_POSE::get, Config.PHOTO_POSE::set)
                                .controller(o -> EnumControllerBuilder.create(o).enumClass(Config.PhotoPose.class).formatValue(Config.PhotoPose::getTranslatedName)).build()))
                        .option(slider("menu.polaroid", Config.POLAROID, 1, 10, 0.1, "seconds", null))
                        .option(slider("menu.hold", Config.HOLD, 0.25, 4, 0.25, "seconds",
                                drawn((g, x, y, w) -> Previews.hold(g, x, y, w, ConfigScreen.<Double>now("menu.hold").floatValue()))))
                        .build())
                .category(own("access")
                        .option(bool("access.calm", Config.CALM, null))
                        .option(bool("access.narrate", Config.NARRATE, null))
                        .option(bool("access.gamepad", Config.GAMEPAD, null))
                        .build())
                .save(() -> {
                    Config.COMMON_SPEC.save();
                    Config.CLIENT_SPEC.save();
                })
                .build()
                .generateScreen(parent);
    }

    private static ConfigCategory lobby() {
        Option<Config.Start> mode = built("start.mode", Option.<Config.Start>createBuilder().name(t("start.mode")).description(describe("start.mode", null))
                .binding(Config.START.getDefault(), Config.START::get, Config.START::set)
                .controller(o -> EnumControllerBuilder.create(o).enumClass(Config.Start.class).formatValue(Config.Start::getTranslatedName)).build());
        Option<Integer> players = slider("start.players", Config.START_PLAYERS, 2, 64, 1, n -> unit("players", n), null),
                timer = slider("start.timer", Config.START_TIMER, 10, 3600, 10, n -> Component.literal(n / 60 + ":" + (n % 60 < 10 ? "0" : "") + n % 60), null);
        // each number only for its own mode
        players.setAvailable(mode.pendingValue() == Config.Start.PLAYERS);
        timer.setAvailable(mode.pendingValue() == Config.Start.TIMER);
        mode.addListener((o, v) -> {
            players.setAvailable(v == Config.Start.PLAYERS);
            timer.setAvailable(v == Config.Start.TIMER);
        });
        Option<String> note = built("lobby.note", Option.<String>createBuilder().name(t("lobby.note")).description(describe("lobby.note", null))
                .binding(Config.NOTE.getDefault(), Config.NOTE::get, v -> Config.NOTE.set(v.length() > Config.NOTE_MAX ? v.substring(0, Config.NOTE_MAX) : v))
                .controller(StringControllerBuilder::create).build());
        return host("lobby")
                .option(bool("lobby.enabled", Config.ENABLED, null))
                .option(bool("lobby.freeze", Config.FREEZE, null))
                .option(bool("lobby.guestPhotos", Config.GUEST_PHOTOS, null))
                .option(bool("lobby.passHost", Config.PASS_HOST, null))
                .option(bool("lobby.wheel", Config.WHEEL, drawn(Previews::wheel)))
                .option(bool("lobby.voiceGroup", Config.VOICE_GROUP, null))
                .option(built("lobby.votes", Option.<Config.Votes>createBuilder().name(t("lobby.votes")).description(describe("lobby.votes", null))
                        .binding(Config.VOTES.getDefault(), Config.VOTES::get, Config.VOTES::set)
                        .controller(o -> EnumControllerBuilder.create(o).enumClass(Config.Votes.class).formatValue(Config.Votes::getTranslatedName)).build()))
                .option(bool("lobby.recap", Config.RECAP, null))
                .option(slider("lobby.search", Config.SEARCH, 4, 32, 2, n -> unit("blocks", n), null))
                .option(note)
                .group(OptionGroup.createBuilder().name(t("start")).description(OptionDescription.of(t("start.tooltip")))
                        .option(mode).option(players).option(timer)
                        .option(slider("lobby.countdown", Config.COUNTDOWN, 0, 10, 1, n -> n == 0 ? t("unit.now") : unit("seconds", n), null))
                        .build())
                .build();
    }

    /** the holidays: by the date, none, or one of the packs' always */
    private static Option<String> season() {
        java.util.List<String> values = new java.util.ArrayList<>(java.util.List.of("auto", "off"));
        values.addAll(Seasons.names());
        if (!values.contains(Config.SEASON.get())) values.add(Config.SEASON.get()); // a pack's that's off now
        return built("menu.season", Option.<String>createBuilder().name(t("menu.season")).description(describe("menu.season", null))
                .binding(Config.SEASON.getDefault(), Config.SEASON::get, Config.SEASON::set)
                .controller(o -> CyclingListControllerBuilder.create(o).values(values).formatValue(v -> switch (v) {
                    case "auto", "off" -> t("menu.season." + v);
                    default -> {
                        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(v);
                        yield id == null ? Component.literal(v) : Component.translatableWithFallback("season." + id.getNamespace() + "." + id.getPath() + ".name", v);
                    }
                })).build());
    }

    private static ConfigCategory camera() {
        OptionGroup.Builder shots = OptionGroup.createBuilder().name(t("camera.shots")).description(OptionDescription.of(t("camera.shots.tooltip")));
        for (String kind : Config.KINDS) shots.option(bool("camera.shots." + kind, Config.SHOTS.get(kind), null));
        return host("camera")
                .group(shots.build())
                .group(OptionGroup.createBuilder().name(t("camera.lens")).description(OptionDescription.of(t("camera.lens.tooltip")))
                        .option(slider("camera.far", Config.FAR, 8, 24, 1, n -> unit("blocks", n), null))
                        .option(slider("camera.fov", Config.FOV, 40, 90, 5, n -> unit("degrees", n), null))
                        .option(slider("camera.pace", Config.PACE, 50, 200, 10, n -> unit("percent", n), null))
                        .build())
                .group(OptionGroup.createBuilder().name(t("camera.moments")).description(OptionDescription.of(t("camera.moments.tooltip")))
                        .option(bool("camera.follow", Config.FOLLOW, null))
                        .option(bool("camera.welcome", Config.WELCOME, null))
                        .build())
                .build();
    }

    private static ConfigCategory people() {
        Option<Boolean> skits = bool("people.skits", Config.SKITS, null);
        Option<Integer> min = slider("people.pauseMin", Config.PAUSE_MIN, 2, 60, 1, n -> unit("seconds", n), null),
                max = slider("people.pauseMax", Config.PAUSE_MAX, 2, 60, 1, n -> unit("seconds", n), null);
        needs(skits, min, max);
        return host("people")
                .option(skits).option(min).option(max)
                .option(bool("people.look", Config.LOOK, null))
                .option(bool("people.sounds", Config.SOUNDS, null))
                .option(bool("people.teams", Config.TEAMS, null))
                .build();
    }

    private static ConfigCategory names() {
        ImageRenderer look = drawn((g, x, y, w) -> Previews.names(g, x, y, w, new Names.Look(now("names.show"), now("names.lines"), now("names.colors"),
                ConfigScreen.<Integer>now("names.backdrop") / 100f, now("names.balloons"), ConfigScreen.<Integer>now("names.balloonSize") / 100f,
                ConfigScreen.<Double>now("names.balloonTime").floatValue() * 20)));
        Option<Boolean> names = bool("names.show", Config.NAMES, look), balloons = bool("names.balloons", Config.BALLOONS, look);
        Option<Boolean> lines = bool("names.lines", Config.LINES, look);
        Option<Integer> backdrop = slider("names.backdrop", Config.BACKDROP, 0, 100, 5, n -> unit("percent", n), look),
                size = slider("names.balloonSize", Config.BALLOON_SIZE, 50, 200, 10, n -> unit("percent", n), look);
        Option<Double> time = slider("names.balloonTime", Config.BALLOON_TIME, 1, 6, 0.25, "seconds", look);
        needs(names, lines, backdrop);
        needs(balloons, size, time);
        return own("names")
                .option(names).option(lines).option(bool("names.colors", Config.COLORS, look)).option(backdrop)
                .option(balloons).option(size).option(time)
                .build();
    }

    private static ConfigCategory seeThrough() {
        ImageRenderer wall = drawn((g, x, y, w) -> Previews.seeThrough(g, x, y, w, now("seeThrough.on"), ConfigScreen.<Integer>now("seeThrough.opacity") / 100f,
                now("seeThrough.soft"), now("seeThrough.hideMobs")));
        Option<Boolean> on = bool("seeThrough.on", Config.SEE_THROUGH, wall);
        Option<Integer> opacity = slider("seeThrough.opacity", Config.OPACITY, 0, 80, 5, n -> unit("percent", n), wall),
                ghosts = slider("seeThrough.ghosts", Config.GHOSTS, 0, 1000, 20, n -> unit("blocks", n), null);
        Option<Boolean> soft = bool("seeThrough.soft", Config.SOFT, wall), mobs = bool("seeThrough.hideMobs", Config.HIDE_MOBS, wall);
        needs(on, opacity, soft, mobs, ghosts);
        return own("seeThrough").option(on).option(opacity).option(soft).option(mobs).option(ghosts).build();
    }

    // ---------------------------------------------------------------- the pieces

    /** a tab of the host's settings, with a word at the top on whose they are */
    private static ConfigCategory.Builder host(String key) {
        return ConfigCategory.createBuilder().name(t(key)).tooltip(t(key + ".tooltip"), t("hosts")).option(LabelOption.create(t("hosts")));
    }

    /** a tab of this player's own */
    private static ConfigCategory.Builder own(String key) {
        return ConfigCategory.createBuilder().name(t(key)).tooltip(t(key + ".tooltip"), t("own")).option(LabelOption.create(t("own")));
    }

    /** the rest are of no use while this one is off: greyed out with it */
    private static void needs(Option<Boolean> on, Option<?>... rest) {
        for (Option<?> o : rest) o.setAvailable(on.pendingValue());
        on.addListener((o, v) -> { for (Option<?> r : rest) r.setAvailable(v); });
    }

    private static Option<Boolean> bool(String key, ModConfigSpec.BooleanValue v, @Nullable ImageRenderer preview) {
        return built(key, Option.<Boolean>createBuilder().name(t(key)).description(describe(key, preview))
                .binding(v.getDefault(), v::get, v::set).controller(TickBoxControllerBuilder::create).build());
    }

    private static Option<Integer> slider(String key, ModConfigSpec.IntValue v, int min, int max, int step, Function<Integer, Component> shown, @Nullable ImageRenderer preview) {
        return built(key, Option.<Integer>createBuilder().name(t(key)).description(describe(key, preview))
                .binding(v.getDefault(), v::get, v::set)
                .controller(o -> IntegerSliderControllerBuilder.create(o).range(min, max).step(step).formatValue(shown::apply)).build());
    }

    private static Option<Double> slider(String key, ModConfigSpec.DoubleValue v, double min, double max, double step, String unit, @Nullable ImageRenderer preview) {
        return built(key, Option.<Double>createBuilder().name(t(key)).description(describe(key, preview))
                .binding(v.getDefault(), v::get, v::set)
                .controller(o -> DoubleSliderControllerBuilder.create(o).range(min, max).step(step).formatValue(n -> unit(unit, n))).build());
    }

    private static <T> Option<T> built(String key, Option<T> o) {
        BUILT.put(key, o);
        return o;
    }

    /** a setting as the screen has it now, changed or not yet saved: what a preview draws */
    @SuppressWarnings("unchecked")
    private static <T> T now(String key) { return (T) BUILT.get(key).pendingValue(); }

    /** what it does, and where it helps, a small picture of it */
    private static OptionDescription describe(String key, @Nullable ImageRenderer preview) {
        OptionDescription.Builder d = OptionDescription.createBuilder().text(t(key + ".tooltip"));
        if (preview != null) d.customImage(preview);
        return d.build();
    }

    /** a picture the mod draws itself, live (Previews) */
    private static ImageRenderer drawn(Preview p) {
        return new ImageRenderer() {
            @Override
            public int render(GuiGraphics g, int x, int y, int width, float delta) { return p.draw(g, x, y, width); }

            @Override
            public void close() {}
        };
    }

    private interface Preview { int draw(GuiGraphics g, int x, int y, int width); }

    /** "3 s", "16 blocks", "60°", "100%": a number without a trailing .0 */
    private static Component unit(String unit, Number n) {
        String s = BigDecimal.valueOf(Math.round(n.doubleValue() * 100) / 100.0).stripTrailingZeros().toPlainString();
        return Component.translatable(KEY + "unit." + unit, s);
    }

    private static Component t(String key) { return Component.translatable(KEY + key); }

    /** the autotest: the middle of a setting's row on the screen (over it, its description and picture show), or null */
    static int[] row(ContainerEventHandler parent, String key) {
        for (GuiEventListener c : parent.children()) {
            if (c instanceof OptionListWidget.OptionEntry o && o.option.name().getContents() instanceof TranslatableContents t && t.getKey().equals(KEY + key))
                return new int[]{o.widget.getDimension().centerX(), o.widget.getDimension().centerY()};
            if (c instanceof ContainerEventHandler inner) {
                int[] at = row(inner, key);
                if (at != null) return at;
            }
        }
        return null;
    }

    /** the autotest: one setting changed in the open screen, then its save button, as a player would */
    @SuppressWarnings("unchecked")
    static void change(Screen screen, String key, Object value) {
        YACLScreen s = (YACLScreen) screen;
        for (ConfigCategory c : s.config.categories())
            for (OptionGroup g : c.groups())
                for (Option<?> o : g.options())
                    if (o.name().getContents() instanceof TranslatableContents t && t.getKey().equals(KEY + key)) ((Option<Object>) o).requestSet(value);
        s.finishOrSave();
    }

    private ConfigScreen() {}
}
