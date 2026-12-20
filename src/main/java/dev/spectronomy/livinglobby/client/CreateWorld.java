package dev.spectronomy.livinglobby.client;

import dev.spectronomy.livinglobby.Config;
import dev.spectronomy.livinglobby.Lobby;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;

/**
 * the create-world screen's lobby switch, in its More tab (mixin/CreateWorldMixin): whether the world made next opens
 * in the lobby (Lobby.asked; the settings' lobby.enabled till it's flipped). a new screen starts from the settings again
 */
public final class CreateWorld {
    private static @Nullable WeakReference<Screen> screen;

    /** a new create-world screen, not the same one back from its game rules or data packs: the switch as the settings have it */
    static void opening(net.minecraft.client.gui.screens.Screen next) {
        if (!(next instanceof CreateWorldScreen s) || screen != null && screen.get() == s) return;
        screen = new WeakReference<>(s);
        Lobby.asked = null;
    }

    /** the switch, for the More tab (built again with the tab on a resize: it keeps what was picked) */
    public static CycleButton<Boolean> button() {
        return CycleButton.onOffBuilder(Lobby.asked != null ? Lobby.asked : Config.ENABLED.get())
                .withTooltip(v -> Tooltip.create(Component.translatable("livinglobby.create.lobby.info")))
                .create(0, 0, 210, 20, Component.translatable("livinglobby.create.lobby"), (b, v) -> Lobby.asked = v);
    }

    private CreateWorld() {}
}
