package dev.demonz.zdiscord.api.events;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public class ZDiscordReadyEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String botName;
    private final int guildCount;

    public ZDiscordReadyEvent(String botName, int guildCount) {
        super(org.bukkit.Bukkit.getServer() != null && !org.bukkit.Bukkit.isPrimaryThread());
        this.botName = botName;
        this.guildCount = guildCount;
    }

    public String getBotName() { return botName; }
    public int getGuildCount() { return guildCount; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
