package dev.spectronomy.livinglobby.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.spectronomy.livinglobby.client.SeeThrough;
//? if <1.21.11
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** vanilla's chunk mesher sees air where something stands in the camera's way in the lobby (SeeThrough) */
//? if <1.21.11 {
@Mixin(RenderChunkRegion.class)
//?} else
/*@Mixin(net.minecraft.client.renderer.chunk.RenderSectionRegion.class)*/
abstract class RenderChunkRegionMixin {
    @ModifyReturnValue(method = "getBlockState", at = @At("RETURN"))
    private BlockState livinglobby$seeThrough(BlockState original, BlockPos pos) {
        return SeeThrough.hidden(pos.getX(), pos.getY(), pos.getZ()) ? Blocks.AIR.defaultBlockState() : original;
    }
}
