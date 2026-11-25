package dev.demonz.zdiscord.modcore;

import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ModStaffChatService {

    private final ModRuntime runtime;
    private final Set<UUID> toggled = ConcurrentHashMap.newKeySet();
    private volatile String channelId = "";

    public ModStaffChatService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public void reload() {
        channelId = runtime.config().getBoolean("staff-chat.enabled", true)
                ? runtime.config().getString("staff-chat.channel", "").trim()
                : "";
    }

    public boolean isToggled(UUID playerId) {
        return playerId != null && toggled.contains(playerId);
    }

    public boolean toggle(UUID playerId) {
        if (playerId == null) return false;
        if (toggled.add(playerId)) return true;
        toggled.remove(playerId);
        return false;
    }

    public void clearToggle(UUID playerId) {
        if (playerId != null) toggled.remove(playerId);
    }

    public void sendFromMinecraft(UUID playerId, String playerName, String message) {
        if (message == null || message.isBlank()) return;
        String clean = ModMessages.stripLegacy(message.trim());
        broadcastToStaff("\u00a73[SC] \u00a7b" + playerName + "\u00a78: \u00a7f" + clean);
        sendToDiscord(playerName, clean);
    }

    public boolean handleDiscordMessage(MessageReceivedEvent event) {
        String id = channelId;
        if (id.isEmpty() || id.startsWith("YOUR_") || !id.equals(event.getChannel().getId())) {
            return false;
        }
        if (event.getAuthor().isBot() || event.isWebhookMessage()) return true;
        String name = event.getMember() != null
                ? event.getMember().getEffectiveName()
                : event.getAuthor().getName();
        String msg = ModMessages.stripLegacy(event.getMessage().getContentDisplay());
        broadcastToStaff("\u00a73[SC] \u00a79" + name + "\u00a78: \u00a7f" + msg);
        return true;
    }

    private void sendToDiscord(String playerName, String message) {
        String id = channelId;
        if (id.isEmpty() || id.startsWith("YOUR_") || !runtime.bot().isConnected()) return;
        TextChannel channel = runtime.bot().channelById(id);
        if (channel == null) return;
        channel.sendMessage("[SC] **" + playerName + "**: " + message)
                .setAllowedMentions(Collections.emptyList())
                .queue(ignored -> { }, err -> { });
    }

    private void broadcastToStaff(String formatted) {
        ModServerAdapter adapter = runtime.adapter();
        if (adapter == null) return;
        for (ModServerAdapter.OnlinePlayer player : adapter.onlinePlayers()) {
            if (adapter.hasPermission(player.id(), "zdiscord.staffchat")) {
                adapter.sendToPlayer(player.id(), formatted);
            }
        }
    }

    public String channelId() {
        return channelId;
    }

    public void shutdown() {
        toggled.clear();
    }
}
