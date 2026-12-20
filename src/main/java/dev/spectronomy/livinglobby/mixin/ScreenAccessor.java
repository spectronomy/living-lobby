package dev.spectronomy.livinglobby.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** a screen's font, for the lobby's own (26.x made it final) */
@Mixin(Screen.class)
public interface ScreenAccessor {
    @Mutable
    @Accessor("font")
    void livinglobby$setFont(Font font);
}
