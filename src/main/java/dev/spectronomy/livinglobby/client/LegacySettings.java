package dev.spectronomy.livinglobby.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 1.20 has no built-in config editor. the files are still available without the optional YACL. */
final class LegacySettings extends Screen {
    private final Screen parent;

    LegacySettings(Screen parent) {
        super(Component.translatable("livinglobby.settings"));
        this.parent = parent;
    }

    @Override protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("selectWorld.editWorld.openFolder"), b ->
                net.minecraft.Util.getPlatform().openFile(new java.io.File(minecraft.gameDirectory, "config")))
                .bounds(width / 2 - 100, height / 2 + 15, 200, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 100, height / 2 + 40, 200, 20).build());
    }

    @Override public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, height / 2 - 60, 0xFFFFFF);
        int y = height / 2 - 35;
        for (var line : font.split(Component.translatable("livinglobby.settings.files"), Math.min(360, width - 40))) {
            g.drawString(font, line, (width - font.width(line)) / 2, y, 0xDDDDDD);
            y += 11;
        }
        super.render(g, mx, my, pt);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}
