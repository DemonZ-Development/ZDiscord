package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.discord.PanelMessage;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class ModPerformanceService {

    private static final int HISTORY_SIZE = 30;
    private static final String SPARK_BLOCKS = "\u2581\u2582\u2583\u2584\u2585\u2586\u2587\u2588";

    private final ModRuntime runtime;
    private final Deque<Double> tpsHistory = new ArrayDeque<>(HISTORY_SIZE);
    private final Deque<Integer> memoryHistory = new ArrayDeque<>(HISTORY_SIZE);
    private PanelMessage panel;
    private ScheduledFuture<?> task;
    private volatile boolean running;

    public ModPerformanceService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void start() {
        stopTask();
        if (!runtime.config().getBoolean("performance.enabled", true)) {
            running = false;
            return;
        }
        running = true;
        if (panel == null) {
            panel = new PanelMessage(
                    runtime.storage().loadRootValue("performance_data.yml", "performance-message-id"),
                    id -> runtime.storage().saveRootValue("performance_data.yml", "performance-message-id", id),
                    msg -> runtime.logger().fine(msg));
        }
        long interval = Math.max(2L, runtime.config().getInt("performance.update-interval", 60));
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
        TextChannel channel = runtime.bot().channel("channels.performance");
        if (channel == null) return;
        ModServerAdapter adapter = runtime.adapter();
        double[] tps = adapter == null ? new double[]{20.0, 20.0, 20.0} : adapter.tpsHistory();
        Runtime jvm = Runtime.getRuntime();
        long usedMb = (jvm.totalMemory() - jvm.freeMemory()) / 1024 / 1024;
        long maxMb = jvm.maxMemory() / 1024 / 1024;
        int memPercent = maxMb > 0 ? (int) ((usedMb * 100.0) / maxMb) : 0;

        String tpsSpark;
        String memSpark;
        synchronized (this) {
            tpsHistory.addLast(tps[0]);
            memoryHistory.addLast(memPercent);
            if (tpsHistory.size() > HISTORY_SIZE) tpsHistory.pollFirst();
            if (memoryHistory.size() > HISTORY_SIZE) memoryHistory.pollFirst();
            tpsSpark = sparkline(tpsHistory.stream().mapToDouble(Double::doubleValue).toArray(), 20.0);
            memSpark = sparkline(memoryHistory.stream().mapToDouble(Integer::doubleValue).toArray(), 100.0);
        }

        double tpsWarning = runtime.config().getDouble("performance.tps-warning", 18.0);
        double tpsCritical = runtime.config().getDouble("performance.tps-critical", 15.0);
        int memWarning = runtime.config().getInt("performance.memory-warning", 80);

        int color;
        String health;
        if (tps[0] >= tpsWarning && memPercent < memWarning) {
            color = 0x2ECC71;
            health = "Healthy";
        } else if (tps[0] >= tpsCritical && memPercent < 90) {
            color = 0xF1C40F;
            health = "Warning";
        } else {
            color = 0xE74C3C;
            health = "Critical";
        }

        String avatar = runtime.bot().getJda() != null
                ? runtime.bot().getJda().getSelfUser().getEffectiveAvatarUrl() : null;
        int players = adapter == null ? 0 : adapter.onlineCount();
        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor("Server Performance", null, avatar)
                .setTitle(health)
                .setColor(color)
                .addField("TPS (1m / 5m / 15m)",
                        String.format(Locale.ROOT, "`%.2f` / `%.2f` / `%.2f`", tps[0], tps[1], tps[2]), true)
                .addField("Memory",
                        String.format(Locale.ROOT, "`%dMB` / `%dMB` (%d%%)", usedMb, maxMb, memPercent), true)
                .addField("Players / Threads", players + " / " + Thread.activeCount(), true)
                .addField("TPS History",
                        tpsSpark.isEmpty() ? "*Collecting...*" : "`" + tpsSpark + "` *20.0*", false)
                .addField("Memory History",
                        memSpark.isEmpty() ? "*Collecting...*" : "`" + memSpark + "` *100%*", false)
                .setTimestamp(Instant.now());

        if (tps[0] < tpsCritical) embed.addField("Alert", "TPS is critically low.", false);
        if (memPercent >= 90) embed.addField("Alert", "Memory usage is critically high.", false);
        panel.update(channel, List.of(embed.build()));
    }

    static String sparkline(double[] values, double max) {
        if (values.length == 0) return "";
        StringBuilder out = new StringBuilder(values.length);
        for (double value : values) {
            double ratio = max > 0 ? Math.max(0.0, Math.min(1.0, value / max)) : 0.0;
            int idx = (int) Math.round(ratio * (SPARK_BLOCKS.length() - 1));
            out.append(SPARK_BLOCKS.charAt(idx));
        }
        return out.toString();
    }
}
