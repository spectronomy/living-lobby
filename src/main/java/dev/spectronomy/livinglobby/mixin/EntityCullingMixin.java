package dev.spectronomy.livinglobby.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.spectronomy.livinglobby.client.SeeThrough;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * entity culling (tr7zw's) traces from the lens through the world's blocks and doesn't draw whoever it can't see, so
 * people behind a see-through wall vanished with it. its tracer (on its own thread) asks one of these whether a block
 * stops the view: a see-through one doesn't (SeeThrough). only there when entity culling is
 */
@Pseudo
@Mixin(targets = {"dev.tr7zw.entityculling.provider.DirectProvider", "dev.tr7zw.entityculling.provider.SimpleCacheProvider"}, remap = false)
abstract class EntityCullingMixin {
    @ModifyReturnValue(method = "isOpaqueFullCube(III)Z", at = @At("RETURN"), require = 0)
    private boolean livinglobby$seeThrough(boolean opaque, int x, int y, int z) {
        return opaque && !SeeThrough.hidden(x, y, z);
    }
}
