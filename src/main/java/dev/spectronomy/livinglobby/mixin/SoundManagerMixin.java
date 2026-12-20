package dev.spectronomy.livinglobby.mixin;

import dev.spectronomy.livinglobby.client.OwnMusic;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** the lobby's music is the player's own when they have some (client/OwnMusic) */
@Mixin(SoundManager.class)
abstract class SoundManagerMixin {
    @Inject(method = "getSoundEvent", at = @At("RETURN"), cancellable = true)
    private void livinglobby$ownMusic(ResourceLocation id, CallbackInfoReturnable<WeighedSoundEvents> cir) {
        WeighedSoundEvents original = cir.getReturnValue();
        WeighedSoundEvents mixed = OwnMusic.event(id, original);
        if (mixed != original) cir.setReturnValue(mixed);
    }
}
