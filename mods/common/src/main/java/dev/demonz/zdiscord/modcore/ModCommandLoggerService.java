package dev.demonz.zdiscord.modcore;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ModCommandLoggerService {

    private static final Set<String> SENSITIVE_COMMANDS = Set.of(
            "login", "register", "changepassword", "password", "lpc", "lac",
            "authme", "premium", "license", "token", "secret");

    private final ModRuntime runtime;
    private volatile boolean enabled;
    private volatile String channelId = "";
    private volatile List<String> watchedCommands = List.of();
    private volatile List<String> criticalCommands = List.of();

    public ModCommandLoggerService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public void reload() {
        ModConfig config = runtime.config();
        enabled = config.getBoolean("command-logger.enabled", true);
        channelId = config.getString("command-logger.channel", "").trim();
        watchedCommands = List.copyOf(config.getStringList("command-logger.watched-commands"));
        criticalCommands = List.copyOf(config.getStringList("command-logger.critical-commands"));
    }

    public void onCommand(String playerName, String rawCommand) {
        if (!enabled || channelId.isEmpty() || channelId.startsWith("YOUR_")
                || !runtime.bot().isConnected() || rawCommand == null) {
            return;
        }
        String full = rawCommand.startsWith("/") ? rawCommand.substring(1).trim() : rawCommand.trim();
        if (full.isEmpty()) return;
        int space = full.indexOf(' ');
        String base = (space < 0 ? full : full.substring(0, space)).toLowerCase(Locale.ROOT);
        String name = base.substring(base.lastIndexOf(':') + 1);
        boolean critical = criticalCommands.stream().anyMatch(c -> matches(c, base, name));
        boolean watched = critical || watchedCommands.stream().anyMatch(c -> matches(c, base, name));
        if (!watched) return;
        String display = space >= 0 && SENSITIVE_COMMANDS.contains(name)
                ? base + " <redacted>" : full;
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("Command Log")
                .setColor(critical ? 0xE74C3C : 0xF39C12)
                .addField("Player", playerName == null ? "Unknown" : playerName, true)
                .addField("Severity", critical ? "CRITICAL" : "WATCHED", true)
                .addField("Command", "`/" + ModColorUtil.limit(display, 900) + "`", false)
                .setFooter("ZDiscord security")
                .setTimestamp(Instant.now());
        TextChannel channel = runtime.bot().channelById(channelId);
        if (channel != null) {
            channel.sendMessageEmbeds(embed.build()).queue(ignored -> { }, err -> { });
        }
    }

    private static boolean matches(String configured, String fullName, String commandName) {
        if (configured == null || configured.isBlank()) return false;
        String target = configured.trim().toLowerCase(Locale.ROOT);
        return target.equals(fullName) || target.equals(commandName);
    }
}
