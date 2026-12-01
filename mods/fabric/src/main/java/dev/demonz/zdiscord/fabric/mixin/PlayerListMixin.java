package dev.demonz.zdiscord.fabric.mixin;

import dev.demonz.zdiscord.modshared.ModServerPlatform;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

@Mixin(PlayerList.class)
public abstract class PlayerListMixin {

    @Shadow
    public abstract boolean isOp(NameAndId nameAndId);

    @Inject(method = "canPlayerLogin", at = @At("RETURN"), cancellable = true)
    private void zdiscord$checkLogin(SocketAddress address, NameAndId nameAndId,
                                     CallbackInfoReturnable<Component> cir) {
        if (cir.getReturnValue() != null || nameAndId == null) return;
        ModServerPlatform platform = ModServerPlatform.active();
        if (platform == null) return;
        Component denied = platform.preLoginCheck(nameAndId.id(), nameAndId.name(), isOp(nameAndId));
        if (denied != null) cir.setReturnValue(denied);
    }
}
