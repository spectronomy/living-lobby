package dev.spectronomy.livinglobby.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.spectronomy.livinglobby.client.SeeThrough;
import net.minecraft.core.BlockPos;
//? if <26 {
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.BlockAndTintGetter;
//?}
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * where a block is left out of the lobby's mesh (SeeThrough), the chunk meshers (vanilla's and sodium's both ask here)
 * get the light it would have as air, not the 0 inside a solid block: else the faces it leaves showing come out black
 */
//? if <1.21.11 {
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @ModifyReturnValue(method = "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"))
    private static int livinglobby$seeThrough(int original, BlockAndTintGetter level, BlockState state, BlockPos pos) {
//?} else if <26 {
/*@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @ModifyReturnValue(method = "getLightColor(Lnet/minecraft/client/renderer/LevelRenderer$BrightnessGetter;Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"))
    private static int livinglobby$seeThrough(int original, LevelRenderer.BrightnessGetter getter, BlockAndTintGetter level, BlockState state, BlockPos pos) {
*///?} else if <26.2 {
/*@Mixin(net.minecraft.client.renderer.LevelRenderer.class)
abstract class LevelRendererMixin {
    @ModifyReturnValue(method = "getLightCoords(Lnet/minecraft/client/renderer/LevelRenderer$BrightnessGetter;Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"))
    private static int livinglobby$seeThrough(int original, net.minecraft.client.renderer.LevelRenderer.BrightnessGetter getter, net.minecraft.world.level.BlockAndLightGetter level, BlockState state, BlockPos pos) {
*///?} else {
/*@Mixin(net.minecraft.util.LightCoordsUtil.class) // 26.x's mesher asks here
abstract class LevelRendererMixin {
    @ModifyReturnValue(method = "getLightCoords(Lnet/minecraft/util/LightCoordsUtil$BrightnessGetter;Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"))
    private static int livinglobby$seeThrough(int original, net.minecraft.util.LightCoordsUtil.BrightnessGetter getter, net.minecraft.world.level.BlockAndLightGetter level, BlockState state, BlockPos pos) {
*///?}
        int lit = SeeThrough.light(pos.getX(), pos.getY(), pos.getZ());
        return lit < 0 ? original : lit;
    }
}
