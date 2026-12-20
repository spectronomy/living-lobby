package dev.spectronomy.livinglobby.api.client;

import dev.spectronomy.livinglobby.client.LobbyScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * an addon's own things in the lobby's menu, on the client:
 * <ul>
 * <li>{@link #button}: a framed button in the top row, left of the settings, that does what it likes (opens a screen
 * of its own, say: it gets the lobby's, to come back to)</li>
 * <li>{@link #panel}: a button there that opens a panel of rows under it, the way the rules do: a label on the left, a
 * value on the right, a click each</li>
 * <li>{@link #wheel}: a slot of its own on the emote wheel, after the server's emotes</li>
 * </ul>
 * register them once, as the client sets up (the mod's constructor on the client, or FMLClientSetupEvent): every
 * lobby has them from then on, for the host and the guests alike. they're drawn the lobby's way, in whatever sprites,
 * colors and font the resource packs give it. an id again replaces what it had. render thread, but for registering
 */
public final class LobbyMenu {
    private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();
    private static final List<Slot> SLOTS = new CopyOnWriteArrayList<>();

    private LobbyMenu() {}

    /** a button in the top row; a click runs onClick with the lobby's screen */
    public static void button(ResourceLocation id, Component label, Consumer<Screen> onClick) { put(new Entry(id, label, onClick, List.of())); }

    /** a button in the top row that opens these rows under it (and closes them again); a click elsewhere or esc closes them too */
    public static void panel(ResourceLocation id, Component label, List<Row> rows) { put(new Entry(id, label, null, List.copyOf(rows))); }

    /** opens that panel now, as its button does (from a wheel's slot, say), when the lobby's menu is up */
    public static void open(ResourceLocation panel) {
        if (Minecraft.getInstance().screen instanceof LobbyScreen s) s.openPanel(panel);
    }

    /**
     * a slot on the emote wheel, after the server's: its icon a balloon sprite (textures/gui/sprites/emote/&lt;name&gt;.png;
     * ours by name, another's as namespace:name), its caption name. picked, onPick gets whoever was under the mouse as
     * the wheel opened (null: nobody). it's yours to run: nothing goes to the server
     */
    public static void wheel(ResourceLocation id, Component name, String balloon, Consumer<@Nullable Player> onPick) {
        SLOTS.removeIf(s -> s.id.equals(id));
        SLOTS.add(new Slot(id, name, balloon, onPick));
    }

    private static void put(Entry e) {
        ENTRIES.removeIf(o -> o.id.equals(e.id));
        ENTRIES.add(e);
    }

    /**
     * a row of a panel: its label, its value now (asked every frame; empty for none), what a click does, and a tooltip
     * (null for none)
     */
    public record Row(Component label, Supplier<Component> value, Runnable onClick, @Nullable Component tooltip) {
        public static Row of(Component label, Supplier<Component> value, Runnable onClick) { return new Row(label, value, onClick, null); }
    }

    /** a button of the top row: onClick for a plain one, rows for a panel */
    @ApiStatus.Internal
    public record Entry(ResourceLocation id, Component label, @Nullable Consumer<Screen> onClick, List<Row> rows) {}

    /** a slot of the wheel */
    @ApiStatus.Internal
    public record Slot(ResourceLocation id, Component name, String balloon, Consumer<@Nullable Player> onPick) {}

    @ApiStatus.Internal
    public static List<Entry> entries() { return ENTRIES; }

    @ApiStatus.Internal
    public static List<Slot> slots() { return SLOTS; }
}
