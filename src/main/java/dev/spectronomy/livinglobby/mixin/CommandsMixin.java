package dev.spectronomy.livinglobby.mixin;

import com.mojang.brigadier.ParseResults;
import dev.spectronomy.livinglobby.Lobby;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** a muted player's /me, /msg and the like go nowhere (Lobby.blocksCommand), on either loader */
@Mixin(Commands.class)
abstract class CommandsMixin {
    //? if <1.21 {
    /*@Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
    private void livinglobby$muted(ParseResults<CommandSourceStack> parse, String command, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> ci) {
        if (Lobby.blocksCommand(parse)) ci.setReturnValue(0);
    }
    *///?} else if <26.4 {
    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
    private void livinglobby$muted(ParseResults<CommandSourceStack> parse, String command, CallbackInfo ci) {
        if (Lobby.blocksCommand(parse)) ci.cancel();
    }
    //?} else {
    /*// 26.x: static, and the parse is its own type: the command's first word says which
    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
    private static void livinglobby$muted(CommandSourceStack source, net.minecraft.commands.ParseBox.Result parse, String command, CallbackInfo ci) {
        if (Lobby.blocksCommand(source, command)) ci.cancel();
    }
    *///?}
}
