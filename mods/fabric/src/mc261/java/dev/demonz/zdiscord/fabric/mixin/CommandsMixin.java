package dev.demonz.zdiscord.fabric.mixin;

import com.mojang.brigadier.ParseResults;
import dev.demonz.zdiscord.modshared.ModServerPlatform;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public abstract class CommandsMixin {

    @Inject(method = "performCommand", at = @At("HEAD"))
    private static void zdiscord$onCommand(ParseResults<CommandSourceStack> parseResults,
                                           String command, CallbackInfo ci) {
        if (parseResults == null) return;
        CommandSourceStack source = parseResults.getContext().getSource();
        if (source == null || !(source.getEntity() instanceof ServerPlayer player)) return;
        ModServerPlatform platform = ModServerPlatform.active();
        if (platform == null) return;
        platform.commandExecuted(player.getName().getString(), command);
    }
}
