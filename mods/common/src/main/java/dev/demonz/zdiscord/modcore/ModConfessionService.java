package dev.demonz.zdiscord.modcore;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public final class ModConfessionService {

    private static final String TITLE = "A new confession";
    private static final int MAX_LENGTH = 1500;

    private final ModRuntime runtime;
    private final ConcurrentHashMap<String, Long> cooldowns = new ConcurrentHashMap<>();
    private final AtomicInteger counter = new AtomicInteger();

    public ModConfessionService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public void postFromDiscord(SlashCommandInteractionEvent event, String message) {
        post("discord:" + event.getUser().getId(), message,
                reply -> event.reply(reply).setEphemeral(true).queue());
    }

    public void postFromMinecraft(UUID playerId, String message) {
        post("minecraft:" + playerId, message, reply -> {
            ModServerAdapter adapter = runtime.adapter();
            if (adapter != null) adapter.sendToPlayer(playerId, "§bZDiscord §8> §7" + reply);
        });
    }

    private void post(String key, String message, Consumer<String> reply) {
        if (!runtime.bot().isConnected()) {
            reply.accept("Confessions are unavailable because the Discord bot is not connected.");
            return;
        }
        String channelId = runtime.config().getString("channels.confessions", "").trim();
        if (channelId.isEmpty() || channelId.startsWith("YOUR_")) {
            reply.accept("Confessions are disabled on this server (no channels.confessions is configured).");
            return;
        }
        TextChannel channel = runtime.bot().channelById(channelId);
        if (channel == null) {
            reply.accept("Confessions are disabled on this server (the configured channel could not be found).");
            return;
        }
        String cleaned = message == null ? "" : message.trim();
        if (cleaned.isEmpty()) {
            reply.accept("Usage: /confess <message>");
            return;
        }
        if (cleaned.length() > MAX_LENGTH) {
            reply.accept("Your confession is too long (max " + MAX_LENGTH + " characters).");
            return;
        }
        long cooldownMs = runtime.config().getInt("confessions.cooldown", 300) * 1000L;
        long now = System.currentTimeMillis();
        if (cooldowns.size() > 1000) {
            cooldowns.values().removeIf(t -> now - t >= cooldownMs);
        }
        Long last = cooldowns.get(key);
        if (last != null && now - last < cooldownMs) {
            long remaining = Math.max(1L, (cooldownMs - (now - last) + 999L) / 1000L);
            reply.accept("You can confess again in " + remaining + " seconds.");
            return;
        }
        String handle = "Confessor #" + counter.incrementAndGet();
        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor(TITLE, null, null)
                .setDescription(ModColorUtil.toDiscordMarkdown(cleaned))
                .setColor(ModColorUtil.parseHex(runtime.config().getString("confessions.color", "#9B59B6")))
                .setFooter(handle + "  \u00b7  posted at", null)
                .setTimestamp(Instant.now());
        channel.sendMessageEmbeds(embed.build()).queue(
                success -> {
                    cooldowns.put(key, now);
                    reply.accept("Your confession was posted anonymously.");
                },
                error -> reply.accept("Failed to post your confession: " + error.getMessage()));
    }
}
