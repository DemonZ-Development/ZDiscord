package dev.demonz.zdiscord.api.events;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public class ZDiscordChatEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    public enum Direction {
        MINECRAFT_TO_DISCORD,
        DISCORD_TO_MINECRAFT
    }

    private final Direction direction;
    private final Player player;
    private final String discordUserId;
    private String message;
    private boolean cancelled;

    public ZDiscordChatEvent(Direction direction, Player player, String discordUserId, String message) {
        super(org.bukkit.Bukkit.getServer() != null && !org.bukkit.Bukkit.isPrimaryThread());
        this.direction = direction;
        this.player = player;
        this.discordUserId = discordUserId;
        this.message = message;
    }

    public Direction getDirection() { return direction; }
    public Player getPlayer() { return player; }
    public String getDiscordUserId() { return discordUserId; }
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
