package dev.demonz.zdiscord.fabric.mixin;

import dev.demonz.zdiscord.modshared.ModServerPlatform;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

    @Inject(method = "getTabListDisplayName", at = @At("HEAD"), cancellable = true)
    private void zdiscord$tabListName(CallbackInfoReturnable<Component> cir) {
        ModServerPlatform platform = ModServerPlatform.active();
        if (platform == null) return;
        Component override = platform.tabListName((ServerPlayer) (Object) this);
        if (override != null) cir.setReturnValue(override);
    }
}
