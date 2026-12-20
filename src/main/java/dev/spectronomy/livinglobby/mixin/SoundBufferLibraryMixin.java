package dev.spectronomy.livinglobby.mixin;

import dev.spectronomy.livinglobby.client.OwnMusic;
import net.minecraft.Util;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/** the player's own music (client/OwnMusic) comes off the disk, not out of the resource packs */
@Mixin(SoundBufferLibrary.class)
abstract class SoundBufferLibraryMixin {
    @Inject(method = "getStream", at = @At("HEAD"), cancellable = true)
    private void livinglobby$ownMusic(ResourceLocation path, boolean looping, CallbackInfoReturnable<CompletableFuture<AudioStream>> cir) {
        Path file = OwnMusic.file(path);
        if (file != null) cir.setReturnValue(CompletableFuture.supplyAsync(() -> OwnMusic.stream(file, looping), Util.nonCriticalIoPool()));
    }
}
