package dev.spectronomy.livinglobby.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** the photo's look as a post shader (client/Photo): the game keeps loading one to itself */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    //? if <1.21.11 {
    @Invoker("loadEffect")
    void livinglobby$loadEffect(ResourceLocation id);
    //?} else if <26.3 {
    /*@Invoker("setPostEffect")
    void livinglobby$setPostEffect(ResourceLocation id);
    *///?}
    // 26.x asks for its post effects every frame: GameRendererMixin
}
