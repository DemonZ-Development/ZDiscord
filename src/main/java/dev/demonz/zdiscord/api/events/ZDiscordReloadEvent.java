package dev.demonz.zdiscord.api.events;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public class ZDiscordReloadEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String version;
    private final String configVersion;

    public ZDiscordReloadEvent(String version, String configVersion) {
        super(org.bukkit.Bukkit.getServer() != null && !org.bukkit.Bukkit.isPrimaryThread());
        this.version = version;
        this.configVersion = configVersion;
    }

    public String getVersion() { return version; }
    public String getConfigVersion() { return configVersion; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
