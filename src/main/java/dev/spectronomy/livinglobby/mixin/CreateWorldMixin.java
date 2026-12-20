package dev.spectronomy.livinglobby.mixin;

import dev.spectronomy.livinglobby.client.CreateWorld;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** the create-world screen's More tab: the lobby's switch under data packs (client/CreateWorld) */
@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$MoreTab")
abstract class CreateWorldMixin extends GridLayoutTab {
    //? if <26.4 {
    CreateWorldMixin(Component title) { super(title); }
    //?} else
    /*CreateWorldMixin() { super(); }*/

    @Inject(method = "<init>", at = @At("TAIL"))
    private void livinglobby$lobby(CallbackInfo ci) { layout.addChild(CreateWorld.button(), 3, 0); }
}
