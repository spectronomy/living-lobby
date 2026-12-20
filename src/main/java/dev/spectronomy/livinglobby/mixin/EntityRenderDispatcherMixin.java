package dev.spectronomy.livinglobby.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.spectronomy.livinglobby.client.SeeThrough;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** a mob standing in the lobby camera's way isn't drawn, shadow and all (SeeThrough) */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
    //? if <26.3 {
    private boolean livinglobby$seeThrough(boolean original, Entity e, Frustum frustum, double camX, double camY, double camZ) {
    //?} else
    /*private boolean livinglobby$seeThrough(boolean original, Entity e, Frustum frustum, double camX, double camY, double camZ, float pt) {*/
        return original && !SeeThrough.hidden(e);
    }
}
