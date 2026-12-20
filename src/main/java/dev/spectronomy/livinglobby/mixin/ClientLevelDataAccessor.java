package dev.spectronomy.livinglobby.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** hardcore as the client knows it (the hearts, the death screen): it comes once with the login, the lobby can change it after */
@Mixin(ClientLevel.ClientLevelData.class)
public interface ClientLevelDataAccessor {
    @Mutable
    @Accessor("hardcore")
    void livinglobby$setHardcore(boolean hardcore);
}
