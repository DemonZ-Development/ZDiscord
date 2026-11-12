package dev.demonz.zdiscord.minecraft.listeners;

import dev.demonz.zdiscord.ZDiscord;
import dev.demonz.zdiscord.api.events.ZDiscordPlayerLinkEvent;
import dev.demonz.zdiscord.modules.RoleSyncModule;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public class RoleSyncListener implements Listener {

    private final ZDiscord plugin;

    public RoleSyncListener(ZDiscord plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerLink(ZDiscordPlayerLinkEvent event) {
        RoleSyncModule module = plugin.getRoleSyncModule();
        if (module != null) module.onPlayerLink(event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerJoin(PlayerJoinEvent event) {
        RoleSyncModule module = plugin.getRoleSyncModule();
        if (module != null) module.onPlayerJoin(event.getPlayer());
    }
}
