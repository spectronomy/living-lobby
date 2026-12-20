package dev.spectronomy.livinglobby.mixin;

import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** the world's settings, hardcore among them: the game only ever sets that when the world is made (Lobby's rules) */
@Mixin(PrimaryLevelData.class)
public interface PrimaryLevelDataAccessor {
    @Accessor("settings")
    LevelSettings livinglobby$getSettings();

    @Accessor("settings")
    void livinglobby$setSettings(LevelSettings settings);
}
