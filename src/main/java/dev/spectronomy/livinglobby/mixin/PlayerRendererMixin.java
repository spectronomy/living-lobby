package dev.spectronomy.livinglobby.mixin;

import dev.spectronomy.livinglobby.client.Names;
//? if <1.21.11 {
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** the game's name over a player isn't drawn in the lobby, ours is (client/Names). here, not shouldShowName: CueLib decides that one */
//? if <1.21.11 {
@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    //? if <1.21 {
    /*@Inject(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void livinglobby$noGameName(AbstractClientPlayer p, Component name, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (Names.hidesGameName(p)) ci.cancel();
    }*/
    //?} else {
    @Inject(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V",
            at = @At("HEAD"), cancellable = true)
    private void livinglobby$noGameName(AbstractClientPlayer p, Component name, PoseStack pose, MultiBufferSource buffers, int light, float pt, CallbackInfo ci) {
        if (Names.hidesGameName(p)) ci.cancel();
    }
    //?}
}
//?} else {
/*@Mixin(net.minecraft.client.renderer.entity.EntityRenderer.class) // 26.x draws from a render state: the name's left out of it
abstract class PlayerRendererMixin {
    //? if >=26.2 {
    @Inject(method = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V", at = @At("TAIL"))
    private void livinglobby$noGameName(net.minecraft.world.entity.Entity e, net.minecraft.client.renderer.entity.state.EntityRenderState s, float pt, double far, double below, CallbackInfo ci) {
    //?} else {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("TAIL"))
    private void livinglobby$noGameName(net.minecraft.world.entity.Entity e, net.minecraft.client.renderer.entity.state.EntityRenderState s, float pt, CallbackInfo ci) {
    //?}
        if (Names.hidesGameName(e)) {
            s.nameTag = null;
            //? if >=26
            s.scoreText = null;
        }
    }
}
*///?}
