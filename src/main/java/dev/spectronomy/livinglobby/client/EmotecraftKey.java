package dev.spectronomy.livinglobby.client;

import io.github.kosmx.emotes.arch.screen.ingame.FastMenuScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

/**
 * emotecraft's own menu in the lobby: its key does nothing while a screen is open, and the lobby's always is, so the
 * lobby passes it on (LobbyScreen.keyPressed). touched only when emotecraft is there (LobbyScreen.EMOTECRAFT)
 */
final class EmotecraftKey {
    private static @Nullable KeyMapping key;

    /** true: that was emotecraft's key (as bound in its settings), and its menu is open over the lobby, which comes back after */
    static boolean pressed(Screen lobby, int keyCode, int scan) {
        Minecraft mc = Minecraft.getInstance();
        if (key == null) for (KeyMapping k : mc.options.keyMappings) if (k.getName().equals("key.emotecraft.fastchoose")) key = k;
        if (key == null || !key.matches(keyCode, scan)) return false;
        mc.setScreen(new FastMenuScreen(lobby));
        return true;
    }

    private EmotecraftKey() {}
}
