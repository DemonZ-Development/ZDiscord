package dev.demonz.zdiscord.api.events;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public class ZDiscordBroadcastEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String source;
    private String message;
    private boolean cancelled;

    public ZDiscordBroadcastEvent(String source, String message) {
        super(org.bukkit.Bukkit.getServer() != null && !org.bukkit.Bukkit.isPrimaryThread());
        this.source = source;
        this.message = message;
    }

    public String getSource() { return source; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { this.cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
