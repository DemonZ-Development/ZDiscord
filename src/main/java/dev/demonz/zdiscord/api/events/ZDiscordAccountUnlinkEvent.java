package dev.demonz.zdiscord.api.events;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.UUID;

public class ZDiscordAccountUnlinkEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerUUID;
    private final String discordId;

    public ZDiscordAccountUnlinkEvent(UUID playerUUID, String discordId) {
        super(org.bukkit.Bukkit.getServer() != null && !org.bukkit.Bukkit.isPrimaryThread());
        this.playerUUID = playerUUID;
        this.discordId = discordId;
    }

    public UUID getPlayerUUID() { return playerUUID; }
    public String getDiscordId() { return discordId; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
