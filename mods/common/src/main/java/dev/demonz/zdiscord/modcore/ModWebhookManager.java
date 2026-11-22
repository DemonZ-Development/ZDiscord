package dev.demonz.zdiscord.modcore;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public final class ModWebhookManager {

    private static final Pattern FORBIDDEN_NAME = Pattern.compile("(?i)(discord|clyde)");
    private static final int MAX_SENDS_PER_WINDOW = 4;
    private static final long WINDOW_MS = 2_000L;
    private static final int MAX_PENDING_SENDS = 500;

    private final Logger logger;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();
    private final Map<String, String> webhookUrls = new ConcurrentHashMap<>();
    private final Object createLock = new Object();
    private final AtomicLong nextSlot = new AtomicLong(0);
    private final AtomicInteger pendingSends = new AtomicInteger();
    private final ScheduledExecutorService scheduler = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "ZDiscord-Mod-WebhookScheduler");
        thread.setDaemon(true);
        return thread;
    });
    private final ExecutorService workers = Executors.newFixedThreadPool(2, task -> {
        Thread thread = new Thread(task, "ZDiscord-Mod-WebhookWorker");
        thread.setDaemon(true);
        return thread;
    });
    private volatile boolean running = true;

    public ModWebhookManager(Logger logger) {
        this.logger = logger;
    }

    public String getOrCreateWebhookUrl(TextChannel channel) {
        if (!running || channel == null) return null;
        String existing = webhookUrls.get(channel.getId());
        if (existing != null) return existing;
        synchronized (createLock) {
            if (!running) return null;
            String cached = webhookUrls.get(channel.getId());
            if (cached != null) return cached;
            try {
                var webhooks = channel.retrieveWebhooks().complete();
                String url = webhooks.stream()
                        .filter(w -> "ZChat".equals(w.getName()))
                        .findFirst()
                        .map(w -> w.getUrl())
                        .orElseGet(() -> channel.createWebhook("ZChat").complete().getUrl());
                if (url != null && !url.isBlank()) {
                    webhookUrls.put(channel.getId(), url);
                }
                return url;
            } catch (RuntimeException failure) {
                logger.warning("Failed to create webhook for #" + channel.getName()
                        + ": " + failure.getMessage());
                return null;
            }
        }
    }

    public void sendMessage(TextChannel channel, String username, String avatarUrl, String content) {
        if (!running || channel == null || content == null || content.isBlank()) return;
        if (pendingSends.incrementAndGet() > MAX_PENDING_SENDS) {
            pendingSends.decrementAndGet();
            logger.warning("Webhook queue is full; dropping a chat relay message.");
            return;
        }
        String safeName = sanitizeUsername(username);
        String safeContent = ModColorUtil.limit(content, 2000);
        long delayMs = acquireSlot();
        Runnable task = () -> {
            try {
                if (!running) return;
                String webhookUrl = getOrCreateWebhookUrl(channel);
                if (webhookUrl == null) {
                    channel.sendMessage("**" + safeName + "**: " + safeContent)
                            .setAllowedMentions(java.util.Collections.emptyList())
                            .queue(ignored -> { }, error -> { });
                    return;
                }
                dispatch(channel, webhookUrl, safeName, avatarUrl, safeContent);
            } finally {
                pendingSends.decrementAndGet();
            }
        };
        try {
            if (delayMs == 0) {
                workers.execute(task);
            } else {
                scheduler.schedule(() -> {
                    if (running) workers.execute(task);
                    else pendingSends.decrementAndGet();
                }, delayMs, TimeUnit.MILLISECONDS);
            }
        } catch (RuntimeException failure) {
            pendingSends.decrementAndGet();
        }
    }

    private void dispatch(TextChannel channel, String webhookUrl, String username,
                          String avatarUrl, String content) {
        JsonObject payload = new JsonObject();
        payload.addProperty("username", username);
        if (avatarUrl != null && ModColorUtil.isWebUrl(avatarUrl)) {
            payload.addProperty("avatar_url", avatarUrl);
        }
        payload.addProperty("content", content);
        JsonObject allowedMentions = new JsonObject();
        allowedMentions.add("parse", new JsonArray());
        payload.add("allowed_mentions", allowedMentions);
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(webhookUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 404) {
                webhookUrls.remove(channel.getId(), webhookUrl);
            } else if (status < 200 || status >= 300) {
                logger.fine("Webhook send returned HTTP " + status + " for #" + channel.getName());
            }
        } catch (Exception failure) {
            logger.fine("Webhook send failed for #" + channel.getName() + ": " + failure.getMessage());
        }
    }

    static String sanitizeUsername(String username) {
        if (username == null || username.isBlank()) return "Player";
        String sanitized = FORBIDDEN_NAME.matcher(username).replaceAll("Player");
        if (sanitized.length() > 80) sanitized = sanitized.substring(0, 80);
        return sanitized.isBlank() ? "Player" : sanitized;
    }

    private long acquireSlot() {
        long now = System.currentTimeMillis();
        long minInterval = WINDOW_MS / MAX_SENDS_PER_WINDOW;
        while (true) {
            long slot = nextSlot.get();
            long sendAt = Math.max(slot, now);
            if (nextSlot.compareAndSet(slot, sendAt + minInterval)) {
                return Math.max(0L, sendAt - now);
            }
        }
    }

    public int webhookCount() {
        return webhookUrls.size();
    }

    public void shutdown() {
        running = false;
        scheduler.shutdownNow();
        workers.shutdownNow();
        webhookUrls.clear();
    }
}
