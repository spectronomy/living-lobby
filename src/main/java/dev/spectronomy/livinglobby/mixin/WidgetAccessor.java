package dev.spectronomy.livinglobby.mixin;

import net.minecraft.client.gui.components.AbstractWidget;
//? if >=1.21
import net.minecraft.client.gui.components.WidgetTooltipHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** a widget's tooltip (26.x has no getter), for the lobby's buttons made from the game's (client/LobbyScreen.Click) */
@Mixin(AbstractWidget.class)
public interface WidgetAccessor {
    //? if <1.21 {
    /*@Accessor("height") void livinglobby$height(int height);*/
    //?}
    //? if >=1.21 {
    @Accessor("tooltip")
    WidgetTooltipHolder livinglobby$tooltip();
    //?}
}
