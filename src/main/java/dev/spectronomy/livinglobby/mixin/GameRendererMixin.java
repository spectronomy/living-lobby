package dev.spectronomy.livinglobby.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
//? if >=1.21.11 {
/*import dev.spectronomy.livinglobby.client.Photo;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;
*///?}

/**
 * 26.x: the photo's look (client/Photo) is one of the post effects the game asks for each frame, and the photo's
 * frame is read back once the world's drawn, before the game's gui (the lobby's menu, the hud) goes over it. older
 * games do both from the lobby's screen
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    //? if >=1.21.11 {
    /*//? if >=26.3 {
    @Shadow @Final private List<Identifier> requestedPostEffects;

    @Inject(method = "update", at = @At("TAIL"))
    private void livinglobby$look(CallbackInfo ci) {
        if (Photo.onWorld()) requestedPostEffects.add(Photo.LOOK);
    }

    //?}

    //? if >=26.2 {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
    //?} else
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
    private void livinglobby$photo(CallbackInfo ci) { Photo.grab(); }
    *///?}
}
