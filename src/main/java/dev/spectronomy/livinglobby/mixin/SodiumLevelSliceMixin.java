package dev.spectronomy.livinglobby.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.spectronomy.livinglobby.client.SeeThrough;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** the same for sodium's mesher: every block it reads goes through this one lookup. only there when sodium is */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
abstract class SodiumLevelSliceMixin {
    @ModifyReturnValue(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"), require = 0)
    private BlockState livinglobby$seeThrough(BlockState original, int x, int y, int z) {
        return SeeThrough.hidden(x, y, z) ? Blocks.AIR.defaultBlockState() : original;
    }
}
