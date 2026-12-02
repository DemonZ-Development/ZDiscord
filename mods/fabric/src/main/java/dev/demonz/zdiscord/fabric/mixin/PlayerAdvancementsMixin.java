package dev.demonz.zdiscord.fabric.mixin;

import dev.demonz.zdiscord.modshared.ModServerPlatform;
import dev.demonz.zdiscord.modshared.VersionCompat;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {

    @Shadow
    private ServerPlayer player;

    @Shadow
    public abstract AdvancementProgress getOrStartProgress(AdvancementHolder holder);

    @Inject(method = "award", at = @At("RETURN"))
    private void zdiscord$afterAward(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (!Boolean.TRUE.equals(cir.getReturnValue()) || holder == null || player == null) return;
        if (!getOrStartProgress(holder).isDone()) return;
        ModServerPlatform platform = ModServerPlatform.active();
        if (platform == null) return;
        String title = holder.value().display().map(VersionCompat::displayTitle).orElse("");
        platform.advancement(player, title, holder.id().toString());
    }
}
