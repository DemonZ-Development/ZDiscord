package dev.demonz.zdiscord.neoforge;

import dev.demonz.zdiscord.modshared.ModServerPlatform;
import dev.demonz.zdiscord.modshared.VersionCompat;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("zdiscord")
public final class ZDiscordNeoForge extends ModServerPlatform {

    public ZDiscordNeoForge() {
        super("NeoForge",
                net.minecraft.SharedConstants.getCurrentVersion().name(),
                ModList.get().getModContainerById("zdiscord")
                        .map(container -> container.getModInfo().getVersion().toString())
                        .orElse("unknown"),
                FMLPaths.CONFIGDIR.get());
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::serverStarted);
        NeoForge.EVENT_BUS.addListener(this::serverStopping);
        NeoForge.EVENT_BUS.addListener(this::serverTick);
        NeoForge.EVENT_BUS.addListener(this::chatMessage);
        NeoForge.EVENT_BUS.addListener(this::loggedIn);
        NeoForge.EVENT_BUS.addListener(this::loggedOut);
        NeoForge.EVENT_BUS.addListener(this::death);
        NeoForge.EVENT_BUS.addListener(this::advancementGranted);
        NeoForge.EVENT_BUS.addListener(this::commandExecutedEvent);
        NeoForge.EVENT_BUS.addListener(this::spawnFinalized);
        NeoForge.EVENT_BUS.addListener(this::tabListFormat);
        logger.info("ZDiscord NeoForge mod initialized.");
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

    private void serverTick(ServerTickEvent.Post event) {
        ticked();
    }

    private void chatMessage(ServerChatEvent event) {
        if (chatCancelled(event.getPlayer(), event.getMessage().getString())) {
            event.setCanceled(true);
        }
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
        Object entity = event.getEntity();
        if (!(entity instanceof ServerPlayer player)) return;
        var holder = event.getAdvancement();
        String title = holder.value().display().map(VersionCompat::displayTitle).orElse("");
        advancement(player, title, holder.id().toString());
    }

    private void commandExecutedEvent(CommandEvent event) {
        CommandEventBridge.dispatch(event, this);
    }

    private void spawnFinalized(FinalizeSpawnEvent event) {
        if (EntitySpawnReason.isSpawner(event.getSpawnType())) {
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
