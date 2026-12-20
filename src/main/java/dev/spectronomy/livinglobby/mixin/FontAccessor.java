package dev.spectronomy.livinglobby.mixin;

import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** the game's font sets by name, for the lobby's own font (client/Theme) */
@Mixin(Font.class)
public interface FontAccessor {
    //? if <1.21.11 {
    @Accessor("fonts")
    java.util.function.Function<net.minecraft.resources.ResourceLocation, net.minecraft.client.gui.font.FontSet> livinglobby$fonts();
    //?} else {
    /*@Accessor("provider")
    Font.Provider livinglobby$provider();
    *///?}
}
