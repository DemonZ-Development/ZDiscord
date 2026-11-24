package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.discord.PanelMessage;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

import java.awt.Color;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class ModLiveStatsService {

    private static final int NAME_LIST_MAX = 15;

    private final ModRuntime runtime;
    private PanelMessage panel;
    private ScheduledFuture<?> task;
    private volatile boolean running;

    public ModLiveStatsService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void start() {
        stopTask();
        if (!runtime.config().getBoolean("live-stats.enabled", true)) {
            running = false;
            return;
        }
        running = true;
        if (panel == null) {
            panel = new PanelMessage(
                    runtime.storage().loadRootValue("live_stats_data.yml", "live-stats-message-id"),
                    id -> runtime.storage().saveRootValue("live_stats_data.yml", "live-stats-message-id", id),
                    msg -> runtime.logger().fine(msg));
        }
        long interval = Math.max(2L, runtime.config().getInt("live-stats.update-interval", 60));
        task = runtime.scheduleAtFixedRate(this::update, 10L, interval, TimeUnit.SECONDS);
    }

    public synchronized void reload() {
        start();
    }

    public synchronized void shutdown() {
        running = false;
        stopTask();
        if (panel != null) panel.stop();
    }

    private void stopTask() {
        if (task != null) {
            task.cancel(false);
            task = null;
        }
    }

    private void update() {
        if (!running || !runtime.bot().isConnected()) return;
        runtime.flushPlaytime();
        TextChannel channel = runtime.bot().channel("live-stats.channel");
        if (channel == null) return;
        panel.update(channel, List.of(buildEmbed().build()));
    }

    private EmbedBuilder buildEmbed() {
        ModServerAdapter adapter = runtime.adapter();
        double tps = adapter == null ? 20.0 : adapter.tps();
        boolean online = tps > 0.0;
        Runtime jvm = Runtime.getRuntime();
        long usedMb = (jvm.totalMemory() - jvm.freeMemory()) / 1024 / 1024;
        long maxMb = jvm.maxMemory() / 1024 / 1024;
        int memPercent = maxMb > 0 ? (int) ((usedMb * 100.0) / maxMb) : 0;
        int onlineCount = adapter == null ? 0 : adapter.onlineCount();
        int maxCount = adapter == null ? 0 : adapter.maxPlayers();

        double tpsWarning = runtime.config().getDouble("performance.tps-warning", 18.0);
        double tpsCritical = runtime.config().getDouble("performance.tps-critical", 15.0);
        Color color = tps >= tpsWarning && memPercent < 90 ? new Color(0x2ECC71)
                : tps >= tpsCritical ? new Color(0xF1C40F) : new Color(0xE74C3C);
        String serverIp = runtime.config().getString("status.embed.server-ip", "play.yourserver.com");
        Guild guild = runtime.bot().guild();
        String icon = guild != null && guild.getIconUrl() != null ? guild.getIconUrl() + "?size=64" : null;

        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor(online ? serverIp : serverIp + " (restarting)", null, icon)
                .setTitle("Live Server Stats")
                .setColor(color)
                .setTimestamp(Instant.now());

        if (!online) {
            return embed.setDescription("The server is offline or starting up.")
                    .setFooter("Auto-updates \u2022 ZDiscord");
        }

        embed.addField("Players", "**" + onlineCount + "** / " + maxCount, true)
                .addField("TPS", String.format(Locale.ROOT, "`%.1f`", tps)
                        + (tps >= tpsWarning ? " (healthy)"
                        : tps >= tpsCritical ? " (warning)" : " (critical)"), true)
                .addField("Memory", usedMb + "/" + maxMb + "MB (" + memPercent + "%)", true);

        String names = formatOnlineNames(adapter);
        if (!names.isEmpty()) embed.addField("Online Now", names, false);

        embed.addField("Top Kills", rankedLines("kills", 5), true)
                .addField("Most Playtime", rankedLines("playtime", 5), true);

        List<Map.Entry<UUID, Integer>> followed = runtime.storage().getTopFollowedPlayers(3);
        if (!followed.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < followed.size(); i++) {
                var entry = followed.get(i);
                if (i > 0) sb.append("\n");
                sb.append("**").append(runtime.resolveName(entry.getKey())).append("** \u2014 ")
                        .append(entry.getValue()).append(" follower")
                        .append(entry.getValue() == 1 ? "" : "s");
            }
            embed.addField("Most Followed", sb.toString(), true);
        }
        int interval = runtime.config().getInt("live-stats.update-interval", 60);
        return embed.setFooter("Auto-updates every " + interval + "s \u2022 ZDiscord");
    }

    private String rankedLines(String stat, int limit) {
        List<Map.Entry<UUID, Long>> top = runtime.leaderboard().getLeaderboard(stat, limit);
        if (top.isEmpty()) return "*no data yet*";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < top.size(); i++) {
            var entry = top.get(i);
            if (i > 0) sb.append("\n");
            sb.append("**").append(i + 1).append(".** ").append(runtime.resolveName(entry.getKey()));
            if ("playtime".equals(stat)) {
                long secs = entry.getValue();
                sb.append(" \u2014 ").append(secs / 3600).append("h").append((secs % 3600) / 60).append("m");
            } else {
                sb.append(" \u2014 ").append(entry.getValue());
            }
        }
        return sb.toString();
    }

    private static String formatOnlineNames(ModServerAdapter adapter) {
        if (adapter == null) return "*nobody online right now*";
        List<ModServerAdapter.OnlinePlayer> online = adapter.onlinePlayers();
        if (online.isEmpty()) return "*nobody online right now*";
        StringBuilder list = new StringBuilder();
        int shown = Math.min(NAME_LIST_MAX, online.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) list.append(", ");
            list.append("**").append(online.get(i).name()).append("**");
        }
        if (online.size() > shown) {
            list.append(" *and ").append(online.size() - shown).append(" more*");
        }
        return list.toString();
    }
}
