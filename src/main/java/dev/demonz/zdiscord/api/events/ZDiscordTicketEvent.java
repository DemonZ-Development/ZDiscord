package dev.demonz.zdiscord.api.events;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.UUID;

public class ZDiscordTicketEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    public enum Action {
        OPEN,
        CLOSE
    }

    private final Action action;
    private final String channelId;
    private final String discordId;
    private final UUID playerUUID;
    private final String subject;

    public ZDiscordTicketEvent(Action action, String channelId, String discordId, UUID playerUUID,
                               String subject) {
        super(org.bukkit.Bukkit.getServer() != null && !org.bukkit.Bukkit.isPrimaryThread());
        this.action = action;
        this.channelId = channelId;
        this.discordId = discordId;
        this.playerUUID = playerUUID;
        this.subject = subject;
    }

    public Action getAction() { return action; }
    public String getChannelId() { return channelId; }
    public String getDiscordId() { return discordId; }
    public UUID getPlayerUUID() { return playerUUID; }
    public String getSubject() { return subject; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
