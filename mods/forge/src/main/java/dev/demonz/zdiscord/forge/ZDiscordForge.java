package dev.demonz.zdiscord.forge;

import dev.demonz.zdiscord.modshared.ModServerPlatform;
import dev.demonz.zdiscord.modshared.VersionCompat;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod("zdiscord")
public final class ZDiscordForge extends ModServerPlatform {

    public ZDiscordForge() {
        super("Forge",
                SharedConstants.getCurrentVersion().name(),
                ModList.getModContainerById("zdiscord")
                        .map(container -> container.getModInfo().getVersion().toString())
                        .orElse("unknown"),
                FMLPaths.CONFIGDIR.get());
        RegisterCommandsEvent.BUS.addListener(this::commands);
        ServerStartedEvent.BUS.addListener(this::serverStarted);
        ServerStoppingEvent.BUS.addListener(this::serverStopping);
        TickEvent.ServerTickEvent.Post.BUS.addListener(this::serverTick);
        ServerChatEvent.BUS.addListener(this::chatMessage);
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(this::loggedIn);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(this::loggedOut);
        LivingDeathEvent.BUS.addListener(this::death);
        AdvancementEvent.AdvancementEarnEvent.BUS.addListener(this::advancementGranted);
        CommandEvent.BUS.addListener(this::commandExecutedEvent);
        MobSpawnEvent.FinalizeSpawn.BUS.addListener(this::spawnFinalized);
        PlayerEvent.TabListNameFormat.BUS.addListener(this::tabListFormat);
        logger.info("ZDiscord Forge mod initialized.");
    }

    private void commands(RegisterCommandsEvent event) {
        registerCommands(event.getDispatcher());
    }

    private void serverStarted(ServerStartedEvent event) {
        started(event.getServer());
    }

    private void serverStopping(ServerStoppingEvent event) {
        stopping();
    }

    private void serverTick(TickEvent.ServerTickEvent.Post event) {
        ticked();
    }

    private boolean chatMessage(ServerChatEvent event) {
        return chatCancelled(event.getPlayer(), event.getMessage().getString());
    }

    private void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean isOp = bridge().server() != null
                && bridge().server().getPlayerList().isOp(player.nameAndId());
        Component deny = preLoginCheck(player.getUUID(), player.getName().getString(), isOp);
        if (deny != null && player.connection != null) {
            player.connection.disconnect(deny);
            return;
        }
        joined(player);
    }

    private void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            left(player);
        }
    }

    private void death(LivingDeathEvent event) {
        entityKilled(event.getEntity(), event.getSource());
    }

    private void advancementGranted(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var holder = event.getAdvancement();
        String title = holder.value().display().map(VersionCompat::displayTitle).orElse("");
        advancement(player, title, holder.id().toString());
    }

    private void commandExecutedEvent(CommandEvent event) {
        CommandEventBridge.dispatch(event, this);
    }

    private void spawnFinalized(MobSpawnEvent.FinalizeSpawn event) {
        if (EntitySpawnReason.isSpawner(event.getSpawnReason())) {
            event.getEntity().addTag(SPAWNER_TAG);
        }
    }

    private void tabListFormat(PlayerEvent.TabListNameFormat event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Component override = tabListName(player);
            if (override != null) event.setDisplayName(override);
        }
    }
}
