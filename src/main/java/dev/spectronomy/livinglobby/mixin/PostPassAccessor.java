package dev.spectronomy.livinglobby.mixin;

import net.minecraft.client.renderer.PostPass;
import org.spongepowered.asm.mixin.Mixin;
//? if >=1.21.11 {
/*import com.mojang.renderpearl.api.buffers.GpuBuffer;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.Map;
*///?}

/** 26.x: a post pass's uniform buffers, for the photo's look to put its numbers in (client/Photo) */
@Mixin(PostPass.class)
public interface PostPassAccessor {
    //? if >=1.21.11 {
    /*@Accessor("customUniforms")
    Map<String, GpuBuffer> livinglobby$uniforms();
    *///?}
}
