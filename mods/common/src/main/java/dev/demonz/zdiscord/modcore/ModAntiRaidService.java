package dev.demonz.zdiscord.modcore;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

import java.awt.Color;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ModAntiRaidService {

    private final ModRuntime runtime;
    private final Deque<Long> recentJoins = new ArrayDeque<>();
    private final AtomicBoolean lockdownActive = new AtomicBoolean(false);
    private volatile boolean enabled;
    private ScheduledFuture<?> cleanupTask;
    private ScheduledFuture<?> autoLiftTask;

    public ModAntiRaidService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void start() {
        stopTasks();
        enabled = runtime.config().getBoolean("anti-raid.enabled", true);
        if (!enabled) return;
        cleanupTask = runtime.scheduleAtFixedRate(this::pruneJoins, 10L, 10L, TimeUnit.SECONDS);
    }

    public synchronized void reload() {
        start();
    }

    public synchronized void shutdown() {
        enabled = false;
        stopTasks();
    }

    private void stopTasks() {
        if (cleanupTask != null) {
            cleanupTask.cancel(false);
            cleanupTask = null;
        }
        cancelAutoLift();
    }

    private void cancelAutoLift() {
        if (autoLiftTask != null) {
            autoLiftTask.cancel(false);
            autoLiftTask = null;
        }
    }

    private void pruneJoins() {
        long windowMs = runtime.config().getInt("anti-raid.time-window", 30) * 1000L;
        long cutoff = System.currentTimeMillis() - windowMs;
        synchronized (recentJoins) {
            while (!recentJoins.isEmpty() && recentJoins.peekFirst() < cutoff) {
                recentJoins.pollFirst();
            }
        }
    }

    public String checkPreLogin(UUID playerId, boolean isAdmin) {
        if (!enabled || isAdmin) return null;
        ModServerAdapter adapter = runtime.adapter();
        if (adapter != null && playerId != null && adapter.hasPermission(playerId, "zdiscord.bypass.antiraid")) {
            return null;
        }
        if (lockdownActive.get() && runtime.config().getBoolean("anti-raid.lockdown.kick-new-joins", true)) {
            return ModMessages.translateLegacy(runtime.config().getString(
                    "anti-raid.lockdown.kick-message", runtime.messages().get("lockdown-kick")));
        }
        return null;
    }

    public boolean onPlayerJoin(UUID playerId) {
        if (!enabled) return false;
        ModServerAdapter adapter = runtime.adapter();
        if (adapter != null && adapter.hasPermission(playerId, "zdiscord.bypass.antiraid")) {
            return false;
        }
        if (lockdownActive.get() && runtime.config().getBoolean("anti-raid.lockdown.kick-new-joins", true)) {
            if (adapter != null) {
                String kickMsg = ModMessages.translateLegacy(runtime.config().getString(
                        "anti-raid.lockdown.kick-message", runtime.messages().get("lockdown-kick")));
                adapter.kickPlayer(playerId, kickMsg);
            }
            return true;
        }
        long now = System.currentTimeMillis();
        int maxJoins = runtime.config().getInt("anti-raid.max-joins", 10);
        int timeWindow = runtime.config().getInt("anti-raid.time-window", 30);
        boolean raidDetected;
        synchronized (recentJoins) {
            recentJoins.addLast(now);
            long cutoff = now - (timeWindow * 1000L);
            long count = recentJoins.stream().filter(t -> t >= cutoff).count();
            raidDetected = count >= maxJoins;
        }
        if (raidDetected) enableLockdown();
        return false;
    }

    public synchronized void enableLockdown() {
        if (!lockdownActive.compareAndSet(false, true)) return;
        runtime.logger().warning("Anti-raid lockdown enabled; possible raid detected.");
        ModServerAdapter adapter = runtime.adapter();
        if (adapter != null) {
            adapter.broadcastChat(runtime.messages().get("lockdown-enabled"));
        }
        if (runtime.config().getBoolean("anti-raid.lockdown.notify-staff", true)) {
            TextChannel channel = resolveEventChannel();
            if (channel != null) {
                int recent;
                synchronized (recentJoins) {
                    recent = recentJoins.size();
                }
                channel.sendMessageEmbeds(new EmbedBuilder()
                        .setTitle("Raid detected - server lockdown")
                        .setDescription("A possible raid has been detected. The server is now in lockdown. "
                                + "New joins will be kicked until the lockdown is lifted.")
                        .setColor(new Color(0xE74C3C))
                        .addField("Recent joins", String.valueOf(recent), true)
                        .setTimestamp(Instant.now())
                        .build()).queue(ignored -> { }, err -> { });
            }
        }
        int autoLift = runtime.config().getInt("anti-raid.lockdown.auto-lift", 300);
        if (autoLift > 0) {
            cancelAutoLift();
            autoLiftTask = runtime.scheduleOnce(this::disableLockdown, autoLift, TimeUnit.SECONDS);
        }
    }

    public synchronized void disableLockdown() {
        cancelAutoLift();
        if (!lockdownActive.compareAndSet(true, false)) return;
        runtime.logger().info("Anti-raid lockdown lifted.");
        ModServerAdapter adapter = runtime.adapter();
        if (adapter != null) {
            adapter.broadcastChat(runtime.messages().get("lockdown-disabled"));
        }
        TextChannel channel = resolveEventChannel();
        if (channel != null) {
            channel.sendMessageEmbeds(new EmbedBuilder()
                    .setTitle("Lockdown lifted")
                    .setDescription("The server lockdown has been lifted. Normal operations resumed.")
                    .setColor(new Color(0x2ECC71))
                    .setTimestamp(Instant.now())
                    .build()).queue(ignored -> { }, err -> { });
        }
        synchronized (recentJoins) {
            recentJoins.clear();
        }
    }

    public String toggleLockdown() {
        if (lockdownActive.get()) {
            disableLockdown();
            return runtime.messages().get("lockdown-disabled");
        }
        enableLockdown();
        return runtime.messages().get("lockdown-enabled");
    }

    public boolean isLockdownActive() {
        return lockdownActive.get();
    }

    private TextChannel resolveEventChannel() {
        TextChannel channel = runtime.bot().channel("channels.events");
        return channel != null ? channel : runtime.bot().channel("channels.chat");
    }
}
