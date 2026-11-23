package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.discord.PanelMessage;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

import java.awt.Color;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class ModStatusService {

    private static final int BAR_LENGTH = 14;
    private static final int PLAYER_LIST_MAX = 12;

    private final ModRuntime runtime;
    private PanelMessage panel;
    private ScheduledFuture<?> task;
    private volatile boolean running;

    public ModStatusService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void start() {
        stopTask();
        if (!runtime.config().getBoolean("status.enabled", true)) {
            running = false;
            return;
        }
        running = true;
        if (panel == null) {
            panel = new PanelMessage(
                    runtime.storage().loadRootValue("status_data.yml", "status-message-id"),
                    id -> runtime.storage().saveRootValue("status_data.yml", "status-message-id", id),
                    msg -> runtime.logger().fine(msg));
        }
        long interval = Math.max(2L, runtime.config().getInt("status.update-interval", 30));
        task = runtime.scheduleAtFixedRate(this::update, 5L, interval, TimeUnit.SECONDS);
    }

    public synchronized void reload() {
        start();
    }

    public synchronized void shutdown() {
        running = false;
        stopTask();
        String messageId = panel == null ? null : panel.messageId();
        if (panel != null) panel.stop();
        if (messageId == null || messageId.isBlank() || !runtime.bot().isConnected()) return;
        TextChannel channel = runtime.bot().channel("channels.status");
        if (channel == null) return;
        int max = runtime.adapter() == null ? 0 : runtime.adapter().maxPlayers();
        channel.editMessageEmbedsById(messageId, buildEmbed(false, 0, max, 0.0, List.of()))
                .queue(ignored -> { }, error -> runtime.logger().fine("Offline status edit failed: "
                        + error.getMessage()));
    }

    private void stopTask() {
        if (task != null) {
            task.cancel(false);
            task = null;
        }
    }

    private void update() {
        if (!running || !runtime.bot().isConnected()) return;
        TextChannel channel = runtime.bot().channel("channels.status");
        if (channel == null) return;
        ModServerAdapter adapter = runtime.adapter();
        int online = adapter == null ? 0 : adapter.onlineCount();
        int max = adapter == null ? 0 : adapter.maxPlayers();
        double tps = adapter == null ? 20.0 : adapter.tps();
        List<ModServerAdapter.OnlinePlayer> players = adapter == null ? List.of() : adapter.onlinePlayers();
        panel.update(channel, List.of(buildEmbed(true, online, max, tps, players)));
    }

    private MessageEmbed buildEmbed(boolean online, int onlineCount, int maxCount, double tps,
                                    List<ModServerAdapter.OnlinePlayer> players) {
        ModConfig config = runtime.config();
        String title = config.getString("status.embed.title", "Server Status");
        String serverIp = config.getString("status.embed.server-ip", "play.yourserver.com");
        int interval = config.getInt("status.update-interval", 30);
        boolean showPlayers = config.getBoolean("status.embed.show-players", true);
        boolean showTps = config.getBoolean("status.embed.show-tps", true);
        boolean showMemory = config.getBoolean("status.embed.show-memory", true);
        double tpsWarning = config.getDouble("performance.tps-warning", 18.0);
        double tpsCritical = config.getDouble("performance.tps-critical", 15.0);

        Runtime jvm = Runtime.getRuntime();
        long usedMb = (jvm.totalMemory() - jvm.freeMemory()) / 1024 / 1024;
        long maxMb = jvm.maxMemory() / 1024 / 1024;
        int memPercent = maxMb > 0 ? (int) ((usedMb * 100.0) / maxMb) : 0;

        Color color;
        if (!online || tps < tpsCritical || memPercent >= 90) {
            color = new Color(0xE74C3C);
        } else if (tps < tpsWarning || memPercent >= 75) {
            color = new Color(0xF39C12);
        } else {
            color = ModColorUtil.parseHex(config.getString("status.embed.color", "#5865F2"));
        }

        String guildIcon = guildIcon();
        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor(serverIp == null || serverIp.isBlank() ? "Minecraft Server" : serverIp,
                        null, guildIcon)
                .setTitle(title == null || title.isBlank()
                        ? (online ? "Server Online" : "Server Offline")
                        : title + (online ? "" : " — Offline"))
                .setColor(color)
                .setThumbnail(guildIcon)
                .addField("Status", online ? "Online" : "Offline", true);

        if (online) {
            if (showPlayers) {
                embed.addField("Players", "**" + onlineCount + "** / " + maxCount
                        + "\n`" + bar(onlineCount, maxCount) + "`", true);
            }
            if (showTps) {
                embed.addField("TPS", "`" + String.format(Locale.ROOT, "%.1f", tps) + "` / 20.0"
                        + (tps >= tpsWarning ? " (healthy)"
                        : tps >= tpsCritical ? " (warning)" : " (critical)"), true);
            }
            if (showMemory) {
                embed.addField("Memory", String.format(Locale.ROOT, "`%dMB` / `%dMB` (%d%%)\n`%s`",
                        usedMb, maxMb, memPercent, bar(memPercent, 100)), false);
            }
            if (showPlayers && !players.isEmpty()) {
                StringBuilder list = new StringBuilder();
                int shown = Math.min(PLAYER_LIST_MAX, players.size());
                for (int i = 0; i < shown; i++) {
                    if (i > 0) list.append("\n");
                    list.append("`").append(players.get(i).name()).append("`");
                }
                if (players.size() > PLAYER_LIST_MAX) {
                    list.append("\n*...and ").append(players.size() - PLAYER_LIST_MAX).append(" more*");
                }
                embed.addField("Online Players", list.toString(), false);
            }
        }
        return embed.setFooter("Auto-updates every " + interval + "s \u2022 ZDiscord")
                .setTimestamp(Instant.now())
                .build();
    }

    private String guildIcon() {
        Guild guild = runtime.bot().guild();
        if (guild == null || guild.getIconUrl() == null) return null;
        String url = guild.getIconUrl();
        int q = url.indexOf('?');
        return (q >= 0 ? url.substring(0, q) : url) + "?size=256";
    }

    private static String bar(int value, int max) {
        if (max <= 0) return "\u2591".repeat(BAR_LENGTH);
        int filled = (int) Math.round((Math.max(0, Math.min(max, value)) / (double) max) * BAR_LENGTH);
        return "\u2588".repeat(filled) + "\u2591".repeat(BAR_LENGTH - filled);
    }
}
